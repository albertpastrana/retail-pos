package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;
import java.awt.Component;
import java.awt.Container;
import javax.swing.JTabbedPane;
import com.openbravo.pos.payment.JPaymentSelect;

/** Shared payment-selector geometry assertions for rendered POS flows. */
public final class CreditReturnUiTest {
	@org.junit.jupiter.api.Test
	void refundSelectionExcessUndoInThreeLanguages() throws Exception {
		String url = "jdbc:derby:memory:creditReturnUi;create=true";
		DatabaseMigrator.migrate(url, null, null);
		var session = new com.openbravo.data.loader.Session(url, null, null);
		var before = java.util.Locale.getDefault();
		var theme = javax.swing.UIManager.getLookAndFeel();
		try {
			com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
			var sales = new DataLogicSales();
			sales.init(session);
			var system = new DataLogicSystem();
			system.init(session);
			var user = new AppUser("0", "Administrator", "", null, "0", null);
			user.fillPermissions(system);
			var view = (AppUserView) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class}, (proxy, method, args) -> user);
			var config = new AppConfig();
			config.load(null);
			var app = (AppView) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppView.class}, (proxy, method, args) -> switch (method.getName()) {
						case "getBean" -> args[0] == DataLogicSystem.class ? system : sales;
						case "getAppUserView" -> view;
						case "getSession" -> session;
						case "getProperties" -> config;
						default -> null;
					});
			for (javax.swing.LookAndFeel look : new javax.swing.LookAndFeel[]{new com.formdev.flatlaf.FlatLightLaf(),
					new com.formdev.flatlaf.FlatDarkLaf()}) {
				javax.swing.UIManager.setLookAndFeel(look);
				for (String language : java.util.List.of("en", "es", "ca")) {
					AppLocal.setLocale(java.util.Locale.forLanguageTag(language));
					javax.swing.SwingUtilities.invokeAndWait(() -> {
						var refund = (com.openbravo.pos.payment.JPaymentSelectRefund) com.openbravo.pos.payment.JPaymentSelectRefund
								.getDialog(new javax.swing.JPanel());
						refund.init(app);
						refund.setPreferAccount(true);
						var customer = new com.openbravo.pos.customers.CustomerInfoExt("refund-test");
						customer.setCurdebt(50.0);
						try {
							show(refund, -20, customer, dialog -> {
								var tabs = find(dialog, JTabbedPane.class);
								assertThat(tabs.getSelectedComponent())
										.isInstanceOf(com.openbravo.pos.payment.JPaymentAccountRefund.class);
								tabs.getActionMap().get("navigateNext")
										.actionPerformed(new java.awt.event.ActionEvent(tabs, 0, "navigateNext"));
								assertThat(tabs.getSelectedIndex()).isZero();
								tabs.getActionMap().get("navigatePrevious")
										.actionPerformed(new java.awt.event.ActionEvent(tabs, 0, "navigatePrevious"));
								dialog.getRootPane().getDefaultButton().doClick();
							});
							assertThat(refund.getSelectedPayments()).singleElement().satisfies(payment -> {
								assertThat(payment.getName()).isEqualTo("debt");
								assertThat(payment.getTotal()).isEqualTo(-20);
							});
							show(refund, -150, customer, dialog -> {
								var tabs = find(dialog, JTabbedPane.class);
								var apply = find((Container) tabs.getSelectedComponent(), javax.swing.JButton.class);
								apply.doClick();
								assertThat(tabs.getSelectedIndex()).isZero();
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
							for (var noDebt : new com.openbravo.pos.customers.CustomerInfoExt[]{null,
									new com.openbravo.pos.customers.CustomerInfoExt("none")})
								show(refund, -20, noDebt, dialog -> {
									assertThat(find(dialog, JTabbedPane.class).getTabCount()).isEqualTo(3);
									dialog.getRootPane().getDefaultButton().doClick();
								});
						} finally {
							refund.dispose();
							refund.getOwner().dispose();
						}
					});
				}
			}
		} finally {
			javax.swing.UIManager.setLookAndFeel(theme);
			AppLocal.setLocale(before);
			session.close();
		}
	}

	private static void show(JPaymentSelect selector, double total,
			com.openbravo.pos.customers.CustomerInfoExt customer, java.util.function.Consumer<JPaymentSelect> action) {
		var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
		var timer = new javax.swing.Timer(100, event -> {
			try {
				assertPaymentLayout(selector);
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
			accepted = selector.showDialog(total, customer);
		} finally {
			timer.stop();
		}
		if (failure.get() != null)
			throw new AssertionError(failure.get());
		assertThat(accepted).isTrue();
	}

	private static javax.swing.JButton button(Container root, String text) {
		for (Component child : root.getComponents()) {
			if (child instanceof javax.swing.JButton button && text.equals(button.getText()))
				return button;
			if (child instanceof Container container) {
				var found = button(container, text);
				if (found != null)
					return found;
			}
		}
		return null;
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
