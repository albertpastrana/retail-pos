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

import com.openbravo.pos.ticket.TicketInfo;
import com.openbravo.pos.ticket.TicketLineInfo;
import com.openbravo.pos.ticket.LoyaltyStamps;

import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import com.openbravo.data.gui.MessageInf;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.forms.SupervisorAuthorization;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.printer.*;
import com.openbravo.basic.BasicException;
import com.openbravo.data.gui.JMessageDialog;
import com.openbravo.data.gui.JConfirmationDialog;
import com.openbravo.format.Formats;
import com.openbravo.pos.customers.DataLogicCustomers;
import com.openbravo.pos.scripting.ScriptEngine;
import com.openbravo.pos.scripting.ScriptException;
import com.openbravo.pos.scripting.ScriptFactory;
import com.openbravo.pos.forms.DataLogicSystem;
import com.openbravo.pos.ticket.TicketSearchFilter;
import com.openbravo.pos.ticket.FindTicketsInfo;
import com.openbravo.pos.ticket.ReceiptBarcode;
import com.openbravo.beans.JNumberEvent;
import com.openbravo.beans.JNumberEventListener;
import com.openbravo.beans.JNumberKeys;

public class JTicketsBagTicket extends JTicketsBag {

	private static final Logger LOGGER = Logger.getLogger(JTicketsBagTicket.class.getName());

	private DataLogicSystem m_dlSystem = null;
	protected DataLogicCustomers dlCustomers = null;

	private DeviceTicket m_TP;
	private TicketParser m_TTP;
	private TicketParser m_TTP2;

	private TicketInfo m_ticket;
	private TicketInfo m_ticketCopy;

	private JTicketsBagTicketBag m_TicketsBagTicketBag;

	private JPanelTicketEdits m_panelticketedit;

	private static final int RECENT_TICKETS = 30;
	private static final int GIFT_RECEIPT_DIALOG_WIDTH = 760;
	private static final int GIFT_RECEIPT_PRODUCT_WIDTH = 560;
	private JTable m_jRecentTickets;
	private TicketSearchPanel ticketSearch;
	private JLabel ticketSearchStatus;
	private JPanel ticketListPanel;
	private boolean searchPending;

	/** Creates new form JTicketsBagTicket */
	public JTicketsBagTicket(AppView app, JPanelTicketEdits panelticket) {

		super(app, panelticket);
		long started = System.nanoTime();
		LOGGER.log(Level.INFO, "event=recent_sales_bag_init_start");
		m_panelticketedit = panelticket;
		m_dlSystem = m_App.getBean(DataLogicSystem.class);
		dlCustomers = m_App.getBean(DataLogicCustomers.class);

		// Inicializo la impresora...
		m_TP = new DeviceTicket();

		// Inicializo el parser de documentos de ticket
		m_TTP = new TicketParser(m_TP, m_dlSystem); // para visualizar el ticket
		m_TTP2 = new TicketParser(m_App.getDeviceTicket(), m_dlSystem); // para imprimir el ticket

		initComponents();
		LOGGER.log(Level.INFO, "event=recent_sales_bag_init_components duration_ms={0}", elapsedMillis(started));
		initRecentTickets();
		LOGGER.log(Level.INFO, "event=recent_sales_bag_init_recent_table duration_ms={0}", elapsedMillis(started));

		m_TicketsBagTicketBag = new JTicketsBagTicketBag(this);
		LOGGER.log(Level.INFO, "event=recent_sales_bag_init_actions duration_ms={0}", elapsedMillis(started));

		// Este deviceticket solo tiene una impresora, la de pantalla
		m_jPanelTicket.add(m_TP.getDevicePrinter("1").getPrinterComponent(), BorderLayout.CENTER);
		LOGGER.log(Level.INFO, "event=recent_sales_bag_init_done duration_ms={0}", elapsedMillis(started));
	}

	public void activate() {
		long started = System.nanoTime();

		// precondicion es que no tenemos ticket activado ni ticket en el panel

		m_ticket = null;
		m_ticketCopy = null;

		printTicket();

		m_jTicketEditor.setText("");
		SwingUtilities.invokeLater(() -> {
			ticketSearch.focusSearch();
		});

		m_panelticketedit.setActiveTicket(null, null);

		loadRecentTickets();
		LOGGER.log(Level.INFO, "event=recent_sales_activate duration_ms={0}", elapsedMillis(started));

		m_jEdit.setVisible(m_App.getAppUserView().getUser().hasPermission("sales.EditTicket"));
		m_jRefund.setVisible(m_App.getAppUserView().getUser().hasPermission("sales.RefundTicket"));
		m_jPrint.setVisible(m_App.getAppUserView().getUser().hasPermission("sales.PrintTicket"));
		m_jGiftPrint.setVisible(m_App.getAppUserView().getUser().hasPermission("sales.PrintTicket"));

		// postcondicion es que tenemos ticket activado aqui y ticket en el panel
	}

	public boolean deactivate() {

		// precondicion es que tenemos ticket activado aqui y ticket en el panel
		ticketSearch.stop();
		m_ticket = null;
		m_ticketCopy = null;
		return true;
		// postcondicion es que no tenemos ticket activado ni ticket en el panel
	}

