package com.openbravo.pos.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

public class CashClosingTest {

	@Test
	public void calculatesSignedPaymentTotals() {
		CashClosingRow row = new CashClosingRow("money", "register", 4, new Date(1000L), null, 3, 125.0, -20.0);

		assertEquals(105.0, row.getNetPayments(), 0.000001);
		assertEquals(3, row.getReceiptCount());
		assertNull(row.getDateEnd());
		assertEquals(true, row.isOpen());
	}

	@Test
	public void protectsSessionDatesFromMutation() {
		Date start = new Date(1000L);
		CashClosingRow row = new CashClosingRow("money", "register", 1, start, new Date(2000L), 0, 0.0, 0.0);
		start.setTime(3000L);

		assertEquals(1000L, row.getDateStart().getTime());
	}

	@Test
	public void loadsOpenAndClosedSessionsWithSignedPayments() throws Exception {
		try (Connection connection = DriverManager.getConnection("jdbc:derby:memory:cash-closing-report;create=true")) {
			try (Statement statement = connection.createStatement()) {
				statement.execute("CREATE TABLE CLOSEDCASH (MONEY VARCHAR(255) PRIMARY KEY, HOST VARCHAR(255), "
						+ "HOSTSEQUENCE INTEGER, DATESTART TIMESTAMP, DATEEND TIMESTAMP)");
				statement.execute(
						"CREATE TABLE RECEIPTS (ID VARCHAR(255) PRIMARY KEY, MONEY VARCHAR(255), DATENEW TIMESTAMP)");
				statement.execute("CREATE TABLE TICKETS (ID VARCHAR(255) PRIMARY KEY, TICKETTYPE INTEGER)");
				statement.execute("CREATE TABLE PAYMENTS (ID VARCHAR(255) PRIMARY KEY, RECEIPT VARCHAR(255), "
						+ "PAYMENT VARCHAR(255), TOTAL DOUBLE)");
				statement.execute("INSERT INTO CLOSEDCASH VALUES ('closed', 'register', 1, "
						+ "TIMESTAMP('2026-09-01 08:00:00'), TIMESTAMP('2026-09-01 16:00:00'))");
				statement.execute("INSERT INTO CLOSEDCASH VALUES ('open', 'register', 2, "
						+ "TIMESTAMP('2026-09-02 08:00:00'), NULL)");
				statement.execute(
						"INSERT INTO RECEIPTS VALUES ('sale-receipt', 'closed', TIMESTAMP('2026-09-01 09:00:00'))");
				statement.execute(
						"INSERT INTO RECEIPTS VALUES ('refund-receipt', 'closed', TIMESTAMP('2026-09-01 10:00:00'))");
				statement.execute(
						"INSERT INTO RECEIPTS VALUES ('open-receipt', 'open', TIMESTAMP('2026-09-02 09:00:00'))");
				statement.execute("INSERT INTO TICKETS VALUES ('sale-receipt', 0)");
				statement.execute("INSERT INTO TICKETS VALUES ('refund-receipt', 1)");
				statement.execute("INSERT INTO TICKETS VALUES ('open-receipt', 0)");
				statement.execute("INSERT INTO PAYMENTS VALUES ('sale-payment', 'sale-receipt', 'cash', 100.0)");
				statement.execute(
						"INSERT INTO PAYMENTS VALUES ('refund-payment', 'refund-receipt', 'cashrefund', -15.0)");
				statement.execute("INSERT INTO PAYMENTS VALUES ('drawer', 'sale-receipt', 'paperin', 50.0)");
				statement.execute("INSERT INTO PAYMENTS VALUES ('open-payment', 'open-receipt', 'magcard', 20.0)");
			}

			List<CashClosingRow> rows = new CashClosingRepository().load(connection,
					new SalesSummaryParameters(new Date(0L), new Date(2000000000000L)));

			assertEquals(2, rows.size());
			assertEquals(100.0, rows.get(1).getGrossPayments(), 0.000001);
			assertEquals(-15.0, rows.get(1).getRefunds(), 0.000001);
			assertEquals(85.0, rows.get(1).getNetPayments(), 0.000001);
			assertEquals(1, rows.get(0).getReceiptCount());
			assertEquals(true, rows.get(0).isOpen());
			assertEquals(java.util.Map.of("cash", 100.0, "cashrefund", -15.0), rows.get(1).getPayments());
		}
	}

