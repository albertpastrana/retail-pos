package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.beans.JNumberKeys;
import com.openbravo.pos.forms.*;
import com.openbravo.pos.ticket.UserInfo;
import java.awt.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

/** Review returns and collection before the single authorised atomic save. */
public final class CustomerVisitDialog extends JDialog {
	private final AppView app;
	private final CustomerInfoExt customer;
	private final CustomerVisit visit;
	private final CustomerVisit.Snapshot snapshot;
	private final JTable table;
	private final DefaultTableModel lines;
	private final JComboBox<String> collection = new JComboBox<>(
			new String[]{text("full"), text("nothing"), text("partial")});
	private final JComboBox<String> tender = new JComboBox<>(new String[]{text("cash"), text("card")});
	private final JComboBox<String> excess = new JComboBox<>(new String[]{text("voucher"), text("cash"), text("card")});
	private final JTextField partial = new JTextField(10);
	private final JLabel returned = new JLabel();
	private final JLabel balance = new JLabel();
	private final JLabel collect = new JLabel();
	private final JLabel error = new JLabel(" ");
	private final JButton confirm = new JButton(text("confirm"));
	private final JPanel excessPanel = new JPanel(new FlowLayout(FlowLayout.LEADING));
	private final JLabel excessValue = new JLabel();
	private final JLabel cardHandoff = new JLabel();
	private BigDecimal collectAmount;
	private BigDecimal cardCollection = BigDecimal.ZERO;
	private BigDecimal cardRefund = BigDecimal.ZERO;
	private java.util.List<CustomerVisit.Return> quotedSelections;
	private BigDecimal quotedValue;
	private CustomerVisit.Result result;
	private boolean returnHistoryUnavailable;
	private com.openbravo.pos.payment.CardPaymentRecovery.Completed completedCard;
	public CustomerVisitDialog(Window parent, AppView app, CustomerInfoExt customer) throws BasicException {
		super(parent, text("title"), ModalityType.APPLICATION_MODAL);
		this.app = app;
		this.customer = customer;
		var user = app.getAppUserView().getUser();
		if (!user.hasPermission("payment.cash") && user.hasPermission("payment.magcard"))
			tender.setSelectedIndex(1);
		if (!user.hasPermission("refund.paper")) {
			if (user.hasPermission("refund.cash"))
				excess.setSelectedIndex(1);
			else if (user.hasPermission("refund.magcard"))
				excess.setSelectedIndex(2);
		}
		visit = new CustomerVisit(app.getSession(), app.getBean(DataLogicSales.class));
		CustomerVisit.Snapshot loaded = visit.load(customer.getId(), false);
		if (user.hasPermission("com.openbravo.pos.sales.JPanelTicketEdits")
				&& user.hasPermission("sales.RefundTicket")) {
			try {
				loaded = visit.load(customer.getId(), true);
			} catch (BasicException exception) {
				// A changed return-history snapshot must not block a balance-only
				// collection. Reopen the sheet to retry item-level returns.
				returnHistoryUnavailable = true;
			}
		}
		snapshot = loaded;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		JPanel content = new JPanel(new BorderLayout(12, 12));
		content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		setContentPane(content);
		JPanel heading = new JPanel(new GridLayout(0, 1, 8, 8));
		heading.add(new JLabel(customer.getName()));
		heading.add(new JLabel(text("debt") + ": " + CustomerAccountPrint.amount(snapshot.debt())));
		heading.add(new JLabel(returnHistoryUnavailable
				? text("returnlistchanged")
				: !canReturn() ? text("collectonly") : snapshot.items().isEmpty() ? text("empty") : text("hint")));
		content.add(heading, BorderLayout.NORTH);
		lines = new DefaultTableModel(
				new Object[]{text("sale"), text("item"), text("units"), text("returns"), text("quantity")}, 0) {
			@Override
			public Class<?> getColumnClass(int column) {
				return column == 3 ? Boolean.class : Object.class;
			}
			@Override
			public boolean isCellEditable(int row, int column) {
				return canReturn() && (column == 3 || (column == 4 && Boolean.TRUE.equals(getValueAt(row, 3))));
			}
		};
		for (var item : snapshot.items())
			lines.addRow(new Object[]{item.sale(), item.name(), item.units(), false, Double.toString(item.units())});
		table = new JTable(lines);
		table.putClientProperty("terminateEditOnFocusLost", true);
		table.setRowHeight(com.formdev.flatlaf.util.UIScale.scale(48));
		table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
		table.setPreferredScrollableViewportSize(
				new Dimension(com.formdev.flatlaf.util.UIScale.scale(580), table.getRowHeight() * 4));
		for (int column = 0; column < table.getColumnCount(); column++) {
			int width = table.getTableHeader().getFontMetrics(table.getTableHeader().getFont())
					.stringWidth(table.getColumnName(column));
			for (int row = 0; row < table.getRowCount(); row++)
				width = Math.max(width,
						table.getFontMetrics(table.getFont()).stringWidth(lines.getValueAt(row, column).toString()));
			table.getColumnModel().getColumn(column).setPreferredWidth(Math.max(80, width + 32));
		}
		JPanel body = new JPanel(new BorderLayout(12, 8));
		JPanel review = new JPanel(new BorderLayout(8, 8));
		review.add(new JScrollPane(table), BorderLayout.CENTER);
		body.add(review, BorderLayout.CENTER);
		content.add(body, BorderLayout.CENTER);
		JPanel options = new JPanel();
		options.setLayout(new BoxLayout(options, BoxLayout.Y_AXIS));
		options.add(returned);
		options.add(balance);
		options.add(collection);
		JPanel payment = new JPanel(new FlowLayout(FlowLayout.LEADING));
		payment.add(new JLabel(text("amount")));
		payment.add(partial);
		payment.add(tender);
		options.add(payment);
		excessPanel.add(new JLabel(text("excess")));
		excessPanel.add(excess);
		excessPanel.add(excessValue);
		options.add(excessPanel);
		options.add(collect);
		options.add(cardHandoff);
		options.add(error);
		for (Component component : options.getComponents())
			((JComponent) component).setAlignmentX(Component.LEFT_ALIGNMENT);
		review.add(options, BorderLayout.SOUTH);
		JNumberKeys keys = new JNumberKeys();
		keys.setFocusable(false);
		keys.setNumbersOnly(true);
		keys.addJNumberEventListener(event -> {
			JTextField field = table.isEditing() && table.getEditorComponent() instanceof JTextField editor
					? editor
					: partial;
			if (field == partial && collection.getSelectedIndex() != 2)
				collection.setSelectedIndex(2);
			if (event.getKey() == '\u007f')
				field.setText("");
			else
				field.replaceSelection(Character.toString(event.getKey()));
		});
		JPanel keypad = new JPanel(new BorderLayout());
		keypad.add(keys, BorderLayout.NORTH);
		body.add(keypad, BorderLayout.EAST);
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
		JButton cancel = new JButton(text("cancel"));
		actions.add(cancel);
		actions.add(confirm);
		content.add(actions, BorderLayout.SOUTH);
		for (JComponent component : new JComponent[]{collection, partial, tender, excess, cancel, confirm}) {
			Dimension size = component.getPreferredSize();
			component.setPreferredSize(
					new Dimension(size.width, Math.max(com.formdev.flatlaf.util.UIScale.scale(48), size.height)));
		}
		lines.addTableModelListener(event -> update());
		collection.addActionListener(event -> update());
		tender.addActionListener(event -> update());
		excess.addActionListener(event -> update());
		partial.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent event) {
				update();
			}
			public void removeUpdate(DocumentEvent event) {
				update();
			}
			public void changedUpdate(DocumentEvent event) {
				update();
			}
		});
		cancel.addActionListener(event -> dispose());
		confirm.addActionListener(event -> save());
		// Enter remains available to table editors; confirmation is always explicit.
		getRootPane().registerKeyboardAction(event -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
				JComponent.WHEN_IN_FOCUSED_WINDOW);
		update();
		pack();
		setMinimumSize(getPreferredSize());
		setLocationRelativeTo(parent);
	}
	public CustomerVisit.Result getResult() {
		return result;
	}
	private java.util.List<CustomerVisit.Return> selections() {
		var selected = new ArrayList<CustomerVisit.Return>();
		for (int row = 0; row < lines.getRowCount(); row++) {
			if (Boolean.TRUE.equals(lines.getValueAt(row, 3))) {
				var item = snapshot.items().get(row);
				double quantity = number(lines.getValueAt(row, 4).toString()).doubleValue();
				quantity = CustomerVisit.returnUnits(quantity, item.units());
				selected.add(new CustomerVisit.Return(item.sale(), item.line(), quantity));
			}
		}
		return selected;
	}
	private void update() {
		partial.setEnabled(collection.getSelectedIndex() == 2);
		try {
			var selected = selections();
			if (!selected.equals(quotedSelections)) {
				quotedValue = visit.quoteReturns(snapshot, selected);
				quotedSelections = selected;
			}
			BigDecimal value = quotedValue;
			BigDecimal after = snapshot.debt().subtract(value).max(BigDecimal.ZERO);
			returned.setText(text("returned") + ": " + CustomerAccountPrint.amount(value));
			balance.setText(text("balance") + ": " + CustomerAccountPrint.amount(after));
			excessPanel.setVisible(value.compareTo(snapshot.debt()) > 0);
			excessValue.setText(CustomerAccountPrint.amount(value.subtract(snapshot.debt()).max(BigDecimal.ZERO)));
			collectAmount = switch (collection.getSelectedIndex()) {
				case 0 -> after;
				case 1 -> BigDecimal.ZERO;
				default -> number(partial.getText());
			};
			if (collectAmount.signum() < 0 || collectAmount.scale() > 2 || collectAmount.compareTo(after) > 0)
				throw new IllegalArgumentException();
			collect.setText(text("collect") + ": " + CustomerAccountPrint.amount(collectAmount));
			cardCollection = tender.getSelectedIndex() == 1 ? collectAmount : BigDecimal.ZERO;
			cardRefund = excess.getSelectedIndex() == 2
					? value.subtract(snapshot.debt()).max(BigDecimal.ZERO)
					: BigDecimal.ZERO;
			cardHandoff.setVisible(cardCollection.signum() > 0 || cardRefund.signum() > 0);
			cardHandoff.setText("<html>" + java.text.MessageFormat.format(text("cardpending"),
					CustomerAccountPrint.amount(cardCollection), CustomerAccountPrint.amount(cardRefund)) + "</html>");
			confirm.setEnabled(canCollect() && allowedTenders() && (selected.isEmpty() || canReturn())
					&& (!selected.isEmpty() || collectAmount.signum() > 0));
			error.setText(" ");
		} catch (IllegalArgumentException | BasicException exception) {
			collectAmount = null;
			confirm.setEnabled(false);
			error.setText(text("invalid"));
		}
	}
	private void save() {
		if (table.isEditing() && !table.getCellEditor().stopCellEditing())
			return;
		update();
		if (!confirm.isEnabled() || collectAmount == null)
			return;
		if (!canCollect() || !allowedTenders() || (!selections().isEmpty() && !canReturn()))
			return;
		if (!SupervisorAuthorization.authorize(this, app, text("authorize")))
			return;
		if (cardCollection.signum() > 0 || cardRefund.signum() > 0) {
			String handoff = "<html>" + java.text.MessageFormat.format(text("cardhandoff"),
					CustomerAccountPrint.amount(cardCollection), CustomerAccountPrint.amount(cardRefund)) + "</html>";
			if (com.openbravo.data.gui.JConfirmationDialog.show(this, handoff, text("cardconfirmation"),
					AppLocal.getIntString("confirm.cancel"), text("carddone"), false) != JOptionPane.YES_OPTION)
				return;
			completedCard = new com.openbravo.pos.payment.CardPaymentRecovery.Completed(cardCollection, cardRefund);
		}
		try {
			if (!canCollect() || !allowedTenders() || (!selections().isEmpty() && !canReturn())) {
				if (completedCard != null) {
					completedCard.reconcile(this);
					dispose();
				}
				return;
			}
			UserInfo user = app.getAppUserView().getUser().getTicketUserInfo();
			if (user == null)
				user = app.getAppUserView().getUser().getSelectedTicketUser();
			result = visit.settle(customer.getId(), snapshot, selections(), quotedValue, collectAmount,
					tender.getSelectedIndex() == 0 ? "cash" : "magcard",
					new String[]{"paperout", "cashrefund", "magcardrefund"}[excess.getSelectedIndex()], user,
					app.getActiveCashIndex(), app.getInventoryLocation(), app.getProperties().getHost());
			if (result.cash() != null)
				result.cash().applyTo(app);
			dispose();
		} catch (BasicException | RuntimeException exception) {
			if (result == null)
				com.openbravo.pos.payment.CardPaymentRecovery.cleanFailedSession(app.getSession());
			java.util.logging.Logger.getLogger(CustomerVisitDialog.class.getName()).log(java.util.logging.Level.WARNING,
					"event=customer_visit_save_failed persisted=" + (result != null), exception);
			if (result != null)
				JOptionPane.showMessageDialog(this, text("savederror"));
			else if (completedCard != null)
				completedCard.reconcile(this);
			else
				JOptionPane.showMessageDialog(this, text("changed"), text("title"), JOptionPane.WARNING_MESSAGE);
			// Reopen from the customer sheet to review a fresh snapshot.
			dispose();
		}
	}
	private static BigDecimal number(String value) {
		return new BigDecimal(value.trim().replace(',', '.'));
	}
	private boolean canCollect() {
		return app.getAppUserView().getUser().hasPermission("sales.Total");
	}
	private boolean allowedTenders() {
		var user = app.getAppUserView().getUser();
		return (collectAmount.signum() == 0
				|| user.hasPermission(tender.getSelectedIndex() == 0 ? "payment.cash" : "payment.magcard"))
				&& (quotedValue.compareTo(snapshot.debt()) <= 0 || user.hasPermission(
						new String[]{"refund.paper", "refund.cash", "refund.magcard"}[excess.getSelectedIndex()]));
	}
	private boolean canReturn() {
		var user = app.getAppUserView().getUser();
		return canCollect() && user.hasPermission("sales.RefundTicket")
				&& user.hasPermission("com.openbravo.pos.sales.JPanelTicketEdits");
	}
	private static String text(String key) {
		return AppLocal.getIntString("customer.visit." + key);
	}
}
