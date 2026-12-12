package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;
import java.awt.Component;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.data.loader.Session;
import com.openbravo.format.Formats;
import com.openbravo.pos.customers.CustomerSheet;
import com.openbravo.pos.customers.JCustomerFinder;
import com.openbravo.pos.panels.JPanelCloseMoney;
import com.openbravo.pos.payment.JPaymentAccountRefund;
import com.openbravo.pos.payment.JPaymentSelect;
import com.openbravo.pos.sales.JPanelTicket;
import com.openbravo.pos.sales.JPanelTicketEdits;
import com.openbravo.pos.sales.JPanelTicketSales;
import com.openbravo.pos.sales.JRefundLines;
import com.openbravo.pos.sales.JTicketLines;
import com.openbravo.pos.sales.JTicketsBagTicket;
import com.openbravo.pos.sales.JTicketLines;
import com.openbravo.pos.sales.RefundTablesLayoutTest;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.ticket.TicketInfo;

/**
 * Real application, real UI input and real persistence; only master data is
 * seeded.
 */
public class CreditReturnEndToEndTest {
	private JRootApp app;
	private JFrame frame;
	private JFrame printerWindow;
	private Robot robot;
	private Component keyboardTarget;
	private Path output;
	private final List<String> steps = new ArrayList<>();
	private final List<String> checks = new ArrayList<>();
	private static final java.util.Map<String, String> DOC_IMAGES = java.util.Map.ofEntries(
			java.util.Map.entry("05.png", "sale-on-account.png"), java.util.Map.entry("11.png", "refund-items.png"),
			java.util.Map.entry("12.png", "reduce-account.png"), java.util.Map.entry("13.png", "refund-balance.png"),
			java.util.Map.entry("14.png", "cash-after-return.png"), java.util.Map.entry("18.png", "pay-account.png"),
			java.util.Map.entry("19.png", "account-settled.png"), java.util.Map.entry("25.png", "partial-payment.png"),
			java.util.Map.entry("26.png", "partial-balance.png"), java.util.Map.entry("29.png", "refund-excess.png"),
			java.util.Map.entry("30.png", "voucher-remainder.png"),
			java.util.Map.entry("31.png", "refund-voucher.png"));

