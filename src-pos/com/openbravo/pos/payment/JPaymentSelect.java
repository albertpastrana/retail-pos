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

import java.awt.Component;
import java.awt.Dialog;
import java.awt.Frame;
import java.awt.Window;
import javax.swing.JFrame;
import javax.swing.SwingConstants;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.format.Formats;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.forms.DataLogicSystem;
import com.openbravo.pos.util.PosIcons;
import java.awt.ComponentOrientation;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 *
 * @author adrianromero
 */
public abstract class JPaymentSelect extends javax.swing.JDialog implements JPaymentNotifier {

	private PaymentInfoList m_aPaymentInfo;
	private boolean printselected;

	private boolean accepted;

	private AppView app;
	private double m_dTotal;
	private CustomerInfoExt customerext;
	private DataLogicSystem dlSystem;

	private Map<String, JPaymentInterface> payments = new HashMap<String, JPaymentInterface>();
	private String m_sTransactionID;

	/** Creates new form JPaymentSelect */
	protected JPaymentSelect(java.awt.Frame parent, boolean modal, ComponentOrientation o) {
		super(parent, modal);
		initComponents();

		this.applyComponentOrientation(o);
		alignTabsLeading();
		highlightSelectedTab();
		configureSplitPaymentHeader();

		getRootPane().setDefaultButton(m_jButtonOK);
	}

	/** Creates new form JPaymentSelect */
	protected JPaymentSelect(java.awt.Dialog parent, boolean modal, ComponentOrientation o) {
		super(parent, modal);
		initComponents();

		this.applyComponentOrientation(o);
		alignTabsLeading();
		highlightSelectedTab();
		configureSplitPaymentHeader();
	}

	private void alignTabsLeading() {
		m_jTabPayment.setTabLayoutPolicy(javax.swing.JTabbedPane.SCROLL_TAB_LAYOUT);
		m_jTabPayment.putClientProperty("JTabbedPane.tabAlignment", SwingConstants.LEADING);
		m_jTabPayment.putClientProperty("JTabbedPane.tabIconPlacement", SwingConstants.LEADING);
	}

	private void highlightSelectedTab() {
		m_jTabPayment.putClientProperty("JTabbedPane.tabType", "card");
		m_jTabPayment.putClientProperty("FlatLaf.style", "tabHeight: 48; tabInsets: 8,12,8,12");
	}

	/**
	 * One touch-sized method column, even when the selected refund panel is short.
	 */
	private static final class PaymentTabs extends javax.swing.JTabbedPane {
		@Override
		public java.awt.Dimension getPreferredSize() {
			java.awt.Dimension preferred = super.getPreferredSize();
			if (getTabCount() > 0) {
				int contentHeight = getFontMetrics(getFont()).getHeight();
				for (int tab = 0; tab < getTabCount(); tab++) {
					if (getIconAt(tab) != null)
						contentHeight = Math.max(contentHeight, getIconAt(tab).getIconHeight());
				}
				int rowHeight = Math.max(com.formdev.flatlaf.util.UIScale.scale(48),
						contentHeight + com.formdev.flatlaf.util.UIScale.scale(16));
				java.awt.Insets insets = getInsets();
				preferred.height = Math.max(preferred.height, getTabCount() * rowHeight + insets.top + insets.bottom
						+ com.formdev.flatlaf.util.UIScale.scale(8));
			}
			return preferred;
		}
	}

	private void configureSplitPaymentHeader() {
		jPanel6.remove(m_jButtonAdd);
		m_jButtonRemove.setIcon(null);
		m_jButtonRemove.setText(AppLocal.getIntString("button.undopayment"));
		m_jButtonRemove.setMargin(new java.awt.Insets(8, 12, 8, 12));
		m_jButtonRemove.setEnabled(false);
	}

	public void init(AppView app) {
		this.app = app;
		dlSystem = app.getBean(DataLogicSystem.class);
		printselected = true;
	}

	public void setPrintSelected(boolean value) {
		printselected = value;
	}

	public boolean isPrintSelected() {
		return printselected;
	}

	public List<PaymentInfo> getSelectedPayments() {
		return m_aPaymentInfo.getPayments();
	}

