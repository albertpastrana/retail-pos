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
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import com.openbravo.basic.BasicException;
import com.openbravo.pos.catalog.CatalogSelector;
import com.openbravo.pos.catalog.JCatalog;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.ticket.ProductInfoExt;
import com.openbravo.pos.ticket.TicketInfo;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;

public class JPanelTicketSales extends JPanelTicket {
	private static String pendingCustomerId;
	public record CustomerAccountRequest(com.openbravo.pos.forms.AppUserView owner, String customerId,
			String sharedTicketId, TicketInfo ticket, boolean itemRecovery) {
		public CustomerAccountRequest(com.openbravo.pos.forms.AppUserView owner, String customerId,
				String sharedTicketId, TicketInfo ticket) {
			this(owner, customerId, sharedTicketId, ticket, false);
		}
	}
	private static CustomerAccountRequest pendingAccountRequest;
	private static CustomerAccountRequest pendingRestore;
	private static PickupRequest pendingPickup;
	private record PickupRequest(String customerId, java.util.List<String> ids,
			com.openbravo.pos.customers.CustomerOrderPickup.SelectedOrder selected) {
	}

	public static synchronized void requestCustomer(String id) {
		pendingCustomerId = id;
		pendingPickup = null;
	}

	public static synchronized void requestOrderPickup(String customerId, java.util.List<String> ids) {
		pendingCustomerId = null;
		pendingPickup = new PickupRequest(customerId, java.util.List.copyOf(ids), null);
	}

	public static synchronized void requestOrderPickup(String customerId,
			com.openbravo.pos.customers.CustomerOrderPickup.SelectedOrder selected) {
		pendingCustomerId = null;
		pendingPickup = new PickupRequest(customerId, java.util.List.of(selected.id()), selected);
	}

	public static synchronized boolean hasCustomerRequest() {
		return pendingCustomerId != null || pendingPickup != null;
	}

	public static synchronized void requestCustomerAccount(com.openbravo.pos.forms.AppUserView owner, String customerId,
			String sharedTicketId, TicketInfo ticket) {
		pendingAccountRequest = new CustomerAccountRequest(owner, customerId, sharedTicketId, ticket);
	}

	public static synchronized CustomerAccountRequest consumeCustomerAccountRequest(
			com.openbravo.pos.forms.AppUserView owner) {
		CustomerAccountRequest request = pendingAccountRequest;
		pendingAccountRequest = null;
		return request != null && request.owner() == owner ? request : null;
	}

	public static synchronized void clearCustomerAccountRequest() {
		pendingAccountRequest = null;
	}

	public static synchronized void clearRestoreRequest() {
		pendingRestore = null;
	}

	public static synchronized void clearAccountNavigation(com.openbravo.pos.forms.AppUserView owner) {
		if (pendingAccountRequest != null && pendingAccountRequest.owner() == owner)
			pendingAccountRequest = null;
		if (pendingRestore != null && pendingRestore.owner() == owner)
			pendingRestore = null;
	}

	public static synchronized void requestRestore(CustomerAccountRequest request) {
		pendingRestore = request;
	}

	private static synchronized CustomerAccountRequest peekRestore(com.openbravo.pos.forms.AppUserView owner) {
		return pendingRestore != null && pendingRestore.owner() == owner ? pendingRestore : null;
	}

	public static synchronized boolean hasRestoreRequest(com.openbravo.pos.forms.AppUserView owner) {
		return peekRestore(owner) != null;
	}

	private static final int COMPACT_SCREEN_HEIGHT = 900;
	private static final int COMPACT_CATALOG_HEIGHT = 245;

	private CatalogSelector m_cat;

	/** Creates a new instance of JPanelTicketSales */
	public JPanelTicketSales() {
	}

	@Override
	public void init(AppView app) {
		super.init(app);
		m_ticketlines.addListSelectionListener(new CatalogSelectionListener());
	}

	public String getTitle() {
		return null;
	}

	protected Component getSouthComponent() {
		m_cat = new JCatalog(dlSales, "true".equals(m_jbtnconfig.getProperty("pricevisible")),
				"true".equals(m_jbtnconfig.getProperty("taxesincluded")),
				Integer.parseInt(m_jbtnconfig.getProperty("img-width", "64")),
				Integer.parseInt(m_jbtnconfig.getProperty("img-height", "54")));
		m_cat.addActionListener(new CatalogListener());
		m_cat.getComponent()
				// Room for two compact tile rows plus the breadcrumb; raises the
				// catalogue boundary towards the keypad notice at counter size.
				.setPreferredSize(new Dimension(0, catalogHeight(
						Integer.parseInt(m_jbtnconfig.getProperty("cat-height", "312")), screenHeight())));
		return m_cat.getComponent();
	}

	static int catalogHeight(int configuredHeight, int screenHeight) {
		if (screenHeight > COMPACT_SCREEN_HEIGHT) {
			return configuredHeight;
		}
		return Math.min(configuredHeight, Math.max(0, screenHeight - (COMPACT_SCREEN_HEIGHT - COMPACT_CATALOG_HEIGHT)));
	}