	@Test
	@Timeout(180)
	void cashierSellsReturnsCollectsAndRefundsExcessWithScreenshots() throws Exception {
		Locale before = Locale.getDefault();
		var lookAndFeel = UIManager.getLookAndFeel();
		output = Path.of(System.getProperty("pos.test.outputDir", "build"), "reports", "credit-return-e2e");
		Files.createDirectories(output);
		String url = "jdbc:derby:memory:creditE2E" + UUID.randomUUID().toString().replace("-", "") + ";create=true";
		DatabaseMigrator.migrate(url, null, null);
		AppConfig config = new AppConfig();
		config.load(null);
		config.setProperty("db.URL", url);
		config.setProperty("db.user", "");
		config.setProperty("db.password", "");
		config.setProperty("terminal.id", UUID.randomUUID().toString());
		config.setProperty("machine.hostname", "E2E — compte client");
		config.setProperty("whatsnew.lastSeenVersion", AppLocal.APP_VERSION);
		Session seed = new Session(url, null, null);
		try {
			TerminalConfiguration.load(config, seed);
			try (var sql = seed.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, MAXDEBT, CURDEBT, VISIBLE) VALUES ('e2e-customer', 'E2E', 'Client de prova E2E', 1000, 0, 1)");
				sql.executeUpdate("INSERT INTO CATEGORIES (ID, NAME) VALUES ('e2e-category', 'Articles de prova E2E')");
				for (int i = 1; i <= 4; i++) {
					sql.executeUpdate(
							"INSERT INTO PRODUCTS (ID, REFERENCE, CODE, NAME, PRICEBUY, PRICESELL, CATEGORY, TAXCAT) VALUES ('e2e-"
									+ i + "', 'E2E-" + i + "', '88000000000" + i + "', 'Article de prova " + i
									+ "', 25, 50, 'e2e-category', '000')");
					sql.executeUpdate(
							"INSERT INTO STOCKCURRENT (LOCATION, PRODUCT, UNITS) VALUES ('0', 'e2e-" + i + "', 10)");
				}
			}
		} finally {
			seed.close();
		}
		config.setProperty("backup.daily", "false");
		config.setProperty("machine.printer", "screen");
		config.setProperty("machine.display", "screen");
		config.setProperty("machine.ticketsbag", "standard");
		config.setProperty("catalog.import.directory", "");
		config.setProperty("adhoc.sql.directory", "");
		AppLocal.setLocale(Locale.forLanguageTag("ca-ES"));
		Formats.setCurrencyPattern("#,##0.00 ¤");
		robot = new Robot();
		robot.setAutoDelay(40);
		try {
			edt(() -> {
				RetailPOSTheme.registerDefaultsSource();
				UIManager.setLookAndFeel(new FlatLightLaf());
				RetailPOSTheme.applyFonts();
				app = new JRootApp();
				assertThat(app.initApp(config)).isTrue();
				frame = new JFrame("Retail POS — E2E aïllat");
				frame.setContentPane(app);
				frame.setSize(1280, 900);
				frame.setLocationRelativeTo(null);
				frame.setVisible(true);
				requestForeground();
				frame.toFront();
				frame.requestFocus();
				return null;
			});
			capture("Inici de l'aplicació amb base de dades de prova", frame);
			click(field(app, "m_jSalesMode", AbstractButton.class));
			await(() -> app.getAppUserView() != null, "login");
			capture("Sessió de caixa iniciada amb venedor seleccionat", frame);

			JPanelTicketSales sale = navigate(JPanelTicketSales.class);
			selectCustomer(sale);
			for (int i = 1; i <= 4; i++)
				scan(sale, "88000000000" + i);
			assertThat(edt(sale::getActiveTicket).getTotal()).isEqualTo(200);
			capture("Venda: quatre articles de 50 €, total 200 €", frame);
			edt(() -> {
				assertTicketTables(frame);
				return null;
			});
			checkout(sale);
			JPaymentSelect payment = awaitWindow(JPaymentSelect.class);
			selectTab(payment, AppLocal.getIntString("tab.debt"));
			capture("Venda de 200 €: pagament a compte", payment);
			JPaymentSelect salePayment = payment;
			click(edt(() -> salePayment.getRootPane().getDefaultButton()));
			await(() -> receiptCount(0) == 1, "sale saved");
			checkDebt(200);
			TicketInfo original = latest(0);
			capture("Venda registrada al visor d'impressió", printer());

			selectCustomer(sale);
			openCustomerSheet(sale);
			CustomerSheet sheet = awaitWindow(CustomerSheet.class);
			capture("Fitxa del client: deute de 200 €", sheet);
			closeSheet(sheet);

			JPanelTicketEdits refunds = openReceipt(original);
			capture("Recuperació del tiquet original de 200 €", frame);
			startReturn(refunds, 3);
			assertThat(edt(refunds::getActiveTicket).getTotal()).isEqualTo(-150);
			capture("Selecció dels tres articles retornats: −150 €", frame);
			edt(() -> {
				assertTicketTables(frame);
				frame.setSize(1024, 900);
				return null;
			});
			robot.waitForIdle();
			edt(() -> {
				assertTicketTables(frame);
				frame.setSize(1280, 900);
				return null;
			});
			robot.waitForIdle();
			checkout(refunds);
			payment = awaitWindow(JPaymentSelect.class);
			JPaymentSelect accountPayment = payment;
			assertThat(edt(() -> find(accountPayment, JTabbedPane.class).getSelectedComponent()))
					.isInstanceOf(JPaymentAccountRefund.class);
			capture("Reduir deute preseleccionat: saldo posterior de 50 €", payment);
			click(edt(() -> accountPayment.getRootPane().getDefaultButton()));
			await(() -> receiptCount(1) == 1, "refund saved");
			checkDebt(50);
			assertThat(cash()).isZero();
			checks.add("Devolució −150 €: deute 50 €; efectiu 0 €; cap pagament cashrefund.");
			capture("Rebut de devolució amb el nou saldo de 50 €", printer());
			JPanelCloseMoney closing = navigate(JPanelCloseMoney.class);
			assertThat(edt(() -> field(closing, "m_jCash", JTextField.class).getText()))
					.isEqualTo(Formats.CURRENCY.formatValue(0.0));
			capture("Caixa després de la devolució: cap sortida d'efectiu", frame);

			sale = navigate(JPanelTicketSales.class);
			ensureCustomer(sale);
			openCustomerSheet(sale);
			sheet = awaitWindow(CustomerSheet.class);
			capture("Fitxa abans de cobrar: 50 € pendents", sheet);
			collect(sheet, 50, "Cobrament dels 50 € pendents");
			checkDebt(0);
			capture("Fitxa després del cobrament: deute zero", sheet);
			closeSheet(sheet);
			assertThat(cash()).isEqualTo(50);
			checks.add("Flux principal: venda 200 €, devolució 150 €, cobrament 50 € → deute 0 €, efectiu +50 €.");

			// A second UI-only sale supplies the partial-payment and excess-return cases.
			edt(() -> {
				UIManager.setLookAndFeel(new FlatDarkLaf());
				RetailPOSTheme.applyFonts();
				SwingUtilities.updateComponentTreeUI(frame);
				return null;
			});
			scan(sale, "880000000001");
			capture("Segona venda de 50 € en tema fosc", frame);
			checkout(sale);
			payment = awaitWindow(JPaymentSelect.class);
			selectTab(payment, AppLocal.getIntString("tab.debt"));
			JPaymentSelect secondPayment = payment;
			capture("Segona venda: 50 € a compte", payment);
			click(edt(() -> secondPayment.getRootPane().getDefaultButton()));
			await(() -> receiptCount(0) == 2, "second sale saved");
			checkDebt(50);
			TicketInfo second = latest(0);
			selectCustomer(sale);
			openCustomerSheet(sale);
			sheet = awaitWindow(CustomerSheet.class);
			capture("Pagament parcial: saldo inicial de 50 €", sheet);
			collect(sheet, 20, "Pagament parcial de 20 € sobre un deute de 50 €");
			checkDebt(30);
			capture("Pagament parcial confirmat: queden 30 €", sheet);
			closeSheet(sheet);
			checks.add("Pagament parcial des de la fitxa real: 20 € de 50 € → saldo 30 €.");

			refunds = openReceipt(second);
			startReturn(refunds, 1);
			capture("Devolució de 50 € quan només queden 30 € de deute", frame);
			checkout(refunds);
			payment = awaitWindow(JPaymentSelect.class);
			JPaymentSelect excessPayment = payment;
			JPaymentAccountRefund panel = edt(() -> find(excessPayment, JPaymentAccountRefund.class));
			capture("Límit al saldo: reduir 30 € i retornar els 20 € restants", payment);
			click(edt(() -> find(panel, AbstractButton.class)));
			assertThat(edt(() -> find(excessPayment, JTabbedPane.class).getSelectedIndex())).isZero();
			capture("Excés de 20 €: val preseleccionat", payment);
			click(edt(() -> excessPayment.getRootPane().getDefaultButton()));
			await(() -> receiptCount(1) == 2, "excess refund saved");
			checkDebt(0);
			assertThat(cash()).isEqualTo(70);
			assertThat(number("SELECT SUM(BALANCE) FROM GIFTVOUCHERS")).isEqualTo(20);
			assertThat(number("SELECT COUNT(*) FROM PAYMENTS WHERE PAYMENT = 'cashrefund'")).isZero();
			assertThat(number("SELECT SUM(TOTAL) FROM PAYMENTS WHERE PAYMENT IN ('debt', 'debtpaid')")).isZero();
			assertThat(number("SELECT UNITS FROM STOCKCURRENT WHERE PRODUCT = 'e2e-4'")).isEqualTo(9);
			assertThat(number("SELECT SUM(UNITS) FROM STOCKCURRENT WHERE PRODUCT IN ('e2e-1','e2e-2','e2e-3')"))
					.isEqualTo(30);
			capture("Rebut amb val de 20 € i deute final zero", printer());
			navigate(JPanelCloseMoney.class);
			capture("Caixa final: 70 € cobrats i cap devolució en efectiu", frame);
			checks.add("Excés: devolució 50 € = reducció del deute 30 € + val 20 €; deute final 0 €.");
			checks.add(
					"Caixa final 70 € = 50 € + 20 € cobrats; cap sortida d'efectiu. Estoc: 3 articles retornats i 1 conservat.");
			writeReport("PASS");
		} catch (Throwable error) {
			if (frame != null)
				capture("ERROR — estat de l'aplicació", frame);
			for (Window window : Window.getWindows())
				if (window instanceof JDialog && window.isShowing())
					capture("ERROR — diàleg obert", window);
			checks.add(error.toString());
			writeReport("FAIL");
			throw error;
		} finally {
			edt(() -> {
				for (Window window : Window.getWindows())
					window.dispose();
				if (app != null && app.getSession() != null)
					app.getSession().close();
				UIManager.setLookAndFeel(lookAndFeel);
				return null;
			});
			AppLocal.setLocale(before);
			Formats.setCurrencyPattern(null);
		}
	}

	private void selectCustomer(JPanelTicketSales sale) throws Exception {
		click(field(sale, "btnCustomer", AbstractButton.class));
		JCustomerFinder finder = awaitWindow(JCustomerFinder.class);
		type(edt(() -> find(finder, JTextField.class)), "E2E");
		await(() -> find(finder, JList.class).getModel().getSize() == 1, "customer search");
		capture("Selecció del client de prova", finder);
		click(awaitButton(finder, AppLocal.getIntString("button.selectcustomer")));
		await(() -> !finder.isVisible(), "customer selected");
	}

	private void ensureCustomer(JPanelTicketSales sale) throws Exception {
		if (edt(() -> sale.getActiveTicket().getCustomer()) == null)
			selectCustomer(sale);
	}

	private void openCustomerSheet(JPanelTicketSales sale) throws Exception {
		click(field(sale, "btnCustomer", AbstractButton.class));
	}

	private void closeSheet(CustomerSheet sheet) throws Exception {
		AbstractButton close = awaitButton(sheet, AppLocal.getIntString("customer.close"));
		assertThat(edt(() -> close.getX() + close.getWidth() <= close.getParent().getWidth())).isTrue();
		click(close);
		await(() -> !sheet.isVisible(), "customer sheet closed");
	}

	private void collect(CustomerSheet sheet, int amount, String title) throws Exception {
		int before = receiptCount(TicketInfo.RECEIPT_PAYMENT);
		edt(() -> {
			javax.swing.JTabbedPane tabs = find(sheet, javax.swing.JTabbedPane.class);
			tabs.getActionMap().get("navigateNext")
					.actionPerformed(new java.awt.event.ActionEvent(tabs, 0, "navigateNext"));
			assertThat(tabs.getSelectedIndex()).isEqualTo(1);
			assertThat(com.openbravo.pos.customers.CustomerAccount
					.load(app.getSession(), app.getBean(DataLogicSales.class).loadCustomerExt("e2e-customer"))
					.matches()).isTrue();
			return null;
		});
		capture("Compte del client: moviments i vendes pendents", sheet);
		click(awaitButton(sheet, AppLocal.getIntString("customer.paydebt")));
		authorize();
		JPaymentSelect payment = awaitWindow(JPaymentSelect.class);
		type(edt(() -> find(payment, JTextField.class)), Integer.toString(amount));
		capture(title, payment);
		assertThat(edt(() -> payment.getRootPane().getDefaultButton().isEnabled())).isTrue();
		// Real Enter events exercise the default action and the field's focus.
		press(KeyEvent.VK_ENTER, '\n');
		await(() -> !payment.isVisible(), "customer collection confirmed with Enter");
		await(() -> {
			for (Window window : Window.getWindows()) {
				if (window instanceof JDialog dialog && dialog.isVisible()) {
					javax.swing.JOptionPane pane = find(dialog, javax.swing.JOptionPane.class);
					if (pane != null
							&& pane.getMessage().toString().contains(AppLocal.getIntString("customer.account.confirm")))
						return true;
				}
			}
			return false;
		}, "remaining balance confirmation visible");
		press(KeyEvent.VK_ENTER, '\n');
		await(() -> receiptCount(TicketInfo.RECEIPT_PAYMENT) == before + 1, "customer collection persisted");
		capture("Rebut del cobrament amb el saldo pendent", printer());
		click(awaitButton(sheet, AppLocal.getIntString("customer.account.statement")));
		capture("Extracte del compte després del cobrament", printer());
	}

	private JPanelTicketEdits openReceipt(TicketInfo ticket) throws Exception {
		JPanelTicketEdits refunds = navigate(JPanelTicketEdits.class);
		JTicketsBagTicket bag = edt(() -> find(refunds, JTicketsBagTicket.class));
		edt(() -> {
			javax.swing.JTable recent = field(bag, "m_jRecentTickets", javax.swing.JTable.class);
			for (int row = 0; row < recent.getRowCount(); row++) {
				if (Integer.valueOf(ticket.getTicketId()).equals(recent.getValueAt(row, 0))) {
					recent.clearSelection();
					recent.setRowSelectionInterval(row, row);
					recent.scrollRectToVisible(recent.getCellRect(row, 0, true));
					return null;
				}
			}
			throw new AssertionError("Receipt missing from recent sales: " + ticket.getTicketId());
		});
		await(() -> {
			TicketInfo selected = fieldUnchecked(bag, "m_ticket", TicketInfo.class);
			return selected != null && selected.getId().equals(ticket.getId());
		}, "receipt found");
		return refunds;
	}

	private void startReturn(JPanelTicketEdits refunds, int count) throws Exception {
		click(awaitButton(refunds, AppLocal.getIntString("button.refund")));
		authorize();
		JRefundLines lines = edt(() -> find(refunds, JRefundLines.class));
		for (int i = 0; i < count; i++) {
			int row = i;
			edt(() -> {
				find(lines, JTicketLines.class).setSelectedIndex(row);
				return null;
			});
			click(awaitButton(lines, AppLocal.getIntString("button.refundone")));
		}
	}

	private void authorize() throws Exception {
		await(() -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog dialog && dialog.isShowing()
						&& AppLocal.getIntString("title.supervisorauthorization").equals(dialog.getTitle()))
					return true;
			return false;
		}, "supervisor authorization");
		JDialog dialog = edt(() -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog candidate && candidate.isShowing()
						&& AppLocal.getIntString("title.supervisorauthorization").equals(candidate.getTitle()))
					return candidate;
			throw new AssertionError("Authorization dialog disappeared");
		});
		capture("Autorització de supervisor requerida per l'operació", dialog);
		click(edt(() -> dialog.getRootPane().getDefaultButton()));
	}

	private void checkout(JPanelTicket ticket) throws Exception {
		JTextField code = field(ticket, "m_jKeyFactory", JTextField.class);
		type(code, "");
		press(KeyEvent.VK_EQUALS, '=');
	}

	private void scan(JPanelTicket ticket, String barcode) throws Exception {
		type(field(ticket, "m_jKeyFactory", JTextField.class), barcode);
		press(KeyEvent.VK_ENTER, '\n');
		robot.waitForIdle();
	}

	private void selectTab(JPaymentSelect dialog, String label) throws Exception {
		edt(() -> {
			JTabbedPane tabs = find(dialog, JTabbedPane.class);
			for (int i = 0; i < tabs.getTabCount(); i++)
				if (label.equals(tabs.getTitleAt(i))) {
					tabs.setSelectedIndex(i);
					return null;
				}
			throw new AssertionError("Missing tab: " + label);
		});
	}

	private <T extends JPanelView> T navigate(Class<T> type) throws Exception {
		edt(() -> {
			app.getAppUserView().showTask(type.getName(), type);
			return null;
		});
		return edt(() -> app.getBean(type));
	}

	private Component printer() throws Exception {
		return edt(() -> {
			Component device = app.getDeviceTicket().getDevicePrinter("1").getPrinterComponent();
			if (printerWindow == null) {
				printerWindow = new JFrame("Impressora de prova — sortida real");
				printerWindow.add(device);
				printerWindow.setSize(520, 800);
				printerWindow.setLocationRelativeTo(frame);
			}
			printerWindow.setVisible(true);
			printerWindow.validate();
			Container tickets = field(device, "m_jTicketContainer", Container.class);
			Component receipt = tickets.getComponent(tickets.getComponentCount() - 1);
			assertThat(receipt.getForeground()).isEqualTo(java.awt.Color.BLACK);
			return receipt;
		});
	}

	private void type(JTextField field, String value) throws Exception {
		edt(() -> {
			Window owner = SwingUtilities.getWindowAncestor(field);
			requestForeground();
			owner.setAlwaysOnTop(true);
			owner.toFront();
			field.requestFocus();
			field.selectAll();
			return null;
		});
		await(() -> {
			if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() == field)
				return true;
			field.requestFocus();
			return false;
		}, "text field focus");
		keyboardTarget = field;
		press(KeyEvent.VK_BACK_SPACE, '\b');
		for (char c : value.toCharArray()) {
			int key = KeyEvent.getExtendedKeyCodeForChar(c);
			press(key, c);
		}
		robot.waitForIdle();
		String typed = edt(field::getText);
		assertThat(typed).isEqualTo(value);
	}

	private void press(int code, char character) throws Exception {
		Component focused = edt(() -> keyboardTarget != null && keyboardTarget.isShowing()
				? keyboardTarget
				: KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner());
		assertThat(focused).isNotNull();
		SwingUtilities.invokeLater(() -> {
			long now = System.currentTimeMillis();
			KeyboardFocusManager manager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
			manager.redispatchEvent(focused, new KeyEvent(focused, KeyEvent.KEY_PRESSED, now, 0, code, character));
			manager.redispatchEvent(focused,
					new KeyEvent(focused, KeyEvent.KEY_TYPED, now, 0, KeyEvent.VK_UNDEFINED, character));
			manager.redispatchEvent(focused, new KeyEvent(focused, KeyEvent.KEY_RELEASED, now, 0, code, character));
		});
		robot.waitForIdle();
	}

	private void click(AbstractButton button) throws Exception {
		assertThat(button).isNotNull();
		edt(() -> {
			assertThat(button.isShowing()).isTrue();
			assertThat(button.isEnabled()).isTrue();
			return null;
		});
		SwingUtilities.invokeLater(button::doClick);
		robot.waitForIdle();
	}

	private void capture(String title, Component component) throws Exception {
		robot.waitForIdle();
		Thread.sleep(150);
		String file = String.format(Locale.ROOT, "%02d.png", steps.size() + 1);
		edt(() -> {
			if (component instanceof JPaymentSelect payment)
				CreditReturnUiTest.assertPaymentLayout(payment);
			Component target = component instanceof javax.swing.RootPaneContainer window
					? window.getRootPane()
					: component;
			assertThat(target.getWidth()).isPositive();
			assertThat(target.getHeight()).isPositive();
			BufferedImage image = new BufferedImage(target.getWidth(), target.getHeight(), BufferedImage.TYPE_INT_RGB);
			var graphics = image.createGraphics();
			target.printAll(graphics);
			graphics.dispose();
			ImageIO.write(image, "png", output.resolve(file).toFile());
			if (Boolean.getBoolean("pos.e2e.exportDocsImages") && DOC_IMAGES.containsKey(file)) {
				Path images = Path.of(System.getProperty("pos.projectDir", "."), "docs", "user", "assets",
						"credit-account");
				Files.createDirectories(images);
				ImageIO.write(image, "png", images.resolve(DOC_IMAGES.get(file)).toFile());
			}
			if (printerWindow != null && SwingUtilities.getWindowAncestor(target) == printerWindow) {
				printerWindow.setVisible(false);
				frame.toFront();
				frame.requestFocus();
			}
			return null;
		});
		steps.add("<section><h2>" + file.replace(".png", "") + " · " + title + "</h2><a href='" + file + "'><img src='"
				+ file + "'></a></section>");
		System.out.println("E2E_CAPTURE " + file + " " + title);
	}

	private void writeReport(String status) throws Exception {
		Files.writeString(output.resolve("index.html"),
				"<!doctype html><html lang='ca'><meta charset='utf-8'><title>Devolució al compte — E2E</title><style>body{font:16px system-ui;margin:32px;background:#f5f1ea;color:#241c14}section{margin:40px 0}img{max-width:100%;border:1px solid #96896f}li{margin:10px 0}</style><h1>Devolució al compte — "
						+ status
						+ "</h1><p>Aplicació real JRootApp. Base Derby en memòria, dades fictícies. Accions dels controls i esdeveniments de teclat Swing sobre el component amb focus. Captures dels components Swing reals mostrats; no són maquetes.</p><ul><li>"
						+ String.join("</li><li>", checks) + "</li></ul>" + String.join("\n", steps) + "</html>");
	}

	private double number(String sql) throws Exception {
		return edt(() -> {
			try (var query = app.getSession().getConnection().createStatement(); var rows = query.executeQuery(sql)) {
				rows.next();
				return rows.getDouble(1);
			}
		});
	}

	private int receiptCount(int type) {
		try {
			return (int) number("SELECT COUNT(*) FROM TICKETS WHERE TICKETTYPE = " + type);
		} catch (Exception error) {
			throw new AssertionError(error);
		}
	}

	private double cash() throws Exception {
		return edt(() -> app.getBean(DataLogicSales.class).getCashTotal(app.getActiveCashIndex()));
	}

	private void checkDebt(double expected) throws Exception {
		assertThat(number("SELECT COALESCE(CURDEBT,0) FROM CUSTOMERS WHERE ID = 'e2e-customer'")).isEqualTo(expected);
	}

	private TicketInfo latest(int type) throws Exception {
		return edt(() -> {
			try (var sql = app.getSession().getConnection().createStatement();
					var rows = sql.executeQuery("SELECT MAX(TICKETID) FROM TICKETS WHERE TICKETTYPE = " + type)) {
				rows.next();
				return app.getBean(DataLogicSales.class).loadTicket(type, rows.getInt(1));
			}
		});
	}

	private AbstractButton awaitButton(Container parent, String text) throws Exception {
		await(() -> button(parent, text) != null, "button " + text);
		return edt(() -> button(parent, text));
	}

	private static AbstractButton button(Container parent, String text) {
		for (Component child : parent.getComponents()) {
			if (child instanceof AbstractButton button && child.isShowing()
					&& (text.equals(button.getText()) || text.equals(button.getToolTipText())
							|| button.getText() != null && button.getText().startsWith("<html>")
									&& button.getText().contains(text)))
				return button;
			if (child instanceof Container container) {
				AbstractButton found = button(container, text);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private <T extends Window> T awaitWindow(Class<T> type) throws Exception {
		AtomicWindow<T> found = new AtomicWindow<>();
		await(() -> {
			for (Window window : Window.getWindows())
				if (type.isInstance(window) && window.isShowing()) {
					found.value = type.cast(window);
					return true;
				}
			return false;
		}, "dialog " + type.getSimpleName());
		return found.value;
	}

	private static final class AtomicWindow<T> {
		T value;
	}

	private void await(BooleanSupplier condition, String reason) throws Exception {
		long until = System.nanoTime() + 15_000_000_000L;
		while (System.nanoTime() < until) {
			if (edt(condition::getAsBoolean))
				return;
			Thread.sleep(100);
		}
		throw new AssertionError("Timed out waiting for " + reason);
	}

	private static <T> T edt(Callable<T> action) throws Exception {
		if (SwingUtilities.isEventDispatchThread())
			return action.call();
		FutureTask<T> task = new FutureTask<>(action);
		SwingUtilities.invokeLater(task);
		return task.get(20, java.util.concurrent.TimeUnit.SECONDS);
	}

	private static void requestForeground() {
		if (java.awt.Desktop.isDesktopSupported()) {
			java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
			if (desktop.isSupported(java.awt.Desktop.Action.APP_REQUEST_FOREGROUND))
				desktop.requestForeground(true);
		}
	}

	private static <T> T field(Object target, String name, Class<T> type) throws Exception {
		for (Class<?> clazz = target.getClass(); clazz != null; clazz = clazz.getSuperclass()) {
			try {
				Field field = clazz.getDeclaredField(name);
				field.setAccessible(true);
				return type.cast(field.get(target));
			} catch (NoSuchFieldException ignored) {
			}
		}
		throw new NoSuchFieldException(name);
	}

	private static <T> T fieldUnchecked(Object target, String name, Class<T> type) {
		try {
			return field(target, name, type);
		} catch (Exception error) {
			throw new AssertionError(error);
		}
	}

	private static <T extends Component> T find(Container parent, Class<T> type) {
		for (Component child : parent.getComponents()) {
			if (type.isInstance(child))
				return type.cast(child);
			if (child instanceof Container container) {
				T found = find(container, type);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private static void assertTicketTables(Container parent) {
		if (parent instanceof JTicketLines lines && lines.isShowing()) {
			RefundTablesLayoutTest.assertReadable(find(lines, javax.swing.JTable.class));
		}
		for (Component child : parent.getComponents()) {
			if (child instanceof Container container)
				assertTicketTables(container);
		}
	}
}
