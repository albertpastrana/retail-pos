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
				assertTrue(labelText(named(panel, "receiving.customerOrders", JPanel.class))
						.contains(AppLocal.getIntString("receiving.customerOrdersFailed")));
				var actions = StockReceivingPanel.class.getDeclaredMethod("drawActions", int.class, int.class);
				actions.setAccessible(true);
				actions.invoke(panel, 0, 0);
				assertFalse(named(panel, "receiving.post", JButton.class).isEnabled());
				var reviewing = StockReceivingPanel.class.getDeclaredField("reviewing");
				reviewing.setAccessible(true);
				reviewing.set(panel, false);
				refresh.invoke(panel);
				var selection = StockReceivingPanel.class.getDeclaredMethod("updateSelection");
				selection.setAccessible(true);
				selection.invoke(panel);
				actions.invoke(panel, 0, 0);
				JPanel live = named(panel, "receiving.liveOrders", JPanel.class);
				assertTrue(live.isVisible());
				assertTrue(labelText(live).contains(AppLocal.getIntString("receiving.customerOrdersUnavailable")));
				assertEquals(AppLocal.getIntString("receiving.customerOrdersScanFailed"),
						named(panel, "receiving.liveOrders.details", JTextArea.class).getText());
				assertFalse(named(panel, "receiving.customerOrders", JPanel.class).isVisible());
			} catch (Exception ex) {
				throw new RuntimeException(ex);
			}
		});
	}

	@Test
	void reviewCardsOfferWhatsAppAndExplicitDraftMarksAlsoForPendingCustomerOrders() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			java.util.Set<String> marked = new java.util.HashSet<>();
			List<List<StockSessionRepository.CustomerOrderPreview>> opened = new ArrayList<>();
			ReceiptOrderReviewPanel cards = new ReceiptOrderReviewPanel(opened::add, (orders, value) -> {
				for (var order : orders)
					if (value)
						marked.add(order.id());
					else
						marked.remove(order.id());
			});
			var orders = List.of(reviewOrder("1", "Anna", "PENDING", true, "612345678"),
					reviewOrder("2", "Anna", "ORDERED", true, "612345678"),
					reviewOrder("3", "Other", "PENDING", false, "712345678"),
					reviewOrder("4", "No phone", "PENDING", true, null));
			var pending = List.of(
					new StockSessionRepository.PendingCustomerOrder("other-anna", "customer-Anna",
							"REF-OTHER · Pijama pendent", 2),
					new StockSessionRepository.PendingCustomerOrder("uncovered", "customer-Other", "No covered order",
							1));
			cards.setOrders(orders, marked, pending);
			assertNoTextComponents(cards);
			assertTrue(labelText(cards).contains("3 × "));
			assertTrue(labelText(cards).contains("2 × REF-OTHER · Pijama pendent"));
			assertNotNull(named(cards, "receiving.order.pending.0", JLabel.class));
			assertNull(find(cards, "receiving.order.pending.1", JLabel.class));
			assertNull(find(cards, "receiving.order.pending.2", JLabel.class));
			JButton whatsapp = named(cards, "receiving.order.whatsapp.0", JButton.class);
			JCheckBox notified = named(cards, "receiving.order.notified.0", JCheckBox.class);
			assertTrue(whatsapp.isEnabled());
			assertFalse(notified.isSelected());
			whatsapp.doClick();
			assertEquals(List.of(orders.subList(0, 2)), opened);
			assertTrue(marked.isEmpty(), "Browser handoff never records or stages a notification");
			notified.doClick();
			assertEquals(java.util.Set.of("1", "2"), marked);
			cards.setOrders(orders, marked);
			assertTrue(named(cards, "receiving.order.notified.0", JCheckBox.class).isSelected());
			named(cards, "receiving.order.notified.0", JCheckBox.class).doClick();
			assertTrue(marked.isEmpty());
			assertFalse(named(cards, "receiving.order.whatsapp.1", JButton.class).isEnabled());
			assertFalse(named(cards, "receiving.order.notified.1", JCheckBox.class).isEnabled());
			assertFalse(named(cards, "receiving.order.whatsapp.2", JButton.class).isEnabled());
			assertTrue(named(cards, "receiving.order.notified.2", JCheckBox.class).isEnabled(),
					"An external phone call can be explicitly recorded");
			assertFalse(labelText(cards).contains(AppLocal.getIntString("receiving.otherPendingOrders")),
					"A subsequent refresh without pending requests clears the notice");
		});
	}

	@Test
	void handoffNeverMarksAndOnlyExplicitConfirmationMarksTheDisplayedCustomer() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				MemoryData data = new MemoryData();
				data.entries.get(0).quantity = 3;
				List<String> opened = new ArrayList<>();
				String text = "Ja és aquí!\nGràcies & fins aviat + 100% ☺ 🤗";
				ReceiptNotificationsPanel panel = new ReceiptNotificationsPanel(data, List.of("1", "2", "3"), "2",
						() -> text,
						(phone, message) -> opened.add(CustomerWhatsApp.linkFor(phone, message).toString()));
				JTable table = named(panel, "pickup.receipt.customers", JTable.class);
				JButton whatsapp = named(panel, "pickup.receipt.whatsapp", JButton.class);
				JButton mark = named(panel, "pickup.receipt.notify", JButton.class);
				assertEquals(2, table.getRowCount());
				assertEquals(2, table.getValueAt(0, 2));
				assertTrue(named(panel, "pickup.receipt.details", JTextArea.class).getText().contains("3 × "));
				whatsapp.doClick();
				assertEquals(1, opened.size());
				assertTrue(opened.get(0).startsWith("https://api.whatsapp.com/send?phone=34612345678&text="));
				assertEquals(text, URLDecoder.decode(opened.get(0).split("&text=", 2)[1], StandardCharsets.UTF_8));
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
								assertLiveReceiptLayout(language, dark, scale);
								JPanel notice = named(receiving, "receiving.customerOrders", JPanel.class);
								assertFalse(notice.isVisible());
								var showReview = StockReceivingPanel.class.getDeclaredMethod("showReviewOrders",
										List.class);
								showReview.setAccessible(true);
								setReceivingField(receiving, "pendingCustomerOrders",
										List.of(new StockSessionRepository.PendingCustomerOrder("pending",
												"customer-Montserrat Ferrer", "REF-OTHER · Pijama pendent", 2)));
								showReview.invoke(receiving,
										List.of(reviewOrder("1", "Montserrat Ferrer", "PENDING", true, "612345678"),
												reviewOrder("2", "Anna", "PENDING", false, null),
												reviewOrder("3", "Joana", "ORDERED", false, "712345678")));
								assertTrue(notice.isVisible(), "Alert is available before posting");
								notice.setSize(640, 430);
								layout(notice);
								assertNoTextComponents(notice);
								String reviewDetails = labelText(notice);
								for (String key : new String[]{"receiving.customerOrderIncluded",
										"receiving.customerOrderShort"})
									assertTrue(reviewDetails.contains(AppLocal.getIntString(key)));
								assertTrue(reviewDetails.contains("Montserrat Ferrer"));
								assertTrue(
										reviewDetails.contains(AppLocal.getIntString("receiving.otherPendingOrders")));
								assertTrue(reviewDetails.contains("2 × REF-OTHER · Pijama pendent"));
								for (int width : new int[]{600, 980}) {
									notice.setSize(com.formdev.flatlaf.util.UIScale.scale(width),
											com.formdev.flatlaf.util.UIScale.scale(700));
									for (int pass = 0; pass < 4; pass++)
										layout(notice);
									JLabel warning = named(notice, "receiving.order.pending.0", JLabel.class);
									assertTrue(warning.getWidth() >= warning.getPreferredSize().width,
											language + " " + scale + " pending notice");
								}
								JButton reviewWhatsApp = named(notice, "receiving.order.whatsapp.0", JButton.class);
								assertTrue(reviewWhatsApp.isEnabled());
								assertTrue(reviewWhatsApp.getWidth() >= reviewWhatsApp
										.getFontMetrics(reviewWhatsApp.getFont()).stringWidth(reviewWhatsApp.getText())
										+ reviewWhatsApp.getInsets().left + reviewWhatsApp.getInsets().right);
								JLabel title = (JLabel) notice.getComponent(0);
								assertTrue(title.getWidth() >= title.getPreferredSize().width);
								if (scale.equals("1") || scale.equals("2")) {
									Path dir = Path.of("build/reports/receipt-notifications");
									Files.createDirectories(dir);
									BufferedImage reviewImage = new BufferedImage(notice.getWidth(), notice.getHeight(),
											BufferedImage.TYPE_INT_RGB);
									var reviewGraphics = reviewImage.createGraphics();
									notice.printAll(reviewGraphics);
									reviewGraphics.dispose();
									ImageIO.write(reviewImage, "png",
											dir.resolve(language + "-" + dark + "-" + scale + "-review-cards.png")
													.toFile());
								}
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

	private static void assertLiveReceiptLayout(String language, boolean dark, String scale) throws Exception {
		assertTrue(com.openbravo.pos.util.PosIcons.bookmark().hasFound());
		StockReceivingPanel panel = new StockReceivingPanel();
		StockSessionRepository.Line line = new StockSessionRepository.Line();
		line.id = "line";
		line.product = "product";
		line.name = "Samarreta blava · M";
		line.barcode = "8437008291043";
		line.units = 1;
		StockSessionRepository.Line other = new StockSessionRepository.Line();
		other.id = "other-line";
		other.product = "other-product";
		other.name = line.name; // Names alone must never associate an order.
		var session = new StockSessionRepository.Session();
		session.id = "receipt";
		session.supplier = "Comercial Segre";
		session.note = "A-24/3318";
		session.started = new java.sql.Timestamp(System.currentTimeMillis());
		setReceivingField(panel, "session", session);
		setReceivingField(panel, "lines", List.of(line, other));
		setReceivingField(panel, "customerOrders",
				List.of(new StockSessionRepository.CustomerOrderPreview("1", line.name, "Montserrat Ferrer", "ORDERED",
						true, "customer-1", null, session.started, 1, line.product, "Guardar a part · talla M"),
						new StockSessionRepository.CustomerOrderPreview("2", line.name, "Anna", "PENDING", false,
								"customer-2", null, session.started, 3, line.product,
								"<html>Nota llarga amb & caràcters especials, sense interpretar com a HTML.")));
		JTable table = (JTable) receivingField(panel, "table");
		var model = (javax.swing.table.DefaultTableModel) table.getModel();
		model.addRow(new Object[]{false, line.name, line.barcode, "12", "1", "0", "1"});
		model.addRow(new Object[]{false, other.name, "", "", "1", "0", "1"});
		table.setRowSelectionInterval(0, 0);
		var actions = StockReceivingPanel.class.getDeclaredMethod("drawActions", int.class, int.class);
		actions.setAccessible(true);
		actions.invoke(panel, 0, 2);
		JPanel live = named(panel, "receiving.liveOrders", JPanel.class);
		JTextArea details = named(panel, "receiving.liveOrders.details", JTextArea.class);
		assertTrue(live.isVisible());
		assertTrue(details.getText().contains("Montserrat Ferrer"));
		assertTrue(details.getText().contains("Anna"));
		assertTrue(details.getText().contains("3 × Anna"));
		assertTrue(details.getText().contains("<html>Nota"));
		assertTrue(details.getText().contains(AppLocal.getIntString("receiving.customerOrderShort")));
		assertFalse(details.isFocusable());
		assertFalse(details.isEditable());
		assertEquals(2, live.getComponentCount(), "Scan-time notice offers no notification/contact actions");
		for (int width : new int[]{600, 980}) {
			panel.setSize(com.formdev.flatlaf.util.UIScale.scale(width), com.formdev.flatlaf.util.UIScale.scale(700));
			for (int pass = 0; pass < 6; pass++)
				layout(panel);
			JLabel title = (JLabel) receivingField(panel, "liveOrdersTitle");
			assertTrue(title.getWidth() >= title.getPreferredSize().width,
					language + " " + dark + " " + scale + " " + width + " live title clipped");
			assertTrue(details.getWidth() > 0);
			assertTrue(details.getHeight() >= details.getPreferredSize().height,
					language + " " + dark + " " + scale + " " + width + " wrapped notes clipped");
			JPanel cell = (JPanel) table.prepareRenderer(table.getCellRenderer(0, 1), 0, 1);
			JLabel badge = (JLabel) cell.getComponent(1);
			assertNotNull(badge.getIcon());
			assertTrue(labelText(cell).contains(AppLocal.getIntString("receiving.customerOrderBadge")));
			assertTrue(cell.getPreferredSize().height <= table.getRowHeight(),
					language + " " + scale + " order badge clipped vertically");
			assertTrue(cell.getComponent(0).getHeight() > 0,
					"Renderer lays out the product name during table painting");
			assertTrue(badge.getHeight() >= badge.getPreferredSize().height);
			assertTrue(badge.getWidth() >= badge.getPreferredSize().width,
					language + " " + scale + " order badge clipped horizontally");
			if (language.equals("ca") && (scale.equals("1") || scale.equals("2"))) {
				Path dir = Path.of("build/reports/receiving-live-orders");
				Files.createDirectories(dir);
				BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(),
						BufferedImage.TYPE_INT_RGB);
				var graphics = image.createGraphics();
				panel.printAll(graphics);
				graphics.dispose();
				ImageIO.write(image, "png",
						dir.resolve(language + "-" + dark + "-" + scale + "-" + width + ".png").toFile());
			}
		}
		table.setRowSelectionInterval(1, 1);
		assertFalse(live.isVisible());
		assertEquals("", details.getText());
		assertNull(((JLabel) table.prepareRenderer(table.getCellRenderer(1, 1), 1, 1)).getIcon(),
				"Same-name products cannot inherit an order icon");
		table.setRowSelectionInterval(0, 0);
		assertTrue(live.isVisible());
		setReceivingField(panel, "reviewing", true);
		var selection = StockReceivingPanel.class.getDeclaredMethod("updateSelection");
		selection.setAccessible(true);
		selection.invoke(panel);
		assertFalse(live.isVisible(), "Review keeps its existing dedicated customer cards");
	}

	private static Object receivingField(StockReceivingPanel panel, String name) throws Exception {
		var field = StockReceivingPanel.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(panel);
	}

	private static void setReceivingField(StockReceivingPanel panel, String name, Object value) throws Exception {
		var field = StockReceivingPanel.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(panel, value);
	}

	private static StockSessionRepository.CustomerOrderPreview reviewOrder(String id, String customer, String status,
			boolean included, String phone) {
		return new StockSessionRepository.CustomerOrderPreview(id, "Samarreta blava · M", customer, status, included,
				"customer-" + customer, phone, new java.sql.Timestamp(3000), 3, "product", null);
	}

	private static void assertNoTextComponents(Container root) {
		for (Component child : root.getComponents()) {
			assertFalse(child instanceof javax.swing.text.JTextComponent,
					"Receipt review must use labels, not selectable text fields");
			if (child instanceof Container container)
				assertNoTextComponents(container);
		}
	}

	private static String labelText(Container root) {
		StringBuilder text = new StringBuilder();
		for (Component child : root.getComponents()) {
			if (child instanceof JLabel label)
				text.append(label.getText()).append('\n');
			if (child instanceof Container container)
				text.append(labelText(container));
		}
		return text.toString();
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
