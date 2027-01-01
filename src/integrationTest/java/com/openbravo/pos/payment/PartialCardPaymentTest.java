package com.openbravo.pos.payment;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.beans.JNumberKeys;
import com.openbravo.format.Formats;
import com.openbravo.pos.forms.AppLocal;
import java.awt.Component;
import java.awt.Container;
import java.util.Locale;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class PartialCardPaymentTest {
	@Test
	void acceptsPartialAmountsAndRejectsInvalidInputInAllLanguages() throws Exception {
		Locale before = Locale.getDefault();
		try {
			for (String language : new String[]{"en", "es", "ca"}) {
				AppLocal.setLocale(Locale.forLanguageTag(language));
				SwingUtilities.invokeAndWait(() -> {
					Status status = new Status();
					JPaymentMagcard card = new JPaymentMagcard(null, status);
					card.activate(null, 50, "sale");
					JTextField amount = find(card, JTextField.class);
					JButton add = find(card, JButton.class);
					assertTrue(status.complete);
					assertEquals(50, card.getPaymentAmount());
					assertFalse(add.isEnabled());
					assertTrue(amount.isEditable());
					for (String text : new String[]{"20", "20.50", "20,50"}) {
						amount.setText(text);
						assertTrue(status.positive);
						assertFalse(status.complete);
						assertTrue(add.isEnabled());
						double expected = Double.parseDouble(text.replace(',', '.'));
						assertEquals(expected, card.getPaymentAmount());
						PaymentInfoMagcard info = (PaymentInfoMagcard) card.executePayment();
						assertEquals(expected, info.getTotal());
						assertEquals("sale", info.getTransactionID());
						assertTrue(info.isPaymentOK());
						add.doClick(0);
					}
					assertEquals(3, status.added);
					for (String text : new String[]{"", "0", "-1", "51", "50.01", "5..0", "1,2.3", "NaN", "Infinity",
							"20x", "20.001", "0.001", "1e1", " 20", "9".repeat(400)}) {
						amount.setText(text);
						assertFalse(status.positive, text);
						assertFalse(status.complete, text);
						assertFalse(add.isEnabled(), text);
						assertNull(card.getPaymentAmount(), text);
						assertNull(card.executePayment(), text);
					}
					// Touch keypad replaces the current selection, like physical typing.
					amount.selectAll();
					JNumberKeys keys = find(card, JNumberKeys.class);
					button(keys, "2").doClick(0);
					button(keys, "0").doClick(0);
					assertEquals("20", amount.getText());
					assertEquals(20, card.executePayment().getTotal());
					card.activate(null, 30.000000000000004, "next");
					assertTrue(status.complete);
					assertEquals(30, card.executePayment().getTotal());
					assertEquals("next", ((PaymentInfoMagcard) card.executePayment()).getTransactionID());
					card.activate(null, -50, "refund");
					assertFalse(amount.isEditable());
					assertFalse(add.isEnabled());
					assertTrue(status.complete);
					assertEquals("magcardrefund", card.executePayment().getName());
					assertEquals(-50, card.executePayment().getTotal());
					card.activate(null, 0, "zero");
					assertTrue(status.complete);
					assertEquals(0, card.executePayment().getTotal());
				});
			}
		} finally {
			AppLocal.setLocale(before);
		}
	}

	@Test
	void labelsAndTouchControlsFitBothThemesAndLargeFonts() throws Exception {
		Locale before = Locale.getDefault();
		LookAndFeel previous = UIManager.getLookAndFeel();
		java.util.Map<String, java.awt.Font> originalFonts = new java.util.HashMap<>();
		for (String key : new String[]{"Label.font", "TextField.font", "Button.font"})
			originalFonts.put(key, UIManager.getFont(key));
		try {
			com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
			for (LookAndFeel look : new LookAndFeel[]{new com.formdev.flatlaf.FlatLightLaf(),
					new com.formdev.flatlaf.FlatDarkLaf()}) {
				UIManager.setLookAndFeel(look);
				for (int scale : new int[]{1, 2}) {
					for (String key : new String[]{"Label.font", "TextField.font", "Button.font"}) {
						java.awt.Font font = originalFonts.get(key);
						UIManager.put(key, font.deriveFont(font.getSize2D() * scale));
					}
					for (String language : new String[]{"en", "es", "ca"}) {
						AppLocal.setLocale(Locale.forLanguageTag(language));
						SwingUtilities.invokeAndWait(() -> {
							JPaymentMagcard card = new JPaymentMagcard(null, new Status());
							card.activate(null, 50, "layout");
							card.setSize(card.getPreferredSize());
							layout(card);
							JButton add = find(card, JButton.class);
							assertEquals(AppLocal.getIntString("button.card.addpartial"), add.getText());
							assertTrue(add.getWidth() >= add.getFontMetrics(add.getFont()).stringWidth(add.getText())
									+ add.getInsets().left + add.getInsets().right);
							JTextField amount = find(card, JTextField.class);
							assertTrue(amount.getHeight() >= 48);
							JTextArea hint = named(card, "cardFeedback", JTextArea.class);
							assertTrue(hint.getText().contains(Formats.CURRENCY.formatValue(50.0)));
							assertFalse(hint.getText().contains("{0}"));
							assertTrue(amount.getBounds().x + amount.getWidth() <= amount.getParent().getWidth());
						});
					}
				}
			}
		} finally {
			UIManager.setLookAndFeel(previous);
			originalFonts.forEach(UIManager::put);
			AppLocal.setLocale(before);
		}
	}

	static void layout(Container root) {
		root.doLayout();
		for (Component child : root.getComponents())
			if (child instanceof Container container)
				layout(container);
	}

	static JButton button(Container root, String text) {
		for (Component child : root.getComponents()) {
			if (child instanceof JButton button && text.equals(button.getText()))
				return button;
			if (child instanceof Container container) {
				JButton found = button(container, text);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	static <T extends Component> T find(Container root, Class<T> type) {
		return named(root, null, type);
	}

	static <T extends Component> T named(Container root, String name, Class<T> type) {
		for (Component child : root.getComponents()) {
			if (type.isInstance(child) && (name == null || name.equals(child.getName())))
				return type.cast(child);
			if (child instanceof Container container) {
				T found = named(container, name, type);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private static final class Status implements JPaymentNotifier {
		boolean positive;
		boolean complete;
		int added;

		public void setStatus(boolean positive, boolean complete) {
			this.positive = positive;
			this.complete = complete;
		}
		public boolean isVoucherSelected(String code) {
			return false;
		}
		public void addSelectedPayment() {
			added++;
		}
	}
}
