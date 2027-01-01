//    Openbravo POS is a point of sales application designed for touch screens.
//    Copyright (C) 2007-2009 Openbravo, S.L.
//    http://www.openbravo.com/product/pos
//
//    This file is part of Openbravo POS.
//
//    Openbravo POS is free software: you can redistribute it and/or modify
//    it under the terms of the GNU General Public License as published by
//    the Free Software Foundation, either version 3 of the License, or
//    (at your option) any later version.
//
//    Openbravo POS is distributed in the hope that it will be useful,
//    but WITHOUT ANY WARRANTY; without even the implied warranty of
//    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
//    GNU General Public License for more details.
//
//    You should have received a copy of the GNU General Public License
//    along with Openbravo POS.  If not, see <http://www.gnu.org/licenses/>.

package com.openbravo.pos.payment;

import com.openbravo.format.Formats;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.beans.JNumberKeys;
import com.openbravo.pos.util.RoundUtils;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.math.BigDecimal;
import java.math.RoundingMode;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

public class PaymentPanelBasic extends javax.swing.JPanel implements PaymentPanel {

	private double m_dTotal;
	private String m_sTransactionID;
	private JPaymentNotifier m_notifier;

	private JTextField m_jAmount;
	private JButton partial;
	private JTextArea feedback;
	private JPanel keypad;

	/** Creates new form PaymentPanelSimple */
	public PaymentPanelBasic(JPaymentNotifier notifier) {

		m_notifier = notifier;
		layoutInstructions();
		m_jAmount.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent event) {
				printState();
			}
			public void removeUpdate(DocumentEvent event) {
				printState();
			}
			public void changedUpdate(DocumentEvent event) {
				printState();
			}
		});
	}

	private void layoutInstructions() {

		m_jAmount = new JTextField(10);
		m_jAmount.setName("cardAmount");
		m_jAmount.setHorizontalAlignment(JTextField.RIGHT);
		m_jAmount.setPreferredSize(
				new Dimension(m_jAmount.getPreferredSize().width, Math.max(48, m_jAmount.getPreferredSize().height)));
		JLabel label = new JLabel(AppLocal.getIntString("label.card.amount"));
		label.setLabelFor(m_jAmount);
		partial = new JButton(AppLocal.getIntString("button.card.addpartial"));
		partial.setName("cardPartial");
		partial.setMargin(new Insets(12, 12, 12, 12));
		partial.addActionListener(event -> {
			if (validAmount() && RoundUtils.compare(enteredAmount(), Math.abs(m_dTotal)) < 0) {
				m_notifier.addSelectedPayment();
			}
		});
		feedback = new JTextArea(3, 0);
		feedback.setName("cardFeedback");
		feedback.setFont(UIManager.getFont("Label.font"));
		feedback.setEditable(false);
		feedback.setFocusable(false);
		feedback.setOpaque(false);
		feedback.setLineWrap(true);
		feedback.setWrapStyleWord(true);
		feedback.setPreferredSize(new Dimension(1, feedback.getPreferredSize().height));

		JPanel fields = new JPanel(new GridBagLayout());
		fields.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(6, 6, 6, 6);
		c.anchor = GridBagConstraints.LINE_START;
		fields.add(label, c);
		c.gridx = 1;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		fields.add(m_jAmount, c);
		c.gridx = 0;
		c.gridy = 1;
		c.gridwidth = 2;
		fields.add(feedback, c);
		c.gridy = 2;
		fields.add(partial, c);
		JPanel column = new JPanel(new BorderLayout());
		column.add(fields, BorderLayout.NORTH);
		setLayout(new BorderLayout());
		add(column, BorderLayout.CENTER);

		JNumberKeys keys = new JNumberKeys();
		keys.setNumbersOnly(true);
		keys.addJNumberEventListener(event -> {
			if (event.getKey() == '\u007f') {
				m_jAmount.setText("");
			} else {
				m_jAmount.replaceSelection(Character.toString(event.getKey()));
			}
		});
		keypad = new JPanel(new BorderLayout());
		keypad.add(keys, BorderLayout.NORTH);
		add(keypad, BorderLayout.LINE_END);
	}

	public JComponent getComponent() {
		return this;
	}

	public void activate(String sTransaction, double dTotal) {

		m_sTransactionID = sTransaction;
		m_dTotal = dTotal;

		String amount = BigDecimal.valueOf(Math.abs(dTotal))
				.setScale(Formats.getCurrencyDecimals(), RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
				.replace('.', Formats.getCurrencyDecimalSeparator());
		m_jAmount.setEditable(dTotal > 0);
		keypad.setVisible(dTotal > 0);
		m_jAmount.setText(amount);
		printState();
		if (dTotal > 0) {
			java.awt.EventQueue.invokeLater(() -> {
				m_jAmount.requestFocusInWindow();
				m_jAmount.selectAll();
			});
		}
	}

	public PaymentInfoMagcard getPaymentInfoMagcard() {
		if (!validAmount()) {
			return null;
		}
		if (m_dTotal > 0.0) {
			return new PaymentInfoMagcard(m_sTransactionID, enteredAmount());
		} else {
			return new PaymentInfoMagcardRefund(m_sTransactionID, m_dTotal);
		}
	}

	private double enteredAmount() {
		String text = m_jAmount.getText();
		int decimals = Formats.getCurrencyDecimals();
		String fraction = decimals > 0 ? "(?:[.,][0-9]{1," + decimals + "})?" : "";
		if (!text.matches("[0-9]+" + fraction)) {
			return Double.NaN;
		}
		try {
			return new BigDecimal(text.replace(',', '.')).doubleValue();
		} catch (NumberFormatException exception) {
			return Double.NaN;
		}
	}

	private boolean validAmount() {
		if (m_dTotal <= 0) {
			return true; // Keep the existing full-card refund/zero-payment path.
		}
		double value = enteredAmount();
		return Double.isFinite(value) && value > 0 && RoundUtils.compare(value, m_dTotal) <= 0;
	}

	private void printState() {
		boolean valid = validAmount();
		boolean isPartial = valid && m_dTotal > 0 && RoundUtils.compare(enteredAmount(), m_dTotal) < 0;
		partial.setEnabled(isPartial);
		feedback.setText(AppLocal.getIntString(valid ? "message.card.manualamount" : "message.card.invalidamount",
				Formats.CURRENCY.formatValue(valid && m_dTotal > 0 ? enteredAmount() : Math.abs(m_dTotal))));
		m_notifier.setStatus(valid, valid && !isPartial);
	}

}
