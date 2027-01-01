package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.pos.forms.DataLogicSystem;
import com.openbravo.pos.printer.TicketParser;
import com.openbravo.pos.printer.TicketPrinterException;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.text.SimpleDateFormat;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;

/** Customer account ledger and in-screen collect/return flow. */
public final class CustomerAccountPanel extends JPanel {
	private final AppView app;
	private final CustomerInfoExt customer;
	private final Runnable updated;
	private final JPanel content = new JPanel(new BorderLayout(8, 8));
	private final JLabel state = new JLabel(" ");
	private final JLabel balance = new JLabel();
	private final JLabel limit = new JLabel();
	private final JLabel mismatch = new JLabel();
	private CustomerAccount account;
	private java.util.function.Consumer<CustomerVisitPanel> visitHost;
	private CustomerVisitPanel visitPanel;
	private java.util.function.BooleanSupplier actionGuard = () -> true;

	public CustomerAccountPanel(AppView app, CustomerInfoExt customer, Runnable updated) {
		this.app = app;
		this.customer = customer;
		this.updated = updated;
		setLayout(new BorderLayout());
		add(content, BorderLayout.CENTER);
		showAccount();
	}

	public void setVisitHost(java.util.function.Consumer<CustomerVisitPanel> host) {
		visitHost = host;
	}
	public void setActionGuard(java.util.function.BooleanSupplier guard) {
		actionGuard = guard;
	}
	public void setStatus(String message) {
		state.setText(message == null ? " " : "<html>" + message + "</html>");
	}

	private void showAccount() {
		CustomerAccount loaded;
		try {
			loaded = CustomerAccount.load(app.getSession(), customer);
		} catch (BasicException exception) {
			loaded = null;
		}
		showAccount(loaded);
	}

	private void showAccount(CustomerAccount loaded) {
		account = loaded;
		content.removeAll();
		JPanel summary = new JPanel(new GridLayout(0, 1, 6, 6));
		summary.setBorder(BorderFactory.createEmptyBorder(12, 12, 4, 12));
		if (account != null) {
			customer.setCurdebt(account.storedBalance().signum() == 0 ? null : account.storedBalance().doubleValue());
			customer.setCurdate(account.debtDate());
			customer.setMaxdebt(account.debtLimit());
			balance.setText(AppLocal.getIntString("customer.debt") + ": "
					+ CustomerAccountPrint.amount(account.storedBalance()));
			limit.setText(AppLocal.getIntString("customer.account.limit") + ": "
					+ CustomerAccountPrint.amount(CustomerAccount.money(account.debtLimit())));
			mismatch.setText(account.matches()
					? " "
					: AppLocal.getIntString("customer.account.mismatch") + " "
							+ CustomerAccountPrint.amount(account.balance()));
		} else {
			balance.setText(AppLocal.getIntString("customer.account.loaderror"));
			limit.setText(" ");
			mismatch.setText(" ");
		}
		summary.add(new JLabel(customer.getName()));
		summary.add(balance);
		summary.add(limit);
		summary.add(mismatch);
		content.add(summary, BorderLayout.NORTH);

		DefaultTableModel rows = new DefaultTableModel(new Object[]{AppLocal.getIntString("customer.account.date"),
				AppLocal.getIntString("customer.account.movement"), AppLocal.getIntString("customer.account.receipt"),
				AppLocal.getIntString("customer.account.amount"), AppLocal.getIntString("customer.account.balance"),
				AppLocal.getIntString("customer.account.status")}, 0) {
			@Override
			public boolean isCellEditable(int row, int column) {
				return false;
			}
		};
		if (account != null)
			for (CustomerAccount.Movement item : account.movements())
				rows.addRow(new Object[]{new SimpleDateFormat("dd/MM/yyyy").format(item.date()),
						CustomerAccountPrint.movement(item), CustomerAccountPrint.reference(item),
						CustomerAccountPrint.amount(item.amount()), CustomerAccountPrint.amount(item.balance()),
						CustomerAccountPrint.status(item)});
		JTable table = new JTable(rows);
		table.setRowHeight(Math.max(com.formdev.flatlaf.util.UIScale.scale(48), table.getRowHeight()));
		table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
		int[] widths = {110, 115, 107, 100, 100, 150};
		for (int column = 0; column < widths.length; column++) {
			TableColumn tableColumn = table.getColumnModel().getColumn(column);
			int alignment = column >= 2 ? SwingConstants.RIGHT : SwingConstants.LEFT;
			tableColumn.setPreferredWidth(com.formdev.flatlaf.util.UIScale.scale(widths[column]));
			tableColumn.setCellRenderer(new LedgerCellRenderer(alignment));
			tableColumn.setHeaderRenderer(new LedgerCellRenderer(alignment));
		}
		content.add(new JScrollPane(table), BorderLayout.CENTER);

		JButton collect = new JButton(AppLocal.getIntString("customer.visit.action"));
		JButton print = new JButton(AppLocal.getIntString("customer.account.statement"));
		for (JButton action : new JButton[]{collect, print}) {
			java.awt.Dimension preferred = action.getPreferredSize();
			action.setPreferredSize(new java.awt.Dimension(preferred.width,
					Math.max(preferred.height, com.formdev.flatlaf.util.UIScale.scale(48))));
		}
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
		actions.add(collect);
		actions.add(print);
		actions.add(state);
		content.add(actions, BorderLayout.SOUTH);
		collect.setEnabled(
				account != null && account.storedBalance().signum() > 0 && CustomerVisitPanel.hasTicketAuthority(app));
		print.setEnabled(account != null);
		collect.addActionListener(event -> showVisit());
		print.addActionListener(event -> printStatement());
		revalidate();
		repaint();
	}

