package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.*;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.Timer;
import org.junit.jupiter.api.Test;

class CustomerVisitUiTest {
	@Test
	void settleFullNothingAndPartialInBothThemesAndThreeLanguages() throws Exception {
		String url = "jdbc:derby:memory:visitUi;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		Locale before = Locale.getDefault();
		var previousTheme = UIManager.getLookAndFeel();
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			DataLogicSystem system = new DataLogicSystem();
			system.init(session);
			DataLogicCustomers customers = new DataLogicCustomers();
			customers.init(session);
			AppUser user = new AppUser("0", "Administrator", "", null, "0", null);
			user.fillPermissions(system);
			AtomicReference<AppUser> activeUser = new AtomicReference<>(user);
			AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class}, (proxy, method, args) -> activeUser.get());
			AppConfig config = new AppConfig();
			config.load(null);
			config.setProperty("terminal.id", "visit-ui");
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CLOSEDCASH VALUES ('visit-cash', 'visit-host', 1, CURRENT_TIMESTAMP, NULL)");
				sql.executeUpdate(
						"INSERT INTO TERMINALS (ID, LEGACY_RESOURCE, LOCATION_ID) VALUES ('visit-ui', 'visit-ui', '0')");
			}
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> switch (method.getName()) {
						case "getBean" -> args[0] == DataLogicSystem.class
								? system
								: args[0] == DataLogicCustomers.class ? customers : sales;
						case "getAppUserView" -> userView;
						case "getSession" -> session;
						case "getProperties" -> config;
						case "getActiveCashIndex" -> "visit-cash";
						case "getInventoryLocation" -> "0";
						default -> null;
					});
			com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
			SwingUtilities.invokeAndWait(() -> {
				try {
					assertExplicitDeletion(app, sales, session);
					assertEntitlements(app, sales, session, system, activeUser, user);
					assertCardRecovery(app, sales, session);
				} catch (Exception exception) {
					throw new AssertionError(exception);
				}
			});
			for (LookAndFeel theme : new LookAndFeel[]{new com.formdev.flatlaf.FlatLightLaf(),
					new com.formdev.flatlaf.FlatDarkLaf()}) {
				UIManager.setLookAndFeel(theme);
				for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("es"),
						Locale.forLanguageTag("ca"))) {
					AppLocal.setLocale(locale);
					for (int mode = 0; mode < 4; mode++) {
						String customer = CustomerVisitIT.customer(session);
						CustomerVisitIT.sale(sales, customer, 4, 50);
						if (mode == 3) {
							var visit = new CustomerVisit(session, sales);
							CustomerVisitIT.settle(visit, customer, visit.load(customer), List.of(), 180);
						}
						CustomerInfoExt debtor = sales.loadCustomerExt(customer);
						user.setSellerSession(mode == 3);
						user.setSelectedTicketUser(new com.openbravo.pos.ticket.UserInfo("0", "Administrator"));
						int selectedMode = mode;
						AtomicReference<Throwable> failure = new AtomicReference<>();
						AtomicReference<CustomerVisit.Result> saved = new AtomicReference<>();
						SwingUtilities.invokeAndWait(() -> {
							try {
								CustomerVisitDialog dialog = new CustomerVisitDialog(null, app, debtor);
								Timer watchdog = new Timer(8000, event -> {
									failure.set(new AssertionError("Unexpected modal dialog or timeout"));
									for (Window window : Window.getWindows())
										if (window.isShowing())
											window.dispose();
								});
								watchdog.setRepeats(false);
								Timer driver = new Timer(150, event -> {
									try {
										verifyAndConfirm(dialog, selectedMode,
												locale.getLanguage() + "-" + theme.getName());
									} catch (Throwable exception) {
										failure.set(exception);
										dialog.dispose();
									}
								});
								driver.setRepeats(false);
								watchdog.start();
								driver.start();
								dialog.setVisible(true);
								watchdog.stop();
								saved.set(dialog.getResult());
							} catch (Throwable exception) {
								failure.set(exception);
							}
						});
						if (failure.get() != null)
							throw new AssertionError(failure.get());
						assertThat(saved.get()).isNotNull();
						assertThat(saved.get().refunds()).hasSize(1);
						assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt()))
								.isEqualByComparingTo(mode == 0 || mode == 3 ? "0" : mode == 1 ? "50" : "30");
						assertThat(new CustomerVisit(session, sales).load(customer).items())
								.hasSize(mode == 0 || mode == 3 ? 0 : 1);
					}
				}
			}
		} finally {
			UIManager.setLookAndFeel(previousTheme);
			AppLocal.setLocale(before);
			session.close();
		}
	}
	private static void verifyAndConfirm(CustomerVisitDialog dialog, int mode, String image) throws Exception {
		if (mode == 0)
			assertRefundLineIdentity();
		JTable table = components(dialog, JTable.class).get(0);
		JButton confirm = components(dialog, JButton.class).stream().filter(b -> b.getText().equals(text("confirm")))
				.findFirst().orElseThrow();
		assertThat(dialog.getRootPane().getDefaultButton()).isNull();
		assertThat(dialog.getWidth()).isLessThanOrEqualTo(1024);
		assertThat(dialog.getHeight()).isLessThanOrEqualTo(768);
		assertThat(table.getRowHeight()).isGreaterThanOrEqualTo(48);
		assertThat(table.getRowCount()).isEqualTo(4);
		for (int row = 0; row < 4; row++)
			assertThat(table.getValueAt(row, 3)).isEqualTo(false);
		for (Dimension size : List.of(new Dimension(1024, 768), new Dimension(900, 680))) {
			dialog.setSize(size);
			dialog.validate();
			assertThat(confirm.getX() + confirm.getWidth()).isLessThanOrEqualTo(confirm.getParent().getWidth());
			assertThat(confirm.getHeight()).isGreaterThanOrEqualTo(48);
			assertThat(confirm.getWidth()).isGreaterThanOrEqualTo(confirm.getPreferredSize().width);
			for (JLabel label : components(dialog, JLabel.class)) {
				if (label.isShowing()) {
					assertThat(label.getText()).doesNotContain("customer.visit.");
					assertThat(label.getWidth()).as(label.getText())
							.isGreaterThanOrEqualTo(label.getPreferredSize().width);
				}
			}
		}
		for (int row = 0; row < 3; row++) {
			assertThat(table.editCellAt(row, 3)).isTrue();
			((JCheckBox) table.getEditorComponent()).doClick();
			if (table.isEditing())
				table.getCellEditor().stopCellEditing();
		}
		// Commit a decimal-comma quantity with the same Swing action bound to Enter.
		assertThat(table.editCellAt(0, 4)).isTrue();
		((JTextField) table.getEditorComponent()).setText("0,5");
		table.getActionMap().get("selectNextRowCell")
				.actionPerformed(new java.awt.event.ActionEvent(table, 0, "ENTER"));
		assertThat(table.isEditing()).isFalse();
		assertThat(table.getValueAt(0, 4)).isEqualTo("0,5");
		assertThat(table.editCellAt(0, 4)).isTrue();
		((JTextField) table.getEditorComponent()).setText("1");
		table.getActionMap().get("selectNextRowCell")
				.actionPerformed(new java.awt.event.ActionEvent(table, 0, "ENTER"));
		List<JComboBox> choices = components(dialog, JComboBox.class);
		JComboBox collection = choices.stream().filter(c -> text("full").equals(c.getItemAt(0))).findFirst()
				.orElseThrow();
		collection.setSelectedIndex(mode == 3 ? 0 : mode);
		if (mode == 2) {
			JTextField partial = components(dialog, JTextField.class).get(0);
			partial.setText("51");
			assertThat(confirm.isEnabled()).isFalse();
			var keys = components(dialog, com.openbravo.beans.JNumberKeys.class).get(0);
			for (String key : List.of("C", "2", "0"))
				components(keys, JButton.class).stream().filter(b -> key.equals(b.getText())).findFirst().orElseThrow()
						.doClick();
			assertThat(partial.getText()).isEqualTo("20");
			partial.setText("20,00");
			choices.stream().filter(c -> text("cash").equals(c.getItemAt(0))).findFirst().orElseThrow()
					.setSelectedIndex(1);
			var handoff = CustomerVisitDialog.class.getDeclaredField("cardHandoff");
			handoff.setAccessible(true);
			JLabel guidance = (JLabel) handoff.get(dialog);
			dialog.validate();
			assertThat(guidance.isShowing()).isTrue();
			assertThat(guidance.getText()).contains(CustomerAccountPrint.amount(new java.math.BigDecimal("20")));
		}
		assertThat(confirm.isEnabled()).isTrue();
		assertThat(components(dialog, JLabel.class).stream().map(JLabel::getText))
				.contains(text("returned") + ": " + CustomerAccountPrint.amount(new java.math.BigDecimal("150")));
		if (mode == 3) {
			JComboBox excess = choices.stream().filter(c -> text("voucher").equals(c.getItemAt(0))).findFirst()
					.orElseThrow();
			assertThat(excess.isShowing()).isTrue();
			assertThat(excess.getSelectedIndex()).isZero();
			excess.setSelectedIndex(2);
			var handoff = CustomerVisitDialog.class.getDeclaredField("cardHandoff");
			handoff.setAccessible(true);
			assertThat(((JLabel) handoff.get(dialog)).isVisible()).isTrue();
			assertThat(((JLabel) handoff.get(dialog)).getText())
					.contains(CustomerAccountPrint.amount(new java.math.BigDecimal("130")));
			assertDeniedApprovalDoesNotReachTerminal(dialog, confirm);
			excess.setSelectedIndex(0);
		}
		if (mode == 0 || mode == 3) {
			Path directory = Path.of(System.getProperty("pos.test.outputDir", "build"), "reports", "customer-visit-ui");
			Files.createDirectories(directory);
			BufferedImage screenshot = new BufferedImage(dialog.getWidth(), dialog.getHeight(),
					BufferedImage.TYPE_INT_RGB);
			Graphics2D graphics = screenshot.createGraphics();
			dialog.paintAll(graphics);
			graphics.dispose();
			ImageIO.write(screenshot, "png", directory.resolve(image + (mode == 3 ? "-excess" : "") + ".png").toFile());
		}
		java.util.concurrent.atomic.AtomicInteger prompts = new java.util.concurrent.atomic.AtomicInteger();
		java.util.concurrent.atomic.AtomicInteger terminalPrompts = new java.util.concurrent.atomic.AtomicInteger();
		Timer authorizer = new Timer(100, event -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog authorization && authorization.isShowing()
						&& AppLocal.getIntString("title.supervisorauthorization").equals(authorization.getTitle())) {
					prompts.incrementAndGet();
					authorization.getRootPane().getDefaultButton().doClick();
				} else if (window instanceof JDialog terminal && terminal.isShowing()
						&& text("cardconfirmation").equals(terminal.getTitle())) {
					terminalPrompts.incrementAndGet();
					components(terminal, JButton.class).stream()
							.filter(button -> text("carddone").equals(button.getText())).findFirst().orElseThrow()
							.doClick();
				}
		});
		authorizer.start();
		try {
			confirm.doClick();
		} finally {
			authorizer.stop();
		}
		assertThat(prompts.get()).isEqualTo(mode == 3 ? 1 : 0);
		assertThat(terminalPrompts.get()).isEqualTo(mode == 2 ? 1 : 0);
	}
	private static void assertDeniedApprovalDoesNotReachTerminal(CustomerVisitDialog dialog, JButton confirm) {
		var approvals = new java.util.concurrent.atomic.AtomicInteger();
		var terminals = new java.util.concurrent.atomic.AtomicInteger();
		Timer decline = new Timer(100, event -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog prompt && prompt.isShowing()
						&& AppLocal.getIntString("title.supervisorauthorization").equals(prompt.getTitle())) {
					approvals.incrementAndGet();
					components(prompt, JOptionPane.class).get(0).setValue(JOptionPane.CANCEL_OPTION);
				} else if (window instanceof JDialog prompt && prompt.isShowing()
						&& text("cardconfirmation").equals(prompt.getTitle())) {
					terminals.incrementAndGet();
					prompt.getRootPane().getDefaultButton().doClick();
				}
		});
		decline.start();
		try {
			confirm.doClick();
		} finally {
			decline.stop();
		}
		assertThat(approvals.get()).isEqualTo(1);
		assertThat(terminals.get()).isZero();
		assertThat(dialog.getResult()).isNull();
		assertThat(dialog.isShowing()).isTrue();
	}
	private static void assertEntitlements(AppView app, DataLogicSales sales, Session session, DataLogicSystem system,
			AtomicReference<AppUser> activeUser, AppUser administrator) throws Exception {
		String customer = CustomerVisitIT.customer(session);
		CustomerVisitIT.sale(sales, customer, 1, 50);
		try {
			for (String permission : List.of("sales.Total", "sales.RefundTicket", "", "return-no-excess",
					"history-no-items")) {
				boolean noExcess = "return-no-excess".equals(permission);
				boolean noItemHistory = "history-no-items".equals(permission);
				boolean balanceOnly = noItemHistory || "sales.Total".equals(permission) || permission.isEmpty();
				String target = customer;
				if (noExcess) {
					target = CustomerVisitIT.customer(session);
					CustomerVisitIT.sale(sales, target, 1, 50);
					var visit = new CustomerVisit(session, sales);
					CustomerVisitIT.settle(visit, target, visit.load(target), List.of(), 20);
				}
				String role = UUID.randomUUID().toString();
				try (var insert = session.getConnection()
						.prepareStatement("INSERT INTO ROLES (ID, NAME, PERMISSIONS) VALUES (?, ?, ?)")) {
					insert.setString(1, role);
					insert.setString(2, "Restricted settlement test " + role);
					String permissions = "<class name=\"" + (noExcess || noItemHistory ? "sales.Total" : permission)
							+ "\"/>"
							+ (noExcess || noItemHistory || "sales.Total".equals(permission)
									? "<class name=\"payment.cash\"/>"
									: "")
							+ (noExcess ? "<class name=\"sales.RefundTicket\"/>" : "")
							+ (noItemHistory ? "" : "<class name=\"com.openbravo.pos.sales.JPanelTicketEdits\"/>");
					insert.setBytes(3, ("<permissions>" + permissions + "</permissions>")
							.getBytes(java.nio.charset.StandardCharsets.UTF_8));
					insert.executeUpdate();
				}
				AppUser restricted = new AppUser("0", "Restricted", "", null, role, null);
				restricted.fillPermissions(system);
				activeUser.set(restricted);
				CustomerVisitDialog dialog = new CustomerVisitDialog(null, app, sales.loadCustomerExt(target));
				try {
					JTable table = components(dialog, JTable.class).get(0);
					if (balanceOnly) {
						assertThat(table.getRowCount()).isZero();
						assertThat(components(dialog, JLabel.class).stream().map(JLabel::getText))
								.noneMatch(label -> label.contains("Visit article"));
						JButton collectOnly = components(dialog, JButton.class).stream()
								.filter(button -> text("confirm").equals(button.getText())).findFirst().orElseThrow();
						assertThat(collectOnly.isEnabled())
								.isEqualTo(noItemHistory || "sales.Total".equals(permission));
						continue;
					}
					assertThat(table.isCellEditable(0, 3)).isEqualTo(noExcess);
					JButton confirm = components(dialog, JButton.class).stream()
							.filter(button -> text("confirm").equals(button.getText())).findFirst().orElseThrow();
					assertThat(confirm.isEnabled()).isEqualTo(noExcess || "sales.Total".equals(permission));
					if ("sales.Total".equals(permission)) {
						var method = components(dialog, JComboBox.class).stream()
								.filter(c -> text("cash").equals(c.getItemAt(0))).findFirst().orElseThrow();
						method.setSelectedIndex(1);
						assertThat(confirm.isEnabled()).isFalse();
						method.setSelectedIndex(0);
					}
					table.getModel().setValueAt(true, 0, 3);
					assertThat(confirm.isEnabled()).isFalse();
					if (noExcess) {
						var method = components(dialog, JComboBox.class).stream()
								.filter(c -> text("voucher").equals(c.getItemAt(0))).findFirst().orElseThrow();
						for (int i = 0; i < 3; i++) {
							method.setSelectedIndex(i);
							assertThat(confirm.isEnabled()).isFalse();
						}
					}
					var save = CustomerVisitDialog.class.getDeclaredMethod("save");
					save.setAccessible(true);
					save.invoke(dialog);
					assertThat(dialog.getResult()).isNull();
					assertThat(CustomerAccount.money(sales.loadCustomerExt(target).getCurdebt()))
							.isEqualByComparingTo(noExcess ? "30" : "50");
				} finally {
					dialog.dispose();
				}
			}
		} finally {
			activeUser.set(administrator);
		}
	}
	private static String text(String key) {
		return AppLocal.getIntString("customer.visit." + key);
	}
	private static void assertCardRecovery(AppView app, DataLogicSales sales, Session session) throws Exception {
		String customer = CustomerVisitIT.customer(session);
		CustomerVisitIT.sale(sales, customer, 1, 50);
		var dialog = new CustomerVisitDialog(null, app, sales.loadCustomerExt(customer));
		var completed = new java.util.concurrent.atomic.AtomicInteger();
		var recoveries = new java.util.concurrent.atomic.AtomicInteger();
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Timer watchdog = new Timer(8000, event -> {
			failure.set(new AssertionError("Card recovery timed out"));
			for (Window window : Window.getWindows())
				if (window.isShowing())
					window.dispose();
		});
		watchdog.setRepeats(false);
		Timer prompts = new Timer(100, event -> {
			try {
				for (Window window : Window.getWindows())
					if (window instanceof JDialog prompt && prompt.isShowing()
							&& text("cardconfirmation").equals(prompt.getTitle())) {
						completed.incrementAndGet();
						var visit = new CustomerVisit(session, sales);
						CustomerVisitIT.settle(visit, customer, visit.load(customer), List.of(), 10);
						components(prompt, JButton.class).stream()
								.filter(button -> text("carddone").equals(button.getText())).findFirst().orElseThrow()
								.doClick();
					} else if (window instanceof JDialog prompt && prompt.isShowing()
							&& AppLocal.getIntString("payment.card.recoverytitle").equals(prompt.getTitle())) {
						int count = recoveries.incrementAndGet();
						assertThat(components(prompt, JOptionPane.class).get(0).getMessage().toString())
								.contains(CustomerAccountPrint.amount(new java.math.BigDecimal("20")));
						if (count == 1)
							prompt.getRootPane().getDefaultButton().doClick();
						else
							components(prompt, JButton.class).stream().filter(
									button -> AppLocal.getIntString("payment.card.reconciled").equals(button.getText()))
									.findFirst().orElseThrow().doClick();
					}
			} catch (Throwable exception) {
				failure.set(exception);
				dialog.dispose();
			}
		});
		Timer start = new Timer(150, event -> {
			var choices = components(dialog, JComboBox.class);
			choices.stream().filter(c -> text("full").equals(c.getItemAt(0))).findFirst().orElseThrow()
					.setSelectedIndex(2);
			components(dialog, JTextField.class).get(0).setText("20");
			choices.stream().filter(c -> text("cash").equals(c.getItemAt(0))).findFirst().orElseThrow()
					.setSelectedIndex(1);
			components(dialog, JButton.class).stream().filter(button -> text("confirm").equals(button.getText()))
					.findFirst().orElseThrow().doClick();
		});
		start.setRepeats(false);
		watchdog.start();
		prompts.start();
		start.start();
		try {
			dialog.setVisible(true);
		} finally {
			watchdog.stop();
			prompts.stop();
			start.stop();
			dialog.dispose();
		}
		if (failure.get() != null)
			throw new AssertionError(failure.get());
		assertThat(completed.get()).isEqualTo(1);
		assertThat(recoveries.get()).isEqualTo(2);
		assertThat(dialog.getResult()).isNull();
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isEqualByComparingTo("40");
		assertThat(CustomerAccount.load(session, sales.loadCustomerExt(customer)).movements()).hasSize(2);
	}
	private static void assertRefundLineIdentity() throws Exception {
		var panel = new com.openbravo.pos.sales.JPanelTicketSales();
		var ticket = new com.openbravo.pos.ticket.TicketInfo();
		var tax = new com.openbravo.pos.ticket.TaxInfo("000", "Exempt", "000", new java.util.Date(0), null, null, 0,
				false, null);
		var first = new com.openbravo.pos.ticket.TicketLineInfo("gift-voucher-10", "Same product", "000", -1, 5, tax);
		first.setProperty("refund.originalLine", "0");
		ticket.addLine(first);
		var incoming = first.copyTicketLine();
		incoming.setProperty("refund.originalLine", "2");
		var active = com.openbravo.pos.sales.JPanelTicket.class.getDeclaredField("m_oTicket");
		active.setAccessible(true);
		active.set(panel, ticket);
		var merge = com.openbravo.pos.sales.JPanelTicket.class.getDeclaredMethod("findSameProductLine",
				com.openbravo.pos.ticket.TicketLineInfo.class);
		merge.setAccessible(true);
		assertThat(merge.invoke(panel, incoming)).isEqualTo(-1);
		incoming.setProperty("refund.originalLine", "0");
		assertThat(merge.invoke(panel, incoming)).isEqualTo(0);
		first.removeProperty("refund.originalLine");
		incoming.removeProperty("refund.originalLine");
		assertThat(merge.invoke(panel, incoming)).isEqualTo(0);
	}
	private static void assertExplicitDeletion(AppView app, DataLogicSales sales, Session session) throws Exception {
		String customer = CustomerVisitIT.customer(session);
		var original = CustomerVisitIT.sale(sales, customer, 1, 50);
		AtomicReference<List<com.openbravo.pos.ticket.TicketLineInfo>> offered = new AtomicReference<>();
		var editor = new com.openbravo.pos.sales.JPanelTicketEdits() {
			@Override
			public void setActiveTicket(com.openbravo.pos.ticket.TicketInfo ticket, Object extension) {
				m_oTicket = ticket;
			}
			@Override
			public void showRefundLines(List lines) {
				offered.set(lines);
			}
		};
		var bag = new com.openbravo.pos.sales.JTicketsBagTicket(app, editor);
		var visibleLines = new com.openbravo.pos.sales.JTicketLines();
		var linesField = com.openbravo.pos.sales.JPanelTicket.class.getDeclaredField("m_ticketlines");
		linesField.setAccessible(true);
		linesField.set(editor, visibleLines);
		var copy = com.openbravo.pos.sales.JTicketsBagTicket.class.getDeclaredField("m_ticketCopy");
		copy.setAccessible(true);
		copy.set(bag, original);
		bag.deleteTicket();
		assertThat(sales.loadTicket(original.getTicketType(), original.getTicketId())).isNull();
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
		var retained = CustomerVisitIT.sale(sales, customer, 1, 50);
		copy.set(bag, retained);
		bag.afterPayment();
		assertThat(sales.loadTicket(retained.getTicketType(), retained.getTicketId())).isNotNull();
		var successor = retained.copyTicket();
		sales.replaceTicket(successor, retained, "0", null);
		copy.set(bag, retained);
		editor.setActiveTicket(retained.copyTicket(), null);
		var staleMessages = new java.util.concurrent.atomic.AtomicInteger();
		Timer closeStale = new Timer(100, event -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog message && message.isShowing()) {
					staleMessages.incrementAndGet();
					message.dispose();
				}
		});
		closeStale.start();
		try {
			assertThat(bag.preparePayment()).isFalse();
		} finally {
			closeStale.stop();
		}
		assertThat(staleMessages.get()).isEqualTo(1);
		assertThat(sales.loadTicket(successor.getTicketType(), successor.getTicketId()).getId())
				.isEqualTo(successor.getId());
		copy.set(bag, successor);
		bag.deleteTicket();
		var protectedSale = retained.copyTicket();
		protectedSale.setTicketId(0);
		protectedSale.setCustomer(sales.loadCustomerExt(customer));
		protectedSale.getLine(0).setPrice(100);
		var adjustment = new com.openbravo.pos.ticket.TicketLineInfo("Total discount", "000", 1, -10,
				protectedSale.getLine(0).getTaxInfo());
		adjustment.setProperty("discount.scope", "total");
		protectedSale.addLine(adjustment);
		protectedSale.getPayments().clear();
		protectedSale.getPayments().add(new com.openbravo.pos.payment.PaymentInfoTicket(90, "debt"));
		sales.saveTicket(protectedSale, "0");
		var visit = new CustomerVisit(session, sales);
		CustomerVisitIT.settle(visit, customer, visit.load(customer),
				List.of(new CustomerVisit.Return(protectedSale.getTicketId(), 0, 0.5)), 0);
		copy.set(bag, protectedSale);
		var shown = new java.util.concurrent.atomic.AtomicInteger();
		Timer dismiss = new Timer(100, event -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog message && message.isShowing()
						&& !components(message, JOptionPane.class).isEmpty()) {
					assertThat(components(message, JOptionPane.class).get(0).getMessage().toString())
							.isEqualTo(AppLocal.getIntString("customer.visit.linkededit"));
					shown.incrementAndGet();
					message.dispose();
				}
		});
		dismiss.start();
		try {
			assertThat(bag.preparePayment()).isFalse();
		} finally {
			dismiss.stop();
		}
		assertThat(shown.get()).isEqualTo(1);
		var selected = com.openbravo.pos.sales.JTicketsBagTicket.class.getDeclaredField("m_ticket");
		selected.setAccessible(true);
		selected.set(bag, protectedSale);
		var refund = com.openbravo.pos.sales.JTicketsBagTicket.class.getDeclaredMethod("m_jRefundActionPerformed",
				java.awt.event.ActionEvent.class);
		refund.setAccessible(true);
		var unexpectedDialogs = new java.util.concurrent.atomic.AtomicInteger();
		Timer watchdog = new Timer(100, event -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog message && message.isShowing()) {
					unexpectedDialogs.incrementAndGet();
					message.dispose();
				}
		});
		watchdog.start();
		try {
			refund.invoke(bag, new Object[]{null});
			assertThat(offered.get()).singleElement().satisfies(line -> {
				assertThat(line.getMultiply()).isEqualTo(0.5);
				assertThat(line.getPrice()).isEqualTo(90);
				assertThat(line.getProperty("refund.originalLine")).isEqualTo("0");
			});
			var selectedLine = offered.get().get(0).copyTicketLine();
			selectedLine.setMultiply(-0.5);
			// Even an edited old price is normalized before the real tender opens.
			selectedLine.setPrice(100);
			editor.getActiveTicket().addLine(selectedLine);
			visibleLines.addTicketLine(selectedLine);
			assertThat(bag.preparePayment()).isTrue();
			assertThat(editor.getActiveTicket().getTotal()).isEqualTo(-45);
			JTable rendered = components(visibleLines, JTable.class).get(0);
			assertThat(rendered.getValueAt(0, 4)).isEqualTo(editor.getActiveTicket().getLine(0).printValue());
			var total = com.openbravo.pos.sales.JPanelTicket.class.getDeclaredField("m_jTotalEuros");
			total.setAccessible(true);
			assertThat(((JLabel) total.get(editor)).getText()).isEqualTo(editor.getActiveTicket().printTotal());
			assertThat(unexpectedDialogs.get()).isZero();
			// A failed quantity validation must not apply new prices behind old rows.
			var invalid = editor.getActiveTicket().getLine(0);
			invalid.setMultiply(-1);
			invalid.setPrice(100);
			assertThat(bag.preparePayment()).isFalse();
			assertThat(unexpectedDialogs.get()).isEqualTo(1);
			assertThat(editor.getActiveTicket().getLine(0)).isSameAs(invalid);
			assertThat(invalid.getPrice()).isEqualTo(100);
			assertThat(rendered.getValueAt(0, 4)).isEqualTo(invalid.printValue());
		} finally {
			watchdog.stop();
		}
		assertFractionalRefundOne(offered.get());
	}
	private static void assertFractionalRefundOne(List<com.openbravo.pos.ticket.TicketLineInfo> offered)
			throws Exception {
		var added = new ArrayList<com.openbravo.pos.ticket.TicketLineInfo>();
		var editor = new com.openbravo.pos.sales.JPanelTicketEdits() {
			{
				m_oTicket = new com.openbravo.pos.ticket.TicketInfo();
			}
			@Override
			protected void addTicketLine(com.openbravo.pos.ticket.TicketLineInfo line) {
				added.add(line);
				m_oTicket.addLine(line);
			}
		};
		var picker = new com.openbravo.pos.sales.JRefundLines(null, editor);
		picker.setLines(offered);
		JTable table = components(picker, JTable.class).get(0);
		table.setRowSelectionInterval(0, 0);
		JButton one = components(picker, JButton.class).stream()
				.filter(button -> AppLocal.getIntString("button.refundone").equals(button.getText())).findFirst()
				.orElseThrow();
		assertThat(one.isEnabled()).isFalse();
		one.doClick();
		assertThat(added).isEmpty();
		JButton line = components(picker, JButton.class).stream()
				.filter(button -> AppLocal.getIntString("button.refundline").equals(button.getText())).findFirst()
				.orElseThrow();
		assertThat(line.isEnabled()).isTrue();
		line.doClick();
		assertThat(added).singleElement().satisfies(value -> assertThat(value.getMultiply()).isEqualTo(-0.5));
		assertThat(line.isEnabled()).isFalse();
		editor.getActiveTicket().getLines().clear();
		added.clear();
		var oneAndHalf = offered.get(0).copyTicketLine();
		oneAndHalf.setMultiply(1.5);
		picker.setLines(List.of(oneAndHalf));
		table.setRowSelectionInterval(0, 0);
		assertThat(one.isEnabled()).isTrue();
		one.doClick();
		assertThat(one.isEnabled()).isFalse();
		one.doClick();
		assertThat(added).hasSize(1);
		assertThat(table.getValueAt(0, 2)).isEqualTo("x" + com.openbravo.format.Formats.DOUBLE.formatValue(0.5));
		line.doClick();
		assertThat(added).extracting(com.openbravo.pos.ticket.TicketLineInfo::getMultiply).containsExactly(-1.0, -0.5);
		assertThat(line.isEnabled()).isFalse();
		editor.getActiveTicket().removeLine(0);
		var change = com.openbravo.pos.sales.JPanelTicket.class.getDeclaredField("ticketChangeListener");
		change.setAccessible(true);
		((Runnable) change.get(editor)).run();
		assertThat(one.isEnabled()).isTrue();
		assertThat(line.isEnabled()).isTrue();
	}
	private static <T extends Component> List<T> components(Container root, Class<T> type) {
		List<T> result = new ArrayList<>();
		for (Component component : root.getComponents()) {
			if (type.isInstance(component))
				result.add(type.cast(component));
			if (component instanceof Container container)
				result.addAll(components(container, type));
		}
		return result;
	}
}
