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
			AppUser user = new AppUser("0", "Administrator", "", null, "0", null);
			user.fillPermissions(system);
			AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class}, (proxy, method, args) -> user);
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
						case "getBean" -> args[0] == DataLogicSystem.class ? system : sales;
						case "getAppUserView" -> userView;
						case "getSession" -> session;
						case "getProperties" -> config;
						case "getActiveCashIndex" -> "visit-cash";
						case "getInventoryLocation" -> "0";
						default -> null;
					});
			com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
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
		}
		assertThat(confirm.isEnabled()).isTrue();
		assertThat(components(dialog, JLabel.class).stream().map(JLabel::getText))
				.contains(text("returned") + ": " + CustomerAccountPrint.amount(new java.math.BigDecimal("150")));
		if (mode == 3) {
			JComboBox excess = choices.stream().filter(c -> text("voucher").equals(c.getItemAt(0))).findFirst()
					.orElseThrow();
			assertThat(excess.isShowing()).isTrue();
			assertThat(excess.getSelectedIndex()).isZero();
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
		Timer authorizer = new Timer(100, event -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog authorization && authorization.isShowing()
						&& AppLocal.getIntString("title.supervisorauthorization").equals(authorization.getTitle())) {
					prompts.incrementAndGet();
					authorization.getRootPane().getDefaultButton().doClick();
				}
		});
		authorizer.start();
		try {
			confirm.doClick();
		} finally {
			authorizer.stop();
		}
		assertThat(prompts.get()).isEqualTo(mode == 3 ? 1 : 0);
	}
	private static String text(String key) {
		return AppLocal.getIntString("customer.visit." + key);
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