	@Test
	public void filtersByClosingDateAndKeepsOpenSessionsOutsideTheRange() throws Exception {
		try (Connection connection = DriverManager
				.getConnection("jdbc:derby:memory:cash-closing-boundaries;create=true")) {
			try (Statement sql = connection.createStatement()) {
				sql.execute(
						"CREATE TABLE CLOSEDCASH (MONEY VARCHAR(255), HOST VARCHAR(255), HOSTSEQUENCE INTEGER, DATESTART TIMESTAMP, DATEEND TIMESTAMP)");
				sql.execute("CREATE TABLE RECEIPTS (ID VARCHAR(255), MONEY VARCHAR(255))");
				sql.execute("CREATE TABLE TICKETS (ID VARCHAR(255), TICKETTYPE INTEGER)");
				sql.execute("CREATE TABLE PAYMENTS (RECEIPT VARCHAR(255), PAYMENT VARCHAR(255), TOTAL DOUBLE)");
				sql.execute(
						"INSERT INTO CLOSEDCASH VALUES ('overnight', 'A', 1, TIMESTAMP('2026-12-01 20:40:00'), TIMESTAMP('2026-12-02 13:30:00')), "
								+ "('after-end', 'A', 2, TIMESTAMP('2026-12-02 20:40:00'), TIMESTAMP('2026-12-03 00:00:00')), "
								+ "('open-old', 'B', 1, TIMESTAMP('2026-01-01 08:00:00'), NULL), "
								+ "('open-new', 'C', 9, TIMESTAMP('2026-12-06 08:00:00'), NULL), "
								+ "('at-start', 'A', 0, TIMESTAMP('2026-12-01 10:00:00'), TIMESTAMP('2026-12-02 00:00:00'))");
				sql.execute(
						"INSERT INTO RECEIPTS VALUES ('r1', 'overnight'), ('r2', 'overnight'), ('r3', 'overnight')");
				sql.execute("INSERT INTO TICKETS VALUES ('r1', 0), ('r2', 1), ('r3', 0)");
				sql.execute(
						"INSERT INTO PAYMENTS VALUES ('r1', 'cash', 100), ('r1', 'magcard', 50), ('r1', 'externalvoucher', 20), "
								+ "('r2', 'cashrefund', -10), ('r2', 'magcardrefund', -5), ('r3', 'cash', 25), "
								+ "('r1', 'paperin', 80), ('r1', 'paperout', -30)");
			}
			var repository = new CashClosingRepository();
			var rows = repository.load(connection, new SalesSummaryParameters(day("2026-12-02"), day("2026-12-03")));
			assertEquals(List.of("open-new", "open-old", "overnight", "at-start"),
					rows.stream().map(CashClosingRow::getMoney).toList());
			CashClosingRow overnight = rows.get(2);
			assertEquals(3, overnight.getReceiptCount());
			assertEquals(195, overnight.getGrossPayments(), 0.000001);
			assertEquals(-15, overnight.getRefunds(), 0.000001);
			assertEquals(180, overnight.getNetPayments(), 0.000001);
			assertEquals(java.util.Map.of("cash", 125.0, "magcard", 50.0, "externalvoucher", 20.0, "cashrefund", -10.0,
					"magcardrefund", -5.0), overnight.getPayments());
			assertEquals(List.of("A", "B", "C"), repository.loadTills(connection));
			var next = repository.load(connection, new SalesSummaryParameters(day("2026-12-03"), day("2026-12-04")));
			assertEquals(List.of("open-new", "open-old", "after-end"),
					next.stream().map(CashClosingRow::getMoney).toList());
			String csv = JPanelCashClosing.csv(rows);
			org.junit.jupiter.api.Assertions.assertFalse(csv.contains("open-new"));
			org.junit.jupiter.api.Assertions.assertTrue(csv.contains("\"195.00\",\"-15.00\",\"180.00\""));
			assertEquals(3, csv.split("\r\n").length);
		}
	}

	private static Date day(String value) {
		return Date.from(java.time.LocalDate.parse(value).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant());
	}

