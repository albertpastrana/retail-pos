package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.data.loader.Session;
import com.openbravo.data.user.DirtyManager;
import com.openbravo.pos.forms.*;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class BrandEditingUiTest {

	@Test
	void refreshingProductChoicesDoesNotInventEditsOrLoseExistingChanges() throws Exception {
		String url = "jdbc:derby:memory:productChoices" + UUID.randomUUID() + ";create=true";
		BrandServiceTest.migrate(url);
		Session session = new Session(url, null, null);
		Locale previous = Locale.getDefault();
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			BrandServiceTest.product(session.getConnection(), "brand-edit", "Misspelt");
			for (String language : List.of("en", "es", "ca")) {
				AppLocal.setLocale(Locale.forLanguageTag(language));
				SwingUtilities.invokeAndWait(() -> {
					try {
						DirtyManager dirty = new DirtyManager();
						ProductsEditor editor = new ProductsEditor(
								app(session, BrandServiceTest.user(session, AppUser.ROLE_MANAGER)), sales, dirty);
						editor.activate();
						Object[] product = row();
						product[8] = "001";
						editor.writeValueEdit(product);
						dirty.setDirty(false);
						Object[] before = (Object[]) editor.createValue();
						editor.activate();
						assertFalse(dirty.isDirty(), "Refreshing choices is not a product edit: " + language);
						assertArrayEquals(before, (Object[]) editor.createValue());
						JComboBox<?> brands = field(editor, "m_jBrand", JComboBox.class);
						((JTextField) brands.getEditor().getEditorComponent()).setText("Operator edit");
						assertTrue(dirty.isDirty(), "A real edit must still be tracked");
						Object[] pending = (Object[]) editor.createValue();
						editor.activate();
						assertTrue(dirty.isDirty(), "Refreshing choices must not erase a pending edit");
						assertArrayEquals(pending, (Object[]) editor.createValue());
					} catch (Exception error) {
						throw new RuntimeException(error);
					}
				});
			}
		} finally {
			AppLocal.setLocale(previous);
			session.close();
		}
	}

	@Test
	void editorPersistsBrandAndFamilyWithoutRepricingInAllLanguages() throws Exception {
		String url = "jdbc:derby:memory:brandEditor" + UUID.randomUUID() + ";create=true";
		BrandServiceTest.migrate(url);
		Session session = new Session(url, null, null);
		Locale previous = Locale.getDefault();
		LookAndFeel previousTheme = UIManager.getLookAndFeel();
		try {
			RetailPOSTheme.registerDefaultsSource();
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			BrandServiceTest.product(session.getConnection(), "brand-edit", "Misspelt");
			for (String language : List.of("en", "es", "ca")) {
				for (boolean dark : new boolean[]{false, true}) {
					AppLocal.setLocale(Locale.forLanguageTag(language));
					UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
					RetailPOSTheme.applyFonts();
					SwingUtilities.invokeAndWait(() -> {
						try {
							DirtyManager dirty = new DirtyManager();
							ProductsEditor editor = new ProductsEditor(
									app(session, BrandServiceTest.user(session, AppUser.ROLE_MANAGER)), sales, dirty);
							editor.activate();
							JComboBox<?> brand = field(editor, "m_jBrand", JComboBox.class);
							JTextField input = (JTextField) brand.getEditor().getEditorComponent();
							JTextField reference = field(editor, "m_jRef", JTextField.class);
							JTextField family = field(editor, "m_jFamily", JTextField.class);
							assertFalse(brand.isEnabled());
							assertFalse(family.isEnabled());
							assertTrue(brand.isEditable());
							assertTrue(input.isFocusable());
							Object[] row = row();
							editor.writeValueEdit(row);
							dirty.setDirty(false);
							assertTrue(brand.isEnabled());
							assertTrue(family.isEnabled());
							assertTrue(family.isEditable());
							assertTrue(family.isFocusable());
							assertTrue(brand.getItemCount() > 0);
							brand.setSelectedItem("  Massana  ");
							assertTrue(dirty.isDirty());
							assertEquals("Massana|123-M", family.getText());
							assertTrue(editor.captureBatchDraft(row).otherChanged);
							Object[] edited = (Object[]) editor.createValue();
							assertEquals("Massana", edited[18]);
							assertEquals(17.0, edited[6]);
							sales.getProductCatUpdate().exec(edited);
							assertEquals("Massana|123-M", BrandServiceTest.value(session.getConnection(), "PRODUCTS",
									"ID", "brand-edit", "FAMILY"));
							editor.writeValueEdit(edited);
							assertEquals("Massana", input.getText());
							reference.setText("456-XL");
							assertEquals("Massana|123-M", family.getText());
							input.setText("\u2003");
							edited = (Object[]) editor.createValue();
							assertNull(edited[18]);
							assertNull(edited[17]);
							sales.getProductCatUpdate().exec(edited);
							assertNull(BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", "brand-edit",
									"BRAND"));
							assertNull(BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", "brand-edit",
									"FAMILY"));
							editor.writeValueDelete(edited);
							assertFalse(brand.isEnabled());
							assertFalse(family.isEnabled());
							editor.writeValueInsert();
							assertTrue(brand.isEnabled());
							input.setText("Ysabel Mora");
							reference.setText("12345-XL-" + UUID.randomUUID());
							field(editor, "m_jName", JTextField.class).setText("Brand create " + UUID.randomUUID());
							field(editor, "m_jCode", JTextField.class).setText(UUID.randomUUID().toString());
							field(editor, "m_jCategory", CategoryPicker.class).setSelectedKey("gift-vouchers");
							field(editor, "m_jTax", JComboBox.class).setSelectedIndex(0);
							Object[] created = (Object[]) editor.createValue();
							created[5] = 5.0;
							created[6] = 17.0;
							sales.getProductCatInsert().exec(created);
							assertEquals("Ysabel Mora|" + created[1], BrandServiceTest.value(session.getConnection(),
									"PRODUCTS", "ID", (String) created[0], "FAMILY"));
							for (int width : new int[]{480, 600, 1024, 1280}) {
								editor.setSize(width, 720);
								layout(editor);
								assertTrue(brand.getWidth() > 80);
								assertTrue(brand.getParent().getWidth() >= brand.getX() + brand.getWidth());
								assertTrue(family.getY() + family.getHeight() <= family.getParent().getHeight(),
										"Family preview must not wrap outside the header row at width " + width);
							}
							snapshot(editor, "editor-" + language + "-" + dark);
							verifyManualFamily(editor, sales, session, dirty, created);
						} catch (Exception e) {
							throw new RuntimeException(e);
						}
					});
				}
			}
		} finally {
			AppLocal.setLocale(previous);
			UIManager.setLookAndFeel(previousTheme);
			session.close();
		}
	}

	private static void verifyManualFamily(ProductsEditor editor, DataLogicSales sales, Session session,
			DirtyManager dirty, Object[] created) throws Exception {
		JTextField family = field(editor, "m_jFamily", JTextField.class);
		JTextField reference = field(editor, "m_jRef", JTextField.class);
		JComboBox<?> brands = field(editor, "m_jBrand", JComboBox.class);
		editor.writeValueEdit(created);
		dirty.setDirty(false);
		family.selectAll();
		family.replaceSelection("  Shared model  ");
		assertTrue(dirty.isDirty());
		assertTrue(editor.captureBatchDraft(created).otherChanged);
		reference.setText("changed-" + UUID.randomUUID());
		assertEquals("Ysabel Mora|Shared model", family.getText());
		brands.setSelectedItem("Other|Brand");
		assertEquals("Other|Brand|Shared model", family.getText());
		Object[] edited = (Object[]) editor.createValue();
		assertEquals("Other|Brand|Shared model", edited[17]);
		assertEquals(created[6], edited[6], "Family edits must not change prices");
		editor.activate();
		assertTrue(dirty.isDirty());
		assertArrayEquals(edited, (Object[]) editor.createValue());
		sales.getProductCatUpdate().exec(edited);
		assertEquals(edited[17],
				BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", (String) edited[0], "FAMILY"));
		editor.writeValueEdit(edited);
		assertEquals(edited[17], family.getText());
		family.setText("Other|Brand|Different model");
		brands.setSelectedItem("Rebranded");
		assertEquals("Rebranded|Different model", family.getText(),
				"Editing a displayed key must not duplicate the old brand prefix");
		family.setText("\u2003 ");
		reference.setText("clear-" + UUID.randomUUID());
		Object[] cleared = (Object[]) editor.createValue();
		assertNull(cleared[17]);
		sales.getProductCatUpdate().exec(cleared);
		assertNull(BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", (String) cleared[0], "FAMILY"));
		editor.writeValueEdit(cleared);
		assertNull(((Object[]) editor.createValue())[17], "Reloading must not resurrect a cleared family");
		reference.setText("still-clear-" + UUID.randomUUID());
		brands.setSelectedItem("Another brand");
		assertNull(((Object[]) editor.createValue())[17]);

		editor.writeValueInsert();
		assertTrue(family.isEnabled());
		brands.setSelectedItem("Manual");
		family.setText("Manual|New model");
		reference.setText("manual-" + UUID.randomUUID());
		field(editor, "m_jName", JTextField.class).setText("Manual family " + UUID.randomUUID());
		field(editor, "m_jCode", JTextField.class).setText(UUID.randomUUID().toString());
		field(editor, "m_jCategory", CategoryPicker.class).setSelectedKey("gift-vouchers");
		field(editor, "m_jTax", JComboBox.class).setSelectedIndex(0);
		Object[] manual = (Object[]) editor.createValue();
		manual[5] = 5.0;
		manual[6] = 17.0;
		sales.getProductCatInsert().exec(manual);
		assertEquals("Manual|New model",
				BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", (String) manual[0], "FAMILY"));
		editor.writeValueEdit(manual);
		editor.writeValueDuplicate(editor.prepareDuplicate(manual));
		assertTrue(family.isEnabled());
		assertEquals("Manual|New model", ((Object[]) editor.createValue())[17]);
		family.setText("Duplicate model");
		reference.setText("duplicate-" + UUID.randomUUID());
		field(editor, "m_jName", JTextField.class).setText("Duplicate family " + UUID.randomUUID());
		field(editor, "m_jCode", JTextField.class).setText(UUID.randomUUID().toString());
		Object[] duplicate = (Object[]) editor.createValue();
		sales.getProductCatInsert().exec(duplicate);
		assertEquals("Manual|Duplicate model",
				BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", (String) duplicate[0], "FAMILY"));
		assertEquals("Manual|New model",
				BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", (String) manual[0], "FAMILY"),
				"Duplicating must not modify the source family");
		editor.writeValueEOF();
		assertFalse(family.isEnabled());
	}

	@Test
	void brandsSearchSelectionAndRenameDialogsWorkWithSafeCancellation() throws Exception {
		String url = "jdbc:derby:memory:brandsUi" + UUID.randomUUID() + ";create=true";
		BrandServiceTest.migrate(url);
		Session session = new Session(url, null, null);
		Locale previous = Locale.getDefault();
		LookAndFeel previousTheme = UIManager.getLookAndFeel();
		try {
			RetailPOSTheme.registerDefaultsSource();
			BrandServiceTest.product(session.getConnection(), "brand-ui", "Masana");
			for (String language : List.of("en", "es", "ca")) {
				for (boolean dark : new boolean[]{false, true}) {
					AppLocal.setLocale(Locale.forLanguageTag(language));
					UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
					RetailPOSTheme.applyFonts();
					SwingUtilities.invokeAndWait(() -> {
						try {
							BrandsPanel panel = new BrandsPanel();
							panel.init(app(session, BrandServiceTest.user(session, AppUser.ROLE_MANAGER)));
							panel.activate();
							JTextField search = field(panel, "search", JTextField.class);
							JTable table = field(panel, "table", JTable.class);
							JButton rename = field(panel, "rename", JButton.class);
							rename.setFont(rename.getFont().deriveFont(rename.getFont().getSize2D() * 1.1f));
							assertFalse(rename.isEnabled());
							search.setText("Masana");
							assertEquals(1, table.getRowCount());
							table.setRowSelectionInterval(0, 0);
							assertTrue(rename.isEnabled());
							for (int width : new int[]{640, 1024, 1280}) {
								panel.setSize(width, 720);
								layout(panel);
								assertTrue(rename.getWidth() >= rename.getPreferredSize().width);
								assertTrue(
										rename.getWidth() >= rename.getFontMetrics(rename.getFont()).stringWidth(
												rename.getText()) + rename.getInsets().left + rename.getInsets().right,
										"Rename caption must fit after application font scaling");
								assertTrue(search.getWidth() >= 80);
							}
							snapshot(panel, "brands-" + language + "-" + dark);
							search.setText("[missing]");
							assertEquals(0, table.getRowCount());
							assertFalse(rename.isEnabled());
							search.setText("Masana");
							table.setRowSelectionInterval(0, 0);
							if (language.equals("ca") && dark) {
								// Drive actual modal dialogs on Swing's nested event loop.
								driveRename(rename, false);
								assertEquals("Masana", BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID",
										"brand-ui", "BRAND"));
								driveRename(rename, true);
								assertEquals("Massana", BrandServiceTest.value(session.getConnection(), "PRODUCTS",
										"ID", "brand-ui", "BRAND"));
								assertEquals("Massana|123-M-brand-ui", BrandServiceTest.value(session.getConnection(),
										"PRODUCTS", "ID", "brand-ui", "FAMILY"));
							}
						} catch (Exception e) {
							throw new RuntimeException(e);
						}
					});
				}
			}
		} finally {
			AppLocal.setLocale(previous);
			UIManager.setLookAndFeel(previousTheme);
			session.close();
		}
	}

	private static void driveRename(JButton rename, boolean confirm) {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		long deadline = System.currentTimeMillis() + 10000;
		Timer timer = new Timer(100, null);
		timer.addActionListener(event -> {
			try {
				if (System.currentTimeMillis() > deadline)
					throw new AssertionError("Rename dialog timed out");
				for (java.awt.Window window : java.awt.Window.getWindows()) {
					if (!(window instanceof JDialog dialog) || !dialog.isShowing())
						continue;
					List<JOptionPane> panes = components(dialog, JOptionPane.class);
					if (!panes.isEmpty() && panes.get(0).getWantsInput()) {
						JOptionPane pane = panes.get(0);
						pane.setInputValue("Massana");
						pane.setValue(JOptionPane.OK_OPTION);
					} else {
						assertEquals(AppLocal.getIntString("confirm.cancel"),
								dialog.getRootPane().getDefaultButton().getText());
						String key = confirm ? "brands.confirm" : "confirm.cancel";
						JButton button = components(dialog, JButton.class).stream()
								.filter(b -> b.getText().equals(AppLocal.getIntString(key))).findFirst().orElseThrow();
						button.doClick();
					}
				}
			} catch (Throwable error) {
				failure.set(error);
				for (java.awt.Window window : java.awt.Window.getWindows())
					if (window instanceof JDialog)
						window.dispose();
				timer.stop();
			}
		});
		timer.start();
		try {
			rename.doClick();
		} finally {
			timer.stop();
		}
		if (failure.get() != null)
			throw new AssertionError(failure.get());
	}

	private static Object[] row() {
		Object[] row = new Object[25];
		row[0] = "brand-edit";
		row[1] = "123-M";
		row[2] = "brand-edit";
		row[3] = "Brand editing";
		row[4] = false;
		row[5] = 5.0;
		row[6] = 17.0;
		row[7] = "gift-vouchers";
		row[8] = "000";
		row[13] = false;
		row[16] = false;
		row[17] = "Misspelt|123-M";
		row[18] = "Misspelt";
		row[19] = false;
		return row;
	}

	static AppView app(Session session, AppUser user) {
		AppUserView view = (AppUserView) Proxy.newProxyInstance(AppUserView.class.getClassLoader(),
				new Class[]{AppUserView.class},
				(proxy, method, args) -> method.getName().equals("getUser") ? user : null);
		return (AppView) Proxy.newProxyInstance(AppView.class.getClassLoader(), new Class[]{AppView.class},
				(proxy, method, args) -> switch (method.getName()) {
					case "getSession" -> session;
					case "getInventoryLocation" -> "0";
					case "getAppUserView" -> view;
					default -> null;
				});
	}

	private static <T> T field(Object object, String name, Class<T> type) throws Exception {
		Field field = object.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return type.cast(field.get(object));
	}
	private static void layout(Container root) {
		root.doLayout();
		for (Component child : root.getComponents())
			if (child instanceof Container container)
				layout(container);
	}

	private static void snapshot(JComponent panel, String name) throws Exception {
		java.nio.file.Path directory = java.nio.file.Path.of(System.getProperty("pos.test.outputDir", "build"),
				"brand-review");
		java.nio.file.Files.createDirectories(directory);
		java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(panel.getWidth(), panel.getHeight(),
				java.awt.image.BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D graphics = image.createGraphics();
		try {
			panel.printAll(graphics);
		} finally {
			graphics.dispose();
		}
		javax.imageio.ImageIO.write(image, "png", directory.resolve(name + ".png").toFile());
	}
	private static <T> List<T> components(Container root, Class<T> type) {
		List<T> result = new ArrayList<>();
		for (Component child : root.getComponents()) {
			if (type.isInstance(child))
				result.add(type.cast(child));
			if (child instanceof Container container)
				result.addAll(components(container, type));
		}
		return result;
	}
}
