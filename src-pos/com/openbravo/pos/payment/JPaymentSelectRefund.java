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
import java.awt.ComponentOrientation;
import java.awt.Dialog;
import java.awt.Frame;
import java.awt.Window;

/**
 *
 * @author adrianromero
 */
public class JPaymentSelectRefund extends JPaymentSelect {
	private boolean preferAccount;
	private JPaymentAccountRefund accountPanel;
	private double refundTotal;

	@Override
	public boolean showDialog(double total, com.openbravo.pos.customers.CustomerInfoExt customer) {
		refundTotal = total;
		return super.showDialog(total, customer);
	}

	public void setPreferAccount(boolean value) {
		preferAccount = value;
	}

	/** Creates new form JPaymentSelect */
	protected JPaymentSelectRefund(java.awt.Frame parent, boolean modal, ComponentOrientation o) {
		super(parent, modal, o);
	}

	/** Creates new form JPaymentSelect */
	protected JPaymentSelectRefund(java.awt.Dialog parent, boolean modal, ComponentOrientation o) {
		super(parent, modal, o);
	}

	public static JPaymentSelect getDialog(Component parent) {

		Window window = getWindow(parent);

		if (window instanceof Frame) {
			return new JPaymentSelectRefund((Frame) window, true, parent.getComponentOrientation());
		} else {
			return new JPaymentSelectRefund((Dialog) window, true, parent.getComponentOrientation());
		}
	}

	protected void addTabs() {
		enablePaymentTabKeyboardNavigation();
		addTabPayment(new JPaymentSelect.JPaymentPaperRefundCreator());
		addTabPayment(new JPaymentSelect.JPaymentCashRefundCreator());
		addTabPayment(new JPaymentSelect.JPaymentMagcardRefundCreator());
		accountPanel = null;
		if (getCustomer() != null && getCustomer().getCurdebt() != null && getCustomer().getCurdebt() > 0) {
			accountPanel = (JPaymentAccountRefund) addTabPayment(new JPaymentCreator() {
				public JPaymentInterface createJPayment() {
					return new JPaymentAccountRefund(JPaymentSelectRefund.this);
				}
				public String getKey() {
					return "sales.Total";
				}
				public String getLabelKey() {
					return "tab.reduceaccount";
				}
				public String getIconKey() {
					return "/com/openbravo/images/wallet.png";
				}
			});
			if (accountPanel != null) {
				accountPanel.activate(getCustomer(), refundTotal, null);
			}
		}
		setHeaderVisible(true);
	}

	@Override
	protected void selectInitialPayment() {
		if (preferAccount && accountPanel != null) {
			selectPayment(accountPanel);
		}
	}

	protected void setStatusPanel(boolean isPositive, boolean isComplete) {

		setAddEnabled(isPositive && !isComplete);
		setOKEnabled(isComplete);
	}

	protected PaymentInfo getDefaultPayment(double total) {
		return new PaymentInfoTicket(total, "cashrefund");
	}
}
