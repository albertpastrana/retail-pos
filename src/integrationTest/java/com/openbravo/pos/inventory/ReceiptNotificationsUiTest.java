package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.basic.BasicException;
import com.openbravo.pos.config.JPanelConfigNotifications;
import com.openbravo.pos.customers.CustomerWhatsApp;
import com.openbravo.pos.forms.AppConfig;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class ReceiptNotificationsUiTest {
	@Test
	void failedReviewLookupIsVisibleAndCannotConfirmBlindly() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				java.sql.Connection offline = (java.sql.Connection) java.lang.reflect.Proxy.newProxyInstance(
						getClass().getClassLoader(), new Class<?>[]{java.sql.Connection.class},
						(proxy, method, args) -> {
							throw new java.sql.SQLException("offline");
						});
				StockReceivingPanel panel = new StockReceivingPanel();
				StockSessionRepository.Line line = new StockSessionRepository.Line();
				line.product = "product";
				line.units = 1;
				var fields = java.util.Map.of("repository", new StockSessionRepository(offline), "session",
						new StockSessionRepository.Session(), "lines", List.of(line), "reviewing", true);
				for (var value : fields.entrySet()) {
					var field = StockReceivingPanel.class.getDeclaredField(value.getKey());
					field.setAccessible(true);
					field.set(panel, value.getValue());
				}
				var refresh = StockReceivingPanel.class.getDeclaredMethod("refreshReviewOrders");
				refresh.setAccessible(true);
				refresh.invoke(panel);
				assertTrue(named(panel, "receiving.customerOrders", JPanel.class).isVisible());
				assertEquals(AppLocal.getIntString("receiving.customerOrdersFailed"),
						named(panel, "receiving.customerOrders.details", JTextArea.class).getText());
				var actions = StockReceivingPanel.class.getDeclaredMethod("drawActions", int.class, int.class);
				actions.setAccessible(true);
				actions.invoke(panel, 0, 0);
				assertFalse(named(panel, "receiving.post", JButton.class).isEnabled());
			} catch (Exception ex) {
				throw new RuntimeException(ex);
			}
		});
	}

	@Test
	void handoffNeverMarksAndOnlyExplicitConfirmationMarksTheDisplayedCustomer() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				MemoryData data = new MemoryData();
				List<String> opened = new ArrayList<>();
				String text = "Ja és aquí!\nGràcies & fins aviat + 100% ☺";
				ReceiptNotificationsPanel panel = new ReceiptNotificationsPanel(data, List.of("1", "2", "3"), "2",
						() -> text,
						(phone, message) -> opened.add(CustomerWhatsApp.linkFor(phone, message).toString()));
				JTable table = named(panel, "pickup.receipt.customers", JTable.class);
				JButton whatsapp = named(panel, "pickup.receipt.whatsapp", JButton.class);
				JButton mark = named(panel, "pickup.receipt.notify", JButton.class);
				assertEquals(2, table.getRowCount());
				assertEquals(2, table.getValueAt(0, 2));
				whatsapp.doClick();
				assertEquals(1, opened.size());
				assertEquals(text, URLDecoder.decode(opened.get(0).split("\\?text=")[1], StandardCharsets.UTF_8));
				assertEquals(0, data.marked);
				assertTrue(mark.isEnabled());
				mark.doClick();
				assertEquals(2, data.marked);
				assertFalse(mark.isEnabled());
				assertTrue(named(panel, "pickup.receipt.details", JTextArea.class).getText().contains("2"));
				table.setRowSelectionInterval(1, 1);
				assertFalse(whatsapp.isEnabled());
				assertTrue(whatsapp.getToolTipText().contains(AppLocal.getIntString("pickup.receipt.missingPhone")));
				assertTrue(mark.isEnabled(), "A phone call can still be recorded");
				data.failMark = true;
				mark.doClick();
				assertEquals(2, data.marked);
				assertTrue(mark.isEnabled());
				assertEquals(AppLocal.getIntString("Replenishment.NotificationChanged"),
						named(panel, "pickup.receipt.feedback", JTextArea.class).getText());
				assertNull(CustomerWhatsApp.linkFor("123", text));
				assertEquals(CustomerWhatsApp.linkFor("612345678"), CustomerWhatsApp.linkFor("612345678", ""));
			} catch (Exception ex) {
				throw new RuntimeException(ex);
			}
		});
	}

	@Test
	void messageFailureEmptyStateAndPhoneChangesDoNotMisreportNotification() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				MemoryData data = new MemoryData();
				List<String> phones = new ArrayList<>();
				ReceiptNotificationsPanel panel = new ReceiptNotificationsPanel(data, List.of("1", "2", "3"), "2",
						() -> {
							throw new java.sql.SQLException("offline");
						}, (phone, text) -> phones.add(phone));
				JButton whatsapp = named(panel, "pickup.receipt.whatsapp", JButton.class);
				whatsapp.doClick();
				assertEquals(0, data.marked);
				assertTrue(phones.isEmpty());
				assertEquals(AppLocal.getIntString("pickup.receipt.messageFailed"),
						named(panel, "pickup.receipt.feedback", JTextArea.class).getText());
				data.entries.get(0).customerPhone = "bad";
				whatsapp.doClick();
				assertFalse(whatsapp.isEnabled());
				data.entries.clear();
				ReceiptNotificationsPanel empty = new ReceiptNotificationsPanel(data, List.of(), "2", () -> "",
						(phone, text) -> fail("No recipient"));
				assertFalse(named(empty, "pickup.receipt.notify", JButton.class).isEnabled());
				assertFalse(named(empty, "pickup.receipt.whatsapp", JButton.class).isEnabled());
				assertEquals(0, named(empty, "pickup.receipt.customers", JTable.class).getRowCount());
			} catch (Exception ex) {
				throw new RuntimeException(ex);
			}
		});
	}

	@Test
	void translatedWorklistAndSharedMessageConfigurationFitBothThemesAndSupportedScales() throws Exception {
		Locale original = Locale.getDefault();
		LookAndFeel theme = UIManager.getLookAndFeel();
		String originalScale = System.getProperty("flatlaf.uiScale");
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					for (String scale : new String[]{"1", "1.25", "1.5", "2"}) {
						System.setProperty("flatlaf.uiScale", scale);
						resetScale();
						for (boolean dark : new boolean[]{false, true}) {
							UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
							RetailPOSTheme.applyFonts();
							assertEquals(Float.parseFloat(scale),
									com.formdev.flatlaf.util.UIScale.getUserScaleFactor());
							for (String language : new String[]{"en", "es", "ca"}) {
								AppLocal.setLocale(Locale.forLanguageTag(language));
								var panel = new ReceiptNotificationsPanel(new MemoryData(), List.of("1", "2", "3"), "2",
										() -> "Hello", (phone, text) -> {
										});
								for (int width : new int[]{640, 980}) {
									panel.setSize(width, 720);
									for (int pass = 0; pass < 4; pass++)
										layout(panel);
									for (String name : new String[]{"whatsapp", "notify", "close"}) {
										JButton button = named(panel, "pickup.receipt." + name, JButton.class);
										assertTrue(button.isFocusable());
										assertNotNull(button.getInputMap().get(KeyStroke.getKeyStroke("ENTER")));
										assertTrue(button.getHeight() >= 48);
										assertTrue(
												button.getFontMetrics(button.getFont()).stringWidth(button.getText())
														+ button.getInsets().left
														+ button.getInsets().right <= button.getWidth(),
												language + " " + scale + " " + name);
										assertTrue(panel.getBounds().contains(SwingUtilities
												.convertRectangle(button.getParent(), button.getBounds(), panel)));
									}
								}
								JPanelConfigNotifications config = new JPanelConfigNotifications();
								config.setSize(640, 300);
								for (int pass = 0; pass < 4; pass++)
									layout(config);
								for (Component child : config.getComponents())
									assertTrue(config.getBounds().contains(child.getBounds()));
								var constructor = AppConfig.class.getDeclaredConstructor();
								constructor.setAccessible(true);
								AppConfig values = constructor.newInstance();
								config.loadProperties(values);
								JTextArea message = named(config, "pickup.config.message", JTextArea.class);
								assertTrue(message.getParent().getWidth() > 0);
								assertFalse(config.hasChanged());
								message.setText("Hola!\nJa tenim el teu encàrrec.");
								assertTrue(config.hasChanged());
								config.saveProperties(values);
								config.loadProperties(values);
								assertEquals("Hola!\nJa tenim el teu encàrrec.", message.getText());
								assertFalse(config.hasChanged());
								config.setAvailable(false);
								assertFalse(message.isEnabled());
								config.setAvailable(true);
								assertTrue(message.isEnabled());
								StockReceivingPanel receiving = new StockReceivingPanel();
								JPanel notice = named(receiving, "receiving.customerOrders", JPanel.class);
								assertFalse(notice.isVisible());
								var showReview = StockReceivingPanel.class.getDeclaredMethod("showReviewOrders",
										List.class);
								showReview.setAccessible(true);
								showReview.invoke(receiving,
										List.of(new StockSessionRepository.CustomerOrderPreview("1",
												"Samarreta blava · M", "Montserrat Ferrer", "ORDERED", true),
												new StockSessionRepository.CustomerOrderPreview("2",
														"Samarreta blava · M", "Anna", "PENDING", false),
												new StockSessionRepository.CustomerOrderPreview("3",
														"Samarreta blava · M", "Joana", "ORDERED", false)));
								assertTrue(notice.isVisible(), "Alert is available before posting");
								notice.setSize(640, 230);
								layout(notice);
								JTextArea reviewDetails = named(notice, "receiving.customerOrders.details",
										JTextArea.class);
								assertFalse(reviewDetails.isEditable());
								for (String key : new String[]{"receiving.customerOrderIncluded",
										"receiving.customerOrderPending", "receiving.customerOrderShort"})
									assertTrue(reviewDetails.getText().contains(AppLocal.getIntString(key)));
								assertTrue(reviewDetails.getText().contains("Montserrat Ferrer"));
								JLabel title = (JLabel) notice.getComponent(0);
								assertTrue(title.getWidth() >= title.getPreferredSize().width);
								showReview.invoke(receiving, List.of());
								assertFalse(notice.isVisible());
								if (scale.equals("1") || scale.equals("2")) {
									Path dir = Path.of("build/reports/receipt-notifications");
									Files.createDirectories(dir);
									BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(),
											BufferedImage.TYPE_INT_RGB);
									var graphics = image.createGraphics();
									panel.printAll(graphics);
									graphics.dispose();
									ImageIO.write(image, "png",
											dir.resolve(language + "-" + dark + "-" + scale + ".png").toFile());
								}
							}
						}
					}
				} catch (Exception ex) {
					throw new RuntimeException(ex);
				}
			});
		} finally {
			AppLocal.setLocale(original);
			UIManager.setLookAndFeel(theme);
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			resetScale();
		}
	}

	private static void resetScale() throws Exception {
		var reset = com.formdev.flatlaf.util.UIScale.class.getDeclaredMethod("tests_uninitialize");
		reset.setAccessible(true);
		reset.invoke(null);
	}

	private static void layout(Container container) {
		container.doLayout();
		for (Component child : container.getComponents())
			if (child instanceof Container nested)
				layout(nested);
	}

	private static <T extends Component> T named(Container root, String name, Class<T> type) {
		for (Component child : root.getComponents()) {
			if (name.equals(child.getName()))
				return type.cast(child);
			if (child instanceof Container container) {
				T match = find(container, name, type);
				if (match != null)
					return match;
			}
		}
		throw new AssertionError("Missing " + name);
	}

	private static <T extends Component> T find(Container root, String name, Class<T> type) {
		for (Component child : root.getComponents()) {
			if (name.equals(child.getName()))
				return type.cast(child);
			if (child instanceof Container nested) {
				T match = find(nested, name, type);
				if (match != null)
					return match;
			}
		}
		return null;
	}

	private static final class MemoryData extends DataLogicReplenishment {
		final List<ReplenishmentEntry> entries = new ArrayList<>();
		int marked;
		boolean failMark;

		MemoryData() {
			for (int i = 1; i <= 3; i++) {
				ReplenishmentEntry entry = new ReplenishmentEntry();
				entry.id = Integer.toString(i);
				entry.customerId = i < 3 ? "customer" : "other";
				entry.customerName = i < 3 ? "Montserrat Ferrer" : "Client without phone";
				entry.customerPhone = i < 3 ? "612345678" : null;
				entry.status = "RECEIVED";
				entry.name = "Product " + i;
				entry.productId = "product-" + i;
				entries.add(entry);
			}
		}

		@Override
		public List<ReplenishmentEntry> receivedCustomerOrders(List<String> ids) {
			return entries.stream().filter(entry -> ids.contains(entry.id)).toList();
		}

		@Override
		public void notifyCustomerOrders(List<ReplenishmentEntry> group, String user) throws BasicException {
			if (failMark)
				throw new BasicException("stale");
			for (ReplenishmentEntry entry : group) {
				assertNull(entry.notifiedAt);
				entry.notifiedAt = new Date();
				entry.notifierName = user;
				marked++;
			}
		}
	}
}
