package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.beans.JNumberKeys;
import com.openbravo.pos.forms.*;
import com.openbravo.pos.ticket.UserInfo;
import com.openbravo.pos.util.PosIcons;
import java.awt.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

/** Review returns and collection inside the Customers screen. */
public final class CustomerVisitPanel extends JPanel {
	private final AppView app;
	private final CustomerInfoExt customer;
	private final CustomerVisit visit;
	private final CustomerVisit.Snapshot snapshot;
	private final JTable table;
	private final DefaultTableModel lines;
	private final JToggleButton full = new JToggleButton(text("full"), true);
	private final JToggleButton nothing = new JToggleButton(text("nothing"));
	private final JToggleButton partialChoice = new JToggleButton(text("partial"));
	private final JToggleButton cash = new JToggleButton(text("cash"), true);
	private final JToggleButton card = new JToggleButton(text("card"));
	private final JToggleButton externalVoucher = new JToggleButton(AppLocal.getIntString("tab.externalvoucher"));
	private final JToggleButton paperVoucher = new JToggleButton(AppLocal.getIntString("tab.paper"));
	private final JTextField voucherCode = new JTextField(12);
	private final JPanel voucherEntry = new JPanel(new BorderLayout(0, 4));
	private final JToggleButton voucherRefund = new JToggleButton(text("voucher"), true);
	private final JToggleButton cashRefund = new JToggleButton(text("cash"));
	private final JToggleButton cardRefundChoice = new JToggleButton(text("card"));
	private final JTextField cashGiven = new JTextField(8);
	private final JTextField partial = new JTextField(10);
	private final JLabel returned = new JLabel();
	private final JLabel balance = new JLabel();
	private final JLabel collect = new JLabel();
	private final JLabel error = new JLabel(" ");
	private final JButton confirm = new JButton(text("confirm"));
	private final JPanel excessPanel = new JPanel(new BorderLayout(0, 4));
	private final JLabel excessValue = new JLabel();
	private final JLabel cardHandoff = new JLabel();
	private BigDecimal collectAmount;
	private final java.util.List<CustomerVisit.CollectionPart> stagedPayments = new ArrayList<>();
	private final JButton addPart = new JButton(text("addPart"));
	private final JButton undoPart = new JButton(text("undoPart"));
	private final JLabel stagedSummary = new JLabel();
	private BigDecimal cardCollection = BigDecimal.ZERO;
	private BigDecimal cardRefund = BigDecimal.ZERO;
	private java.util.List<CustomerVisit.Return> quotedSelections;
	private BigDecimal quotedValue;
	private CustomerVisit.Result result;
	private boolean reopenRequired;
	private boolean externalVoucherAttempt;
	private String completionMessage;
	private boolean returnHistoryUnavailable;
	private com.openbravo.pos.payment.CardPaymentRecovery.Completed completedCard;
	private Runnable back;
	private final Runnable changed;
	private final String externalVoucherName;
	private final JLabel remaining = new JLabel();
	private final JLabel change = new JLabel();
	private final JPanel returnedRow = new JPanel(new BorderLayout());
	private final JPanel balanceRow = new JPanel(new BorderLayout());
	private final JPanel shortcuts = new JPanel(new GridLayout(1, 2, 8, 0));
	private final JPanel received = new JPanel(new BorderLayout(0, 4));
	private final JPanel paymentArea = new JPanel(new BorderLayout(0, 8));
	private JTextField activeAmount = partial;
	private final java.util.List<JTextField> quantityFields = new ArrayList<>();
	private boolean changingAmount;
	private boolean replaceAmount = true;
	private BigDecimal previousBalance;

	public void setBackAction(Runnable action) {
		back = action;
	}
	public CustomerVisitPanel(AppView app, CustomerInfoExt customer, Runnable back, Runnable changed)
			throws BasicException {
		this(app, customer, onlyPendingTicket(app, customer), back, changed);
	}

	private static String onlyPendingTicket(AppView app, CustomerInfoExt customer) throws BasicException {
		var pending = CustomerAccount.load(app.getSession(), customer).movements().stream()
				.filter(m -> m.type() == com.openbravo.pos.ticket.TicketInfo.RECEIPT_NORMAL && m.pending() != null
						&& m.pending().signum() > 0)
				.toList();
		if (pending.size() != 1)
			throw new BasicException(text("selectTicket"));
		return pending.get(0).ticketId();
	}

