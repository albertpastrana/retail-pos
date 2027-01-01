package com.openbravo.pos.reports;

import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.DayOfWeek;
import java.util.Locale;
import javax.swing.*;

/**
 * Date-only interval calendar. A cancelled or incomplete selection is never
 * applied.
 */
public final class ReportDateRangeDialog extends JDialog {
	private final JPanel days = new JPanel(new GridLayout(7, 7, 4, 4));
	private final JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
	private final JLabel selection = new JLabel();
	private final JButton apply = new JButton(text("apply"));
	private YearMonth month;
	private LocalDate first;
	private LocalDate last;
	private boolean selectingEnd;
	private boolean accepted;

	private ReportDateRangeDialog(Component parent, LocalDate start, LocalDate end) {
		super(SwingUtilities.getWindowAncestor(parent), text("choose"), Dialog.ModalityType.APPLICATION_MODAL);
		first = start;
		last = end;
		month = YearMonth.from(start);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		JPanel content = new JPanel(new BorderLayout(12, 12));
		content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		JPanel navigation = new JPanel(new BorderLayout(8, 0));
		JButton previous = new JButton(com.openbravo.pos.util.PosIcons.glyph("chevron-left", 20));
		JButton next = new JButton(com.openbravo.pos.util.PosIcons.glyph("chevron-right", 20));
		previous.getAccessibleContext().setAccessibleName(text("previousMonth"));
		next.getAccessibleContext().setAccessibleName(text("nextMonth"));
		previous.setToolTipText(text("previousMonth"));
		next.setToolTipText(text("nextMonth"));
		previous.addActionListener(e -> {
			month = month.minusMonths(1);
			refresh();
		});
		next.addActionListener(e -> {
			month = month.plusMonths(1);
			refresh();
		});
		navigation.add(previous, BorderLayout.WEST);
		navigation.add(monthLabel, BorderLayout.CENTER);
		navigation.add(next, BorderLayout.EAST);
		content.add(navigation, BorderLayout.NORTH);
		content.add(days, BorderLayout.CENTER);
		JPanel footer = new JPanel(new BorderLayout(8, 12));
		footer.add(selection, BorderLayout.NORTH);
		JPanel buttons = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT));
		JButton cancel = new JButton(text("cancel"));
		cancel.addActionListener(e -> dispose());
		apply.addActionListener(e -> {
			accepted = true;
			dispose();
		});
		RetailPOSColors.primaryButton(apply);
		for (JButton button : new JButton[]{previous, next, cancel, apply}) {
			button.setPreferredSize(new Dimension(button.getPreferredSize().width + 16, 48));
		}
		buttons.add(cancel);
		buttons.add(apply);
		footer.add(buttons, BorderLayout.SOUTH);
		content.add(footer, BorderLayout.SOUTH);
		setContentPane(content);
		getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
				JComponent.WHEN_IN_FOCUSED_WINDOW);
		refresh();
		pack();
		setResizable(false);
		setLocationRelativeTo(parent);
	}

	private void refresh() {
		days.removeAll();
		monthLabel.setText(month.format(DateTimeFormatter.ofPattern("LLLL yyyy")));
		for (int i = 1; i <= 7; i++) {
			days.add(new JLabel(DayOfWeek.of(i).getDisplayName(TextStyle.SHORT, Locale.getDefault()),
					SwingConstants.CENTER));
		}
		LocalDate cell = month.atDay(1).minusDays(month.atDay(1).getDayOfWeek().getValue() - 1);
		for (int i = 0; i < 42; i++) {
			LocalDate date = cell.plusDays(i);
			JToggleButton day = new JToggleButton(Integer.toString(date.getDayOfMonth()));
			day.putClientProperty("report.date", date);
			for (String key : new String[]{"LEFT", "RIGHT", "UP", "DOWN"}) {
				int offset = switch (key) {
					case "LEFT" -> -1;
					case "RIGHT" -> 1;
					case "UP" -> -7;
					default -> 7;
				};
				day.getInputMap().put(KeyStroke.getKeyStroke(key), key);
				day.getActionMap().put(key, new AbstractAction() {
					@Override
					public void actionPerformed(java.awt.event.ActionEvent event) {
						focusDate(date.plusDays(offset));
					}
				});
			}
			RetailPOSTheme.touchHeight(day, 48);
			day.setEnabled(YearMonth.from(date).equals(month));
			day.setSelected(last != null && !date.isBefore(first) && !date.isAfter(last));
			if (day.isSelected()) {
				day.setBackground(RetailPOSColors.surface200());
				day.setForeground(RetailPOSColors.ink());
				day.putClientProperty("FlatLaf.style",
						"selectedBackground: " + RetailPOSColors.toHex(RetailPOSColors.surface200())
								+ "; selectedForeground: " + RetailPOSColors.toHex(RetailPOSColors.ink()));
			}
			if (date.equals(first) || date.equals(last)) {
				day.setBorder(BorderFactory.createLineBorder(RetailPOSColors.borderStrong(), 2));
			}
			day.getAccessibleContext().setAccessibleName(
					date.format(DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL)));
			day.addActionListener(e -> {
				if (!selectingEnd) {
					first = date;
					last = null;
					selectingEnd = true;
				} else {
					last = date.isBefore(first) ? first : date;
					first = date.isBefore(first) ? date : first;
					selectingEnd = false;
				}
				refresh();
				focusDate(date);
			});
			days.add(day);
		}
		apply.setEnabled(last != null);
		selection.setText(last == null ? text("selectEnd") : format(first) + " – " + format(last));
		days.revalidate();
		days.repaint();
	}

	private void focusDate(LocalDate date) {
		if (!YearMonth.from(date).equals(month)) {
			month = YearMonth.from(date);
			refresh();
		}
		for (Component component : days.getComponents()) {
			if (component instanceof JToggleButton button && date.equals(button.getClientProperty("report.date"))) {
				SwingUtilities.invokeLater(button::requestFocusInWindow);
				break;
			}
		}
	}

	public static LocalDate[] showRange(Component parent, LocalDate start, LocalDate end) {
		ReportDateRangeDialog dialog = new ReportDateRangeDialog(parent, start, end);
		dialog.setVisible(true);
		return dialog.accepted ? new LocalDate[]{dialog.first, dialog.last} : null;
	}

	public static String format(LocalDate date) {
		return date.format(DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM));
	}

	private static String text(String key) {
		return AppLocal.getIntString("reports.cash." + key);
	}
}
