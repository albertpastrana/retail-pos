package com.openbravo.pos.customers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.Timer;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import org.junit.jupiter.api.Test;

class CustomerWhatsAppTest {
	@Test
	void translatedIconButtonKeepsCompactSizeAndSpaceBindingAtSupportedScales() throws Exception {
		String originalScale = System.getProperty("flatlaf.uiScale");
		Locale originalLocale = Locale.getDefault();
		javax.swing.LookAndFeel originalTheme = UIManager.getLookAndFeel();
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					Method reset = com.formdev.flatlaf.util.UIScale.class.getDeclaredMethod("tests_uninitialize");
					reset.setAccessible(true);
					RetailPOSTheme.registerDefaultsSource();
					for (String scale : new String[]{"1", "1.25", "1.5", "2"}) {
						System.setProperty("flatlaf.uiScale", scale);
						reset.invoke(null);
						for (boolean dark : new boolean[]{false, true}) {
							UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
							RetailPOSTheme.applyFonts();
							for (String language : new String[]{"en", "es", "ca"}) {
								AppLocal.setLocale(Locale.forLanguageTag(language));
								CustomerWhatsApp button = new CustomerWhatsApp("612345678", uri -> {
								});
								assertEquals(Float.parseFloat(scale),
										com.formdev.flatlaf.util.UIScale.getUserScaleFactor());
								assertTrue(
										button.getPreferredSize().height >= com.formdev.flatlaf.util.UIScale.scale(32));
								assertEquals(button.getPreferredSize().height, button.getPreferredSize().width);
								assertNotNull(button.getIcon());
								assertTrue(button.getText() == null || button.getText().isEmpty());
								assertNotNull(button.getInputMap().get(javax.swing.KeyStroke.getKeyStroke("SPACE")));
								assertTrue(button.getPreferredSize().width >= button.getIcon().getIconWidth()
										+ button.getInsets().left + button.getInsets().right);
							}
						}
					}
				} catch (Exception exception) {
					throw new RuntimeException(exception);
				}
			});
		} finally {
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			Method reset = com.formdev.flatlaf.util.UIScale.class.getDeclaredMethod("tests_uninitialize");
			reset.setAccessible(true);
			reset.invoke(null);
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
		}
	}

	@Test
	void browserFailureShowsSelectableLink() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			AtomicReference<Throwable> failure = new AtomicReference<>();
			CustomerWhatsApp button = new CustomerWhatsApp("612345678", uri -> {
				throw new java.io.IOException("Browser unavailable");
			});
			Timer closeFallback = new Timer(150, event -> {
				for (java.awt.Window window : java.awt.Window.getWindows()) {
					if (window instanceof JDialog dialog && dialog.isShowing()
							&& button.getAccessibleContext().getAccessibleName().equals(dialog.getTitle())) {
						try {
							JTextField url = find(dialog, JTextField.class);
							assertNotNull(url);
							assertEquals("https://wa.me/34612345678", url.getText());
							assertFalse(url.isEditable());
							assertTrue(url.isEnabled());
							assertNotNull(find(dialog, JOptionPane.class));
						} catch (Throwable error) {
							failure.set(error);
						} finally {
							dialog.dispose();
						}
					}
				}
			});
			closeFallback.setRepeats(false);
			closeFallback.start();
			try {
				button.doClick();
			} finally {
				closeFallback.stop();
			}
			if (failure.get() != null)
				throw new AssertionError(failure.get());
		});
	}

	@Test
	void normalizesOnlyPhoneNumbersWithoutAddingMessages() {
		for (String phone : new String[]{"612345678", "+34 612 345 678", "0034 (612) 345-678", "34612345678"})
			assertEquals(URI.create("https://wa.me/34612345678"), CustomerWhatsApp.linkFor(phone));
		assertEquals(URI.create("https://wa.me/34712345678"), CustomerWhatsApp.linkFor("712345678"));
		assertEquals(URI.create("https://wa.me/447700900123"), CustomerWhatsApp.linkFor("+44 7700 900123"));
		for (String phone : new String[]{null, "", " ", "123", "934567890", "000", "+0123456789", "1234567890123456",
				"612345678 ext 2", "612345678/712345678", "34+612345678", "++34612345678",
				"https://evil.example/612345678", "612345678?text=hello"})
			assertNull(CustomerWhatsApp.linkFor(phone), String.valueOf(phone));
	}

	@Test
	void prefilledMessagesBypassShortLinkRedirectAndPreserveUnicode() {
		for (String phone : new String[]{"612345678", "+34 612 345 678", "0034 (612) 345-678", "34612345678"}) {
			URI link = CustomerWhatsApp.linkFor(phone, "Gràcies! 🤗");
			assertEquals(
					URI.create("https://api.whatsapp.com/send?phone=34612345678&text=Gr%C3%A0cies%21+%F0%9F%A4%97"),
					link);
			for (String text : new String[]{"Ready for pickup! 🤗", "¡Ya está aquí! 🤗", "Ja és aquí! 🤗",
					"Gràcies & fins aviat + 100%\n☺ ❤️ 👩‍💻"}) {
				link = CustomerWhatsApp.linkFor(phone, text);
				assertEquals("https", link.getScheme());
				assertEquals("api.whatsapp.com", link.getHost());
				assertEquals("/send", link.getPath());
				assertTrue(link.getRawQuery().startsWith("phone=34612345678&text="));
				assertEquals(text, URLDecoder.decode(link.getRawQuery().split("&text=", 2)[1], StandardCharsets.UTF_8));
				assertNull(link.getFragment());
			}
			for (String text : new String[]{null, "", " \n\t"})
				assertEquals(CustomerWhatsApp.linkFor(phone), CustomerWhatsApp.linkFor(phone, text));
		}
		assertTrue(CustomerWhatsApp.linkFor("+44 7700 900123", "🤗").getRawQuery().startsWith("phone=447700900123&"));
		for (String phone : new String[]{null, "", "123", "934567890", "612345678?text=hello"})
			assertNull(CustomerWhatsApp.linkFor(phone, "🤗"));
	}

	@Test
	void clickUsesCurrentPhoneAndDisabledButtonDoesNothing() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			AtomicReference<URI> opened = new AtomicReference<>();
			CustomerWhatsApp button = new CustomerWhatsApp(null, opened::set);
			assertFalse(button.isEnabled());
			button.doClick();
			assertNull(opened.get());
			button.setPhone("612 345 678");
			assertTrue(button.isEnabled());
			assertTrue(button.isFocusable());
			assertTrue(button.getPreferredSize().height >= 32);
			button.doClick();
			assertEquals(URI.create("https://wa.me/34612345678"), opened.getAndSet(null));
			button.setPhone("+44 7700 900123");
			button.doClick();
			assertEquals(URI.create("https://wa.me/447700900123"), opened.getAndSet(null));
			button.setPhone("");
			button.doClick();
			assertNull(opened.get());
		});
	}

	@Test
	void customerDetailsFitTranslatedActionAndRefreshWhenPhoneChanges() throws Exception {
		Locale original = Locale.getDefault();
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					for (boolean dark : new boolean[]{false, true}) {
						UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
						RetailPOSTheme.applyFonts();
						for (String language : new String[]{"en", "es", "ca"}) {
							AppLocal.setLocale(Locale.forLanguageTag(language));
							CustomersPanel panel = new CustomersPanel();
							CustomerInfoExt customer = new CustomerInfoExt("whatsapp-test");
							customer.setName("Test customer");
							customer.setPhone("612345678");
							customer.setVisible(true);
							Method show = CustomersPanel.class.getDeclaredMethod("showCustomer", CustomerInfoExt.class);
							show.setAccessible(true);
							show.invoke(panel, customer);
							field(panel, "tabs", JTabbedPane.class).setSelectedIndex(4);
							CustomerWhatsApp button = field(panel, "whatsApp", CustomerWhatsApp.class);
							assertEquals(AppLocal.getIntString("customer.whatsapp.open"),
									button.getAccessibleContext().getAccessibleName());
							assertEquals(AppLocal.getIntString("customer.whatsapp.open"), button.getToolTipText());
							assertNotNull(button.getIcon());
							assertTrue(button.getText() == null || button.getText().isEmpty());
							CustomerWhatsApp header = field(panel, "headerWhatsApp", CustomerWhatsApp.class);
							assertEquals(URI.create("https://wa.me/34612345678"), field(header, "link", URI.class));
							assertEquals(AppLocal.getIntString("customer.whatsapp.open"), header.getToolTipText());
							for (int width : new int[]{900, 1200, 1600}) {
								panel.setSize(width, 800);
								layout(panel);
								JTabbedPane tabs = field(panel, "tabs", JTabbedPane.class);
								for (int tab = 0; tab < tabs.getTabCount(); tab++) {
									tabs.setSelectedIndex(tab);
									layout(panel);
									assertTrue(header.isEnabled());
									assertTrue(header.getWidth() >= header.getPreferredSize().width);
									assertTrue(header.getX() + header.getWidth() <= header.getParent().getWidth(),
											language + " header at width=" + width);
									javax.swing.JLabel status = field(panel, "detailStatus", javax.swing.JLabel.class);
									assertEquals(status.getParent(), header.getParent());
									assertTrue(header.getX() > status.getX() + status.getWidth());
								}
								tabs.setSelectedIndex(4);
								layout(panel);
								assertTrue(button.isEnabled());
								assertTrue(button.getWidth() >= button.getPreferredSize().width,
										language + " width=" + width + " button=" + button.getWidth());
								assertTrue(button.getHeight() >= 32);
								JTextField phone = field(panel, "phone", JTextField.class);
								assertEquals(phone.getParent(), button.getParent());
								assertEquals(phone.getY(), button.getY());
								assertTrue(button.getX() > phone.getX() + phone.getWidth());
								assertEquals(button.getPreferredSize().width, button.getWidth());
								Path directory = Path.of("build/reports/customer-whatsapp");
								Files.createDirectories(directory);
								BufferedImage image = new BufferedImage(width, 800, BufferedImage.TYPE_INT_RGB);
								var graphics = image.createGraphics();
								panel.printAll(graphics);
								graphics.dispose();
								ImageIO.write(image, "png",
										directory.resolve(language + "-" + dark + "-" + width + ".png").toFile());
							}
							JTextField phone = field(panel, "phone", JTextField.class);
							phone.setText("");
							assertFalse(button.isEnabled());
							phone.setText("invalid");
							assertFalse(button.isEnabled());
							phone.setText("712345678");
							assertTrue(button.isEnabled());
							assertEquals(URI.create("https://wa.me/34612345678"), field(header, "link", URI.class),
									"Header uses displayed saved phone, not an unsaved draft");
							for (String nextPhone : new String[]{null, "123", "+44 7700 900123"}) {
								CustomerInfoExt next = new CustomerInfoExt("next");
								next.setName("Next customer");
								next.setVisible(true);
								next.setPhone(nextPhone);
								show.invoke(panel, next);
								assertEquals(CustomerWhatsApp.linkFor(nextPhone), field(header, "link", URI.class));
								assertEquals(CustomerWhatsApp.linkFor(nextPhone) != null, header.isEnabled());
							}
							Method clear = CustomersPanel.class.getDeclaredMethod("clearDetail");
							clear.setAccessible(true);
							clear.invoke(panel);
							assertFalse(header.isEnabled());
						}
					}
				} catch (Exception exception) {
					throw new RuntimeException(exception);
				}
			});
		} finally {
			AppLocal.setLocale(original);
		}
	}

	private static <T> T field(Object target, String name, Class<T> type) throws Exception {
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return type.cast(field.get(target));
	}

	private static void layout(Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents())
			if (child instanceof Container container)
				layout(container);
	}

	private static <T> T find(Container parent, Class<T> type) {
		for (Component child : parent.getComponents()) {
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
