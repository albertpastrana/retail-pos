package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;

import com.openbravo.data.loader.Session;
import com.openbravo.format.Formats;
import com.openbravo.pos.payment.*;
import com.openbravo.pos.reports.CashClosingRepository;
import com.openbravo.pos.reports.PaymentSalesRepository;
import com.openbravo.pos.reports.SalesSummaryParameters;
import com.openbravo.pos.scripting.ScriptFactory;
import com.openbravo.pos.ticket.*;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Proxy;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class PartialCardPaymentUiTest {
	@Test
	void splitsUndoesCancelsAndPersistsRealSelectorPayments() throws Exception {
		String url = "jdbc:derby:memory:partialCardUi;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		Locale before = Locale.getDefault();
		LookAndFeel previous = UIManager.getLookAndFeel();
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			DataLogicSystem system = new DataLogicSystem();
			system.init(session);
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate("INSERT INTO CLOSEDCASH VALUES ('partial-card', 'test', 1, CURRENT_TIMESTAMP, NULL)");
			}
			AppUser user = new AppUser("0", "Administrator", "", null, "0", null);
			user.fillPermissions(system);
			AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class}, (proxy, method, args) -> user);
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> switch (method.getName()) {
						case "getBean" -> args[0] == DataLogicSystem.class ? system : sales;
						case "getAppUserView" -> userView;
						case "getSession" -> session;
						default -> null;
					});
			com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
			for (LookAndFeel theme : new LookAndFeel[]{new com.formdev.flatlaf.FlatLightLaf(),
					new com.formdev.flatlaf.FlatDarkLaf()}) {
				UIManager.setLookAndFeel(theme);
				for (String language : new String[]{"en", "es", "ca"}) {
					AppLocal.setLocale(Locale.forLanguageTag(language));
					SwingUtilities.invokeAndWait(() -> {
						JPaymentSelect dialog = JPaymentSelectReceipt.getDialog(new JPanel());
						dialog.init(app);
						try {
							assertThat(show(dialog, d -> {
								JPaymentMagcard card = find(d, JPaymentMagcard.class);
								JTextField amount = find(card, JTextField.class);
								// Some desktop/CI sessions do not grant Java native focus.
								assertThat(amount.isFocusable()).isTrue();
								assertThat(amount.getSelectedText()).isEqualTo(amount.getText());
								if (d.isFocused())
									assertThat(amount.isFocusOwner()).isTrue();
								amount.selectAll();
								amount.replaceSelection("20");
								assertThat(d.getRootPane().getDefaultButton().isEnabled()).isFalse();
								screenshot(d, language + "-" + theme.getName());
								button(card, AppLocal.getIntString("button.card.addpartial")).doClick(0);
								assertThat(d.getSelectedPayments()).hasSize(1);
								assertThat(card.getPaymentAmount()).isEqualTo(30);
								button(d, AppLocal.getIntString("button.undopayment")).doClick(0);
								assertThat(d.getSelectedPayments()).isEmpty();
								assertThat(card.getPaymentAmount()).isEqualTo(50);
								find(card, JTextField.class).setText("20");
								button(card, AppLocal.getIntString("button.card.addpartial")).doClick(0);
								find(d, JTabbedPane.class).setSelectedComponent(find(d, JPaymentCashPos.class));
								d.getRootPane().getDefaultButton().doClick(0);
							})).isTrue();
							assertThat(dialog.getSelectedPayments()).extracting(PaymentInfo::getName)
									.containsExactly("magcard", "cash");
							assertThat(dialog.getSelectedPayments()).extracting(PaymentInfo::getTotal)
									.containsExactly(20.0, 30.0);
							persistAndPrint(sales, system, dialog);

							assertThat(show(dialog, d -> {
								JPaymentMagcard card = find(d, JPaymentMagcard.class);
								find(card, JTextField.class).setText("20");
								button(card, AppLocal.getIntString("button.card.addpartial")).doClick(0);
								assertThat(card.getPaymentAmount()).isEqualTo(30);
								d.getRootPane().getDefaultButton().doClick(0);
							})).isTrue();
							assertThat(dialog.getSelectedPayments()).extracting(PaymentInfo::getName)
									.containsExactly("magcard", "magcard");
							assertThat(dialog.getSelectedPayments()).extracting(PaymentInfo::getTotal)
									.containsExactly(20.0, 30.0);
							persistAndPrint(sales, system, dialog);

							assertThat(show(dialog, d -> {
								JPaymentMagcard card = find(d, JPaymentMagcard.class);
								find(card, JTextField.class).setText("20");
								button(card, AppLocal.getIntString("button.card.addpartial")).doClick(0);
								button(d, AppLocal.getIntString("button.cancelpayment")).doClick(0);
							})).isFalse();
						} finally {
							dialog.dispose();
							dialog.getOwner().dispose();
						}
						JPaymentSelect refund = JPaymentSelectRefund.getDialog(new JPanel());
						refund.init(app);
						try {
							assertThat(show(refund, -50, d -> {
								JPaymentMagcard card = find(d, JPaymentMagcard.class);
								find(d, JTabbedPane.class).setSelectedComponent(card);
								assertThat(find(card, JTextField.class).isEditable()).isFalse();
								d.getRootPane().getDefaultButton().doClick(0);
							})).isTrue();
							assertThat(refund.getSelectedPayments()).singleElement().satisfies(payment -> {
								assertThat(payment.getName()).isEqualTo("magcardrefund");
								assertThat(payment.getTotal()).isEqualTo(-50);
							});
						} finally {
							refund.dispose();
							refund.getOwner().dispose();
						}
						JPaymentSelect customer = JPaymentSelectCustomer.getDialog(new JPanel());
						customer.init(app);
						try {
							assertThat(show(customer, d -> {
								JPaymentMagcard card = find(d, JPaymentMagcard.class);
								find(d, JTabbedPane.class).setSelectedComponent(card);
								find(card, JTextField.class).setText("20");
								// Account collections can intentionally confirm less than the balance.
								assertThat(d.getRootPane().getDefaultButton().isEnabled()).isTrue();
								d.getRootPane().getDefaultButton().doClick(0);
							})).isTrue();
							assertThat(customer.getSelectedPayments()).singleElement().satisfies(payment -> {
								assertThat(payment.getName()).isEqualTo("magcard");
								assertThat(payment.getTotal()).isEqualTo(20);
							});
						} finally {
							customer.dispose();
							customer.getOwner().dispose();
						}
					});
				}
			}
			assertThat(sales.getCashTotal("partial-card")).isEqualTo(180);
			SalesSummaryParameters period = new SalesSummaryParameters(new Date(0),
					new Date(System.currentTimeMillis() + 86400000));
			var closing = new CashClosingRepository().load(session.getConnection(), period).stream()
					.filter(row -> "partial-card".equals(row.getMoney())).findFirst().orElseThrow();
			assertThat(closing.getReceiptCount()).isEqualTo(12);
			assertThat(closing.getNetPayments()).isEqualTo(600);
			assertThat(closing.getPayments()).containsEntry("cash", 180.0).containsEntry("magcard", 420.0);
			assertThat(new PaymentSalesRepository().load(session.getConnection(), period))
					.anySatisfy(row -> assertThat(row.getNet()).isEqualTo(180))
					.anySatisfy(row -> assertThat(row.getNet()).isEqualTo(420));
		} finally {
			UIManager.setLookAndFeel(previous);
			AppLocal.setLocale(before);
			session.close();
		}
	}

	private static void persistAndPrint(DataLogicSales sales, DataLogicSystem system, JPaymentSelect dialog) {
		try {
			TicketInfo sale = new TicketInfo();
			sale.setUser(new UserInfo("0", "Administrator"));
			sale.setActiveCash("partial-card");
			TaxInfo tax = new TaxInfo("000", "Tax Exempt", "000", new Date(0), null, null, 0, false, null);
			sale.addLine(new TicketLineInfo("gift-voucher-10", "Test product", "000", 1, 50, tax));
			sale.getPayments().addAll(dialog.getSelectedPayments());
			sales.saveTicket(sale, "0");
			TicketInfo loaded = sales.loadTicket(TicketInfo.RECEIPT_NORMAL, sale.getTicketId());
			assertThat(loaded.getPayments()).extracting(PaymentInfo::getName).containsExactlyInAnyOrderElementsOf(
					dialog.getSelectedPayments().stream().map(PaymentInfo::getName).toList());
			assertThat(loaded.getPayments()).extracting(PaymentInfo::getTotal).containsExactlyInAnyOrder(20.0, 30.0);
			for (String template : new String[]{"Printer.Ticket", "Printer.TicketPreview"}) {
				var script = ScriptFactory.getScriptEngine(ScriptFactory.VELOCITY);
				script.put("ticket", loaded);
				String receipt = script.eval(system.getResourceAsXML(template)).toString();
				assertThat(receipt).contains(Formats.CURRENCY.formatValue(20.0), Formats.CURRENCY.formatValue(30.0));
				new com.openbravo.pos.printer.TicketParser(new com.openbravo.pos.printer.DeviceTicket(), system)
						.printTicket(receipt);
			}
		} catch (Exception exception) {
			throw new AssertionError(exception);
		}
	}

	private static boolean show(JPaymentSelect selector, Consumer<JPaymentSelect> action) {
		return show(selector, 50, action);
	}

	private static boolean show(JPaymentSelect selector, double total, Consumer<JPaymentSelect> action) {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Timer timer = new Timer(400, event -> {
			try {
				CreditReturnUiTest.assertPaymentLayout(selector);
				action.accept(selector);
			} catch (Throwable error) {
				failure.set(error);
			} finally {
				selector.dispose();
			}
		});
		timer.setRepeats(false);
		timer.start();
		boolean accepted;
		try {
			accepted = selector.showDialog(total, null);
		} finally {
			timer.stop();
		}
		if (failure.get() != null)
			throw new AssertionError(failure.get());
		return accepted;
	}

	private static void screenshot(JPaymentSelect dialog, String name) {
		try {
			java.nio.file.Path output = java.nio.file.Path.of("build/reports/partial-card");
			java.nio.file.Files.createDirectories(output);
			var image = new java.awt.image.BufferedImage(dialog.getWidth(), dialog.getHeight(),
					java.awt.image.BufferedImage.TYPE_INT_RGB);
			var graphics = image.createGraphics();
			dialog.paint(graphics);
			graphics.dispose();
			javax.imageio.ImageIO.write(image, "png", output.resolve(name + ".png").toFile());
		} catch (java.io.IOException exception) {
			throw new AssertionError(exception);
		}
	}

	private static JButton button(Container root, String text) {
		for (Component child : root.getComponents()) {
			if (child instanceof JButton button && text.equals(button.getText()))
				return button;
			if (child instanceof Container container) {
				JButton found = button(container, text);
				if (found != null)
					return found;
			}
		}
		return null;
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