	private static final class LedgerCellRenderer extends DefaultTableCellRenderer {
		private LedgerCellRenderer(int alignment) {
			setHorizontalAlignment(alignment);
			setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
		}

		@Override
		public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused,
				int row, int column) {
			Component component = super.getTableCellRendererComponent(table, value, selected, focused, row, column);
			setHorizontalAlignment(column >= 2 ? SwingConstants.RIGHT : SwingConstants.LEFT);
			return component;
		}
	}

	private void showVisit() {
		if (!actionGuard.getAsBoolean())
			return;
		try {
			var pending = CustomerAccount.load(app.getSession(), customer).movements().stream()
					.filter(m -> m.type() == com.openbravo.pos.ticket.TicketInfo.RECEIPT_NORMAL && m.pending() != null
							&& m.pending().signum() > 0)
					.toList();
			if (pending.size() == 1) {
				showVisit(pending.get(0).ticketId());
			} else if (pending.isEmpty()) {
				showAccount();
				setStatus(AppLocal.getIntString("customer.visit.noPendingTickets"));
			} else {
				content.removeAll();
				content.add(new CustomerAccountTicketPicker(pending, this::showAccount, this::showVisit),
						BorderLayout.CENTER);
				content.revalidate();
				content.repaint();
			}
		} catch (BasicException exception) {
			state.setText(AppLocal.getIntString("customer.account.loaderror"));
		}
	}

	private void showVisit(String ticketId) {
		if (!actionGuard.getAsBoolean())
			return;
		try {
			visitPanel = new CustomerVisitPanel(app, customer, ticketId, () -> {
				showAccount();
				if (visitPanel.getResult() != null)
					setStatus(visitPanel.getCompletionMessage());
			}, updated);
			CustomerVisitPanel panel = visitPanel;
			if (visitHost != null)
				visitHost.accept(panel);
			else {
				content.removeAll();
				content.add(panel, BorderLayout.CENTER);
				content.revalidate();
				content.repaint();
			}
		} catch (BasicException exception) {
			state.setText(AppLocal.getIntString("customer.account.loaderror"));
		}
	}

	private void printStatement() {
		if (account == null || !actionGuard.getAsBoolean())
			return;
		try {
			CustomerAccount refreshed = CustomerAccount.load(app.getSession(), customer);
			showAccount(refreshed);
			TicketParser printer = new TicketParser(app.getDeviceTicket(), app.getBean(DataLogicSystem.class));
			printer.printTicket(CustomerAccountPrint.document(customer, account, null));
			state.setText(" ");
		} catch (BasicException exception) {
			state.setText(AppLocal.getIntString("customer.account.loaderror"));
		} catch (TicketPrinterException | com.openbravo.pos.forms.BeanFactoryException exception) {
			state.setText(AppLocal.getIntString("customer.account.printerror"));
		}
	}
}