	public boolean isVoucherSelected(String code) {
		for (PaymentInfo payment : m_aPaymentInfo.getPayments()) {
			if ("paperin".equals(payment.getName()) && code.equals(payment.getTransactionID())) {
				return true;
			}
		}
		return false;
	}

	public boolean showDialog(double total, CustomerInfoExt customerext) {

		m_aPaymentInfo = new PaymentInfoList();
		accepted = false;

		m_dTotal = total;

		this.customerext = customerext;

		m_jButtonPrint.setSelected(printselected);
		m_jTotalEuros.setText(Formats.CURRENCY.formatValue(new Double(m_dTotal)));

		addTabs();
		pack();
		setLocationRelativeTo(getOwner());

		if (m_jTabPayment.getTabCount() == 0) {
			// No payment panels available
			m_aPaymentInfo.add(getDefaultPayment(total));
			accepted = true;
		} else {
			getRootPane().setDefaultButton(m_jButtonOK);
			printState();
			selectInitialPayment();
			setVisible(true);
		}

		// gets the print button state
		printselected = m_jButtonPrint.isSelected();

		// remove all tabs
		m_jTabPayment.removeAll();

		return accepted;
	}

	protected abstract void addTabs();

	protected void selectInitialPayment() {
	}

	protected void selectPayment(Component component) {
		m_jTabPayment.setSelectedComponent(component);
	}

	protected void enablePaymentTabKeyboardNavigation() {
		m_jTabPayment.setFocusable(true);
		m_jTabPayment.setRequestFocusEnabled(true);
	}

	protected CustomerInfoExt getCustomer() {
		return customerext;
	}

	protected abstract void setStatusPanel(boolean isPositive, boolean isComplete);

	protected Double getBalanceAfterCurrentPayment() {
		if (m_jTabPayment.getSelectedComponent() == null)
			return null;
		Double amount = ((JPaymentInterface) m_jTabPayment.getSelectedComponent()).getPaymentAmount();
		return amount == null ? null : m_dTotal - m_aPaymentInfo.getTotal() - amount;
	}

	protected abstract PaymentInfo getDefaultPayment(double total);

	protected void setOKEnabled(boolean value) {
		m_jButtonOK.setEnabled(value);
	}

	protected void setAddEnabled(boolean value) {
		m_jButtonAdd.setEnabled(value);
	}

	protected JPaymentInterface addTabPayment(JPaymentCreator jpay) {
		if (app.getAppUserView().getUser().hasPermission(jpay.getKey())) {

			JPaymentInterface jpayinterface = payments.get(jpay.getKey());
			if (jpayinterface == null) {
				jpayinterface = jpay.createJPayment();
				payments.put(jpay.getKey(), jpayinterface);
			}

			jpayinterface.getComponent().applyComponentOrientation(getComponentOrientation());
			m_jTabPayment.addTab(AppLocal.getIntString(jpay.getLabelKey()),
					jpay instanceof JPaymentExternalVoucherCreator
							? PosIcons.ticketCheck()
							: new javax.swing.ImageIcon(getClass().getResource(jpay.getIconKey())),
					jpayinterface.getComponent());
			if (jpay instanceof JPaymentExternalVoucherCreator) {
				m_jTabPayment.setTitleAt(m_jTabPayment.getTabCount() - 1,
						ExternalVoucher.name(dlSystem.getExternalVoucherName()));
			}
			return jpayinterface;
		}
		return null;
	}

	public interface JPaymentCreator {
		public JPaymentInterface createJPayment();

		public String getKey();

		public String getLabelKey();

		public String getIconKey();
	}

	public class JPaymentCashCreator implements JPaymentCreator {
		public JPaymentInterface createJPayment() {
			return new JPaymentCashPos(JPaymentSelect.this, dlSystem);
		}

		public String getKey() {
			return "payment.cash";
		}

		public String getLabelKey() {
			return "tab.cash";
		}

		public String getIconKey() {
			return "/com/openbravo/images/cash.png";
		}
	}

	public class JPaymentPaperCreator implements JPaymentCreator {
		public JPaymentInterface createJPayment() {
			return new JPaymentPaper(JPaymentSelect.this, app);
		}

		public String getKey() {
			return "payment.paper";
		}

		public String getLabelKey() {
			return "tab.paper";
		}

		public String getIconKey() {
			return "/com/openbravo/images/knotes.png";
		}
	}

