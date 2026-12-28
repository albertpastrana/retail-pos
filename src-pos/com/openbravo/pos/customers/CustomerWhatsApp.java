package com.openbravo.pos.customers;

import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.util.PosIcons;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Insets;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** Explicit browser handoff only: no message is sent by the POS. */
public final class CustomerWhatsApp extends JButton {
	private URI link;

	@FunctionalInterface
	interface LinkOpener {
		void open(URI uri) throws Exception;
	}

	public CustomerWhatsApp(String phone) {
		this(phone, CustomerWhatsApp::browse);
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
		addActionListener(event -> open(this, link, opener));
	}

	public static void open(Component parent, String phone) {
		open(parent, linkFor(phone), CustomerWhatsApp::browse);
	}

	public static void open(Component parent, String phone, String message) {
		open(parent, linkFor(phone, message), CustomerWhatsApp::browse);
	}

	public static URI linkFor(String phone, String message) {
		URI recipient = linkFor(phone);
		return recipient == null
				? null
				: message == null || message.isBlank()
						? recipient
						// wa.me can replace valid emoji with U+FFFD during its redirect.
						: URI.create("https://api.whatsapp.com/send?phone=" + recipient.getPath().substring(1)
								+ "&text=" + URLEncoder.encode(message, StandardCharsets.UTF_8));
	}

	private static void browse(URI uri) throws Exception {
		if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
			throw new UnsupportedOperationException();
		Desktop.getDesktop().browse(uri);
	}

	private static void open(Component parent, URI link, LinkOpener opener) {
		if (link == null)
			return;
		try {
			opener.open(link);
		} catch (Exception exception) {
			JPanel fallback = new JPanel(new BorderLayout(8, 8));
			fallback.add(new JLabel(AppLocal.getIntString("customer.whatsapp.browserUnavailable")), BorderLayout.NORTH);
			// A prefilled message can make the URI long; keep it horizontally
			// scrollable instead of expanding the fallback beyond the screen.
			JTextField url = new JTextField(link.toString(), 40);
			url.setEditable(false);
			url.selectAll();
			fallback.add(url, BorderLayout.CENTER);
			JOptionPane.showMessageDialog(parent, fallback, AppLocal.getIntString("customer.whatsapp.open"),
					JOptionPane.INFORMATION_MESSAGE);
		}
	}

	public void setPhone(String phone) {
		link = linkFor(phone);
		setEnabled(link != null);
		setToolTipText(AppLocal.getIntString("customer.whatsapp.open")
				+ (link == null ? ": " + AppLocal.getIntString("customer.whatsapp.invalidPhone") : ""));
	}

	public static URI linkFor(String phone) {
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
