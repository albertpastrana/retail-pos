package com.openbravo.pos.payment;

import com.openbravo.data.gui.JConfirmationDialog;
import com.openbravo.data.loader.Session;
import com.openbravo.format.Formats;
import com.openbravo.pos.forms.AppLocal;
import java.awt.Component;
import java.math.BigDecimal;
import java.text.MessageFormat;
import java.util.List;
import javax.swing.JOptionPane;

/**
 * Manual-terminal completion cannot be rolled back by a failed POS transaction.
 */
public final class CardPaymentRecovery {
	private CardPaymentRecovery() {
	}
	/**
	 * Defensive JDBC error boundary: a failed commit may leave auto-commit off
	 * after Session cleared its flag. Do not retain pending writes before manual
	 * reconciliation or subsequent use. This does not resolve commit ambiguity.
	 */
	public static void cleanFailedSession(Session session) {
		java.sql.Connection connection = null;
		try {
			connection = session.getConnection();
			if (session.isTransaction())
				session.rollback();
			else if (!connection.getAutoCommit()) {
				connection.rollback();
				connection.setAutoCommit(true);
			}
		} catch (java.sql.SQLException failure) {
			if (connection != null)
				try {
					connection.abort(Runnable::run);
				} catch (java.sql.SQLException abort) {
					failure.addSuppressed(abort);
				}
			session.close();
			java.util.logging.Logger.getLogger(CardPaymentRecovery.class.getName()).log(java.util.logging.Level.WARNING,
					"event=failed_payment_session_discarded", failure);
		}
	}

	public record Completed(BigDecimal collected, BigDecimal refunded) {
		public boolean hasMovement() {
			return collected.signum() > 0 || refunded.signum() > 0;
		}
		/**
		 * Keep the application modal until the operator reconciles/reverses the
		 * external movement. Cancel/close cannot start another terminal operation.
		 */
		public void reconcile(Component parent) {
			if (!hasMovement())
				return;
			String message = "<html>" + MessageFormat.format(AppLocal.getIntString("payment.card.reconcile"),
					Formats.CURRENCY.formatValue(collected.doubleValue()),
					Formats.CURRENCY.formatValue(refunded.doubleValue())) + "</html>";
			while (true) {
				if (!parent.isDisplayable())
					throw new IllegalStateException("Card recovery closed without reconciliation");
				if (JConfirmationDialog.show(parent, message, AppLocal.getIntString("payment.card.recoverytitle"),
						AppLocal.getIntString("payment.card.keepopen"),
						AppLocal.getIntString("payment.card.reconciled"), false) == JOptionPane.YES_OPTION)
					return;
				// Amount/direction remain captured; never repeat the terminal handoff.
			}
		}
	}

	public static Completed completed(List<PaymentInfo> payments) {
		BigDecimal collected = BigDecimal.ZERO;
		BigDecimal refunded = BigDecimal.ZERO;
		for (PaymentInfo payment : payments)
			if (payment.getName().startsWith("magcard")) {
				BigDecimal amount = BigDecimal.valueOf(payment.getTotal());
				if (amount.signum() > 0)
					collected = collected.add(amount);
				else
					refunded = refunded.subtract(amount);
			}
		return new Completed(collected, refunded);
	}
}