	public class JPaymentExternalVoucherCreator implements JPaymentCreator {
		public JPaymentInterface createJPayment() {
			return new JPaymentExternalVoucher(JPaymentSelect.this, dlSystem);
		}

		public String getKey() {
			return "payment.externalvoucher";
		}

		public String getLabelKey() {
			return "tab.externalvoucher";
		}

		public String getIconKey() {
			return "/com/openbravo/images/icons/ticket-check.svg";
		}
	}

	public class JPaymentMagcardCreator implements JPaymentCreator {
		public JPaymentInterface createJPayment() {
			return new JPaymentMagcard(app, JPaymentSelect.this);
		}

		public String getKey() {
			return "payment.magcard";
		}

		public String getLabelKey() {
			return "tab.magcard";
		}

		public String getIconKey() {
			return "/com/openbravo/images/vcard.png";
		}
	}

	public class JPaymentDebtCreator implements JPaymentCreator {
		public JPaymentInterface createJPayment() {
			return new JPaymentDebt(JPaymentSelect.this);
		}

		public String getKey() {
			return "payment.debt";
		}

		public String getLabelKey() {
			return "tab.debt";
		}

		public String getIconKey() {
			return "/com/openbravo/images/wallet.png";
		}
	}

	public class JPaymentCashRefundCreator implements JPaymentCreator {
		public JPaymentInterface createJPayment() {
			return new JPaymentRefund(JPaymentSelect.this, "cashrefund");
		}

		public String getKey() {
			return "refund.cash";
		}

		public String getLabelKey() {
			return "tab.cashrefund";
		}

		public String getIconKey() {
			return "/com/openbravo/images/cash.png";
		}
	}

	public class JPaymentPaperRefundCreator implements JPaymentCreator {
		public JPaymentInterface createJPayment() {
			return new JPaymentRefund(JPaymentSelect.this, "paperout");
		}

		public String getKey() {
			return "refund.paper";
		}

		public String getLabelKey() {
			return "tab.paper";
		}

		public String getIconKey() {
			return "/com/openbravo/images/knotes.png";
		}
	}

	public class JPaymentMagcardRefundCreator implements JPaymentCreator {
		public JPaymentInterface createJPayment() {
			return new JPaymentMagcard(app, JPaymentSelect.this);
		}

		public String getKey() {
			return "refund.magcard";
		}

		public String getLabelKey() {
			return "tab.magcard";
		}

		public String getIconKey() {
			return "/com/openbravo/images/vcard.png";
		}
	}

	protected void setHeaderVisible(boolean value) {
		jPanel6.setVisible(value);
	}

	private void printState() {

		m_jRemaininglEuros.setText(Formats.CURRENCY.formatValue(new Double(m_dTotal - m_aPaymentInfo.getTotal())));
		m_jButtonRemove.setEnabled(!m_aPaymentInfo.isEmpty());
		m_jTabPayment.setSelectedIndex(0); // selecciono el primero
		((JPaymentInterface) m_jTabPayment.getSelectedComponent()).activate(customerext,
				m_dTotal - m_aPaymentInfo.getTotal(), m_sTransactionID);
	}

	protected static Window getWindow(Component parent) {
		if (parent == null) {
			return new JFrame();
		} else if (parent instanceof Frame || parent instanceof Dialog) {
			return (Window) parent;
		} else {
			return getWindow(parent.getParent());
		}
	}

	public void setStatus(boolean isPositive, boolean isComplete) {

		setStatusPanel(isPositive, isComplete);
	}

	public void setTransactionID(String tID) {
		this.m_sTransactionID = tID;
	}

