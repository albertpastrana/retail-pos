//    Openbravo POS is a point of sales application designed for touch screens.
//    Copyright (C) 2007-2009 Openbravo, S.L.

package com.openbravo.data.gui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import com.openbravo.pos.theme.RetailPOSColors;
import com.formdev.flatlaf.util.UIScale;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;

/** A confirmation dialog with contextual actions and safe keyboard defaults. */
public final class JConfirmationDialog {

	private JConfirmationDialog() {
	}

	public static int show(Component parent, Object message, String title, String safeAction, String primaryAction,
			boolean destructive) {
		return show(parent, message, title, new String[]{safeAction, primaryAction}, 0, destructive);
	}

	public static int show(Component parent, Object message, String title, String safeAction, String secondaryAction,
			String primaryAction, boolean destructive) {
		return show(parent, message, title, new String[]{safeAction, secondaryAction, primaryAction}, 0, destructive);
	}

	private static int show(Component parent, Object message, String title, String[] actions, int safeIndex,
			boolean destructive) {
		int selected = showOptions(parent, message, title, JOptionPane.QUESTION_MESSAGE, actions, safeIndex,
				destructive);
		if (selected < 0) {
			return actions.length == 2 ? JOptionPane.NO_OPTION : JOptionPane.CANCEL_OPTION;
		}
		if (selected == actions.length - 1) {
			return JOptionPane.YES_OPTION;
		}
		return actions.length == 3 && selected == 0 ? JOptionPane.CANCEL_OPTION : JOptionPane.NO_OPTION;
	}

	/**
	 * Explicit option order: safe action first, alternatives next, intended action
	 * last. Returns the option index, or CLOSED_OPTION on Escape/window closing.
	 */
	public static int showOptions(Component parent, Object message, String title, int messageType, String[] actions,
			int defaultIndex, boolean destructive) {
		JOptionPane pane = new JOptionPane(message, messageType, JOptionPane.DEFAULT_OPTION, null, actions,
				actions[defaultIndex]);
		return showPane(parent, title, pane, actions, defaultIndex, destructive, null);
	}

	/** Native input semantics with explicit cancel-left/accept-right actions. */
	public static Object showInput(Component parent, Object message, String title, String cancelAction,
			String primaryAction, Object[] choices, Object initialValue) {
		return showInput(parent, message, title, JOptionPane.QUESTION_MESSAGE, cancelAction, primaryAction, choices,
				initialValue);
	}

	public static Object showInput(Component parent, Object message, String title, int messageType, String cancelAction,
			String primaryAction, Object[] choices, Object initialValue) {
		String[] actions = {cancelAction, primaryAction};
		JComponent input;
		if (choices == null) {
			input = new JTextField(initialValue == null ? "" : initialValue.toString(), 24);
		} else {
			JComboBox<Object> selection = new JComboBox<>(choices);
			selection.setSelectedItem(initialValue);
			input = selection;
		}
		JOptionPane pane = new JOptionPane(new Object[]{message, input}, messageType, JOptionPane.DEFAULT_OPTION, null,
				actions, primaryAction);
		if (input instanceof JTextField field) {
			field.selectAll();
			field.addActionListener(event -> pane.setValue(primaryAction));
		}
		int selected = showPane(parent, title, pane, actions, 1, false, input);
		if (selected != 1)
			return null;
		return input instanceof JTextField field ? field.getText() : ((JComboBox<?>) input).getSelectedItem();
	}

	private static int showPane(Component parent, String title, JOptionPane pane, String[] actions, int defaultIndex,
			boolean destructive, JComponent input) {
		JDialog dialog = pane.createDialog(parent, title);
		JButton first = findButton(pane, actions[0]);
		Container footer = first.getParent();
		JButton[] buttons = new JButton[actions.length];
		for (int i = 0; i < actions.length; i++)
			buttons[i] = findButton(pane, actions[i]);
		// BasicOptionPaneUI can reverse option arrays on macOS. Own the footer's
		// layout so the product order is physical, not LookAndFeel-dependent.
		footer.removeAll();
		footer.setLayout(new FlowLayout(FlowLayout.TRAILING, UIScale.scale(8), 0));
		for (int i = 0; i < actions.length; i++) {
			JButton button = buttons[i];
			if (i == actions.length - 1) {
				if (destructive)
					RetailPOSColors.dangerButton(button);
				else
					RetailPOSColors.primaryButton(button);
			} else {
				RetailPOSColors.secondaryButton(button);
			}
			footer.add(button);
		}
		dialog.getRootPane().setDefaultButton(findButton(pane, actions[defaultIndex]));
		for (JButton button : buttons) {
			Dimension preferred = button.getPreferredSize();
			Insets insets = button.getInsets();
			int captionWidth = button.getFontMetrics(button.getFont()).stringWidth(button.getText()) + insets.left
					+ insets.right;
			// Fractional scaling can round the delegate's preferred width below the
			// actual caption width. Never trade a translated label for that rounding.
			button.setPreferredSize(new Dimension(Math.max(preferred.width, captionWidth),
					Math.max(preferred.height, UIScale.scale(48))));
		}
		if (input instanceof JComboBox<?> selection) {
			JButton accept = findButton(pane, actions[actions.length - 1]);
			accept.setEnabled(selection.getSelectedItem() != null);
			selection.addActionListener(event -> accept.setEnabled(selection.getSelectedItem() != null));
		}
		dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"),
				JComponent.WHEN_IN_FOCUSED_WINDOW);
		if (input != null) {
			dialog.addWindowListener(new WindowAdapter() {
				@Override
				public void windowOpened(WindowEvent event) {
					input.requestFocusInWindow();
				}
			});
		}
		dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		dialog.pack();
		dialog.setLocationRelativeTo(parent);
		try {
			dialog.setVisible(true);
			Object value = pane.getValue();
			for (int i = 0; i < actions.length; i++)
				if (actions[i].equals(value))
					return i;
			return JOptionPane.CLOSED_OPTION;
		} finally {
			dialog.dispose();
		}
	}

	private static JButton findButton(Container container, String action) {
		for (Component component : container.getComponents()) {
			if (component instanceof JButton && action.equals(((JButton) component).getText())) {
				return (JButton) component;
			}
			if (component instanceof Container) {
				JButton button = findButton((Container) component, action);
				if (button != null) {
					return button;
				}
			}
		}
		return null;
	}

}
