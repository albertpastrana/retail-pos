package com.openbravo.pos.panels;

import com.openbravo.format.Formats;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.util.PosIcons;
import java.awt.*;
import java.text.MessageFormat;
import java.util.List;
import javax.swing.*;

/**
 * Content-sized, scrollable close-cash presentation, independent of the close
 * operation.
 */
final class CloseCashView extends JPanel {

	private final Runnable print;
	private final Runnable close;
	private final Runnable sales;

	CloseCashView(Runnable print, Runnable close, Runnable sales) {
		super(new BorderLayout());
		this.print = print;
		this.close = close;
		this.sales = sales;
		showUnopened(null);
	}

	void showSession(PaymentsModel model) {
		Page page = new Page();
		JPanel header = header(true);
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 12, 0));
		actions.setOpaque(false);
		JButton printButton = button("print", print, false);
		boolean canClose = model.getPayments() != 0 || model.getSales() != 0;
		printButton.setEnabled(canClose);
		printButton.setIcon(PosIcons.printer());
		actions.add(printButton);
		JButton closeButton = button("close", close, true);
		closeButton.setEnabled(canClose);
		actions.add(closeButton);
		header.add(actions);
		page.add(header);
		long minutes = Math.max(0, (System.currentTimeMillis() - model.getDateStart().getTime()) / 60000);
		String session = MessageFormat.format(text("session"), model.printSequence(), model.printDateStart(),
				Formats.INT.formatValue(minutes / 60), Formats.INT.formatValue(minutes % 60));
		JPanel sessionCaption = new CaptionRow();
		for (String segment : session.split(" · "))
			sessionCaption.add(caption(segment, true));
		page.add(sessionCaption);

		JPanel summary = new AdaptiveGrid(4);
		double total = model.getSalesBase() + model.getSalesTaxes();
		summary.add(metric("sales", money(total), text("taxIncluded")));
		summary.add(metric("tickets", Formats.INT.formatValue(model.getReceiptCount()),
				text("average") + " " + money(model.getReceiptCount() == 0 ? 0 : total / model.getReceiptCount())));
		summary.add(metric("cash", money(amount(model, "cash") + amount(model, "cashrefund")),
				movementCaption(model, "cash", "cashrefund")));
		summary.add(metric("card", money(amount(model, "magcard") + amount(model, "magcardrefund")),
				movementCaption(model, "magcard", "magcardrefund")));
		page.add(summary);

		JPanel columns = new AdaptiveGrid(2);
		JPanel tables = stack();
		tables.add(payments(model));
		tables.add(taxes(model));
		columns.add(tables);
		columns.add(drawer(model));
		page.add(columns);
		install(page);
	}

	void showUnavailable() {
		Page page = new Page();
		page.add(caption(AppLocal.getIntString("message.cannotloadreport"), false));
		install(page);
	}

	void showUnopened(ClosedCashInfo latest) {
		Page page = new Page();
		page.add(header(false));
		JPanel empty = card();
		empty.setLayout(new GridBagLayout());
		JLabel icon = new JLabel(PosIcons.cashDrawer().derive(48, 48));
		center(empty, icon);
		center(empty, label(AppLocal.getIntString("Label.CashNotOpened"), RetailPOSTheme.MANROPE_EXTRABOLD));
		center(empty, caption(text("unopenedHelp"), false));
		center(empty, button("salesAction", sales, true));
		if (latest != null) {
			center(empty,
					caption(MessageFormat.format(text("lastClosing"), Formats.INT.formatValue(latest.getSequence()),
							Formats.TIMESTAMP.formatValue(latest.getDateEnd())), true));
		}
		page.add(empty);
		install(page);
	}

	private static void center(JPanel panel, Component child) {
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.gridy = panel.getComponentCount();
		c.insets = new Insets(24, 0, 24, 0);
		panel.add(child, c);
	}

	private static JPanel header(boolean open) {
		JPanel header = new AdaptiveGrid(2);
		JPanel title = new JPanel(new FlowLayout(FlowLayout.LEADING, 12, 0));
		title.setOpaque(false);
		title.add(label(AppLocal.getIntString("Menu.CloseTPV"), RetailPOSTheme.MANROPE_BOLD.deriveFont(28f)));
		title.add(badge(open));
		header.add(title);
		return header;
	}

	private void install(Page page) {
		removeAll();
		setBackground(RetailPOSColors.surface0());
		JScrollPane scroll = new JScrollPane(page);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.getVerticalScrollBar().setUnitIncrement(24);
		add(scroll);
		revalidate();
		repaint();
	}

	private JPanel payments(PaymentsModel model) {
		JPanel panel = card();
		panel.add(heading("payments"));
		JPanel table = new JPanel(new GridBagLayout());
		table.setOpaque(false);
		addRow(table, new String[]{text("method"), text("movements"), text("amount")}, false, false);
		double total = 0;
		int movements = 0;
		for (PaymentsModel.PaymentsLine line : model.getPaymentLines()) {
			// Internal gift-voucher issuance/redemption is excluded by the receipt's
			// operational payment aggregate too. It is not cash in the drawer.
			if (line.getType().equals("paperin") || line.getType().equals("paperout"))
				continue;
			if (line.getMovements() == 0)
				continue;
			boolean refund = line.getType().endsWith("refund") || line.getValue() < 0;
			addRow(table, new String[]{line.getType().equals("cashrefund") ? text("cashrefund") : line.printType(),
					Formats.INT.formatValue(line.getMovements()), money(line.getValue())}, false, refund);
			JLabel method = (JLabel) table.getComponent(table.getComponentCount() - 3);
			if (refund)
				method.setIcon(new MarkIcon(2));
			else
				method.setIcon(line.getType().equals("magcard")
						? PosIcons.cardPayment()
						: line.getType().startsWith("cash") ? PosIcons.cashDrawer() : PosIcons.ticketCheck());
			total += line.getValue();
			movements += line.getMovements();
		}
		addRow(table, new String[]{text("total"), Formats.INT.formatValue(movements), money(total)}, true, false);
		panel.add(table);
		return panel;
	}

	private JPanel taxes(PaymentsModel model) {
		JPanel panel = card();
		panel.add(heading("taxes"));
		JPanel table = new JPanel(new GridBagLayout());
		table.setOpaque(false);
		addRow(table, new String[]{text("tax"), text("base"), text("taxAmount"), text("total")}, false, false);
		for (PaymentsModel.SalesLine line : model.getSaleLines()) {
			double tax = line.getTaxes() == null ? 0 : line.getTaxes();
			addRow(table,
					new String[]{line.getTaxName(), money(line.getBase()), money(tax), money(line.getBase() + tax)},
					false, false);
		}
		addRow(table, new String[]{text("total"), money(model.getSalesBase()), money(model.getSalesTaxes()),
				money(model.getSalesBase() + model.getSalesTaxes())}, true, false);
		panel.add(table);
		return panel;
	}

	private JPanel drawer(PaymentsModel model) {
		JPanel panel = card();
		JLabel title = heading("drawer");
		title.setIcon(PosIcons.cashDrawer());
		panel.add(title);
		JPanel table = new JPanel(new GridBagLayout());
		table.putClientProperty("closeCash.noHeader", true);
		table.setOpaque(false);
		String[] types = {"cash", "cashrefund", "cashin", "cashout"};
		double expected = 0;
		for (String type : types) {
			double value = amount(model, type);
			expected += value;
			if (value != 0)
				addRow(table, new String[]{text(type.equals("cash") ? "cashCollected" : type), money(value)}, false,
						value < 0);
		}
		addRow(table, new String[]{text("expected"), money(expected)}, true, false);
		panel.add(table);
		panel.add(caption(text("period"), false));
		panel.add(caption(model.printDateStart() + " – " + text("onClosing"), true));
		return panel;
	}

	static double amount(PaymentsModel model, String type) {
		return model.getPaymentLines().stream().filter(line -> type.equals(line.getType()))
				.mapToDouble(PaymentsModel.PaymentsLine::getValue).sum();
	}

	private String movementCaption(PaymentsModel model, String... types) {
		int count = model.getPaymentLines().stream().filter(line -> List.of(types).contains(line.getType()))
				.mapToInt(PaymentsModel.PaymentsLine::getMovements).sum();
		return Formats.INT.formatValue(count) + " " + text("movements");
	}

	private JPanel metric(String key, String value, String hint) {
		JPanel panel = card();
		panel.add(caption(text(key), false));
		panel.add(label(value, RetailPOSTheme.PLEX_MONO_SEMIBOLD.deriveFont(32f)));
		panel.add(caption(hint, !key.equals("sales")));
		return panel;
	}

	private static void addRow(JPanel table, String[] values, boolean total, boolean danger) {
		int row = table.getComponentCount() / values.length;
		for (int i = 0; i < values.length; i++) {
			JLabel label = label(values[i],
					row == 0 && !Boolean.TRUE.equals(table.getClientProperty("closeCash.noHeader"))
							? RetailPOSTheme.MANROPE_MEDIUM.deriveFont(13f)
							: i == 0
									? (total ? RetailPOSTheme.MANROPE_SEMIBOLD : RetailPOSTheme.MANROPE_REGULAR)
									: (total ? RetailPOSTheme.PLEX_MONO_SEMIBOLD : RetailPOSTheme.PLEX_MONO_REGULAR));
			if (danger)
				label.setForeground(RetailPOSColors.dangerText());
			label.setHorizontalAlignment(i == 0 ? SwingConstants.LEADING : SwingConstants.TRAILING);
			label.setBorder(BorderFactory.createCompoundBorder(
					BorderFactory.createMatteBorder(total ? 1 : 0, 0, 0, 0, RetailPOSColors.border()),
					BorderFactory.createEmptyBorder(12, 0, 12, 8)));
			GridBagConstraints c = new GridBagConstraints();
			c.gridx = i;
			c.gridy = row;
			c.weightx = 1;
			c.fill = GridBagConstraints.HORIZONTAL;
			table.add(label, c);
		}
	}

	private static JPanel card() {
		JPanel panel = stack();
		panel.putClientProperty("closeCash.card", true);
		panel.setBackground(RetailPOSColors.surface100());
		panel.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
		return panel;
	}

	private static JPanel stack() {
		JPanel panel = new JPanel(new GridBagLayout()) {
			@Override
			protected void paintComponent(Graphics graphics) {
				if (Boolean.TRUE.equals(getClientProperty("closeCash.card"))) {
					Graphics2D g = (Graphics2D) graphics.create();
					g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					g.setColor(RetailPOSColors.surface100());
					g.fillRoundRect(0, 0, getWidth(), getHeight(), 32, 32);
					g.dispose();
				}
				super.paintComponent(graphics);
			}
			@Override
			public Component add(Component component) {
				GridBagConstraints c = new GridBagConstraints();
				c.gridx = 0;
				c.gridy = getComponentCount();
				c.weightx = 1;
				c.fill = GridBagConstraints.HORIZONTAL;
				c.anchor = GridBagConstraints.NORTHWEST;
				c.insets = new Insets(c.gridy == 0 ? 0 : 12, 0, 0, 0);
				super.add(component, c);
				return component;
			}
		};
		panel.setOpaque(false);
		return panel;
	}

	private static JButton button(String key, Runnable action, boolean primary) {
		JButton button = new JButton(text(key));
		button.setFont(RetailPOSTheme.MANROPE_SEMIBOLD.deriveFont(com.formdev.flatlaf.util.UIScale.scale(17f)));
		RetailPOSTheme.touchHeight(button, 48);
		if (primary)
			RetailPOSColors.primaryButton(button);
		button.addActionListener(e -> action.run());
		return button;
	}

	private static JLabel badge(boolean open) {
		JLabel label = caption(text(open ? "open" : "unopened"), false);
		label.setForeground(open ? RetailPOSColors.success() : RetailPOSColors.dangerText());
		label.setIcon(new MarkIcon(open ? 0 : 1));
		label.setBorder(new com.formdev.flatlaf.ui.FlatLineBorder(new Insets(4, 8, 4, 8),
				open ? RetailPOSColors.success() : RetailPOSColors.danger(), 1, 16));
		return label;
	}

	private static JLabel heading(String key) {
		return label(text(key), RetailPOSTheme.MANROPE_BOLD);
	}
	private static JLabel caption(String text, boolean figures) {
		JLabel label = label(text.replace('\u202f', ' '),
				(figures ? RetailPOSTheme.PLEX_MONO_REGULAR : RetailPOSTheme.MANROPE_MEDIUM).deriveFont(13f));
		label.setForeground(RetailPOSColors.inkMuted());
		return label;
	}
	private static JLabel label(String text, Font font) {
		JLabel label = new JLabel(text);
		label.setFont(font.deriveFont(com.formdev.flatlaf.util.UIScale.scale(font.getSize2D())));
		label.setForeground(RetailPOSColors.ink());
		return label;
	}
	private static String money(double value) {
		return Formats.CURRENCY.formatValue(value);
	}
	private static String text(String key) {
		return AppLocal.getIntString("closecash." + key);
	}

	/**
	 * Vector status/refund marks avoid missing Unicode glyphs in the bundled fonts.
	 */
	private static final class MarkIcon implements Icon {
		private final int kind;
		MarkIcon(int kind) {
			this.kind = kind;
		}
		public int getIconWidth() {
			return com.formdev.flatlaf.util.UIScale.scale(16);
		}
		public int getIconHeight() {
			return getIconWidth();
		}
		public void paintIcon(Component component, Graphics graphics, int x, int y) {
			Graphics2D g = (Graphics2D) graphics.create();
			g.translate(x, y);
			g.scale(getIconWidth() / 16.0, getIconHeight() / 16.0);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(component.getForeground());
			g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			if (kind == 0) {
				g.drawLine(3, 8, 6, 11);
				g.drawLine(6, 11, 13, 4);
			} else if (kind == 1) {
				g.drawLine(4, 4, 12, 12);
				g.drawLine(4, 12, 12, 4);
			} else {
				g.drawLine(6, 3, 2, 7);
				g.drawLine(2, 7, 6, 11);
				g.drawLine(2, 7, 10, 7);
				g.drawArc(6, 7, 8, 7, -90, 180);
			}
			g.dispose();
		}
	}

	/**
	 * GridBag reflow is driven by actual child preferred widths, including
	 * translations.
	 */
	private static final class AdaptiveGrid extends JPanel {
		private final int maximumColumns;
		AdaptiveGrid(int maximumColumns) {
			super(new GridBagLayout());
			this.maximumColumns = maximumColumns;
			setOpaque(false);
		}
		private int columns() {
			if (getWidth() == 0)
				return maximumColumns;
			for (int columns = maximumColumns; columns > 1; columns--) {
				int[] widths = new int[columns];
				for (int i = 0; i < getComponentCount(); i++)
					widths[i % columns] = Math.max(widths[i % columns], getComponent(i).getPreferredSize().width);
				if (java.util.Arrays.stream(widths).sum() + (columns - 1) * 16 <= getWidth())
					return columns;
			}
			return 1;
		}
		private void reflow() {
			int columns = columns();
			GridBagLayout layout = (GridBagLayout) getLayout();
			for (int i = 0; i < getComponentCount(); i++) {
				GridBagConstraints c = new GridBagConstraints();
				c.gridx = i % columns;
				c.gridy = i / columns;
				c.weightx = 1;
				c.fill = GridBagConstraints.HORIZONTAL;
				c.anchor = GridBagConstraints.NORTHWEST;
				c.insets = new Insets(c.gridy == 0 ? 0 : 16, c.gridx == 0 ? 0 : 16, 0, 0);
				layout.setConstraints(getComponent(i), c);
			}
		}
		@Override
		public void doLayout() {
			reflow();
			super.doLayout();
		}
		@Override
		public Dimension getPreferredSize() {
			reflow();
			return super.getPreferredSize();
		}
	}

	/**
	 * FlowLayout supplies the layout; preferred height accounts for wrapped
	 * captions.
	 */
	private static final class CaptionRow extends JPanel {
		CaptionRow() {
			super(new FlowLayout(FlowLayout.LEADING, 8, 4));
			setOpaque(false);
		}
		@Override
		public Dimension getPreferredSize() {
			Dimension preferred = super.getPreferredSize();
			int width = getWidth();
			if (width <= 0)
				return preferred;
			int x = 8, height = 4, rowHeight = 0;
			for (Component child : getComponents()) {
				Dimension size = child.getPreferredSize();
				if (x > 8 && x + size.width + 8 > width) {
					height += rowHeight + 4;
					x = 8;
					rowHeight = 0;
				}
				x += size.width + 8;
				rowHeight = Math.max(rowHeight, size.height);
			}
			return new Dimension(preferred.width, height + rowHeight + 4);
		}
	}

	private static final class Page extends JPanel implements Scrollable {
		Page() {
			super(new GridBagLayout());
			setBackground(RetailPOSColors.surface0());
			setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
		}
		@Override
		public Component add(Component component) {
			GridBagConstraints c = new GridBagConstraints();
			c.gridx = 0;
			c.gridy = getComponentCount();
			c.weightx = 1;
			c.fill = GridBagConstraints.HORIZONTAL;
			c.anchor = GridBagConstraints.NORTHWEST;
			c.insets = new Insets(c.gridy == 0 ? 0 : 24, 0, 0, 0);
			super.add(component, c);
			return component;
		}
		@Override
		public Dimension getPreferredSize() {
			int width = getParent() instanceof JViewport viewport ? viewport.getWidth() : getWidth();
			if (width > 0) {
				for (Component child : getComponents())
					child.setSize(Math.max(1, width - 48), child.getHeight());
			}
			return super.getPreferredSize();
		}
		@Override
		public Dimension getPreferredScrollableViewportSize() {
			return getPreferredSize();
		}
		@Override
		public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) {
			return 24;
		}
		@Override
		public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
			return Math.max(24, r.height - 24);
		}
		@Override
		public boolean getScrollableTracksViewportWidth() {
			return true;
		}
		@Override
		public boolean getScrollableTracksViewportHeight() {
			return false;
		}
	}
}
