package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.CustomerAccount;
import com.openbravo.pos.customers.CustomerAccountPanel;
import com.openbravo.pos.customers.CustomerVisit;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.customers.CustomerVisitPanel;
import com.openbravo.pos.customers.DataLogicCustomers;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Locale;
import javax.swing.JButton;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;
import org.junit.jupiter.api.Test;

class CustomerVisitUiTest {
	@Test
	void accountScreenRendersAndSettlesInsideTheCustomersView() throws Exception {
		String url = "jdbc:derby:memory:customerAccountScreen;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		Locale before = Locale.getDefault();
		var previousTheme = UIManager.getLookAndFeel();
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			DataLogicSystem system = new DataLogicSystem();
			system.init(session);
			DataLogicCustomers customers = new DataLogicCustomers();
			customers.init(session);
			AppUser user = new AppUser("0", "Administrator", "", null, "0", null);
			user.fillPermissions(system);
			user.setAdministrationMode(false);
			Field permissions = AppUser.class.getDeclaredField("m_apermissions");
			permissions.setAccessible(true);
			permissions.set(user,
					new java.util.HashSet<>(List.of("sales.Total", "payment.cash", "refund.paper", "payment.magcard",
							"payment.externalvoucher", "sales.RefundTicket",
							"com.openbravo.pos.sales.JPanelTicketEdits")));
			user.setSelectedTicketUser(new com.openbravo.pos.ticket.UserInfo("0", "Administrator"));
			AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
			AppConfig config = new AppConfig();
			config.load(null);
			config.setProperty("terminal.id", "account-screen");
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CLOSEDCASH VALUES ('visit-cash', 'account-host', 1, CURRENT_TIMESTAMP, NULL)");
				sql.executeUpdate(
						"INSERT INTO TERMINALS (ID, LEGACY_RESOURCE, LOCATION_ID) VALUES ('account-screen', 'account-screen', '0')");
			}
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> switch (method.getName()) {
						case "getBean" -> args[0] == DataLogicSystem.class
								? system
								: args[0] == DataLogicCustomers.class ? customers : sales;
						case "getAppUserView" -> userView;
						case "getSession" -> session;
						case "getProperties" -> config;
						case "getActiveCashIndex" -> null;
						case "getInventoryLocation" -> "0";
						default -> null;
					});
			com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
			String customerId = CustomerVisitIT.customer(session);
			CustomerVisitIT.sale(sales, customerId, 4, 50);
			CustomerInfoExt customer = sales.loadCustomerExt(customerId);
			customer.setName("Client de prova — Nom complet de demostració");
			SwingUtilities.invokeAndWait(() -> {
				try {
					permissions.set(user, new java.util.HashSet<>(
							List.of("payment.cash", "payment.magcard", "com.openbravo.pos.sales.JPanelTicketSales")));
					for (boolean supervisor : new boolean[]{true, false}) {
						user.setSellerSession(supervisor);
						var cancelled = new CustomerVisitPanel(app, customer, () -> {
						}, () -> {
						});
						field(cancelled, "partial", javax.swing.JTextField.class).setText("20");
						field(cancelled, "addPart", JButton.class).doClick(0);
						assertThat(field(cancelled, "stagedPayments", java.util.List.class)).hasSize(1);
						if (!supervisor)
							field(cancelled, "card", javax.swing.JToggleButton.class).doClick(0);
						var closed = new java.util.concurrent.atomic.AtomicBoolean();
						var cancel = new javax.swing.Timer(100, event -> {
							for (java.awt.Window window : java.awt.Window.getWindows())
								if (window instanceof javax.swing.JDialog && window.isShowing()) {
									closed.set(true);
									window.dispatchEvent(new java.awt.event.WindowEvent(window,
											java.awt.event.WindowEvent.WINDOW_CLOSING));
								}
						});
						cancel.start();
						try {
							field(cancelled, "confirm", JButton.class).doClick(0);
						} finally {
							cancel.stop();
						}
						assertThat(closed.get()).as(supervisor ? "supervisor requested" : "card handoff requested")
								.isTrue();
						assertThat(cancelled.getResult()).isNull();
						assertThat(CustomerAccount.load(session, customer).storedBalance())
								.isEqualByComparingTo("200.00");
						try (var sql = session.getConnection().createStatement();
								var receipts = sql.executeQuery("SELECT COUNT(*) FROM TICKETS WHERE TICKETTYPE <> 0")) {
							assertThat(receipts.next()).isTrue();
							assertThat(receipts.getInt(1)).isZero();
						}
					}
				} catch (Exception exception) {
					throw new AssertionError(exception);
				} finally {
					user.setSellerSession(false);
					try {
						permissions.set(user,
								new java.util.HashSet<>(List.of("sales.Total", "payment.cash", "payment.magcard",
										"payment.paper", "payment.externalvoucher", "refund.paper",
										"sales.RefundTicket", "com.openbravo.pos.sales.JPanelTicketEdits")));
					} catch (IllegalAccessException exception) {
						throw new AssertionError(exception);
					}
				}
			});
			String mixedVoucherCode = CustomerVisitIT.issueAccountVoucher(session, sales);
			String manyCustomerId = CustomerVisitIT.customer(session);
			CustomerVisitIT.sale(sales, manyCustomerId, 18, 50);
			CustomerInfoExt manyCustomer = sales.loadCustomerExt(manyCustomerId);
			String excessCustomerId = CustomerVisitIT.customer(session);
			CustomerVisitIT.sale(sales, excessCustomerId, 1, 50);
			CustomerVisit excessService = new CustomerVisit(session, sales);
			excessService.settle(excessCustomerId, excessService.load(excessCustomerId), List.of(),
					java.math.BigDecimal.ZERO, new java.math.BigDecimal("20.00"), "cash", "paperout",
					new com.openbravo.pos.ticket.UserInfo("0", "Administrator"), "visit-cash", "0", null);
			CustomerInfoExt excessCustomer = sales.loadCustomerExt(excessCustomerId);
			String multipleCustomerId = CustomerVisitIT.customer(session);
			var grouped = new com.openbravo.pos.ticket.TicketInfo();
			grouped.setCustomer(sales.loadCustomerExt(multipleCustomerId));
			grouped.setUser(new com.openbravo.pos.ticket.UserInfo("0", "Administrator"));
			grouped.setActiveCash("visit-cash");
			var tax = new com.openbravo.pos.ticket.TaxInfo("000", "Tax Exempt", "000", new java.util.Date(0), null,
					null, 0, false, null);
			grouped.addLine(new com.openbravo.pos.ticket.TicketLineInfo("gift-voucher-10",
					"Test article with a deliberately long name that must wrap without losing any words (two units)",
					"000", 2, 50, tax));
			grouped.getPayments().add(new com.openbravo.pos.payment.PaymentInfoTicket(100, "debt"));
			sales.saveTicket(grouped, "0");
			CustomerInfoExt multipleCustomer = sales.loadCustomerExt(multipleCustomerId);
			String severalTicketsId = CustomerVisitIT.customer(session);
			var olderTicket = CustomerVisitIT.sale(sales, severalTicketsId, 1, 40);
			var newerTicket = CustomerVisitIT.sale(sales, severalTicketsId, 1, 60);
			CustomerInfoExt severalTickets = sales.loadCustomerExt(severalTicketsId);
			for (var theme : List.of(new com.formdev.flatlaf.FlatLightLaf(), new com.formdev.flatlaf.FlatDarkLaf())) {
				UIManager.setLookAndFeel(theme);
				for (String language : List.of("en", "es", "ca")) {
					AppLocal.setLocale(Locale.forLanguageTag(language + ("en".equals(language) ? "-GB" : "-ES")));
					com.openbravo.format.Formats.setCurrencyPattern(null);
					SwingUtilities.invokeAndWait(() -> {
						try {
							verifyTicketSelection(app, severalTickets, newerTicket, language,
									theme instanceof com.formdev.flatlaf.FlatDarkLaf ? "dark" : "light");
						} catch (Exception exception) {
							throw new AssertionError(exception);
						}
						CustomerAccountPanel account = new CustomerAccountPanel(app, customer, () -> {
						});
						account.setSize(900, 620);
						layout(account);
						JTable ledger = find(account, JTable.class);
						assertThat(ledger.getRowCount()).isPositive();
						assertThat(ledger.getValueAt(0, 0).toString()).matches("\\d{2}/\\d{2}/\\d{4}");
						assertThat(ledger.getValueAt(0, 2).toString()).startsWith("#");
						for (int column : new int[]{2, 5}) {
							assertThat(((DefaultTableCellRenderer) ledger.getCellRenderer(0, column))
									.getHorizontalAlignment()).isEqualTo(javax.swing.SwingConstants.RIGHT);
							assertThat(((DefaultTableCellRenderer) ledger.getColumnModel().getColumn(column)
									.getHeaderRenderer()).getHorizontalAlignment())
									.isEqualTo(javax.swing.SwingConstants.RIGHT);
						}
						assertThat(((DefaultTableCellRenderer) ledger.getCellRenderer(0, 3)).getHorizontalAlignment())
								.isEqualTo(javax.swing.SwingConstants.RIGHT);
						assertThat(((DefaultTableCellRenderer) ledger.getCellRenderer(0, 4)).getHorizontalAlignment())
								.isEqualTo(javax.swing.SwingConstants.RIGHT);
						assertThat(labels(account))
								.anyMatch(label -> label.contains(AppLocal.getIntString("customer.debt")));
						JButton open = button(account, AppLocal.getIntString("customer.visit.action"));
						assertThat(open.getHeight()).isGreaterThanOrEqualTo(48);
						try {
							var showVisit = CustomerAccountPanel.class.getDeclaredMethod("showVisit");
							showVisit.setAccessible(true);
							showVisit.invoke(account);
						} catch (ReflectiveOperationException exception) {
							throw new AssertionError(exception);
						}
						CustomerVisitPanel visit = find(account, CustomerVisitPanel.class);
						assertThat(visit).isNotNull();
						visit.setSize(900, 620);
						layout(visit);
						JTable items = field(visit, "table", JTable.class);
						assertThat(items.getRowCount()).isEqualTo(4);
						for (int width : new int[]{900, 1024, 1600}) {
							account.setSize(width, 620);
							layout(account);
							JButton confirm = field(visit, "confirm", JButton.class);
							assertThat(confirm.getX() + confirm.getWidth())
									.isLessThanOrEqualTo(confirm.getParent().getWidth());
							assertThat(confirm.getHeight()).isGreaterThanOrEqualTo(48);
							assertButtonsFit(visit);
						}
						JButton confirm = field(visit, "confirm", JButton.class);
						assertThat(confirm.isEnabled()).isTrue();
						assertThat(confirm.getText())
								.startsWith(AppLocal.getIntString("customer.visit.collectAction").split("\\{")[0]);
						try {
							for (String scenario : List.of("collection", "return", "excess", "no-return-permission",
									"multiple-units", "voucher", "paper-voucher", "mixed", "many-items")) {
								boolean returnsAllowed = !"no-return-permission".equals(scenario);
								java.util.Set<String> allowed = new java.util.HashSet<>(List.of(
										"com.openbravo.pos.sales.JPanelTicketSales", "sales.Total", "payment.cash",
										"payment.magcard", "payment.paper", "payment.externalvoucher", "refund.paper"));
								if (returnsAllowed)
									allowed.addAll(
											List.of("sales.RefundTicket", "com.openbravo.pos.sales.JPanelTicketEdits"));
								permissions.set(user, allowed);
								CustomerVisitPanel screen = new CustomerVisitPanel(app,
										"excess".equals(scenario)
												? excessCustomer
												: "multiple-units".equals(scenario)
														? multipleCustomer
														: "many-items".equals(scenario) ? manyCustomer : customer,
										() -> {
										}, () -> {
										});
								List<javax.swing.JToggleButton> itemButtons = components(screen,
										javax.swing.JToggleButton.class).stream()
										.filter(button -> AppLocal.getIntString("customer.visit.comesBack")
												.equals(button.getText()))
										.toList();
								assertThat(itemButtons).allMatch(button -> !button.isSelected());
								assertThat(components(screen, javax.swing.JSplitPane.class)).isEmpty();
								assertThat(components(screen, javax.swing.JScrollPane.class))
										.hasSize(returnsAllowed ? 1 : 0);
								if ("return".equals(scenario)) {
									javax.swing.JTextField quantity = (javax.swing.JTextField) field(screen,
											"quantityFields", java.util.List.class).get(0);
									assertThat(visibleWithin(quantity, screen)).isFalse();
									itemButtons.get(0).doClick(0);
									assertThat(visibleWithin(quantity, screen)).isTrue();
									quantity.setText("0,25");
									assertThat(field(screen, "returned", javax.swing.JLabel.class).getText())
											.isEqualTo(com.openbravo.format.Formats.CURRENCY.formatValue(12.5));
									assertThat(field(screen, "confirm", JButton.class).isEnabled()).isTrue();
									quantity.setText("1.25");
									assertThat(field(screen, "confirm", JButton.class).isEnabled()).isFalse();
									components(screen, javax.swing.JToggleButton.class).stream()
											.filter(choice -> AppLocal.getIntString("customer.visit.keeps")
													.equals(choice.getText()))
											.findFirst().orElseThrow().doClick(0);
									assertThat(visibleWithin(quantity, screen)).isFalse();
									assertThat(field(screen, "returned", javax.swing.JLabel.class).getText())
											.isEqualTo(com.openbravo.format.Formats.CURRENCY.formatValue(0));
									itemButtons.get(0).doClick();
								}
								if ("excess".equals(scenario))
									itemButtons.get(0).doClick();
								if ("multiple-units".equals(scenario)) {
									javax.swing.JTextField quantity = (javax.swing.JTextField) field(screen,
											"quantityFields", java.util.List.class).get(0);
									quantity.setText("0,25");
									assertThat(field(screen, "returned", javax.swing.JLabel.class).getText())
											.isEqualTo(com.openbravo.format.Formats.CURRENCY.formatValue(12.5));
									assertThat(field(screen, "confirm", JButton.class).isEnabled()).isTrue();
									quantity.setText("3");
									assertThat(field(screen, "confirm", JButton.class).isEnabled()).isFalse();
									for (var listener : quantity.getMouseListeners())
										listener.mousePressed(new java.awt.event.MouseEvent(quantity,
												java.awt.event.MouseEvent.MOUSE_PRESSED, 0, 0, 4, 4, 1, false));
									var quantityKeys = find(screen, com.openbravo.beans.JNumberKeys.class);
									button(quantityKeys, "0").doClick(0);
									button(quantityKeys,
											Character.toString(
													java.text.DecimalFormatSymbols.getInstance().getDecimalSeparator()))
											.doClick(0);
									button(quantityKeys, "2").doClick(0);
									button(quantityKeys, "5").doClick(0);
									assertThat(quantity.getText().replace(',', '.')).isEqualTo("0.25");
									assertThat(field(screen, "confirm", JButton.class).isEnabled()).isTrue();
									quantity.setText("0");
									assertThat(labels(screen))
											.contains(AppLocal.getIntString("customer.visit.returnCount", "0", "2"));
									button(screen, "+").doClick();
									assertThat(labels(screen))
											.contains(AppLocal.getIntString("customer.visit.returnCount", "1", "2"));
									button(screen, "−").doClick();
									assertThat(field(screen, "shortcuts", javax.swing.JPanel.class).isVisible())
											.isFalse();
									button(screen, "+").doClick();
								}
								if ("voucher".equals(scenario))
									field(screen, "externalVoucher", javax.swing.JToggleButton.class).doClick();
								if ("paper-voucher".equals(scenario)) {
									field(screen, "paperVoucher", javax.swing.JToggleButton.class).doClick();
									field(screen, "voucherCode", javax.swing.JTextField.class)
											.setText("FICTIONAL-VOUCHER");
								}
								if ("mixed".equals(scenario)) {
									for (String tender : List.of("paperVoucher", "cash", "card", "externalVoucher")) {
										field(screen, tender, javax.swing.JToggleButton.class).doClick(0);
										field(screen, "voucherCode", javax.swing.JTextField.class)
												.setText(mixedVoucherCode);
										field(screen, "partial", javax.swing.JTextField.class).setText("10");
										if ("cash".equals(tender))
											field(screen, "cashGiven", javax.swing.JTextField.class).setText("15");
										field(screen, "addPart", JButton.class).doClick(0);
									}
									assertThat(field(screen, "stagedPayments", java.util.List.class)).hasSize(4);
								}
								if (!returnsAllowed) {
									assertThat(components(screen, javax.swing.JSplitPane.class)).isEmpty();
									assertThat(labels(screen)).noneMatch(label -> label
											.startsWith(AppLocal.getIntString("customer.visit.returned")));
								}
								assertThat(field(screen, "confirm", JButton.class).isEnabled()).isTrue();
								for (int width : new int[]{900, 1024, 1600}) {
									screen.setSize(width, 720);
									layout(screen);
									Rectangle paymentBounds = field(screen, "paymentArea", javax.swing.JPanel.class)
											.getBounds();
									List<Boolean> selectedItems = itemButtons.stream()
											.map(javax.swing.JToggleButton::isSelected).toList();
									List<javax.swing.JToggleButton> keepButtons = components(screen,
											javax.swing.JToggleButton.class).stream()
											.filter(button -> AppLocal.getIntString("customer.visit.keeps")
													.equals(button.getText()))
											.toList();
									for (int row = 0; row < keepButtons.size(); row++) {
										assertThat(keepButtons.get(row).isSelected())
												.isEqualTo(!selectedItems.get(row));
										assertThat(
												(selectedItems.get(row) ? itemButtons.get(row) : keepButtons.get(row))
														.getToolTipText())
												.isEqualTo(AppLocal.getIntString("customer.visit.selectedChoice"));
									}
									for (int round = 0; round < 2; round++) {
										for (var choice : itemButtons) {
											choice.doClick(0);
											layout(screen);
											assertThat(
													field(screen, "paymentArea", javax.swing.JPanel.class).getBounds())
													.as("payment column stays fixed while choosing returns")
													.isEqualTo(paymentBounds);
										}
										for (var choice : keepButtons) {
											choice.doClick(0);
											layout(screen);
											assertThat(
													field(screen, "paymentArea", javax.swing.JPanel.class).getBounds())
													.as("payment column stays fixed while choosing keeps")
													.isEqualTo(paymentBounds);
										}
									}
									for (int row = 0; row < itemButtons.size(); row++) {
										(selectedItems.get(row) ? itemButtons.get(row) : keepButtons.get(row))
												.doClick(0);
										assertThat(itemButtons.get(row).getSelectedIcon()).isNull();
										assertThat(itemButtons.get(row).getIcon()).isNull();
										assertThat(keepButtons.get(row).getIcon()).isNull();
										assertThat(keepButtons.get(row).isEnabled()).isTrue();
										assertThat(itemButtons.get(row)
												.getClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE))
												.isEqualTo(keepButtons.get(row).getClientProperty(
														com.formdev.flatlaf.FlatClientProperties.STYLE));
									}
									boolean voucherSelected = field(screen, "externalVoucher",
											javax.swing.JToggleButton.class).isSelected();
									boolean paperSelected = field(screen, "paperVoucher",
											javax.swing.JToggleButton.class).isSelected();
									for (String tender : List.of("externalVoucher", "paperVoucher", "card", "cash")) {
										var button = field(screen, tender, javax.swing.JToggleButton.class);
										var artwork = field(button.getIcon(), "tender", javax.swing.Icon.class);
										assertThat(button.getHorizontalAlignment())
												.isEqualTo(javax.swing.SwingConstants.LEADING);
										assertThat(button.getIcon()).isSameAs(button.getSelectedIcon());
										assertThat(button.getIcon().getIconWidth())
												.isEqualTo(field(screen, "cash", javax.swing.JToggleButton.class)
														.getIcon().getIconWidth());
										assertThat(artwork).isNotNull();
										assertThat(field(button.getSelectedIcon(), "tender", javax.swing.Icon.class))
												.isSameAs(artwork);
										if (artwork instanceof com.formdev.flatlaf.extras.FlatSVGIcon svg)
											assertThat(svg.hasFound()).isTrue();
										else if (artwork instanceof javax.swing.ImageIcon legacy)
											assertThat(legacy.getDescription()).endsWith("cash".equals(tender)
													? "/images/cash.png"
													: "paperVoucher".equals(tender)
															? "/images/knotes.png"
															: "/images/vcard.png");
										button.doClick(0);
										layout(screen);
										assertThat(button.getHeight()).isGreaterThanOrEqualTo(48);
										assertThat(field(screen, "paymentArea", javax.swing.JPanel.class).getBounds())
												.as("payment column stays fixed across tenders")
												.isEqualTo(paymentBounds);
									}
									if (voucherSelected)
										field(screen, "externalVoucher", javax.swing.JToggleButton.class).doClick(0);
									if (paperSelected)
										field(screen, "paperVoucher", javax.swing.JToggleButton.class).doClick(0);
									layout(screen);
									for (String shortcut : List.of("full", "nothing")) {
										assertThat(field(screen, shortcut, javax.swing.JToggleButton.class).getIcon())
												.isNull();
										assertThat(field(screen, shortcut, javax.swing.JToggleButton.class)
												.getSelectedIcon()).isNull();
									}
									assertButtonsFit(screen);
									com.openbravo.beans.JNumberKeys keypad = find(screen,
											com.openbravo.beans.JNumberKeys.class);
									assertThat(keypad.getWidth()).isEqualTo(keypad.getPreferredSize().width);
									assertThat(components(keypad, JButton.class)).hasSize(12);
									assertThat(
											components(keypad, JButton.class).stream().map(JButton::getText).toList())
											.containsExactly("7", "8", "9", "4", "5", "6", "1", "2", "3", "C", "0",
													Character.toString(java.text.DecimalFormatSymbols.getInstance()
															.getDecimalSeparator()));
									for (JButton key : components(keypad, JButton.class))
										assertThat(key.getHeight()).isGreaterThanOrEqualTo(48);
									assertNotClipped(field(screen, "change", javax.swing.JLabel.class), screen);
									if ("mixed".equals(scenario))
										assertNotClipped(field(screen, "stagedSummary", javax.swing.JLabel.class),
												screen);
									if (paperSelected) {
										var code = field(screen, "voucherCode", javax.swing.JTextField.class);
										assertThat(visibleWithin(code, screen)).isTrue();
										assertNotClipped(code, screen);
										assertThat(code.getHeight()).isGreaterThanOrEqualTo(48);
									}
									assertThat(
											field(screen, "change", javax.swing.JLabel.class).getHorizontalAlignment())
											.isEqualTo(javax.swing.SwingConstants.RIGHT);
									assertThat(field(screen, "change", javax.swing.JLabel.class).getFont().getSize2D())
											.isGreaterThan(UIManager.getFont("Label.font").getSize2D());
									assertThat(field(screen, "remaining", javax.swing.JLabel.class)
											.getHorizontalAlignment()).isEqualTo(javax.swing.SwingConstants.RIGHT);
									if (visibleWithin(field(screen, "received", javax.swing.JPanel.class), screen)) {
										var inputBounds = javax.swing.SwingUtilities.convertRectangle(
												field(screen, "received", javax.swing.JPanel.class).getParent(),
												field(screen, "received", javax.swing.JPanel.class).getBounds(),
												screen);
										var lastTender = field(screen, "paperVoucher", javax.swing.JToggleButton.class);
										var methodBounds = javax.swing.SwingUtilities.convertRectangle(
												lastTender.getParent(), lastTender.getBounds(), screen);
										assertThat(inputBounds.y).as("cash details below tender buttons")
												.isGreaterThanOrEqualTo(methodBounds.y + methodBounds.height);
										assertNotClipped(field(screen, "cashGiven", javax.swing.JTextField.class),
												screen);
										assertNotClipped(field(screen, "received", javax.swing.JPanel.class), screen);
										var cash = field(screen, "cash", javax.swing.JToggleButton.class);
										assertThat(cash.getWidth())
												.isEqualTo(field(screen, "cashGiven", javax.swing.JTextField.class)
														.getParent().getWidth());
										assertThat(field(screen, "cashGiven", javax.swing.JTextField.class).getHeight())
												.isGreaterThanOrEqualTo(48);
									}
									if ("many-items".equals(scenario)) {
										var list = find(screen, javax.swing.JScrollPane.class);
										Rectangle amountBefore = javax.swing.SwingUtilities.convertRectangle(
												field(screen, "partial", javax.swing.JTextField.class).getParent(),
												field(screen, "partial", javax.swing.JTextField.class).getBounds(),
												screen);
										Rectangle confirmBefore = javax.swing.SwingUtilities.convertRectangle(
												field(screen, "confirm", JButton.class).getParent(),
												field(screen, "confirm", JButton.class).getBounds(), screen);
										assertThat(list.getViewport().getView().getHeight())
												.isGreaterThan(list.getViewport().getExtentSize().height);
										list.getViewport().setViewPosition(new java.awt.Point(0, 100));
										assertThat(javax.swing.SwingUtilities.convertRectangle(
												field(screen, "partial", javax.swing.JTextField.class).getParent(),
												field(screen, "partial", javax.swing.JTextField.class).getBounds(),
												screen)).isEqualTo(amountBefore);
										assertThat(javax.swing.SwingUtilities.convertRectangle(
												field(screen, "confirm", JButton.class).getParent(),
												field(screen, "confirm", JButton.class).getBounds(), screen))
												.isEqualTo(confirmBefore);
									}
									assertThat(field(screen, "shortcuts", javax.swing.JPanel.class).isVisible())
											.isEqualTo("return".equals(scenario) || "multiple-units".equals(scenario));
									java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(width, 720,
											java.awt.image.BufferedImage.TYPE_INT_RGB);
									var graphics = image.createGraphics();
									screen.paint(graphics);
									graphics.dispose();
									assertButtonsFit(screen);
									if ("multiple-units".equals(scenario)) {
										var title = components(screen, javax.swing.JTextArea.class).stream()
												.filter(area -> area.getText().startsWith("Test article with"))
												.findFirst().orElseThrow();
										assertThat(title.getLineWrap()).isTrue();
										assertThat(title.getText()).endsWith("(two units)");
										assertThat(title.getHeight())
												.isGreaterThanOrEqualTo((int) Math.ceil(title.getUI().getRootView(title)
														.getPreferredSpan(javax.swing.text.View.Y_AXIS)));
									}
									for (Component control : List.of(
											field(screen, "partial", javax.swing.JTextField.class),
											field(screen, "confirm", JButton.class))) {
										Rectangle bounds = javax.swing.SwingUtilities
												.convertRectangle(control.getParent(), control.getBounds(), screen);
										assertThat(bounds.x + bounds.width).isLessThanOrEqualTo(width);
									}
									java.nio.file.Path output = java.nio.file.Path.of("build/reports/account-layout");
									java.nio.file.Files.createDirectories(output);
									javax.imageio.ImageIO.write(image, "png", output.resolve(
											language + "-" + theme.getName() + "-" + scenario + "-" + width + ".png")
											.toFile());
								}
								if (!returnsAllowed) {
									var keypad = find(screen, com.openbravo.beans.JNumberKeys.class);
									var received = field(screen, "cashGiven", javax.swing.JTextField.class);
									var amount = field(screen, "partial", javax.swing.JTextField.class);
									String originalAmount = amount.getText();
									assertThat(received.getText()).isBlank();
									assertThat(field(screen, "confirm", JButton.class).isEnabled()).isTrue();
									received.setText("1");
									assertThat(field(screen, "confirm", JButton.class).isEnabled()).isFalse();
									field(screen, "confirm", JButton.class).doClick();
									assertThat(screen.getResult()).isNull();
									assertThat(field(screen, "error", javax.swing.JLabel.class).getText())
											.contains(AppLocal.getIntString("customer.visit.cashShort"));
									received.setText("");
									assertThat(field(screen, "confirm", JButton.class).isEnabled()).isTrue();
									for (var listener : received.getFocusListeners())
										listener.focusGained(new java.awt.event.FocusEvent(received,
												java.awt.event.FocusEvent.FOCUS_GAINED));
									for (var listener : amount.getFocusListeners())
										listener.focusGained(new java.awt.event.FocusEvent(amount,
												java.awt.event.FocusEvent.FOCUS_GAINED));
									received.dispatchEvent(new java.awt.event.MouseEvent(received,
											java.awt.event.MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, 5,
											5, 1, false, java.awt.event.MouseEvent.BUTTON1));
									assertThat(field(screen, "activeAmount", javax.swing.JTextField.class))
											.isSameAs(received);
									assertThat(
											received.getClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE)
													.toString())
											.contains("borderWidth: 2");
									assertThat(amount.getClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE)
											.toString()).contains("borderWidth: 1");
									button(keypad, "2").doClick();
									button(keypad, "0").doClick();
									button(keypad, "0").doClick();
									assertThat(received.getText()).isEqualTo("200");
									assertThat(amount.getText()).isEqualTo(originalAmount);
									field(screen, "card", javax.swing.JToggleButton.class).doClick();
									assertThat(field(screen, "received", javax.swing.JPanel.class).isVisible())
											.isFalse();
									assertThat(field(screen, "activeAmount", javax.swing.JTextField.class))
											.isSameAs(amount);
									layout(screen);
									assertButtonsFit(screen);
								}
								if (!itemButtons.isEmpty()) {
									screen.setSize(900, 720);
									Rectangle paymentBeforeFontChange = field(screen, "paymentArea",
											javax.swing.JPanel.class).getBounds();
									for (var choice : itemButtons)
										choice.setFont(choice.getFont().deriveFont(choice.getFont().getSize2D() + 4));
									for (var choice : components(screen, javax.swing.JToggleButton.class).stream()
											.filter(button -> AppLocal.getIntString("customer.visit.keeps")
													.equals(button.getText()))
											.toList())
										choice.setFont(choice.getFont().deriveFont(choice.getFont().getSize2D() + 4));
									layout(screen);
									assertButtonsFit(screen);
									// Font changes in the item list cannot alter the payment width.
									assertThat(field(screen, "paymentArea", javax.swing.JPanel.class).getWidth())
											.isEqualTo(paymentBeforeFontChange.width);
								}
								user.setSellerSession(true);
								user.setSelectedTicketUser(null);
								field(screen, "partial", javax.swing.JTextField.class).setText("0");
								assertThat(field(screen, "confirm", JButton.class).isEnabled()).isFalse();
								assertThat(field(screen, "error", javax.swing.JLabel.class).getText())
										.contains(AppLocal.getIntString("customer.visit.blockedSeller"));
								user.setSellerSession(false);
								user.setSelectedTicketUser(new com.openbravo.pos.ticket.UserInfo("0", "Administrator"));
							}
							permissions.set(user,
									new java.util.HashSet<>(List.of("sales.Total", "payment.cash", "payment.magcard",
											"payment.externalvoucher", "refund.paper", "sales.RefundTicket",
											"com.openbravo.pos.sales.JPanelTicketEdits")));
						} catch (Exception exception) {
							throw new AssertionError(exception);
						}
					});
				}
			}
			SwingUtilities.invokeAndWait(() -> {
				try {
					permissions.set(user, new java.util.HashSet<>(
							List.of("com.openbravo.pos.sales.JPanelTicketSales", "sales.Total", "payment.cash")));
					var customersScreen = new com.openbravo.pos.customers.CustomersPanel();
					Field appField = customersScreen.getClass().getDeclaredField("app");
					appField.setAccessible(true);
					appField.set(customersScreen, app);
					Field selectedField = customersScreen.getClass().getDeclaredField("selected");
					selectedField.setAccessible(true);
					selectedField.set(customersScreen, customer);
					var refresh = customersScreen.getClass().getDeclaredMethod("refreshAccountTab",
							CustomerInfoExt.class);
					refresh.setAccessible(true);
					refresh.invoke(customersScreen, customer);
					button(customersScreen, AppLocal.getIntString("customer.visit.action")).doClick();
					assertThat(find(customersScreen, CustomerVisitPanel.class)).isNotNull();
					assertThat(find(customersScreen, javax.swing.JTabbedPane.class)).isNull();
					JButton back = components(customersScreen, JButton.class).stream()
							.filter(button -> button.getText() != null && button.getText().startsWith("‹")).findFirst()
							.orElseThrow();
					back.doClick();
					assertThat(find(customersScreen, CustomerVisitPanel.class)).isNull();
					assertThat(find(customersScreen, javax.swing.JTabbedPane.class)).isNotNull();
					button(customersScreen, AppLocal.getIntString("customer.visit.action")).doClick();
					assertThat(find(customersScreen, CustomerVisitPanel.class)).isNotNull();
					customersScreen.activate();
					assertThat(find(customersScreen, CustomerVisitPanel.class)).isNull();
					assertThat(find(customersScreen, javax.swing.JTabbedPane.class)).isNotNull();
					CustomerVisitPanel collection = new CustomerVisitPanel(app, customer, () -> {
					}, () -> {
					});
					JButton confirm = field(collection, "confirm", JButton.class);
					assertThat(confirm.isEnabled()).as("first collection does not require a pre-opened till").isTrue();
					confirm.doClick();
					assertThat(collection.getResult()).isNotNull();
					assertThat(collection.getCompletionMessage()).isNotBlank();
					assertThat(confirm.isEnabled()).isFalse();
					var saved = collection.getResult();
					confirm.doClick();
					assertThat(collection.getResult()).isSameAs(saved);
					assertThat(CustomerAccount.money(sales.loadCustomerExt(customerId).getCurdebt()))
							.isEqualByComparingTo("0");
					selectedField.set(customersScreen, severalTickets);
					refresh.invoke(customersScreen, severalTickets);
					var multiAccount = find(customersScreen, CustomerAccountPanel.class);
					button(multiAccount, AppLocal.getIntString("customer.visit.action")).doClick(0);
					var picker = find(multiAccount, com.openbravo.pos.customers.CustomerAccountTicketPicker.class);
					find(picker, JTable.class).setRowSelectionInterval(0, 0);
					button(picker, AppLocal.getIntString("customer.visit.action")).doClick(0);
					CustomerVisitPanel selectedCollection = find(customersScreen, CustomerVisitPanel.class);
					field(selectedCollection, "confirm", JButton.class).doClick(0);
					assertThat(selectedCollection.getResult()).isNotNull();
					assertThat(selectedCollection.getResult().collection().getAccountTicket())
							.isEqualTo(newerTicket.getId());
					var afterSelection = CustomerAccount.load(session, severalTickets);
					assertThat(afterSelection.matches()).isTrue();
					assertThat(afterSelection.storedBalance()).isEqualByComparingTo("40");
					assertThat(
							afterSelection.movements().stream().filter(m -> olderTicket.getId().equals(m.ticketId())))
							.singleElement().satisfies(m -> assertThat(m.pending()).isEqualByComparingTo("40"));
					multiAccount = find(customersScreen, CustomerAccountPanel.class);
					button(multiAccount, AppLocal.getIntString("customer.visit.action")).doClick(0);
					assertThat(find(customersScreen, com.openbravo.pos.customers.CustomerAccountTicketPicker.class))
							.isNull();
					assertThat(field(find(customersScreen, CustomerVisitPanel.class), "snapshot",
							CustomerVisit.Snapshot.class).ticketId()).isEqualTo(olderTicket.getId());
					String voucherCustomer = CustomerVisitIT.customer(session);
					CustomerVisitIT.sale(sales, voucherCustomer, 1, 50);
					system.setExternalVoucherName("Fictional shared campaign");
					config.setProperty(com.openbravo.pos.payment.ExternalVoucher.NAME_KEY, "Stale till campaign");
					permissions.set(user, new java.util.HashSet<>(List.of("com.openbravo.pos.sales.JPanelTicketSales",
							"sales.Total", "payment.externalvoucher")));
					var voucherCollection = new CustomerVisitPanel(app, sales.loadCustomerExt(voucherCustomer), () -> {
					}, () -> {
					});
					field(voucherCollection, "confirm", JButton.class).doClick(0);
					assertThat(voucherCollection.getResult()).isNotNull();
					assertThat(voucherCollection.getResult().collection().getPayments()).filteredOn(
							payment -> com.openbravo.pos.payment.ExternalVoucher.PAYMENT.equals(payment.getName()))
							.singleElement()
							.satisfies(payment -> assertThat(
									((com.openbravo.pos.payment.PaymentInfoTicket) payment).getLabel())
									.isEqualTo("Fictional shared campaign"));
					String interruptedCustomer = CustomerVisitIT.customer(session);
					CustomerVisitIT.sale(sales, interruptedCustomer, 1, 50);
					var refusedExternal = new CustomerVisitPanel(app, sales.loadCustomerExt(interruptedCustomer),
							() -> {
							}, () -> {
							});
					try (var sql = session.getConnection()
							.prepareStatement("UPDATE CUSTOMERS SET CURDEBT = 49 WHERE ID = ?")) {
						sql.setString(1, interruptedCustomer);
						sql.executeUpdate();
					}
					field(refusedExternal, "confirm", JButton.class).doClick(0);
					assertThat(refusedExternal.getResult()).isNull();
					assertThat(field(refusedExternal, "error", javax.swing.JLabel.class).getText())
							.contains(AppLocal.getIntString("customer.visit.externalReconcile"));
					field(refusedExternal, "partial", javax.swing.JTextField.class).setText("1");
					assertThat(field(refusedExternal, "confirm", JButton.class).isEnabled()).isFalse();
					assertThat(field(refusedExternal, "error", javax.swing.JLabel.class).getText())
							.contains(AppLocal.getIntString("customer.visit.externalReconcile"));
					assertThat(sales.loadCustomerExt(interruptedCustomer).getCurdebt()).isEqualTo(49);
				} catch (Exception exception) {
					throw new AssertionError(exception);
				}
			});
		} finally {
			UIManager.setLookAndFeel(previousTheme);
			AppLocal.setLocale(before);
			com.openbravo.format.Formats.setCurrencyPattern(null);
			session.close();
		}
	}

	private void verifyTicketSelection(AppView app, CustomerInfoExt customer,
			com.openbravo.pos.ticket.TicketInfo selected, String language, String theme) throws Exception {
		for (int width : new int[]{900, 1024, 1600}) {
			CustomerAccountPanel account = new CustomerAccountPanel(app, customer, () -> {
			});
			account.setSize(width, 620);
			layout(account);
			button(account, AppLocal.getIntString("customer.visit.action")).doClick(0);
			var picker = find(account, com.openbravo.pos.customers.CustomerAccountTicketPicker.class);
			assertThat(picker).isNotNull();
			JTable tickets = find(picker, JTable.class);
			assertThat(tickets.getRowCount()).isEqualTo(2);
			assertThat(tickets.getSelectedRow()).isEqualTo(-1);
			assertThat(tickets.getSelectionModel().getSelectionMode())
					.isEqualTo(javax.swing.ListSelectionModel.SINGLE_SELECTION);
			JButton next = button(picker, AppLocal.getIntString("customer.visit.action"));
			assertThat(next.isEnabled()).isFalse();
			layout(account);
			assertButtonsFit(account);
			assertThat(tickets.getRowHeight()).isGreaterThanOrEqualTo(48);
			saveSelectionImage(account, width, language, theme, "picker");
			// Customers reserves a 440 px minimum detail column before settlement.
			picker.setSize(440, 500);
			layout(picker);
			assertButtonsFit(picker);
			for (int column = 0; column < tickets.getColumnCount(); column++)
				assertThat(tickets.getTableHeader().getFontMetrics(tickets.getTableHeader().getFont())
						.stringWidth(tickets.getColumnName(column)) + 8)
						.isLessThanOrEqualTo(tickets.getColumnModel().getColumn(column).getWidth());
			// Cancellation leaves the account unchanged and no settlement is opened.
			button(picker, AppLocal.getIntString("customer.visit.back")).doClick(0);
			assertThat(find(account, CustomerVisitPanel.class)).isNull();
			assertThat(CustomerAccount.load(app.getSession(), customer).storedBalance()).isEqualByComparingTo("100");
			button(account, AppLocal.getIntString("customer.visit.action")).doClick(0);
			picker = find(account, com.openbravo.pos.customers.CustomerAccountTicketPicker.class);
			tickets = find(picker, JTable.class);
			// Use JTable's keyboard selection and the explicit Enter navigation action.
			tickets.getActionMap().get("selectNextRow")
					.actionPerformed(new java.awt.event.ActionEvent(tickets, 0, "keyboard"));
			assertThat(tickets.getValueAt(tickets.getSelectedRow(), 0)).isEqualTo("#" + selected.getTicketId());
			tickets.getActionMap().get("openSelectedAccountTicket")
					.actionPerformed(new java.awt.event.ActionEvent(tickets, 0, "keyboard"));
			CustomerVisitPanel visit = find(account, CustomerVisitPanel.class);
			assertThat(visit).isNotNull();
			var snapshot = field(visit, "snapshot", CustomerVisit.Snapshot.class);
			assertThat(snapshot.ticketId()).isEqualTo(selected.getId());
			assertThat(snapshot.payable()).isEqualByComparingTo("60");
			assertThat(field(visit, "table", JTable.class).getRowCount()).isEqualTo(1);
			assertThat(field(visit, "partial", javax.swing.JTextField.class).getText().replace(',', '.'))
					.isEqualTo("60.00");
			layout(account);
			assertButtonsFit(account);
			assertThat(field(visit, "confirm", JButton.class).getHeight()).isGreaterThanOrEqualTo(48);
			saveSelectionImage(account, width, language, theme, "selected");
		}
	}

	private void saveSelectionImage(CustomerAccountPanel panel, int width, String language, String theme, String state)
			throws Exception {
		var image = new java.awt.image.BufferedImage(width, 620, java.awt.image.BufferedImage.TYPE_INT_RGB);
		var graphics = image.createGraphics();
		panel.paint(graphics);
		graphics.dispose();
		var directory = java.nio.file.Path.of("build/reports/account-ticket-selection");
		java.nio.file.Files.createDirectories(directory);
		javax.imageio.ImageIO.write(image, "png",
				directory.resolve(language + "-" + theme + "-" + width + "-" + state + ".png").toFile());
	}

	private static <T> T field(Object source, String name, Class<T> type) {
		try {
			Field field = source.getClass().getDeclaredField(name);
			field.setAccessible(true);
			return type.cast(field.get(source));
		} catch (ReflectiveOperationException exception) {
			throw new AssertionError(exception);
		}
	}

	private static JButton button(Component source, String label) {
		return components(source, JButton.class).stream().filter(button -> label.equals(button.getText())).findFirst()
				.orElseThrow();
	}

	private static void assertButtonsFit(Component source) {
		for (javax.swing.AbstractButton button : components(source, javax.swing.AbstractButton.class)) {
			if (!visibleWithin(button, source) || button.getText() == null || button.getText().isEmpty())
				continue;
			var insets = button.getInsets();
			javax.swing.Icon icon = button.isSelected() && button.getSelectedIcon() != null
					? button.getSelectedIcon()
					: button.getIcon();
			int iconSpace = icon == null ? 0 : icon.getIconWidth() + button.getIconTextGap();
			assertThat(button.getFontMetrics(button.getFont()).stringWidth(button.getText()))
					.as("button text fits: %s", button.getText())
					.isLessThanOrEqualTo(button.getWidth() - insets.left - insets.right - iconSpace);
			assertNotClipped(button, source);
		}
		for (javax.swing.JLabel label : components(source, javax.swing.JLabel.class)) {
			String text = label.getText();
			if (!visibleWithin(label, source) || text == null || text.isEmpty() || text.startsWith("<html>"))
				continue;
			var insets = label.getInsets();
			assertThat(label.getFontMetrics(label.getFont()).stringWidth(text)).as("label text fits: %s", text)
					.isLessThanOrEqualTo(label.getWidth() - insets.left - insets.right);
		}
	}

	private static void assertNotClipped(Component component, Component root) {
		if (!visibleWithin(component, root))
			return;
		// The item list may scroll vertically. Payment controls must never clip.
		for (Component parent = component.getParent(); parent != null && parent != root; parent = parent.getParent())
			if (parent instanceof javax.swing.JViewport)
				return;
		for (Component current = component; current != root
				&& current.getParent() != null; current = current.getParent()) {
			Container parent = current.getParent();
			assertThat(current.getX()).as("left edge of %s", component).isGreaterThanOrEqualTo(0);
			assertThat(current.getY()).as("top edge of %s", component).isGreaterThanOrEqualTo(0);
			assertThat(current.getX() + current.getWidth()).as("right edge of %s", component)
					.isLessThanOrEqualTo(parent.getWidth());
			assertThat(current.getY() + current.getHeight()).as("bottom edge of %s", component)
					.isLessThanOrEqualTo(parent.getHeight());
		}
	}

	private static boolean visibleWithin(Component component, Component root) {
		for (Component current = component; current != null; current = current.getParent()) {
			if (!current.isVisible())
				return false;
			if (current == root)
				return true;
		}
		return false;
	}

	private static List<String> labels(Component source) {
		return components(source, javax.swing.JLabel.class).stream().map(javax.swing.JLabel::getText).toList();
	}

	private static <T> T find(Component source, Class<T> type) {
		return components(source, type).stream().findFirst().orElse(null);
	}

	private static <T> List<T> components(Component source, Class<T> type) {
		java.util.ArrayList<T> result = new java.util.ArrayList<>();
		if (type.isInstance(source))
			result.add(type.cast(source));
		if (source instanceof Container container)
			for (Component child : container.getComponents())
				result.addAll(components(child, type));
		return result;
	}

	private static void layout(Component component) {
		for (int pass = 0; pass < 3; pass++)
			layoutPass(component);
	}

	private static void layoutPass(Component component) {
		if (component instanceof Container container) {
			container.doLayout();
			for (Component child : container.getComponents())
				layoutPass(child);
		}
	}
}
