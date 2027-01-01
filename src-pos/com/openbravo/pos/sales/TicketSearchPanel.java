package com.openbravo.pos.sales;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.time.LocalDate;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.QBFCompareEnum;
import com.openbravo.format.Formats;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.reports.ReportDateRangeDialog;
import com.openbravo.pos.ticket.TicketSearchFilter;
import com.openbravo.pos.ticket.ReceiptBarcode;

/**
 * Inline search controls; hiding the optional filters never changes their
 * values.
 */
final class TicketSearchPanel extends JPanel {
	private final JTextField text = new JTextField();
	private final JToggleButton filters = new JToggleButton();
	private final JPanel details = new JPanel(new GridBagLayout());
	private final JComboBox<String> type = new JComboBox<>(new String[]{AppLocal.getIntString("label.sales"),
			AppLocal.getIntString("label.refunds"), AppLocal.getIntString("label.all")});
	private final JButton dates = new JButton();
	private final JButton clearDates = new JButton(AppLocal.getIntString("button.cleardaterange"));
	private final JComboBox<QBFCompareEnum> comparison = new JComboBox<>(
			new QBFCompareEnum[]{QBFCompareEnum.COMP_EQUALS, QBFCompareEnum.COMP_DISTINCT, QBFCompareEnum.COMP_GREATER,
					QBFCompareEnum.COMP_LESS, QBFCompareEnum.COMP_GREATEROREQUALS, QBFCompareEnum.COMP_LESSOREQUALS});
	private final JTextField amount = new JTextField(9);
	private final Timer timer;
	private final Runnable searchPending;
	private LocalDate start;
	private LocalDate end;
	private boolean resetting;

