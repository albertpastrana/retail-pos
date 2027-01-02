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

package com.openbravo.pos.sales;

import com.openbravo.pos.sales.simple.JTicketsBagSimple;
import com.openbravo.pos.forms.*;
import javax.swing.*;
import com.openbravo.pos.sales.shared.JTicketsBagShared;
import com.openbravo.pos.ticket.TicketInfo;
import com.openbravo.basic.BasicException;

public abstract class JTicketsBag extends JPanel {

	protected AppView m_App;
	protected DataLogicSales m_dlSales;
	protected TicketsEditor m_panelticket;

	/** Creates new form JTicketsBag */
	public JTicketsBag(AppView oApp, TicketsEditor panelticket) {
		m_App = oApp;
		m_panelticket = panelticket;
		m_dlSales = m_App.getBean(DataLogicSales.class);
	}

	public abstract void activate();

	public abstract boolean deactivate();

	public abstract void deleteTicket();

	public void afterPayment() {
		deleteTicket();
	}

	public boolean preparePayment() {
		return true;
	}

	public com.openbravo.pos.forms.CashSession saveTicket(com.openbravo.pos.ticket.TicketInfo ticket, String location,
			String terminal) throws com.openbravo.basic.BasicException {
		return m_dlSales.saveTicket(ticket, location, terminal);
	}

	public void cancelPayment() {
		// Ticket modes without shared rows have no payment lock to release.
	}

	public void scanReceipt(String barcode) {
		// Receipt lookup is only available in the completed-sales bag.
	}

	public void completePayment() throws com.openbravo.basic.BasicException {
		// Ticket modes without shared rows have nothing to remove.
	}

	public boolean restoreTicket(String sharedId, TicketInfo snapshot) throws BasicException {
		if (sharedId != null)
			return false;
		if (snapshot != null) {
			var restored = snapshot.copyTicket();
			refreshRestoredCustomer(restored);
			m_panelticket.setActiveTicket(restored, null);
		}
		return true;
	}

	protected void refreshRestoredCustomer(com.openbravo.pos.ticket.TicketInfo ticket) throws BasicException {
		if (ticket.getCustomer() != null) {
			var customer = m_dlSales.loadCustomerExt(ticket.getCustomer().getId());
			if (customer == null)
				throw new BasicException(com.openbravo.pos.forms.AppLocal.getIntString("customer.loaderror"));
			ticket.setCustomer(customer);
		}
		m_panelticket.validateAccountRestore(ticket);
	}

	public com.openbravo.pos.customers.CustomerOrderPickup.Result pickupCustomerOrders(String customerId,
			java.util.List<String> ids) throws com.openbravo.basic.BasicException {
		return pickupCustomerOrders(customerId, ids, null);
	}

	public com.openbravo.pos.customers.CustomerOrderPickup.Result pickupCustomerOrders(String customerId,
			java.util.List<String> ids, com.openbravo.pos.customers.CustomerOrderPickup.SelectedOrder selected)
			throws com.openbravo.basic.BasicException {
		return pickupCustomerOrders(customerId, ids, m_panelticket.getActiveTicket(),
				java.util.UUID.randomUUID().toString(), false, false, selected);
	}

	protected com.openbravo.pos.customers.CustomerOrderPickup.Result pickupCustomerOrders(String customerId,
			java.util.List<String> ids, com.openbravo.pos.ticket.TicketInfo source, String sourceId, boolean reclaim,
			boolean shared) throws com.openbravo.basic.BasicException {
		return pickupCustomerOrders(customerId, ids, source, sourceId, reclaim, shared, null);
	}

	protected com.openbravo.pos.customers.CustomerOrderPickup.Result pickupCustomerOrders(String customerId,
			java.util.List<String> ids, com.openbravo.pos.ticket.TicketInfo source, String sourceId, boolean reclaim,
			boolean shared, com.openbravo.pos.customers.CustomerOrderPickup.SelectedOrder selected)
			throws com.openbravo.basic.BasicException {
		var user = m_App.getAppUserView().getUser();
		if (!user.hasPermission(JPanelTicketSales.class.getName())
				|| !user.hasPermission(com.openbravo.pos.inventory.ReplenishmentPanel.class.getName()))
			throw new BasicException(com.openbravo.pos.forms.AppLocal.getIntString("customers.pickup.error"));
		var pickup = new com.openbravo.pos.customers.CustomerOrderPickup(m_App.getSession(), m_dlSales,
				m_App.getBean(DataLogicReceipts.class),
				m_App.getBean(com.openbravo.pos.inventory.DataLogicReplenishment.class),
				m_panelticket.getTaxSnapshot());
		var result = pickup.transfer(customerId, ids, source, sourceId, reclaim, shared,
				m_App.getProperties().getHost(), m_App.getAppUserView().getUser().getId(), selected);
		m_panelticket.setActivePickupTicket(result.ticket());
		return result;
	}

	protected abstract JComponent getBagComponent();

	protected abstract JComponent getNullComponent();

	public static JTicketsBag createTicketsBag(String sName, AppView app, TicketsEditor panelticket) {

		if ("simple".equals(sName)) {
			return new JTicketsBagSimple(app, panelticket);
		} else {
			// "standard", and former "restaurant" configs: parked tickets
			return new JTicketsBagShared(app, panelticket);
		}
	}
}
