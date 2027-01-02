package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.customers.DataLogicCustomers;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.inventory.ReplenishmentEntry;
import com.openbravo.pos.inventory.ReplenishmentPanel;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.ticket.ProductInfoExt;
import java.awt.Component;
import java.awt.Container;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

class ReplenishmentDetailActionsTest {
	@RegisterExtension
	final ReplenishmentTestResources resources = new ReplenishmentTestResources();

	@Test
	void fourActionsFitInTheExistingDetailRowAcrossLocalesThemesSizesAndScales() throws Exception {
		Locale previousLocale = Locale.getDefault();
		LookAndFeel previousTheme = UIManager.getLookAndFeel();
		String previousScale = System.getProperty("flatlaf.uiScale");
		var session = resources.openDatabase("jdbc:derby:memory:detailActions" + UUID.randomUUID() + ";create=true");
		var data = new DataLogicReplenishment();
		data.init(session);
		var entry = entry(true, true);
		data.add(entry);
		try {
			RetailPOSTheme.registerDefaultsSource();
			for (String language : List.of("en", "es", "ca"))
				for (boolean dark : List.of(false, true))
					for (String scale : List.of("1.0", "1.25", "1.5", "2.0")) {
						setScale(scale);
						AppLocal.setLocale(Locale.forLanguageTag(language));
						UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
						RetailPOSTheme.applyFonts();
						SwingUtilities.invokeAndWait(() -> {
							try {
								for (boolean admin : List.of(false, true)) {
									var panel = panel(data, false, false, admin);
									field(panel, "table", JTable.class).setRowSelectionInterval(0, 0);
									var next = field(panel, "nextStep", JButton.class);
									var row = (JPanel) next.getParent();
									assertEquals(4, row.getComponentCount());
									for (int width : new int[]{980, 1200, 1470}) {
										panel.setSize(width, 850);
										layout(panel);
										layout(panel);
										layout(panel);
										for (Component child : row.getComponents()) {
											var button = (JButton) child;
											assertEquals("", button.getText());
											assertNotNull(button.getIcon());
											assertTrue(button.isFocusable());
											assertTrue(button.getWidth() >= 48, language + "/" + scale + "/" + width);
											assertTrue(button.getHeight() >= UIScale.scale(48));
											assertEquals(next.getWidth(), button.getWidth());
											assertTrue(row.getVisibleRect().contains(button.getBounds()));
											assertEquals(button.getToolTipText(),
													button.getAccessibleContext().getAccessibleName());
											assertFalse(button.getToolTipText().startsWith("Replenishment."));
											assertNotNull(button.getInputMap(JComponent.WHEN_FOCUSED)
													.get(KeyStroke.getKeyStroke("ENTER")));
											assertNotNull(button.getInputMap(JComponent.WHEN_FOCUSED)
													.get(KeyStroke.getKeyStroke("SPACE")));
										}
										if (width == 980 && scale.equals("1.0")) {
											Path directory = Path.of("build/screenshots/replenishment-detail-actions");
											Files.createDirectories(directory);
											var image = new BufferedImage(panel.getWidth(), panel.getHeight(),
													BufferedImage.TYPE_INT_RGB);
											var graphics = image.createGraphics();
											panel.printAll(graphics);
											graphics.dispose();
											ImageIO.write(image, "png",
													directory.resolve(language + (dark ? "-dark" : "-light")
															+ (admin ? "-admin" : "-sales") + ".png").toFile());
										}
									}
									if (scale.equals("1.0")) {
										setScale("2.0");
										UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
										RetailPOSTheme.applyFonts();
										SwingUtilities.updateComponentTreeUI(panel);
										layout(panel);
										layout(panel);
										layout(panel);
										assertTrue(next.getHeight() >= UIScale.scale(48),
												"Action row follows a live user-scale change");
										setScale(scale);
										UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
										RetailPOSTheme.applyFonts();
									}
								}
							} catch (Exception ex) {
								throw new AssertionError(ex);
							}
						});
					}
		} finally {
			if (previousScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", previousScale);
			resetScale();
			AppLocal.setLocale(previousLocale);
			UIManager.setLookAndFeel(previousTheme);
			RetailPOSTheme.applyFonts();
		}
	}

	@Test
	void newRequestResetsEverythingExceptTheProductAndCopyUsesTheExactBarcode() throws Exception {
		var session = resources.openDatabase("jdbc:derby:memory:detailDraft" + UUID.randomUUID() + ";create=true");
		var data = new DataLogicReplenishment();
		data.init(session);
		var source = entry(true, false);
		source.quantity = 7;
		source.note = "Original note";
		data.add(source);
		var originalClipboard = Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					var panel = panel(data, false, false);
					var table = field(panel, "table", JTable.class);
					table.setRowSelectionInterval(0, 0);
					var copy = field(panel, "copyBarcode", JButton.class);
					copy.getActionMap().get("activate").actionPerformed(null);
					assertEquals("0012345678905",
							Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor));
					assertEquals(AppLocal.getIntString("Replenishment.BarcodeCopied"), copy.getToolTipText());
					var create = field(panel, "newFromProduct", JButton.class);
					create.getActionMap().get("activate").actionPerformed(null);
					assertNull(field(panel, "editingEntry", ReplenishmentEntry.class));
					assertNull(field(panel, "formCustomer", com.openbravo.pos.customers.CustomerInfo.class));
					assertEquals("PENDING", field(panel, "formStatus", String.class));
					assertEquals("0012345678905", field(panel, "formCode", JTextField.class).getText());
					assertEquals("Manual product", field(panel, "formDescription", JTextComponent.class).getText());
					assertEquals("", field(panel, "formNoteArea", JTextArea.class).getText());
					assertEquals("1",
							field(field(panel, "formQuantity", JPanel.class), "value", JTextField.class).getText());
					assertEquals(1, data.list("", "ALL", "ALL").size(), "New request remains unsaved");
					var original = data.customerOrder(source.id);
					assertEquals(7, original.quantity);
					assertEquals("Original note", original.note);
					assertEquals("PENDING", original.status);
					assertEquals("customer", original.customerId);

					table.setRowSelectionInterval(0, 0);
					var saved = field(panel, "editingEntry", ReplenishmentEntry.class);
					saved.productId = "catalogue-product";
					saved.name = "Catalogue product";
					saved.reference = "REF";
					saved.ean = "0009876543210";
					invokeLoadEntry(panel, saved);
					field(panel, "newFromProduct", JButton.class).doClick();
					assertEquals("catalogue-product", field(panel, "formProduct", ProductInfoExt.class).getID());
					assertEquals("0009876543210", field(panel, "formCode", JTextField.class).getText());
					assertNull(field(panel, "formCustomer", com.openbravo.pos.customers.CustomerInfo.class));
				} catch (Exception ex) {
					throw new AssertionError(ex);
				}
			});
		} finally {
			if (originalClipboard != null)
				Toolkit.getDefaultToolkit().getSystemClipboard().setContents(originalClipboard, null);
		}
	}

	@Test
	void ticketActionIsForOrdersInEveryStateAndExplainsOtherRestrictions() throws Exception {
		var session = resources.openDatabase("jdbc:derby:memory:detailEnabled" + UUID.randomUUID() + ";create=true");
		var data = new DataLogicReplenishment();
		data.init(session);
		var entry = entry(true, false);
		data.add(entry);
		SwingUtilities.invokeAndWait(() -> {
			try {
				var panel = panel(data, false, false);
				field(panel, "table", JTable.class).setRowSelectionInterval(0, 0);
				var saved = field(panel, "editingEntry", ReplenishmentEntry.class);
				for (String status : List.of("PENDING", "ORDERED", "RECEIVED", "DELIVERED")) {
					saved.status = status;
					invokeLoadEntry(panel, saved);
					assertTrue(field(panel, "addToTicket", JButton.class).isEnabled(), status);
					assertTrue(field(panel, "nextStep", JButton.class).isVisible());
					assertEquals(!status.equals("DELIVERED"), field(panel, "nextStep", JButton.class).isEnabled());
				}
				field(panel, "detailNote", JTextArea.class).append(" edited");
				assertFalse(field(panel, "addToTicket", JButton.class).isEnabled());
				field(panel, "detailUndo", JButton.class).doClick();
				assertTrue(field(panel, "addToTicket", JButton.class).isEnabled());
				saved.customerId = null;
				saved.ean = null;
				saved.manualEan = null;
				invokeLoadEntry(panel, saved);
				assertFalse(field(panel, "addToTicket", JButton.class).isEnabled());
				assertFalse(field(panel, "copyBarcode", JButton.class).isEnabled());
				assertTrue(field(panel, "newFromProduct", JButton.class).isEnabled());
				for (boolean simple : List.of(false, true)) {
					var restricted = panel(data, simple, !simple);
					field(restricted, "table", JTable.class).setRowSelectionInterval(0, 0);
					assertFalse(field(restricted, "addToTicket", JButton.class).isEnabled());
				}
			} catch (Exception ex) {
				throw new AssertionError(ex);
			}
		});
	}

	private ReplenishmentPanel panel(DataLogicReplenishment data, boolean simple, boolean denied) throws Exception {
		return panel(data, simple, denied, false);
	}

	private ReplenishmentPanel panel(DataLogicReplenishment data, boolean simple, boolean denied, boolean admin)
			throws Exception {
		AppConfig config = new AppConfig();
		config.setProperty("machine.ticketsbag", simple ? "simple" : "standard");
		AppUser user = new AppUser("2", "Marta", null, null, AppUser.ROLE_SELLER, null) {
			@Override
			public boolean hasPermission(String permission) {
				return !denied;
			}
		};
		user.setAdministrationMode(admin);
		AppUserView view = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{AppUserView.class},
				(proxy, method, args) -> method.getName().equals("getUser") ? user : null);
		AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
				(proxy, method, args) -> switch (method.getName()) {
					case "getAppUserView" -> view;
					case "getProperties" -> config;
					case "getBean" -> {
						if (args[0] == DataLogicReplenishment.class)
							yield data;
						if (args[0] == DataLogicSales.class)
							yield new DataLogicSales();
						if (args[0] == DataLogicCustomers.class)
							yield new DataLogicCustomers();
						throw new BeanFactoryException();
					}
					default -> null;
				});
		var panel = resources.newPanel();
		panel.init(app);
		panel.activate();
		return panel;
	}

	private static ReplenishmentEntry entry(boolean customer, boolean catalogue) {
		var entry = new ReplenishmentEntry();
		entry.createdBy = "2";
		entry.customerId = customer ? "customer" : null;
		entry.customerName = customer ? "Anna" : null;
		if (catalogue) {
			entry.productId = "product";
			entry.name = "Requested product";
			entry.reference = "REF";
			entry.ean = "0012345678905";
		} else {
			entry.manualDescription = "Manual product";
			entry.manualEan = "0012345678905";
		}
		return entry;
	}

	private static void invokeLoadEntry(ReplenishmentPanel panel, ReplenishmentEntry entry) throws Exception {
		var method = ReplenishmentPanel.class.getDeclaredMethod("loadEntry", ReplenishmentEntry.class);
		method.setAccessible(true);
		method.invoke(panel, entry);
	}

	private static <T> T field(Object object, String name, Class<T> type) throws Exception {
		var field = object.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return type.cast(field.get(object));
	}

	private static void layout(Container root) {
		root.doLayout();
		for (Component component : root.getComponents())
			if (component instanceof Container child)
				layout(child);
	}

	private static void setScale(String scale) throws Exception {
		System.setProperty("flatlaf.uiScale", scale);
		resetScale();
	}

	private static void resetScale() throws Exception {
		var method = UIScale.class.getDeclaredMethod("tests_uninitialize");
		method.setAccessible(true);
		method.invoke(null);
	}
}
