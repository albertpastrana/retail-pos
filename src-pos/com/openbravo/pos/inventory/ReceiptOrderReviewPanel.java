package com.openbravo.pos.inventory;

import com.openbravo.pos.customers.CustomerWhatsApp;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.util.PosIcons;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * Labels and explicit per-customer actions, never a selectable text document.
 */
final class ReceiptOrderReviewPanel extends JPanel implements Scrollable {
	private final Consumer<List<StockSessionRepository.CustomerOrderPreview>> open;
	private final BiConsumer<List<StockSessionRepository.CustomerOrderPreview>, Boolean> mark;

	ReceiptOrderReviewPanel(Consumer<List<StockSessionRepository.CustomerOrderPreview>> open,
			BiConsumer<List<StockSessionRepository.CustomerOrderPreview>, Boolean> mark) {
		super(new GridLayout(0, 1, 0, 8));
		this.open = open;
		this.mark = mark;
	}

	void setOrders(List<StockSessionRepository.CustomerOrderPreview> orders, Set<String> notified) {
		setOrders(orders, notified, List.of());
	}

	void setOrders(List<StockSessionRepository.CustomerOrderPreview> orders, Set<String> notified,
			List<StockSessionRepository.PendingCustomerOrder> pending) {
		removeAll();
		var groups = new LinkedHashMap<String, List<StockSessionRepository.CustomerOrderPreview>>();
		for (var order : orders)
			groups.computeIfAbsent(order.customerId(), ignored -> new ArrayList<>()).add(order);
		int index = 0;
		for (var group : groups.values()) {
			var first = group.get(0);
			JPanel card = new JPanel(new BorderLayout(8, 8));
			card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(RetailPOSColors.border()),
					BorderFactory.createEmptyBorder(8, 10, 8, 10)));
			JPanel labels = new JPanel(new GridLayout(0, 1, 0, 4));
			JLabel customer = label(first.customer());
			customer.setFont(customer.getFont().deriveFont(java.awt.Font.BOLD));
			labels.add(customer);
			if (first.phone() != null && !first.phone().isBlank())
				labels.add(label(first.phone()));
			else
				labels.add(label(tr("pickup.receipt.noPhone")));
			for (var order : group) {
				labels.add(label(order.quantity() + " × " + order.product()));
				JLabel outcome = label(
						tr(order.included() ? "receiving.customerOrderIncluded" : "receiving.customerOrderShort"));
				outcome.setForeground(RetailPOSColors.inkMuted());
				labels.add(outcome);
			}
			card.add(labels, BorderLayout.NORTH);
			List<StockSessionRepository.CustomerOrderPreview> included = group.stream()
					.filter(StockSessionRepository.CustomerOrderPreview::included).toList();
			var outstanding = pending.stream().filter(order -> first.customerId().equals(order.customerId())).toList();
			if (!included.isEmpty() && !outstanding.isEmpty()) {
				JLabel warning = label(tr("receiving.otherPendingOrders"));
				warning.setName("receiving.order.pending." + index);
				warning.setFont(warning.getFont().deriveFont(java.awt.Font.BOLD));
				labels.add(warning);
				for (var order : outstanding)
					labels.add(label(order.quantity() + " × " + order.product()));
			}
			JButton whatsapp = new JButton(tr("customer.whatsapp.open"), PosIcons.whatsApp());
			whatsapp.setName("receiving.order.whatsapp." + index);
			whatsapp.setEnabled(!included.isEmpty() && CustomerWhatsApp.linkFor(first.phone()) != null);
			RetailPOSTheme.touchHeight(whatsapp, 48);
			whatsapp.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "pressed");
			whatsapp.getInputMap().put(KeyStroke.getKeyStroke("released ENTER"), "released");
			whatsapp.addActionListener(event -> open.accept(included));
			JCheckBox notifiedBox = new JCheckBox(tr("receiving.orderNotifiedOnConfirm"));
			notifiedBox.setToolTipText(tr("receiving.notificationDraftHelp"));
			notifiedBox.setName("receiving.order.notified." + index++);
			notifiedBox.setEnabled(!included.isEmpty());
			notifiedBox.setSelected(
					!included.isEmpty() && included.stream().allMatch(order -> notified.contains(order.id())));
			notifiedBox.setPreferredSize(new Dimension(notifiedBox.getPreferredSize().width,
					Math.max(com.formdev.flatlaf.util.UIScale.scale(48), notifiedBox.getPreferredSize().height)));
			notifiedBox.addActionListener(event -> mark.accept(included, notifiedBox.isSelected()));
			JPanel actions = new JPanel(new BorderLayout(0, 4));
			JPanel buttons = new JPanel(new GridLayout(0, 1, 0, 4));
			buttons.add(whatsapp);
			buttons.add(notifiedBox);
			actions.add(buttons, BorderLayout.CENTER);
			JLabel hint = label(tr("receiving.notificationDraftHelp"));
			hint.setForeground(RetailPOSColors.inkMuted());
			actions.add(hint, BorderLayout.SOUTH);
			if (CustomerWhatsApp.linkFor(first.phone()) == null)
				whatsapp.setToolTipText(tr("pickup.receipt.missingPhone"));
			card.add(actions, BorderLayout.SOUTH);
			add(card);
		}
		revalidate();
		repaint();
	}

	void showError() {
		removeAll();
		add(label(tr("receiving.customerOrdersFailed")));
		revalidate();
		repaint();
	}

	private static JLabel label(String text) {
		// Escape the HTML trigger as well as ordinary markup in customer/catalogue
		// text.
		String value = text == null ? "" : text;
		JLabel label = new JLabel();
		label.putClientProperty("html.disable", Boolean.TRUE);
		label.setText(value);
		label.setToolTipText(value);
		label.setMinimumSize(new Dimension(0, label.getPreferredSize().height));
		return label;
	}

	private static String tr(String key) {
		return AppLocal.getIntString(key);
	}

	@Override
	public Dimension getPreferredScrollableViewportSize() {
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(java.awt.Rectangle visible, int orientation, int direction) {
		return com.formdev.flatlaf.util.UIScale.scale(24);
	}

	@Override
	public int getScrollableBlockIncrement(java.awt.Rectangle visible, int orientation, int direction) {
		return Math.max(1, visible.height - getScrollableUnitIncrement(visible, orientation, direction));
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
