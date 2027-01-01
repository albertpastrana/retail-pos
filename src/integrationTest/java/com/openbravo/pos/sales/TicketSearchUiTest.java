package com.openbravo.pos.sales;

import static org.assertj.core.api.Assertions.assertThat;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.DataLogicCustomers;
import com.openbravo.pos.forms.*;
import com.openbravo.pos.payment.PaymentInfoCash;
import com.openbravo.pos.printer.DeviceTicket;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.ticket.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class TicketSearchUiTest {
	@Test
	void typingDebouncesEnterAppliesAndDownHandsOffToResults() throws Exception {
		AtomicInteger searches = new AtomicInteger();
		AtomicInteger handoffs = new AtomicInteger();
		CountDownLatch searched = new CountDownLatch(1);
		TicketSearchPanel[] controls = new TicketSearchPanel[1];
		SwingUtilities.invokeAndWait(() -> {
			controls[0] = new TicketSearchPanel(() -> {
				searches.incrementAndGet();
				searched.countDown();
			}, handoffs::incrementAndGet);
			JTextField text = named(controls[0], "ticketSearch.text", JTextField.class);
			for (String value : List.of("s", "sh", "shirt"))
				text.setText(value);
			assertThat(searches).hasValue(0);
		});
		try {
			assertThat(searched.await(5, TimeUnit.SECONDS)).isTrue();
			SwingUtilities.invokeAndWait(() -> {
				assertThat(searches).hasValue(1);
				JTextField text = named(controls[0], "ticketSearch.text", JTextField.class);
				text.setText("0098765432101");
				text.postActionEvent(); // scanner's Enter suffix
				assertThat(searches).hasValue(2);
				text.setText("shirt blue");
				key(text, "DOWN");
				assertThat(searches).hasValue(3);
				assertThat(handoffs).hasValue(1);
				key(text, "ESCAPE");
				assertThat(text.getText()).isEmpty();
				controls[0].stop();
			});
		} finally {
			SwingUtilities.invokeAndWait(() -> controls[0].stop());
		}
	}

	@Test
	void inlineResultsSelectionClearingAndFailureKeepPreviewAndActionsInSync() throws Exception {
		Fixture fixture = new Fixture();
		try {
			SwingUtilities.invokeAndWait(() -> {
				JTicketsBagTicket bag = fixture.bag();
				try {
					bag.activate();
					JTextField text = named(bag, "ticketSearch.text", JTextField.class);
					JTable table = field(bag, "m_jRecentTickets", JTable.class);
					assertThat(text.isFocusable()).isTrue();
					assertThat(table.isFocusable()).isTrue();
					search(text, "VAL10");
					assertThat(table.getRowCount()).isEqualTo(2);
					assertThat(current(bag).getId()).isEqualTo(fixture.second.getId());
					assertThat(field(bag, "m_jPrint", JButton.class).isEnabled()).isTrue();
					// A single row selection, including the table's existing Down action,
					// uses the real loadTicket/preview path without a chooser dialog.
					key(text, "DOWN");
					table.getActionMap().get("selectNextRow").actionPerformed(new ActionEvent(table, 0, ""));
					assertThat(current(bag).getId()).isEqualTo(fixture.first.getId());
					table.setRowSelectionInterval(0, 0);
					assertThat(current(bag).getId()).isEqualTo(fixture.second.getId());
					JToggleButton toggle = named(bag, "ticketSearch.filters", JToggleButton.class);
					toggle.doClick(0);
					named(bag, "ticketSearch.amount", JTextField.class).setText("10");
					text.postActionEvent();
					assertThat(table.getRowCount()).isEqualTo(1);
					assertThat(current(bag).getId()).isEqualTo(fixture.first.getId());
					toggle.doClick(0);
					assertThat(toggle.getText()).isEqualTo(AppLocal.getIntString("ticketsearch.filters.active"));
					assertThat(table.getRowCount()).isEqualTo(1);
					named(bag, "ticketSearch.clear", JButton.class).doClick(0);
					assertThat(text.getText()).isEmpty();
					assertThat(table.getRowCount()).isEqualTo(2);
					assertThat(toggle.getText()).isEqualTo(AppLocal.getIntString("ticketsearch.filters"));
					search(text, "no-such-product");
					assertEmpty(bag, table, "message.ticketfilter.empty");
					search(text, "VAL10");
					fixture.sales.fail = true;
					search(text, "VAL10");
					assertEmpty(bag, table, "ticketsearch.error");
					fixture.sales.fail = false;
					search(text, "VAL10");
					assertThat(table.getRowCount()).isEqualTo(2);
					named(bag, "ticketSearch.amount", JTextField.class).setText("invalid");
					text.postActionEvent();
					assertEmpty(bag, table, "ticketsearch.error");
					named(bag, "ticketSearch.clear", JButton.class).doClick(0);
					search(text, ReceiptBarcode.encode(fixture.first));
					assertThat(table.getRowCount()).isEqualTo(1);
					assertThat(current(bag).getId()).isEqualTo(fixture.first.getId());
					// Preserve the separate direct receipt/barcode handoff.
					bag.scanReceipt(ReceiptBarcode.encode(fixture.first));
					assertThat(current(bag).getId()).isEqualTo(fixture.first.getId());
					assertThat(Window.getWindows())
							.noneMatch(window -> window instanceof JDialog && window.isShowing());
				} finally {
					bag.deactivate();
				}
			});
		} finally {
			fixture.close();
		}
	}

	@Test
	void translatedInlineControlsFitAndRenderAtSupportedSizesAndScales() throws Exception {
		Locale locale = Locale.getDefault();
		LookAndFeel look = UIManager.getLookAndFeel();
		String oldScale = System.getProperty("flatlaf.uiScale");
		Fixture fixture = new Fixture();
		try {
			RetailPOSTheme.registerDefaultsSource();
			for (String language : List.of("en", "es", "ca"))
				for (String scale : List.of("1.0", "1.25", "1.5", "2.0"))
					for (boolean dark : new boolean[]{false, true}) {
						System.setProperty("flatlaf.uiScale", scale);
						resetScale();
						UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
						RetailPOSTheme.applyFonts();
						AppLocal.setLocale(Locale.forLanguageTag(language));
						SwingUtilities.invokeAndWait(() -> {
							JTicketsBagTicket bag = fixture.bag();
							try {
								bag.activate();
								JTextField text = named(bag, "ticketSearch.text", JTextField.class);
								search(text, "VAL10");
								JToggleButton toggle = named(bag, "ticketSearch.filters", JToggleButton.class);
								toggle.doClick(0);
								named(bag, "ticketSearch.amount", JTextField.class).setText("10");
								text.postActionEvent();
								for (int width : new int[]{1024, 1280}) {
									bag.setSize(width, 768);
									layout(bag);
									layout(bag);
									TicketSearchPanel panel = field(bag, "ticketSearch", TicketSearchPanel.class);
									assertControlsFit(panel, panel);
									assertThat(text.getWidth()).as(language + " " + scale + " search field")
											.isGreaterThan(160);
									assertThat(field(bag, "m_jPanelTicket", JPanel.class).getWidth()).isPositive();
									if (width == 1280 && scale.equals("1.0")) {
										capture(bag, language + (dark ? "-dark" : "-light") + "-filters");
										toggle.doClick(0);
										layout(bag);
										capture(bag, language + (dark ? "-dark" : "-light") + "-search");
										toggle.doClick(0);
									}
								}
							} catch (Exception exception) {
								throw new AssertionError(exception);
							} finally {
								bag.deactivate();
							}
						});
					}
		} finally {
			fixture.close();
			if (oldScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", oldScale);
			resetScale();
			UIManager.setLookAndFeel(look);
			AppLocal.setLocale(locale);
			RetailPOSTheme.applyFonts();
		}
	}

	private static void assertEmpty(JTicketsBagTicket bag, JTable table, String status) {
		assertThat(table.getRowCount()).isZero();
		assertThat(current(bag)).isNull();
		assertThat(field(bag, "m_jTicketId", JLabel.class).getText()).isNullOrEmpty();
		for (String name : List.of("m_jEdit", "m_jRefund", "m_jPrint", "m_jGiftPrint"))
			assertThat(field(bag, name, JButton.class).isEnabled()).as(name).isFalse();
		assertThat(named(bag, "ticketSearch.status", JLabel.class).getText()).isEqualTo(AppLocal.getIntString(status));
	}

	private static void search(JTextField text, String value) {
		text.setText(value);
		text.postActionEvent();
	}

	private static TicketInfo current(JTicketsBagTicket bag) {
		return field(bag, "m_ticket", TicketInfo.class);
	}

	private static void key(JComponent component, String stroke) {
		Object binding = component.getInputMap().get(KeyStroke.getKeyStroke(stroke));
		assertThat(binding).isNotNull();
		component.getActionMap().get(binding).actionPerformed(new ActionEvent(component, 0, stroke));
	}

	private static void resetScale() throws Exception {
		var reset = UIScale.class.getDeclaredMethod("tests_uninitialize");
		reset.setAccessible(true);
		reset.invoke(null);
	}

	private static void assertControlsFit(Container root, Container panel) {
		for (Component child : root.getComponents()) {
			if (!child.isVisible())
				continue;
			Rectangle bounds = SwingUtilities.convertRectangle(child.getParent(), child.getBounds(), panel);
			assertThat(new Rectangle(panel.getSize()).contains(bounds)).as("inside search panel: " + child.getName())
					.isTrue();
			if (child instanceof AbstractButton button && button.getText() != null && !button.getText().isEmpty())
				assertThat(button.getWidth()).as(button.getText())
						.isGreaterThanOrEqualTo(button.getFontMetrics(button.getFont()).stringWidth(button.getText())
								+ button.getInsets().left + button.getInsets().right);
			if (child instanceof JLabel label)
				assertThat(label.getWidth()).as(label.getText()).isGreaterThanOrEqualTo(label.getPreferredSize().width);
			if (child instanceof Container container)
				assertControlsFit(container, panel);
		}
	}

	private static void layout(Container root) {
		root.doLayout();
		for (Component child : root.getComponents())
			if (child instanceof Container container)
				layout(container);
	}

	private static void capture(JComponent component, String name) throws Exception {
		Path directory = Path.of(System.getProperty("pos.test.outputDir", "build"), "test-screenshots",
				"ticket-search");
		Files.createDirectories(directory);
		BufferedImage image = new BufferedImage(component.getWidth(), component.getHeight(),
				BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = image.createGraphics();
		try {
			component.printAll(graphics);
		} finally {
			graphics.dispose();
		}
		ImageIO.write(image, "png", directory.resolve(name + ".png").toFile());
	}

	private static <T> T field(Object object, String name, Class<T> type) {
		try {
			Field field = object.getClass().getDeclaredField(name);
			field.setAccessible(true);
			return type.cast(field.get(object));
		} catch (ReflectiveOperationException exception) {
			throw new AssertionError(exception);
		}
	}

	private static <T extends Component> T named(Container root, String name, Class<T> type) {
		for (Component child : root.getComponents()) {
			if (name.equals(child.getName()) && type.isInstance(child))
				return type.cast(child);
			if (child instanceof Container container) {
				T found = named(container, name, type);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private static class FailingSales extends DataLogicSales {
		boolean fail;
		@Override
		public List<FindTicketsInfo> searchTickets(TicketSearchFilter filter) throws BasicException {
			if (fail)
				throw new BasicException("Simulated search failure");
			return super.searchTickets(filter);
		}
	}

	private static class Fixture implements AutoCloseable {
		final Session session;
		final FailingSales sales = new FailingSales();
		final DataLogicSystem system = new DataLogicSystem();
		final DataLogicCustomers customers = new DataLogicCustomers();
		final AppView app;
		final TicketInfo first;
		final TicketInfo second;

		Fixture() throws Exception {
			String url = "jdbc:derby:memory:ticketSearchUi" + UUID.randomUUID() + ";create=true";
			BrandServiceTest.migrate(url);
			session = new Session(url, null, null);
			sales.init(session);
			system.init(session);
			customers.init(session);
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CLOSEDCASH VALUES ('search-cash', 'search-host', 1, CURRENT_TIMESTAMP, NULL)");
			}
			first = sale(1);
			second = sale(2);
			var user = new AppUser("0", "Administrator", "", null, "0", null);
			user.fillPermissions(system);
			AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class}, (proxy, method, args) -> user);
			AppProperties config = new EmbeddedBarcodeTest.Settings();
			DeviceTicket printer = new DeviceTicket();
			app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> switch (method.getName()) {
						case "getBean" -> args[0] == DataLogicSystem.class
								? system
								: args[0] == DataLogicCustomers.class ? customers : sales;
						case "getAppUserView" -> userView;
						case "getProperties" -> config;
						case "getSession" -> session;
						case "getDeviceTicket" -> printer;
						case "getInventoryLocation" -> "0";
						default -> null;
					});
		}

		TicketInfo sale(int units) throws Exception {
			TicketInfo ticket = new TicketInfo();
			ticket.setUser(new UserInfo("0", "Administrator"));
			ticket.setActiveCash("search-cash");
			TaxInfo tax = new TaxInfo("000", "Tax Exempt", "000", new Date(0), null, null, 0.0, false, null);
			ticket.addLine(new TicketLineInfo("gift-voucher-10", "Test product", "000", units, 10, tax));
			ticket.getPayments().add(new PaymentInfoCash(units * 10, units * 10));
			sales.saveTicket(ticket, "0");
			return ticket;
		}

		JTicketsBagTicket bag() {
			return new JTicketsBagTicket(app, new JPanelTicketEdits() {
				@Override
				public void setActiveTicket(TicketInfo ticket, Object extension) {
					// The receipt-list test does not mount the separate sales editor.
				}
			});
		}

		@Override
		public void close() {
			session.close();
		}
	}
}
