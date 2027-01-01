package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.data.loader.Session;
import com.openbravo.data.loader.LocalRes;
import com.openbravo.data.user.BrowsableEditableData;
import com.openbravo.data.user.DirtyManager;
import com.openbravo.pos.forms.*;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Statement;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class ProductDuplicationUiTest {
	@Test
	void duplicateCanBeEditedSavedAndDiscardedWithoutChangingTheSource() throws Exception {
		String url = "jdbc:derby:memory:duplicate" + UUID.randomUUID() + ";create=true";
		BrandServiceTest.migrate(url);
		Session session = new Session(url, null, null);
		Locale previous = Locale.getDefault();
		LookAndFeel theme = UIManager.getLookAndFeel();
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			BrandServiceTest.product(session.getConnection(), "source", "Example");
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate("UPDATE PRODUCTS SET PRICEBUY_WHOLESALE = 7, STOCKCOST = 3, STOCKVOLUME = 2, "
						+ "ISCOM = 1, EXCLUDE_STATS = TRUE WHERE ID = 'source'");
				sql.executeUpdate("INSERT INTO PRODUCTS_CAT (PRODUCT, CATORDER) VALUES ('source', 12)");
				sql.executeUpdate("INSERT INTO STOCKCURRENT (LOCATION, PRODUCT, UNITS) VALUES ('0', 'source', 9)");
				sql.executeUpdate("INSERT INTO PRODUCT_ATTRIBUTES "
						+ "(ID, PRODUCT_ID, ATTRIBUTE_KEY, ATTRIBUTE_KEY_NORMALIZED, ATTRIBUTE_VALUE, ATTRIBUTE_VALUE_NORMALIZED)"
						+ " VALUES ('source-attribute', 'source', 'Colour', 'colour', 'Blue', 'blue')");
				sql.executeUpdate("INSERT INTO BARCODE_TABLE (PID, CODE) VALUES ('source', 'source-alias')");
			}
			BufferedImage image = new BufferedImage(3, 3, BufferedImage.TYPE_INT_RGB);
			image.setRGB(1, 1, Color.RED.getRGB());
			try (var sql = session.getConnection()
					.prepareStatement("UPDATE PRODUCTS SET IMAGE = ? WHERE ID = 'source'")) {
				java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
				ImageIO.write(image, "png", bytes);
				sql.setBytes(1, bytes.toByteArray());
				sql.executeUpdate();
			}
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
							ProductsEditor editor = (ProductsEditor) panel.getEditor();
							BrowsableEditableData data = panel.data();
							for (int i = 0; i < data.getListModel().getSize(); i++) {
								if ("source".equals(((Object[]) data.getListModel().getElementAt(i))[0]))
									data.moveTo(i);
							}
							assertEquals("source", ((Object[]) editor.createValue())[0]);
							Object[] original = (Object[]) editor.createValue();
							ProductAttributesPanel attributes = field(editor, "productAttributes",
									ProductAttributesPanel.class);
							if (language.equals("en") && !dark)
								verifyFailedDetailReads(panel, editor, session);
							JButton duplicate = field(editor, "m_jDuplicate", JButton.class);
							assertEquals(AppLocal.getIntString("button.duplicateProduct"), duplicate.getText());
							assertTrue(duplicate.isEnabled());
							JTextField pendingBarcode = field(editor, "m_jCode", JTextField.class);
							pendingBarcode.setText("pending-source");
							editAttribute(attributes, "value", "Red");
							answerDialog(duplicate::doClick, "confirm.cancel");
							assertEquals(BrowsableEditableData.ST_UPDATE, data.getState());
							assertTrue(panel.dirty().isDirty());
							assertEquals("pending-source", pendingBarcode.getText());
							assertEquals(List.of("Colour", "Red"), attributes.batchSnapshot());
							assertEquals("Blue", BrandServiceTest.value(session.getConnection(), "PRODUCT_ATTRIBUTES",
									"PRODUCT_ID", "source", "ATTRIBUTE_VALUE"));
							assertEquals("source", BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID",
									"source", "CODE"));
							answerDialog(duplicate::doClick, "confirm.discard");
							assertEquals(BrowsableEditableData.ST_INSERT, data.getState());
							assertTrue(panel.dirty().isDirty());
							assertFalse(duplicate.isEnabled());
							Object[] copy = (Object[]) editor.createValue();
							assertNotEquals(original[0], copy[0]);
							assertEquals("", pendingBarcode.getText());
							assertTrue(pendingBarcode.isEnabled());
							assertEquals("", copy[2]);
							assertThrows(com.openbravo.basic.BasicException.class, data::saveData,
									"Existing identifiers must not overwrite the source");
							assertEquals(BrowsableEditableData.ST_INSERT, data.getState());
							assertTrue(panel.dirty().isDirty());
							assertNull(BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID",
									(String) copy[0], "ID"));
							for (int index : new int[]{1, 3, 4, 5, 6, 7, 8, 11, 12, 13, 14, 16, 17, 18, 19, 23})
								assertEquals(original[index], copy[index], "Copied field " + index);
							assertEquals(Color.RED.getRGB(), ((BufferedImage) copy[10]).getRGB(1, 1));
							assertEquals(true, copy[19]);
							assertNull(copy[20]);
							assertNull(copy[22]);
							assertNull(copy[24]);
							assertEquals(List.of("Colour", "Blue"), attributes.batchSnapshot());
							assertFalse(field(editor, "m_jStockAdd", JTextField.class).isEnabled());
							JTextField reference = field(editor, "m_jRef", JTextField.class);
							JTextField barcode = field(editor, "m_jCode", JTextField.class);
							// Programmatic/paste input and the old 13-digit key-listener boundary.
							barcode.setText("1234567890123");
							for (var listener : barcode.getKeyListeners())
								listener.keyTyped(new KeyEvent(barcode, KeyEvent.KEY_TYPED, System.currentTimeMillis(),
										0, KeyEvent.VK_UNDEFINED, '\n'));
							assertEquals(original[1], reference.getText());
							String id = (String) copy[0];
							reference.setText("copy-" + id);
							field(editor, "m_jName", JTextField.class).setText("Copy " + id);
							barcode.selectAll();
							barcode.replaceSelection("barcode-" + id);
							assertEquals("copy-" + id, reference.getText());
							assertTrue(panel.dirty().isDirty());
							Object attributeRow = field(attributes, "attributeRows", List.class).get(0);
							JComboBox<?> attributeKey = field(attributeRow, "key", JComboBox.class);
							attributeKey.getEditor().setItem("");
							assertThrows(com.openbravo.basic.BasicException.class, data::saveData);
							assertNull(BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", id, "ID"),
									"Invalid copied attributes must roll back the product insert");
							attributeKey.getEditor().setItem("Colour");
							for (int width : new int[]{480, 600, 1024}) {
								editor.setSize(width, 720);
								layout(editor);
								for (Component button : duplicate.getParent().getComponents()) {
									assertTrue(button.getX() >= 0);
									assertTrue(button.getX() + button.getWidth() <= button.getParent().getWidth());
									assertTrue(button.getY() + button.getHeight() <= button.getParent().getHeight());
									assertTrue(button.isFocusable());
									assertTrue(button.getWidth() >= button.getPreferredSize().width);
								}
							}
							Path directory = Path.of(System.getProperty("pos.test.outputDir", "build"),
									"product-duplication");
							Files.createDirectories(directory);
							BufferedImage rendered = new BufferedImage(editor.getWidth(), editor.getHeight(),
									BufferedImage.TYPE_INT_RGB);
							Graphics2D graphics = rendered.createGraphics();
							editor.printAll(graphics);
							graphics.dispose();
							ImageIO.write(rendered, "png", directory.resolve(language + "-" + dark + ".png").toFile());
							field(editor, "m_jSave", JButton.class).doClick();
							assertFalse(panel.dirty().isDirty());
							assertEquals(BrowsableEditableData.ST_UPDATE, data.getState());
							assertEquals("copy-" + id,
									BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", id, "REFERENCE"));
							assertEquals("barcode-" + id,
									BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", id, "CODE"));
							assertEquals("Blue", BrandServiceTest.value(session.getConnection(), "PRODUCT_ATTRIBUTES",
									"PRODUCT_ID", id, "ATTRIBUTE_VALUE"));
							assertEquals("source", BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID",
									"source", "CODE"));
							assertEquals(9.0, ((Number) BrandServiceTest.value(session.getConnection(), "STOCKCURRENT",
									"PRODUCT", "source", "UNITS")).doubleValue());
							assertNull(BrandServiceTest.value(session.getConnection(), "BARCODE_TABLE", "PID", id,
									"CODE"));
							assertEquals(Color.RED.getRGB(),
									((BufferedImage) ((Object[]) editor.createValue())[10]).getRGB(1, 1));
							duplicate.doClick();
							String discardedId = (String) ((Object[]) editor.createValue())[0];
							field(editor, "m_jDiscard", JButton.class).doClick();
							assertFalse(panel.dirty().isDirty());
							assertEquals(BrowsableEditableData.ST_UPDATE, data.getState());
							assertNull(BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", discardedId,
									"ID"));
							// Barcode-only changes must enable Save, without changing reference.
							String savedReference = reference.getText();
							barcode.setText("changed-" + id);
							assertTrue(panel.dirty().isDirty());
							assertEquals(savedReference, reference.getText());
							editAttribute(attributes, "key", "");
							assertThrows(com.openbravo.basic.BasicException.class, data::saveData);
							assertEquals("barcode-" + id,
									BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", id, "CODE"),
									"Invalid attributes roll back product updates too");
							editAttribute(attributes, "key", "Colour");
							editAttribute(attributes, "value", "Red");
							answerDialog(duplicate::doClick, "confirm.save");
							assertEquals(BrowsableEditableData.ST_INSERT, data.getState());
							assertEquals("Red", BrandServiceTest.value(session.getConnection(), "PRODUCT_ATTRIBUTES",
									"PRODUCT_ID", id, "ATTRIBUTE_VALUE"));
							assertEquals(List.of("Colour", "Red"), attributes.batchSnapshot());
							String navigationId = (String) ((Object[]) editor.createValue())[0];
							assertEquals("", barcode.getText());
							assertEquals("changed-" + id,
									BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", id, "CODE"));
							reference.setText("navigation-" + navigationId);
							barcode.setText("navigation-" + navigationId);
							field(editor, "m_jName", JTextField.class).setText("Navigation " + navigationId);
							answerDialog(() -> {
								try {
									assertTrue(data.actionClosingForm(panel));
								} catch (Exception error) {
									throw new RuntimeException(error);
								}
							}, "confirm.save");
							assertEquals("Red", BrandServiceTest.value(session.getConnection(), "PRODUCT_ATTRIBUTES",
									"PRODUCT_ID", navigationId, "ATTRIBUTE_VALUE"));
							assertFalse(panel.dirty().isDirty());
							ProductTableNavigator navigator = field(panel, "batchNavigator",
									ProductTableNavigator.class);
							java.util.Map pending = field(navigator, "pending", java.util.Map.class);
							pending.put(navigationId, null);
							answerDialog(duplicate::doClick, null);
							assertEquals(BrowsableEditableData.ST_UPDATE, data.getState());
							assertEquals(navigationId, ((Object[]) editor.createValue())[0]);
							pending.clear();
							if (language.equals("ca") && dark)
								verifyAliasIdentityAndFailures(panel, editor, session, navigationId);
							editor.writeValueInsert();
							assertTrue(attributes.batchSnapshot().isEmpty());
							assertFalse(duplicate.isEnabled());
							editor.writeValueEOF();
							assertFalse(duplicate.isEnabled());
						} catch (Exception error) {
							throw new RuntimeException(error);
						}
					});
				}
			}
		} finally {
			AppLocal.setLocale(previous);
			UIManager.setLookAndFeel(theme);
			session.close();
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

	private static void editAttribute(ProductAttributesPanel attributes, String name, String value) throws Exception {
		Object row = field(attributes, "attributeRows", List.class).get(0);
		field(row, name, JComboBox.class).getEditor().setItem(value);
	}

	private static void verifyFailedDetailReads(TestPanel panel, ProductsEditor editor, Session session)
			throws Exception {
		Object[] before = (Object[]) editor.createValue();
		try (Statement sql = session.getConnection().createStatement()) {
			sql.executeUpdate("RENAME COLUMN PRODUCTS.IMAGE TO UNAVAILABLE_IMAGE");
			try {
				assertThrows(com.openbravo.basic.BasicException.class, panel::duplicateProduct);
			} finally {
				sql.executeUpdate("RENAME COLUMN PRODUCTS.UNAVAILABLE_IMAGE TO IMAGE");
			}
			sql.executeUpdate("RENAME COLUMN PRODUCTS.PRICEBUY_WHOLESALE TO UNAVAILABLE_WHOLESALE");
			try {
				assertThrows(com.openbravo.basic.BasicException.class, panel::duplicateProduct);
			} finally {
				sql.executeUpdate("RENAME COLUMN PRODUCTS.UNAVAILABLE_WHOLESALE TO PRICEBUY_WHOLESALE");
			}
			sql.executeUpdate("RENAME TABLE PRODUCT_ATTRIBUTES TO UNAVAILABLE_ATTRIBUTES");
			try {
				assertThrows(com.openbravo.basic.BasicException.class, panel::duplicateProduct);
			} finally {
				sql.executeUpdate("RENAME TABLE UNAVAILABLE_ATTRIBUTES TO PRODUCT_ATTRIBUTES");
			}
		}
		assertEquals(BrowsableEditableData.ST_UPDATE, panel.data().getState());
		assertFalse(panel.dirty().isDirty());
		assertTrue(field(editor, "m_jDuplicate", JButton.class).isEnabled());
		assertArrayEquals(before, (Object[]) editor.createValue(), "Failed reads leave the source editor untouched");
		assertEquals(List.of("Colour", "Blue"),
				field(editor, "productAttributes", ProductAttributesPanel.class).batchSnapshot());
		verifyCorruptImages(panel, editor, session);
		BrandServiceTest.product(session.getConnection(), "empty-details", "Example");
		Object[] empty = before.clone();
		empty[0] = "empty-details";
		ProductsEditor.DuplicateDraft draft = editor.prepareDuplicate(empty);
		assertNull(draft.image());
		assertNull(draft.wholesale());
		assertTrue(draft.attributes().isEmpty(), "Successfully empty details remain valid");
		assertNotNull(editor.prepareDuplicate(before), "Retry succeeds after the read failures are removed");
		ProductAttributesPanel attributes = field(editor, "productAttributes", ProductAttributesPanel.class);
		try (Statement sql = session.getConnection().createStatement()) {
			sql.executeUpdate("RENAME TABLE PRODUCT_ATTRIBUTES TO UNAVAILABLE_ATTRIBUTES");
			try {
				attributes.load("source");
			} finally {
				sql.executeUpdate("RENAME TABLE UNAVAILABLE_ATTRIBUTES TO PRODUCT_ATTRIBUTES");
			}
		}
		field(editor, "m_jCode", JTextField.class).setText("unread-attributes");
		answerDialog(() -> assertThrows(com.openbravo.basic.BasicException.class, panel::duplicateProduct),
				"confirm.save");
		assertEquals("Blue", BrandServiceTest.value(session.getConnection(), "PRODUCT_ATTRIBUTES", "PRODUCT_ID",
				"source", "ATTRIBUTE_VALUE"), "Unread attributes must not be deleted on recovery");
		assertEquals("source", BrandServiceTest.value(session.getConnection(), "PRODUCTS", "ID", "source", "CODE"),
				"Rejected replacement rolls back the product update");
		assertEquals(BrowsableEditableData.ST_UPDATE, panel.data().getState());
		assertTrue(panel.dirty().isDirty());
		assertThrows(com.openbravo.basic.BasicException.class, () -> attributes.save("source"),
				"A failed load remains invalid until a successful reload");
		panel.data().refreshCurrent();
		assertEquals(List.of("Colour", "Blue"), attributes.batchSnapshot());
		attributes.load("empty-details");
		assertDoesNotThrow(() -> attributes.save("empty-details"), "A successfully loaded empty set is valid");
		panel.data().refreshCurrent();
		assertNotNull(editor.prepareDuplicate(before));
	}

	private static void verifyCorruptImages(TestPanel panel, ProductsEditor editor, Session session) throws Exception {
		byte[] original;
		try (Statement sql = session.getConnection().createStatement();
				var row = sql.executeQuery("SELECT IMAGE FROM PRODUCTS WHERE ID = 'source'")) {
			assertTrue(row.next());
			original = row.getBytes(1);
		}
		try (var update = session.getConnection()
				.prepareStatement("UPDATE PRODUCTS SET IMAGE = ? WHERE ID = 'source'")) {
			try {
				for (byte[] corrupt : new byte[][]{{1, 2, 3}, java.util.Arrays.copyOf(original, 20)}) {
					update.setBytes(1, corrupt);
					update.executeUpdate();
					assertThrows(com.openbravo.basic.BasicException.class, panel::duplicateProduct);
					assertEquals(BrowsableEditableData.ST_UPDATE, panel.data().getState());
					assertFalse(panel.dirty().isDirty());
					try (Statement sql = session.getConnection().createStatement();
							var row = sql.executeQuery("SELECT IMAGE FROM PRODUCTS WHERE ID = 'source'")) {
						assertTrue(row.next());
						assertArrayEquals(corrupt, row.getBytes(1), "Duplication must not rewrite source image bytes");
					}
				}
			} finally {
				update.setBytes(1, original);
				update.executeUpdate();
			}
		}
		assertEquals(Color.RED.getRGB(), editor.prepareDuplicate(editor.createValue()).image().getRGB(1, 1));
	}

	private static void verifyAliasIdentityAndFailures(TestPanel panel, ProductsEditor editor, Session session,
			String savedId) throws Exception {
		try (var sql = session.getConnection()
				.prepareStatement("INSERT INTO BARCODE_TABLE (PID, CODE) VALUES (?, ?)")) {
			sql.setString(1, savedId);
			sql.setString(2, "preserved-alias");
			sql.executeUpdate();
		}
		JButton aliases = buttons(editor).stream()
				.filter(button -> AppLocal.getIntString("button.productbarcodes").equals(button.getText())).findFirst()
				.orElseThrow();
		aliases.doClick();
		JFrame window = java.util.Arrays.stream(Window.getWindows())
				.filter(candidate -> candidate instanceof JFrame && candidate.isShowing())
				.map(candidate -> (JFrame) candidate)
				.filter(candidate -> buttons(candidate).stream().anyMatch(button -> "Afegeix".equals(button.getText())))
				.findFirst().orElseThrow();
		try {
			List<JTextField> fields = new ArrayList<>();
			for (Component child : window.getContentPane().getComponents())
				if (child instanceof JTextField field)
					fields.add(field);
			assertEquals("preserved-alias", fields.get(0).getText());
			JButton submit = buttons(window).stream().filter(button -> "Afegeix".equals(button.getText())).findFirst()
					.orElseThrow();
			field(editor, "m_jDuplicate", JButton.class).doClick();
			assertEquals(BrowsableEditableData.ST_INSERT, panel.data().getState());
			String draftId = (String) ((Object[]) editor.createValue())[0];
			answerDialog(aliases::doClick, null);
			fields.get(0).setText("X".repeat(300));
			answerDialog(submit::doClick, null);
			assertTrue(window.isShowing(), "A failed alias save leaves the window open for retry");
			assertEquals("preserved-alias",
					BrandServiceTest.value(session.getConnection(), "BARCODE_TABLE", "PID", savedId, "CODE"),
					"Failed replacement rolls back the alias deletion");
			fields.get(0).setText("updated-alias");
			submit.doClick();
			assertFalse(window.isShowing());
			assertEquals("updated-alias",
					BrandServiceTest.value(session.getConnection(), "BARCODE_TABLE", "PID", savedId, "CODE"));
			assertNull(BrandServiceTest.value(session.getConnection(), "BARCODE_TABLE", "PID", draftId, "CODE"));
			field(editor, "m_jDiscard", JButton.class).doClick();
		} finally {
			window.dispose();
		}
	}

	private static <T> T field(Object object, String name, Class<T> type) throws Exception {
		Class<?> owner = object.getClass();
		while (owner != null) {
			try {
				Field field = owner.getDeclaredField(name);
				field.setAccessible(true);
				return type.cast(field.get(object));
			} catch (NoSuchFieldException error) {
				owner = owner.getSuperclass();
			}
		}
		throw new NoSuchFieldException(name);
	}

	private static void answerDialog(Runnable action, String key) {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		AtomicInteger answered = new AtomicInteger();
		long deadline = System.currentTimeMillis() + 5000;
		Timer timer = new Timer(25, null);
		timer.addActionListener(event -> {
			try {
				if (System.currentTimeMillis() > deadline)
					throw new AssertionError("Dialog timed out");
				for (Window window : Window.getWindows()) {
					if (!(window instanceof JDialog dialog) || !dialog.isShowing())
						continue;
					if (answered.incrementAndGet() != 1)
						throw new AssertionError("Unexpected additional dialog: " + dialog.getTitle());
					List<JButton> buttons = buttons(dialog);
					if (key == null) {
						JButton defaultButton = dialog.getRootPane().getDefaultButton();
						(defaultButton == null ? buttons.get(0) : defaultButton).doClick();
					} else {
						assertEquals(LocalRes.getIntString("confirm.cancel"),
								dialog.getRootPane().getDefaultButton().getText());
						buttons.stream().filter(button -> LocalRes.getIntString(key).equals(button.getText()))
								.findFirst().orElseThrow().doClick();
					}
				}
			} catch (Throwable error) {
				failure.set(error);
				for (Window window : Window.getWindows())
					if (window instanceof JDialog)
						window.dispose();
				timer.stop();
			}
		});
		timer.start();
		try {
			action.run();
		} finally {
			timer.stop();
		}
		if (failure.get() != null)
			throw new AssertionError(failure.get());
		assertEquals(1, answered.get());
	}

	private static List<JButton> buttons(Container root) {
		List<JButton> result = new ArrayList<>();
		for (Component child : root.getComponents()) {
			if (child instanceof JButton button)
				result.add(button);
			if (child instanceof Container container)
				result.addAll(buttons(container));
		}
		return result;
	}

	private static void layout(Container root) {
		root.doLayout();
		for (Component child : root.getComponents())
			if (child instanceof Container container)
				layout(container);
	}
}
