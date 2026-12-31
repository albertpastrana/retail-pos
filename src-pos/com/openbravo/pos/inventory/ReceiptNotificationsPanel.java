package com.openbravo.pos.inventory;

import com.openbravo.basic.BasicException;
import com.openbravo.pos.customers.CustomerWhatsApp;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.AppView;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Window;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Post-receipt worklist. Browser handoff and recording notification are
 * separate.
 */
final class ReceiptNotificationsPanel extends JPanel {
	@FunctionalInterface
	interface MessageLoader {
		String load() throws Exception;
	}

	private final DataLogicReplenishment data;
	private final List<String> ids;
	private final String user;
	private final MessageLoader message;
	private final BiConsumer<String, String> opener;
	private final List<List<ReplenishmentEntry>> groups = new ArrayList<>();
	private final DefaultTableModel model = new DefaultTableModel(new String[]{tr("Replenishment.CustomerColumn"),
			tr("pickup.receipt.phone"), tr("pickup.receipt.orders"), tr("Replenishment.Status")}, 0) {
		@Override
		public boolean isCellEditable(int row, int column) {
			return false;
		}
	};
	private final JTable table = new JTable(model);
	private final JTextArea details = new JTextArea(4, 36);
	private final JTextArea feedback = new JTextArea(2, 36);
	private final JButton whatsapp = new JButton(tr("customer.whatsapp.open"));
	private final JButton notify = new JButton(tr("Replenishment.MarkNotified"));
	private final JButton close = new JButton(tr("Button.Close"));

