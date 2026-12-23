package com.openbravo.pos.customers;

import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.util.PosIcons;
import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Insets;
import java.net.URI;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** Explicit browser handoff only: no message is sent by the POS. */
final class CustomerWhatsApp extends JButton {
	private URI link;

	@FunctionalInterface
	interface LinkOpener {
		void open(URI uri) throws Exception;
	}

	CustomerWhatsApp(String phone) {
		this(phone, uri -> {
			if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
				throw new UnsupportedOperationException();
			Desktop.getDesktop().browse(uri);
		});
	}

	CustomerWhatsApp(String phone, LinkOpener opener) {
		super(PosIcons.whatsApp());
		getAccessibleContext().setAccessibleName(AppLocal.getIntString("customer.whatsapp.open"));
		putClientProperty(com.formdev.flatlaf.FlatClientProperties.MINIMUM_WIDTH, 0);
		setMargin(com.formdev.flatlaf.util.UIScale.scale(new Insets(4, 4, 4, 4)));
		Dimension size = getPreferredSize();
		// Compact secondary contact action: align with the phone, not payment buttons.
		int side = Math.max(com.formdev.flatlaf.util.UIScale.scale(32), Math.max(size.width, size.height));
		setPreferredSize(new Dimension(side, side));
		setPhone(phone);
		addActionListener(event -> {
			if (link == null)
				return;
			try {
				opener.open(link);
			} catch (Exception exception) {
				JPanel fallback = new JPanel(new BorderLayout(8, 8));
				fallback.add(new JLabel(AppLocal.getIntString("customer.whatsapp.browserUnavailable")),
						BorderLayout.NORTH);
				JTextField url = new JTextField(link.toString());
				url.setEditable(false);
				url.selectAll();
				fallback.add(url, BorderLayout.CENTER);
				JOptionPane.showMessageDialog(this, fallback, getAccessibleContext().getAccessibleName(),
						JOptionPane.INFORMATION_MESSAGE);
			}
		});
	}

	void setPhone(String phone) {
		link = linkFor(phone);
		setEnabled(link != null);
		setToolTipText(AppLocal.getIntString("customer.whatsapp.open")
				+ (link == null ? ": " + AppLocal.getIntString("customer.whatsapp.invalidPhone") : ""));
	}

	static URI linkFor(String phone) {
		if (phone == null || !phone.matches("[+0-9\\s().-]+"))
			return null;
		String formatted = phone.strip();
		if (formatted.indexOf('+') > 0 || formatted.lastIndexOf('+') > 0)
			return null;
		boolean international = formatted.startsWith("+") || formatted.startsWith("00");
		String digits = CustomerInfo.normalizePhone(formatted);
		if (formatted.startsWith("00"))
			digits = digits.substring(2);
		if (!international && digits.matches("[67][0-9]{8}"))
			digits = "34" + digits;
		else if (!international && digits.length() == 9)
			return null;
		return digits.matches("[1-9][0-9]{7,14}") ? URI.create("https://wa.me/" + digits) : null;
	}
}
