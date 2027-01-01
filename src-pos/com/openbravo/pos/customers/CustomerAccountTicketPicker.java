package com.openbravo.pos.customers;

import com.openbravo.pos.forms.AppLocal;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Explicit single-sale choice; selecting a row never saves a financial
 * operation.
 */
public final class CustomerAccountTicketPicker extends JPanel {
	public CustomerAccountTicketPicker(List<CustomerAccount.Movement> pending, Runnable back,
			Consumer<String> selected) {
		super(new BorderLayout(8, 8));
		setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
		add(new JLabel(AppLocal.getIntString("customer.visit.selectTicket")), BorderLayout.NORTH);
		var model = new DefaultTableModel(new Object[]{AppLocal.getIntString("customer.account.receipt"),
				AppLocal.getIntString("customer.account.date"), AppLocal.getIntString("customer.visit.pendingAmount")},
				0) {
			@Override
			public boolean isCellEditable(int row, int column) {
				return false;
			}
		};
		for (var sale : pending)
			model.addRow(new Object[]{"#" + sale.number(), new SimpleDateFormat("dd/MM/yyyy").format(sale.date()),
					CustomerAccountPrint.amount(sale.pending())});
		JTable tickets = new JTable(model);
		tickets.setName("accountTicketSelection");
		tickets.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		tickets.setRowHeight(Math.max(tickets.getRowHeight(), com.formdev.flatlaf.util.UIScale.scale(48)));
		tickets.getAccessibleContext().setAccessibleName(AppLocal.getIntString("customer.visit.selectTicket"));
		var scroll = new JScrollPane(tickets);
		scroll.setColumnHeaderView(tickets.getTableHeader());
		add(scroll, BorderLayout.CENTER);
		JButton cancel = new JButton(AppLocal.getIntString("customer.visit.back"));
		JButton next = new JButton(AppLocal.getIntString("customer.visit.action"));
		next.setEnabled(false);
		cancel.addActionListener(event -> back.run());
		next.addActionListener(event -> {
			int row = tickets.getSelectedRow();
			if (row >= 0)
				selected.accept(pending.get(tickets.convertRowIndexToModel(row)).ticketId());
		});
		tickets.getSelectionModel().addListSelectionListener(event -> next.setEnabled(tickets.getSelectedRow() >= 0));
		tickets.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "openSelectedAccountTicket");
		tickets.getActionMap().put("openSelectedAccountTicket", new AbstractAction() {
			public void actionPerformed(ActionEvent event) {
				if (next.isEnabled())
					next.doClick();
			}
		});
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
		for (JButton button : new JButton[]{cancel, next}) {
			Dimension size = button.getPreferredSize();
			button.setPreferredSize(
					new Dimension(size.width, Math.max(size.height, com.formdev.flatlaf.util.UIScale.scale(48))));
			actions.add(button);
		}
		add(actions, BorderLayout.SOUTH);
		SwingUtilities.invokeLater(tickets::requestFocusInWindow);
	}
}
