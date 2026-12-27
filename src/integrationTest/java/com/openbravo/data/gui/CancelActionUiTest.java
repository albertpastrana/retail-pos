package com.openbravo.data.gui;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.ui.FlatButtonUI;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.beans.JPasswordDialog;
import com.openbravo.pos.customers.CustomersPanel;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.sales.JTicketsBagTicket;
import com.openbravo.pos.sales.JTicketsBagTicketBag;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class CancelActionUiTest {

	@Test
	void confirmationsKeepSafeEnterAndSecondaryAppearanceAcrossThemesLanguagesAndScales() throws Exception {
		withConfigurations(configuration -> {
			String safe = AppLocal.getIntString("confirm.cancel");
			String apply = AppLocal.getIntString("confirm.save");
			for (boolean destructive : new boolean[]{false, true}) {
				int result = drive(
						parent -> JConfirmationDialog.show(parent, "Confirmation", "Actions", safe, apply, destructive),
						dialog -> {
							JButton cancel = button(dialog, safe);
							JButton confirm = button(dialog, apply);
							assertOrder(dialog, cancel, confirm);
							assertSame(cancel, dialog.getRootPane().getDefaultButton());
							assertSecondary(cancel);
							assertEquals(destructive ? RetailPOSColors.surface100() : RetailPOSColors.brand(),
									confirm.getBackground());
							if (destructive) {
								assertEquals(RetailPOSColors.dangerText(), confirm.getForeground());
								assertStyle(confirm, "borderColor", RetailPOSColors.danger());
							}
							assertSame(confirm, dialog.getFocusTraversalPolicy().getComponentAfter(dialog, cancel));
							snapshot(dialog, configuration + "-confirmation-" + destructive);
							dialog.setSize(dialog.getWidth() + 180, dialog.getHeight() + 80);
							dialog.validate();
							assertOrder(dialog, cancel, confirm);
							activateKey(dialog.getRootPane(), "ENTER");
						});
				assertEquals(JOptionPane.NO_OPTION, result, "Enter must not apply or delete");
			}
			for (int selected = 0; selected < 3; selected++) {
				String discard = AppLocal.getIntString("confirm.discard");
				int option = selected;
				int result = drive(parent -> JConfirmationDialog.show(parent, "Pending changes", "Actions", safe,
						discard, apply, false), dialog -> {
							assertOrder(dialog, button(dialog, safe), button(dialog, discard), button(dialog, apply));
							assertSecondary(button(dialog, safe));
							assertSecondary(button(dialog, discard));
							button(dialog, new String[]{safe, discard, apply}[option]).doClick(0);
						});
				assertEquals(
						new int[]{JOptionPane.CANCEL_OPTION, JOptionPane.NO_OPTION, JOptionPane.YES_OPTION}[option],
						result);
			}
		});
	}

	@Test
	void escapeWindowCloseAndEveryExplicitOptionKeepTheirResultMappings() throws Exception {
		withConfigurations(configuration -> {
			String safe = AppLocal.getIntString("confirm.cancel");
			String apply = AppLocal.getIntString("confirm.save");
			assertEquals(JOptionPane.NO_OPTION,
					drive(parent -> JConfirmationDialog.show(parent, "Close", "Actions", safe, apply, true),
							dialog -> activateKey(dialog.getRootPane(), "ESCAPE")).intValue());
			assertEquals(JOptionPane.CANCEL_OPTION,
					drive(parent -> JConfirmationDialog.show(parent, "Close", "Actions", safe, "Alternative", apply,
							false), dialog -> dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING)))
							.intValue());
			String[] options = {safe, AppLocal.getIntString("Button.DemoContinue"),
					AppLocal.getIntString("Button.DemoCopy"), AppLocal.getIntString("Button.DemoEmpty")};
			for (int index = 0; index < options.length; index++) {
				int selected = index;
				assertEquals(index, drive(parent -> JConfirmationDialog.showOptions(parent, "Demo", "Actions",
						JOptionPane.QUESTION_MESSAGE, options, 0, false), dialog -> {
							assertOrder(dialog, button(dialog, options[0]), button(dialog, options[1]),
									button(dialog, options[2]), button(dialog, options[3]));
							assertSecondary(button(dialog, safe));
							button(dialog, options[selected]).doClick(0);
						}).intValue());
			}
		});
	}

	@Test
	void inputPromptsKeepTextSelectionAndCancelSeparateFromChoiceValues() throws Exception {
		withConfigurations(configuration -> {
			String safe = AppLocal.getIntString("confirm.cancel");
			String accept = AppLocal.getIntString("Button.OK");
			assertEquals("New brand", drive(
					parent -> JConfirmationDialog.showInput(parent, "Name", "Input", safe, accept, null, "Old brand"),
					dialog -> {
						JTextField input = components(dialog, JTextField.class).get(0);
						assertEquals("Old brand", input.getSelectedText());
						input.setText("New brand");
						assertOrder(dialog, button(dialog, safe), button(dialog, accept));
						assertSecondary(button(dialog, safe));
						input.postActionEvent();
					}));
			assertNull(
					drive(parent -> JConfirmationDialog.showInput(parent, "Name", "Input", safe, accept, null, "Old"),
							dialog -> activateKey(dialog.getRootPane(), "ESCAPE")));
			assertNull(drive(parent -> JConfirmationDialog.showInput(parent, "Rule", "Input", safe, accept,
					new Object[]{"Source rule", "Target rule"}, null), dialog -> {
						JComboBox<?> input = components(dialog, JComboBox.class).get(0);
						assertNull(input.getSelectedItem());
						assertEquals(2, input.getItemCount(), "Cancel is not a data value");
						assertFalse(button(dialog, accept).isEnabled());
						button(dialog, safe).doClick(0);
					}));
			assertEquals("Target rule", drive(parent -> JConfirmationDialog.showInput(parent, "Rule", "Input", safe,
					accept, new Object[]{"Source rule", "Target rule"}, "Source rule"), dialog -> {
						JComboBox<?> input = components(dialog, JComboBox.class).get(0);
						assertEquals("Source rule", input.getSelectedItem());
						input.setSelectedIndex(1);
						button(dialog, accept).doClick(0);
					}));
		});
	}

	@Test
	void correctedCustomerPasswordAndTicketBarsRenderCancelFirst() throws Exception {
		withConfigurations(configuration -> {
			CustomersPanel customers = new CustomersPanel();
			JButton cancel = field(customers, "cancel", JButton.class);
			JButton save = field(customers, "save", JButton.class);
			for (int width : new int[]{980, 1280}) {
				customers.setSize(width, 800);
				layout(customers);
				assertOrder(customers, cancel, save);
			}
			snapshot(customers, configuration + "-customers");
			JPasswordDialog password = new JPasswordDialog((Frame) null, false);
			try {
				password.pack();
				assertOrder(password, field(password, "jcmdCancel", JButton.class),
						field(password, "jcmdOK", JButton.class));
				assertSame(field(password, "jcmdOK", JButton.class), password.getRootPane().getDefaultButton());
				snapshot(password.getContentPane(), configuration + "-password");
			} finally {
				password.dispose();
			}
			JTicketsBagTicketBag tickets = new JTicketsBagTicketBag(null);
			tickets.showEdit();
			tickets.setSize(tickets.getPreferredSize());
			layout(tickets);
			assertOrder(tickets, field(tickets, "m_jBtnCancel", JButton.class),
					field(tickets, "m_jBtnDelete", JButton.class));
			snapshot(tickets, configuration + "-ticket-actions");
		});
	}

	@Test
	void giftReceiptCancelDoesNotPrintAndPrintKeepsItsDefault() throws Exception {
		var confirm = JTicketsBagTicket.class.getDeclaredMethod("confirmGiftReceipt", Component.class,
				JComponent.class);
		confirm.setAccessible(true);
		withConfigurations(configuration -> {
			for (boolean print : new boolean[]{false, true}) {
				boolean result = drive(parent -> {
					try {
						return (boolean) confirm.invoke(null, parent, new JLabel("Gift receipt lines"));
					} catch (ReflectiveOperationException error) {
						throw new AssertionError(error);
					}
				}, dialog -> {
					JButton cancel = button(dialog, AppLocal.getIntString("button.cancelselection"));
					JButton primary = button(dialog, AppLocal.getIntString("button.print"));
					assertOrder(dialog, cancel, primary);
					assertSecondary(cancel);
					assertSame(primary, dialog.getRootPane().getDefaultButton());
					if (print)
						activateKey(dialog.getRootPane(), "ENTER");
					else
						cancel.doClick(0);
				});
				assertEquals(print, result);
			}
		});
	}

	@Test
	void standardFileChoosersKeepNavigationAndApproveCancelActionsWithConsistentFooter() throws Exception {
		withConfigurations(configuration -> {
			for (int type : new int[]{JFileChooser.OPEN_DIALOG, JFileChooser.SAVE_DIALOG}) {
				JPosFileChooser chooser = new JPosFileChooser();
				chooser.setDialogType(type);
				chooser.setFileSelectionMode(
						type == JFileChooser.OPEN_DIALOG ? JFileChooser.DIRECTORIES_ONLY : JFileChooser.FILES_ONLY);
				JFrame frame = new JFrame();
				try {
					frame.add(chooser);
					frame.pack();
					JButton approve = chooser.getUI().getDefaultButton(chooser);
					JButton cancel = (JButton) approve.getParent().getComponent(0);
					assertNotSame(approve, cancel);
					assertOrder(chooser, cancel, approve);
					assertSecondary(cancel);
					assertTrue(cancel.getHeight() >= UIScale.scale(48));
					List<String> actions = new ArrayList<>();
					chooser.addActionListener(event -> actions.add(event.getActionCommand()));
					cancel.doClick(0);
					// Approval is handled by the real delegate and needs a valid selection.
					chooser.setSelectedFile(type == JFileChooser.OPEN_DIALOG
							? chooser.getCurrentDirectory()
							: new java.io.File(chooser.getCurrentDirectory(), "cancel-actions-review.txt"));
					approve.doClick(0);
					assertEquals(JFileChooser.CANCEL_SELECTION, actions.get(0));
					assertTrue(actions.contains(JFileChooser.APPROVE_SELECTION));
					snapshot(chooser, configuration + "-files-" + type);
					chooser.updateUI();
					frame.pack();
					approve = chooser.getUI().getDefaultButton(chooser);
					cancel = (JButton) approve.getParent().getComponent(0);
					assertOrder(chooser, cancel, approve);
					assertSecondary(cancel);
				} finally {
					frame.dispose();
				}
			}
		});
	}

	private static void assertSecondary(JButton button) {
		for (String key : List.of("background", "focusedBackground", "hoverBackground", "default.background",
				"default.focusedBackground", "default.hoverBackground"))
			assertStyle(button, key, RetailPOSColors.surface100());
		for (String key : List.of("foreground", "focusedForeground", "hoverForeground", "pressedForeground",
				"default.foreground", "default.focusedForeground", "default.hoverForeground",
				"default.pressedForeground"))
			assertStyle(button, key, RetailPOSColors.ink());
		for (String key : List.of("pressedBackground", "default.pressedBackground"))
			assertStyle(button, key, RetailPOSColors.surface200());
		assertStyle(button, "default.borderColor", RetailPOSColors.border());
		assertStyle(button, "default.boldText", false);
		for (int state = 0; state < 3; state++) {
			button.getModel().setRollover(state > 0);
			button.getModel().setArmed(state == 2);
			button.getModel().setPressed(state == 2);
			BufferedImage image = new BufferedImage(button.getWidth(), button.getHeight(), BufferedImage.TYPE_INT_RGB);
			Graphics2D graphics = image.createGraphics();
			try {
				button.printAll(graphics);
			} finally {
				graphics.dispose();
			}
			int y = button.getInsets().top + UIScale.scale(2);
			assertEquals((state == 2 ? RetailPOSColors.surface200() : RetailPOSColors.surface100()).getRGB(),
					image.getRGB(button.getWidth() / 2, y), "Rendered cancel background, state " + state);
		}
		// Disarm before releasing, otherwise a simulated press would cancel the dialog.
		button.getModel().setArmed(false);
		button.getModel().setPressed(false);
		button.getModel().setRollover(false);
	}

	private static void assertStyle(JButton button, String key, Object expected) {
		Object actual = switch (key) {
			case "background" -> button.getBackground();
			case "foreground" -> button.getForeground();
			default -> ((FlatButtonUI) button.getUI()).getStyleableValue(button, key);
		};
		assertEquals(expected, actual, key);
	}

	private static void assertOrder(Container root, JButton... buttons) {
		int right = -1;
		Integer y = null;
		for (JButton button : buttons) {
			Rectangle bounds = SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), root);
			assertTrue(bounds.width > 0 && bounds.height > 0, button.getText());
			assertTrue(bounds.x >= right, button.getText() + " overlaps or precedes the previous action");
			if (y != null)
				assertEquals(y.intValue(), bounds.y, "Actions must stay on the same row");
			y = bounds.y;
			right = bounds.x + bounds.width;
			assertTrue(right <= root.getWidth(), button.getText() + " is clipped");
			Rectangle view = new Rectangle(0, 0, button.getWidth() - button.getInsets().left - button.getInsets().right,
					button.getHeight() - button.getInsets().top - button.getInsets().bottom);
			String rendered = SwingUtilities.layoutCompoundLabel(button, button.getFontMetrics(button.getFont()),
					button.getText(), button.getIcon(), button.getVerticalAlignment(), button.getHorizontalAlignment(),
					button.getVerticalTextPosition(), button.getHorizontalTextPosition(), view, new Rectangle(),
					new Rectangle(), button.getIconTextGap());
			assertEquals(button.getText(), rendered,
					"Translated action must not ellipsize: bounds=" + button.getBounds() + " preferred="
							+ button.getPreferredSize() + " insets=" + button.getInsets() + " textWidth="
							+ button.getFontMetrics(button.getFont()).stringWidth(button.getText()));
		}
	}

	private static void activateKey(JRootPane root, String key) {
		Object binding = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(key));
		assertNotNull(binding, key + " binding");
		Action action = root.getActionMap().get(binding);
		assertNotNull(action, key + " action");
		action.actionPerformed(new ActionEvent(root, ActionEvent.ACTION_PERFORMED, key));
		if ("ENTER".equals(key)) {
			Object release = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
					.get(KeyStroke.getKeyStroke("released ENTER"));
			if (release != null)
				root.getActionMap().get(release)
						.actionPerformed(new ActionEvent(root, ActionEvent.ACTION_PERFORMED, key));
		}
	}

	private static <T> T drive(Function<JFrame, T> open, Consumer<JDialog> inspect) {
		JFrame owner = new JFrame();
		AtomicReference<Throwable> failure = new AtomicReference<>();
		long deadline = System.currentTimeMillis() + 5000;
		Timer timer = new Timer(25, null);
		timer.addActionListener(event -> {
			try {
				if (System.currentTimeMillis() > deadline)
					throw new AssertionError("Dialog did not appear");
				for (Window window : owner.getOwnedWindows()) {
					if (window instanceof JDialog dialog && dialog.isShowing()) {
						timer.stop();
						try {
							inspect.accept(dialog);
						} finally {
							dialog.dispose();
						}
						return;
					}
				}
			} catch (Throwable error) {
				failure.set(error);
				for (Window window : owner.getOwnedWindows())
					window.dispose();
				timer.stop();
			}
		});
		try {
			timer.start();
			T result = open.apply(owner);
			if (failure.get() != null)
				throw new AssertionError(failure.get());
			return result;
		} finally {
			timer.stop();
			owner.dispose();
		}
	}

	private static JButton button(Container root, String label) {
		return components(root, JButton.class).stream().filter(button -> label.equals(button.getText())).findFirst()
				.orElseThrow(() -> new AssertionError("Missing action: " + label));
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

	private static <T> T field(Object object, String name, Class<T> type) {
		try {
			var field = object.getClass().getDeclaredField(name);
			field.setAccessible(true);
			return type.cast(field.get(object));
		} catch (ReflectiveOperationException error) {
			throw new AssertionError(error);
		}
	}

	private static void layout(Container root) {
		root.doLayout();
		for (Component child : root.getComponents())
			if (child instanceof Container container)
				layout(container);
	}

	private static void snapshot(Container component, String name) {
		try {
			Path directory = Path.of(System.getProperty("pos.test.outputDir", "build"), "cancel-actions-review");
			Files.createDirectories(directory);
			BufferedImage image = new BufferedImage(component.getWidth(), component.getHeight(),
					BufferedImage.TYPE_INT_RGB);
			Graphics2D graphics = image.createGraphics();
			try {
				component.printAll(graphics);
			} finally {
				graphics.dispose();
			}
			ImageIO.write(image, "png", directory.resolve(name + ".png").toFile());
		} catch (java.io.IOException error) {
			throw new AssertionError(error);
		}
	}

	private static void withConfigurations(Consumer<String> verify) throws Exception {
		Locale locale = Locale.getDefault();
		LookAndFeel theme = UIManager.getLookAndFeel();
		String scale = System.getProperty("flatlaf.uiScale");
		var passwordResources = JPasswordDialog.class.getDeclaredField("m_resources");
		passwordResources.setAccessible(true);
		Object resources = passwordResources.get(null);
		try {
			RetailPOSTheme.registerDefaultsSource();
			for (String language : List.of("en", "es", "ca")) {
				for (boolean dark : new boolean[]{false, true}) {
					for (String factor : List.of("1", "1.5")) {
						System.setProperty("flatlaf.uiScale", factor);
						AppLocal.setLocale(Locale.forLanguageTag(language));
						passwordResources.set(null, null);
						UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
						RetailPOSTheme.applyFonts();
						SwingUtilities.invokeAndWait(() -> {
							assertEquals(Float.parseFloat(factor), UIScale.getUserScaleFactor(), 0.01f);
							verify.accept(language + "-" + dark + "-" + factor);
						});
					}
				}
			}
		} finally {
			passwordResources.set(null, resources);
			AppLocal.setLocale(locale);
			if (scale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", scale);
			UIManager.setLookAndFeel(theme);
		}
	}
}
