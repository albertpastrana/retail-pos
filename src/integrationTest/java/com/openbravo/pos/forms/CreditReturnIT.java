package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.util.Date;
import java.util.Locale;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.payment.PaymentInfoCash;
import com.openbravo.pos.payment.PaymentInfoTicket;
import com.openbravo.pos.reports.CashClosingRepository;
import com.openbravo.pos.reports.SalesSummaryParameters;
import com.openbravo.pos.scripting.ScriptFactory;
import com.openbravo.pos.ticket.TaxInfo;
import com.openbravo.pos.ticket.TicketInfo;
import com.openbravo.pos.ticket.TicketLineInfo;
import com.openbravo.pos.ticket.UserInfo;

public class CreditReturnIT {
	@Test
	void accountLedgerCoversOldestSaleAndRejectsOverpaymentWithoutChangingHistory() throws Exception {
		String url = "jdbc:derby:memory:accountLedgerIT;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CLOSEDCASH VALUES ('credit-cash', 'credit-host', 1, CURRENT_TIMESTAMP, NULL)");
				sql.executeUpdate(
						"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, MAXDEBT, CURDEBT) VALUES ('credit', 'credit', 'Test & account', 1000, 0)");
			}
			assertThat(com.openbravo.pos.customers.CustomerAccount.load(session, sales.loadCustomerExt("credit"))
					.movements()).isEmpty();
			for (double amount : new double[]{40, 60}) {
				TicketInfo sale = ticket(sales, TicketInfo.RECEIPT_NORMAL, amount);
				sale.getPayments().add(new PaymentInfoTicket(amount, "debt"));
				sales.saveTicket(sale, "0");
			}
			TicketInfo refund = ticket(sales, TicketInfo.RECEIPT_REFUND, -50);
			refund.getPayments().add(new PaymentInfoTicket(-50, "debt"));
			sales.saveTicket(refund, "0");
			collect(sales, 20);
			var account = com.openbravo.pos.customers.CustomerAccount.load(session, sales.loadCustomerExt("credit"));
			assertThat(account.matches()).isTrue();
			assertThat(account.balance()).isEqualByComparingTo("30");
			assertThat(account.movements()).hasSize(4);
			assertThat(
					account.movements().stream().filter(m -> m.pending() != null).map(m -> m.pending().doubleValue()))
					.containsExactly(30.0, 0.0);
			assertThat(account.movements().get(0).balance()).isEqualByComparingTo("30");
			TicketInfo stale = ticket(sales, TicketInfo.RECEIPT_PAYMENT, 0);
			stale.getPayments().add(new PaymentInfoCash(31, 31));
			stale.getPayments().add(new PaymentInfoTicket(-31, "debtpaid"));
			assertThatThrownBy(() -> sales.saveTicket(stale, "0")).isInstanceOf(BasicException.class);
			assertThat(com.openbravo.pos.customers.CustomerAccount.load(session, sales.loadCustomerExt("credit"))
					.movements()).hasSize(4);
			TicketInfo loaded = sales.loadTicket(TicketInfo.RECEIPT_PAYMENT, account.movements().get(0).number());
			assertThat(loaded.getAccountBalance()).isEqualTo(30);
			DataLogicSystem system = new DataLogicSystem();
			system.init(session);
			Locale before = Locale.getDefault();
			try {
				for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
					AppLocal.setLocale(locale);
					String statement = com.openbravo.pos.customers.CustomerAccountPrint
							.document(sales.loadCustomerExt("credit"), account, null);
					assertThat(statement).contains("Test &amp; account",
							AppLocal.getIntString("customer.account.pending"));
					String receipt = com.openbravo.pos.customers.CustomerAccountPrint
							.document(sales.loadCustomerExt("credit"), account, loaded);
					assertThat(receipt).contains(loaded.printAccountBalance());
					var printer = new com.openbravo.pos.printer.TicketParser(
							new com.openbravo.pos.printer.DeviceTicket(), system);
					printer.printTicket(statement);
					printer.printTicket(receipt);
					var script = ScriptFactory.getScriptEngine(ScriptFactory.VELOCITY);
					script.put("ticket", loaded);
					assertThat(script.eval(system.getResourceAsXML("Printer.Ticket")).toString())
							.contains(loaded.printAccountBalance()).doesNotContain("${ticket.printAccount");
				}
			} finally {
				AppLocal.setLocale(before);
			}
			TicketInfo changed = ticket(sales, TicketInfo.RECEIPT_PAYMENT, 0);
			changed.getPayments().add(new PaymentInfoCash(5, 5));
			changed.getPayments().add(new PaymentInfoTicket(-5, "debtpaid"));
			collect(sales, 10);
			assertThatThrownBy(() -> sales.saveTicket(changed, "0")).isInstanceOf(BasicException.class);
			collect(sales, 20);
			assertThat(sales.loadTicket(TicketInfo.RECEIPT_PAYMENT, loaded.getTicketId()).getAccountBalance())
					.isEqualTo(30);
			var staleView = sales.loadCustomerExt("credit");
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate("UPDATE CUSTOMERS SET CURDEBT = 5 WHERE ID = 'credit'");
			}
			var mismatched = com.openbravo.pos.customers.CustomerAccount.load(session, staleView);
			assertThat(mismatched.matches()).isFalse();
			assertThat(mismatched.storedBalance()).isEqualByComparingTo("5");
			assertThat(sales.loadCustomerExt("credit").getCurdebt()).isEqualTo(5);
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, CURDEBT) VALUES ('precision', 'precision', 'Precision', 0)");
			}
			for (int i = 0; i < 2; i++) {
				TicketInfo sale = ticket(sales, TicketInfo.RECEIPT_NORMAL, 1.005);
				sale.setCustomer(sales.loadCustomerExt("precision"));
				sale.getPayments().add(new PaymentInfoTicket(1.005, "debt"));
				sales.saveTicket(sale, "0");
			}
			var preciseCustomer = sales.loadCustomerExt("precision");
			var precise = com.openbravo.pos.customers.CustomerAccount.load(session, preciseCustomer);
			assertThat(precise.matches()).isTrue();
			assertThat(precise.balance()).isEqualByComparingTo("2.01");
			assertThat(precise.movements()).allSatisfy(m -> assertThat(m.pending()).isEqualByComparingTo("1.005"));
			preciseCustomer.setName("A".repeat(41) + "😀 & <");
			String unicode = com.openbravo.pos.customers.CustomerAccountPrint.document(preciseCustomer, precise, null);
			assertThat(unicode).contains("😀", "&amp;", "&lt;");
			new com.openbravo.pos.printer.TicketParser(new com.openbravo.pos.printer.DeviceTicket(), system)
					.printTicket(unicode);
		} finally {
			session.close();
		}
	}

	@Test
	void creditSaleReturnAndPartialCollectionPreserveBalanceStockAndCash() throws Exception {
		String url = "jdbc:derby:memory:creditReturnIT;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		Locale before = Locale.getDefault();
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			DataLogicSystem system = new DataLogicSystem();
			system.init(session);
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CLOSEDCASH VALUES ('credit-cash', 'credit-host', 1, CURRENT_TIMESTAMP, NULL)");
				sql.executeUpdate(
						"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, MAXDEBT, CURDEBT) VALUES ('credit', 'credit', 'Test account', 1000, 0)");
			}
			TicketInfo sale = ticket(sales, TicketInfo.RECEIPT_NORMAL, 200);
			sale.getPayments().add(new PaymentInfoTicket(200, "debt"));
			sales.saveTicket(sale, "0");
			assertThat(sales.loadCustomerExt("credit").getCurdebt()).isEqualTo(200);
			TicketInfo refund = ticket(sales, TicketInfo.RECEIPT_REFUND, -150);
			refund.getPayments().add(new PaymentInfoTicket(-150, "debt"));
			sales.saveTicket(refund, "0");
			assertThat(sales.loadCustomerExt("credit").getCurdebt()).isEqualTo(50);
			assertThat(sales.getCashTotal("credit-cash")).isZero();
			var closing = new CashClosingRepository()
					.load(session.getConnection(),
							new SalesSummaryParameters(new Date(0), new Date(System.currentTimeMillis() + 86400000)))
					.get(0);
			assertThat(closing.getPayments()).containsEntry("debt", 50.0).doesNotContainKeys("cashrefund", "cash");
			TicketInfo loaded = sales.loadTicket(TicketInfo.RECEIPT_REFUND, refund.getTicketId());
			assertThat(loaded.getProperty("account.return.balance")).isEqualTo("50.0");
			for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
				AppLocal.setLocale(locale);
				for (String template : new String[]{"Printer.Ticket", "Printer.TicketPreview"}) {
					var script = ScriptFactory.getScriptEngine(ScriptFactory.VELOCITY);
					script.put("ticket", loaded);
					String rendered = script.eval(system.getResourceAsXML(template)).toString();
					assertThat(rendered)
							.contains(AppLocal.getIntString("label.accountbalance"), loaded.printAccountReturnBalance())
							.doesNotContain("${ticket.printAccount", "<opendrawer/>");
				}
			}
			collect(sales, 20);
			assertThat(sales.loadCustomerExt("credit").getCurdebt()).isEqualTo(30);
			collect(sales, 30);
			assertThat(sales.loadCustomerExt("credit").getCurdebt()).isNull();
			assertThat(sales.getCashTotal("credit-cash")).isEqualTo(50);
			// A later reprint keeps the balance at return time, not today's balance.
			assertThat(sales.loadTicket(TicketInfo.RECEIPT_REFUND, refund.getTicketId())
					.getProperty("account.return.balance")).isEqualTo("50.0");
			try (Statement sql = session.getConnection().createStatement();
					var result = sql
							.executeQuery("SELECT SUM(UNITS) FROM STOCKDIARY WHERE PRODUCT = 'gift-voucher-10'")) {
				result.next();
				assertThat(result.getDouble(1)).isEqualTo(-1);
			}
		} finally {
			AppLocal.setLocale(before);
			session.close();
		}
	}

	@Test
	void excessIssuesVoucherAndStaleOrFailedReturnsRollBack() throws Exception {
		String url = "jdbc:derby:memory:creditReturnExcessIT;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CLOSEDCASH VALUES ('credit-cash', 'credit-host', 1, CURRENT_TIMESTAMP, NULL)");
				sql.executeUpdate(
						"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, CURDEBT) VALUES ('credit', 'credit', 'Test account', 50)");
			}
			TicketInfo stale = ticket(sales, TicketInfo.RECEIPT_REFUND, -60);
			stale.getPayments().add(new PaymentInfoTicket(-60, "debt"));
			assertThatThrownBy(() -> sales.saveTicket(stale, "0")).isInstanceOf(BasicException.class);
			TicketInfo failed = ticket(sales, TicketInfo.RECEIPT_REFUND, -40);
			failed.getPayments().add(new PaymentInfoTicket(-40, "debt"));
			failed.setActiveCash("missing-cash");
			assertThatThrownBy(() -> sales.saveTicket(failed, "0")).isInstanceOf(BasicException.class);
			assertThat(sales.loadCustomerExt("credit").getCurdebt()).isEqualTo(50);
			assertThat(failed.hasAccountReturnBalance()).isFalse();
			TicketInfo excess = ticket(sales, TicketInfo.RECEIPT_REFUND, -150);
			excess.getPayments().add(new PaymentInfoTicket(-50, "debt"));
			excess.getPayments().add(new PaymentInfoTicket(-100, "paperout"));
			sales.saveTicket(excess, "0");
			assertThat(sales.loadCustomerExt("credit").getCurdebt()).isZero();
			assertThat(sales.getCashTotal("credit-cash")).isZero();
			for (String method : new String[]{"cashrefund", "magcardrefund"}) {
				try (Statement sql = session.getConnection().createStatement()) {
					sql.executeUpdate("UPDATE CUSTOMERS SET CURDEBT = 50 WHERE ID = 'credit'");
				}
				TicketInfo mixed = ticket(sales, TicketInfo.RECEIPT_REFUND, -80);
				mixed.getPayments().add(new PaymentInfoTicket(-50, "debt"));
				mixed.getPayments().add(new PaymentInfoTicket(-30, method));
				sales.saveTicket(mixed, "0");
				assertThat(sales.loadCustomerExt("credit").getCurdebt()).isZero();
				assertThat(sales.loadTicket(TicketInfo.RECEIPT_REFUND, mixed.getTicketId()).getPayments())
						.anySatisfy(payment -> {
							assertThat(payment.getName()).isEqualTo(method);
							assertThat(payment.getTotal()).isEqualTo(-30);
						});
			}
			assertThat(sales.getCashTotal("credit-cash")).isEqualTo(-30);
			try (Statement sql = session.getConnection().createStatement();
					var result = sql.executeQuery(
							"SELECT BALANCE FROM GIFTVOUCHERS WHERE ISSUEDRECEIPT = '" + excess.getId() + "'")) {
				assertThat(result.next()).isTrue();
				assertThat(result.getDouble(1)).isEqualTo(100);
			}
			assertThatThrownBy(() -> sales.saveTicket(stale, "0")).isInstanceOf(BasicException.class);
			try (Statement sql = session.getConnection().createStatement();
					var result = sql.executeQuery("SELECT COUNT(*) FROM RECEIPTS")) {
				result.next();
				assertThat(result.getInt(1)).isEqualTo(3);
			}
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate("UPDATE CUSTOMERS SET CURDEBT = 0.3 WHERE ID = 'credit'");
			}
			for (double amount : new double[]{0.1, 0.2}) {
				TicketInfo cents = ticket(sales, TicketInfo.RECEIPT_REFUND, -amount);
				cents.getPayments().add(new PaymentInfoTicket(-amount, "debt"));
				sales.saveTicket(cents, "0");
			}
			assertThat(sales.loadCustomerExt("credit").getCurdebt()).isZero();
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate("UPDATE CUSTOMERS SET CURDEBT = 0.29999999999999 WHERE ID = 'credit'");
			}
			TicketInfo rounded = ticket(sales, TicketInfo.RECEIPT_REFUND, -0.3);
			rounded.getPayments().add(new PaymentInfoTicket(-0.3, "debt"));
			sales.saveTicket(rounded, "0");
			assertThat(rounded.getProperty("account.return.balance")).isEqualTo("0.0");
			// Changing an account refund to cash must not retain its old balance snapshot.
			TicketInfo cashOnly = ticket(sales, TicketInfo.RECEIPT_REFUND, -20);
			cashOnly.setProperty("account.return.balance", "999.0");
			cashOnly.getPayments().add(new PaymentInfoTicket(-20, "cashrefund"));
			sales.saveTicket(cashOnly, "0");
			assertThat(cashOnly.hasAccountReturnBalance()).isFalse();
			assertThat(sales.loadTicket(TicketInfo.RECEIPT_REFUND, cashOnly.getTicketId()).hasAccountReturnBalance())
					.isFalse();
		} finally {
			session.close();
		}
	}

	private static void collect(DataLogicSales sales, double amount) throws Exception {
		TicketInfo collection = ticket(sales, TicketInfo.RECEIPT_PAYMENT, 0);
		collection.getPayments().add(new PaymentInfoCash(amount, amount));
		collection.getPayments().add(new PaymentInfoTicket(-amount, "debtpaid"));
		sales.saveTicket(collection, "0");
	}

	private static TicketInfo ticket(DataLogicSales sales, int type, double value) throws Exception {
		TicketInfo ticket = new TicketInfo();
		ticket.setTicketType(type);
		ticket.setUser(new UserInfo("0", "Administrator"));
		ticket.setActiveCash("credit-cash");
		ticket.setCustomer(sales.loadCustomerExt("credit"));
		if (value != 0) {
			TaxInfo tax = new TaxInfo("000", "Tax Exempt", "000", new Date(0), null, null, 0, false, null);
			ticket.addLine(new TicketLineInfo("gift-voucher-10", "Test product", "000", value > 0 ? 4 : -3,
					Math.abs(value) / (value > 0 ? 4 : 3), tax));
		}
		return ticket;
	}
}
