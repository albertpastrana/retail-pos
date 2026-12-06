package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.loader.Session;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.pos.sales.TaxesLogic;
import com.openbravo.pos.ticket.CategoryInfo;
import com.openbravo.pos.ticket.ProductInfoExt;
import com.openbravo.pos.ticket.TaxInfo;
import java.awt.*;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class CategoryPickerDialogTest {
	@Test
	void fallbackDialogRequiresLocalCategoryAndAppliesParentToMarkedVariantsInEveryLanguage() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		Session session = new Session("jdbc:derby:memory:categoryPickerDialog;create=true", null, null);
		Locale previous = Locale.getDefault();
		LookAndFeel previousLookAndFeel = UIManager.getLookAndFeel();
		var fonts = new java.util.HashMap<String, Object>();
		for (String key : List.of("defaultFont", "Table.font", "Label.font", "TitledBorder.font"))
			fonts.put(key, UIManager.get(key));
		try {
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"CREATE TABLE PRICE_RULES (ID VARCHAR(30), BRAND VARCHAR(30), MARKUP_PERCENT DOUBLE, ROUNDING VARCHAR(30))");
			}
			for (boolean dark : List.of(false, true))
				for (String language : List.of("en", "es", "ca")) {
					SwingUtilities.invokeAndWait(() -> {
						com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
						if (dark)
							com.formdev.flatlaf.FlatDarkLaf.setup();
						else
							com.formdev.flatlaf.FlatLightLaf.setup();
						com.openbravo.pos.theme.RetailPOSTheme.applyFonts();
						AppLocal.setLocale(Locale.forLanguageTag(language));
						runDialog(session, false);
						runDialog(session, true);
					});
				}
		} finally {
			UIManager.setLookAndFeel(previousLookAndFeel);
			fonts.forEach(UIManager::put);
			AppLocal.setLocale(previous);
			session.close();
		}
	}

	private static void runDialog(Session session, boolean reselectCurrent) {
		JPanel parent = new JPanel();
		CatalogImportDialog controller = new CatalogImportDialog(parent, null, new DataLogicSales(),
				new TaxesLogic(List.of(new TaxInfo("vat", "VAT", "vat", new Date(0), null, null, 0.21, false, 0))),
				new Date(), null, List.of(new TaxCategoryInfo("vat", "VAT")), "vat", new PriceRuleService(session),
				TaxRegime.NORMAL, CatalogImportDialog.Copy.STOCK);
		List<CategoryInfo> categories = new ArrayList<>(List.of(new CategoryInfo("parent", "Samarretes", null, null),
				new CategoryInfo("women", "Samarretes / Dona", "parent", null),
				new CategoryInfo("leaf", "Samarretes / Dona / Màniga curta", "women", null)));
		for (int i = 0; i < 30; i++)
			categories.add(new CategoryInfo("extra-" + i, "Samarretes / Extra " + i, "parent", null));
		if (Boolean.getBoolean("pos.test.screenshots"))
			productEditorSnapshots(categories);
		List<ProductInfoExt> family = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			ProductInfoExt product = new ProductInfoExt();
			product.setID("variant-" + i);
			product.setCode("barcode-" + i);
			product.setReference("REF-" + i);
			product.setName("Samarreta " + i);
			product.setCategoryID(reselectCurrent ? i == 0 ? "leaf" : "women" : "not-local");
			product.setTaxCategoryID("vat");
			product.setPriceBuy(5);
			product.setPriceSell(10);
			product.setProperty("catalog.price.available", "true");
			family.add(product);
		}
		AtomicReference<Throwable> failure = new AtomicReference<>();
		int[] stage = {0};
		Timer timer = new Timer(150, null);
		timer.addActionListener(event -> {
			try {
				if (stage[0] == 1) {
					for (Window window : Window.getWindows()) {
						List<JOptionPane> messages = components(window, JOptionPane.class);
						if (window.isShowing() && !messages.isEmpty()) {
							stage[0] = 2;
							messages.get(0).setValue(JOptionPane.OK_OPTION);
							return;
						}
					}
					return;
				}
				for (Window window : Window.getWindows()) {
					if (!(window instanceof JDialog dialog) || !window.isShowing())
						continue;
					List<CategoryPicker> pickers = components(dialog, CategoryPicker.class);
					if (pickers.isEmpty())
						continue;
					CategoryPicker picker = pickers.get(0);
					JButton confirm = components(dialog, JButton.class).stream()
							.filter(button -> AppLocal.getIntString("button.createfamily").equals(button.getText()))
							.findFirst().orElseThrow();
					if (stage[0] == 0 && !reselectCurrent) {
						assertNull(picker.getSelectedItem());
						stage[0] = 1;
						confirm.doClick();
						return;
					}
					JTable table = components(dialog, JTable.class).get(0);
					table.getModel().setValueAt(false, 2, 0);
					if (reselectCurrent) {
						assertEquals("leaf", picker.getSelectedKey());
						components(picker, JButton.class).get(0).doClick();
						var searchField = CategoryPicker.class.getDeclaredField("search");
						searchField.setAccessible(true);
						JTextField search = (JTextField) searchField.get(picker);
						search.getActionMap().get("picker.ENTER")
								.actionPerformed(new java.awt.event.ActionEvent(search, 0, "ENTER"));
						table.setRowSelectionInterval(1, 1);
						assertEquals("leaf", picker.getSelectedKey());
						table.setRowSelectionInterval(2, 2);
						assertEquals("women", picker.getSelectedKey());
						table.setRowSelectionInterval(0, 0);
						timer.stop();
						confirm.doClick();
						return;
					}
					picker.setSelectedKey("parent");
					dialog.validate();
					assertTrue(components(picker, JButton.class).get(1).getHeight() >= 44);
					Rectangle detailBounds = new Rectangle(0, 0, dialog.getContentPane().getWidth(),
							dialog.getContentPane().getHeight());
					for (JTextField field : components(dialog, JTextField.class))
						if (field.isShowing()) {
							Rectangle bounds = SwingUtilities.convertRectangle(field.getParent(), field.getBounds(),
									dialog.getContentPane());
							assertTrue(detailBounds.contains(bounds), "Import field must remain inside the dialog");
							assertTrue(field.getHeight() >= 44, "Import field must retain its touch height");
						}
					if (Boolean.getBoolean("pos.test.screenshots")) {
						snapshot(dialog, "fallback-" + Locale.getDefault().getLanguage());
						components(picker, JButton.class).get(0).doClick();
						var popupField = CategoryPicker.class.getDeclaredField("popup");
						popupField.setAccessible(true);
						JPopupMenu popup = (JPopupMenu) popupField.get(picker);
						popup.validate();
						snapshot(popup, "popup-" + Locale.getDefault().getLanguage());
						popup.setVisible(false);
					}
					table.setRowSelectionInterval(1, 1);
					assertEquals("parent", picker.getSelectedKey());
					table.setRowSelectionInterval(2, 2);
					assertNull(picker.getSelectedItem());
					table.setRowSelectionInterval(0, 0);
					assertEquals("parent", picker.getSelectedKey());
					timer.stop();
					confirm.doClick();
					return;
				}
			} catch (Throwable error) {
				failure.set(error);
				timer.stop();
				for (Window window : Window.getWindows())
					if (window instanceof JDialog)
						window.dispose();
			}
		});
		Timer watchdog = new Timer(10000, event -> {
			failure.set(new AssertionError("Import dialog did not complete"));
			timer.stop();
			for (Window window : Window.getWindows())
				if (window instanceof JDialog)
					window.dispose();
		});
		watchdog.setRepeats(false);
		try {
			var field = CatalogImportDialog.class.getDeclaredField("importCategories");
			field.setAccessible(true);
			field.set(controller, categories);
			Method edit = CatalogImportDialog.class.getDeclaredMethod("editProductFamilyForImport", String.class,
					List.class, boolean.class);
			edit.setAccessible(true);
			timer.start();
			watchdog.start();
			@SuppressWarnings("unchecked")
			List<ProductInfoExt> result = (List<ProductInfoExt>) edit.invoke(controller, "barcode-0", family, true);
			if (failure.get() != null)
				throw new AssertionError(failure.get());
			assertNotNull(result);
			assertEquals(2, result.size());
			assertTrue(result.stream()
					.allMatch(product -> (reselectCurrent ? "leaf" : "parent").equals(product.getCategoryID())));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		} finally {
			timer.stop();
			watchdog.stop();
		}
	}

	private static <T> List<T> components(Container container, Class<T> type) {
		List<T> result = new ArrayList<>();
		for (Component component : container.getComponents()) {
			if (type.isInstance(component))
				result.add(type.cast(component));
			if (component instanceof Container child)
				result.addAll(components(child, type));
		}
		return result;
	}
	private static void snapshot(Component dialog, String name) throws Exception {
		if (dialog instanceof Container container)
			container.validate();
		var image = new java.awt.image.BufferedImage(dialog.getWidth(), dialog.getHeight(),
				java.awt.image.BufferedImage.TYPE_INT_RGB);
		var graphics = image.createGraphics();
		try {
			dialog.paintAll(graphics);
		} finally {
			graphics.dispose();
		}
		java.nio.file.Path directory = java.nio.file.Path.of("build", "category-picker-screenshots");
		java.nio.file.Files.createDirectories(directory);
		javax.imageio.ImageIO.write(image, "png", directory
				.resolve(name + (com.formdev.flatlaf.FlatLaf.isLafDark() ? "-dark" : "-light") + ".png").toFile());
	}
	private static void productEditorSnapshots(List<CategoryInfo> categories) {
		JFrame frame = new JFrame("Product editor verification");
		try {
			var app = (com.openbravo.pos.forms.AppView) java.lang.reflect.Proxy.newProxyInstance(
					CategoryPickerDialogTest.class.getClassLoader(),
					new Class<?>[]{com.openbravo.pos.forms.AppView.class},
					(proxy, method, args) -> method.getName().equals("getInventoryLocation") ? "test-location" : null);
			ProductsEditor editor = new ProductsEditor(app, new DataLogicSales(),
					new com.openbravo.data.user.DirtyManager());
			editor.writeValueInsert();
			CategoryPicker picker = components(editor, CategoryPicker.class).get(0);
			picker.setCategories(categories);
			picker.setSelectedKey("parent");
			frame.add(editor);
			frame.pack();
			frame.setSize(1024, 768);
			frame.setVisible(true);
			frame.validate();
			snapshot(frame, "products-parent-" + Locale.getDefault().getLanguage());
			frame.setSize(1280, 800);
			picker.setSelectedKey("leaf");
			frame.validate();
			snapshot(frame, "products-leaf-" + Locale.getDefault().getLanguage());
			components(picker, JButton.class).get(0).doClick();
			var popupField = CategoryPicker.class.getDeclaredField("popup");
			popupField.setAccessible(true);
			JPopupMenu popup = (JPopupMenu) popupField.get(picker);
			popup.validate();
			snapshot(popup, "products-popup-" + Locale.getDefault().getLanguage());
			popup.setVisible(false);
		} catch (Exception e) {
			throw new AssertionError(e);
		} finally {
			frame.dispose();
		}
	}
}
