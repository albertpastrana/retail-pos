package com.openbravo.data.user;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.loader.LocalRes;
import com.openbravo.pos.forms.AppLocal;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class PendingChangesDialogTest {

	@Test
	void translatedNavigationKeepsCancelDiscardAndSaveSemantics() throws Exception {
		Locale previous = Locale.getDefault();
		// LocalRes caches the startup locale. Model three separate application starts.
		var resources = LocalRes.class.getDeclaredField("m_resources");
		resources.setAccessible(true);
		Object previousResources = resources.get(null);
		try {
			for (String language : List.of("en", "es", "ca")) {
				AppLocal.setLocale(Locale.forLanguageTag(language));
				var translated = new com.openbravo.beans.LocaleResources();
				translated.addBundleName("data_messages");
				resources.set(null, translated);
				for (String action : List.of("cancel", "discard", "save")) {
					SwingUtilities.invokeAndWait(() -> {
						try {
							verify(language, action);
						} catch (Exception failure) {
							throw new RuntimeException(failure);
						}
					});
				}
			}
		} finally {
			resources.set(null, previousResources);
			AppLocal.setLocale(previous);
		}
	}

	private static void verify(String language, String action) throws Exception {
		DirtyManager dirty = new DirtyManager();
		TextEditor editor = new TextEditor(dirty);
		AtomicReference<Object> persisted = new AtomicReference<>();
		AtomicInteger saves = new AtomicInteger();
		SaveProvider save = new SaveProvider(null, null, null) {
			@Override
			public boolean canUpdate() {
				return true;
			}
			@Override
			public int updateData(Object value) {
				persisted.set(value);
				saves.incrementAndGet();
				return 1;
			}
		};
		BrowsableData rows = new BrowsableData(null, save);
		rows.loadList(new ArrayList<>(List.of("stored", "second")));
		BrowsableEditableData data = new BrowsableEditableData(rows, editor, dirty);
		data.moveTo(0);
		JFrame frame = new JFrame("Pending changes test");
		frame.add(editor);
		frame.pack();
		frame.setVisible(true);
		data.setNavigationComponent(editor);
		editor.text.setText("pending");
		assertTrue(dirty.isDirty());
		AtomicReference<Throwable> failure = new AtomicReference<>();
		AtomicInteger dialogs = new AtomicInteger();
		long deadline = System.currentTimeMillis() + 5000;
		Timer timer = new Timer(25, null);
		timer.addActionListener(event -> {
			try {
				if (System.currentTimeMillis() > deadline)
					throw new AssertionError("Pending-change dialog timed out");
				for (Window window : Window.getWindows()) {
					if (!(window instanceof JDialog dialog) || !dialog.isShowing() || dialog.getOwner() != frame)
						continue;
					timer.stop();
					dialogs.incrementAndGet();
					String title = switch (language) {
						case "es" -> "Cambios sin guardar";
						case "ca" -> "Canvis sense desar";
						default -> "Unsaved changes";
					};
					String message = switch (language) {
						case "es" -> "Tienes cambios sin guardar.";
						case "ca" -> "Tens canvis sense desar.";
						default -> "You have unsaved changes.";
					};
					assertEquals(title, dialog.getTitle());
					assertEquals(message, components(dialog, JOptionPane.class).get(0).getMessage());
					List<JButton> buttons = components(dialog, JButton.class);
					assertEquals(3, buttons.size());
					assertEquals(LocalRes.getIntString("confirm.cancel"),
							dialog.getRootPane().getDefaultButton().getText());
					for (JButton button : buttons)
						assertTrue(
								button.getWidth() >= button.getFontMetrics(button.getFont()).stringWidth(
										button.getText()) + button.getInsets().left + button.getInsets().right,
								button.getText());
					Path images = Path.of(System.getProperty("pos.test.outputDir", "build"), "pending-changes-review");
					Files.createDirectories(images);
					BufferedImage image = new BufferedImage(dialog.getWidth(), dialog.getHeight(),
							BufferedImage.TYPE_INT_RGB);
					var graphics = image.createGraphics();
					try {
						dialog.printAll(graphics);
					} finally {
						graphics.dispose();
					}
					ImageIO.write(image, "png", images.resolve(language + "-" + action + ".png").toFile());
					if (action.equals("cancel")) {
						dialog.getRootPane().getDefaultButton().doClick();
					} else {
						buttons.stream()
								.filter(button -> LocalRes.getIntString("confirm." + action).equals(button.getText()))
								.findFirst().orElseThrow().doClick();
					}
				}
			} catch (Throwable error) {
				failure.set(error);
				for (Window window : Window.getWindows())
					if (window instanceof JDialog && window.getOwner() == frame)
						window.dispose();
				timer.stop();
			}
		});
		try {
			timer.start();
			data.moveTo(1);
			if (failure.get() != null)
				throw new AssertionError(failure.get());
			assertEquals(1, dialogs.get());
			assertEquals(action.equals("cancel") ? 0 : 1, data.getIndex());
			assertEquals(action.equals("cancel"), dirty.isDirty());
			assertEquals(action.equals("cancel") ? "pending" : "second", editor.text.getText());
			assertEquals(action.equals("save") ? 1 : 0, saves.get());
			assertEquals(action.equals("save") ? "pending" : null, persisted.get());
			assertEquals(action.equals("save") ? "pending" : "stored", rows.getElementAt(0));
		} finally {
			timer.stop();
			frame.dispose();
		}
	}

	private static <T> List<T> components(Container root, Class<T> type) {
		List<T> result = new ArrayList<>();
		for (Component component : root.getComponents()) {
			if (type.isInstance(component))
				result.add(type.cast(component));
			if (component instanceof Container container)
				result.addAll(components(container, type));
		}
		return result;
	}

	private static class TextEditor extends JPanel implements EditorRecord {
		final JTextField text = new JTextField(15);
		TextEditor(DirtyManager dirty) {
			add(text);
			text.getDocument().addDocumentListener(dirty);
		}
		public Object createValue() {
			return text.getText();
		}
		public void writeValueEOF() {
			text.setText("");
		}
		public void writeValueInsert() {
			text.setText("");
		}
		public void writeValueEdit(Object value) {
			text.setText((String) value);
		}
		public void writeValueDelete(Object value) {
			writeValueEdit(value);
		}
		public void refresh() {
		}
		public Component getComponent() {
			return this;
		}
	}
}
