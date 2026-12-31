package com.openbravo.pos.inventory;

import com.openbravo.basic.BasicException;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.BorderLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JOptionPane;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Whole requested units, with explicit touch controls and no silent coercion.
 */
final class ReplenishmentQuantityField extends JPanel {
	private final JTextField value = new JTextField("1", 6);

	@Override
	public java.awt.Dimension getPreferredSize() {
		var size = super.getPreferredSize();
		size.height = Math.max(size.height, com.formdev.flatlaf.util.UIScale.scale(48));
		return size;
	}

	@Override
	public java.awt.Dimension getMinimumSize() {
		var size = super.getMinimumSize();
		size.height = Math.max(size.height, com.formdev.flatlaf.util.UIScale.scale(48));
		return size;
	}

	ReplenishmentQuantityField(Runnable changed) {
		super(new BorderLayout(8, 0));
		setOpaque(false);
		setName("Replenishment.Quantity");
		value.setHorizontalAlignment(JTextField.CENTER);
		value.getAccessibleContext().setAccessibleName(AppLocal.getIntString("Replenishment.Quantity"));
		JButton minus = unitButton("−");
		JButton plus = unitButton("+");
		minus.getAccessibleContext().setAccessibleName(AppLocal.getIntString("Replenishment.FewerUnits"));
		plus.getAccessibleContext().setAccessibleName(AppLocal.getIntString("Replenishment.MoreUnits"));
		for (var control : new javax.swing.JComponent[]{minus, value, plus})
			RetailPOSTheme.touchHeight(control, 48);
		add(minus, BorderLayout.WEST);
		add(value, BorderLayout.CENTER);
		add(plus, BorderLayout.EAST);
		minus.addActionListener(event -> adjust(-1));
		plus.addActionListener(event -> adjust(1));
		value.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent event) {
				changed.run();
			}
			public void removeUpdate(DocumentEvent event) {
				changed.run();
			}
			public void changedUpdate(DocumentEvent event) {
				changed.run();
			}
		});
	}

	private static JButton unitButton(String text) {
		return new JButton(text) {
			@Override
			public java.awt.Dimension getPreferredSize() {
				var size = super.getPreferredSize();
				int minimum = com.formdev.flatlaf.util.UIScale.scale(48);
				size.width = Math.max(size.width, minimum);
				size.height = Math.max(size.height, minimum);
				return size;
			}
		};
	}

	int quantity() throws BasicException {
		try {
			String text = value.getText().trim();
			if (!text.matches("[0-9]+"))
				throw new NumberFormatException();
			int quantity = Integer.parseInt(text);
			if (quantity < 1)
				throw new NumberFormatException();
			return quantity;
		} catch (NumberFormatException failure) {
			value.requestFocusInWindow();
			throw new BasicException("Replenishment.InvalidQuantity");
		}
	}

	void setQuantity(int quantity) {
		value.setText(Integer.toString(quantity));
	}

	boolean differsFrom(int quantity) {
		return !value.getText().trim().equals(Integer.toString(quantity));
	}

	private void adjust(int delta) {
		try {
			long next = (long) quantity() + delta;
			if (next >= 1 && next <= Integer.MAX_VALUE)
				setQuantity((int) next);
		} catch (BasicException failure) {
			JOptionPane.showMessageDialog(this, AppLocal.getIntString("Replenishment.InvalidQuantity"));
		}
	}
}
