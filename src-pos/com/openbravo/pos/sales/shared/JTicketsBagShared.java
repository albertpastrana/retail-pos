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

package com.openbravo.pos.sales.shared;

import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.ticket.TicketInfo;
import com.openbravo.pos.ticket.UserInfo;
import com.openbravo.pos.util.TillButtons;
import java.awt.event.KeyEvent;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.*;

import com.openbravo.basic.BasicException;
import com.openbravo.data.gui.MessageInf;
import com.openbravo.data.gui.JConfirmationDialog;
import com.openbravo.pos.sales.*;
import com.openbravo.pos.forms.*;

public class JTicketsBagShared extends JTicketsBag {

	private static final String MESSAGE_NO_TICKET = "message.noticket";
	private static final Logger LOGGER = Logger.getLogger(JTicketsBagShared.class.getName());

	private String m_sCurrentTicket = null;
	private boolean currentTicketPersisted;
	private TicketInfo suspendedTicket;
	private String suspendedTicketId;
	private boolean suspendedTicketPersisted;
	private boolean pickupFromSuspended;
	private boolean pickupRecovery;
	private DataLogicReceipts dlReceipts = null;
	private ButtonGroup m_sellerGroup = new ButtonGroup();
	private Map<String, JToggleButton> m_sellerButtons = new HashMap<String, JToggleButton>();
	private Map<String, UserInfo> m_sellers = new HashMap<String, UserInfo>();
	private UserInfo m_firstSeller;
	private UserInfo m_lastSeller;
	private final String host;
	private final javax.swing.Timer ownershipTimer;

	/** Creates new form JTicketsBagShared */
	public JTicketsBagShared(AppView app, TicketsEditor panelticket) {

		super(app, panelticket);

		dlReceipts = app.getBean(DataLogicReceipts.class);
		host = app.getProperties().getHost();
		panelticket.setTicketChangeListener(this::saveActiveTicket);
		ownershipTimer = new javax.swing.Timer(2000, e -> refreshTicketOwnership());

		initComponents();
		initSellerButtons();
	}

	public void activate() {

		// precondicion es que no tenemos ticket activado ni ticket en el panel

		m_sCurrentTicket = null;
		createTicket(m_lastSeller);
		pickupFromSuspended = true;
		ownershipTimer.start();

		// Authorization
		m_jDelTicket.setEnabled(
				m_App.getAppUserView().getUser().hasPermission("com.openbravo.pos.sales.JPanelTicketEdits"));

		// postcondicion es que tenemos ticket activado aqui y ticket en el panel
	}

	public boolean deactivate() {

		// precondicion es que tenemos ticket activado aqui y ticket en el panel

		// Keep the draft visible even while a parking-error dialog is modal.
		ownershipTimer.stop();
		if (!saveCurrentTicket()) {
			return false;
		}
		TicketInfo current = m_panelticket.getActiveTicket();
		if (!pickupRecovery) {
			suspendedTicket = current;
			suspendedTicketId = m_sCurrentTicket;
			suspendedTicketPersisted = currentTicketPersisted;
		}

		m_sCurrentTicket = null;
		m_panelticket.setActiveTicket(null, null);
		ownershipTimer.stop();

		return true;

		// postcondicion es que no tenemos ticket activado ni ticket en el panel
	}

	public void deleteTicket() {
		TicketInfo ticket = m_panelticket.getActiveTicket();
		if (currentTicketPersisted && m_sCurrentTicket != null && ticket != null) {
			try {
				if (!dlReceipts.deleteSharedTicket(m_sCurrentTicket, host)) {
					showTicketTaken();
				}
			} catch (BasicException e) {
				new MessageInf(e).show(this);
				return;
			}
		}
		clearSuspendedPickup();
		createTicket(null);
	}

