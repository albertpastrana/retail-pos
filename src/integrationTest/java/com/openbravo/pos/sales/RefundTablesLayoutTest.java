package com.openbravo.pos.sales;

import static org.assertj.core.api.Assertions.assertThat;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.swing.JTable;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.ticket.TaxInfo;
import com.openbravo.pos.ticket.TicketLineInfo;
import com.openbravo.pos.ticket.TicketInfo;

public class RefundTablesLayoutTest {
	@Test
	void refundTableFillsTheAvailableSpaceAndKeepsAmountsVisibleInEveryLanguage() throws Exception {
		Locale before = Locale.getDefault();
		try {
			for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
				AppLocal.setLocale(locale);
				SwingUtilities.invokeAndWait(() -> {
					JRefundLines returns = new JRefundLines(null, new JPanelTicketEdits());
					returns.setLines(List.of(line(1, 50), line(12.375, 1234.56)));
					JTable table = find(returns, JTable.class);
					for (int width : new int[]{1024, 1280, 1536}) {
						returns.setSize(width, 300);
						layout(returns);
						layout(returns);
						JScrollPane scroll = find(returns, JScrollPane.class);
						assertThat(scroll.getWidth()).isGreaterThan(width - 230);
						assertThat(scroll.getViewport().getWidth()).isEqualTo(table.getWidth());
						assertReadable(table);
					}
				});
			}
		} finally {
			AppLocal.setLocale(before);
		}
	}

	@Test
	void sharedSaleAndRefundTablesFitNegativeAmountsAndScrollAtNarrowWidths() throws Exception {
		Locale before = Locale.getDefault();
		try {
			for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
				AppLocal.setLocale(locale);
				SwingUtilities.invokeAndWait(() -> {
					JTicketLines lines = new JTicketLines();
					lines.addTicketLine(line(1, 50));
					lines.addTicketLine(line(-1, 50));
					lines.addTicketLine(line(-12.375, 1234.56));
					JTable table = find(lines, JTable.class);
					Font base = table.getFont();
					for (float scale : new float[]{1, 1.5f, 2}) {
						table.setFont(base.deriveFont(base.getSize2D() * scale));
						for (int width : new int[]{600, 800, 1200}) {
							lines.setSize(width, 250);
							layout(lines);
							layout(lines);
							assertReadable(table);
						}
					}
					lines.setSize(250, 200);
					layout(lines);
					layout(lines);
					assertThat(find(lines, JScrollPane.class).getHorizontalScrollBar().isVisible()).isTrue();
					assertReadable(table);
					SimpleReceipt split = new SimpleReceipt(null, null, null, null);
					TicketInfo ticket = new TicketInfo();
					ticket.addLine(line(1, 50));
					ticket.addLine(line(-12.375, 1234.56));
					split.setTicket(ticket, null);
					split.setSize(600, 400);
					layout(split);
					layout(split);
					assertReadable(find(split, JTable.class));
				});
			}
		} finally {
			AppLocal.setLocale(before);
		}
	}

	public static void assertReadable(JTable table) {
		for (int column = 1; column < table.getColumnCount(); column++) {
			var cell = table.getColumnModel().getColumn(column);
			Component header = cell.getHeaderRenderer().getTableCellRendererComponent(table, cell.getHeaderValue(),
					false, false, -1, column);
			assertThat(cell.getWidth()).as("header %s", cell.getHeaderValue())
					.isGreaterThanOrEqualTo(header.getPreferredSize().width);
			for (int row = 0; row < table.getRowCount(); row++) {
				Component renderer = table.prepareRenderer(table.getCellRenderer(row, column), row, column);
				assertThat(cell.getWidth()).as("value %s", table.getValueAt(row, column))
						.isGreaterThanOrEqualTo(renderer.getPreferredSize().width);
			}
		}
	}

	private static TicketLineInfo line(double quantity, double price) {
		TaxInfo tax = new TaxInfo("000", "Tax", "000", new Date(0), null, null, .21, false, null);
		return new TicketLineInfo("product", "Article de prova", "000", quantity, price, tax);
	}

	private static void layout(Container root) {
		root.doLayout();
		for (Component child : root.getComponents())
			if (child instanceof Container container)
				layout(container);
	}

	private static <T extends Component> T find(Container root, Class<T> type) {
		for (Component child : root.getComponents()) {
			if (type.isInstance(child))
				return type.cast(child);
			if (child instanceof Container container) {
				T found = find(container, type);
				if (found != null)
					return found;
			}
		}
		return null;
	}
}