	private static int screenHeight() {
		if (GraphicsEnvironment.isHeadless()) {
			return Integer.MAX_VALUE;
		}
		return Toolkit.getDefaultToolkit().getScreenSize().height;
	}

	protected void resetSouthComponent() {
		m_cat.showCatalogPanel(null);
	}

	protected JTicketsBag getJTicketsBag() {
		return JTicketsBag.createTicketsBag(m_App.getProperties().getProperty("machine.ticketsbag"), m_App, this);
	}

	@Override
	public void activate() throws BasicException {
		super.activate();
		m_cat.loadCatalog();
		restorePendingAccount();
		// Pickup is applied by the originating customer screen after navigation
		// succeeds, so failures remain visible there and cannot be swallowed by
		// the generic task-activation error handler.
		synchronized (JPanelTicketSales.class) {
			if (pendingPickup == null)
				applyPendingCustomer();
		}
		clearRestoreRequest();
	}

	protected void restorePendingAccount() throws BasicException {
		CustomerAccountRequest restore = peekRestore(m_App.getAppUserView());
		if (restore != null) {
			boolean restored = restore.itemRecovery()
					? restoreItemsWithoutCustomer(restore.ticket())
					: restoreTicket(restore.sharedTicketId(), restore.ticket());
			if (!restored)
				throw new BasicException(AppLocal.getIntString("message.noticket"));
		}
	}

	/**
	 * Also handles navigation when Sales was already activated as the first task.
	 */
	public void applyPendingCustomer() throws BasicException {
		String id;
		PickupRequest pickup;
		synchronized (JPanelTicketSales.class) {
			id = pendingCustomerId;
			pendingCustomerId = null;
			pickup = pendingPickup;
			pendingPickup = null;
		}
		if (pickup != null) {
			if (!m_App.getAppUserView().getUser().hasPermission(JPanelTicketSales.class.getName())
					|| !m_App.getAppUserView().getUser()
							.hasPermission(com.openbravo.pos.inventory.ReplenishmentPanel.class.getName()))
				throw new BasicException(AppLocal.getIntString("customers.pickup.error"));
			java.util.List<String> manualProducts = pickup.selected() == null
					? pickupCustomerOrders(pickup.customerId(), pickup.ids())
					: pickupCustomerOrder(pickup.customerId(), pickup.selected());
			if (!manualProducts.isEmpty())
				showManualPickupWarning(manualProducts);
			return;
		}
		if (id != null) {
			if (getActiveTicket() == null)
				throw new BasicException(AppLocal.getIntString("message.notactive"));
			CustomerInfoExt customer = dlSales.loadCustomerExt(id);
			if (customer == null)
				throw new BasicException(AppLocal.getIntString("customer.loaderror"));
			getActiveTicket().setCustomer(customer);
			setActiveTicket(getActiveTicket(), null);
		}
	}

	protected void showManualPickupWarning(java.util.List<String> products) {
		showManualPickupMessage(products, "customers.pickup.manualProducts");
	}

	@Override
	public void showPickupReminder(TicketInfo ticket) {
		java.util.List<String> products = com.openbravo.pos.customers.CustomerOrderPickup.manualProducts(ticket);
		if (!products.isEmpty())
			javax.swing.SwingUtilities.invokeLater(() -> {
				if (getActiveTicket() == ticket)
					showManualPickupReminder(products);
			});
	}

	protected void showManualPickupReminder(java.util.List<String> products) {
		showManualPickupMessage(products, "customers.pickup.manualReminder");
	}

	private void showManualPickupMessage(java.util.List<String> products, String messageKey) {
		javax.swing.JTextArea list = new javax.swing.JTextArea(String.join("\n", products),
				Math.max(3, Math.min(8, products.size())), 36);
		list.setEditable(false);
		list.setLineWrap(true);
		list.setWrapStyleWord(true);
		list.setCaretPosition(0);
		javax.swing.JOptionPane.showMessageDialog(this,
				new Object[]{AppLocal.getIntString(messageKey), new javax.swing.JScrollPane(list),
						AppLocal.getIntString("customers.pickup.manualDelivered")},
				AppLocal.getIntString("customers.screen.pickupOrders"), javax.swing.JOptionPane.WARNING_MESSAGE);
	}

	private class CatalogListener implements ActionListener {
		public void actionPerformed(ActionEvent e) {
			buttonTransition((ProductInfoExt) e.getSource());
		}
	}

	private class CatalogSelectionListener implements ListSelectionListener {
		public void valueChanged(ListSelectionEvent e) {

			if (!e.getValueIsAdjusting()) {
				int i = m_ticketlines.getSelectedIndex();

				if (i >= 0) {
					// Look for the first non auxiliar product.
					while (i >= 0 && m_oTicket.getLine(i).isProductCom()) {
						i--;
					}

					// Show the accurate catalog panel...
					if (i >= 0) {
						m_cat.showCatalogPanel(m_oTicket.getLine(i).getProductID());
					} else {
						m_cat.showCatalogPanel(null);
					}
				}
			}
		}
	}
}