	public boolean preparePayment() {
		if (!hasReceiptPrinter()) {
			LOGGER.info("event=prepare_payment_rejected reason=no_receipt_printer printer="
					+ m_App.getProperties().getProperty("machine.printer"));
			new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("message.noreceiptprinter")).show(this);
			return false;
		}
		try {
			if (dlReceipts.beginSharedTicketPayment(m_sCurrentTicket, host)) {
				LOGGER.info("event=prepare_payment_success ticket=" + m_sCurrentTicket + " host=" + host);
				return true;
			}
			LOGGER.info("event=prepare_payment_rejected reason=ticket_unavailable ticket=" + m_sCurrentTicket + " host="
					+ host);
		} catch (BasicException e) {
			LOGGER.log(Level.WARNING, "event=prepare_payment_failed ticket=" + m_sCurrentTicket + " host=" + host, e);
			new MessageInf(e).show(this);
			return false;
		}
		showTicketTaken();
		return false;
	}

	private boolean hasReceiptPrinter() {
		String printer = m_App.getProperties().getProperty("machine.printer");
		return printer != null && !printer.trim().isEmpty() && !"Not defined".equalsIgnoreCase(printer.trim());
	}

	public void cancelPayment() {
		try {
			dlReceipts.cancelSharedTicketPayment(m_sCurrentTicket, host);
		} catch (BasicException e) {
			new MessageInf(e).show(this);
		}
	}

	public void completePayment() throws BasicException {
		if (!dlReceipts.deleteSharedTicket(m_sCurrentTicket, host)) {
			throw new BasicException(AppLocal.getIntString(MESSAGE_NO_TICKET));
		}
		currentTicketPersisted = false;
	}

	protected JComponent getBagComponent() {
		return this;
	}

	protected JComponent getNullComponent() {
		return new JPanel();
	}

	private boolean saveCurrentTicket() {

		// save current ticket, if exists,
		TicketInfo ticket = m_panelticket.getActiveTicket();
		if (m_sCurrentTicket != null && ticket != null && (ticket.getLinesCount() > 0 || currentTicketPersisted
				|| pickupRecovery && ticket.getCustomer() != null)) {
			try {
				if (!dlReceipts.parkSharedTicket(m_sCurrentTicket, ticket, host, !currentTicketPersisted)) {
					currentTicketPersisted = true;
					LOGGER.warning("park rejected ticket=" + m_sCurrentTicket + " host=" + host);
					showTicketTaken();
					return false;
				}
				currentTicketPersisted = true;
			} catch (BasicException e) {
				new MessageInf(e).show(this);
				ownershipTimer.start();
				return false;
			}
		}
		return true;
	}

	private void saveActiveTicket() {
		if (!pickupRecovery)
			pickupFromSuspended = false;
		TicketInfo ticket = m_panelticket.getActiveTicket();
		if (m_sCurrentTicket == null || ticket == null) {
			return;
		}
		try {
			if (ticket.getLinesCount() == 0 && !com.openbravo.pos.customers.CustomerOrderPickup.isPickup(ticket)) {
				if (currentTicketPersisted && !dlReceipts.deleteSharedTicket(m_sCurrentTicket, host)) {
					showTicketTaken();
					createTicket(null);
				} else {
					currentTicketPersisted = false;
				}
			} else if (!dlReceipts.saveSharedTicket(m_sCurrentTicket, ticket, host, !currentTicketPersisted)) {
				LOGGER.warning("save rejected ticket=" + m_sCurrentTicket + " host=" + host);
				showTicketTaken();
				createTicket(null);
			} else {
				currentTicketPersisted = true;
			}
		} catch (BasicException e) {
			new MessageInf(e).show(this);
		}
	}

	private void setActiveTicket(String id) throws BasicException {

		// BEGIN TRANSACTION
		TicketInfo ticket = dlReceipts.claimSharedTicket(id, host);
		if (ticket == null) {
			// Does not exists ???
			throw new BasicException(AppLocal.getIntString(MESSAGE_NO_TICKET));
		} else {
			m_sCurrentTicket = id;
			currentTicketPersisted = true;
			resolveSeller(ticket);
			m_panelticket.setActiveTicket(ticket, null);
			syncSellerSelection();
			clearSuspendedPickup();
			m_panelticket.showPickupReminder(ticket);
		}
		// END TRANSACTION
	}

	@Override
	public boolean restoreTicket(String sharedId, TicketInfo snapshot) throws BasicException {
		if (sharedId != null) {
			TicketInfo restored = dlReceipts.reclaimParkedTicket(sharedId, host, ticket -> {
				if (snapshot != null && !matchesAccountSnapshot(ticket, snapshot))
					throw new BasicException(AppLocal.getIntString("customer.account.salechanged"));
				refreshRestoredCustomer(ticket);
			});
			if (restored == null)
				return false;
			m_sCurrentTicket = sharedId;
			currentTicketPersisted = true;
			resolveSeller(restored);
			m_panelticket.setActiveTicket(restored, null);
			syncSellerSelection();
			ownershipTimer.start();
			clearSuspendedPickup();
			m_panelticket.showPickupReminder(restored);
			return true;
		}
		if (snapshot != null) {
			TicketInfo restored = snapshot.copyTicket();
			refreshRestoredCustomer(restored);
			resolveSeller(restored);
			m_panelticket.setActiveTicket(restored, null);
			syncSellerSelection();
			ownershipTimer.start();
			clearSuspendedPickup();
			m_panelticket.showPickupReminder(restored);
		}
		return true;
	}

	private boolean matchesAccountSnapshot(TicketInfo ticket, TicketInfo snapshot) {
		if (!java.util.Objects.equals(ticket.getCustomerId(), snapshot.getCustomerId())
				|| ticket.getTicketType() != snapshot.getTicketType()
				|| !ticket.getProperties().equals(snapshot.getProperties())
				|| ticket.getLinesCount() != snapshot.getLinesCount())
			return false;
		for (int index = 0; index < ticket.getLinesCount(); index++) {
			var actual = ticket.getLine(index);
			var expected = snapshot.getLine(index);
			if (!java.util.Objects.equals(actual.getProductID(), expected.getProductID())
					|| Double.compare(actual.getMultiply(), expected.getMultiply()) != 0
					|| Double.compare(actual.getPrice(), expected.getPrice()) != 0
					|| !actual.getProperties().equals(expected.getProperties())
					|| !java.util.Objects.equals(actual.getTaxInfo() == null ? null : actual.getTaxInfo().getId(),
							expected.getTaxInfo() == null ? null : expected.getTaxInfo().getId())
					|| Double.compare(actual.getTaxRate(), expected.getTaxRate()) != 0)
				return false;
		}
		return true;
	}

	public String getCurrentTicketId() {
		return m_sCurrentTicket;
	}

	public String getAccountTicketId() {
		TicketInfo ticket = m_panelticket.getActiveTicket();
		return currentTicketPersisted || ticket != null && ticket.getLinesCount() > 0 ? m_sCurrentTicket : null;
	}

	private void newTicket() {

		if (saveCurrentTicket()) {
			clearSuspendedPickup();
			createTicket(null);
		}
	}

	private void createTicket(UserInfo seller) {
		pickupFromSuspended = false;
		TicketInfo ticket = new TicketInfo();
		UserInfo selectedSeller = seller == null ? (m_lastSeller == null ? m_firstSeller : m_lastSeller) : seller;
		ticket.setUser(selectedSeller);
		m_App.getAppUserView().getUser().setSelectedTicketUser(selectedSeller);
		m_lastSeller = selectedSeller;
		m_sCurrentTicket = UUID.randomUUID().toString(); // m_fmtid.format(ticket.getId());
		currentTicketPersisted = false;
		m_panelticket.setActiveTicket(ticket, null);
		syncSellerSelection();
		ownershipTimer.start();
	}

	private void showTicketTaken() {
		new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString(MESSAGE_NO_TICKET)).show(this);
	}

	private void switchToSeller(AppUser user) {
		m_lastSeller = user.getUserInfo();
		m_App.getAppUserView().getUser().setSelectedTicketUser(m_lastSeller);
		TicketInfo currentTicket = m_panelticket.getActiveTicket();
		if (currentTicket != null && currentTicket.getUser() != null
				&& user.getId().equals(currentTicket.getUser().getId())) {
			syncSellerSelection();
			return;
		}

		if (!saveCurrentTicket()) {
			syncSellerSelection();
			return;
		}

		clearSuspendedPickup();
		try {
			String ticketId = dlReceipts.claimSharedTicketForSeller(user.getId(), host);
			if (ticketId == null) {
				createTicket(user.getUserInfo());
			} else {
				setActiveTicketFromClaim(ticketId, dlReceipts.getSharedTicket(ticketId));
			}
		} catch (BasicException e) {
			new MessageInf(e).show(this);
			createTicket(user.getUserInfo());
		}
	}

	private void setActiveTicketFromClaim(String id, TicketInfo ticket) {
		if (ticket == null) {
			LOGGER.warning("claimed ticket could not be read ticket=" + id + " host=" + host);
			try {
				dlReceipts.deleteSharedTicket(id, host);
			} catch (BasicException e) {
				LOGGER.warning("could not release unreadable ticket=" + id + " host=" + host);
			}
			createTicket(null);
			return;
		}
		m_sCurrentTicket = id;
		currentTicketPersisted = true;
		resolveSeller(ticket);
		m_panelticket.setActiveTicket(ticket, null);
		syncSellerSelection();
		ownershipTimer.start();
		clearSuspendedPickup();
		m_panelticket.showPickupReminder(ticket);
	}

	private void refreshTicketOwnership() {
		if (!currentTicketPersisted || m_sCurrentTicket == null) {
			return;
		}
		try {
			if (!dlReceipts.isSharedTicketOwned(m_sCurrentTicket, host)) {
				LOGGER.warning("ticket no longer owned ticket=" + m_sCurrentTicket + " host=" + host);
				currentTicketPersisted = false;
				createTicket(null);
			}
		} catch (BasicException e) {
			LOGGER.warning(
					"ownership check failed ticket=" + m_sCurrentTicket + " host=" + host + " error=" + e.getMessage());
		}
	}

	private void resolveSeller(TicketInfo ticket) {
		UserInfo seller = ticket.getUser();
		if (seller != null) {
			// The stored seller is a snapshot, so take the current name and discard
			// sellers that are no longer available.
			UserInfo currentSeller = m_sellers.get(seller.getId());
			ticket.setUser(currentSeller == null ? m_firstSeller : currentSeller);
			m_lastSeller = ticket.getUser();
			m_App.getAppUserView().getUser().setSelectedTicketUser(m_lastSeller);
		} else {
			ticket.setUser(m_firstSeller);
			m_lastSeller = m_firstSeller;
			m_App.getAppUserView().getUser().setSelectedTicketUser(m_firstSeller);
		}
	}

	private void initSellerButtons() {
		try {
			DataLogicSystem dlSystem = m_App.getBean(DataLogicSystem.class);
			List people = dlSystem.listPeopleVisible();

			int position = 0;
			boolean hasSeller = false;
			for (Iterator i = people.iterator(); i.hasNext();) {
				final AppUser user = (AppUser) i.next();
				if (AppUser.ROLE_ADMINISTRATOR.equals(user.getRole())) {
					continue;
				}
				if (!hasSeller) {
					jPanel1.add(Box.createHorizontalStrut(20));
					hasSeller = true;
				}
				if (m_firstSeller == null) {
					m_firstSeller = user.getUserInfo();
				}
				// Match the keyboard's F1–F4, F5–F8, and F9 groups.
				if (position == 4 || position == 8) {
					jPanel1.add(Box.createHorizontalStrut(UIScale.scale(16)));
				}
				int shortcutKey = getSellerShortcut(position++);
				String shortcut = shortcutKey == 0 ? null : KeyEvent.getKeyText(shortcutKey);

				JToggleButton button = new JToggleButton(user.getIcon());
				TillButtons.labelUnderIcon(button, shortcut);
				button.setToolTipText(shortcut == null ? user.getName() : user.getName() + " (" + shortcut + ")");
				button.getAccessibleContext().setAccessibleName(user.getName());
				button.setFocusPainted(false);
				button.setFocusable(false);
				button.setRequestFocusEnabled(false);
				button.addActionListener(new java.awt.event.ActionListener() {
					public void actionPerformed(java.awt.event.ActionEvent evt) {
						switchToSeller(user);
					}
				});

				if (shortcutKey != 0) {
					bindSellerShortcut(shortcutKey, user);
				}

				m_sellerGroup.add(button);
				m_sellerButtons.put(user.getId(), button);
				m_sellers.put(user.getId(), user.getUserInfo());
				jPanel1.add(button);
			}
		} catch (BasicException e) {
			new MessageInf(e).show(this);
		}
	}

	// Function keys do not reach the code field, which reads every printable
	// character as part of a barcode. F10 opens the window menu, so the keys stop
	// at
	// F9 and any further seller is mouse only.
	private static int getSellerShortcut(int position) {
		return position < 9 ? KeyEvent.VK_F1 + position : 0;
	}

	private void bindSellerShortcut(int shortcutKey, final AppUser user) {

		// The code field keeps the focus while selling, so the binding is on the
		// window.
		String actionKey = "seller." + user.getId();

		getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(shortcutKey, 0), actionKey);
		getActionMap().put(actionKey, new AbstractAction() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				switchToSeller(user);
			}
		});
	}

	private void syncSellerSelection() {
		m_sellerGroup.clearSelection();

		TicketInfo ticket = m_panelticket.getActiveTicket();
		if (ticket != null && ticket.getUser() != null) {
			JToggleButton button = m_sellerButtons.get(ticket.getUser().getId());
			if (button != null) {
				button.setSelected(true);
			}
		}
	}

	public UserInfo getSelectedSeller() {
		for (Map.Entry<String, JToggleButton> entry : m_sellerButtons.entrySet()) {
			if (entry.getValue().isSelected())
				return m_sellers.get(entry.getKey());
		}
		return m_firstSeller;
	}

	@Override
	public com.openbravo.pos.customers.CustomerOrderPickup.Result pickupCustomerOrders(String customerId,
			List<String> ids) throws BasicException {
		return pickupCustomerOrders(customerId, ids, null);
	}

	@Override
	public com.openbravo.pos.customers.CustomerOrderPickup.Result pickupCustomerOrders(String customerId,
			List<String> ids, com.openbravo.pos.customers.CustomerOrderPickup.SelectedOrder selected)
			throws BasicException {
		TicketInfo source = m_panelticket.getActiveTicket();
		String sourceId = m_sCurrentTicket;
		boolean reclaim = currentTicketPersisted;
		if (pickupRecovery && suspendedTicket != null && source != null && source != suspendedTicket
				&& (source.getLinesCount() > 0 || source.getCustomer() != null || currentTicketPersisted)
				&& !saveCurrentTicket())
			throw new BasicException(AppLocal.getIntString(MESSAGE_NO_TICKET));
		// Activation creates an empty sale. Recover the exact sale we left,
		// including an empty one with a customer, rather than choosing a seller's
		// arbitrary parked sale.
		if (source != null && suspendedTicket != null && (pickupRecovery
				|| pickupFromSuspended && source.getLinesCount() == 0 && source.getCustomer() == null)) {
			source = suspendedTicket;
			sourceId = suspendedTicketId;
			reclaim = suspendedTicketPersisted;
		}
		com.openbravo.pos.customers.CustomerOrderPickup.Result result;
		try {
			result = pickupCustomerOrders(customerId, ids, source, sourceId, reclaim, true, selected);
		} catch (BasicException failure) {
			if (source != null) {
				suspendedTicket = source;
				suspendedTicketId = sourceId;
				suspendedTicketPersisted = reclaim;
			}
			pickupRecovery = true;
			pickupFromSuspended = true;
			throw failure;
		}
		m_sCurrentTicket = result.sharedId();
		currentTicketPersisted = true;
		clearSuspendedPickup();
		syncSellerSelection();
		return result;
	}

	private void clearSuspendedPickup() {
		suspendedTicket = null;
		suspendedTicketId = null;
		suspendedTicketPersisted = false;
		pickupFromSuspended = false;
		pickupRecovery = false;
	}

	/**
	 * This method is called from within the constructor to initialize the form.
	 * WARNING: Do NOT modify this code. The content of this method is always
	 * regenerated by the Form Editor.
	 */
	// <editor-fold defaultstate="collapsed" desc=" Generated Code
	// ">//GEN-BEGIN:initComponents
	private void initComponents() {
		jPanel1 = new javax.swing.JPanel();
		m_jNewTicket = new javax.swing.JButton();
		m_jDelTicket = new javax.swing.JButton();
		m_jListTickets = new javax.swing.JButton();

		setLayout(new java.awt.BorderLayout());

		m_jNewTicket.setIcon(TillButtons.icon("/com/openbravo/images/till/plus-circle.png"));
		m_jNewTicket.setToolTipText(AppLocal.getIntString("tooltiptext.newticket")); // NOI18N
		TillButtons.labelUnderIcon(m_jNewTicket, AppLocal.getIntString("buttonlabel.newticket")); // NOI18N
		m_jNewTicket.setFocusPainted(false);
		m_jNewTicket.setFocusable(false);
		m_jNewTicket.setRequestFocusEnabled(false);
		m_jNewTicket.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jNewTicketActionPerformed(evt);
			}
		});

		jPanel1.add(m_jNewTicket);

		m_jDelTicket.setIcon(TillButtons.icon("/com/openbravo/images/till/trash.png"));
		m_jDelTicket.setToolTipText(AppLocal.getIntString("tooltiptext.deleteticket")); // NOI18N
		TillButtons.labelUnderIcon(m_jDelTicket, AppLocal.getIntString("buttonlabel.deleteticket")); // NOI18N
		m_jDelTicket.setFocusPainted(false);
		m_jDelTicket.setFocusable(false);
		m_jDelTicket.setRequestFocusEnabled(false);
		m_jDelTicket.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jDelTicketActionPerformed(evt);
			}
		});

		jPanel1.add(m_jDelTicket);

		m_jListTickets.setIcon(TillButtons.icon("/com/openbravo/images/till/list-bullets.png"));
		m_jListTickets.setToolTipText(AppLocal.getIntString("tooltiptext.listtickets")); // NOI18N
		TillButtons.labelUnderIcon(m_jListTickets, AppLocal.getIntString("buttonlabel.listtickets")); // NOI18N
		m_jListTickets.setFocusPainted(false);
		m_jListTickets.setFocusable(false);
		m_jListTickets.setRequestFocusEnabled(false);
		m_jListTickets.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jListTicketsActionPerformed(evt);
			}
		});

		jPanel1.add(m_jListTickets);

		add(jPanel1, java.awt.BorderLayout.WEST);

	}// </editor-fold>//GEN-END:initComponents

	private void m_jListTicketsActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jListTicketsActionPerformed

		SwingUtilities.invokeLater(new Runnable() {
			public void run() {

				try {
					List<SharedTicketInfo> l = dlReceipts.getSharedTicketList();

					JTicketsBagSharedList listDialog = JTicketsBagSharedList.newJDialog(JTicketsBagShared.this);
					String id = listDialog.showTicketsList(l);

					if (id != null) {
						if (saveCurrentTicket()) {
							setActiveTicket(id);
						}
					}
				} catch (BasicException e) {
					new MessageInf(e).show(JTicketsBagShared.this);
					newTicket();
				}
			}
		});

	}// GEN-LAST:event_m_jListTicketsActionPerformed

	private void m_jDelTicketActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jDelTicketActionPerformed

		int res = JConfirmationDialog.show(this, AppLocal.getIntString("message.wannadelete"),
				AppLocal.getIntString("title.editor"), AppLocal.getIntString("confirm.cancel"),
				AppLocal.getIntString("confirm.delete"), true);
		if (res == JOptionPane.YES_OPTION) {
			deleteTicket();
		}

	}// GEN-LAST:event_m_jDelTicketActionPerformed

	private void m_jNewTicketActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jNewTicketActionPerformed

		newTicket();

	}// GEN-LAST:event_m_jNewTicketActionPerformed

	// Variables declaration - do not modify//GEN-BEGIN:variables
	private javax.swing.JPanel jPanel1;
	private javax.swing.JButton m_jDelTicket;
	private javax.swing.JButton m_jListTickets;
	private javax.swing.JButton m_jNewTicket;
	// End of variables declaration//GEN-END:variables

}
