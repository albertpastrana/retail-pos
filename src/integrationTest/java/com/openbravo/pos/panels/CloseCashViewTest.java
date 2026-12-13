package com.openbravo.pos.panels;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.loader.DataRead;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class CloseCashViewTest {

	@Test
	void translatedStatesFitAndExposeOnlyTheirActions() throws Exception {
		Locale original = Locale.getDefault();
		LookAndFeel laf = UIManager.getLookAndFeel();
		String scale = System.getProperty("flatlaf.uiScale");
		var currency = com.openbravo.format.Formats.class.getDeclaredField("m_currencyformat");
		currency.setAccessible(true);
		Object originalCurrency = currency.get(null);
		com.openbravo.format.Formats.setCurrencyPattern("#,##0.00 '€'");
		try {
			for (String zoom : List.of("1", "1.25", "1.5")) {
				System.setProperty("flatlaf.uiScale", zoom);
				for (boolean dark : new boolean[]{false, true}) {
					for (String language : List.of("en", "es", "ca")) {
						AppLocal.setLocale(Locale.forLanguageTag(language));
						SwingUtilities.invokeAndWait(() -> {
							try {
								RetailPOSTheme.registerDefaultsSource();
								UIManager.setLookAndFeel(dark
										? new com.formdev.flatlaf.FlatDarkLaf()
										: new com.formdev.flatlaf.FlatLightLaf());
								assertEquals(Float.parseFloat(zoom),
										com.formdev.flatlaf.util.UIScale.getUserScaleFactor(), 0.01);
								int[] actions = new int[3];
								CloseCashView view = new CloseCashView(() -> actions[0]++, () -> actions[1]++,
										() -> actions[2]++);
								PaymentsModel model = PaymentsModel.emptyInstance();
								set(model, "m_iSeq", 482);
								set(model, "m_iPayments", 38);
								set(model, "receiptCount", 37);
								set(model, "m_dSalesBase", 1061.65);
								set(model, "m_dSalesTaxes", 222.95);
								var tax = new PaymentsModel.SalesLine();
								tax.readValues(read("IVA 21%", 222.95, 1061.65));
								model.getSaleLines().add(tax);
								model.getPaymentLines().add(payment("cash", 436.30, 15));
								model.getPaymentLines().add(payment("cashrefund", -24, 1));
								model.getPaymentLines().add(payment("magcard", 872.30, 21));
								model.getPaymentLines().add(payment("cashin", 150, 1));
								model.getPaymentLines().add(payment("paperin", 900, 1));
								set(model, "m_dDateStart", new Date());
								ClosedCashInfo latest = new ClosedCashInfo();
								latest.readValues(read("closed", "this-till", 481, new Date(), new Date(), 100.0));
								for (boolean open : new boolean[]{true, false}) {
									if (open)
										view.showSession(model);
									else
										view.showUnopened(latest);
									if (open) {
										List<String> labels = labels(view);
										assertTrue(labels
												.contains(com.openbravo.format.Formats.CURRENCY.formatValue(562.30)));
										assertFalse(labels
												.contains(com.openbravo.format.Formats.CURRENCY.formatValue(900.0)));
										assertFalse(labels.contains(AppLocal.getIntString("closecash.cashout")));
									}
									for (int width : new int[]{800, 1000, 1280}) {
										view.setSize(width, 940);
										for (int pass = 0; pass < 8; pass++)
											layout(view);
										check(view, language + "/" + dark + "/" + zoom + "/" + width);
										if (width == 1280 && language.equals("ca") && zoom.equals("1")) {
											Path output = Path.of("build/close-cash-preview",
													(dark ? "dark-" : "light-") + (open ? "open" : "unopened")
															+ ".png");
											Files.createDirectories(output.getParent());
											BufferedImage image = new BufferedImage(width, 940,
													BufferedImage.TYPE_INT_RGB);
											Graphics2D graphics = image.createGraphics();
											view.printAll(graphics);
											graphics.dispose();
											ImageIO.write(image, "png", output.toFile());
										}
									}
									List<JButton> buttons = buttons(view);
									assertEquals(open ? 2 : 1, buttons.size());
									for (JButton button : buttons)
										button.doClick();
								}
								assertArrayEquals(new int[]{1, 1, 1}, actions);
								view.showUnavailable();
								assertTrue(buttons(view).isEmpty());
							} catch (Exception e) {
								throw new RuntimeException(e);
							}
						});
					}
				}
			}
		} finally {
			currency.set(null, originalCurrency);
			AppLocal.setLocale(original);
			if (scale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", scale);
			UIManager.setLookAndFeel(laf);
		}
	}

	private static PaymentsModel.PaymentsLine payment(String type, double amount, int count) throws Exception {
		PaymentsModel.PaymentsLine line = new PaymentsModel.PaymentsLine();
		line.readValues(read(type, amount, null, count));
		return line;
	}

	private static DataRead read(Object... values) {
		return (DataRead) Proxy.newProxyInstance(DataRead.class.getClassLoader(), new Class[]{DataRead.class},
				(proxy, method, args) -> values[(Integer) args[0] - 1]);
	}

	private static void set(PaymentsModel model, String name, Object value) throws Exception {
		var field = PaymentsModel.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(model, value);
	}

	private static void layout(Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents())
			if (child instanceof Container container)
				layout(container);
	}

	private static void check(Container parent, String context) {
		for (Component child : parent.getComponents()) {
			if (!child.isVisible())
				continue;
			if (child instanceof JLabel label) {
				assertTrue(label.getWidth() >= label.getPreferredSize().width, context + ": clipped " + label.getText()
						+ " " + label.getBounds() + " pref=" + label.getPreferredSize());
				assertTrue(label.getHeight() >= label.getPreferredSize().height,
						context + ": clipped height " + label.getText());
			}
			if (child instanceof JButton button && button.getText() != null && !button.getText().isBlank()) {
				assertTrue(button.getWidth() >= button.getPreferredSize().width,
						context + ": button " + button.getText());
				assertTrue(button.getHeight() >= com.formdev.flatlaf.util.UIScale.scale(48));
			}
			if (child instanceof Container container)
				check(container, context);
		}
	}

	private static List<String> labels(Container parent) {
		List<String> result = new ArrayList<>();
		for (Component child : parent.getComponents()) {
			if (child instanceof JLabel label)
				result.add(label.getText());
			if (child instanceof Container container)
				result.addAll(labels(container));
		}
		return result;
	}

	private static List<JButton> buttons(Container parent) {
		List<JButton> result = new ArrayList<>();
		for (Component child : parent.getComponents()) {
			if (child instanceof JButton button && button.getText() != null && !button.getText().isBlank())
				result.add(button);
			if (child instanceof Container container)
				result.addAll(buttons(container));
		}
		return result;
	}
}