	@Override
	public com.openbravo.pos.forms.CashSession saveTicket(TicketInfo ticket, String location, String terminal)
			throws BasicException {
		return m_ticketCopy == null
				? super.saveTicket(ticket, location, terminal)
				: m_dlSales.replaceTicket(ticket, m_ticketCopy, location, terminal);
	}
	@Override
	public boolean preparePayment() {
		try {
			if (m_ticketCopy != null)
				m_dlSales.validateCurrentTicket(m_ticketCopy);
			if (m_ticketCopy != null && m_dlSales.hasLinkedReturns(m_ticketCopy.getId())) {
				javax.swing.JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.visit.linkededit"));
				return false;
			}
			TicketInfo active = m_panelticketedit.getActiveTicket();
			if (active != null && active.getOriginalTicket() != null) {
				TicketInfo priced = active.copyTicket();
				String excluded = m_ticketCopy == null ? null : m_ticketCopy.getId();
				new com.openbravo.pos.customers.CustomerVisit(m_App.getSession(), m_dlSales).priceLinkedReturn(priced,
						excluded);
				m_dlSales.validateLinkedReturn(priced, excluded);
				m_panelticketedit.applyReturnPricing(priced);
			}
			return true;
		} catch (BasicException exception) {
			new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.nosaveticket"), exception).show(this);
			return false;
		}
	}

	@Override
	public void afterPayment() {
		// Persistence has already replaced the receipt; only reset the editor.
		m_ticketCopy = null;
		deleteTicket();
	}

	public void deleteTicket() {
		if (m_ticketCopy != null) {
			try {
				m_dlSales.deleteTicket(m_ticketCopy, m_App.getInventoryLocation());
			} catch (BasicException exception) {
				new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.nosaveticket"), exception)
						.show(this);
				return;
			}
		}

		m_ticket = null;
		m_ticketCopy = null;
		resetToTicket();
	}

	public void canceleditionTicket() {

		m_ticketCopy = null;
		resetToTicket();
	}

	private void resetToTicket() {
		printTicket();
		m_jTicketEditor.setText("");
		m_panelticketedit.setActiveTicket(null, null);
		loadRecentTickets();
	}

