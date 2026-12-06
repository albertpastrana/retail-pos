package com.openbravo.pos.reports;

import com.openbravo.basic.BasicException;
import com.openbravo.data.gui.MessageInf;
import com.openbravo.format.Formats;
import com.openbravo.pos.forms.*;
import com.openbravo.pos.panels.PaymentsModel;
import com.openbravo.pos.printer.TicketParser;
import com.openbravo.pos.scripting.ScriptEngine;
import com.openbravo.pos.scripting.ScriptFactory;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.*;
import java.text.MessageFormat;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.swing.*;

/** Closing-day session overview; database work is kept off the Swing thread. */
public final class JPanelCashClosing extends JPanel implements JPanelView, BeanFactoryApp {
	private AppView app;
	private final CashClosingRepository repository = new CashClosingRepository();
	private LocalDate start = LocalDate.now();
	private LocalDate end = start;
	private final JToggleButton[] presets = new JToggleButton[5];
	private final JButton range = button("choose");
	private final JCheckBox showEmpty = new JCheckBox(text("showEmpty"));
	private final JLabel status = caption("");
	private final JPanel summary = new Cards(4, 240);
	private final DefaultListModel<CashClosingRow> listModel = new DefaultListModel<>();
	private final JList<CashClosingRow> sessions = new JList<>(listModel);
	private final JPanel detail = new ScrollPanel();
	private List<CashClosingRow> loaded = Collections.emptyList();
	private List<CashClosingRow> visible = Collections.emptyList();
	private volatile int request;
	private volatile int detailRequest;

