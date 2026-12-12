package com.openbravo.pos.payment;

import java.awt.BorderLayout;
import java.awt.Component;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import com.openbravo.format.Formats;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.util.RoundUtils;

/**
 * Applies only the outstanding debt; any excess stays in the refund selector.
 */
public final class JPaymentAccountRefund extends JPanel implements JPaymentInterface {
	private final JPaymentSelectRefund selector;
	private final JLabel summary = new JLabel();
	private final JButton apply = new JButton();
	private double amount;

	public JPaymentAccountRefund(JPaymentSelectRefund selector) {
		super(new BorderLayout(12, 12));
		this.selector = selector;
		setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		add(summary, BorderLayout.CENTER);
		apply.setMargin(new java.awt.Insets(14, 16, 14, 16));
		com.openbravo.pos.theme.RetailPOSTheme.touchHeight(apply, 48);
		apply.addActionListener(event -> selector.addSelectedPayment());
		add(apply, BorderLayout.SOUTH);
	}

	@Override
	public void activate(CustomerInfoExt customer, double total, String transaction) {
		double debt = customer == null || customer.getCurdebt() == null ? 0 : customer.getCurdebt();
		for (PaymentInfo payment : selector.getSelectedPayments()) {
			if ("debt".equals(payment.getName())) {
				debt += payment.getTotal();
			}
		}
		amount = RoundUtils.round(Math.min(Math.max(0, debt), Math.max(0, -total)));
		boolean complete = amount > 0 && RoundUtils.compare(amount, -total) == 0;
		summary.setText(AppLocal.getIntString("message.reduceaccount.balance",
				Formats.CURRENCY.formatValue(Math.max(0, debt - amount))));
		apply.setText(AppLocal.getIntString("button.reduceaccount", Formats.CURRENCY.formatValue(amount)));
		apply.setEnabled(amount > 0 && !complete);
		apply.setVisible(!complete);
		selector.setStatus(amount > 0, complete);
		if (apply.isEnabled() && apply.isVisible()) {
			java.awt.EventQueue.invokeLater(() -> {
				if (apply.isShowing())
					apply.requestFocusInWindow();
			});
		}
	}

	@Override
	public PaymentInfo executePayment() {
		return amount > 0 ? new PaymentInfoTicket(-amount, "debt") : null;
	}

	@Override
	public Component getComponent() {
		return this;
	}
}
