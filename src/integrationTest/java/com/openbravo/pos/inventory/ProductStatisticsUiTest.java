package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.data.loader.Session;
import com.openbravo.data.user.BrowsableEditableData;
import com.openbravo.data.user.DirtyManager;
import com.openbravo.pos.forms.*;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class ProductStatisticsUiTest {
	@Test
	void checkboxSavesDiscardsDuplicatesAndFitsTranslatedScaledForms() throws Exception {
		String url = "jdbc:derby:memory:statisticsUi" + UUID.randomUUID() + ";create=true";
		BrandServiceTest.migrate(url);
		Session session = new Session(url, null, null);
		Locale originalLocale = Locale.getDefault();
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		try {
			BrandServiceTest.product(session.getConnection(), "stats-ui", "Example");
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate("INSERT INTO PRODUCTS_CAT (PRODUCT) VALUES ('stats-ui')");
			}
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			RetailPOSTheme.registerDefaultsSource();
			for (String language : List.of("en", "es", "ca")) {
				for (boolean dark : new boolean[]{false, true}) {
					AppLocal.setLocale(Locale.forLanguageTag(language));
					UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
					RetailPOSTheme.applyFonts();
					SwingUtilities.invokeAndWait(() -> {
						try {
							AppView base = BrandEditingUiTest.app(session,
									BrandServiceTest.user(session, AppUser.ROLE_MANAGER));
							AppView app = (AppView) Proxy.newProxyInstance(AppView.class.getClassLoader(),
									new Class[]{AppView.class},
									(proxy, method, args) -> method.getName().equals("getBean")
											? sales
											: method.invoke(base, args));
							TestPanel panel = new TestPanel();
							panel.init(app);
							panel.activate();
							for (int i = 0; i < panel.data().getListModel().getSize(); i++) {
								if ("stats-ui".equals(((Object[]) panel.data().getListModel().getElementAt(i))[0]))
									panel.data().moveTo(i);
							}
							ProductsEditor editor = (ProductsEditor) panel.getEditor();
							JCheckBox checkbox = field(editor, "m_jExcludeStats", JCheckBox.class);
							assertEquals(AppLocal.getIntString("label.prodexcludeStats"), checkbox.getText());
							assertFalse(checkbox.getText().startsWith("label."));
							assertFalse(checkbox.isSelected());
							assertTrue(checkbox.isEnabled());
							assertTrue(checkbox.isFocusable());
							assertEquals(checkbox.getText(), checkbox.getAccessibleContext().getAccessibleName());
							assertNotNull(checkbox.getToolTipText());
							assertFalse(panel.dirty().isDirty());
							// Exercise the standard keyboard action, not only mouse doClick.
							activateWithSpace(checkbox);
							assertTrue(checkbox.isSelected());
							assertTrue(panel.dirty().isDirty());
							Object[] original = (Object[]) panel.data().getListModel()
									.getElementAt(panel.data().getIndex());
							assertTrue(editor.captureBatchDraft(original).otherChanged,
									"Batch transitions must notice this unsaved edit");
							field(editor, "m_jDiscard", JButton.class).doClick();
							assertFalse(checkbox.isSelected());
							assertFalse(panel.dirty().isDirty());
							checkbox.doClick();
							panel.data().saveData();
							assertFalse(panel.dirty().isDirty());
							assertTrue(checkbox.isSelected(), "Saving reloads the persisted flag");
							assertEquals(true, ((Object[]) editor.createValue())[19]);
							panel.duplicateProduct();
							assertTrue(checkbox.isSelected(), "Duplicates inherit the flag");
							field(editor, "m_jDiscard", JButton.class).doClick();
							assertTrue(checkbox.isSelected(), "Discard returns to saved source");

							Font font = checkbox.getFont();
							for (float scale : new float[]{1f, 1.25f, 1.5f}) {
								checkbox.setFont(font.deriveFont(font.getSize2D() * scale));
								for (int width : new int[]{480, 600, 1024}) {
									editor.setSize(width, 720);
									layout(editor);
									layout(editor);
									assertTrue(checkbox.isShowing() || checkbox.isVisible());
									assertTrue(checkbox.getWidth() >= checkbox.getPreferredSize().width,
											language + " " + scale + " " + width);
									assertTrue(checkbox.getHeight() >= 48);
									assertTrue(checkbox.getX() >= 0);
									assertTrue(
											checkbox.getX() + checkbox.getWidth() <= checkbox.getParent().getWidth());
								}
							}
							checkbox.setFont(font);
							editor.setSize(600, 720);
							layout(editor);
							snapshot(editor, language + "-" + dark);

							checkbox.doClick();
							panel.data().saveData();
							assertFalse(checkbox.isSelected(), "Unchecking can also be saved");
							editor.writeValueInsert();
							assertFalse(checkbox.isSelected(), "New products default to included");
							assertTrue(checkbox.isEnabled());
							editor.writeValueDelete(original);
							assertFalse(checkbox.isEnabled());
							editor.writeValueEOF();
							assertFalse(checkbox.isSelected());
							assertFalse(checkbox.isEnabled());
						} catch (Exception error) {
							throw new RuntimeException(error);
						}
					});
				}
			}
		} finally {
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
			session.close();
		}
	}

	private static void activateWithSpace(JCheckBox checkbox) {
		for (String key : List.of("pressed SPACE", "released SPACE")) {
			Object action = checkbox.getInputMap(JComponent.WHEN_FOCUSED).get(KeyStroke.getKeyStroke(key));
			assertNotNull(action);
			checkbox.getActionMap().get(action).actionPerformed(
					new java.awt.event.ActionEvent(checkbox, java.awt.event.ActionEvent.ACTION_PERFORMED, key));
		}
	}

	private static class TestPanel extends ProductsPanel {
		BrowsableEditableData data() {
			return bd;
		}
		DirtyManager dirty() {
			return dirty;
		}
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
		Path directory = Path.of(System.getProperty("pos.test.outputDir", "build"), "product-statistics");
		Files.createDirectories(directory);
		BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = image.createGraphics();
		try {
			panel.printAll(graphics);
		} finally {
			graphics.dispose();
		}
		ImageIO.write(image, "png", directory.resolve(name + ".png").toFile());
	}
}