	public CustomerVisitPanel(AppView app, CustomerInfoExt customer, String ticketId, Runnable back, Runnable changed)
			throws BasicException {
		this.app = app;
		this.customer = customer;
		this.back = back;
		this.changed = changed;
		externalVoucherName = com.openbravo.pos.payment.ExternalVoucher
				.name(app.getBean(DataLogicSystem.class).getExternalVoucherName());
		var user = app.getAppUserView().getUser();
		group(full, nothing, partialChoice);
		group(cash, card, externalVoucher, paperVoucher);
		group(voucherRefund, cashRefund, cardRefundChoice);
		setTenderIcon(cash, new ImageIcon(getClass().getResource("/com/openbravo/images/cash.png")));
		setTenderIcon(card, new ImageIcon(getClass().getResource("/com/openbravo/images/vcard.png")));
		setTenderIcon(externalVoucher, PosIcons.ticketCheck());
		setTenderIcon(paperVoucher, new ImageIcon(getClass().getResource("/com/openbravo/images/knotes.png")));
		setTenderIcon(cashRefund, new ImageIcon(getClass().getResource("/com/openbravo/images/cash.png")));
		setTenderIcon(cardRefundChoice, new ImageIcon(getClass().getResource("/com/openbravo/images/vcard.png")));
		setTenderIcon(voucherRefund, new ImageIcon(getClass().getResource("/com/openbravo/images/knotes.png")));
		if (!user.hasPermission("payment.cash") && user.hasPermission("payment.magcard"))
			card.setSelected(true);
		if (!user.hasPermission("refund.paper")) {
			if (user.hasPermission("refund.cash"))
				cashRefund.setSelected(true);
			else if (user.hasPermission("refund.magcard"))
				cardRefundChoice.setSelected(true);
		}
		if (!user.hasPermission("payment.cash") && !user.hasPermission("payment.magcard")
				&& user.hasPermission("payment.externalvoucher"))
			externalVoucher.setSelected(true);
		if (!user.hasPermission("payment.cash") && !user.hasPermission("payment.magcard")
				&& !user.hasPermission("payment.externalvoucher") && user.hasPermission("payment.paper"))
			paperVoucher.setSelected(true);
		cash.setVisible(user.hasPermission("payment.cash"));
		card.setVisible(user.hasPermission("payment.magcard"));
		externalVoucher.setVisible(user.hasPermission("payment.externalvoucher"));
		externalVoucher.putClientProperty("choiceHelp", text("externalReconcile"));
		updateChoiceTooltip(externalVoucher);
		paperVoucher.setVisible(user.hasPermission("payment.paper"));
		voucherRefund.setEnabled(user.hasPermission("refund.paper"));
		cashRefund.setEnabled(user.hasPermission("refund.cash"));
		cardRefundChoice.setEnabled(user.hasPermission("refund.magcard"));
		visit = new CustomerVisit(app.getSession(), app.getBean(DataLogicSales.class));
		if (ticketId == null)
			throw new BasicException(text("selectTicket"));
		CustomerVisit.Snapshot loaded = visit.load(customer.getId(), ticketId, false);
		if (user.hasPermission("sales.Total") && user.hasPermission("com.openbravo.pos.sales.JPanelTicketEdits")
				&& user.hasPermission("sales.RefundTicket")) {
			try {
				loaded = visit.load(customer.getId(), ticketId, true);
			} catch (BasicException exception) {
				// A changed return-history snapshot must not block a balance-only
				// collection. Reopen the account to retry item-level returns.
				returnHistoryUnavailable = true;
			}
		}
		snapshot = loaded;
		setLayout(new BorderLayout());
		JPanel content = new JPanel(new BorderLayout(12, 12));
		content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		add(content, BorderLayout.CENTER);
		JPanel heading = new JPanel(new GridBagLayout());
		JButton backButton = new JButton(text("backAccount", customer.getName())) {
			@Override
			public Dimension getPreferredSize() {
				Dimension size = super.getPreferredSize();
				return new Dimension(size.width, Math.max(48, size.height));
			}
			@Override
			public Dimension getMinimumSize() {
				return new Dimension(0, getPreferredSize().height);
			}
		};
		backButton.addActionListener(event -> this.back.run());
		GridBagConstraints backPosition = new GridBagConstraints();
		backPosition.weightx = 1;
		backPosition.anchor = GridBagConstraints.WEST;
		heading.add(backButton, backPosition);
		if (returnHistoryUnavailable)
			heading.add(new JLabel(text("returnlistchanged")));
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
		boolean showItems = canReturn() && !returnHistoryUnavailable;
		if (showItems) {
			body.add(buildItems(), BorderLayout.CENTER);
			body.add(paymentArea, BorderLayout.EAST);
		} else {
			body.add(paymentArea, BorderLayout.CENTER);
		}
		content.add(body, BorderLayout.CENTER);
		JPanel options = new JPanel(new GridBagLayout());
		JPanel summary = new JPanel();
		summary.setLayout(new BoxLayout(summary, BoxLayout.Y_AXIS));
		var selectedSale = CustomerAccount.load(app.getSession(), customer).movements().stream()
				.filter(m -> ticketId.equals(m.ticketId())).findFirst().orElseThrow();
		JLabel debtAmount = new JLabel(CustomerAccountPrint.amount(snapshot.payable()), SwingConstants.RIGHT);
		summary.add(summaryRow(text("ticketPending", Integer.toString(selectedSale.number())), debtAmount, false));
		if (canReturn()) {
			fillSummaryRow(returnedRow, text("returned"), returned, false);
			fillSummaryRow(balanceRow, text("toPay"), balance, true);
			summary.add(returnedRow);
			summary.add(balanceRow);
		}
		addPaymentRow(options, summary, 0);
		JPanel amount = new JPanel(new BorderLayout(0, 2));
		JPanel amountHeading = new JPanel(new BorderLayout(8, 0));
		amountHeading.add(new JLabel(text("payNow")), BorderLayout.WEST);
		amount.add(amountHeading, BorderLayout.NORTH);
		partial.setFont(com.openbravo.pos.theme.RetailPOSTheme.PLEX_MONO_SEMIBOLD.deriveFont(30f));
		partial.setHorizontalAlignment(JTextField.RIGHT);
		partial.setColumns(8);
		amount.add(partial, BorderLayout.CENTER);
		addPaymentRow(options, amount, 1);
		shortcuts.add(full);
		shortcuts.add(nothing);
		addPaymentRow(options, shortcuts, 2);
		excessPanel.add(summaryRow(text("excess"), excessValue, false), BorderLayout.NORTH);
		JPanel refundMethods = new JPanel(new GridLayout(1, 3, 4, 0));
		refundMethods.add(voucherRefund);
		refundMethods.add(cashRefund);
		refundMethods.add(cardRefundChoice);
		excessPanel.add(refundMethods, BorderLayout.CENTER);
		addPaymentRow(options, excessPanel, 3);
		addPaymentRow(options, cardHandoff, 4);
		JNumberKeys keys = new JNumberKeys();
		keys.setFocusable(false);
		keys.setCompactNumbersOnly();
		keys.setDecimalSeparator(java.text.DecimalFormatSymbols.getInstance().getDecimalSeparator());
		bindKeypadField(partial);
		bindKeypadField(cashGiven);
		keys.addJNumberEventListener(event -> {
			JTextField field = activeAmount;
			if (replaceAmount) {
				field.selectAll();
				replaceAmount = false;
			}
			if (event.getKey() == '\u007f')
				field.setText("0");
			else
				field.replaceSelection(Character.toString(event.getKey() == '.'
						? java.text.DecimalFormatSymbols.getInstance().getDecimalSeparator()
						: event.getKey()));
		});
		JPanel keyboardAndTenders = new JPanel(new BorderLayout(12, 0));
		JPanel keyboard = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
		keyboard.add(keys);
		keyboardAndTenders.add(keyboard, BorderLayout.WEST);
		JPanel tenderColumn = new JPanel();
		tenderColumn.setLayout(new BoxLayout(tenderColumn, BoxLayout.Y_AXIS));
		JPanel methods = new JPanel(new GridLayout(0, 1, 0, 4));
		for (JToggleButton method : new JToggleButton[]{cash, card, externalVoucher, paperVoucher})
			if (method.isVisible())
				methods.add(method);
		tenderColumn.add(methods);
		tenderColumn.add(Box.createVerticalStrut(4));
		received.add(new JLabel(text("given")), BorderLayout.NORTH);
		received.add(cashGiven, BorderLayout.CENTER);
		change.setFont(com.openbravo.pos.theme.RetailPOSTheme.PLEX_MONO_SEMIBOLD.deriveFont(24f));
		voucherEntry.add(new JLabel(AppLocal.getIntString("label.vouchercode")), BorderLayout.NORTH);
		voucherEntry.add(voucherCode, BorderLayout.CENTER);
		JPanel tenderDetails = new JPanel(new BorderLayout());
		tenderDetails.add(received, BorderLayout.NORTH);
		tenderDetails.add(voucherEntry, BorderLayout.CENTER);
		tenderDetails.add(summaryRow(text("changeLabel"), change, false), BorderLayout.SOUTH);
		tenderColumn.add(tenderDetails);
		keyboardAndTenders.add(tenderColumn, BorderLayout.CENTER);
		addPaymentRow(options, keyboardAndTenders, 5);
		JPanel paymentBody = new JPanel(new BorderLayout());
		paymentBody.add(options, BorderLayout.NORTH);
		paymentArea.add(paymentBody, BorderLayout.CENTER);
		JPanel footer = new JPanel(new BorderLayout(0, 4));
		footer.add(error, BorderLayout.CENTER);
		footer.add(confirm, BorderLayout.SOUTH);
		paymentArea.add(footer, BorderLayout.SOUTH);
		confirm.putClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE,
				"background: $Button.default.background; foreground: $Button.default.foreground");
		for (JComponent component : new JComponent[]{full, nothing, partialChoice, partial, cash, card, externalVoucher,
				paperVoucher, voucherCode, cashGiven, voucherRefund, cashRefund, cardRefundChoice, confirm}) {
			Dimension size = component.getPreferredSize();
			component.setPreferredSize(new Dimension(size.width, Math.max(48, size.height)));
			component.setMaximumSize(new Dimension(Integer.MAX_VALUE, component.getPreferredSize().height));
		}
		full.addActionListener(event -> setAmount(balanceAfterReturns().subtract(stagedTotal()).max(BigDecimal.ZERO)));
		nothing.addActionListener(event -> setAmount(BigDecimal.ZERO));
		lines.addTableModelListener(event -> update());
		for (JToggleButton button : new JToggleButton[]{full, nothing, partialChoice, cash, card, externalVoucher,
				paperVoucher, voucherRefund, cashRefund, cardRefundChoice})
			button.addActionListener(event -> update());
		voucherCode.getDocument().addDocumentListener(new DocumentListener() {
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
		partial.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent event) {
				if (!changingAmount)
					update();
			}
			public void removeUpdate(DocumentEvent event) {
				if (!changingAmount)
					update();
			}
			public void changedUpdate(DocumentEvent event) {
				if (!changingAmount)
					update();
			}
		});
		cashGiven.getDocument().addDocumentListener(new DocumentListener() {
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
		confirm.addActionListener(event -> save());
		JPanel paymentReview = new JPanel(new BorderLayout(0, 4));
		paymentReview.add(summaryRow(text("remainingLabel"), remaining, false), BorderLayout.NORTH);
		paymentReview.add(stagedSummary, BorderLayout.CENTER);
		JPanel splitActions = new JPanel(new GridLayout(1, 2, 4, 0));
		for (JButton action : new JButton[]{addPart, undoPart}) {
			Dimension preferred = action.getPreferredSize();
			action.setPreferredSize(new Dimension(preferred.width, Math.max(48, preferred.height)));
			splitActions.add(action);
		}
		GridBagConstraints splitPosition = new GridBagConstraints();
		splitPosition.anchor = GridBagConstraints.EAST;
		heading.add(splitActions, splitPosition);
		footer.add(paymentReview, BorderLayout.NORTH);
		addPart.addActionListener(event -> stagePayment());
		undoPart.addActionListener(event -> undoPayment());
		// Enter remains available to table editors; confirmation is always explicit.
		update();
		setActiveAmount(partial);
		if (showItems) {
			// Reserve the payment column once, independently of the current selection
			// and of the width-dependent wrapped item list. Extra space goes to items.
			int tenderWidth = Math.max(tenderColumn.getPreferredSize().width,
					Math.max(received.getPreferredSize().width, voucherEntry.getPreferredSize().width));
			int width = Math.max(keys.getPreferredSize().width + 12 + tenderWidth,
					Math.max(shortcuts.getPreferredSize().width,
							Math.max(excessPanel.getPreferredSize().width, footer.getPreferredSize().width)));
			paymentArea.setPreferredSize(new Dimension(width, paymentArea.getPreferredSize().height));
		}
	}
	public CustomerVisit.Result getResult() {
		return result;
	}
	public String getCompletionMessage() {
		return completionMessage;
	}

	private BigDecimal stagedTotal() {
		return stagedPayments.stream().map(CustomerVisit.CollectionPart::amount).reduce(BigDecimal.ZERO,
				BigDecimal::add);
	}

	private CustomerVisit.CollectionPart currentPart() {
		String tender = cash.isSelected()
				? "cash"
				: card.isSelected()
						? "magcard"
						: paperVoucher.isSelected() ? "paperin" : com.openbravo.pos.payment.ExternalVoucher.PAYMENT;
		BigDecimal given = cash.isSelected() && !cashGiven.getText().isBlank()
				? number(cashGiven.getText())
				: collectAmount;
		return new CustomerVisit.CollectionPart(tender, collectAmount, given, externalVoucherName,
				voucherCode.getText());
	}

	private java.util.List<CustomerVisit.CollectionPart> collectionParts() {
		var parts = new ArrayList<>(stagedPayments);
		if (collectAmount != null && collectAmount.signum() > 0)
			parts.add(currentPart());
		return parts;
	}

	private boolean validateVouchers() {
		try {
			var totals = new java.util.TreeMap<String, BigDecimal>();
			for (var part : collectionParts())
				if ("paperin".equals(part.tender()))
					totals.merge(part.voucherCode().trim().toUpperCase(java.util.Locale.ROOT), part.amount(),
							BigDecimal::add);
			for (var entry : totals.entrySet()) {
				var voucher = app.getBean(DataLogicSales.class).findGiftVoucher(entry.getKey());
				if (voucher == null || CustomerAccount.money(voucher.getBalance()).compareTo(entry.getValue()) < 0) {
					error.setText("<html>"
							+ (voucher == null
									? AppLocal.getIntString("message.vouchernotfound")
									: AppLocal.getIntString("label.voucherbalance") + ": "
											+ CustomerAccountPrint.amount(CustomerAccount.money(voucher.getBalance())))
							+ "</html>");
					error.setVisible(true);
					return false;
				}
			}
			return true;
		} catch (BasicException exception) {
			error.setText(AppLocal.getIntString("message.voucherreaderror"));
			error.setVisible(true);
			return false;
		}
	}

	private void stagePayment() {
		update();
		if (!confirm.isEnabled() || collectAmount == null || collectAmount.signum() <= 0 || !validateVouchers())
			return;
		stagedPayments.add(currentPart());
		voucherCode.setText("");
		cashGiven.setText("");
		var user = app.getAppUserView().getUser();
		if (user.hasPermission("payment.cash"))
			cash.setSelected(true);
		else if (user.hasPermission("payment.magcard"))
			card.setSelected(true);
		setAmount(balanceAfterReturns().subtract(stagedTotal()).max(BigDecimal.ZERO));
	}

	private void undoPayment() {
		if (reopenRequired || result != null || stagedPayments.isEmpty())
			return;
		var part = stagedPayments.remove(stagedPayments.size() - 1);
		switch (part.tender()) {
			case "cash" -> cash.setSelected(true);
			case "magcard" -> card.setSelected(true);
			case "paperin" -> paperVoucher.setSelected(true);
			default -> externalVoucher.setSelected(true);
		}
		voucherCode.setText(part.voucherCode());
		cashGiven.setText("cash".equals(part.tender()) ? part.cashReceived().toPlainString() : "");
		setAmount(part.amount());
	}

	private static void addPaymentRow(JPanel panel, Component component, int row) {
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.gridy = row;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.anchor = GridBagConstraints.NORTHWEST;
		c.insets = new Insets(0, 0, 4, 0);
		panel.add(component, c);
	}

	private static JPanel summaryRow(String title, JLabel value, boolean prominent) {
		JPanel row = new JPanel(new BorderLayout(8, 0));
		fillSummaryRow(row, title, value, prominent);
		return row;
	}

	private static void fillSummaryRow(JPanel row, String title, JLabel value, boolean prominent) {
		JLabel label = new JLabel(title);
		value.setHorizontalAlignment(SwingConstants.RIGHT);
		if (prominent) {
			label.setFont(label.getFont().deriveFont(Font.BOLD));
			value.setFont(value.getFont().deriveFont(Font.BOLD));
		}
		row.add(label, BorderLayout.WEST);
		row.add(value, BorderLayout.EAST);
	}

	private void bindKeypadField(JTextField field) {
		field.addFocusListener(new java.awt.event.FocusAdapter() {
			@Override
			public void focusGained(java.awt.event.FocusEvent event) {
				setActiveAmount(field);
				field.selectAll();
			}
		});
		field.addMouseListener(new java.awt.event.MouseAdapter() {
			@Override
			public void mousePressed(java.awt.event.MouseEvent event) {
				setActiveAmount(field);
			}
		});
	}

	private void setActiveAmount(JTextField field) {
		activeAmount = field;
		replaceAmount = true;
		var amounts = new ArrayList<>(quantityFields);
		amounts.add(partial);
		amounts.add(cashGiven);
		for (JTextField amount : amounts)
			amount.putClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE,
					amount == field
							? "borderWidth: 2; borderColor: $Component.focusColor"
							: "borderWidth: 1; borderColor: $Component.borderColor");
	}

	private JScrollPane buildItems() {
		JPanel cards = new ItemList();
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.anchor = GridBagConstraints.NORTH;
		c.insets = new Insets(0, 0, 8, 8);
		int row = 0;
		for (var item : snapshot.items()) {
			int index = row;
			JPanel selection = new JPanel(new BorderLayout(0, 4)) {
				@Override
				public Dimension getPreferredSize() {
					Dimension size = super.getPreferredSize();
					return new Dimension(Math.max(190, size.width), Math.max(48, size.height));
				}
			};
			if (item.units() != 1) {
				JPanel quantity = new JPanel(new BorderLayout(4, 0));
				JButton minus = new JButton("−");
				JButton plus = new JButton("+");
				JLabel count = new JLabel(
						text("returnCount", "0", java.text.NumberFormat.getNumberInstance().format(item.units())),
						SwingConstants.CENTER);
				JTextField input = quantityInput(item, index, count, units -> {
				});
				for (JButton button : new JButton[]{minus, plus})
					button.setPreferredSize(new Dimension(48, 48));
				count.setFont(count.getFont().deriveFont(13f));
				java.util.function.DoubleConsumer selectQuantity = amount -> input
						.setText(Double.toString(Math.max(0, Math.min(item.units(), amount))).replace('.',
								java.text.DecimalFormatSymbols.getInstance().getDecimalSeparator()));
				minus.addActionListener(event -> selectQuantity
						.accept(Boolean.TRUE.equals(lines.getValueAt(index, 3)) ? selectedUnits(index) - 1 : 0));
				plus.addActionListener(event -> selectQuantity.accept(Boolean.TRUE.equals(lines.getValueAt(index, 3))
						? selectedUnits(index) + 1
						: Math.min(1, item.units())));
				quantity.add(minus, BorderLayout.WEST);
				quantity.add(input, BorderLayout.CENTER);
				quantity.add(plus, BorderLayout.EAST);
				JPanel quantitySelector = new JPanel(new BorderLayout(0, 4));
				quantitySelector.add(count, BorderLayout.NORTH);
				quantitySelector.add(quantity, BorderLayout.CENTER);
				selection.add(quantitySelector, BorderLayout.CENTER);
				selection.setMinimumSize(new Dimension(0, 48));
			} else {
				JToggleButton keeps = new JToggleButton(text("keeps"), true);
				JToggleButton returns = new JToggleButton(text("comesBack"));
				group(keeps, returns);
				for (JToggleButton choice : new JToggleButton[]{keeps, returns}) {
					choice.putClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE,
							"arc: 0; focusWidth: 0; background: $retailpos.surface100; selectedBackground: $retailpos.ink; selectedForeground: $retailpos.surface100");
					choice.setMargin(new Insets(0, 6, 0, 6));
				}
				JLabel count = new JLabel(text("returnCount", "0", "1"), SwingConstants.CENTER);
				count.setFont(count.getFont().deriveFont(13f));
				JTextField input = quantityInput(item, index, count, units -> {
					if (units > 0)
						returns.setSelected(true);
					else
						keeps.setSelected(true);
				});
				JPanel fraction = new JPanel(new BorderLayout(0, 4));
				fraction.add(count, BorderLayout.NORTH);
				fraction.add(input, BorderLayout.CENTER);
				input.setPreferredSize(new Dimension(input.getPreferredSize().width, 48));
				fraction.setVisible(false);
				keeps.addActionListener(event -> {
					input.setText("0");
					if (activeAmount == input)
						setActiveAmount(partial);
					fraction.setVisible(false);
					selection.revalidate();
				});
				returns.addActionListener(event -> {
					input.setText("1");
					fraction.setVisible(true);
					selection.revalidate();
				});
				JPanel choices = new JPanel(new GridLayout(1, 2, 0, 0)) {
					@Override
					public Dimension getPreferredSize() {
						Dimension size = super.getPreferredSize();
						return new Dimension(size.width, Math.max(48, size.height));
					}
				};
				choices.add(keeps);
				choices.add(returns);
				selection.add(choices, BorderLayout.CENTER);
				selection.add(fraction, BorderLayout.SOUTH);
			}
			// Intentional compact, joined selector; keep 48 px touch height.
			JPanel cardPanel = new ItemCard(item.name(),
					"#" + item.sale() + " · " + CustomerAccountPrint.amount(CustomerAccount.money(item.unitPrice())),
					selection);
			c.gridy = row++;
			cards.add(cardPanel, c);
		}
		c.gridy = row;
		c.weighty = 1;
		cards.add(new JPanel(), c);
		JScrollPane scroll = new JScrollPane(cards, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
				ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setMinimumSize(new Dimension(0, 0));
		scroll.setBorder(null);
		return scroll;
	}

	private JTextField quantityInput(CustomerVisit.Item item, int index, JLabel count,
			java.util.function.DoubleConsumer selected) {
		JTextField input = new JTextField("0", 4);
		input.setHorizontalAlignment(JTextField.CENTER);
		input.setToolTipText(text("quantity"));
		input.getAccessibleContext().setAccessibleName(text("quantity") + ": " + item.name());
		quantityFields.add(input);
		bindKeypadField(input);
		input.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent event) {
				select();
			}
			public void removeUpdate(DocumentEvent event) {
				select();
			}
			public void changedUpdate(DocumentEvent event) {
				select();
			}
			private void select() {
				String entered = input.getText();
				try {
					double units = number(entered).doubleValue();
					if (units != 0)
						units = CustomerVisit.returnUnits(units, item.units());
					count.setText(text("returnCount", java.text.NumberFormat.getNumberInstance().format(units),
							java.text.NumberFormat.getNumberInstance().format(item.units())));
					lines.setValueAt(Double.toString(units == 0 ? item.units() : units), index, 4);
					lines.setValueAt(units > 0, index, 3);
					selected.accept(units);
				} catch (IllegalArgumentException exception) {
					lines.setValueAt(entered, index, 4);
					lines.setValueAt(true, index, 3);
				}
			}
		});
		return input;
	}

	private double selectedUnits(int row) {
		try {
			return number(lines.getValueAt(row, 4).toString()).doubleValue();
		} catch (IllegalArgumentException exception) {
			return 0;
		}
	}

	private static final class ItemList extends JPanel implements Scrollable {
		private ItemList() {
			super(new GridBagLayout());
		}
		public Dimension getPreferredScrollableViewportSize() {
			return getPreferredSize();
		}
		public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
			return 48;
		}
		public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
			return Math.max(48, visible.height - 48);
		}
		public boolean getScrollableTracksViewportWidth() {
			return true;
		}
		public boolean getScrollableTracksViewportHeight() {
			return false;
		}
	}

	private static final class ItemCard extends JPanel {
		private final JTextArea name = new JTextArea();
		private final JTextArea nameMeasure = new JTextArea();
		private final JLabel reference;
		private final JComponent selector;

		private ItemCard(String title, String receipt, JComponent selector) {
			super(new BorderLayout(8, 0));
			this.selector = selector;
			setBorder(BorderFactory.createCompoundBorder(
					BorderFactory.createLineBorder(com.openbravo.pos.theme.RetailPOSColors.border()),
					BorderFactory.createEmptyBorder(8, 8, 8, 8)));
			name.setText(title);
			name.setFont(UIManager.getFont("Label.font"));
			name.setForeground(UIManager.getColor("Label.foreground"));
			name.setEditable(false);
			name.setFocusable(false);
			name.setOpaque(false);
			name.setBorder(null);
			name.setLineWrap(true);
			name.setWrapStyleWord(true);
			nameMeasure.setText(title);
			nameMeasure.setFont(name.getFont());
			nameMeasure.setBorder(null);
			nameMeasure.setLineWrap(true);
			nameMeasure.setWrapStyleWord(true);
			reference = new JLabel(receipt);
			reference.setFont(reference.getFont().deriveFont(13f));
			JPanel labels = new JPanel(new BorderLayout(0, 4));
			labels.add(name, BorderLayout.CENTER);
			labels.add(reference, BorderLayout.SOUTH);
			add(labels, BorderLayout.CENTER);
			JPanel controls = new JPanel(new GridBagLayout());
			controls.add(selector);
			add(controls, BorderLayout.EAST);
		}

		@Override
		public Dimension getPreferredSize() {
			if (selector == null)
				return super.getPreferredSize();
			Insets insets = getInsets();
			int width = getParent() != null && getParent().getWidth() > 0
					? getParent().getWidth() - 8
					: selector.getPreferredSize().width + name.getFontMetrics(name.getFont()).stringWidth("WWWWWW")
							+ insets.left + insets.right + 8;
			int textWidth = Math.max(1, width - insets.left - insets.right - selector.getPreferredSize().width - 8);
			// Measure with Swing's own wrapping rules without resizing the displayed
			// text area while the parent is calculating its preferred height.
			nameMeasure.setFont(name.getFont());
			nameMeasure.setSize(textWidth, Short.MAX_VALUE);
			int labelsHeight = nameMeasure.getPreferredSize().height + 4 + reference.getPreferredSize().height;
			return new Dimension(width, insets.top + insets.bottom
					+ Math.max(selector.getPreferredSize().height, Math.max(48, labelsHeight)));
		}
	}

	private BigDecimal balanceAfterReturns() {
		return snapshot.payable().subtract(quotedValue == null ? BigDecimal.ZERO : quotedValue).max(BigDecimal.ZERO);
	}

	private void setAmount(BigDecimal amount) {
		changingAmount = true;
		partial.setText(amount.setScale(2).toPlainString().replace('.',
				java.text.DecimalFormatSymbols.getInstance().getDecimalSeparator()));
		changingAmount = false;
		setActiveAmount(partial);
		update();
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
		addPart.setEnabled(false);
		undoPart.setEnabled(!reopenRequired && result == null && !stagedPayments.isEmpty());
		if (reopenRequired) {
			confirm.setEnabled(false);
			error.setText(failedSettlementMessage());
			error.setVisible(true);
			return;
		}
		if (result != null) {
			confirm.setEnabled(false);
			return;
		}
		try {
			var selected = selections();
			if (!selected.equals(quotedSelections)) {
				quotedValue = visit.quoteReturns(snapshot, selected);
				quotedSelections = selected;
			}
			BigDecimal value = quotedValue;
			BigDecimal after = snapshot.payable().subtract(value).max(BigDecimal.ZERO);
			BigDecimal available = after.subtract(stagedTotal()).max(BigDecimal.ZERO);
			returned.setText(CustomerAccountPrint.amount(value));
			balance.setText(CustomerAccountPrint.amount(after));
			returnedRow.setVisible(canReturn() && value.signum() > 0);
			balanceRow.setVisible(canReturn() && value.signum() > 0);
			shortcuts.setVisible(!selected.isEmpty() && after.signum() > 0);
			excessPanel.setVisible(value.compareTo(snapshot.payable()) > 0);
			excessValue.setText(CustomerAccountPrint.amount(value.subtract(snapshot.payable()).max(BigDecimal.ZERO)));
			if (previousBalance == null || !previousBalance.equals(after)) {
				changingAmount = true;
				partial.setText(available.setScale(2).toPlainString().replace('.',
						java.text.DecimalFormatSymbols.getInstance().getDecimalSeparator()));
				changingAmount = false;
				previousBalance = after;
			}
			collectAmount = number(partial.getText());
			if (collectAmount.signum() < 0 || collectAmount.scale() > 2 || collectAmount.compareTo(available) > 0
					|| stagedTotal().compareTo(after) > 0)
				throw new IllegalArgumentException();
			BigDecimal totalCollection = stagedTotal().add(collectAmount);
			collect.setText(text("collect") + ": " + CustomerAccountPrint.amount(collectAmount));
			BigDecimal given = collectAmount.signum() == 0
					? BigDecimal.ZERO
					: cash.isSelected() && !cashGiven.getText().isBlank() ? number(cashGiven.getText()) : collectAmount;
			cashGiven.setEnabled(cash.isSelected() && collectAmount.signum() > 0);
			if (given.signum() < 0 || given.scale() > 2)
				throw new IllegalArgumentException();
			boolean insufficientCash = cash.isSelected() && given.compareTo(collectAmount) < 0;
			BigDecimal totalChange = stagedPayments.stream().filter(part -> "cash".equals(part.tender()))
					.map(part -> part.cashReceived().subtract(part.amount())).reduce(BigDecimal.ZERO, BigDecimal::add);
			if (cash.isSelected())
				totalChange = totalChange.add(given.subtract(collectAmount).max(BigDecimal.ZERO));
			change.setText(CustomerAccountPrint.amount(totalChange));
			change.setVisible(totalChange.signum() > 0 || cash.isSelected() && collectAmount.signum() > 0);
			change.getParent().setVisible(change.isVisible());
			receivedVisibility();
			if (collectAmount.compareTo(after) == 0)
				full.setSelected(true);
			else if (collectAmount.signum() == 0)
				nothing.setSelected(true);
			else
				partialChoice.setSelected(true);
			cardCollection = stagedPayments.stream().filter(part -> "magcard".equals(part.tender()))
					.map(CustomerVisit.CollectionPart::amount)
					.reduce(card.isSelected() ? collectAmount : BigDecimal.ZERO, BigDecimal::add);
			cardRefund = cardRefundChoice.isSelected()
					? value.subtract(snapshot.payable()).max(BigDecimal.ZERO)
					: BigDecimal.ZERO;
			cardHandoff.setVisible(cardCollection.signum() > 0 || cardRefund.signum() > 0);
			cardHandoff.setText("<html>"
					+ java.text.MessageFormat.format(text("cardpending").split("<br>", 2)[0],
							CustomerAccountPrint.amount(cardCollection), CustomerAccountPrint.amount(cardRefund))
					+ "</html>");
			cardHandoff.setToolTipText("<html>" + java.text.MessageFormat.format(text("cardpending"),
					CustomerAccountPrint.amount(cardCollection), CustomerAccountPrint.amount(cardRefund)) + "</html>");
			remaining.setText(CustomerAccountPrint.amount(after.subtract(totalCollection)));
			var grouped = new java.util.LinkedHashMap<String, BigDecimal>();
			for (var part : stagedPayments)
				grouped.merge(part.tender(), part.amount(), BigDecimal::add);
			StringBuilder summary = new StringBuilder("<html>");
			int column = 0;
			for (var entry : grouped.entrySet()) {
				if (column++ > 0)
					summary.append(column % 2 == 0 ? "&nbsp;&nbsp;" : "<br>");
				summary.append(switch (entry.getKey()) {
					case "cash" -> text("cash");
					case "magcard" -> text("card");
					case "paperin" -> AppLocal.getIntString("tab.paper");
					default -> AppLocal.getIntString("tab.externalvoucher");
				}).append(": ").append(CustomerAccountPrint.amount(entry.getValue()));
			}
			stagedSummary.setText(summary.append("</html>").toString());
			stagedSummary.setVisible(!stagedPayments.isEmpty());
			confirm.setText(selected.isEmpty()
					? text("collectAction", CustomerAccountPrint.amount(totalCollection))
					: totalCollection.signum() == 0
							? text("returnAction")
							: text("confirmAction", CustomerAccountPrint.amount(totalCollection)));
			String blocked = blockReason();
			if (blocked == null && insufficientCash)
				blocked = text("cashShort");
			if (blocked == null && !allowedTenders())
				blocked = text("blockedTender");
			if (blocked == null && !selected.isEmpty() && !canReturn())
				blocked = text("collectonly");
			if (blocked == null && selected.isEmpty() && totalCollection.signum() == 0)
				blocked = text("blockedEmpty");
			voucherEntry.setVisible(paperVoucher.isSelected() && collectAmount.signum() > 0);
			if (blocked == null && paperVoucher.isSelected() && collectAmount.signum() > 0
					&& voucherCode.getText().isBlank())
				blocked = AppLocal.getIntString("message.voucherentercode");
			confirm.setEnabled(blocked == null);
			addPart.setEnabled(blocked == null && collectAmount.signum() > 0);
			error.setText(blocked == null ? " " : "<html>" + blocked + "</html>");
			error.setVisible(blocked != null);
		} catch (IllegalArgumentException | BasicException exception) {
			collectAmount = null;
			confirm.setEnabled(false);
			error.setText(text("invalid"));
			error.setVisible(true);
		}
	}
	private void receivedVisibility() {
		boolean visible = cash.isSelected() && collectAmount != null && collectAmount.signum() > 0;
		received.setVisible(visible);
		if (!visible && activeAmount == cashGiven)
			setActiveAmount(partial);
	}
	private void save() {
		if (table.isEditing() && !table.getCellEditor().stopCellEditing())
			return;
		update();
		if (!confirm.isEnabled() || collectAmount == null)
			return;
		if (!canCollect() || !allowedTenders() || (!selections().isEmpty() && !canReturn()))
			return;
		if (!validateVouchers())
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
					completedCard = null;
					back.run();
				}
				return;
			}
			UserInfo user = app.getAppUserView().getUser().getTicketUserInfo();
			if (user == null)
				user = app.getAppUserView().getUser().getSelectedTicketUser();
			String excessTender = voucherRefund.isSelected()
					? "paperout"
					: cashRefund.isSelected() ? "cashrefund" : "magcardrefund";
			var parts = collectionParts();
			externalVoucherAttempt = parts.stream()
					.anyMatch(part -> com.openbravo.pos.payment.ExternalVoucher.PAYMENT.equals(part.tender()));
			result = visit.settle(customer.getId(), snapshot, selections(), quotedValue, parts, excessTender, user,
					app.getActiveCashIndex(), app.getInventoryLocation(), app.getProperties().getHost());
			confirm.setEnabled(false);
			completionMessage = text("saved");
			if (result.cash() != null)
				result.cash().applyTo(app);
			printSaved();
			changed.run();
			back.run();
		} catch (BasicException | RuntimeException exception) {
			if (result == null) {
				reopenRequired = true;
				confirm.setEnabled(false);
				addPart.setEnabled(false);
				undoPart.setEnabled(false);
				com.openbravo.pos.payment.CardPaymentRecovery.cleanFailedSession(app.getSession());
			}
			java.util.logging.Logger.getLogger(CustomerVisitPanel.class.getName()).log(java.util.logging.Level.WARNING,
					"event=customer_visit_save_failed persisted=" + (result != null), exception);
			if (result != null) {
				completionMessage = text("savederror");
				error.setText("<html>" + text("savederror") + "</html>");
				error.setVisible(true);
			} else if (completedCard != null) {
				completedCard.reconcile(this);
				completedCard = null;
				error.setText(failedSettlementMessage());
				error.setVisible(true);
			} else {
				error.setText(failedSettlementMessage());
				error.setVisible(true);
			}
			changed.run();
		}
	}
	private String failedSettlementMessage() {
		return "<html>" + text("changed") + (externalVoucherAttempt ? "<br>" + text("externalReconcile") : "")
				+ "</html>";
	}
	private void printSaved() {
		java.util.List<String> failed = new java.util.ArrayList<>();
		for (com.openbravo.pos.ticket.TicketInfo refund : result.refunds()) {
			try {
				var system = app.getBean(DataLogicSystem.class);
				var script = com.openbravo.pos.scripting.ScriptFactory
						.getScriptEngine(com.openbravo.pos.scripting.ScriptFactory.VELOCITY);
				script.put("ticket", refund);
				new com.openbravo.pos.printer.TicketParser(app.getDeviceTicket(), system)
						.printTicket(script.eval(system.getResourceAsXML("Printer.Ticket")).toString());
			} catch (Exception exception) {
				failed.add(Integer.toString(refund.getTicketId()));
			}
		}
		if (result.collection() != null) {
			try {
				var account = CustomerAccount.load(app.getSession(), customer);
				new com.openbravo.pos.printer.TicketParser(app.getDeviceTicket(), app.getBean(DataLogicSystem.class))
						.printTicket(CustomerAccountPrint.document(customer, account, result.collection()));
			} catch (Exception exception) {
				failed.add(Integer.toString(result.collection().getTicketId()));
			}
		}
		if (!failed.isEmpty()) {
			completionMessage = text("printerror") + " " + String.join(", ", failed);
			error.setText(completionMessage);
		}
	}
	private static BigDecimal number(String value) {
		return new BigDecimal(value.trim().replace(',', '.'));
	}
	private boolean canCollect() {
		return blockReason() == null;
	}
	static boolean hasTicketAuthority(AppView app) {
		var user = app.getAppUserView().getUser();
		return user.hasPermission(com.openbravo.pos.sales.JPanelTicketSales.class.getName())
				|| user.hasPermission(com.openbravo.pos.sales.JPanelTicketEdits.class.getName())
						&& (user.hasPermission("sales.EditTicket") || user.hasPermission("sales.RefundTicket"));
	}
	private String blockReason() {
		var user = app.getAppUserView().getUser();
		if (!hasTicketAuthority(app))
			return text("blockedPermission");
		if (user.getTicketUserInfo() == null && user.getSelectedTicketUser() == null)
			return text("blockedSeller");
		if (user.isAdministrationMode())
			return text("blockedAdministration");
		// A till session is opened transactionally by DataLogicSales on the first
		// operation; null here is a valid, not-yet-open till, not a denial.
		return null;
	}
	private boolean allowedTenders() {
		var user = app.getAppUserView().getUser();
		String refundPermission = voucherRefund.isSelected()
				? "refund.paper"
				: cashRefund.isSelected() ? "refund.cash" : "refund.magcard";
		return collectionParts().stream().allMatch(part -> user.hasPermission(switch (part.tender()) {
			case "cash" -> "payment.cash";
			case "magcard" -> "payment.magcard";
			case "paperin" -> "payment.paper";
			default -> "payment.externalvoucher";
		})) && (quotedValue.compareTo(snapshot.payable()) <= 0 || user.hasPermission(refundPermission));
	}
	private static void group(JToggleButton... buttons) {
		ButtonGroup group = new ButtonGroup();
		for (JToggleButton button : buttons) {
			button.putClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE,
					"selectedBackground: $retailpos.surface200; selectedForeground: $retailpos.ink");
			group.add(button);
			button.getModel().addChangeListener(event -> updateChoiceTooltip(button));
			updateChoiceTooltip(button);
		}
	}
	private static void updateChoiceTooltip(JToggleButton button) {
		String choice = text(button.isSelected() ? "selectedChoice" : "chooseChoice");
		Object help = button.getClientProperty("choiceHelp");
		button.setToolTipText(help == null ? choice : "<html>" + choice + "<br>" + help + "</html>");
	}

	private static void setTenderIcon(JToggleButton button, Icon tender) {
		Icon artwork = new TenderIcon(tender);
		button.setIcon(artwork);
		button.setSelectedIcon(artwork);
		button.setHorizontalAlignment(SwingConstants.LEADING);
		button.setHorizontalTextPosition(SwingConstants.TRAILING);
		button.setIconTextGap(8);
		button.setMargin(new Insets(0, 12, 0, 12));
	}

	/**
	 * Shared tender artwork, with an equal-width leading slot and no state mark.
	 */
	private static final class TenderIcon implements Icon {
		private final Icon tender;
		private TenderIcon(Icon tender) {
			this.tender = tender;
		}
		public int getIconWidth() {
			return Math.max(com.formdev.flatlaf.util.UIScale.scale(32), tender.getIconWidth());
		}
		public int getIconHeight() {
			return tender.getIconHeight();
		}
		public void paintIcon(Component component, Graphics graphics, int x, int y) {
			if (tender instanceof ImageIcon && !(tender instanceof com.formdev.flatlaf.extras.FlatSVGIcon)) {
				// Checkout's legacy PNG artwork is monochrome. Preserve its shape
				// while following the current theme's ink, including dark mode.
				var image = new java.awt.image.BufferedImage(tender.getIconWidth(), tender.getIconHeight(),
						java.awt.image.BufferedImage.TYPE_INT_ARGB);
				Graphics2D tint = image.createGraphics();
				tender.paintIcon(component, tint, 0, 0);
				tint.setComposite(AlphaComposite.SrcIn);
				tint.setColor(UIManager.getColor("retailpos.ink"));
				tint.fillRect(0, 0, image.getWidth(), image.getHeight());
				tint.dispose();
				graphics.drawImage(image, x, y, null);
			} else
				tender.paintIcon(component, graphics, x, y);
		}
	}
	private boolean canReturn() {
		var user = app.getAppUserView().getUser();
		return canCollect() && user.hasPermission("sales.Total") && user.hasPermission("sales.RefundTicket")
				&& user.hasPermission("com.openbravo.pos.sales.JPanelTicketEdits");
	}
	private static String text(String key, Object... args) {
		return AppLocal.getIntString("customer.visit." + key, args);
	}
}
