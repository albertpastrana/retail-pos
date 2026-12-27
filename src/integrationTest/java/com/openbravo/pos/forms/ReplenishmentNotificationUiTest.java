package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.DataLogicCustomers;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.inventory.ReplenishmentEntry;
import com.openbravo.pos.inventory.ReplenishmentPanel;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class ReplenishmentNotificationUiTest {
	@Test
	void notificationActionsCountsAndTranslatedLayouts() throws Exception {
		Locale originalLocale = Locale.getDefault();
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		String originalScale = System.getProperty("flatlaf.uiScale");
		String url = "jdbc:derby:memory:notificationUI" + UUID.randomUUID() + ";create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			ReplenishmentEntry entry = new ReplenishmentEntry();
			entry.manualDescription = "Encàrrec de prova";
			entry.customerId = "notification-customer";
			entry.customerName = "Montserrat Ferrer";
			entry.createdBy = "2";
			data.add(entry);
			data.updateStatus(entry.id, "RECEIVED", "2");
			AppUser user = new AppUser("2", "Marta", null, null, AppUser.ROLE_SELLER, null);
			AppUserView view = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> {
						if ("getAppUserView".equals(method.getName()))
							return view;
						if ("getBean".equals(method.getName())) {
							if (args[0] == DataLogicReplenishment.class)
								return data;
							if (args[0] == DataLogicSales.class)
								return new DataLogicSales();
							if (args[0] == DataLogicCustomers.class)
								return new DataLogicCustomers();
							throw new BeanFactoryException();
						}
						return null;
					});
			RetailPOSTheme.registerDefaultsSource();
			Path screenshots = Path.of("build/reports/replenishment-screenshots");
			Files.createDirectories(screenshots);
			for (String scale : new String[]{"1.0", "1.25", "1.5", "2.0"}) {
				System.setProperty("flatlaf.uiScale", scale);
				resetScale();
				for (LookAndFeel theme : new LookAndFeel[]{new FlatLightLaf(), new FlatDarkLaf()}) {
					UIManager.setLookAndFeel(theme);
					RetailPOSTheme.applyFonts();
					for (String language : new String[]{"en", "es", "ca"}) {
						AppLocal.setLocale(Locale.forLanguageTag(language));
						for (boolean admin : new boolean[]{false, true}) {
							user.setAdministrationMode(admin);
							SwingUtilities.invokeAndWait(() -> {
								try {
									ReplenishmentPanel panel = new ReplenishmentPanel();
									panel.init(app);
									panel.activate();
									JTable table = field(panel, "table", JTable.class);
									Map<String, JToggleButton> filters = field(panel, "statusButtons", Map.class);
									filters.get("AWAITING_NOTIFICATION").doClick();
									assertEquals(1, table.getRowCount());
									table.setRowSelectionInterval(0, 0);
									JButton action = field(panel, "notifyCustomer", JButton.class);
									JTextArea details = field(panel, "detailNotification", JTextArea.class);
									JTextArea note = field(panel, "detailNote", JTextArea.class);
									assertTrue(action.isEnabled());
									assertTrue(action.isFocusable());
									assertNotNull(action.getInputMap(JComponent.WHEN_FOCUSED)
											.get(KeyStroke.getKeyStroke("ENTER")));
									note.setText("Unsaved note");
									assertFalse(action.isEnabled(), "Notification must not discard unsaved changes");
									field(panel, "detailUndo", JButton.class).doClick();
									assertTrue(action.isEnabled());
									for (int width : new int[]{980, 1200, 1440}) {
										panel.setSize(width, 750);
										for (int pass = 0; pass < 5; pass++)
											layout(panel);
										assertFits(action);
										JToggleButton tab = filters.get("AWAITING_NOTIFICATION");
										assertTrue(((JViewport) tab.getParent().getParent()).getViewRect().contains(
												tab.getBounds()), "Selected notification filter stays visible");
									}
									action.doClick();
									assertEquals(0, table.getRowCount(), "Notified orders leave this filter");
									assertTrue(filters.get("AWAITING_NOTIFICATION").getText().endsWith("(0)"));
									filters.get("AWAITING_PICKUP").doClick();
									assertEquals(1, table.getRowCount(), "Notification does not deliver the order");
									table.setRowSelectionInterval(0, 0);
									assertTrue(details.getText().contains("\n"));
									assertTrue(details.getText().matches("(?s).*\\d{2}/\\d{2}/\\d{2} \\d{2}:\\d{2}.*"));
									for (int pass = 0; pass < 5; pass++)
										layout(panel);
									assertFits(action);
									int product = table.convertColumnIndexToView(1);
									int customer = table.convertColumnIndexToView(2);
									int column = customer < 0 ? product : customer;
									Component renderer = table.prepareRenderer(table.getCellRenderer(0, column), 0,
											column);
									assertTrue(containsLabel(renderer, AppLocal.getIntString("Replenishment.Notified")),
											"Both compact and full lists show notification");
									if ("1.0".equals(scale) && !admin) {
										BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(),
												BufferedImage.TYPE_INT_RGB);
										var graphics = image.createGraphics();
										panel.paint(graphics);
										graphics.dispose();
										ImageIO.write(image, "png",
												screenshots.resolve(
														"notification-" + language + "-" + theme.getName() + ".png")
														.toFile());
									}
									action.doClick();
									assertTrue(filters.get("AWAITING_NOTIFICATION").getText().endsWith("(1)"));
									assertEquals(AppLocal.getIntString("Replenishment.AwaitingNotification"),
											details.getText());
									panel.deactivate();
								} catch (Exception ex) {
									throw new AssertionError(ex);
								}
							});
						}
					}
				}
			}
		} finally {
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			resetScale();
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
			RetailPOSTheme.applyFonts();
			session.close();
			java.sql.SQLException dropped = assertThrows(java.sql.SQLException.class,
					() -> java.sql.DriverManager.getConnection(url.replace(";create=true", ";drop=true")));
			assertEquals("08006", dropped.getSQLState());
		}
	}

	private static void assertFits(JButton action) {
		assertTrue(action.isVisible());
		assertTrue(action.getHeight() >= UIScale.scale(48), "Notification touch target");
		int needed = action.getFontMetrics(action.getFont()).stringWidth(action.getText()) + action.getInsets().left
				+ action.getInsets().right;
		assertTrue(action.getWidth() >= needed, action.getText() + ": " + action.getWidth() + " < " + needed);
		JViewport viewport = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, action);
		java.awt.Rectangle bounds = SwingUtilities.convertRectangle(action.getParent(), action.getBounds(),
				viewport.getView());
		assertTrue(bounds.x >= 0 && bounds.x + bounds.width <= viewport.getExtentSize().width,
				"Notification action must fit the visible detail viewport");
	}
	private static boolean containsLabel(Component component, String prefix) {
		if (component instanceof JLabel label && label.isVisible() && label.getText() != null
				&& label.getText().startsWith(prefix))
			return true;
		if (component instanceof Container root)
			for (Component child : root.getComponents())
				if (containsLabel(child, prefix))
					return true;
		return false;
	}
	private static void resetScale() throws Exception {
		var method = UIScale.class.getDeclaredMethod("tests_uninitialize");
		method.setAccessible(true);
		method.invoke(null);
	}
	private static <T> T field(Object target, String name, Class<T> type) throws Exception {
		var field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return type.cast(field.get(target));
	}
	private static void layout(Container root) {
		root.doLayout();
		for (Component child : root.getComponents())
			if (child instanceof Container container)
				layout(container);
	}
}
