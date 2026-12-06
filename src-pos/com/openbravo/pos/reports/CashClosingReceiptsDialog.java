package com.openbravo.pos.reports;

import com.openbravo.data.gui.MessageInf;
import com.openbravo.pos.forms.*;
import com.openbravo.pos.printer.DeviceTicket;
import com.openbravo.pos.printer.TicketParser;
import com.openbravo.pos.scripting.ScriptEngine;
import com.openbravo.pos.scripting.ScriptFactory;
import java.awt.*;
import com.openbravo.pos.reports.CashClosingRepository.Receipt;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Read-only receipts and receipt preview, scoped by the session ID, never by
 * dates.
 */
final class CashClosingReceiptsDialog extends JDialog {
	private final AppView app;
	private final CashClosingRow session;
	private final DefaultTableModel model = new DefaultTableModel(new String[]{JPanelCashClosing.text("receipts"),
			JPanelCashClosing.text("date"), JPanelCashClosing.text("net")}, 0) {
		@Override
		public boolean isCellEditable(int row, int column) {
			return false;
		}
	};
	private final JTable table = new JTable(model);
	private final JLabel status = new JLabel(JPanelCashClosing.text("loading"));
	private final DeviceTicket preview = new DeviceTicket();
	private List<Receipt> receipts = List.of();
	private int generation;

	private CashClosingReceiptsDialog(Component parent, AppView app, CashClosingRow session) {
		super(SwingUtilities.getWindowAncestor(parent),
				session.getHost() + " · " + JPanelCashClosing.sessionName(session),
				Dialog.ModalityType.APPLICATION_MODAL);
		this.app = app;
		this.session = session;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		table.setRowHeight(48);
		table.setFont(com.openbravo.pos.theme.RetailPOSTheme.MANROPE_MEDIUM.deriveFont(14f));
		table.getColumnModel().getColumn(2).setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
			@Override
			public Component getTableCellRendererComponent(JTable source, Object value, boolean selected, boolean focus,
					int row, int column) {
				Component cell = super.getTableCellRendererComponent(source, value, selected, focus, row, column);
				cell.setFont(com.openbravo.pos.theme.RetailPOSTheme.PLEX_MONO_REGULAR.deriveFont(14f));
				setHorizontalAlignment(SwingConstants.RIGHT);
				return cell;
			}
		});
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		table.getTableHeader().setReorderingAllowed(false);
		table.getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting())
				loadPreview();
		});
		JPanel content = new JPanel(new BorderLayout(12, 12));
		content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		content.add(status, BorderLayout.NORTH);
		JScrollPane list = new JScrollPane(table);
		list.setPreferredSize(new Dimension(420, 400));
		JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, list,
				preview.getDevicePrinter("1").getPrinterComponent());
		split.setResizeWeight(0.5);
		content.add(split, BorderLayout.CENTER);
		JButton close = JPanelCashClosing.button("close");
		close.addActionListener(e -> dispose());
		JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		footer.add(close);
		content.add(footer, BorderLayout.SOUTH);
		setContentPane(content);
		getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
				JComponent.WHEN_IN_FOCUSED_WINDOW);
		pack();
		Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
		setSize(Math.min(getWidth(), screen.width - 80), Math.min(getHeight(), screen.height - 80));
		setLocationRelativeTo(parent);
		load();
	}

	private void load() {
		new SwingWorker<List<Receipt>, Void>() {
			@Override
			protected List<Receipt> doInBackground() throws Exception {
				synchronized (app.getSession()) {
					return new CashClosingRepository().loadReceipts(app.getSession().getConnection(),
							session.getMoney());
				}
			}
			@Override
			protected void done() {
				if (!isDisplayable())
					return;
				try {
					receipts = get();
					for (Receipt receipt : receipts)
						model.addRow(new Object[]{
								receipt.number()
										+ (receipt.type() == 1 ? " · " + JPanelCashClosing.text("refunds") : ""),
								JPanelCashClosing.timestamp(receipt.date()), JPanelCashClosing.money(receipt.total())});
					status.setText(receipts.isEmpty()
							? JPanelCashClosing.text("noReceipts")
							: JPanelCashClosing.text("viewReceipts"));
					if (!receipts.isEmpty())
						table.setRowSelectionInterval(0, 0);
				} catch (Exception e) {
					failed(e);
				}
			}
		}.execute();
	}

	private void loadPreview() {
		int selected = table.getSelectedRow();
		int request = ++generation;
		preview.getDevicePrinter("1").reset();
		if (selected < 0)
			return;
		Receipt receipt = receipts.get(selected);
		new SwingWorker<String, Void>() {
			@Override
			protected String doInBackground() throws Exception {
				synchronized (app.getSession()) {
					var ticket = app.getBean(DataLogicSales.class).loadTicket(receipt.type(), receipt.number());
					ScriptEngine script = ScriptFactory.getScriptEngine(ScriptFactory.VELOCITY);
					script.put("ticket", ticket);
					String template = app.getBean(DataLogicSystem.class).getResourceAsXML("Printer.TicketPreview");
					if (template == null)
						throw new IllegalStateException("Missing receipt preview resource");
					return script.eval(template).toString();
				}
			}
			@Override
			protected void done() {
				if (request != generation || !isDisplayable())
					return;
				try {
					renderPreview(get());
				} catch (Exception e) {
					failed(e);
				}
			}
		}.execute();
	}

	private void renderPreview(String document) {
		try {
			new TicketParser(preview, app.getBean(DataLogicSystem.class)).printTicket(document);
			status.setText(JPanelCashClosing.text("viewReceipts"));
		} catch (Exception e) {
			failed(e);
		}
	}

	private void failed(Exception e) {
		status.setText(AppLocal.getIntString("message.cannotloadreport"));
		new MessageInf(MessageInf.SGN_WARNING, status.getText(), e).show(this);
	}

	static void show(Component parent, AppView app, CashClosingRow row) {
		new CashClosingReceiptsDialog(parent, app, row).setVisible(true);
	}
}
