package com.openbravo.pos.theme;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.inventory.ReplenishmentPanel;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;
import javax.swing.LookAndFeel;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ModalDialogEmphasisTest {
	private final Locale originalLocale = Locale.getDefault();
	private final String originalScale = System.getProperty("flatlaf.uiScale");
	private final LookAndFeel originalTheme = UIManager.getLookAndFeel();

	@AfterEach
	void cleanup() throws Exception {
		edt(() -> {
			for (Window window : Window.getWindows())
				window.dispose();
			ModalDialogEmphasis.uninstall();
			AppLocal.setLocale(originalLocale);
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			try {
				UIManager.setLookAndFeel(originalTheme);
			} catch (javax.swing.UnsupportedLookAndFeelException error) {
				throw new AssertionError(error);
			}
			// Theme registration is process-wide; leave its hook available to later tests.
			ModalDialogEmphasis.install();
			return null;
		});
	}

	@Test
	void realConfirmationRendersBeforeAndAfterInBothThemesLanguagesAndScales() throws Exception {
		for (String language : new String[]{"en", "es", "ca"})
			for (boolean dark : new boolean[]{false, true})
				for (String scale : new String[]{"1", "1.5"}) {
					String name = language + "-" + (dark ? "dark" : "light") + "-" + scale;
					JFrame owner = preview(language, dark, scale);
					try {
						int result = drive(owner, () -> DialogEmphasisPreview.showConfirmation(owner, language),
								dialog -> {
									assertEquals(1, scrims(owner).length);
									assertEquals(0, scrims(dialog).length, "The active dialog must not be dimmed");
									assertFalse(scrims(owner)[0].isFocusable());
									assertEquals(AppLocal.getIntString("confirm.cancel"),
											dialog.getRootPane().getDefaultButton().getText());
									assertUnclippedButtons(dialog);
									BufferedImage after = scene(owner, dialog);
									ModalDialogEmphasis.uninstall();
									BufferedImage before = scene(owner, dialog);
									assertNotEquals(before.getRGB(3, 3), after.getRGB(3, 3),
											"The rendered background must visibly change");
									// The active dialog's pixels are not affected by its owner's scrim.
									int centerX = after.getWidth() / 2;
									int centerY = after.getHeight() / 2;
									assertEquals(before.getRGB(centerX, centerY), after.getRGB(centerX, centerY));
									ModalDialogEmphasis.install();
									assertEquals(1, scrims(owner).length);
									Color scrim = UIManager.getColor("retailpos.modalScrim");
									assertEquals(dark ? 115 : 82, scrim.getAlpha());
									save(before, name + "-before");
									save(after, name + "-after");
									activateEscape(dialog.getRootPane());
								});
						assertEquals(javax.swing.JOptionPane.NO_OPTION, result);
						edt(() -> {
							assertEquals(0, scrims(owner).length, "Escape must remove the scrim");
							return null;
						});
					} finally {
						edt(() -> {
							owner.dispose();
							return null;
						});
					}
				}
	}

	@Test
	void nestedModalDimsItsParentOnlyOnceAndPreservesExistingGlassPane() throws Exception {
		JFrame owner = preview("ca", false, "1");
		JPanel glass = new JPanel();
		glass.setOpaque(false);
		edt(() -> {
			owner.setGlassPane(glass);
			glass.setVisible(true);
			return null;
		});
		drive(owner, () -> {
			JDialog parent = modal(owner);
			try {
				parent.setVisible(true);
				return null;
			} finally {
				parent.dispose();
			}
		}, parent -> {
			assertSame(glass, owner.getGlassPane());
			assertTrue(glass.isVisible());
			assertEquals(1, scrims(owner).length);
			assertEquals(0, scrims(parent).length);
			runModal(parent, () -> {
				JDialog child = modal(parent);
				try {
					child.setVisible(true);
					return null;
				} finally {
					child.dispose();
				}
			}, child -> {
				assertEquals(1, scrims(owner).length);
				assertEquals(1, scrims(parent).length);
				assertEquals(0, scrims(child).length);
				child.dispose();
			});
			assertEquals(0, scrims(parent).length);
			assertEquals(1, scrims(owner).length);
			parent.dispose();
		});
		edt(() -> {
			assertEquals(0, scrims(owner).length);
			assertSame(glass, owner.getGlassPane());
			assertTrue(glass.isVisible());
			return null;
		});
	}

	@Test
	void modelessWindowsAreUntouchedAndReusedModalCleansUpAfterHideAndDispose() throws Exception {
		JFrame owner = preview("en", false, "1");
		JDialog dialog = edt(() -> modal(owner));
		edt(() -> {
			dialog.setModalityType(Dialog.ModalityType.MODELESS);
			dialog.setVisible(true);
			return null;
		});
		edt(() -> {
			assertEquals(0, scrims(owner).length);
			dialog.setVisible(false);
			dialog.setModal(true);
			return null;
		});
		for (int attempt = 0; attempt < 2; attempt++) {
			boolean dispose = attempt == 1;
			drive(owner, () -> {
				dialog.setVisible(true);
				return null;
			}, visible -> {
				assertSame(dialog, visible);
				assertEquals(1, scrims(owner).length);
				if (dispose)
					visible.dispose();
				else
					visible.setVisible(false);
			});
			edt(() -> {
				assertEquals(0, scrims(owner).length);
				return null;
			});
		}
	}

	@Test
	void replenishmentUsesOnlyTheSharedScrimAndNeverReplacesTheGlassPane() throws Exception {
		for (boolean dark : new boolean[]{false, true}) {
			JFrame owner = preview("ca", dark, "1");
			Component glass = edt(owner::getGlassPane);
			ReplenishmentPanel panel = edt(() -> {
				ReplenishmentPanel replenishment = new ReplenishmentPanel();
				owner.getContentPane().add(replenishment, java.awt.BorderLayout.EAST);
				return replenishment;
			});
			var showOverlay = ReplenishmentPanel.class.getDeclaredMethod("showOverlayDialog", JDialog.class);
			showOverlay.setAccessible(true);
			drive(owner, () -> {
				try {
					showOverlay.invoke(panel, modal(owner));
				} catch (ReflectiveOperationException error) {
					throw new AssertionError(error);
				}
				return null;
			}, dialog -> {
				assertSame(glass, owner.getGlassPane(), "Replenishment must not add another scrim");
				assertFalse(glass.isVisible());
				assertEquals(1, scrims(owner).length);
				dialog.dispose();
			});
			edt(() -> {
				assertSame(glass, owner.getGlassPane());
				assertEquals(0, scrims(owner).length);
				owner.dispose();
				return null;
			});
		}
	}

	@Test
	void scrimTracksOwnerResizeAndUninstallRemovesItsResizeListener() throws Exception {
		JFrame owner = preview("es", true, "1");
		int initialListeners = edt(() -> owner.getLayeredPane().getComponentListeners().length);
		drive(owner, () -> {
			JDialog dialog = modal(owner);
			try {
				dialog.setVisible(true);
				return null;
			} finally {
				dialog.dispose();
			}
		}, dialog -> {
			owner.setSize(owner.getWidth() + 120, owner.getHeight() + 60);
			owner.validate();
			// Deliver the same resize event normally queued by AWT, without timing sleeps.
			owner.getLayeredPane().dispatchEvent(new java.awt.event.ComponentEvent(owner.getLayeredPane(),
					java.awt.event.ComponentEvent.COMPONENT_RESIZED));
			JComponent scrim = scrims(owner)[0];
			assertEquals(new Rectangle(0, 0, owner.getLayeredPane().getWidth(), owner.getLayeredPane().getHeight()),
					scrim.getBounds());
			assertEquals(initialListeners + 1, owner.getLayeredPane().getComponentListeners().length);
			ModalDialogEmphasis.install();
			assertEquals(1, scrims(owner).length, "Installation must be idempotent");
			ModalDialogEmphasis.uninstall();
			assertEquals(0, scrims(owner).length);
			assertEquals(initialListeners, owner.getLayeredPane().getComponentListeners().length);
			dialog.dispose();
		});
	}

	private static JFrame preview(String language, boolean dark, String scale) throws Exception {
		return edt(() -> {
			System.setProperty("flatlaf.uiScale", scale);
			RetailPOSTheme.registerDefaultsSource();
			DialogEmphasisPreview.setTheme(dark);
			ModalDialogEmphasis.install();
			JFrame frame = DialogEmphasisPreview.createFrame(language);
			frame.setVisible(true);
			return frame;
		});
	}

	private static JDialog modal(Window owner) {
		JDialog dialog = new JDialog(owner, "Modal", Dialog.ModalityType.DOCUMENT_MODAL);
		dialog.add(new JLabel("Dialog content"));
		dialog.pack();
		dialog.setLocationRelativeTo(owner);
		return dialog;
	}

	private static JComponent[] scrims(RootPaneContainer owner) {
		return Arrays.stream(owner.getLayeredPane().getComponents())
				.filter(component -> "retailpos.modalScrim".equals(component.getName())).toArray(JComponent[]::new);
	}

	private static <T> T drive(Window owner, Supplier<T> show, Consumer<JDialog> inspect) throws Exception {
		T value = edt(() -> runModal(owner, show, inspect));
		edt(() -> null); // Drain queued COMPONENT_HIDDEN / WINDOW_CLOSED events.
		return value;
	}

	private static <T> T runModal(Window owner, Supplier<T> show, Consumer<JDialog> inspect) {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		long deadline = System.currentTimeMillis() + 5000;
		Timer timer = new Timer(80, null);
		timer.addActionListener(event -> {
			try {
				JDialog dialog = Arrays.stream(owner.getOwnedWindows()).filter(Window::isShowing)
						.filter(JDialog.class::isInstance).map(JDialog.class::cast).findFirst().orElse(null);
				if (dialog == null) {
					if (System.currentTimeMillis() > deadline)
						throw new AssertionError("Modal did not appear");
					return;
				}
				timer.stop();
				inspect.accept(dialog);
			} catch (Throwable error) {
				failure.set(error);
				for (Window window : owner.getOwnedWindows())
					window.dispose();
				timer.stop();
			}
		});
		try {
			timer.start();
			T value = show.get();
			if (failure.get() != null)
				throw new AssertionError(failure.get());
			return value;
		} finally {
			timer.stop();
		}
	}

	private static void assertUnclippedButtons(Container root) {
		for (Component child : root.getComponents()) {
			if (child instanceof JButton button && button.getText() != null) {
				var insets = button.getInsets();
				assertTrue(button.getWidth() >= button.getFontMetrics(button.getFont()).stringWidth(button.getText())
						+ insets.left + insets.right, button.getText());
			}
			if (child instanceof Container container)
				assertUnclippedButtons(container);
		}
	}

	private static void activateEscape(JRootPane root) {
		Object binding = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke("ESCAPE"));
		assertNotNull(binding);
		root.getActionMap().get(binding).actionPerformed(new ActionEvent(root, ActionEvent.ACTION_PERFORMED, "ESCAPE"));
	}

	/**
	 * Actual Swing renders composited without capturing unrelated desktop windows.
	 */
	private static BufferedImage scene(JFrame owner, JDialog dialog) {
		JRootPane background = owner.getRootPane();
		BufferedImage image = new BufferedImage(background.getWidth(), background.getHeight(),
				BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = image.createGraphics();
		try {
			background.printAll(graphics);
			JRootPane foreground = dialog.getRootPane();
			Graphics2D overlay = (Graphics2D) graphics.create((image.getWidth() - foreground.getWidth()) / 2,
					(image.getHeight() - foreground.getHeight()) / 2, foreground.getWidth(), foreground.getHeight());
			try {
				foreground.printAll(overlay);
			} finally {
				overlay.dispose();
			}
		} finally {
			graphics.dispose();
		}
		return image;
	}

	private static void save(BufferedImage image, String name) {
		try {
			Path directory = Path.of("build", "dialog-emphasis-preview");
			Files.createDirectories(directory);
			ImageIO.write(image, "png", directory.resolve(name + ".png").toFile());
		} catch (java.io.IOException error) {
			throw new AssertionError(error);
		}
	}

	private static <T> T edt(Supplier<T> action) throws Exception {
		AtomicReference<T> result = new AtomicReference<>();
		AtomicReference<Throwable> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			try {
				result.set(action.get());
			} catch (Throwable error) {
				failure.set(error);
			}
		});
		if (failure.get() != null)
			throw new AssertionError(failure.get());
		return result.get();
	}
}