	@Test
	public void layoutFitsTranslatedFiltersAndDetailInBothThemes() throws Exception {
		java.util.Locale original = java.util.Locale.getDefault();
		javax.swing.LookAndFeel originalTheme = javax.swing.UIManager.getLookAndFeel();
		try (var fixture = new ModelFixture()) {
			var populated = fixture.payments();
			for (boolean dark : new boolean[]{false, true}) {
				for (var locale : List.of(java.util.Locale.ENGLISH, java.util.Locale.forLanguageTag("es-ES"),
						java.util.Locale.forLanguageTag("ca-ES"))) {
					com.openbravo.pos.forms.AppLocal.setLocale(locale);
					javax.swing.SwingUtilities.invokeAndWait(() -> {
						try {
							com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
							javax.swing.UIManager.setLookAndFeel(dark
									? new com.formdev.flatlaf.FlatDarkLaf()
									: new com.formdev.flatlaf.FlatLightLaf());
							if (System.getProperty("flatlaf.uiScale") != null)
								assertEquals(Float.parseFloat(System.getProperty("flatlaf.uiScale")),
										com.formdev.flatlaf.util.UIScale.getUserScaleFactor(), 0.01);
							JPanelCashClosing view = new JPanelCashClosing();
							javax.swing.JFrame frame = java.awt.GraphicsEnvironment.isHeadless()
									? null
									: new javax.swing.JFrame();
							if (frame != null)
								frame.setContentPane(view);
							var show = JPanelCashClosing.class.getDeclaredMethod("showDetail", CashClosingRow.class,
									com.openbravo.pos.panels.PaymentsModel.class);
							show.setAccessible(true);
							CashClosingRow row = new CashClosingRow("support-id", "Caixa 1", 44, day("2026-12-02"),
									day("2026-12-03"), 3, 195, -15);
							row.addPayment("cash", 125);
							row.addPayment("cashrefund", -10);
							row.addPayment("magcard", 50);
							row.addPayment("magcardrefund", -5);
							row.addPayment("externalvoucher", 20);
							var visible = JPanelCashClosing.class.getDeclaredField("visible");
							visible.setAccessible(true);
							visible.set(view, List.of(row));
							var summary = JPanelCashClosing.class.getDeclaredMethod("showSummary");
							summary.setAccessible(true);
							summary.invoke(view);
							var list = JPanelCashClosing.class.getDeclaredField("listModel");
							list.setAccessible(true);
							((javax.swing.DefaultListModel<CashClosingRow>) list.get(view)).addElement(row);
							String tillId = "8c61c366-b4fb-499b-b36c-a74aae9b5f31";
							show.invoke(view, new CashClosingRow("support-id", tillId, 44, row.getDateStart(),
									row.getDateEnd(), 1, 195, -15), populated);
							for (int width : new int[]{1000, 1440}) {
								if (frame != null) {
									frame.setSize(width + 16, 840);
									frame.addNotify();
									frame.validate();
								}
								view.setSize(width, 800);
								for (int pass = 0; pass < 6; pass++)
									layout(view);
								checkLabels(view, locale + "/" + dark + "/" + width);
								var checkbox = (javax.swing.JCheckBox) getField(view, "showEmpty");
								var picks = (javax.swing.JToggleButton[]) getField(view, "presets");
								assertEquals(javax.swing.SwingUtilities.convertPoint(picks[0], 0, 0, view).y,
										javax.swing.SwingUtilities.convertPoint(checkbox, 0, 0, view).y,
										"Show-empty checkbox must stay on the top filter row");
								org.junit.jupiter.api.Assertions.assertFalse(checkbox.isSelected());
								assertNull(find(view, c -> c instanceof javax.swing.JLabel l && l.getText().equals(
										com.openbravo.pos.forms.AppLocal.getIntString("Menu.CashClosingSummary"))));
								assertNull(find(view, c -> c instanceof javax.swing.JButton b
										&& b.getText().equals(JPanelCashClosing.text("export"))));
								var detail = (javax.swing.JPanel) getField(view, "detail");
								assertNull(
										find(detail, c -> c instanceof javax.swing.JLabel l && l.getText().equals("1")),
										"Detail must not use the stale session-list receipt count");
								org.junit.jupiter.api.Assertions
										.assertNotNull(find(detail, c -> c instanceof javax.swing.JLabel l
												&& l.getText().equals(JPanelCashClosing.money(60))));
								var print = find(detail, c -> c instanceof javax.swing.JButton b
										&& b.getText().equals(JPanelCashClosing.text("print")));
								var receipts = find(detail, c -> c instanceof javax.swing.JButton b
										&& b.getText().equals(JPanelCashClosing.text("viewReceipts")));
								assertEquals(javax.swing.SwingUtilities.convertPoint(receipts, 0, 0, detail).y,
										javax.swing.SwingUtilities.convertPoint(print, 0, 0, detail).y,
										"Detail actions must stay together on the top row");
								var sessionTitle = find(detail, c -> c instanceof javax.swing.JLabel l
										&& l.getText().equals(JPanelCashClosing.sessionName(row)));
								var tillCaption = find(detail, c -> c instanceof javax.swing.JLabel l
										&& l.getText().equals(JPanelCashClosing.text("till") + ": " + tillId));
								org.junit.jupiter.api.Assertions.assertTrue(
										tillCaption.getFont().getSize2D() < sessionTitle.getFont().getSize2D());
								assertEquals(javax.swing.SwingUtilities.convertPoint(sessionTitle, 0, 0, detail).x,
										javax.swing.SwingUtilities.convertPoint(tillCaption, 0, 0, detail).x,
										"Till caption must align with the session title");
								org.junit.jupiter.api.Assertions.assertTrue(javax.swing.SwingUtilities
										.convertPoint(tillCaption, 0, 0, detail).y > javax.swing.SwingUtilities
												.convertPoint(sessionTitle, 0, 0, detail).y);
								var collected = find(detail, c -> c instanceof javax.swing.JLabel l
										&& l.getText().equals(JPanelCashClosing.text("collected")));
								assertEquals(collected.getParent().getPreferredSize().height,
										collected.getParent().getHeight(),
										"Payment rows must not stretch to fill the drawer/tax column");
								var sessionsField = JPanelCashClosing.class.getDeclaredField("sessions");
								sessionsField.setAccessible(true);
								javax.swing.JList<?> sessions = (javax.swing.JList<?>) sessionsField.get(view);
								org.junit.jupiter.api.Assertions.assertTrue(
										sessions.getVisibleRect().height > 0 && sessions.getCellBounds(0, 0).height > 0,
										"list=" + sessions.getBounds() + " visible=" + sessions.getVisibleRect()
												+ " cell=" + sessions.getCellBounds(0, 0));
								org.junit.jupiter.api.Assertions.assertTrue(
										sessions.getHeight() >= sessions.getPreferredSize().height,
										"sessions=" + sessions.getBounds() + " pref=" + sessions.getPreferredSize());
								java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(width, 800,
										java.awt.image.BufferedImage.TYPE_INT_RGB);
								var graphics = image.createGraphics();
								view.printAll(graphics);
								graphics.dispose();
								java.nio.file.Path output = java.nio.file.Path
										.of(System.getProperty("pos.test.outputDir", "build"), "cash-closing-preview");
								java.nio.file.Files.createDirectories(output);
								javax.imageio.ImageIO.write(image, "png",
										output.resolve(locale + "-" + dark + "-" + width + "-scale-"
												+ com.formdev.flatlaf.util.UIScale.getUserScaleFactor() + ".png")
												.toFile());
								java.awt.image.BufferedImage detailImage = new java.awt.image.BufferedImage(
										detail.getWidth(), detail.getHeight(),
										java.awt.image.BufferedImage.TYPE_INT_RGB);
								var detailGraphics = detailImage.createGraphics();
								detail.printAll(detailGraphics);
								detailGraphics.dispose();
								javax.imageio.ImageIO.write(detailImage, "png",
										output.resolve("detail-" + locale + "-" + dark + "-" + width + "-scale-"
												+ com.formdev.flatlaf.util.UIScale.getUserScaleFactor() + ".png")
												.toFile());
							}
							if (frame != null)
								frame.dispose();
						} catch (Exception e) {
							throw new RuntimeException(e);
						}
					});
				}
			}
		} finally {
			com.openbravo.pos.forms.AppLocal.setLocale(original);
			javax.swing.SwingUtilities.invokeAndWait(() -> {
				try {
					javax.swing.UIManager.setLookAndFeel(originalTheme);
				} catch (javax.swing.UnsupportedLookAndFeelException e) {
					throw new RuntimeException(e);
				}
			});
		}
	}

