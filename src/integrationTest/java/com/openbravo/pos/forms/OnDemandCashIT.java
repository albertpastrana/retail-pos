package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.data.loader.Transaction;
import com.openbravo.pos.payment.PaymentInfoCash;
import com.openbravo.pos.payment.PaymentInfoTicket;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.ticket.TaxInfo;
import com.openbravo.pos.ticket.TicketInfo;
import com.openbravo.pos.ticket.TicketLineInfo;
import com.openbravo.pos.ticket.UserInfo;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class OnDemandCashIT {
	@Test
	void closingAndMovementViewsHandleUnopenedAndMovementOnlySessions() throws Exception {
		String url = "jdbc:derby:memory:onDemandCashViewsIT;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		java.util.Locale previous = java.util.Locale.getDefault();
		try {
			String terminal = register(session);
			DataLogicSystem system = new DataLogicSystem();
			system.init(session);
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			AppConfig config = new AppConfig();
			config.load(null);
			config.setProperty("terminal.id", terminal);
			Object[] state = new Object[]{null, 0, null, null};
			Object[] requestedTask = new Object[2];
			AppUserView userView = (AppUserView) java.lang.reflect.Proxy.newProxyInstance(
					AppUserView.class.getClassLoader(), new Class<?>[]{AppUserView.class}, (proxy, method, args) -> {
						if (method.getName().equals("showTask"))
							System.arraycopy(args, 0, requestedTask, 0, 2);
						return null;
					});
			AppView app = (AppView) java.lang.reflect.Proxy.newProxyInstance(AppView.class.getClassLoader(),
					new Class<?>[]{AppView.class}, (proxy, method, args) -> {
						if (method.isDefault()) {
							return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
						}
						return switch (method.getName()) {
							case "getSession" -> session;
							case "getAppUserView" -> userView;
							case "getProperties" -> config;
							case "getBean" -> args[0] == DataLogicSystem.class ? system : sales;
							case "setActiveCash" -> {
								System.arraycopy(args, 0, state, 0, 4);
								yield null;
							}
							case "getActiveCashIndex" -> state[0];
							case "getActiveCashSequence" -> state[1];
							case "getActiveCashDateStart" -> state[2];
							case "getActiveCashDateEnd" -> state[3];
							default -> null;
						};
					});
			for (java.util.Locale locale : new java.util.Locale[]{java.util.Locale.ENGLISH,
					java.util.Locale.forLanguageTag("es"), java.util.Locale.forLanguageTag("ca")}) {
				AppLocal.setLocale(locale);
				String currentTerminal = config.getHost();
				javax.swing.SwingUtilities.invokeAndWait(() -> {
					try {
						com.openbravo.pos.panels.JPanelCloseMoney closing = new com.openbravo.pos.panels.JPanelCloseMoney();
						closing.init(app);
						closing.activate();
						assertEquals(java.util.List.of(AppLocal.getIntString("closecash.salesAction")),
								buttonLabels(closing));
						assertNull(system.findLastClosedCash(currentTerminal));
						salesButton(closing).doClick();
						assertEquals(com.openbravo.pos.sales.JPanelTicketSales.class.getName(), requestedTask[0]);
						assertEquals(com.openbravo.pos.sales.JPanelTicketSales.class, requestedTask[1]);
						com.openbravo.pos.panels.JPanelPayments movements = new com.openbravo.pos.panels.JPanelPayments();
						movements.init(app);
						movements.activate();
						assertEquals(0, sessions(session, currentTerminal));
						CashSession cash = sales.savePaymentMovement(movement("cashin"), currentTerminal);
						closing.activate();
						assertEquals(java.util.List.of(AppLocal.getIntString("closecash.print"),
								AppLocal.getIntString("closecash.close")), buttonLabels(closing));
						com.openbravo.pos.panels.PaymentsModel model = com.openbravo.pos.panels.PaymentsModel
								.loadInstance(app);
						assertEquals(1, model.getPayments());
						assertEquals(10.0, model.getTotal());
						CashSession.close(session, currentTerminal, cash.getId());
						closing.activate();
						assertNull(app.getActiveCashIndex());
						assertEquals(cash.getId(), system.findLastClosedCash(currentTerminal).getMoney());
						assertEquals(java.util.List.of(AppLocal.getIntString("closecash.salesAction")),
								buttonLabels(closing));
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				});
				// Use a fresh till per locale, leaving closed session history intact.
				config.setProperty("terminal.id", register(session));
			}
		} finally {
			AppLocal.setLocale(previous);
			session.close();
		}
	}

	private static javax.swing.JButton salesButton(java.awt.Container parent) {
		for (var child : parent.getComponents()) {
			if (child instanceof javax.swing.JButton button
					&& AppLocal.getIntString("closecash.salesAction").equals(button.getText()))
				return button;
			if (child instanceof java.awt.Container container) {
				var button = salesButton(container);
				if (button != null)
					return button;
			}
		}
		return null;
	}

	private static java.util.List<String> buttonLabels(java.awt.Container parent) {
		java.util.List<String> labels = new java.util.ArrayList<>();
		for (var child : parent.getComponents()) {
			if (child instanceof javax.swing.JButton button && button.getText() != null && !button.getText().isBlank())
				labels.add(button.getText());
			if (child instanceof java.awt.Container container)
				labels.addAll(buttonLabels(container));
		}
		return labels;
	}

	@Test
	void derby() throws Exception {
		verify("jdbc:derby:memory:onDemandCashIT;create=true", null, null);
	}

	@Test
	void mysql() throws Exception {
		verify(System.getProperty("pos.mysql.url", "jdbc:mysql://127.0.0.1:13306/pos"),
				System.getProperty("pos.mysql.user", "root"), System.getProperty("pos.mysql.password", "pos"));
	}

	@Test
	void mysqlAffectedRows() throws Exception {
		String url = System.getProperty("pos.mysql.url", "jdbc:mysql://127.0.0.1:13306/pos");
		verify(url + (url.contains("?") ? "&" : "?") + "useAffectedRows=true",
				System.getProperty("pos.mysql.user", "root"), System.getProperty("pos.mysql.password", "pos"));
	}

	@Test
	void postgres() throws Exception {
		verify(System.getProperty("pos.postgres.url", "jdbc:postgresql://127.0.0.1:15432/pos"),
				System.getProperty("pos.postgres.user", "pos"), System.getProperty("pos.postgres.password", "pos"));
	}

	private void verify(String url, String user, String password) throws Exception {
		DatabaseMigrator.migrate(url, user, password);
		Session session = new Session(url, user, password);
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			String terminal = register(session);
			assertNull(CashSession.find(session, terminal));
			assertNull(CashSession.find(session, terminal)); // repeated startup/read does not open
			assertEquals(0, sessions(session, terminal));

			String customer = UUID.randomUUID().toString();
			try (PreparedStatement insert = session.getConnection().prepareStatement(
					"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, CURDEBT) VALUES (?, ?, 'Test customer', 100)")) {
				insert.setString(1, customer);
				insert.setString(2, customer);
				insert.executeUpdate();
			}
			// Every receipt type, including a refund or customer payment as the first
			// operation.
			for (int type : new int[]{TicketInfo.RECEIPT_NORMAL, TicketInfo.RECEIPT_REFUND,
					TicketInfo.RECEIPT_PAYMENT}) {
				TicketInfo ticket = ticket(type);
				if (type == TicketInfo.RECEIPT_PAYMENT) {
					CustomerInfoExt debtor = sales.loadCustomerExt(customer);
					ticket.setCustomer(debtor);
					ticket.getPayments().add(new PaymentInfoCash(10.0, 10.0));
					ticket.getPayments().add(new PaymentInfoTicket(-10.0, "debtpaid"));
				}
				CashSession cash = sales.saveTicket(ticket, "0", terminal);
				assertEquals(cash.getId(), receiptCash(session, ticket.getId()));
				assertEquals(cash.getId(), CashSession.find(session, terminal).getId());
				assertEquals(cash.getId(), sales.saveTicket(ticket(type), "0", terminal).getId());
				CashSession.close(session, terminal, cash.getId());
				assertNull(CashSession.find(session, terminal));
				assertNull(TerminalConfiguration.activeCash(session, terminal));
			}
			assertEquals(3, sessions(session, terminal));
			assertEquals(90.0, sales.loadCustomerExt(customer).getCurdebt());

			// Cash-in and cash-out must each work without any sales; reversal reuses the
			// session.
			for (String method : new String[]{"cashin", "cashout"}) {
				Object[] movement = movement(method);
				CashSession cash = sales.savePaymentMovement(movement, terminal);
				assertEquals(cash.getId(), receiptCash(session, (String) movement[0]));
				assertEquals("cashin".equals(method) ? 10.0 : -10.0, sales.getCashTotal(cash.getId()));
				assertEquals(cash.getId(),
						sales.savePaymentMovement(movement("cashin".equals(method) ? "cashout" : "cashin"), terminal)
								.getId());
				assertEquals(0.0, sales.getCashTotal(cash.getId()));
				CashSession.close(session, terminal, cash.getId());
			}
			assertEquals(5, sessions(session, terminal));
			assertNull(CashSession.find(session, terminal));

			// Failure after opening and receipt insertion rolls back all three rows.
			Object[] badMovement = movement("x".repeat(300));
			assertThrows(BasicException.class, () -> sales.savePaymentMovement(badMovement, terminal));
			assertNull(receiptCash(session, (String) badMovement[0]));
			assertNull(TerminalConfiguration.activeCash(session, terminal));
			assertEquals(5, sessions(session, terminal));
			TicketInfo badSale = ticket(TicketInfo.RECEIPT_NORMAL);
			badSale.setUser(new UserInfo("missing-user", "Missing"));
			assertThrows(BasicException.class, () -> sales.saveTicket(badSale, "0", terminal));
			assertNull(receiptCash(session, badSale.getId()));
			assertEquals(5, sessions(session, terminal));

			// Shared-ticket completion has an outer transaction. Its failure must also undo
			// opening.
			TicketInfo rolledBack = ticket(TicketInfo.RECEIPT_NORMAL);
			assertThrows(BasicException.class, () -> new Transaction<Void>(session) {
				@Override
				protected Void transact() throws BasicException {
					sales.saveTicket(rolledBack, "0", terminal);
					throw new BasicException("Simulated shared ticket completion failure");
				}
			}.execute());
			assertNull(rolledBack.getActiveCash());
			assertNull(receiptCash(session, rolledBack.getId()));
			assertNull(CashSession.find(session, terminal));
			assertEquals(5, sessions(session, terminal));

			CashSession next = sales.savePaymentMovement(movement("cashin"), terminal);
			try (PreparedStatement query = session.getConnection()
					.prepareStatement("SELECT HOSTSEQUENCE, DATESTART, DATEEND FROM CLOSEDCASH WHERE MONEY = ?")) {
				query.setString(1, next.getId());
				try (ResultSet result = query.executeQuery()) {
					assertTrue(result.next());
					assertEquals(6, result.getInt(1));
					assertNotNull(result.getTimestamp(2));
					assertNull(result.getTimestamp(3));
				}
			}
			// A second connection resumes the persisted session, not a local cache.
			Session restarted = new Session(url, user, password);
			try {
				assertEquals(next.getId(), CashSession.find(restarted, terminal).getId());
			} finally {
				restarted.close();
			}
			assertThrows(BasicException.class, () -> CashSession.close(session, terminal, "stale-id"));
			assertEquals(next.getId(), CashSession.find(session, terminal).getId());
			concurrentOpening(session, url, user, password);
			staleOperations(session, sales);
			operationTimesAreAssignedUnderLock(session, sales);
		} finally {
			session.close();
		}
	}

	private void staleOperations(Session session, DataLogicSales sales) throws Exception {
		String terminal = register(session);
		CashSession first = sales.savePaymentMovement(movement("cashin"), terminal);
		CashSession.close(session, terminal, first.getId());
		Object[] reversal = movement("cashout");
		assertThrows(CashSession.ChangedException.class,
				() -> sales.savePaymentMovement(reversal, terminal, first.getId()));
		assertNull(receiptCash(session, (String) reversal[0]));
		assertNull(CashSession.find(session, terminal));
		assertEquals(1, sessions(session, terminal));

		CashSession second = sales.savePaymentMovement(movement("cashin"), terminal);
		assertThrows(CashSession.ChangedException.class,
				() -> sales.savePaymentMovement(reversal, terminal, first.getId()));
		assertEquals(10.0, sales.getCashTotal(second.getId()));
		assertEquals(2, sessions(session, terminal));
		assertEquals(second.getId(), sales.savePaymentMovement(reversal, terminal, second.getId()).getId());
		assertEquals(0.0, sales.getCashTotal(second.getId()));
		assertEquals(10.0, sales.getCashTotal(first.getId()));
		BasicException missing = assertThrows(BasicException.class,
				() -> sales.savePaymentMovement(movement("cashin"), UUID.randomUUID().toString()));
		assertEquals("Terminal is not registered", missing.getMessage());
	}

	private void operationTimesAreAssignedUnderLock(Session session, DataLogicSales sales) throws Exception {
		String terminal = register(session);
		CashSession first = sales.savePaymentMovement(movement("cashin"), terminal);
		CashSession.close(session, terminal, first.getId());
		// MySQL's TIMESTAMP rounds away fractional seconds. Use a same-second
		// captured operation (.100) preceding an old close (.200); persistence must
		// assign fresh time under the lock, not compare against the rounded boundary.
		java.sql.Timestamp preciseClose = java.sql.Timestamp.valueOf("2026-01-01 12:00:00.200");
		try (PreparedStatement update = session.getConnection()
				.prepareStatement("UPDATE CLOSEDCASH SET DATEEND = ? WHERE MONEY = ?")) {
			update.setTimestamp(1, preciseClose);
			update.setString(2, first.getId());
			update.executeUpdate();
		}
		Date captured = new Date(preciseClose.getTime() - 100);
		long beforeOperation = System.currentTimeMillis();
		Object[] movement = movement("cashin");
		movement[2] = captured;
		CashSession second = sales.savePaymentMovement(movement, terminal);
		assertTrue(second.getOperationTime().getTime() >= beforeOperation);
		assertTrue(receiptTime(session, (String) movement[0]).getTime() >= beforeOperation - 1000);
		for (int type : new int[]{TicketInfo.RECEIPT_NORMAL, TicketInfo.RECEIPT_REFUND, TicketInfo.RECEIPT_PAYMENT}) {
			TicketInfo ticket = ticket(type);
			ticket.setDate(captured);
			CashSession active = sales.saveTicket(ticket, "0", terminal);
			assertEquals(second.getId(), active.getId());
			assertTrue(active.getOperationTime().getTime() >= beforeOperation);
			assertTrue(receiptTime(session, ticket.getId()).getTime() >= beforeOperation - 1000);
		}
		// A whole-second close can also round into the immediate future. The next
		// operation is clamped to that persisted boundary instead of falsely failing.
		CashSession.close(session, terminal, second.getId());
		Date roundedEnd = new Date(((System.currentTimeMillis() / 1000) + 2) * 1000);
		try (PreparedStatement update = session.getConnection()
				.prepareStatement("UPDATE CLOSEDCASH SET DATEEND = ? WHERE MONEY = ?")) {
			update.setTimestamp(1, new java.sql.Timestamp(roundedEnd.getTime()));
			update.setString(2, second.getId());
			update.executeUpdate();
		}
		Object[] nextMovement = movement("cashout");
		CashSession next = sales.savePaymentMovement(nextMovement, terminal);
		assertTrue(next.getOperationTime().getTime() >= roundedEnd.getTime());
		assertTrue(receiptTime(session, (String) nextMovement[0]).getTime() >= roundedEnd.getTime());
	}

	private Date receiptTime(Session session, String receipt) throws Exception {
		try (PreparedStatement query = session.getConnection()
				.prepareStatement("SELECT DATENEW FROM RECEIPTS WHERE ID = ?")) {
			query.setString(1, receipt);
			try (ResultSet result = query.executeQuery()) {
				assertTrue(result.next());
				return result.getTimestamp(1);
			}
		}
	}

	private void concurrentOpening(Session observer, String url, String user, String password) throws Exception {
		String terminal = register(observer);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			java.util.concurrent.Callable<String> operation = () -> {
				Session session = new Session(url, user, password);
				try {
					DataLogicSales sales = new DataLogicSales();
					sales.init(session);
					ready.countDown();
					assertTrue(start.await(10, TimeUnit.SECONDS));
					return sales.savePaymentMovement(movement("cashin"), terminal).getId();
				} finally {
					session.close();
				}
			};
			Future<String> first = pool.submit(operation);
			Future<String> second = pool.submit(operation);
			assertTrue(ready.await(10, TimeUnit.SECONDS));
			start.countDown();
			assertEquals(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
			assertEquals(1, sessions(observer, terminal));
		} finally {
			start.countDown();
			pool.shutdownNow();
		}
	}

	private String register(Session session) throws Exception {
		String id = UUID.randomUUID().toString();
		try (PreparedStatement insert = session.getConnection()
				.prepareStatement("INSERT INTO TERMINALS (ID, LEGACY_RESOURCE, LOCATION_ID) VALUES (?, ?, '0')")) {
			insert.setString(1, id);
			insert.setString(2, "test-" + id);
			insert.executeUpdate();
		}
		return id;
	}

	private TicketInfo ticket(int type) {
		TicketInfo ticket = new TicketInfo();
		ticket.setTicketType(type);
		ticket.setUser(new UserInfo("0", "Administrator"));
		ticket.setDate(new Date());
		double sign = type == TicketInfo.RECEIPT_REFUND ? -1.0 : 1.0;
		if (type != TicketInfo.RECEIPT_PAYMENT) {
			TaxInfo tax = new TaxInfo("000", "Tax Exempt", "000", new Date(0L), null, null, 0.0, false, null);
			ticket.addLine(new TicketLineInfo("gift-voucher-10", "Test product", "000", sign, 10.0, tax));
			ticket.getPayments().add(new PaymentInfoCash(sign * 10, sign * 10));
		}
		return ticket;
	}

	private Object[] movement(String method) {
		return new Object[]{UUID.randomUUID().toString(), null, new Date(), UUID.randomUUID().toString(), method,
				"cashout".equals(method) ? -10.0 : 10.0};
	}

	private int sessions(Session session, String terminal) throws Exception {
		try (PreparedStatement query = session.getConnection()
				.prepareStatement("SELECT COUNT(*) FROM CLOSEDCASH WHERE HOST = ?")) {
			query.setString(1, terminal);
			try (ResultSet result = query.executeQuery()) {
				result.next();
				return result.getInt(1);
			}
		}
	}

	private String receiptCash(Session session, String receipt) throws Exception {
		try (PreparedStatement query = session.getConnection()
				.prepareStatement("SELECT MONEY FROM RECEIPTS WHERE ID = ?")) {
			query.setString(1, receipt);
			try (ResultSet result = query.executeQuery()) {
				return result.next() ? result.getString(1) : null;
			}
		}
	}
}
