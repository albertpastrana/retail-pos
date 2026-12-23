package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.pos.forms.SupervisorAuthorization;
import com.openbravo.pos.payment.JPaymentSelect;
import com.openbravo.pos.payment.JPaymentSelectCustomer;
import com.openbravo.pos.payment.PaymentInfo;
import com.openbravo.pos.payment.PaymentInfoTicket;
import com.openbravo.pos.ticket.TicketInfo;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridLayout;
import java.awt.Window;
import java.util.Date;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JScrollPane;
import javax.swing.table.DefaultTableModel;
import com.openbravo.format.Formats;
import com.openbravo.pos.forms.DataLogicSystem;
import com.openbravo.pos.printer.TicketParser;
import com.openbravo.pos.printer.TicketPrinterException;

public class CustomerSheet extends JDialog {

	public static final int CLOSED = 0;
	public static final int CHANGE = 1;
	public static final int REMOVE = 2;

	private int result = CLOSED;
	private final AppView app;
	private final DataLogicSales dlSales;
	private final CustomerInfoExt customer;
	private final JLabel debt = new JLabel();
	private final JLabel accountBalance = new JLabel();
	private final JLabel debtLimit = new JLabel();
	private final JLabel mismatch = new JLabel();
	private final JButton pay = new JButton(AppLocal.getIntString("customer.paydebt"));
	private final JButton print = new JButton(AppLocal.getIntString("customer.account.statement"));
	private final JButton settle = new JButton(AppLocal.getIntString("customer.visit.title"));
	private final DefaultTableModel movements = new DefaultTableModel(new Object[]{
			AppLocal.getIntString("customer.account.date"), AppLocal.getIntString("customer.account.movement"),
			AppLocal.getIntString("customer.account.receipt"), AppLocal.getIntString("customer.account.amount"),
			AppLocal.getIntString("customer.account.balance"), AppLocal.getIntString("customer.account.status")}, 0) {
		@Override
		public boolean isCellEditable(int row, int column) {
			return false;
		}
	};
	private CustomerAccount account;
	private final JTable table = new JTable(movements);