	private void initRecentTickets() {
		m_jRecentTickets = new JTable(new RecentTicketsTableModel());
		m_jRecentTickets.setFocusable(true);
		m_jRecentTickets.setRequestFocusEnabled(true);
		m_jRecentTickets.setRowHeight(40);
		m_jRecentTickets.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		m_jRecentTickets.getTableHeader().setReorderingAllowed(false);
		m_jRecentTickets.getColumnModel().getColumn(0).setPreferredWidth(70);
		m_jRecentTickets.getColumnModel().getColumn(1).setPreferredWidth(140);
		m_jRecentTickets.getColumnModel().getColumn(2).setPreferredWidth(110);
		m_jRecentTickets.getColumnModel().getColumn(3).setPreferredWidth(160);
		m_jRecentTickets.getColumnModel().getColumn(4).setPreferredWidth(165);
		int[] alignments = {SwingConstants.CENTER, SwingConstants.CENTER, SwingConstants.RIGHT, SwingConstants.CENTER,
				SwingConstants.CENTER};
		for (int column = 0; column < alignments.length; column++) {
			m_jRecentTickets.getColumnModel().getColumn(column).setCellRenderer(alignedRenderer(alignments[column]));
			m_jRecentTickets.getColumnModel().getColumn(column).setHeaderRenderer(headerRenderer(alignments[column]));
		}
		m_jRecentTickets.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
			@Override
			public void valueChanged(ListSelectionEvent event) {
				if (!event.getValueIsAdjusting()) {
					int row = m_jRecentTickets.getSelectedRow();
					if (row >= 0) {
						FindTicketsInfo selected = ((RecentTicketsTableModel) m_jRecentTickets.getModel())
								.getTicketAt(row);
						readTicket(selected.getTicketId(), selected.getTicketType());
					}
				}
			}
		});

		JScrollPane scroll = new JScrollPane(m_jRecentTickets);
		scroll.setColumnHeaderView(m_jRecentTickets.getTableHeader());
		scroll.getVerticalScrollBar().setPreferredSize(new Dimension(35, 35));

		ticketListPanel = new JPanel(new BorderLayout());
		ticketListPanel.setBorder(BorderFactory.createTitledBorder(AppLocal.getIntString("label.recentsales")));
		ticketListPanel.add(scroll, BorderLayout.CENTER);
		ticketSearchStatus = new JLabel(" ");
		ticketSearchStatus.setName("ticketSearch.status");
		ticketListPanel.add(ticketSearchStatus, BorderLayout.SOUTH);
		ticketSearch = new TicketSearchPanel(this::loadRecentTickets, () -> {
			if (m_jRecentTickets.getRowCount() > 0) {
				if (m_jRecentTickets.getSelectedRow() < 0)
					m_jRecentTickets.setRowSelectionInterval(0, 0);
				m_jRecentTickets.requestFocusInWindow();
			}
		}, () -> {
			searchPending = true;
			updateReceiptActions();
		});
		m_jOptions.add(ticketSearch, BorderLayout.SOUTH);

		// Keep the ticket preview and keypad at their usable minimum widths and let
		// the sales table consume the remaining space on the left.
		Dimension ticketSize = new Dimension(
				com.openbravo.pos.printer.ticket.BasicTicketForScreen.getLineWidth(42) + 46, 0);
		m_jPanelTicket.setMinimumSize(ticketSize);
		m_jPanelTicket.setPreferredSize(ticketSize);

		JPanel content = new JPanel(new GridBagLayout());
		GridBagConstraints constraints = new GridBagConstraints();
		constraints.fill = GridBagConstraints.BOTH;
		constraints.weighty = 1.0;
		constraints.weightx = 1.0;
		content.add(ticketListPanel, constraints);

		constraints.gridx = 1;
		constraints.weightx = 0.0;
		content.add(m_jPanelTicket, constraints);

		constraints.gridx = 2;
		content.add(jPanel3, constraints);

		remove(m_jPanelTicket);
		remove(jPanel3);
		add(content, BorderLayout.CENTER);

	}

	private static DefaultTableCellRenderer alignedRenderer(int alignment) {
		DefaultTableCellRenderer renderer = new DefaultTableCellRenderer();
		renderer.setHorizontalAlignment(alignment);
		return renderer;
	}

	private static DefaultTableCellRenderer headerRenderer(int alignment) {
		DefaultTableCellRenderer renderer = new DefaultTableCellRenderer();
		renderer.setHorizontalAlignment(alignment);
		return renderer;
	}

	private void loadRecentTickets() {
		ticketSearch.stop();
		// CardLayout hides the list without removing it; late search callbacks
		// must never discard the original receipt used by replaceTicket.
		if (m_ticketCopy != null || m_panelticketedit.getActiveTicket() != null)
			return;
		searchPending = true;
		updateReceiptActions();
		long started = System.nanoTime();
		RecentTicketsTableModel model = (RecentTicketsTableModel) m_jRecentTickets.getModel();
		List<FindTicketsInfo> tickets = new ArrayList<FindTicketsInfo>();
		long queryStarted = System.nanoTime();
		String status = null;
		boolean recent = false;
		try {
			TicketSearchFilter filter = ticketSearch.value();
			recent = filter.recentOnly();
			if (recent) {
				int ticketType = filter.ticketType();
				Calendar calendar = Calendar.getInstance();
				calendar.set(Calendar.HOUR_OF_DAY, 0);
				calendar.set(Calendar.MINUTE, 0);
				calendar.set(Calendar.SECOND, 0);
				calendar.set(Calendar.MILLISECOND, 0);
				Date today = calendar.getTime();
				calendar.add(Calendar.DATE, 1);
				Date tomorrow = calendar.getTime();
				tickets = m_dlSales.getRecentTickets(ticketType, today, tomorrow);
				if (tickets.size() < RECENT_TICKETS) {
					tickets = m_dlSales.getRecentTickets(ticketType, RECENT_TICKETS);
				}
			} else {
				tickets = m_dlSales.searchTickets(filter);
			}
		} catch (BasicException e) {
			LOGGER.log(Level.WARNING, "event=inline_ticket_search_failed", e);
			tickets = new ArrayList<>();
			status = AppLocal.getIntString("ticketsearch.error");
		}
		long queryMillis = elapsedMillis(queryStarted);
		m_jRecentTickets.clearSelection();
		m_ticket = null;
		m_ticketCopy = null;
		printTicket();
		long tableStarted = System.nanoTime();
		model.setTickets(tickets);
		ticketListPanel.setBorder(BorderFactory
				.createTitledBorder(AppLocal.getIntString(recent ? "label.recentsales" : "ticketsearch.results")));
		ticketSearchStatus.setText(status != null
				? status
				: tickets.isEmpty()
						? AppLocal.getIntString("message.ticketfilter.empty")
						: AppLocal.getIntString(tickets.size() == 1 ? "ticketsearch.count.one" : "ticketsearch.count",
								tickets.size()));
		long tableMillis = elapsedMillis(tableStarted);
		long selectionMillis = 0;
		if (model.getRowCount() > 0) {
			// Make the normal correction flow immediately actionable.
			long selectionStarted = System.nanoTime();
			m_jRecentTickets.setRowSelectionInterval(0, 0);
			selectionMillis = elapsedMillis(selectionStarted);
		}
		searchPending = false;
		updateReceiptActions();
		LOGGER.log(Level.INFO,
				"event=recent_sales_loaded ticket_type={0} rows={1} query_ms={2} table_ms={3} selection_ms={4} total_ms={5}",
				new Object[]{ticketSearch.directTicketType(), model.getRowCount(), queryMillis, tableMillis,
						selectionMillis, elapsedMillis(started)});
	}

	private static class RecentTicketsTableModel extends AbstractTableModel {
		private final String[] columns = {"label.ticketid", "label.date", "label.totalcash", "ticketsearch.seller",
				"label.paymentmethod"};
		private List<FindTicketsInfo> tickets = new ArrayList<FindTicketsInfo>();
		private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM/yy - HH:mm");

		public void setTickets(List<FindTicketsInfo> tickets) {
			this.tickets = tickets;
			fireTableDataChanged();
		}

		public FindTicketsInfo getTicketAt(int row) {
			return tickets.get(row);
		}

		@Override
		public int getRowCount() {
			return tickets.size();
		}

		@Override
		public int getColumnCount() {
			return columns.length;
		}

		@Override
		public String getColumnName(int column) {
			return AppLocal.getIntString(columns[column]);
		}

		@Override
		public Object getValueAt(int row, int column) {
			FindTicketsInfo ticket = tickets.get(row);
			switch (column) {
				case 0 :
					return ticket.getTicketId();
				case 1 :
					return dateFormat.format(ticket.getDate());
				case 2 :
					return Formats.CURRENCY.formatValue(ticket.getTotal());
				case 3 :
					return Formats.STRING.formatValue(ticket.getName());
				case 4 :
					if (ticket.hasMultiplePayments()) {
						return AppLocal.getIntString("label.paymentmixed");
					}
					String payment = ticket.getPayment();
					if (payment == null) {
						return "";
					}
					if (com.openbravo.pos.payment.ExternalVoucher.PAYMENT.equals(payment)) {
						return com.openbravo.pos.payment.ExternalVoucher.name(ticket.getPaymentLabel());
					}
					if ("cashrefund".equals(payment)) {
						payment = "cash";
					} else if ("magcardrefund".equals(payment)) {
						payment = "magcard";
					}
					return AppLocal.getIntString("transpayment." + payment);
				default :
					return "";
			}
		}
	}

	protected JComponent getBagComponent() {
		return m_TicketsBagTicketBag;
	}

	protected JComponent getNullComponent() {
		return this;
	}

	private void readTicket(int iTicketid, int iTickettype) {
		if (m_ticketCopy != null || m_panelticketedit.getActiveTicket() != null)
			return;
		long started = System.nanoTime();
		long loadStarted = System.nanoTime();
		boolean found = false;
		m_ticket = null;
		m_ticketCopy = null;

		try {
			int ticketId = iTicketid;
			if (ticketId == -1) {
				ticketId = Integer.parseInt(m_jTicketEditor.getText().trim());
			}
			TicketInfo ticket = m_dlSales.loadTicket(iTickettype, ticketId);

			if (ticket == null) {
				MessageInf msg = new MessageInf(MessageInf.SGN_WARNING,
						AppLocal.getIntString("message.notexiststicket"));
				msg.show(this);
			} else {
				found = true;
				m_ticket = ticket;
				m_ticketCopy = null; // se asigna al pulsar el boton de editar o devolver
				printTicket();
			}

		} catch (BasicException e) {
			MessageInf msg = new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("message.cannotloadticket"),
					e);
			msg.show(this);
		} catch (NumberFormatException e) {
			MessageInf msg = new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("message.notexiststicket"));
			msg.show(this);
		}
		long loadMillis = elapsedMillis(loadStarted);

		m_jTicketEditor.setText("");
		if (!found)
			printTicket();
		LOGGER.log(Level.INFO,
				"event=recent_sale_selected ticket_id={0} ticket_type={1} found={2} load_ms={3} total_ms={4}",
				new Object[]{iTicketid, iTickettype, found, loadMillis, elapsedMillis(started)});
	}

	@Override
	public void scanReceipt(String barcode) {
		if (!ReceiptBarcode.isReceiptBarcode(barcode)) {
			return;
		}
		try {
			readTicket(ReceiptBarcode.ticketId(barcode), ReceiptBarcode.type(barcode));
		} catch (NumberFormatException e) {
			MessageInf msg = new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("message.notexiststicket"));
			msg.show(this);
		}
	}

	private boolean receiptActionsReady() {
		return !searchPending && m_ticket != null && m_ticketCopy == null
				&& m_panelticketedit.getActiveTicket() == null;
	}

	private void updateReceiptActions() {
		boolean ready = receiptActionsReady();
		// Cash-state validation is performed when editing starts, after the
		// supervisor authorization can explain why the operation is rejected.
		m_jEdit.setEnabled(ready && (m_ticket.getTicketType() == TicketInfo.RECEIPT_NORMAL
				|| m_ticket.getTicketType() == TicketInfo.RECEIPT_REFUND));
		m_jRefund.setEnabled(ready && m_ticket.getTicketType() == TicketInfo.RECEIPT_NORMAL);
		m_jPrint.setEnabled(ready);
		m_jGiftPrint.setEnabled(ready);
	}

	private void printTicket() {
		long started = System.nanoTime();
		updateReceiptActions();

		// Este deviceticket solo tiene una impresora, la de pantalla
		m_TP.getDevicePrinter("1").reset();

		if (m_ticket == null) {
			m_jTicketId.setText(null);
		} else {
			m_jTicketId.setText(m_ticket.getName());

			try {
				LoyaltyStamps.applyToTicket(m_ticket, m_App.getProperties().getProperty(LoyaltyStamps.ENABLED_KEY),
						m_App.getProperties().getProperty(LoyaltyStamps.NAME_KEY),
						m_App.getProperties().getProperty(LoyaltyStamps.ELIGIBLE_SPEND_PER_STAMP_KEY),
						m_App.getProperties().getProperty(LoyaltyStamps.REDEMPTION_VALUE_KEY));
				ScriptEngine script = ScriptFactory.getScriptEngine(ScriptFactory.VELOCITY);
				script.put("ticket", m_ticket);
				m_TTP.printTicket(script.eval(m_dlSystem.getResourceAsXML("Printer.TicketPreview")).toString());
			} catch (ScriptException e) {
				MessageInf msg = new MessageInf(MessageInf.SGN_WARNING,
						AppLocal.getIntString("message.cannotprintticket"), e);
				msg.show(this);
			} catch (TicketPrinterException eTP) {
				MessageInf msg = new MessageInf(MessageInf.SGN_WARNING,
						AppLocal.getIntString("message.cannotprintticket"), eTP);
				msg.show(this);
			}
		}
		LOGGER.log(Level.INFO, "event=recent_sale_preview ticket_id={0} has_ticket={1} duration_ms={2}", new Object[]{
				m_ticket == null ? null : m_ticket.getTicketId(), m_ticket != null, elapsedMillis(started)});
	}

	private static long elapsedMillis(long started) {
		return (System.nanoTime() - started) / 1_000_000L;
	}

	/**
	 * This method is called from within the constructor to initialize the form.
	 * WARNING: Do NOT modify this code. The content of this method is always
	 * regenerated by the Form Editor.
	 */
	// <editor-fold defaultstate="collapsed" desc="Generated
	// Code">//GEN-BEGIN:initComponents
	private void initComponents() {
		java.awt.GridBagConstraints gridBagConstraints;

		m_jOptions = new javax.swing.JPanel();
		m_jButtons = new javax.swing.JPanel();
		m_jTicketId = new javax.swing.JLabel();
		m_jEdit = new javax.swing.JButton();
		m_jRefund = new javax.swing.JButton();
		m_jPrint = new javax.swing.JButton();
		m_jGiftPrint = new javax.swing.JButton();
		jPanel2 = new javax.swing.JPanel();
		m_jPanelTicket = new javax.swing.JPanel();
		jPanel3 = new javax.swing.JPanel();
		jPanel4 = new javax.swing.JPanel();
		m_jNumberKeys = new com.openbravo.beans.JNumberKeys();
		jPanel5 = new javax.swing.JPanel();
		jButton1 = new javax.swing.JButton();
		m_jTicketEditor = new javax.swing.JTextField();
		m_jTicketEditor.addActionListener(new java.awt.event.ActionListener() {
			@Override
			public void actionPerformed(java.awt.event.ActionEvent event) {
				readTicket(-1, ticketSearch.directTicketType());
			}
		});

		setLayout(new java.awt.BorderLayout());

		m_jOptions.setLayout(new java.awt.BorderLayout());

		m_jButtons.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));

		m_jTicketId.setBackground(com.openbravo.pos.theme.RetailPOSColors.surface100());
		m_jTicketId.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
		m_jTicketId.setBorder(javax.swing.BorderFactory.createCompoundBorder(
				javax.swing.BorderFactory
						.createLineBorder(javax.swing.UIManager.getDefaults().getColor("Button.darkShadow")),
				javax.swing.BorderFactory.createEmptyBorder(1, 4, 1, 4)));
		m_jTicketId.setOpaque(true);
		m_jTicketId.setPreferredSize(new java.awt.Dimension(160, 25));
		m_jTicketId.setRequestFocusEnabled(false);
		m_jButtons.add(m_jTicketId);

		m_jEdit.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/edit.png"))); // NOI18N
		m_jEdit.setText(AppLocal.getIntString("button.edit")); // NOI18N
		m_jEdit.setFocusPainted(false);
		m_jEdit.setFocusable(false);
		m_jEdit.setMargin(new java.awt.Insets(8, 14, 8, 14));
		m_jEdit.setRequestFocusEnabled(false);
		m_jEdit.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jEditActionPerformed(evt);
			}
		});
		m_jButtons.add(m_jEdit);

		m_jRefund.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/inbox.png"))); // NOI18N
		m_jRefund.setText(AppLocal.getIntString("button.refund")); // NOI18N
		m_jRefund.setFocusPainted(false);
		m_jRefund.setFocusable(false);
		m_jRefund.setMargin(new java.awt.Insets(8, 14, 8, 14));
		m_jRefund.setRequestFocusEnabled(false);
		m_jRefund.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jRefundActionPerformed(evt);
			}
		});
		m_jButtons.add(m_jRefund);

		m_jPrint.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/yast_printer.png"))); // NOI18N
		m_jPrint.setText(AppLocal.getIntString("button.print")); // NOI18N
		m_jPrint.setFocusPainted(false);
		m_jPrint.setFocusable(false);
		m_jPrint.setMargin(new java.awt.Insets(8, 14, 8, 14));
		m_jPrint.setRequestFocusEnabled(false);
		m_jPrint.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jPrintActionPerformed(evt);
			}
		});
		m_jButtons.add(m_jPrint);

		m_jGiftPrint
				.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/yast_printer.png"))); // NOI18N
		m_jGiftPrint.setText(AppLocal.getIntString("button.giftreceipt")); // NOI18N
		m_jGiftPrint.setFocusPainted(false);
		m_jGiftPrint.setFocusable(false);
		m_jGiftPrint.setMargin(new java.awt.Insets(8, 14, 8, 14));
		m_jGiftPrint.setRequestFocusEnabled(false);
		m_jGiftPrint.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				m_jGiftPrintActionPerformed(evt);
			}
		});
		m_jButtons.add(m_jGiftPrint);

		m_jOptions.add(m_jButtons, java.awt.BorderLayout.WEST);

		jPanel2.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
		m_jOptions.add(jPanel2, java.awt.BorderLayout.CENTER);

		add(m_jOptions, java.awt.BorderLayout.NORTH);

		m_jPanelTicket.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5));
		m_jPanelTicket.setLayout(new java.awt.BorderLayout());
		add(m_jPanelTicket, java.awt.BorderLayout.CENTER);

		jPanel3.setLayout(new java.awt.BorderLayout());

		jPanel4.setLayout(new javax.swing.BoxLayout(jPanel4, javax.swing.BoxLayout.Y_AXIS));

		m_jNumberKeys.setNumbersOnly(false);
		m_jNumberKeys.setDotVisible(false);
		m_jNumberKeys.addJNumberEventListener(new JNumberEventListener() {
			@Override
			public void keyPerformed(JNumberEvent event) {
				if (event.getKey() == '=') {
					readTicket(-1, ticketSearch.directTicketType());
				} else if (event.getKey() == '\u007f') {
					m_jTicketEditor.setText("");
				} else if (event.getKey() >= '0' && event.getKey() <= '9') {
					m_jTicketEditor.setText(m_jTicketEditor.getText() + event.getKey());
				}
			}
		});
		jPanel4.add(m_jNumberKeys);

		jPanel5.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5));
		jPanel5.setLayout(new java.awt.GridBagLayout());

		jButton1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/com/openbravo/images/button_ok.png"))); // NOI18N
		jButton1.setFocusPainted(false);
		jButton1.setFocusable(false);
		jButton1.setMargin(new java.awt.Insets(8, 14, 8, 14));
		jButton1.setRequestFocusEnabled(false);
		jButton1.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				jButton1ActionPerformed(evt);
			}
		});
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 1;
		gridBagConstraints.gridy = 0;
		gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
		gridBagConstraints.weightx = 1.0;
		gridBagConstraints.weighty = 1.0;
		gridBagConstraints.insets = new java.awt.Insets(0, 5, 0, 0);
		jPanel5.add(jButton1, gridBagConstraints);
		gridBagConstraints = new java.awt.GridBagConstraints();
		gridBagConstraints.gridx = 0;
		gridBagConstraints.gridy = 0;
		jPanel5.add(m_jTicketEditor, gridBagConstraints);

		jPanel4.add(jPanel5);

		jPanel3.add(jPanel4, java.awt.BorderLayout.NORTH);

		add(jPanel3, java.awt.BorderLayout.EAST);
	}// </editor-fold>//GEN-END:initComponents

	private void m_jEditActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jEditActionPerformed
		if (!receiptActionsReady())
			return;
		ticketSearch.stop();
		try {
			if (m_ticket == null)
				return;
			m_dlSales.validateCurrentTicket(m_ticket);
			if (m_dlSales.hasLinkedReturns(m_ticket.getId())) {
				javax.swing.JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.visit.linkededit"));
				return;
			}
		} catch (BasicException exception) {
			new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.nosaveticket"), exception).show(this);
			return;
		}
		if (!SupervisorAuthorization.authorize(this, m_App, AppLocal.getIntString("message.authorizedticketedit"))) {
			return;
		}
		try {
			if (!m_dlSales.isCashActive(m_ticket.getActiveCash())) {
				return;
			}
		} catch (BasicException e) {
			return;
		}

		m_ticketCopy = m_ticket;
		m_TicketsBagTicketBag.showEdit();
		m_panelticketedit.showCatalog();
		m_panelticketedit.setActiveTicket(m_ticket.copyTicket(), null);
		updateReceiptActions();

	}// GEN-LAST:event_m_jEditActionPerformed

	private void m_jPrintActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jPrintActionPerformed

		if (receiptActionsReady()) {
			try {
				LoyaltyStamps.applyToTicket(m_ticket, m_App.getProperties().getProperty(LoyaltyStamps.ENABLED_KEY),
						m_App.getProperties().getProperty(LoyaltyStamps.NAME_KEY),
						m_App.getProperties().getProperty(LoyaltyStamps.ELIGIBLE_SPEND_PER_STAMP_KEY),
						m_App.getProperties().getProperty(LoyaltyStamps.REDEMPTION_VALUE_KEY));
				ScriptEngine script = ScriptFactory.getScriptEngine(ScriptFactory.VELOCITY);
				script.put("ticket", m_ticket);
				m_TTP2.printTicket(script.eval(m_dlSystem.getResourceAsXML("Printer.TicketPreview")).toString());
			} catch (ScriptException e) {
				JMessageDialog.showMessage(this,
						new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.cannotprint"), e));
			} catch (TicketPrinterException e) {
				JMessageDialog.showMessage(this,
						new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.cannotprint"), e));
			}
		}

	}// GEN-LAST:event_m_jPrintActionPerformed

	private void m_jGiftPrintActionPerformed(java.awt.event.ActionEvent evt) {
		if (receiptActionsReady()) {
			printGiftReceipt();
		}
	}

	private void printGiftReceipt() {
		JPanel linesPanel = new JPanel(new GridBagLayout());
		List<JCheckBox> lineSelections = new ArrayList<JCheckBox>();
		List<Integer> selectedLineIndexes = new ArrayList<Integer>();
		GridBagConstraints headerConstraints = new GridBagConstraints();
		headerConstraints.gridy = 0;
		headerConstraints.insets = new Insets(0, 8, 8, 8);
		headerConstraints.anchor = GridBagConstraints.WEST;
		headerConstraints.gridx = 1;
		headerConstraints.weightx = 1.0;
		headerConstraints.fill = GridBagConstraints.HORIZONTAL;
		linesPanel.add(new JLabel(AppLocal.getIntString("label.giftreceipt.product")), headerConstraints);
		headerConstraints.gridx = 2;
		headerConstraints.weightx = 0.0;
		headerConstraints.fill = GridBagConstraints.NONE;
		headerConstraints.anchor = GridBagConstraints.EAST;
		linesPanel.add(new JLabel(AppLocal.getIntString("label.ticketline.price")), headerConstraints);

		for (int i = 0; i < m_ticket.getLinesCount(); i++) {
			TicketLineInfo line = m_ticket.getLine(i);
			if (LoyaltyStamps.isRedemption(line)) {
				continue;
			}
			String fullLabel = (i + 1) + ". " + line.getProductName() + " (" + line.printMultiply() + ")";
			JCheckBox selection = new JCheckBox("", true);
			selection.setMargin(new Insets(8, 8, 8, 8));
			selection.setToolTipText(fullLabel);
			selection.getAccessibleContext().setAccessibleName(fullLabel);
			lineSelections.add(selection);
			selectedLineIndexes.add(i);

			GridBagConstraints rowConstraints = new GridBagConstraints();
			rowConstraints.gridy = lineSelections.size();
			rowConstraints.insets = new Insets(2, 8, 2, 8);
			rowConstraints.anchor = GridBagConstraints.WEST;
			linesPanel.add(selection, rowConstraints);

			JLabel product = new JLabel(truncateGiftReceiptLabel(fullLabel));
			product.setToolTipText(fullLabel);
			// Keep the price column within the dialog viewport at large display scales.
			Dimension productSize = product.getPreferredSize();
			product.setPreferredSize(new Dimension(GIFT_RECEIPT_PRODUCT_WIDTH, productSize.height));
			rowConstraints.gridx = 1;
			rowConstraints.weightx = 1.0;
			rowConstraints.fill = GridBagConstraints.HORIZONTAL;
			linesPanel.add(product, rowConstraints);

			JLabel price = new JLabel(line.printPriceTax());
			rowConstraints.gridx = 2;
			rowConstraints.weightx = 0.0;
			rowConstraints.fill = GridBagConstraints.NONE;
			rowConstraints.anchor = GridBagConstraints.EAST;
			linesPanel.add(price, rowConstraints);
		}

		JLabel instruction = new JLabel(AppLocal.getIntString("message.giftreceiptselectlines"));
		instruction.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.add(instruction, BorderLayout.NORTH);
		JScrollPane scroll = new JScrollPane(linesPanel);
		scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		int lineHeight = lineSelections.isEmpty() ? 48 : lineSelections.get(0).getPreferredSize().height;
		int visibleLines = Math.min(10, Math.max(5, lineSelections.size()));
		scroll.setPreferredSize(
				new Dimension(GIFT_RECEIPT_DIALOG_WIDTH, Math.max(300, lineHeight * visibleLines + 20)));
		content.add(scroll, BorderLayout.CENTER);

		if (!confirmGiftReceipt(this, content)) {
			return;
		}

		Set<Integer> selectedLines = new HashSet<Integer>();
		for (int i = 0; i < lineSelections.size(); i++) {
			if (lineSelections.get(i).isSelected()) {
				selectedLines.add(selectedLineIndexes.get(i));
			}
		}
		if (selectedLines.isEmpty()) {
			JMessageDialog.showMessage(this, new MessageInf(MessageInf.SGN_NOTICE,
					AppLocal.getIntString("message.giftreceiptselectatleastone")));
			return;
		}

		TicketInfo giftTicket = giftReceiptTicket(m_ticket, selectedLines);
		String sresource = m_dlSystem.getResourceAsXML("Printer.TicketGift");
		if (sresource == null) {
			JMessageDialog.showMessage(this,
					new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.cannotprintticket")));
			return;
		}
		try {
			ScriptEngine script = ScriptFactory.getScriptEngine(ScriptFactory.VELOCITY);
			script.put("ticket", giftTicket);
			m_TTP2.printTicket(script.eval(sresource).toString());
		} catch (ScriptException e) {
			JMessageDialog.showMessage(this,
					new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.cannotprint"), e));
		} catch (TicketPrinterException e) {
			JMessageDialog.showMessage(this,
					new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.cannotprint"), e));
		}
	}

	static boolean confirmGiftReceipt(Component parent, JComponent content) {
		String[] options = {AppLocal.getIntString("button.cancelselection"), AppLocal.getIntString("button.print")};
		return JConfirmationDialog.showOptions(parent, content, AppLocal.getIntString("button.giftreceipt"),
				JOptionPane.PLAIN_MESSAGE, options, 1, false) == 1;
	}

	static String truncateGiftReceiptLabel(String label) {
		final int maxLength = 72;
		return label.length() <= maxLength ? label : label.substring(0, maxLength - 3) + "...";
	}

	static TicketInfo giftReceiptTicket(TicketInfo ticket, Set<Integer> selectedLines) {
		TicketInfo giftTicket = ticket.copyTicket();
		for (int i = giftTicket.getLinesCount() - 1; i >= 0; i--) {
			if (LoyaltyStamps.isRedemption(giftTicket.getLine(i)) || !selectedLines.contains(i)) {
				giftTicket.removeLine(i);
			}
		}
		return giftTicket;
	}

	private void m_jRefundActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_m_jRefundActionPerformed
		if (!receiptActionsReady() || m_ticket.getTicketType() != TicketInfo.RECEIPT_NORMAL)
			return;
		ticketSearch.stop();
		if (!SupervisorAuthorization.authorize(this, m_App, AppLocal.getIntString("message.authorizedrefund"))) {
			return;
		}

		java.util.List aRefundLines = new ArrayList();

		try {
			double[] remaining = new com.openbravo.pos.customers.CustomerVisit(m_App.getSession(), m_dlSales)
					.remaining(m_ticket);
			for (int i = 0; i < m_ticket.getLinesCount(); i++) {
				if (remaining[i] <= 0 || m_ticket.getLine(i).isGiftVoucher()
						|| com.openbravo.pos.customers.CustomerVisit.isReturnAdjustment(m_ticket.getLine(i)))
					continue;
				TicketLineInfo newline = new TicketLineInfo(m_ticket.getLine(i));
				newline.setMultiply(remaining[i]);
				newline.setProperty("refund.originalLine", Integer.toString(i));
				aRefundLines.add(newline);
			}
			TicketInfo offered = new TicketInfo();
			offered.setOriginalTicket(m_ticket.getId());
			offered.setCustomer(m_ticket.getCustomer());
			for (Object value : aRefundLines) {
				TicketLineInfo line = (TicketLineInfo) value;
				line.setMultiply(-line.getMultiply());
				offered.addLine(line);
			}
			new com.openbravo.pos.customers.CustomerVisit(m_App.getSession(), m_dlSales).priceLinkedReturn(offered,
					null);
			aRefundLines.clear();
			for (TicketLineInfo line : offered.getLines()) {
				line.setMultiply(-line.getMultiply());
				aRefundLines.add(line);
			}
		} catch (BasicException exception) {
			new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("customer.visit.changed"), exception)
					.show(this);
			return;
		}
		if (aRefundLines.stream().noneMatch(
				value -> !((TicketLineInfo) value).isProductCom() && ((TicketLineInfo) value).getPrice() >= 0)) {
			javax.swing.JOptionPane.showMessageDialog(this, AppLocal.getIntString("message.refundnone"));
			return;
		}

		m_ticketCopy = null;
		m_TicketsBagTicketBag.showRefund();

		TicketInfo refundticket = new TicketInfo();
		refundticket.setTicketType(TicketInfo.RECEIPT_REFUND);
		refundticket.setOriginalTicket(m_ticket.getId());
		refundticket.setCustomer(m_ticket.getCustomer());
		refundticket.setProperty("refund.originalAccount", Boolean
				.toString(m_ticket.getPayments().stream().anyMatch(payment -> "debt".equals(payment.getName()))));
		refundticket.setPayments(m_ticket.getPayments());
		m_panelticketedit.setActiveTicket(refundticket, null);
		m_panelticketedit.showRefundLines(aRefundLines);
		updateReceiptActions();

	}// GEN-LAST:event_m_jRefundActionPerformed

	private void jButton1ActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_jButton1ActionPerformed

		readTicket(-1, ticketSearch.directTicketType());

	}// GEN-LAST:event_jButton1ActionPerformed

	// Variables declaration - do not modify//GEN-BEGIN:variables
	private javax.swing.JButton jButton1;
	private javax.swing.JPanel jPanel2;
	private javax.swing.JPanel jPanel3;
	private javax.swing.JPanel jPanel4;
	private javax.swing.JPanel jPanel5;
	private javax.swing.JPanel m_jButtons;
	private javax.swing.JButton m_jEdit;
	private com.openbravo.beans.JNumberKeys m_jNumberKeys;
	private javax.swing.JPanel m_jOptions;
	private javax.swing.JPanel m_jPanelTicket;
	private javax.swing.JButton m_jPrint;
	private javax.swing.JButton m_jGiftPrint;
	private javax.swing.JButton m_jRefund;
	private javax.swing.JTextField m_jTicketEditor;
	private javax.swing.JLabel m_jTicketId;
	// End of variables declaration//GEN-END:variables

}