	ReceiptNotificationsPanel(DataLogicReplenishment data, List<String> ids, String user, MessageLoader message,
			BiConsumer<String, String> opener) throws BasicException {
		super(new BorderLayout(12, 12));
		this.data = data;
		this.ids = List.copyOf(ids);
		this.user = user;
		this.message = message;
		this.opener = opener;
		setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		JTextArea intro = textArea(tr("pickup.receipt.intro"));
		add(intro, BorderLayout.NORTH);
		table.setName("pickup.receipt.customers");
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		table.setRowHeight(Math.max(com.formdev.flatlaf.util.UIScale.scale(48), table.getRowHeight()));
		table.setPreferredScrollableViewportSize(
				new Dimension(table.getPreferredSize().width, table.getRowHeight() * 4));
		table.getSelectionModel().addListSelectionListener(event -> showSelection());
		JScrollPane scroll = new JScrollPane(table);
		scroll.setColumnHeaderView(table.getTableHeader());
		scroll.setMinimumSize(new Dimension(0, table.getRowHeight() * 2));
		JPanel centre = new JPanel(new BorderLayout(8, 8));
		centre.add(scroll, BorderLayout.CENTER);
		details.setName("pickup.receipt.details");
		configureText(details);
		centre.add(new JScrollPane(details), BorderLayout.SOUTH);
		add(centre, BorderLayout.CENTER);
		JPanel footer = new JPanel(new BorderLayout(8, 8));
		configureText(feedback);
		feedback.setName("pickup.receipt.feedback");
		feedback.setText(tr("pickup.receipt.help"));
		footer.add(feedback, BorderLayout.NORTH);
		JPanel actions = new JPanel(new GridLayout(0, 1, 0, 8));
		for (JButton button : new JButton[]{whatsapp, notify, close}) {
			com.openbravo.pos.theme.RetailPOSTheme.touchHeight(button, 48);
			button.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "pressed");
			button.getInputMap().put(KeyStroke.getKeyStroke("released ENTER"), "released");
			actions.add(button);
		}
		whatsapp.setName("pickup.receipt.whatsapp");
		notify.setName("pickup.receipt.notify");
		close.setName("pickup.receipt.close");
		whatsapp.addActionListener(event -> openWhatsApp());
		notify.addActionListener(event -> markNotified());
		close.addActionListener(event -> {
			Window window = SwingUtilities.getWindowAncestor(this);
			if (window != null)
				window.dispose();
		});
		getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ESCAPE"), "close");
		getActionMap().put("close", new AbstractAction() {
			public void actionPerformed(java.awt.event.ActionEvent event) {
				close.doClick();
			}
		});
		footer.add(actions, BorderLayout.CENTER);
		add(footer, BorderLayout.SOUTH);
		reload(null);
	}

	static void show(Component parent, AppView app, List<String> ids) {
		try {
			DataLogicReplenishment data = app.getBean(DataLogicReplenishment.class);
			ReceiptNotificationsPanel panel = new ReceiptNotificationsPanel(data, ids,
					app.getAppUserView().getUser().getId(),
					() -> PickupMessageSettings.load(app.getSession().getConnection()),
					(phone, text) -> CustomerWhatsApp.open(parent, phone, text));
			JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), tr("pickup.receipt.title"),
					java.awt.Dialog.ModalityType.APPLICATION_MODAL);
			dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
			dialog.setContentPane(panel);
			dialog.pack();
			// Content-derived size, bounded by the current screen's usable area.
			java.awt.Rectangle bounds = parent.getGraphicsConfiguration().getBounds();
			java.awt.Insets insets = java.awt.Toolkit.getDefaultToolkit()
					.getScreenInsets(parent.getGraphicsConfiguration());
			dialog.setSize(Math.min(dialog.getWidth(), bounds.width - insets.left - insets.right),
					Math.min(dialog.getHeight(), bounds.height - insets.top - insets.bottom));
			dialog.setLocationRelativeTo(parent);
			SwingUtilities.invokeLater(panel.table::requestFocusInWindow);
			dialog.setVisible(true);
		} catch (Exception ex) {
			// Stock is already committed: never invite the operator to post it again.
			JOptionPane.showMessageDialog(parent, tr("pickup.receipt.loadFailed"), tr("pickup.receipt.title"),
					JOptionPane.WARNING_MESSAGE);
		}
	}

	private void reload(String customer) throws BasicException {
		List<ReplenishmentEntry> entries = data.receivedCustomerOrders(ids);
		Map<String, List<ReplenishmentEntry>> byCustomer = new LinkedHashMap<>();
		for (ReplenishmentEntry entry : entries)
			byCustomer.computeIfAbsent(entry.customerId, ignored -> new ArrayList<>()).add(entry);
		groups.clear();
		model.setRowCount(0);
		for (List<ReplenishmentEntry> group : byCustomer.values()) {
			groups.add(group);
			ReplenishmentEntry first = group.get(0);
			long pending = group.stream().filter(entry -> entry.notifiedAt == null).count();
			model.addRow(new Object[]{first.customerName,
					first.customerPhone == null || first.customerPhone.isBlank()
							? tr("pickup.receipt.noPhone")
							: first.customerPhone,
					group.size(),
					pending == 0 ? tr("Replenishment.Notified") : tr("Replenishment.AwaitingNotification")});
		}
		int tableWidth = 0;
		for (int column = 0; column < model.getColumnCount(); column++) {
			int width = table.getFontMetrics(table.getFont()).stringWidth(model.getColumnName(column));
			for (int row = 0; row < model.getRowCount(); row++)
				width = Math.max(width, table.getFontMetrics(table.getFont())
						.stringWidth(String.valueOf(model.getValueAt(row, column))));
			width += 24;
			table.getColumnModel().getColumn(column).setPreferredWidth(width);
			tableWidth += width;
		}
		table.setPreferredScrollableViewportSize(new Dimension(tableWidth, table.getRowHeight() * 4));
		if (!groups.isEmpty()) {
			int row = 0;
			for (int i = 0; i < groups.size(); i++)
				if (groups.get(i).get(0).customerId.equals(customer))
					row = i;
			table.setRowSelectionInterval(row, row);
		}
		showSelection();
	}

	private List<ReplenishmentEntry> selected() {
		int row = table.getSelectedRow();
		return row < 0 || row >= groups.size() ? List.of() : groups.get(table.convertRowIndexToModel(row));
	}

	private void showSelection() {
		List<ReplenishmentEntry> group = selected();
		ReplenishmentEntry first = group.isEmpty() ? null : group.get(0);
		StringBuilder text = new StringBuilder();
		if (first != null && CustomerWhatsApp.linkFor(first.customerPhone) == null)
			text.append(tr("pickup.receipt.missingPhone")).append("\n\n");
		for (ReplenishmentEntry entry : group) {
			text.append(entry.quantity).append(" × ").append(entry.displayName());
			if (entry.notifiedAt != null)
				text.append(" — ")
						.append(String.format(tr("Replenishment.NotificationDetails"),
								new SimpleDateFormat("dd/MM/yy HH:mm").format(entry.notifiedAt),
								entry.notifierName == null ? tr("Replenishment.UnknownNotifier") : entry.notifierName));
			text.append('\n');
		}
		details.setText(group.isEmpty() ? tr("pickup.receipt.empty") : text.toString());
		details.setCaretPosition(0);
		whatsapp.setEnabled(first != null && CustomerWhatsApp.linkFor(first.customerPhone) != null);
		whatsapp.setToolTipText(whatsapp.isEnabled() ? tr("pickup.receipt.help") : tr("pickup.receipt.missingPhone"));
		notify.setEnabled(group.stream().anyMatch(entry -> entry.notifiedAt == null));
	}

	private void openWhatsApp() {
		List<ReplenishmentEntry> group = selected();
		if (group.isEmpty())
			return;
		String customer = group.get(0).customerId;
		try {
			reload(customer);
			group = selected();
			if (group.isEmpty() || !customer.equals(group.get(0).customerId)) {
				feedback.setText(tr("Replenishment.NotificationChanged"));
				return;
			}
			String phone = group.get(0).customerPhone;
			if (CustomerWhatsApp.linkFor(phone) == null) {
				feedback.setText(tr("pickup.receipt.missingPhone"));
				return;
			}
			opener.accept(phone, message.load());
			feedback.setText(tr("pickup.receipt.confirmHelp"));
		} catch (Exception ex) {
			feedback.setText(tr("pickup.receipt.messageFailed"));
		}
	}

	private void markNotified() {
		List<ReplenishmentEntry> group = selected();
		if (group.isEmpty())
			return;
		String customer = group.get(0).customerId;
		try {
			data.notifyCustomerOrders(group.stream().filter(entry -> entry.notifiedAt == null).toList(), user);
			feedback.setText(tr("pickup.receipt.marked"));
		} catch (BasicException ex) {
			feedback.setText(tr("Replenishment.NotificationChanged"));
		}
		try {
			reload(customer);
		} catch (BasicException ex) {
			whatsapp.setEnabled(false);
			notify.setEnabled(false);
			feedback.setText(tr("pickup.receipt.loadFailed"));
		}
	}

	private static JTextArea textArea(String text) {
		JTextArea area = new JTextArea(text);
		configureText(area);
		return area;
	}

	private static void configureText(JTextArea area) {
		area.setEditable(false);
		area.setLineWrap(true);
		area.setWrapStyleWord(true);
		area.setOpaque(false);
	}

	private static String tr(String key) {
		return AppLocal.getIntString(key);
	}
}
