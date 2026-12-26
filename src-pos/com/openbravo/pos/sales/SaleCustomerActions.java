package com.openbravo.pos.sales;

import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.forms.AppLocal;
import java.awt.Component;
import java.awt.Dimension;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JOptionPane;

/**
 * The two actions on an already assigned customer; closing never changes the
 * sale.
 */
final class SaleCustomerActions {
	enum Action {
		VIEW, REMOVE, CANCEL
	}

	private SaleCustomerActions() {
	}

	static Action show(Component parent, String customerName, boolean canView) {
		JButton view = button("customer.viewdetails");
		view.setEnabled(canView);
		JButton remove = button("customer.removefromsale");
		JOptionPane pane = new JOptionPane(AppLocal.getIntString("customer.title") + ": " + customerName,
				JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION, null, new Object[]{view, remove},
				canView ? view : null);
		view.addActionListener(event -> pane.setValue(Action.VIEW));
		remove.addActionListener(event -> pane.setValue(Action.REMOVE));
		JDialog dialog = pane.createDialog(parent, AppLocal.getIntString("customer.title"));
		dialog.getRootPane().setDefaultButton(canView ? view : null);
		// With no viewing permission, do not focus removal or let Enter select it.
		if (!canView) {
			pane.setFocusable(true);
			dialog.addWindowListener(new java.awt.event.WindowAdapter() {
				@Override
				public void windowOpened(java.awt.event.WindowEvent event) {
					pane.requestFocusInWindow();
				}
			});
		}
		try {
			dialog.setVisible(true);
			return pane.getValue() instanceof Action action ? action : Action.CANCEL;
		} finally {
			dialog.dispose();
		}
	}

	private static JButton button(String key) {
		JButton button = new JButton(AppLocal.getIntString(key));
		Dimension size = button.getPreferredSize();
		var insets = button.getInsets();
		int textWidth = button.getFontMetrics(button.getFont()).stringWidth(button.getText());
		button.setPreferredSize(
				new Dimension(Math.max(size.width, textWidth + insets.left + insets.right + UIScale.scale(4)),
						Math.max(size.height, UIScale.scale(48))));
		return button;
	}
}
