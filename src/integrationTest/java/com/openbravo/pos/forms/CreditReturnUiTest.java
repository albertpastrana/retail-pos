package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.junit.jupiter.api.Test;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.customers.CustomerSheet;
import com.openbravo.pos.payment.JPaymentAccountRefund;
import com.openbravo.pos.payment.JPaymentSelect;
import com.openbravo.pos.payment.JPaymentSelectRefund;

/**
 * Exercises the actual modal refund and customer-sheet dialogs against an
 * isolated database.
 */
public class CreditReturnUiTest {
	@Test
	void refundSelectionExcessUndoAndCustomerSheetPartialPaymentInThreeLanguages() throws Exception {
		String url = "jdbc:derby:memory:creditReturnUi;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		Locale before = Locale.getDefault();
		var lookAndFeel = javax.swing.UIManager.getLookAndFeel();
		try {
			com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			DataLogicSystem system = new DataLogicSystem();
			system.init(session);
			AppUser user = new AppUser("0", "Administrator", "", null, "0", null);
			user.fillPermissions(system);
			AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class}, (proxy, method, args) -> user);
			AppConfig config = new AppConfig();
			config.load(null);
			config.setProperty("terminal.id", "credit-ui-terminal");
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO TERMINALS (ID, LEGACY_RESOURCE, LOCATION_ID) VALUES ('credit-ui-terminal', 'credit-ui', '0')");
				sql.executeUpdate(
						"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, CURDEBT) VALUES ('credit-ui', 'credit-ui', 'Test account', 0)");
			}
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> switch (method.getName()) {
						case "getBean" -> args[0] == DataLogicSystem.class ? system : sales;
						case "getAppUserView" -> userView;
						case "getSession" -> session;
						case "getDeviceTicket" -> new com.openbravo.pos.printer.DeviceTicket();
						case "getProperties" -> config;
						case "getInventoryLocation" -> "0";
						default -> null;
					});
			for (javax.swing.LookAndFeel theme : new javax.swing.LookAndFeel[]{new com.formdev.flatlaf.FlatLightLaf(),
					new com.formdev.flatlaf.FlatDarkLaf()}) {
				javax.swing.UIManager.setLookAndFeel(theme);
				for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
					AppLocal.setLocale(locale);
					SwingUtilities.invokeAndWait(() -> {
						JPaymentSelectRefund refund = (JPaymentSelectRefund) JPaymentSelectRefund
								.getDialog(new JPanel());
						refund.init(app);
						refund.setPreferAccount(true);
						CustomerInfoExt customer = new CustomerInfoExt("credit-ui");
						customer.setCurdebt(50.0);
						try {
							show(refund, -20, customer, dialog -> {
								JTabbedPane tabs = find(dialog, JTabbedPane.class);
								assertThat(tabs.getSelectedComponent()).isInstanceOf(JPaymentAccountRefund.class);
								assertThat(tabs.isFocusable()).isTrue();
								assertThat(tabs.getTitleAt(tabs.getSelectedIndex()))
										.isEqualTo(AppLocal.getIntString("tab.reduceaccount"));
								// Use the same Swing actions as keyboard tab navigation.
								tabs.getActionMap().get("navigateNext")
										.actionPerformed(new java.awt.event.ActionEvent(tabs, 0, "navigateNext"));
								assertThat(tabs.getSelectedIndex()).isZero();
								tabs.getActionMap().get("navigatePrevious")
										.actionPerformed(new java.awt.event.ActionEvent(tabs, 0, "navigatePrevious"));
								assertThat(tabs.getSelectedComponent()).isInstanceOf(JPaymentAccountRefund.class);
								dialog.getRootPane().getDefaultButton().doClick();
							});
							assertThat(refund.getSelectedPayments()).singleElement().satisfies(payment -> {
								assertThat(payment.getName()).isEqualTo("debt");
								assertThat(payment.getTotal()).isEqualTo(-20);
							});
							show(refund, -150, customer, dialog -> {
								JTabbedPane tabs = find(dialog, JTabbedPane.class);
								assertThat(tabs.getSelectedComponent()).isInstanceOf(JPaymentAccountRefund.class);
								JButton apply = find((Container) tabs.getSelectedComponent(), JButton.class);
								assertThat(apply.getPreferredSize().height).isGreaterThanOrEqualTo(48);
								assertThat(apply.getWidth()).isGreaterThanOrEqualTo(apply.getPreferredSize().width);
								assertThat(dialog.getRootPane().getDefaultButton().isEnabled()).isFalse();
								apply.doClick();
								assertPaymentLayout(dialog);
								assertThat(tabs.getSelectedIndex()).isZero(); // Voucher for the excess.
								button(dialog, AppLocal.getIntString("button.undopayment")).doClick();
								assertThat(refund.getSelectedPayments()).isEmpty();
								tabs.setSelectedIndex(tabs.getTabCount() - 1);
								apply.doClick();
								dialog.getRootPane().getDefaultButton().doClick();
							});
							assertThat(refund.getSelectedPayments()).extracting(payment -> payment.getName())
									.containsExactly("debt", "paperout");
							assertThat(refund.getSelectedPayments()).extracting(payment -> payment.getTotal())
									.containsExactly(-50.0, -100.0);
							for (CustomerInfoExt noDebt : new CustomerInfoExt[]{null, new CustomerInfoExt("none")}) {
								show(refund, -20, noDebt, dialog -> {
									assertThat(find(dialog, JTabbedPane.class).getTabCount()).isEqualTo(3);
									dialog.getRootPane().getDefaultButton().doClick();
								});
							}
						} finally {
							refund.dispose();
							refund.getOwner().dispose();
						}
					});
					var startingCustomer = sales.loadCustomerExt("credit-ui");
					double amount = 50 - com.openbravo.pos.customers.CustomerAccount
							.money(startingCustomer.getCurdebt()).doubleValue();
					var sale = new com.openbravo.pos.ticket.TicketInfo();
					sale.setCustomer(startingCustomer);
					sale.setUser(new com.openbravo.pos.ticket.UserInfo("0", "Administrator"));
					var tax = new com.openbravo.pos.ticket.TaxInfo("000", "Tax Exempt", "000", new java.util.Date(0),
							null, null, 0, false, null);
					sale.addLine(new com.openbravo.pos.ticket.TicketLineInfo("gift-voucher-10", "Test product", "000",
							1, amount, tax));
					sale.getPayments().add(new com.openbravo.pos.payment.PaymentInfoTicket(amount, "debt"));
					sales.saveTicket(sale, "0", config.getHost());
					CustomerInfoExt debtor = sales.loadCustomerExt("credit-ui");
					SwingUtilities.invokeAndWait(() -> verifyCustomerSheet(app, debtor));
					assertThat(sales.loadCustomerExt("credit-ui").getCurdebt()).isEqualTo(30);
					assertThat(com.openbravo.pos.customers.CustomerAccount
							.load(session, sales.loadCustomerExt("credit-ui")).matches()).isTrue();
				}
			}
		} finally {
			javax.swing.UIManager.setLookAndFeel(lookAndFeel);
			AppLocal.setLocale(before);
			session.close();
		}
	}

	private static void verifyCustomerSheet(AppView app, CustomerInfoExt customer) {
		try {
			var constructor = CustomerSheet.class.getDeclaredConstructor(Window.class, AppView.class,
					CustomerInfoExt.class);
			constructor.setAccessible(true);
			String originalPhone = customer.getPhone();
			try {
				for (String phone : new String[]{"", "not-a-phone", "612345678"}) {
					customer.setPhone(phone);
					JDialog contactSheet = constructor.newInstance(null, app, customer);
					try {
						JButton contact = button(contactSheet, AppLocal.getIntString("customer.whatsapp.open"));
						assertThat(contact.isEnabled()).isEqualTo("612345678".equals(phone));
						assertThat(contact.getPreferredSize().height).isGreaterThanOrEqualTo(32);
						assertThat(contact.getIcon()).isNotNull();
						assertThat(contact.getText()).isNullOrEmpty();
					} finally {
						contactSheet.dispose();
					}
				}
			} finally {
				customer.setPhone(originalPhone);
			}
			JDialog sheet = constructor.newInstance(null, app, customer);
			AtomicReference<Throwable> failure = new AtomicReference<>();
			Timer outer = once(() -> {
				Timer payment = null;
				try {
					JTabbedPane tabs = find(sheet, JTabbedPane.class);
					assertThat(tabs.getTitleAt(1)).isEqualTo(AppLocal.getIntString("customer.account.tab"));
					tabs.setSelectedIndex(1);
					for (int width : new int[]{760, 1024}) {
						sheet.setSize(width, 560);
						sheet.validate();
						JButton close = button(sheet, AppLocal.getIntString("customer.close"));
						assertThat(close.getX() + close.getWidth()).isLessThanOrEqualTo(close.getParent().getWidth());
						assertThat(close.getHeight()).isGreaterThanOrEqualTo(48);
					}
					payment = once(() -> {
						try {
							for (Window window : Window.getWindows()) {
								if (window instanceof JPaymentSelect selector && selector.isVisible()) {
									assertPaymentLayout(selector);
									find(selector, JTextField.class).setText("10");
									selector.addSelectedPayment();
									JTabbedPane methods = find(selector, JTabbedPane.class);
									methods.setSelectedIndex(2);
									assertThat(labels(selector))
											.contains(AppLocal.getIntString("customer.account.confirm") + " "
													+ com.openbravo.format.Formats.CURRENCY.formatValue(0.0));
									methods.setSelectedIndex(0);
									find(selector, JTextField.class).setText("10");
									assertThat(selector.getRootPane().getDefaultButton().isEnabled()).isTrue();
									assertThat(labels(selector))
											.contains(AppLocal.getIntString("customer.account.confirm") + " "
													+ com.openbravo.format.Formats.CURRENCY.formatValue(30.0));
									selector.getRootPane().getDefaultButton().doClick();
									return;
								}
							}
							throw new AssertionError("Customer payment dialog not shown");
						} catch (Throwable error) {
							failure.set(error);
							for (Window window : Window.getWindows())
								if (window instanceof JPaymentSelect)
									window.dispose();
						}
					});
					button(sheet, AppLocal.getIntString("customer.paydebt")).doClick();
					assertThat(labels(sheet)).contains("30.0");
					var table = find(sheet, javax.swing.JTable.class);
					assertThat(table.getValueAt(0, 3))
							.isEqualTo(com.openbravo.format.Formats.CURRENCY.formatValue(-20.0));
					assertThat(table.getValueAt(0, 4))
							.isEqualTo(com.openbravo.format.Formats.CURRENCY.formatValue(30.0));
					assertThat(table.getValueAt(1, 5).toString())
							.contains(AppLocal.getIntString("customer.account.pending"));
					button(sheet, AppLocal.getIntString("customer.account.statement")).doClick();
					var image = new java.awt.image.BufferedImage(sheet.getWidth(), sheet.getHeight(),
							java.awt.image.BufferedImage.TYPE_INT_RGB);
					var graphics = image.createGraphics();
					sheet.paint(graphics);
					graphics.dispose();
					var directory = java.nio.file.Path.of("build/reports/customer-account");
					java.nio.file.Files.createDirectories(directory);
					javax.imageio.ImageIO.write(image, "png", directory.resolve(
							javax.swing.UIManager.getLookAndFeel().getName() + "-" + tabs.getTitleAt(1) + ".png")
							.toFile());
				} catch (Throwable error) {
					failure.set(error);
				} finally {
					if (payment != null)
						payment.stop();
					sheet.dispose();
				}
			});
			sheet.setVisible(true);
			outer.stop();
			if (failure.get() != null)
				throw new AssertionError(failure.get());
		} catch (ReflectiveOperationException error) {
			throw new AssertionError(error);
		}
	}

	private static void show(JPaymentSelect selector, double total, CustomerInfoExt customer,
			Consumer<JPaymentSelect> action) {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Timer timer = once(() -> {
			try {
				assertPaymentLayout(selector);
				action.accept(selector);
			} catch (Throwable error) {
				failure.set(error);
			} finally {
				selector.dispose();
			}
		});
		boolean accepted;
		try {
			accepted = selector.showDialog(total, customer);
		} finally {
			timer.stop();
		}
		if (failure.get() != null)
			throw new AssertionError(failure.get());
		assertThat(accepted).isTrue();
	}

	public static void assertPaymentLayout(JPaymentSelect selector) {
		JTabbedPane tabs = find(selector, JTabbedPane.class);
		int left = tabs.getBoundsAt(0).x;
		assertThat(tabs.getSelectedComponent().getX()).isGreaterThanOrEqualTo(left + tabs.getBoundsAt(0).width);
		int bottom = 0;
		for (int tab = 0; tab < tabs.getTabCount(); tab++) {
			java.awt.Rectangle bounds = tabs.getBoundsAt(tab);
			assertThat(bounds.x).as("left edge of %s", tabs.getTitleAt(tab)).isEqualTo(left);
			assertThat(bounds.y).as("vertical order of %s", tabs.getTitleAt(tab)).isGreaterThanOrEqualTo(bottom);
			assertThat(bounds.height).isGreaterThanOrEqualTo(48);
			assertThat(bounds.y + bounds.height).isLessThanOrEqualTo(tabs.getHeight());
			bottom = bounds.y + bounds.height;
		}
	}

	private static Timer once(Runnable action) {
		Timer timer = new Timer(250, event -> action.run());
		timer.setRepeats(false);
		timer.start();
		return timer;
	}

	private static JButton button(Container root, String text) {
		for (Component child : root.getComponents()) {
			if (child instanceof JButton button && (text.equals(button.getText())
					|| text.equals(button.getAccessibleContext().getAccessibleName())))
				return button;
			if (child instanceof Container container) {
				JButton found = button(container, text);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private static java.util.List<String> labels(Container root) {
		var result = new java.util.ArrayList<String>();
		for (Component child : root.getComponents()) {
			if (child instanceof JLabel label)
				result.add(label.getText());
			if (child instanceof Container container)
				result.addAll(labels(container));
		}
		return result;
	}

	private static <T extends Component> T find(Container root, Class<T> type) {
		for (Component child : root.getComponents()) {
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
}