	@Test
	public void calendarNormalizesAndHighlightsOnlyCompleteRanges() throws Exception {
		org.junit.jupiter.api.Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
		javax.swing.SwingUtilities.invokeAndWait(() -> {
			try {
				var constructor = ReportDateRangeDialog.class.getDeclaredConstructor(java.awt.Component.class,
						java.time.LocalDate.class, java.time.LocalDate.class);
				constructor.setAccessible(true);
				var initial = java.time.LocalDate.of(2026, 12, 1);
				var dialog = constructor.newInstance(new javax.swing.JPanel(), initial, initial.plusDays(2));
				try {
					java.lang.reflect.Field daysField = ReportDateRangeDialog.class.getDeclaredField("days");
					daysField.setAccessible(true);
					javax.swing.JPanel days = (javax.swing.JPanel) daysField.get(dialog);
					var first = ReportDateRangeDialog.class.getDeclaredField("first");
					first.setAccessible(true);
					var last = ReportDateRangeDialog.class.getDeclaredField("last");
					last.setAccessible(true);
					var applyField = ReportDateRangeDialog.class.getDeclaredField("apply");
					applyField.setAccessible(true);
					javax.swing.JButton apply = (javax.swing.JButton) applyField.get(dialog);
					clickDay(days, initial.plusDays(9));
					assertNull(last.get(dialog));
					org.junit.jupiter.api.Assertions.assertFalse(apply.isEnabled());
					clickDay(days, initial.plusDays(4));
					assertEquals(initial.plusDays(4), first.get(dialog));
					assertEquals(initial.plusDays(9), last.get(dialog));
					assertEquals(6, java.util.Arrays.stream(days.getComponents())
							.filter(c -> c instanceof javax.swing.JToggleButton day && day.isSelected()).count());
					clickDay(days, initial.plusDays(7));
					clickDay(days, initial.plusDays(7));
					assertEquals(first.get(dialog), last.get(dialog));
					org.junit.jupiter.api.Assertions.assertTrue(apply.isEnabled());
					clickDay(days, initial.plusDays(29));
					var focus = ReportDateRangeDialog.class.getDeclaredMethod("focusDate", java.time.LocalDate.class);
					focus.setAccessible(true);
					focus.invoke(dialog, initial.plusMonths(1).plusDays(2));
					clickDay(days, initial.plusMonths(1).plusDays(2));
					assertEquals(initial.plusDays(29), first.get(dialog));
					assertEquals(initial.plusMonths(1).plusDays(2), last.get(dialog));
					var accepted = ReportDateRangeDialog.class.getDeclaredField("accepted");
					accepted.setAccessible(true);
					assertEquals(false, accepted.get(dialog)); // changes are provisional until Apply
				} finally {
					dialog.dispose();
				}
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
	}

	private static void clickDay(javax.swing.JPanel days, java.time.LocalDate date) {
		for (var child : days.getComponents())
			if (child instanceof javax.swing.JToggleButton button
					&& date.equals(button.getClientProperty("report.date"))) {
				button.doClick();
				return;
			}
		throw new AssertionError("Calendar day missing: " + date);
	}

	@Test
	public void detailUsesTheClosingReceiptPaymentAndTaxModel() throws Exception {
		try (var fixture = new ModelFixture()) {
			var model = fixture.payments();
			assertEquals(230, model.getTotal(), 0.000001); // operational payments include the 50 cash movement balance
			assertEquals(180, model.getSalesPaymentsTotal(), 0.000001);
			assertEquals(165, model.getExpectedCash(), 0.000001);
			assertEquals(8, model.getPayments()); // manual movements still allow the till to close
			assertEquals(3, model.getSales());
			assertEquals(2, model.getPaymentLines().stream().filter(line -> line.getType().equals("cash")).findFirst()
					.orElseThrow().getMovements());
			assertEquals(10, model.getPaymentLines().stream()
					.mapToInt(com.openbravo.pos.panels.PaymentsModel.PaymentsLine::getMovements).sum());
			assertEquals(180.0 / 242.0 * 42, model.getSalesTaxes(), 0.000001);
			assertEquals(180 - model.getSalesTaxes(), model.getSalesBase(), 0.000001);
			assertEquals(model.getSalesBase(), model.getSaleLines().get(0).getBase(), 0.000001);
			assertEquals(model.getSalesTaxes(), model.getSaleLines().get(0).getTaxes(), 0.000001);
			var amounts = model.getPaymentLines().stream()
					.collect(java.util.stream.Collectors.toMap(
							com.openbravo.pos.panels.PaymentsModel.PaymentsLine::getType,
							com.openbravo.pos.panels.PaymentsModel.PaymentsLine::getValue));
			assertEquals(165,
					amounts.get("cash") + amounts.get("cashrefund") + amounts.get("cashin") + amounts.get("cashout"),
					0.000001);
			var row = new CashClosingRepository().load(fixture.session.getConnection(),
					new SalesSummaryParameters(day("2026-12-03"), day("2026-12-04"))).get(0);
			assertEquals(model.getSalesPaymentsTotal(), row.getNetPayments(), 0.000001);
			assertEquals(3, row.getReceiptCount());
			var receipts = new CashClosingRepository().loadReceipts(fixture.session.getConnection(), "support-id");
			assertEquals(List.of(3, 2, 1), receipts.stream().map(CashClosingRepository.Receipt::number).toList());
			assertEquals(List.of(25.0, -15.0, 170.0),
					receipts.stream().map(CashClosingRepository.Receipt::total).toList());
			assertEquals(List.of(),
					new CashClosingRepository().loadReceipts(fixture.session.getConnection(), "another-session"));
			for (String template : List.of("Printer.CloseCash.xml", "Printer.PartialCash.xml")) {
				var script = com.openbravo.pos.scripting.ScriptFactory
						.getScriptEngine(com.openbravo.pos.scripting.ScriptFactory.VELOCITY);
				script.put("payments", model);
				String source = java.nio.file.Files
						.readString(java.nio.file.Path.of("src-pos/com/openbravo/pos/templates", template));
				String output = script.eval(source).toString();
				org.junit.jupiter.api.Assertions.assertTrue(output.contains(model.printPaymentsTotal()));
				org.junit.jupiter.api.Assertions.assertTrue(output.contains(model.getSaleLines().get(0).printTaxes()));
				if ("Printer.CloseCash.xml".equals(template)) {
					org.junit.jupiter.api.Assertions.assertTrue(output.contains(model.printExpectedCashLabel()));
					org.junit.jupiter.api.Assertions.assertTrue(output.contains(model.printExpectedCash()));
				} else {
					org.junit.jupiter.api.Assertions.assertFalse(output.contains(model.printExpectedCashLabel()));
				}
			}
			try (Statement sql = fixture.session.getConnection().createStatement()) {
				sql.execute("UPDATE CLOSEDCASH SET DATEEND = NULL WHERE MONEY = 'support-id'");
			}
			var open = com.openbravo.pos.panels.PaymentsModel.loadInstance(fixture.app(), "support-id", "Caixa 1", 44,
					day("2026-12-02"), null);
			assertNull(open.getDateEnd());
			assertEquals(model.getTotal(), open.getTotal(), 0.000001);
			assertEquals(receipts,
					new CashClosingRepository().loadReceipts(fixture.session.getConnection(), "support-id"));
			var partial = com.openbravo.pos.scripting.ScriptFactory
					.getScriptEngine(com.openbravo.pos.scripting.ScriptFactory.VELOCITY);
			partial.put("payments", open);
			org.junit.jupiter.api.Assertions.assertTrue(partial
					.eval(java.nio.file.Files.readString(
							java.nio.file.Path.of("src-pos/com/openbravo/pos/templates/Printer.PartialCash.xml")))
					.toString().contains(open.printPaymentsTotal()));
		}
	}

	@Test
	public void categorySalesCountOriginalBasesOnceForCompoundAndCascadeTaxes() throws Exception {
		for (String mode : List.of("single", "compound", "cascade")) {
			try (var fixture = new ModelFixture()) {
				try (Statement sql = fixture.session.getConnection().createStatement()) {
					for (String table : List.of("PAYMENTS", "TAXLINES", "TICKETLINES", "TICKETS", "RECEIPTS"))
						sql.execute("DELETE FROM " + table);
					sql.execute("UPDATE TAXCATEGORIES SET NAME = 'Compound sales' WHERE ID = 'category'");
					sql.execute(
							"INSERT INTO TAXCATEGORIES VALUES ('children', 'Child rules'), ('other', 'Single tax')");
					sql.execute(
							"INSERT INTO TAXES VALUES ('child1', 'children', 'tax'), ('child2', 'children', 'tax'), ('other-tax', 'other', NULL)");
				}
				double rate = mode.equals("cascade") ? 0.155 : 0.15;
				addCategorySale(fixture.session.getConnection(), "sale", 100, mode, rate);
				addCategorySale(fixture.session.getConnection(), "second-sale", 50, mode, rate);
				addCategorySale(fixture.session.getConnection(), "refund", -20, mode, rate);
				addCategorySale(fixture.session.getConnection(), "other", 30, "other", 0.21);
				var model = fixture.payments();
				var rows = model.getSaleLines().stream().collect(java.util.stream.Collectors
						.toMap(com.openbravo.pos.panels.PaymentsModel.SalesLine::getTaxName, line -> line));
				assertEquals(2, rows.size(), mode);
				assertEquals(130, rows.get("Compound sales").getBase(), 0.000001, mode);
				assertEquals(130 * rate, rows.get("Compound sales").getTaxes(), 0.000001, mode);
				assertEquals(30, rows.get("Single tax").getBase(), 0.000001, mode);
				assertEquals(6.3, rows.get("Single tax").getTaxes(), 0.000001, mode);
				assertEquals(model.getSalesBase(), rows.values().stream().mapToDouble(line -> line.getBase()).sum(),
						0.000001, mode);
				assertEquals(model.getSalesTaxes(), rows.values().stream().mapToDouble(line -> line.getTaxes()).sum(),
						0.000001, mode);
				assertEquals(4, model.getReceiptCount());
				for (String template : List.of("Printer.CloseCash.xml", "Printer.PartialCash.xml")) {
					var script = com.openbravo.pos.scripting.ScriptFactory
							.getScriptEngine(com.openbravo.pos.scripting.ScriptFactory.VELOCITY);
					script.put("payments", model);
					String output = script
							.eval(java.nio.file.Files
									.readString(java.nio.file.Path.of("src-pos/com/openbravo/pos/templates", template)))
							.toString();
					org.junit.jupiter.api.Assertions
							.assertTrue(output.contains(rows.get("Compound sales").printTaxes()));
					org.junit.jupiter.api.Assertions.assertTrue(output.contains(model.printSalesTotal()));
				}
			}
		}
	}

	private static void addCategorySale(Connection connection, String receipt, double base, String mode, double rate)
			throws Exception {
		String selected = mode.equals("other") ? "other-tax" : "tax";
		try (Statement sql = connection.createStatement()) {
			sql.execute(
					"INSERT INTO RECEIPTS VALUES ('" + receipt + "', 'support-id', TIMESTAMP('2026-12-03 09:00:00'))");
			sql.execute("INSERT INTO TICKETS VALUES ('" + receipt + "', " + (base < 0 ? 1 : 0) + ", 1)");
			sql.execute("INSERT INTO TICKETLINES VALUES ('" + receipt + "', 1, " + base + ", '" + selected + "')");
			sql.execute("INSERT INTO PAYMENTS VALUES ('" + receipt + "', 'cash', " + base * (1 + rate) + ", NULL)");
			if (mode.equals("single") || mode.equals("other")) {
				sql.execute("INSERT INTO TAXLINES VALUES ('" + receipt + "', '" + selected + "', " + base + ", "
						+ base * rate + ")");
			} else {
				double secondBase = mode.equals("cascade") ? base * 1.1 : base;
				sql.execute("INSERT INTO TAXLINES VALUES ('" + receipt + "', 'child1', " + base + ", " + base * 0.1
						+ "), ('" + receipt + "', 'child2', " + secondBase + ", " + secondBase * 0.05 + ")");
			}
		}
	}

	@Test
	public void screenLoadsAllTillsWithoutAButtonAndFiltersEmptySessionsImmediately() throws Exception {
		try (var fixture = new ModelFixture()) {
			try (Statement sql = fixture.session.getConnection().createStatement()) {
				sql.execute(
						"INSERT INTO CLOSEDCASH VALUES ('open-outside-range', 'Caixa 2', 50, TIMESTAMP('2026-01-01 20:40:00'), NULL)");
			}
			JPanelCashClosing[] view = new JPanelCashClosing[1];
			javax.swing.SwingUtilities.invokeAndWait(() -> {
				try {
					view[0] = new JPanelCashClosing();
					view[0].init(fixture.app());
					setField(view[0], "start", java.time.LocalDate.of(2026, 12, 3));
					setField(view[0], "end", java.time.LocalDate.of(2026, 12, 3));
					setField(view[0], "activePreset", 4);
					view[0].activate();
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
			boolean[] ready = {false};
			while (!ready[0] && System.nanoTime() < deadline) {
				javax.swing.SwingUtilities.invokeAndWait(() -> {
					try {
						ready[0] = ((List<?>) getField(view[0], "loaded")).size() == 2;
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				});
				if (!ready[0])
					Thread.sleep(20);
			}
			org.junit.jupiter.api.Assertions.assertTrue(ready[0], "Asynchronous report did not load");
			javax.swing.SwingUtilities.invokeAndWait(() -> {
				try {
					var list = (javax.swing.JList<CashClosingRow>) getField(view[0], "sessions");
					var checkbox = (javax.swing.JCheckBox) getField(view[0], "showEmpty");
					org.junit.jupiter.api.Assertions.assertFalse(checkbox.isSelected());
					assertEquals(1, list.getModel().getSize());
					assertEquals("support-id", list.getSelectedValue().getMoney());
					checkbox.doClick();
					assertEquals(2, list.getModel().getSize());
					assertEquals("Caixa 2", list.getModel().getElementAt(0).getHost());
					assertEquals("Caixa 1", list.getModel().getElementAt(1).getHost());
					checkbox.doClick();
					assertEquals(1, list.getModel().getSize());
					assertEquals("support-id", list.getSelectedValue().getMoney());
					org.junit.jupiter.api.Assertions
							.assertFalse(((javax.swing.JLabel) getField(view[0], "status")).isVisible());
					checkbox.doClick();
					view[0].deactivate();
					view[0].activate();
					org.junit.jupiter.api.Assertions.assertFalse(checkbox.isSelected(),
							"Reopening the report hides empty sessions by default");
					view[0].deactivate();
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
		}
	}

	@Test
	public void debtRepaymentsIncreaseDrawerCashWithoutInventingSalesOrRefunds() throws Exception {
		try (var fixture = new ModelFixture()) {
			try (Statement sql = fixture.session.getConnection().createStatement()) {
				sql.execute("INSERT INTO RECEIPTS VALUES ('debt', 'support-id', TIMESTAMP('2026-12-03 12:00:00'))");
				sql.execute("INSERT INTO TICKETS VALUES ('debt', 2, 4)");
				sql.execute(
						"INSERT INTO PAYMENTS VALUES ('debt', 'cash', 100, NULL), ('debt', 'debtpaid', -100, NULL)");
			}
			var payments = fixture.payments();
			assertEquals(230, payments.getTotal(), 0.000001);
			assertEquals(180, payments.getSalesPaymentsTotal(), 0.000001);
			assertEquals(3, payments.getReceiptCount());
			var sales = payments.getSalesPaymentLines().stream()
					.collect(java.util.stream.Collectors.toMap(
							com.openbravo.pos.panels.PaymentsModel.PaymentsLine::getType,
							com.openbravo.pos.panels.PaymentsModel.PaymentsLine::getValue));
			assertEquals(125, sales.get("cash"), 0.000001);
			org.junit.jupiter.api.Assertions.assertFalse(sales.containsKey("debtpaid"));
			assertEquals(-15,
					payments.getSalesPaymentLines().stream().filter(p -> p.getValue() < 0)
							.mapToDouble(com.openbravo.pos.panels.PaymentsModel.PaymentsLine::getValue).sum(),
					0.000001);
			assertEquals(225,
					payments.getPaymentLines().stream().filter(p -> "cash".equals(p.getType()))
							.mapToDouble(com.openbravo.pos.panels.PaymentsModel.PaymentsLine::getValue).sum(),
					0.000001);
			assertEquals(180.0 / 242.0 * 42, payments.getSalesTaxes(), 0.000001);
			var row = new CashClosingRepository().load(fixture.session.getConnection(),
					new SalesSummaryParameters(day("2026-12-03"), day("2026-12-04"))).get(0);
			assertEquals(195, row.getGrossPayments(), 0.000001);
			assertEquals(-15, row.getRefunds(), 0.000001);
			assertEquals(3, row.getReceiptCount());
			assertEquals(125, row.getPayments().get("cash"), 0.000001);
			org.junit.jupiter.api.Assertions.assertFalse(row.getPayments().containsKey("debtpaid"));
			try (Statement sql = fixture.session.getConnection().createStatement()) {
				sql.execute(
						"INSERT INTO RECEIPTS VALUES ('even-exchange', 'support-id', TIMESTAMP('2026-12-03 12:05:00'))");
				sql.execute("INSERT INTO TICKETS VALUES ('even-exchange', 0, 5)");
				sql.execute("INSERT INTO TICKETLINES (TICKET, UNITS, PRICE) VALUES ('even-exchange', 1, 0)");
			}
			var updated = fixture.payments();
			assertEquals(4, updated.getReceiptCount());
			assertEquals(180, updated.getSalesPaymentsTotal(), 0.000001);
		}
	}

	@Test
	public void refundOnlySessionsKeepCategoryAndOverallTaxesConsistent() throws Exception {
		try (var fixture = new ModelFixture()) {
			try (Statement sql = fixture.session.getConnection().createStatement()) {
				sql.execute("DELETE FROM PAYMENTS");
				sql.execute("DELETE FROM TICKETLINES");
				sql.execute("DELETE FROM TAXLINES");
				sql.execute("DELETE FROM TICKETS WHERE ID <> 'r1'");
				sql.execute("DELETE FROM RECEIPTS WHERE ID <> 'r1'");
				sql.execute("UPDATE TICKETS SET TICKETTYPE = 1 WHERE ID = 'r1'");
				sql.execute("INSERT INTO PAYMENTS VALUES ('r1', 'cashrefund', -121, NULL)");
				sql.execute("INSERT INTO TICKETLINES (TICKET, UNITS, PRICE) VALUES ('r1', -1, 100)");
				sql.execute("INSERT INTO TAXLINES VALUES ('r1', 'tax', -100, -21)");
			}
			var payments = fixture.payments();
			assertEquals(-121, payments.getSalesPaymentsTotal(), 0.000001);
			assertEquals(1, payments.getReceiptCount());
			assertEquals(-100, payments.getSalesBase(), 0.000001);
			assertEquals(-21, payments.getSalesTaxes(), 0.000001);
			assertEquals(payments.getSalesBase(), payments.getSaleLines().get(0).getBase(), 0.000001);
			assertEquals(payments.getSalesTaxes(), payments.getSaleLines().get(0).getTaxes(), 0.000001);
			try (Statement sql = fixture.session.getConnection().createStatement()) {
				sql.execute("UPDATE TICKETLINES SET UNITS = 0");
				sql.execute("UPDATE TAXLINES SET BASE = 0, AMOUNT = 0");
			}
			var zeroGross = fixture.payments();
			assertEquals(-121, zeroGross.getSalesBase(), 0.000001);
			assertEquals(0, zeroGross.getSalesTaxes(), 0.000001);
			assertEquals(0, zeroGross.getSaleLines().get(0).getTaxes(), 0.000001);
		}
	}

	@Test
	public void reopeningRefreshesRelativePresetsAndPreservesCustomDates() throws Exception {
		javax.swing.SwingUtilities.invokeAndWait(() -> {
			try {
				JPanelCashClosing view = new JPanelCashClosing();
				var today = java.time.LocalDate.now();
				for (int preset = 0; preset < 4; preset++) {
					setField(view, "activePreset", preset);
					setField(view, "start", today.minusYears(1));
					setField(view, "end", today.minusYears(1));
					view.activate();
					assertEquals(preset == 1 ? today.minusDays(1) : today, getField(view, "end"));
					var expected = switch (preset) {
						case 1 -> today.minusDays(1);
						case 2 -> today.minusDays(today.getDayOfWeek().getValue() - 1);
						case 3 -> today.withDayOfMonth(1);
						default -> today;
					};
					assertEquals(expected, getField(view, "start"));
				}
				setField(view, "activePreset", 4);
				setField(view, "start", today.minusDays(10));
				setField(view, "end", today.minusDays(7));
				view.activate();
				assertEquals(today.minusDays(10), getField(view, "start"));
				assertEquals(today.minusDays(7), getField(view, "end"));
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
	}

	@Test
	public void successfulReceiptPreviewClearsEarlierRenderingErrorInAllLanguages() throws Exception {
		org.junit.jupiter.api.Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
		java.util.Locale original = java.util.Locale.getDefault();
		try (var fixture = new ModelFixture()) {
			for (var locale : List.of(java.util.Locale.ENGLISH, java.util.Locale.forLanguageTag("es-ES"),
					java.util.Locale.forLanguageTag("ca-ES"))) {
				com.openbravo.pos.forms.AppLocal.setLocale(locale);
				javax.swing.JDialog[] dialog = new javax.swing.JDialog[1];
				var app = (com.openbravo.pos.forms.AppView) java.lang.reflect.Proxy.newProxyInstance(
						getClass().getClassLoader(), new Class[]{com.openbravo.pos.forms.AppView.class},
						(proxy, method, args) -> {
							if (method.getName().equals("getSession"))
								return fixture.session;
							if (method.getName().equals("getBean")
									&& args[0] == com.openbravo.pos.forms.DataLogicSystem.class)
								return new com.openbravo.pos.forms.DataLogicSystem();
							throw new UnsupportedOperationException(method.getName());
						});
				try {
					javax.swing.SwingUtilities.invokeAndWait(() -> {
						try {
							var constructor = CashClosingReceiptsDialog.class.getDeclaredConstructor(
									java.awt.Component.class, com.openbravo.pos.forms.AppView.class,
									CashClosingRow.class);
							constructor.setAccessible(true);
							dialog[0] = constructor.newInstance(new javax.swing.JPanel(), app,
									new CashClosingRow("empty-session", "Till", 1, new Date(), null, 0, 0, 0));
						} catch (Exception e) {
							throw new RuntimeException(e);
						}
					});
					long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
					boolean[] ready = {false};
					while (!ready[0] && System.nanoTime() < deadline) {
						javax.swing.SwingUtilities.invokeAndWait(() -> {
							try {
								ready[0] = ((javax.swing.JLabel) getField(dialog[0], "status")).getText()
										.equals(JPanelCashClosing.text("noReceipts"));
							} catch (Exception e) {
								throw new RuntimeException(e);
							}
						});
						if (!ready[0])
							Thread.sleep(20);
					}
					org.junit.jupiter.api.Assertions.assertTrue(ready[0]);
					javax.swing.SwingUtilities.invokeAndWait(() -> {
						javax.swing.Timer dismissError = new javax.swing.Timer(20, e -> {
							for (var window : java.awt.Window.getWindows())
								if (window instanceof javax.swing.JDialog && window != dialog[0] && window.isShowing())
									window.dispose();
						});
						dismissError.start();
						try {
							var render = CashClosingReceiptsDialog.class.getDeclaredMethod("renderPreview",
									String.class);
							render.setAccessible(true);
							render.invoke(dialog[0], "<broken>");
							assertEquals(com.openbravo.pos.forms.AppLocal.getIntString("message.cannotloadreport"),
									((javax.swing.JLabel) getField(dialog[0], "status")).getText());
							render.invoke(dialog[0],
									"<output><ticket><line><text>Preview ready</text></line></ticket></output>");
							assertEquals(JPanelCashClosing.text("viewReceipts"),
									((javax.swing.JLabel) getField(dialog[0], "status")).getText());
						} catch (Exception e) {
							throw new RuntimeException(e);
						} finally {
							dismissError.stop();
						}
					});
				} finally {
					javax.swing.SwingUtilities.invokeAndWait(() -> {
						if (dialog[0] != null)
							dialog[0].dispose();
					});
				}
			}
		} finally {
			com.openbravo.pos.forms.AppLocal.setLocale(original);
		}
	}

	private static java.awt.Component find(java.awt.Container root,
			java.util.function.Predicate<java.awt.Component> predicate) {
		for (var child : root.getComponents()) {
			if (predicate.test(child))
				return child;
			if (child instanceof java.awt.Container container) {
				var found = find(container, predicate);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private static Object getField(Object target, String name) throws Exception {
		var field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field.get(target);
	}
	private static void setField(Object target, String name, Object value) throws Exception {
		var field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	private static final class ModelFixture implements AutoCloseable {
		final com.openbravo.data.loader.Session session;
		ModelFixture() throws Exception {
			session = new com.openbravo.data.loader.Session(
					"jdbc:derby:memory:model-" + java.util.UUID.randomUUID() + ";create=true", null, null);
			try (Statement sql = session.getConnection().createStatement()) {
				sql.execute(
						"CREATE TABLE CLOSEDCASH (MONEY VARCHAR(255), HOST VARCHAR(255), HOSTSEQUENCE INTEGER, DATESTART TIMESTAMP, DATEEND TIMESTAMP)");
				sql.execute("CREATE TABLE RECEIPTS (ID VARCHAR(255), MONEY VARCHAR(255), DATENEW TIMESTAMP)");
				sql.execute("CREATE TABLE TICKETS (ID VARCHAR(255), TICKETTYPE INTEGER, TICKETID INTEGER)");
				sql.execute(
						"CREATE TABLE PAYMENTS (RECEIPT VARCHAR(255), PAYMENT VARCHAR(255), TOTAL DOUBLE, PAYMENTLABEL VARCHAR(255))");
				sql.execute(
						"CREATE TABLE TICKETLINES (TICKET VARCHAR(255), UNITS DOUBLE, PRICE DOUBLE, TAXID VARCHAR(255) DEFAULT 'tax')");
				sql.execute(
						"CREATE TABLE TAXLINES (RECEIPT VARCHAR(255), TAXID VARCHAR(255), BASE DOUBLE, AMOUNT DOUBLE)");
				sql.execute("CREATE TABLE TAXES (ID VARCHAR(255), CATEGORY VARCHAR(255), PARENTID VARCHAR(255))");
				sql.execute("CREATE TABLE TAXCATEGORIES (ID VARCHAR(255), NAME VARCHAR(255))");
				sql.execute(
						"INSERT INTO CLOSEDCASH VALUES ('support-id', 'Caixa 1', 44, TIMESTAMP('2026-12-02 20:40:00'), TIMESTAMP('2026-12-03 13:38:00'))");
				sql.execute(
						"INSERT INTO RECEIPTS VALUES ('r1', 'support-id', TIMESTAMP('2026-12-03 09:00:00')), ('r2', 'support-id', TIMESTAMP('2026-12-03 10:00:00')), ('r3', 'support-id', TIMESTAMP('2026-12-03 11:00:00'))");
				sql.execute("INSERT INTO TICKETS VALUES ('r1', 0, 1), ('r2', 1, 2), ('r3', 0, 3)");
				sql.execute(
						"INSERT INTO PAYMENTS VALUES ('r1', 'cash', 100, NULL), ('r1', 'magcard', 50, NULL), ('r1', 'externalvoucher', 20, 'External voucher'), ('r2', 'cashrefund', -10, NULL), ('r2', 'magcardrefund', -5, NULL), ('r3', 'cash', 25, NULL), ('r1', 'cashin', 80, NULL), ('r1', 'cashout', -30, NULL), ('r1', 'paperin', 11, NULL), ('r1', 'paperout', -4, NULL)");
				sql.execute(
						"INSERT INTO TICKETLINES (TICKET, UNITS, PRICE) VALUES ('r1', 1, 200), ('r2', 1, -10), ('r3', 1, 10)");
				sql.execute("INSERT INTO TAXLINES VALUES ('r1', 'tax', 200, 42)");
				sql.execute("INSERT INTO TAXES (ID, CATEGORY) VALUES ('tax', 'category')");
				sql.execute("INSERT INTO TAXCATEGORIES VALUES ('category', 'IVA 21%')");
			}
		}
		com.openbravo.pos.forms.AppView app() {
			return (com.openbravo.pos.forms.AppView) java.lang.reflect.Proxy.newProxyInstance(
					getClass().getClassLoader(), new Class[]{com.openbravo.pos.forms.AppView.class},
					(proxy, method, args) -> {
						if (method.getName().equals("getSession"))
							return session;
						throw new UnsupportedOperationException(method.getName());
					});
		}
		com.openbravo.pos.panels.PaymentsModel payments() throws Exception {
			return com.openbravo.pos.panels.PaymentsModel.loadInstance(app(), "support-id", "Caixa 1", 44,
					day("2026-12-02"), day("2026-12-03"));
		}
		@Override
		public void close() {
			synchronized (session) {
				session.close();
			}
		}
	}

	private static void layout(java.awt.Container parent) {
		parent.doLayout();
		for (var child : parent.getComponents())
			if (child instanceof java.awt.Container container)
				layout(container);
	}

	private static void checkLabels(java.awt.Container parent, String context) {
		for (var child : parent.getComponents()) {
			if (!child.isVisible())
				continue;
			if (child instanceof javax.swing.JLabel label && !label.getText().isBlank()) {
				org.junit.jupiter.api.Assertions.assertTrue(label.getHeight() >= label.getPreferredSize().height,
						context + ": clipped vertically " + label.getText() + " bounds=" + label.getBounds()
								+ " parent=" + parent.getBounds());
				org.junit.jupiter.api.Assertions.assertTrue(label.getWidth() >= label.getPreferredSize().width,
						context + ": " + label.getText() + " width=" + label.getWidth() + " preferred="
								+ label.getPreferredSize().width);
			}
			if (child instanceof javax.swing.AbstractButton button && button.getText() != null
					&& !button.getText().isBlank()) {
				org.junit.jupiter.api.Assertions.assertTrue(button.getWidth() >= button.getPreferredSize().width,
						context + ": " + button.getText());
				org.junit.jupiter.api.Assertions.assertTrue(
						button.getX() >= 0 && button.getX() + button.getWidth() <= parent.getWidth(),
						context + ": " + button.getText() + " outside parent");
				org.junit.jupiter.api.Assertions.assertTrue(
						button.getY() >= 0 && button.getY() + button.getHeight() <= parent.getHeight(),
						context + ": " + button.getText() + " outside parent height=" + parent.getHeight() + " bounds="
								+ button.getBounds());
			}
			if (child instanceof java.awt.Container container)
				checkLabels(container, context);
		}
	}
}