	/**
	 * This method is called from within the constructor to initialize the form.
	 * WARNING: Do NOT modify this code. The content of this method is always
	 * regenerated by the Form Editor.
	 */
	// <editor-fold defaultstate="collapsed" desc="Generated
	// Code">//GEN-BEGIN:initComponents
	private void initComponents() {

		jPanel4 = new javax.swing.JPanel();
		m_jLblTotalEuros1 = new javax.swing.JLabel();
		m_jTotalEuros = new javax.swing.JLabel();
		jPanel6 = new javax.swing.JPanel();
		m_jLblRemainingEuros = new javax.swing.JLabel();
		m_jRemaininglEuros = new javax.swing.JLabel();
		m_jButtonAdd = new javax.swing.JButton();
		m_jButtonRemove = new javax.swing.JButton();
		jPanel3 = new javax.swing.JPanel();
		m_jTabPayment = new PaymentTabs();
		jPanel5 = new javax.swing.JPanel();
		jPanel2 = new javax.swing.JPanel();
		m_jButtonPrint = new javax.swing.JToggleButton();
		jPanel1 = new javax.swing.JPanel();
		m_jButtonOK = new javax.swing.JButton();
		m_jButtonCancel = new javax.swing.JButton();

		setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
		setTitle(AppLocal.getIntString("payment.title")); // NOI18N
		setResizable(false);

		m_jLblTotalEuros1.setText(AppLocal.getIntString("label.totalcash")); // NOI18N
		jPanel4.add(m_jLblTotalEuros1);

		m_jTotalEuros.setBackground(com.openbravo.pos.theme.RetailPOSColors.surface100());
		m_jTotalEuros.setFont(new java.awt.Font("Dialog", 1, 14)); // NOI18N
		m_jTotalEuros.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
		m_jTotalEuros.setBorder(javax.swing.BorderFactory.createCompoundBorder(
				javax.swing.BorderFactory
						.createLineBorder(javax.swing.UIManager.getDefaults().getColor("Button.darkShadow")),
				javax.swing.BorderFactory.createEmptyBorder(1, 4, 1, 4)));
		m_jTotalEuros.setOpaque(true);
		m_jTotalEuros.setPreferredSize(new java.awt.Dimension(125, 25));
		m_jTotalEuros.setRequestFocusEnabled(false);
		jPanel4.add(m_jTotalEuros);

		jPanel6.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 5, 0));

		m_jLblRemainingEuros.setText(AppLocal.getIntString("label.remainingcash")); // NOI18N
		jPanel6.add(m_jLblRemainingEuros);

		m_jRemaininglEuros.setBackground(com.openbravo.pos.theme.RetailPOSColors.surface100());
		m_jRemaininglEuros.setFont(new java.awt.Font("Dialog", 1, 14)); // NOI18N
		m_jRemaininglEuros.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
		m_jRemaininglEuros.setBorder(javax.swing.BorderFactory.createCompoundBorder(
				javax.swing.BorderFactory
						.createLineBorder(javax.swing.UIManager.getDefaults().getColor("Button.darkShadow")),
				javax.swing.BorderFactory.createEmptyBorder(1, 4, 1, 4)));
		m_jRemaininglEuros.setOpaque(true);
		m_jRemaininglEuros.setPreferredSize(new java.awt.Dimension(125, 25));
		m_jRemaininglEuros.setRequestFocusEnabled(false);
		jPanel6.add(m_jRemaininglEuros);

		m_jButtonAdd.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btnplus.png"))); // NOI18N
		m_jButtonAdd.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jButtonAddActionPerformed(evt);
			}
		});
		jPanel6.add(m_jButtonAdd);

		m_jButtonRemove
				.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/btnminus.png"))); // NOI18N
		m_jButtonRemove.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jButtonRemoveActionPerformed(evt);
			}
		});
		jPanel6.add(m_jButtonRemove);

		jPanel4.add(jPanel6);

		getContentPane().add(jPanel4, java.awt.BorderLayout.NORTH);

		jPanel3.setLayout(new java.awt.BorderLayout());

		m_jTabPayment.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5));
		m_jTabPayment.setTabPlacement(javax.swing.JTabbedPane.LEFT);
		m_jTabPayment.setFocusable(false);
		m_jTabPayment.setRequestFocusEnabled(false);
		m_jTabPayment.addChangeListener(new javax.swing.event.ChangeListener() {
			public void stateChanged(javax.swing.event.ChangeEvent evt) {
				m_jTabPaymentStateChanged(evt);
			}
		});
		jPanel3.add(m_jTabPayment, java.awt.BorderLayout.CENTER);

		getContentPane().add(jPanel3, java.awt.BorderLayout.CENTER);

		jPanel5.setLayout(new java.awt.BorderLayout());

		m_jButtonPrint
				.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/fileprint.png"))); // NOI18N
		m_jButtonPrint.setSelected(true);
		m_jButtonPrint.setFocusPainted(false);
		m_jButtonPrint.setFocusable(false);
		m_jButtonPrint.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jButtonPrint.setRequestFocusEnabled(false);
		jPanel2.add(m_jButtonPrint);
		jPanel2.add(jPanel1);

		m_jButtonOK.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/button_ok.png"))); // NOI18N
		m_jButtonOK.setText(AppLocal.getIntString("button.confirmpayment")); // NOI18N
		m_jButtonOK.setFocusPainted(false);
		m_jButtonOK.setFocusable(false);
		m_jButtonOK.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jButtonOK.setRequestFocusEnabled(false);
		m_jButtonOK.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jButtonOKActionPerformed(evt);
			}
		});
		m_jButtonCancel
				.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/button_cancel.png"))); // NOI18N
		m_jButtonCancel.setText(AppLocal.getIntString("button.cancelpayment")); // NOI18N
		m_jButtonCancel.setFocusPainted(false);
		m_jButtonCancel.setFocusable(false);
		m_jButtonCancel.setMargin(new java.awt.Insets(8, 16, 8, 16));
		m_jButtonCancel.setRequestFocusEnabled(false);
		m_jButtonCancel.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jButtonCancelActionPerformed(evt);
			}
		});
		jPanel2.add(m_jButtonCancel);
		jPanel2.add(m_jButtonOK);

		jPanel5.add(jPanel2, java.awt.BorderLayout.LINE_END);

		getContentPane().add(jPanel5, java.awt.BorderLayout.SOUTH);

	}// </editor-fold>//GEN-END:initComponents

	private void m_jButtonRemoveActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jButtonRemoveActionPerformed

		m_aPaymentInfo.removeLast();
		printState();

	}// GEN-LAST:event_m_jButtonRemoveActionPerformed

	private void m_jButtonAddActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jButtonAddActionPerformed

		addSelectedPayment();

	}// GEN-LAST:event_m_jButtonAddActionPerformed

	public void addSelectedPayment() {

		PaymentInfo returnPayment = ((JPaymentInterface) m_jTabPayment.getSelectedComponent()).executePayment();
		if (returnPayment != null) {
			m_aPaymentInfo.add(returnPayment);
			printState();
		}
	}

	private void m_jTabPaymentStateChanged(javax.swing.event.ChangeEvent evt) {// GEN-FIRST:event_m_jTabPaymentStateChanged

		if (m_jTabPayment.getSelectedComponent() != null) {
			((JPaymentInterface) m_jTabPayment.getSelectedComponent()).activate(customerext,
					m_dTotal - m_aPaymentInfo.getTotal(), m_sTransactionID);
		}

	}// GEN-LAST:event_m_jTabPaymentStateChanged

	private void m_jButtonOKActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jButtonOKActionPerformed

		PaymentInfo returnPayment = ((JPaymentInterface) m_jTabPayment.getSelectedComponent()).executePayment();
		if (returnPayment != null) {
			m_aPaymentInfo.add(returnPayment);
			accepted = true;
			dispose();
		}

	}// GEN-LAST:event_m_jButtonOKActionPerformed

	private void m_jButtonCancelActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jButtonCancelActionPerformed

		dispose();

	}// GEN-LAST:event_m_jButtonCancelActionPerformed

	// Variables declaration - do not modify//GEN-BEGIN:variables
	private javax.swing.JPanel jPanel1;
	private javax.swing.JPanel jPanel2;
	private javax.swing.JPanel jPanel3;
	private javax.swing.JPanel jPanel4;
	private javax.swing.JPanel jPanel5;
	private javax.swing.JPanel jPanel6;
	private javax.swing.JButton m_jButtonAdd;
	private javax.swing.JButton m_jButtonCancel;
	private javax.swing.JButton m_jButtonOK;
	private javax.swing.JToggleButton m_jButtonPrint;
	private javax.swing.JButton m_jButtonRemove;
	private javax.swing.JLabel m_jLblRemainingEuros;
	private javax.swing.JLabel m_jLblTotalEuros1;
	private javax.swing.JLabel m_jRemaininglEuros;
	private javax.swing.JTabbedPane m_jTabPayment;
	private javax.swing.JLabel m_jTotalEuros;
	// End of variables declaration//GEN-END:variables

}