	public JPanelCashClosing() {
		setLayout(new BorderLayout(0, 16));
		setBackground(RetailPOSColors.surface0());
		setBorder(BorderFactory.createEmptyBorder(0, 24, 24, 24));
		JPanel controls = card();
		controls.setLayout(new BorderLayout(8, 8));
		Wrap filters = new Wrap();
		ButtonGroup group = new ButtonGroup();
		String[] keys = {"today", "yesterday", "week", "month", "choose"};
		for (int i = 0; i < keys.length; i++) {
			final int pick = i;
			JToggleButton button = new ReportPeriodSelector.PresetButton(text(keys[i]));
			button.setFont(RetailPOSTheme.MANROPE_SEMIBOLD.deriveFont(14f));
			button.setPreferredSize(new Dimension(button.getPreferredSize().width + 8, 48));
			ReportPeriodSelector.activateOnEnter(button);
			button.addActionListener(e -> choose(pick));
			group.add(button);
			filters.add(button);
			presets[i] = button;
		}
		presets[0].setSelected(true);
		range.addActionListener(e -> choose(4));
		filters.add(caption(text("closedBetween")));
		filters.add(range);
		controls.add(filters, BorderLayout.CENTER);
		showEmpty.setOpaque(false);
		showEmpty.setPreferredSize(new Dimension(showEmpty.getPreferredSize().width, 48));
		showEmpty.addActionListener(e -> refresh());
		JPanel checkboxSlot = new JPanel(new BorderLayout());
		checkboxSlot.setOpaque(false);
		checkboxSlot.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		checkboxSlot.add(showEmpty, BorderLayout.NORTH);
		controls.add(checkboxSlot, BorderLayout.LINE_END);
		status.setVisible(false);
		controls.add(status, BorderLayout.SOUTH);
		JPanel top = new JPanel(new BorderLayout(0, 16));
		top.setOpaque(false);
		top.add(controls, BorderLayout.NORTH);
		top.add(summary, BorderLayout.CENTER);

		sessions.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		sessions.getAccessibleContext().setAccessibleName(text("sessions"));
		sessions.setCellRenderer(new SessionRenderer());
		sessions.addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting())
				loadDetail();
		});
		JScrollPane listScroll = new JScrollPane(sessions);
		listScroll.setBorder(BorderFactory.createEmptyBorder());
		JPanel left = card();
		left.setLayout(new BorderLayout(0, 12));
		left.add(heading(text("sessions")), BorderLayout.NORTH);
		left.add(listScroll, BorderLayout.CENTER);
		// The list needs room for a session label and an amount, not a fixed row
		// geometry.
		left.setMinimumSize(new Dimension(280, 180));
		left.setPreferredSize(new Dimension(340, 520));
		JScrollPane detailScroll = new JScrollPane(detail);
		detailScroll.setBorder(BorderFactory.createEmptyBorder());
		detailScroll.getVerticalScrollBar().setUnitIncrement(24);
		detailScroll.setMinimumSize(new Dimension(360, 180));
		JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, detailScroll);
		split.setResizeWeight(0.28);
		split.setBorder(BorderFactory.createEmptyBorder());
		JPanel page = new ScrollPanel();
		page.setLayout(new BorderLayout(0, 16));
		page.add(top, BorderLayout.NORTH);
		page.add(split, BorderLayout.CENTER);
		JScrollPane pageScroll = new JScrollPane(page);
		pageScroll.setBorder(BorderFactory.createEmptyBorder());
		pageScroll.getVerticalScrollBar().setUnitIncrement(24);
		add(pageScroll, BorderLayout.CENTER);
		showRange();
		showEmptyDetail(text("selectSession"));
	}

	@Override
	public void init(AppView app) {
		this.app = app;
	}
	@Override
	public Object getBean() {
		return this;
	}
	@Override
	public JComponent getComponent() {
		return this;
	}
	@Override
	public String getTitle() {
		return AppLocal.getIntString("Menu.CashClosingSummary");
	}
	@Override
	public void activate() throws BasicException {
		showEmpty.setSelected(false);
		if (activePreset < 4) {
			applyRelativePreset(activePreset);
			showRange();
		}
		loadRows();
	}
	@Override
	public boolean deactivate() {
		request++;
		detailRequest++;
		return true;
	}

	private void choose(int pick) {
		if (pick == 4) {
			LocalDate[] selection = ReportDateRangeDialog.showRange(this, start, end);
			if (selection == null) {
				presets[activePreset].setSelected(true);
				return;
			}
			start = selection[0];
			end = selection[1];
		} else {
			applyRelativePreset(pick);
		}
		activePreset = pick;
		presets[pick].setSelected(true);
		showRange();
		loadRows();
	}

	private void applyRelativePreset(int pick) {
		start = LocalDate.now();
		end = start;
		if (pick == 1) {
			start = start.minusDays(1);
			end = start;
		}
		if (pick == 2)
			start = start.minusDays(start.getDayOfWeek().getValue() - 1);
		if (pick == 3)
			start = start.withDayOfMonth(1);
	}

	private int activePreset;

	private void showRange() {
		range.setText(ReportDateRangeDialog.format(start) + " – " + ReportDateRangeDialog.format(end));
		range.setPreferredSize(null);
		range.setPreferredSize(new Dimension(range.getPreferredSize().width + 16, 48));
	}

	private void loadRows() {
		if (app == null)
			return;
		final int generation = ++request;
		detailRequest++;
		sessions.clearSelection();
		listModel.clear();
		loaded = Collections.emptyList();
		visible = loaded;
		summary.removeAll();
		summary.revalidate();
		summary.repaint();
		showEmptyDetail(text("loading"));
		setStatus(text("loading"));
		SalesSummaryParameters parameters = new SalesSummaryParameters(date(start), date(end.plusDays(1)));
		long started = ReportLog.start("cash_closing_report");
		new SwingWorker<List<CashClosingRow>, Void>() {
			@Override
			protected List<CashClosingRow> doInBackground() throws Exception {
				return ReportLog.inOperation(() -> {
					synchronized (app.getSession()) {
						if (generation != request)
							return Collections.emptyList();
						return repository.load(app.getSession().getConnection(), parameters);
					}
				});
			}
			@Override
			protected void done() {
				if (generation != request)
					return;
				try {
					loaded = get();
					refresh();
					ReportLog.success("cash_closing_report", loaded.size(), started);
				} catch (Exception e) {
					ReportLog.failure("cash_closing_report", started, e);
					setStatus(AppLocal.getIntString("message.cannotloadreport"));
					showEmptyDetail(status.getText());
					failure("message.cannotloadreport", e);
				}
			}
		}.execute();
	}

	private void refresh() {
		CashClosingRow previous = sessions.getSelectedValue();
		visible = loaded.stream().filter(row -> showEmpty.isSelected() || row.getReceiptCount() > 0).toList();
		listModel.clear();
		visible.forEach(listModel::addElement);
		showSummary();
		setStatus(visible.isEmpty() ? text("empty") : "");
		int selected = -1;
		for (int i = 0; i < visible.size(); i++) {
			if (previous != null && previous.getMoney().equals(visible.get(i).getMoney()))
				selected = i;
		}
		if (selected < 0 && !visible.isEmpty())
			selected = 0;
		if (selected >= 0)
			sessions.setSelectedIndex(selected);
		else
			showEmptyDetail(text("empty"));
	}

	private void showSummary() {
		summary.removeAll();
		List<CashClosingRow> closed = visible.stream().filter(row -> !row.isOpen()).toList();
		double net = closed.stream().mapToDouble(CashClosingRow::getNetPayments).sum();
		double refunds = closed.stream().mapToDouble(CashClosingRow::getRefunds).sum();
		int receipts = closed.stream().mapToInt(CashClosingRow::getReceiptCount).sum();
		summary.add(metric(text("net"), money(net), MessageFormat.format(text("closedCount"), closed.size()), false));
		summary.add(metric(text("receipts"), Integer.toString(receipts),
				text("average") + " " + money(receipts == 0 ? 0 : net / receipts), false));
		summary.add(metric(text("refunds"), money(refunds), text("closedOnly"), refunds != 0));
		JPanel methods = column();
		methods.setBackground(RetailPOSColors.surface100());
		methods.setOpaque(true);
		methods.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		methods.add(caption(text("methods")));
		Map<String, Double> totals = new TreeMap<>();
		closed.forEach(row -> row.getPayments()
				.forEach((method, amount) -> totals.merge(
						method.endsWith("refund") ? method.substring(0, method.length() - 6) : method, amount,
						Double::sum)));
		totals.forEach((method, amount) -> {
			if (amount != 0)
				methods.add(line(paymentName(method), money(amount) + " · " + share(amount, net), false));
		});
		if (totals.isEmpty())
			methods.add(caption(text("noPayments")));
		summary.add(methods);
		summary.revalidate();
		summary.repaint();
	}

	private void loadDetail() {
		int generation = ++detailRequest;
		CashClosingRow row = sessions.getSelectedValue();
		if (row == null) {
			showEmptyDetail(text("selectSession"));
			return;
		}
		showEmptyDetail(text("loading"));
		new SwingWorker<PaymentsModel, Void>() {
			@Override
			protected PaymentsModel doInBackground() throws Exception {
				synchronized (app.getSession()) {
					if (generation != detailRequest)
						return null;
					return PaymentsModel.loadInstance(app, row.getMoney(), row.getHost(), row.getSequence(),
							row.getDateStart(), row.getDateEnd());
				}
			}
			@Override
			protected void done() {
				if (generation != detailRequest)
					return;
				try {
					showDetail(row, get());
				} catch (Exception e) {
					showEmptyDetail(AppLocal.getIntString("message.cannotloadreport"));
					failure("message.cannotloadreport", e);
				}
			}
		}.execute();
	}

	private void showDetail(CashClosingRow row, PaymentsModel payments) {
		JPanel content = column();
		content.setBackground(RetailPOSColors.surface100());
		content.setOpaque(true);
		content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		JPanel header = new JPanel(new BorderLayout(8, 0));
		header.setOpaque(false);
		Wrap title = new Wrap();
		title.add(heading(sessionName(row)));
		title.add(badge(row));
		header.add(title, BorderLayout.CENTER);
		JButton receipts = button("viewReceipts");
		receipts.addActionListener(e -> CashClosingReceiptsDialog.show(this, app, row));
		JButton print = button("print");
		print.setToolTipText(text(row.isOpen() ? "printPartial" : "printClosing"));
		for (JButton action : new JButton[]{receipts, print}) {
			action.setFont(RetailPOSTheme.MANROPE_MEDIUM.deriveFont(15f));
			action.setPreferredSize(null);
			action.setPreferredSize(new Dimension(action.getPreferredSize().width + 16, 48));
		}
		RetailPOSColors.primaryButton(print);
		print.addActionListener(e -> print(row, payments));
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
		actions.setOpaque(false);
		actions.add(receipts);
		actions.add(print);
		header.add(actions, BorderLayout.LINE_END);
		content.add(header);
		JPanel tillLine = new JPanel(new BorderLayout());
		tillLine.setOpaque(false);
		tillLine.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
		tillLine.add(caption(text("till") + ": " + row.getHost()), BorderLayout.CENTER);
		content.add(tillLine);
		Wrap dates = new Wrap();
		dates.add(caption(text("opening") + " " + timestamp(row.getDateStart())));
		dates.add(caption(text("closing") + " " + (row.isOpen() ? text("now") : timestamp(row.getDateEnd()))));
		dates.add(caption(duration(row)));
		content.add(dates);
		Wrap support = new Wrap();
		support.add(caption(text("openedBy") + " " + text("unavailable")));
		support.add(caption("ID " + row.getMoney().substring(0, Math.min(13, row.getMoney().length()))));
		content.add(support);
		content.add(Box.createVerticalStrut(16));
		Cards metrics = new Cards(4, 180);
		double net = payments.getSalesPaymentsTotal();
		int receiptCount = payments.getReceiptCount();
		double refunds = payments.getSalesPaymentLines().stream().filter(p -> p.getValue() < 0)
				.mapToDouble(PaymentsModel.PaymentsLine::getValue).sum();
		metrics.add(metric(text("net"), money(net), "", false));
		metrics.add(metric(text("receipts"), Integer.toString(receiptCount), "", false));
		metrics.add(metric(text("average"), money(receiptCount == 0 ? 0 : net / receiptCount), "", false));
		metrics.add(metric(text("refunds"), money(refunds), "", refunds != 0));
		content.add(metrics);
		content.add(Box.createVerticalStrut(16));
		JPanel paymentSection = section("payments");
		double collected = 0;
		for (PaymentsModel.PaymentsLine payment : payments.getSalesPaymentLines()) {
			if (!nonSales(payment.getType()) && payment.getValue() > 0) {
				collected += payment.getValue();
				paymentSection.add(line(payment.printType(),
						money(payment.getValue()) + " · " + share(payment.getValue(), net - refunds), false));
			}
		}
		paymentSection.add(line(text("collected"), money(collected), false));
		for (PaymentsModel.PaymentsLine payment : payments.getSalesPaymentLines()) {
			if (!nonSales(payment.getType()) && payment.getValue() < 0) {
				paymentSection
						.add(line(text("refunds") + " · " + payment.printType(), money(payment.getValue()), true));
			}
		}
		paymentSection.add(line(text("netTotal"), money(net), false));
		JPanel drawerSection = section("drawer");
		double cash = amount(payments, "cash");
		double cashRefunds = amount(payments, "cashrefund");
		double in = amount(payments, "cashin");
		double out = amount(payments, "cashout");
		drawerSection.add(line(text("cashCollected"), money(cash), false));
		drawerSection.add(line(text("cashRefunds"), money(cashRefunds), cashRefunds != 0));
		drawerSection.add(line(text("cashIn"), money(in), false));
		drawerSection.add(line(text("cashOut"), money(out), false));
		drawerSection.add(line(text("expected"), money(cash + cashRefunds + in + out), false));
		JPanel taxes = section("taxes");
		taxes.add(line(text("base"), money(payments.getSalesBase()), false));
		for (PaymentsModel.SalesLine tax : payments.getSaleLines()) {
			taxes.add(line(tax.getTaxName() + " · " + text("base"), money(tax.getBase()), false));
			taxes.add(line(tax.getTaxName() + " · " + text("tax"), money(tax.getTaxes()), false));
		}
		taxes.add(line(text("taxTotal"), money(payments.getSalesTaxes()), false));
		JPanel side = column();
		side.add(drawerSection);
		side.add(Box.createVerticalStrut(16));
		side.add(taxes);
		Cards columns = new Cards(2, 330);
		columns.add(paymentSection);
		columns.add(side);
		content.add(columns);
		detail.removeAll();
		detail.add(content, BorderLayout.NORTH);
		detail.revalidate();
		detail.repaint();
	}

	private void print(CashClosingRow row, PaymentsModel payments) {
		try {
			DataLogicSystem system = app.getBean(DataLogicSystem.class);
			String template = system.getResourceAsXML(row.isOpen() ? "Printer.PartialCash" : "Printer.CloseCash");
			if (template == null)
				throw new BasicException("Missing cash report printer resource");
			ScriptEngine script = ScriptFactory.getScriptEngine(ScriptFactory.VELOCITY);
			script.put("payments", payments);
			new TicketParser(app.getDeviceTicket(), system).printTicket(script.eval(template).toString());
		} catch (Exception e) {
			failure("message.cannotprintticket", e);
		}
	}

	static String csv(List<CashClosingRow> rows) {
		java.util.Set<String> methods = new java.util.TreeSet<>();
		rows.stream().filter(row -> !row.isOpen()).forEach(row -> methods.addAll(row.getPayments().keySet()));
		List<String> headers = new ArrayList<>(List.of(text("till"), text("session"), text("opening"), text("closing"),
				text("receipts"), text("collected"), text("refunds"), text("net")));
		methods.forEach(method -> headers.add(paymentName(method)));
		StringBuilder csv = new StringBuilder("\uFEFF");
		csvLine(csv, headers);
		for (CashClosingRow row : rows) {
			if (row.isOpen())
				continue;
			List<String> cells = new ArrayList<>(List.of(row.getHost(), Integer.toString(row.getSequence()),
					timestamp(row.getDateStart()), timestamp(row.getDateEnd()), Integer.toString(row.getReceiptCount()),
					decimal(row.getGrossPayments()), decimal(row.getRefunds()), decimal(row.getNetPayments())));
			methods.forEach(method -> cells.add(decimal(row.getPayments().getOrDefault(method, 0.0))));
			csvLine(csv, cells);
		}
		return csv.toString();
	}

	private static String decimal(double amount) {
		return java.math.BigDecimal.valueOf(amount).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
	}
	private static void csvLine(StringBuilder output, List<String> cells) {
		output.append(cells.stream()
				.map(value -> "\""
						+ (value.startsWith("=") || value.startsWith("+") || value.startsWith("@") ? "'" : "")
						+ value.replace("\"", "\"\"") + "\"")
				.collect(java.util.stream.Collectors.joining(","))).append("\r\n");
	}

	private void setStatus(String message) {
		status.setText(message);
		status.setVisible(!message.isBlank());
	}

	private void showEmptyDetail(String message) {
		detail.removeAll();
		detail.add(caption(message), BorderLayout.NORTH);
		detail.revalidate();
		detail.repaint();
	}
	private void failure(String key, Exception e) {
		new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString(key), e).show(this);
	}
	static String text(String key) {
		return AppLocal.getIntString("reports.cash." + key);
	}
	static String money(double value) {
		return Formats.CURRENCY.formatValue(value);
	}
	static String sessionName(CashClosingRow row) {
		return text("session") + " " + row.getSequence();
	}
	static String timestamp(Date value) {
		return java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
				.format(value);
	}
	private static Date date(LocalDate value) {
		return Date.from(value.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}
	private static LocalDate local(Date value) {
		return value.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
	}
	private static String time(Date value) {
		return java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(value);
	}
	private static boolean nonSales(String method) {
		// Internal gift vouchers are not drawer cash; manual cash movements are not
		// sales.
		return "paperin".equals(method) || "paperout".equals(method) || "cashin".equals(method)
				|| "cashout".equals(method);
	}
	private static double amount(PaymentsModel payments, String method) {
		return payments.getPaymentLines().stream().filter(p -> method.equals(p.getType()))
				.mapToDouble(PaymentsModel.PaymentsLine::getValue).sum();
	}
	private static String share(double amount, double total) {
		return java.text.NumberFormat.getPercentInstance().format(total == 0 ? 0 : amount / total);
	}
	private static String paymentName(String method) {
		return AppLocal.getIntString("transpayment." + method);
	}
	private static String duration(CashClosingRow row) {
		long minutes = Math.max(0, ((row.isOpen() ? System.currentTimeMillis() : row.getDateEnd().getTime())
				- row.getDateStart().getTime()) / 60000);
		return MessageFormat.format(text("duration"), Long.toString(minutes / 60), Long.toString(minutes % 60));
	}
	static JButton button(String key) {
		JButton button = new JButton(text(key));
		button.setPreferredSize(new Dimension(button.getPreferredSize().width + 16, 48));
		return button;
	}
	static JPanel card() {
		JPanel panel = new JPanel();
		panel.setBackground(RetailPOSColors.surface100());
		panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		return panel;
	}

	private static JPanel column() {
		JPanel panel = new JPanel() {
			@Override
			public Dimension getPreferredSize() {
				((BoxLayout) getLayout()).invalidateLayout(this);
				return super.getPreferredSize();
			}
			@Override
			public void doLayout() {
				((BoxLayout) getLayout()).invalidateLayout(this);
				super.doLayout();
			}
			@Override
			protected void addImpl(Component component, Object constraints, int index) {
				if (component instanceof JComponent child)
					child.setAlignmentX(LEFT_ALIGNMENT);
				super.addImpl(component, constraints, index);
			}
		};
		panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
		panel.setOpaque(false);
		return panel;
	}
	static JLabel caption(String text) {
		JLabel label = new JLabel(text);
		label.setFont(RetailPOSTheme.MANROPE_MEDIUM.deriveFont(13f));
		label.setForeground(RetailPOSColors.inkMuted());
		return label;
	}
	static JLabel heading(String text) {
		JLabel label = new JLabel(text);
		label.setFont(RetailPOSTheme.MANROPE_BOLD.deriveFont(20f));
		label.setForeground(RetailPOSColors.ink());
		return label;
	}
	private static JPanel metric(String name, String value, String note, boolean danger) {
		JPanel panel = card();
		panel.setLayout(new BorderLayout(0, 6));
		panel.add(caption(name), BorderLayout.NORTH);
		JLabel number = new JLabel(value);
		number.setFont(RetailPOSTheme.PLEX_MONO_MEDIUM.deriveFont(24f));
		number.setForeground(danger ? RetailPOSColors.dangerText() : RetailPOSColors.ink());
		panel.add(number, BorderLayout.CENTER);
		panel.add(caption(note), BorderLayout.SOUTH);
		return panel;
	}
	private static JPanel section(String key) {
		JPanel panel = column();
		panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		panel.setBackground(RetailPOSColors.surface100());
		panel.setOpaque(true);
		panel.add(heading(text(key)));
		panel.add(Box.createVerticalStrut(12));
		return panel;
	}
	private static JPanel line(String name, String value, boolean danger) {
		JPanel panel = new JPanel(new BorderLayout(12, 0)) {
			@Override
			public Dimension getMaximumSize() {
				// Equal-height columns must not spread spare height between amount rows.
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		panel.setOpaque(false);
		panel.setBorder(BorderFactory.createEmptyBorder(7, 0, 7, 0));
		JLabel label = new JLabel(name);
		label.setFont(RetailPOSTheme.MANROPE_MEDIUM.deriveFont(14f));
		JLabel amount = new JLabel(value);
		amount.setFont(RetailPOSTheme.PLEX_MONO_REGULAR.deriveFont(14f));
		label.setForeground(danger ? RetailPOSColors.dangerText() : RetailPOSColors.ink());
		amount.setForeground(label.getForeground());
		panel.add(label, BorderLayout.CENTER);
		panel.add(amount, BorderLayout.LINE_END);
		return panel;
	}
	private static JLabel badge(CashClosingRow row) {
		JLabel badge = caption(text(row.isOpen() ? "open" : "closed"));
		badge.setForeground(row.isOpen() ? RetailPOSColors.warning() : RetailPOSColors.success());
		badge.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(badge.getForeground()),
				BorderFactory.createEmptyBorder(2, 6, 2, 6)));
		return badge;
	}

	private final class SessionRenderer implements ListCellRenderer<CashClosingRow> {
		@Override
		public Component getListCellRendererComponent(JList<? extends CashClosingRow> list, CashClosingRow row,
				int index, boolean selected, boolean focus) {
			JPanel panel = new JPanel(new BorderLayout(0, 6));
			panel.setBackground(RetailPOSColors.surface100());
			boolean group = index == 0 || row.isOpen() != visible.get(index - 1).isOpen()
					|| !row.isOpen() && !local(row.getDateEnd()).equals(local(visible.get(index - 1).getDateEnd()));
			if (group) {
				JLabel day = caption(row.isOpen()
						? text("openNow")
						: local(row.getDateEnd()).format(DateTimeFormatter.ofPattern("EEE d MMMM")));
				day.setBorder(BorderFactory.createEmptyBorder(12, 0, 6, 0));
				panel.add(day, BorderLayout.NORTH);
			}
			JPanel body = new JPanel(new BorderLayout(8, 6));
			body.setBackground(selected ? RetailPOSColors.surface200() : RetailPOSColors.surface100());
			body.setBorder(BorderFactory.createCompoundBorder(
					BorderFactory.createMatteBorder(focus ? 2 : 0, selected ? 4 : 0, focus ? 2 : 0, focus ? 2 : 0,
							RetailPOSColors.borderStrong()),
					BorderFactory.createEmptyBorder(12, selected ? 8 : 12, 12, 12)));
			JPanel title = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
			title.setOpaque(false);
			JLabel name = new JLabel(sessionName(row));
			name.setFont(RetailPOSTheme.MANROPE_SEMIBOLD.deriveFont(15f));
			title.add(name);
			title.add(badge(row));
			body.add(title, BorderLayout.NORTH);
			String from = !row.isOpen() && local(row.getDateStart()).equals(local(row.getDateEnd()))
					? time(row.getDateStart())
					: timestamp(row.getDateStart());
			body.add(caption(
					row.getHost() + " · " + from + " – " + (row.isOpen() ? text("now") : time(row.getDateEnd()))),
					BorderLayout.CENTER);
			JPanel figures = new JPanel(new BorderLayout(8, 4));
			figures.setOpaque(false);
			JLabel total = new JLabel(money(row.getNetPayments()));
			total.setFont(RetailPOSTheme.PLEX_MONO_MEDIUM.deriveFont(17f));
			figures.add(total, BorderLayout.WEST);
			figures.add(caption(row.getReceiptCount() + " " + text("receipts")), BorderLayout.EAST);
			if (row.getRefunds() != 0) {
				JLabel refund = caption(text("refunds") + " " + money(row.getRefunds()));
				refund.setForeground(RetailPOSColors.dangerText());
				figures.add(refund, BorderLayout.SOUTH);
			}
			body.add(figures, BorderLayout.SOUTH);
			panel.add(body, BorderLayout.CENTER);
			return panel;
		}
	}

	/** Content-derived wrapping keeps translated touch controls visible. */
	static final class Wrap extends JPanel {
		Wrap() {
			super(new FlowLayout(FlowLayout.LEFT, 8, 6));
			setOpaque(false);
		}
		@Override
		public Dimension getPreferredSize() {
			Dimension preferred = super.getPreferredSize();
			int width = getWidth() > 0 ? getWidth() : getParent() == null ? 0 : getParent().getWidth() - 32;
			if (width <= 0)
				return preferred;
			int x = 8, height = 6, rowHeight = 0;
			for (Component child : getComponents()) {
				Dimension size = child.getPreferredSize();
				if (x > 8 && x + size.width + 8 > width) {
					height += rowHeight + 6;
					x = 8;
					rowHeight = 0;
				}
				x += size.width + 8;
				rowHeight = Math.max(rowHeight, size.height);
			}
			return new Dimension(preferred.width, height + rowHeight + 6);
		}
	}

	static final class Cards extends JPanel {
		private final int maximum;
		private final int minimum;
		Cards(int maximum, int minimum) {
			super(new GridLayout(0, maximum, 12, 12));
			this.maximum = maximum;
			this.minimum = minimum;
			setOpaque(false);
		}
		private int columns() {
			return columns(getWidth());
		}

		private int columns(int width) {
			int fitting = Math.min(maximum, Math.max(1, (width + 12) / (minimum + 12)));
			return fitting == 3 && maximum == 4 ? 2 : fitting;
		}
		@Override
		public void doLayout() {
			((GridLayout) getLayout()).setColumns(columns());
			super.doLayout();
		}
		@Override
		public Dimension getPreferredSize() {
			int width = getWidth() > 0 ? getWidth() : getParent() == null ? 0 : getParent().getWidth();
			int columns = width > 0 ? columns(width) : maximum;
			((GridLayout) getLayout()).setColumns(columns);
			return super.getPreferredSize();
		}
	}

	/**
	 * Track viewport width so wrapping adapts instead of adding a horizontal
	 * scrollbar.
	 */
	private static final class ScrollPanel extends JPanel implements Scrollable {
		ScrollPanel() {
			super(new BorderLayout());
			setOpaque(false);
		}
		@Override
		public Dimension getPreferredScrollableViewportSize() {
			return getPreferredSize();
		}
		@Override
		public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
			return 24;
		}
		@Override
		public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
			return Math.max(24, visible.height - 24);
		}
		@Override
		public boolean getScrollableTracksViewportWidth() {
			return true;
		}
		@Override
		public boolean getScrollableTracksViewportHeight() {
			return getParent() instanceof JViewport viewport && viewport.getHeight() > getPreferredSize().height;
		}
	}
}