	TicketSearchPanel(Runnable search, Runnable selectResults, Runnable searchPending) {
		super(new BorderLayout(8, 8));
		this.searchPending = searchPending;
		setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
		timer = new Timer(300, event -> search.run());
		timer.setRepeats(false);
		text.setName("ticketSearch.text");
		text.putClientProperty("JTextField.placeholderText", AppLocal.getIntString("ticketsearch.hint"));
		text.setToolTipText(AppLocal.getIntString("ticketsearch.hint"));
		text.getAccessibleContext().setAccessibleName(AppLocal.getIntString("ticketsearch.hint"));
		text.addActionListener(event -> {
			timer.stop();
			search.run();
		});
		text.getInputMap().put(KeyStroke.getKeyStroke("DOWN"), "ticketSearch.results");
		text.getActionMap().put("ticketSearch.results", new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent event) {
				if (timer.isRunning()) {
					timer.stop();
					search.run();
				}
				selectResults.run();
			}
		});
		text.getInputMap().put(KeyStroke.getKeyStroke("ESCAPE"), "ticketSearch.clear");
		text.getActionMap().put("ticketSearch.clear", new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent event) {
				text.setText("");
			}
		});
		JLabel label = new JLabel(AppLocal.getIntString("label.search"));
		label.setLabelFor(text);
		JButton clear = new JButton(AppLocal.getIntString("ticketsearch.clear"));
		clear.setName("ticketSearch.clear");
		clear.addActionListener(event -> {
			reset();
			search.run();
			focusSearch();
		});
		filters.setName("ticketSearch.filters");
		filters.addActionListener(event -> {
			details.setVisible(filters.isSelected());
			revalidate();
			repaint();
		});
		JPanel row = new JPanel(new GridBagLayout());
		row.add(label, constraints(0, 0, 0));
		row.add(text, constraints(1, 0, 1));
		row.add(filters, constraints(2, 0, 0));
		row.add(clear, constraints(3, 0, 0));
		add(row, BorderLayout.NORTH);

		type.setName("ticketSearch.type");
		amount.setName("ticketSearch.amount");
		dates.setName("ticketSearch.dates");
		comparison.setRenderer(new DefaultListCellRenderer() {
			@Override
			public java.awt.Component getListCellRendererComponent(JList<?> list, Object value, int index,
					boolean selected, boolean focus) {
				String symbol = value == QBFCompareEnum.COMP_EQUALS
						? "="
						: value == QBFCompareEnum.COMP_DISTINCT
								? "\u2260"
								: value == QBFCompareEnum.COMP_GREATER
										? ">"
										: value == QBFCompareEnum.COMP_LESS
												? "<"
												: value == QBFCompareEnum.COMP_GREATEROREQUALS ? "\u2265" : "\u2264";
				return super.getListCellRendererComponent(list, symbol, index, selected, focus);
			}
		});
		dates.addActionListener(event -> {
			LocalDate today = LocalDate.now();
			LocalDate[] selected = ReportDateRangeDialog.showRange(this, start == null ? today : start,
					end == null ? today : end);
			if (selected != null) {
				start = selected[0];
				end = selected[1];
				updateDates();
				changed();
			}
		});
		clearDates.addActionListener(event -> {
			start = null;
			end = null;
			updateDates();
			changed();
		});
		addControl(0, 0, "ticketsearch.type", type);
		addControl(2, 0, "label.totalcash", comparison);
		details.add(amount, constraints(4, 0, 1));
		addControl(0, 1, "label.daterange", dates);
		GridBagConstraints clearDatesConstraints = constraints(2, 1, 0);
		clearDatesConstraints.gridwidth = 3;
		details.add(clearDates, clearDatesConstraints);
		details.setVisible(false);
		add(details, BorderLayout.CENTER);
		for (JComponent control : new JComponent[]{text, filters, clear, type, comparison, amount, dates, clearDates}) {
			Dimension preferred = control.getPreferredSize();
			// Shared design-system touch target, with content-derived widths.
			control.setPreferredSize(new Dimension(preferred.width, Math.max(UIScale.scale(48), preferred.height)));
		}
		listen(text);
		listen(amount);
		type.addActionListener(event -> changed());
		comparison.addActionListener(event -> changed());
		updateDates();
		updateFilterLabel();
	}

	TicketSearchFilter value() throws BasicException {
		return new TicketSearchFilter(text.getText().trim(),
				type.getSelectedIndex() == 2 ? null : type.getSelectedIndex(), start, end,
				(QBFCompareEnum) comparison.getSelectedItem(), (Double) Formats.CURRENCY.parseValue(amount.getText()));
	}

	int directTicketType() {
		return type.getSelectedIndex() == 1 ? 1 : 0;
	}

	void reset() {
		resetting = true;
		try {
			timer.stop();
			text.setText("");
			amount.setText("");
			type.setSelectedIndex(0);
			comparison.setSelectedIndex(0);
			start = null;
			end = null;
			updateDates();
			updateFilterLabel();
		} finally {
			resetting = false;
		}
	}

	void stop() {
		timer.stop();
	}

	void focusSearch() {
		text.requestFocusInWindow();
	}

	@Override
	public void removeNotify() {
		stop();
		super.removeNotify();
	}

	private void addControl(int x, int y, String key, JComponent control) {
		JLabel label = new JLabel(AppLocal.getIntString(key));
		label.setLabelFor(control);
		details.add(label, constraints(x, y, 0));
		details.add(control, constraints(x + 1, y, 1));
	}

	private static GridBagConstraints constraints(int x, int y, double weight) {
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = x;
		c.gridy = y;
		c.weightx = weight;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(4, 4, 4, 4);
		return c;
	}

	private void listen(JTextField field) {
		field.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent event) {
				changed();
			}
			public void removeUpdate(DocumentEvent event) {
				changed();
			}
			public void changedUpdate(DocumentEvent event) {
				changed();
			}
		});
	}

	private void changed() {
		if (!resetting) {
			searchPending.run();
			String query = text.getText().trim();
			if (ReceiptBarcode.isReceiptBarcode(query) && type.getSelectedIndex() != ReceiptBarcode.type(query))
				type.setSelectedIndex(ReceiptBarcode.type(query));
			updateFilterLabel();
			timer.restart();
		}
	}

	private void updateFilterLabel() {
		boolean active = type.getSelectedIndex() != 0 || start != null || !amount.getText().isBlank();
		filters.setText(AppLocal.getIntString(active ? "ticketsearch.filters.active" : "ticketsearch.filters"));
		filters.setPreferredSize(null);
		Dimension preferred = filters.getPreferredSize();
		filters.setPreferredSize(new Dimension(preferred.width, Math.max(UIScale.scale(48), preferred.height)));
	}

	private void updateDates() {
		dates.setText(start == null
				? AppLocal.getIntString("reports.cash.choose")
				: ReportDateRangeDialog.format(start) + " – " + ReportDateRangeDialog.format(end));
		clearDates.setEnabled(start != null);
		dates.setPreferredSize(null);
		Dimension preferred = dates.getPreferredSize();
		dates.setPreferredSize(new Dimension(preferred.width, Math.max(UIScale.scale(48), preferred.height)));
	}
}