	private CustomerSheet(Window parent, AppView app, CustomerInfoExt customer) {
		super(parent, ModalityType.APPLICATION_MODAL);
		this.app = app;
		this.dlSales = app.getBean(DataLogicSales.class);
		this.customer = customer;
		setTitle(AppLocal.getIntString("customer.title"));
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		setLayout(new BorderLayout(10, 10));

		JPanel details = new JPanel(new GridLayout(0, 2, 8, 8));
		details.add(new JLabel(AppLocal.getIntString("customer.name")));
		details.add(new JLabel(customer.getName()));
		details.add(new JLabel(AppLocal.getIntString("customer.phone")));
		JPanel phoneContact = new JPanel(new BorderLayout(8, 0));
		phoneContact.add(new JLabel(customer.getPhone() == null ? "" : customer.getPhone()), BorderLayout.CENTER);
		phoneContact.add(new CustomerWhatsApp(customer.getPhone()), BorderLayout.LINE_END);
		details.add(phoneContact);
		details.add(new JLabel(AppLocal.getIntString("customer.debt")));
		debt.setText(formatDebt(customer));
		details.add(debt);
		details.setBorder(javax.swing.BorderFactory.createEmptyBorder(14, 14, 4, 14));
		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab(AppLocal.getIntString("customer.title"), details);
		JPanel accountPanel = new JPanel(new BorderLayout(8, 8));
		JPanel summary = new JPanel(new GridLayout(0, 1, 8, 8));
		summary.add(new JLabel(customer.getName()));
		summary.add(accountBalance);
		summary.add(debtLimit);
		summary.add(mismatch);
		accountPanel.add(summary, BorderLayout.NORTH);
		table.setRowHeight(Math.max(com.formdev.flatlaf.util.UIScale.scale(48), table.getRowHeight()));
		table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
		table.setPreferredScrollableViewportSize(new java.awt.Dimension(680, 288));
		accountPanel.add(new JScrollPane(table), BorderLayout.CENTER);
		JPanel accountActions = new JPanel(new FlowLayout(FlowLayout.LEADING));
		accountActions.add(settle);
		accountActions.add(print);
		accountPanel.add(accountActions, BorderLayout.SOUTH);
		accountPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14));
		tabs.addTab(AppLocal.getIntString("customer.account.tab"), accountPanel);
		add(tabs, BorderLayout.CENTER);

		JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		JButton change = new JButton(AppLocal.getIntString("customer.change"));
		JButton remove = new JButton(AppLocal.getIntString("customer.remove"));
		JButton close = new JButton(AppLocal.getIntString("customer.close"));
		actions.add(pay);
		actions.add(change);
		actions.add(remove);
		actions.add(close);
		add(actions, BorderLayout.SOUTH);

		pay.setEnabled(customer.getCurdebt() != null && customer.getCurdebt().doubleValue() > 0.0);
		pay.addActionListener(e -> payDebt());
		change.addActionListener(e -> {
			result = CHANGE;
			dispose();
		});
		remove.addActionListener(e -> {
			result = REMOVE;
			dispose();
		});
		close.addActionListener(e -> dispose());
		for (JButton button : new JButton[]{pay, change, remove, close, print, settle}) {
			java.awt.Dimension size = button.getPreferredSize();
			button.setPreferredSize(new java.awt.Dimension(size.width,
					Math.max(com.formdev.flatlaf.util.UIScale.scale(48), size.height)));
		}
		print.addActionListener(e -> {
			if (refreshAccount())
				printAccount(null);
		});
		settle.addActionListener(e -> {
			CustomerVisit.Result saved;
			try {
				CustomerVisitDialog dialog = new CustomerVisitDialog(this, app, customer);
				dialog.setVisible(true);
				saved = dialog.getResult();
			} catch (BasicException exception) {
				JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.visit.error"));
				return;
			}
			refreshAccount();
			if (saved != null) {
				java.util.List<String> failed = new java.util.ArrayList<>();
				// Printing follows commit; each document is independent.
				for (TicketInfo refund : saved.refunds()) {
					try {
						var script = com.openbravo.pos.scripting.ScriptFactory
								.getScriptEngine(com.openbravo.pos.scripting.ScriptFactory.VELOCITY);
						script.put("ticket", refund);
						new TicketParser(app.getDeviceTicket(), app.getBean(DataLogicSystem.class)).printTicket(
								script.eval(app.getBean(DataLogicSystem.class).getResourceAsXML("Printer.Ticket"))
										.toString());
					} catch (Exception exception) {
						failed.add(Integer.toString(refund.getTicketId()));
					}
				}
				if (saved.collection() != null)
					printAccount(saved.collection());
				if (!failed.isEmpty())
					JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.visit.printerror") + "\n"
							+ AppLocal.getIntString("customer.account.return") + ": " + String.join(", ", failed));
			}
		});
		getRootPane().registerKeyboardAction(e -> dispose(), javax.swing.KeyStroke.getKeyStroke("ESCAPE"),
				javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
		refreshAccount();
		pack();
		setMinimumSize(new java.awt.Dimension(Math.max(600, actions.getPreferredSize().width + 32),
				Math.max(360, getHeight() - table.getPreferredScrollableViewportSize().height + table.getRowHeight())));
	}

	private boolean refreshAccount() {
		try {
			// Debt and movements come from the same statement snapshot.
			account = CustomerAccount.load(app.getSession(), customer);
			// The sales screen shares this object: keep its balance fresh after collection.
			customer.setCurdebt(account.storedBalance().signum() == 0 ? null : account.storedBalance().doubleValue());
			customer.setCurdate(account.debtDate());
			customer.setMaxdebt(account.debtLimit());
			debt.setText(formatDebt(customer));
			accountBalance.setText(AppLocal.getIntString("customer.debt") + ": " + customer.printCurDebt());
			debtLimit.setText(AppLocal.getIntString("customer.account.limit") + ": " + customer.printMaxDebt());
			mismatch.setText(account.matches()
					? " "
					: AppLocal.getIntString("customer.account.mismatch") + " "
							+ CustomerAccountPrint.amount(account.balance()));
			movements.setRowCount(0);
			for (var item : account.movements())
				movements.addRow(
						new Object[]{Formats.TIMESTAMP.formatValue(item.date()), CustomerAccountPrint.movement(item),
								CustomerAccountPrint.reference(item), CustomerAccountPrint.amount(item.amount()),
								CustomerAccountPrint.amount(item.balance()), CustomerAccountPrint.status(item)});
			for (int column = 0; column < table.getColumnCount(); column++) {
				int width = table.getTableHeader().getFontMetrics(table.getTableHeader().getFont())
						.stringWidth(table.getColumnName(column));
				for (int row = 0; row < table.getRowCount(); row++) {
					width = Math.max(width, table.getFontMetrics(table.getFont())
							.stringWidth(table.getValueAt(row, column).toString()));
				}
				table.getColumnModel().getColumn(column).setPreferredWidth(width + 24);
			}
			pay.setEnabled(CustomerAccount.money(customer.getCurdebt()).signum() > 0);
			settle.setEnabled(CustomerAccount.money(customer.getCurdebt()).signum() > 0
					&& app.getAppUserView().getUser().hasPermission("sales.Total"));
			print.setEnabled(true);
			return true;
		} catch (BasicException exception) {
			pay.setEnabled(false);
			settle.setEnabled(false);
			print.setEnabled(false);
			mismatch.setText(AppLocal.getIntString("customer.account.loaderror"));
			return false;
		}
	}

	private void printAccount(TicketInfo collected) {
		try {
			new TicketParser(app.getDeviceTicket(), app.getBean(DataLogicSystem.class))
					.printTicket(CustomerAccountPrint.document(customer, account, collected));
		} catch (TicketPrinterException exception) {
			JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.account.printerror"));
		}
	}

	public static int showDialog(Component parent, AppView app, CustomerInfoExt customer) {
		Window window = getWindow(parent);
		CustomerSheet sheet = new CustomerSheet(window, app, customer);
		sheet.setLocationRelativeTo(parent);
		sheet.setVisible(true);
		return sheet.result;
	}

	private void payDebt() {
		if (!refreshAccount() || CustomerAccount.money(customer.getCurdebt()).signum() <= 0)
			return;
		if (!SupervisorAuthorization.authorize(this, app, AppLocal.getIntString("message.authorizeddebt"))) {
			return;
		}
		JPaymentSelect payment = JPaymentSelectCustomer.getDialog(this);
		payment.init(app);
		if (!payment.showDialog(customer.getCurdebt(), customer)) {
			return;
		}
		List<PaymentInfo> payments = payment.getSelectedPayments();
		double total = 0.0;
		for (PaymentInfo item : payments) {
			total += item.getTotal();
		}
		if (!Double.isFinite(total) || total <= 0
				|| CustomerAccount.money(total).compareTo(CustomerAccount.money(customer.getCurdebt())) > 0) {
			JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.account.overpayment"));
			return;
		}
		payments.add(new PaymentInfoTicket(-total, "debtpaid"));
		TicketInfo ticket = new TicketInfo();
		ticket.setTicketType(TicketInfo.RECEIPT_PAYMENT);
		ticket.setPayments(payments);
		ticket.setUserIfAbsent(app.getAppUserView().getUser().getTicketUserInfo());
		ticket.setUserIfAbsent(app.getAppUserView().getUser().getSelectedTicketUser());
		ticket.setActiveCash(app.getActiveCashIndex());
		ticket.setDate(new Date());
		ticket.setCustomer(customer);
		try {
			com.openbravo.pos.forms.CashSession cash = dlSales.saveTicket(ticket, app.getInventoryLocation(),
					app.getProperties().getHost());
			cash.applyTo(app);
			ticket.setActiveCash(cash.getId());
			ticket.setDate(cash.getOperationTime());
			refreshAccount();
			if (payment.isPrintSelected())
				printAccount(ticket);
		} catch (BasicException exception) {
			JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.payerror"),
					AppLocal.getIntString("customer.title"), JOptionPane.WARNING_MESSAGE);
		}
	}

	private static String formatDebt(CustomerInfoExt customer) {
		return customer.getCurdebt() == null ? "0.00" : customer.getCurdebt().toString();
	}

	private static Window getWindow(Component parent) {
		if (parent instanceof Frame || parent instanceof Dialog) {
			return (Window) parent;
		}
		return parent == null ? null : getWindow(parent.getParent());
	}
}
