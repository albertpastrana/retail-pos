package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.*;
import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.*;
import com.openbravo.pos.payment.PaymentInfoTicket;
import com.openbravo.pos.ticket.*;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class CustomerVisitIT {
	@Test
	void derby() throws Exception {
		verify(null, null, null);
	}
	@Test
	void mysql() throws Exception {
		verify(System.getProperty("pos.mysql.url"), System.getProperty("pos.mysql.user"),
				System.getProperty("pos.mysql.password"));
		String url = System.getProperty("pos.mysql.url");
		if (url != null)
			try (Fixture fixture = new Fixture(url + (url.contains("?") ? "&" : "?") + "useAffectedRows=true",
					System.getProperty("pos.mysql.user"), System.getProperty("pos.mysql.password"), false)) {
				DataLogicSales sales = new DataLogicSales();
				sales.init(fixture.session);
				try (var sql = fixture.session.getConnection().createStatement()) {
					assertThat(sql.executeUpdate("UPDATE CLOSEDCASH SET MONEY = MONEY WHERE MONEY = 'visit-cash'"))
							.isZero();
				}
				voucherCorrectionRace(fixture, sales, new CustomerVisit(fixture.session, sales));
			}
	}
	@Test
	void postgres() throws Exception {
		verify(System.getProperty("pos.postgres.url"), System.getProperty("pos.postgres.user"),
				System.getProperty("pos.postgres.password"));
	}
	private void verify(String server, String user, String password) throws Exception {
		for (boolean upgrade : new boolean[]{false, true}) {
			try (Fixture fixture = new Fixture(server, user, password, upgrade)) {
				var session = fixture.session;
				var sales = new DataLogicSales();
				sales.init(session);
				var visit = new CustomerVisit(session, sales);
				for (double collection : new double[]{50, 0, 20}) {
					String customer = customer(session);
					TicketInfo sale = sale(sales, customer, 4, 50);
					double stockBefore = stock(session);
					double cashBefore = sales.getCashTotal("visit-cash");
					var snapshot = visit.load(customer);
					assertThat(snapshot.items()).hasSize(4);
					var selections = snapshot.items().subList(0, 3).stream()
							.map(i -> new CustomerVisit.Return(i.sale(), i.line(), 1)).toList();
					var result = settle(visit, customer, snapshot, selections, collection);
					assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt()))
							.isEqualByComparingTo(Double.toString(50 - collection));
					assertThat(result.refunds()).hasSize(1);
					TicketInfo refund = sales.loadTicket(TicketInfo.RECEIPT_REFUND,
							result.refunds().get(0).getTicketId());
					assertThat(refund.getOriginalTicket()).isEqualTo(sale.getId());
					assertThat(refund.getLines()).extracting(l -> l.getProperty("refund.originalLine"))
							.containsExactly("0", "1", "2");
					assertThat(stock(session)).isEqualTo(stockBefore + 3);
					assertThat(sales.getCashTotal("visit-cash")).isEqualTo(cashBefore + collection);
					var account = CustomerAccount.load(session, sales.loadCustomerExt(customer));
					assertThat(account.matches()).isTrue();
					assertThat(account.movements().stream().filter(m -> m.originalNumber() != null)).singleElement()
							.satisfies(m -> {
								assertThat(m.originalNumber()).isEqualTo(sale.getTicketId());
								assertThat(CustomerAccountPrint.movement(m))
										.contains(Integer.toString(sale.getTicketId()));
							});
					if (collection == 50) {
						assertThat(visit.load(customer).items()).isEmpty();
					} else {
						assertThat(visit.load(customer).items()).singleElement()
								.satisfies(i -> assertThat(i.line()).isEqualTo(3));
						// A second submission of the stale screen cannot duplicate returns.
						assertThatThrownBy(() -> settle(visit, customer, snapshot, selections, 0))
								.isInstanceOf(BasicException.class);
					}
				}
				multipleSalesExcessAndRollback(session, sales, visit);
				fractionalReturnsAndOrdinaryExchange(session, sales, visit);
				discountedReturns(session, sales, visit);
				loyaltyReturns(session, sales, visit);
				originalReceiptPricesSurviveLoyaltyReturns(session, sales, visit);
				totalDiscountBaseExcludesNegativeExchangeLines(session, sales, visit);
				cardRefundCorrection(session, sales, visit);
				ordinaryDebtSaleAfterCollection(fixture, sales);
				reassignedMovementDoesNotLeak(fixture, sales);
				voucherCorrectionRace(fixture, sales, visit);
				closedSessionCorrections(fixture, sales);
				vanishingRefundQuote(fixture, sales, visit);
				replacementsAreAtomic(session, sales, visit);
				concurrentReturns(fixture, sales, visit);
				concurrentCollectionReplacement(fixture, sales, visit);
				concurrentExchangeLocks(fixture, sales);
				customerLockSurvivesCursorClose(fixture, sales);
				quotedAmountMustMatch(session, sales, visit);
				collectionDoesNotDependOnItems(session, sales, visit);
				selectedSaleDoesNotSettleOtherSales(session, sales, visit);
				externalVoucherCollection(session, sales, visit);
				paperVoucherCollection(session, sales, visit);
				serializedMixedCollection(fixture, sales, visit);
				failedCommitBoundary(fixture);
				DatabaseMigrator.migrate(fixture.url, user, password);
				assertThat(sales.loadCustomerExt(fixture.legacyCustomer)).isNotNull();
				try (var sql = session.getConnection().createStatement();
						var row = sql.executeQuery("SELECT ORIGINALTICKET FROM TICKETS WHERE ID = 'legacy-refund'")) {
					assertThat(row.next()).isTrue();
					assertThat(row.getString(1)).isNull();
				}
				try (var sql = session.getConnection().createStatement()) {
					assertThatThrownBy(() -> sql.executeUpdate(
							"UPDATE TICKETS SET ORIGINALTICKET = 'missing-original' WHERE ID = 'legacy-refund'"))
							.isInstanceOf(SQLException.class);
				}
			}
		}
	}
	private void selectedSaleDoesNotSettleOtherSales(Session session, DataLogicSales sales, CustomerVisit visit)
			throws Exception {
		for (boolean returnInstead : new boolean[]{false, true}) {
			String customer = customer(session);
			TicketInfo older = sale(sales, customer, 1, 40);
			TicketInfo newer = sale(sales, customer, 1, 60);
			var snapshot = visit.load(customer, newer.getId(), true);
			assertThat(snapshot.debt()).isEqualByComparingTo("100");
			assertThat(snapshot.payable()).isEqualByComparingTo("60");
			assertThat(snapshot.items()).allSatisfy(i -> assertThat(i.ticketId()).isEqualTo(newer.getId()));
			long receipts = count(session, "RECEIPTS");
			assertThatThrownBy(() -> settle(visit, customer, snapshot, List.of(), 61))
					.isInstanceOf(BasicException.class);
			var wrongReturn = List.of(new CustomerVisit.Return(older.getTicketId(), 0, 1));
			assertThatThrownBy(() -> settle(visit, customer, snapshot, wrongReturn, 0))
					.isInstanceOf(BasicException.class);
			assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
			var first = settle(visit, customer, snapshot, List.of(), returnInstead ? 20 : 60);
			TicketInfo collected = sales.loadTicket(TicketInfo.RECEIPT_PAYMENT, first.collection().getTicketId());
			assertThat(collected.getAccountTicket()).isEqualTo(newer.getId());
			assertPending(session, sales, customer, older, "40");
			assertPending(session, sales, customer, newer, returnInstead ? "40" : "0");
			assertThatThrownBy(() -> settle(visit, customer, snapshot, List.of(), 1))
					.isInstanceOf(BasicException.class);
			assertThatThrownBy(() -> sales.deleteTicket(newer, "0")).isInstanceOf(BasicException.class);
			if (returnInstead) {
				var current = visit.load(customer, newer.getId(), true);
				var returned = settle(visit, customer, current,
						List.of(new CustomerVisit.Return(newer.getTicketId(), 0, 1)), 0);
				assertThat(returned.refunds()).singleElement().satisfies(refund -> {
					assertThat(refund.getAccountTicket()).isEqualTo(newer.getId());
					assertThat(refund.getPayments()).anySatisfy(p -> {
						assertThat(p.getName()).isEqualTo("debt");
						assertThat(p.getTotal()).isEqualTo(-40);
					}).anySatisfy(p -> {
						assertThat(p.getName()).isEqualTo("paperout");
						assertThat(p.getTotal()).isEqualTo(-20);
					});
				});
				assertPending(session, sales, customer, older, "40");
				assertPending(session, sales, customer, newer, "0");
				assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt()))
						.isEqualByComparingTo("40");
				// Correcting a linked refund into an exchange keeps its sale scope.
				var exchange = returned.refunds().get(0).copyTicket();
				exchange.setTicketType(TicketInfo.RECEIPT_NORMAL);
				exchange.setTicketId(0);
				var replacementItem = newer.getLine(0).copyTicketLine();
				replacementItem.setPrice(50);
				exchange.addLine(replacementItem);
				exchange.getPayments().clear();
				exchange.getPayments().add(new PaymentInfoTicket(-10, "debt"));
				sales.replaceTicket(exchange, returned.refunds().get(0), "0", null);
				assertPending(session, sales, customer, older, "40");
				assertPending(session, sales, customer, newer, "30");
			} else {
				// Corrections reverse only their own allocation before reapplying.
				var replacement = collected.copyTicket();
				replacement.getPayments().clear();
				replacement.getPayments().add(new PaymentInfoTicket(20, "cash"));
				replacement.getPayments().add(new PaymentInfoTicket(-20, "debtpaid"));
				sales.replaceTicket(replacement, collected, "0", null);
				assertPending(session, sales, customer, older, "40");
				assertPending(session, sales, customer, newer, "40");
				sales.deleteTicket(replacement, "0");
				assertPending(session, sales, customer, older, "40");
				assertPending(session, sales, customer, newer, "60");
			}
		}
		String customer = customer(session);
		TicketInfo older = sale(sales, customer, 1, 40);
		TicketInfo newer = sale(sales, customer, 2, 30);
		var snapshot = visit.load(customer, newer.getId(), true);
		settle(visit, customer, snapshot, List.of(new CustomerVisit.Return(newer.getTicketId(), 0, 1)), 0);
		assertPending(session, sales, customer, older, "40");
		assertPending(session, sales, customer, newer, "30");
		var current = visit.load(customer, newer.getId(), false);
		var paid = visit.settle(customer, current, List.of(), BigDecimal.ZERO,
				List.of(new CustomerVisit.CollectionPart("cash", new BigDecimal("10.00"), new BigDecimal("15.00"), null,
						null), new CustomerVisit.CollectionPart("magcard", new BigDecimal("20.00"), null, null, null)),
				"paperout", new UserInfo("0", "Administrator"), "visit-cash", "0", null);
		assertThat(paid.collection().getAccountTicket()).isEqualTo(newer.getId());
		assertPending(session, sales, customer, older, "40");
		assertPending(session, sales, customer, newer, "0");
		// An unrelated customer's UUID cannot be used to scope this account.
		assertThatThrownBy(() -> visit.load(customer(session), newer.getId(), false))
				.isInstanceOf(BasicException.class);
		String reassignedCustomer = customer(session);
		TicketInfo first = sale(sales, reassignedCustomer, 1, 40);
		TicketInfo second = sale(sales, reassignedCustomer, 1, 60);
		var collected = settle(visit, reassignedCustomer, visit.load(reassignedCustomer, second.getId(), false),
				List.of(), 20).collection();
		var stale = visit.load(reassignedCustomer, second.getId(), false);
		var reassigned = collected.copyTicket();
		reassigned.setAccountTicket(first.getId());
		sales.replaceTicket(reassigned, collected, "0", null);
		assertThat(visit.load(reassignedCustomer).debt()).isEqualByComparingTo(stale.debt());
		// The overall balance is unchanged, but this sale's allocation changed.
		assertThatThrownBy(() -> settle(visit, reassignedCustomer, stale, List.of(), 1))
				.isInstanceOf(BasicException.class);
		assertPending(session, sales, reassignedCustomer, first, "20");
		assertPending(session, sales, reassignedCustomer, second, "60");
	}

	private void assertPending(Session session, DataLogicSales sales, String customer, TicketInfo sale, String amount)
			throws Exception {
		var account = CustomerAccount.load(session, sales.loadCustomerExt(customer));
		assertThat(account.matches()).isTrue();
		assertThat(account.movements().stream().filter(m -> sale.getId().equals(m.ticketId()))).singleElement()
				.satisfies(m -> assertThat(m.pending()).isEqualByComparingTo(amount));
	}
	private void externalVoucherCollection(Session session, DataLogicSales sales, CustomerVisit visit)
			throws Exception {
		String customer = customer(session);
		sale(sales, customer, 1, 50);
		double cashBefore = sales.getCashTotal("visit-cash");
		var snapshot = visit.load(customer);
		var result = visit.settle(customer, snapshot, List.of(), BigDecimal.ZERO, new BigDecimal("20.00"),
				com.openbravo.pos.payment.ExternalVoucher.PAYMENT, "paperout", new BigDecimal("20.00"), "Test voucher",
				new UserInfo("0", "Administrator"), "visit-cash", "0", null);
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isEqualByComparingTo("30");
		assertThat(result.collection().getPayments())
				.filteredOn(payment -> com.openbravo.pos.payment.ExternalVoucher.PAYMENT.equals(payment.getName()))
				.singleElement().satisfies(payment -> {
					assertThat(payment.getName()).isEqualTo(com.openbravo.pos.payment.ExternalVoucher.PAYMENT);
					assertThat(((com.openbravo.pos.payment.PaymentInfoTicket) payment).getLabel())
							.isEqualTo("Test voucher");
				});
		assertThat(sales.getCashTotal("visit-cash")).isEqualTo(cashBefore);
	}

	static String issueAccountVoucher(Session session, DataLogicSales sales) throws Exception {
		var visit = new CustomerVisit(session, sales);
		String source = customer(session);
		sale(sales, source, 1, 50);
		settle(visit, source, visit.load(source), List.of(), 30);
		var snapshot = visit.load(source);
		var item = snapshot.items().get(0);
		return settle(visit, source, snapshot, List.of(new CustomerVisit.Return(item.sale(), item.line(), 1)), 0)
				.refunds().get(0).getPayments().stream().filter(payment -> "paperout".equals(payment.getName()))
				.findFirst().orElseThrow().getTransactionID();
	}

	private void paperVoucherCollection(Session session, DataLogicSales sales, CustomerVisit visit) throws Exception {
		String code = issueAccountVoucher(session, sales);
		String customer = customer(session);
		sale(sales, customer, 1, 50);
		var user = new UserInfo("0", "Administrator");
		var collected = visit.settle(customer, visit.load(customer), List.of(), BigDecimal.ZERO,
				new BigDecimal("20.00"), "paperin", "paperout", BigDecimal.ZERO, null,
				code.toLowerCase(java.util.Locale.ROOT), user, "visit-cash", "0", null);
		assertThat(collected.collection().getPayments()).filteredOn(payment -> "paperin".equals(payment.getName()))
				.singleElement().satisfies(payment -> assertThat(payment.getTransactionID()).isEqualTo(code));
		assertThat(sales.findGiftVoucher(code).getBalance()).isEqualTo(10);
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isEqualByComparingTo("30");
		var snapshot = visit.load(customer);
		long receipts = count(session, "RECEIPTS");
		for (String invalid : new String[]{null, "", "missing-voucher", code}) {
			assertThatThrownBy(
					() -> visit.settle(customer, snapshot, List.of(), BigDecimal.ZERO, new BigDecimal("20.00"),
							"paperin", "paperout", BigDecimal.ZERO, null, invalid, user, "visit-cash", "0", null))
					.isInstanceOf(BasicException.class);
			assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
			assertThat(sales.findGiftVoucher(code).getBalance()).isEqualTo(10);
			assertThat(visit.load(customer)).isEqualTo(snapshot);
		}
		visit.settle(customer, snapshot, List.of(), BigDecimal.ZERO, new BigDecimal("10.00"), "paperin", "paperout",
				BigDecimal.ZERO, null, code, user, "visit-cash", "0", null);
		assertThat(sales.findGiftVoucher(code).getBalance()).isZero();
		String combined = customer(session);
		sale(sales, combined, 2, 50);
		var before = visit.load(combined);
		var item = before.items().get(0);
		var returns = List.of(new CustomerVisit.Return(item.sale(), item.line(), 1));
		long beforeReceipts = count(session, "RECEIPTS");
		double beforeStock = stock(session);
		assertThatThrownBy(() -> visit.settle(combined, before, returns, visit.quoteReturns(before, returns),
				new BigDecimal("20.00"), "paperin", "paperout", BigDecimal.ZERO, null, code, user, "visit-cash", "0",
				null)).isInstanceOf(BasicException.class);
		assertThat(count(session, "RECEIPTS")).isEqualTo(beforeReceipts);
		assertThat(stock(session)).isEqualTo(beforeStock);
		assertThat(visit.load(combined)).isEqualTo(before);
	}

	private void serializedMixedCollection(Fixture fixture, DataLogicSales sales, CustomerVisit visit)
			throws Exception {
		missingVoucherCodesFailBeforeReceiptWrites(fixture.session, sales);
		replacementAndSaleUseOneVoucherStockOrder(fixture, sales);
		voucherWriteLockSurvivesLookupClose(fixture, sales);
		String code = issueAccountVoucher(fixture.session, sales);
		String customer = customer(fixture.session);
		sale(sales, customer, 1, 50);
		var expected = visit.load(customer);
		var entered = new java.util.concurrent.CountDownLatch(1);
		var release = new java.util.concurrent.CountDownLatch(1);
		var contender = new Session(fixture.url, fixture.user, fixture.password);
		try {
			// MySQL's consistent customer read must precede the competing redemption.
			if (fixture.url.startsWith("jdbc:mysql:"))
				contender.getConnection().setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
			var other = new DataLogicSales() {
				@Override
				public com.openbravo.pos.customers.CustomerInfoExt loadCustomerExt(String id) throws BasicException {
					var result = super.loadCustomerExt(id);
					entered.countDown();
					try {
						if (!release.await(10, java.util.concurrent.TimeUnit.SECONDS))
							throw new BasicException("Competing voucher redemption was not released");
					} catch (InterruptedException exception) {
						Thread.currentThread().interrupt();
						throw new BasicException(exception);
					}
					return result;
				}
			};
			other.init(contender);
			var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
			try {
				var future = executor.submit(
						() -> new CustomerVisit(contender, other).settle(customer, expected, List.of(), BigDecimal.ZERO,
								List.of(new CustomerVisit.CollectionPart("paperin", new BigDecimal("20.00"),
										BigDecimal.ZERO, null, code),
										new CustomerVisit.CollectionPart("cash", new BigDecimal("30.00"),
												new BigDecimal("35.00"), null, null)),
								"paperout", new UserInfo("0", "Administrator"), "visit-cash", "0", null));
				assertThat(entered.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
				try (var sql = fixture.session.getConnection()
						.prepareStatement("UPDATE GIFTVOUCHERS SET BALANCE = BALANCE - 5 WHERE CODE = ?")) {
					sql.setString(1, code);
					assertThat(sql.executeUpdate()).isEqualTo(1);
				}
				release.countDown();
				var result = future.get(20, java.util.concurrent.TimeUnit.SECONDS);
				assertThat(result.collection().getPayments()).extracting(payment -> payment.getName())
						.containsExactly("paperin", "cash", "debtpaid");
				assertThat(((PaymentInfoTicket) result.collection().getPayments().get(0)).printVoucherBalance())
						.isEqualTo(com.openbravo.format.Formats.CURRENCY.formatValue(5.0));
				assertThat(sales.findGiftVoucher(code).getBalance()).isEqualTo(5);
				assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
			} finally {
				release.countDown();
				executor.shutdownNow();
				executor.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS);
			}
		} finally {
			contender.close();
		}
		// A refused component rolls back the complete mixed collection.
		String rejected = customer(fixture.session);
		sale(sales, rejected, 1, 50);
		var before = visit.load(rejected);
		long receipts = count(fixture.session, "RECEIPTS");
		var parts = List.of(
				new CustomerVisit.CollectionPart("cash", new BigDecimal("30.00"), new BigDecimal("30.00"), null, null),
				new CustomerVisit.CollectionPart("paperin", new BigDecimal("20.00"), BigDecimal.ZERO, null, code));
		assertThatThrownBy(() -> visit.settle(rejected, before, List.of(), BigDecimal.ZERO, parts, "paperout",
				new UserInfo("0", "Administrator"), "visit-cash", "0", null)).isInstanceOf(BasicException.class);
		assertThat(count(fixture.session, "RECEIPTS")).isEqualTo(receipts);
		assertThat(visit.load(rejected)).isEqualTo(before);
		assertThat(sales.findGiftVoucher(code).getBalance()).isEqualTo(5);
	}

	private void missingVoucherCodesFailBeforeReceiptWrites(Session session, DataLogicSales sales) throws Exception {
		String code = issueAccountVoucher(session, sales);
		var original = voucherStockSale(code, 1);
		sales.saveTicket(original, "0");
		long receipts = count(session, "RECEIPTS");
		double inventory = stock(session);
		for (String missing : new String[]{null, " "}) {
			var invalid = voucherStockSale(missing, 1);
			assertThatThrownBy(() -> sales.saveTicket(invalid, "0")).isInstanceOf(BasicException.class)
					.hasMessage(com.openbravo.pos.forms.AppLocal.getIntString("message.vouchercoderequired"));
			var replacement = original.copyTicket();
			replacement.getPayments().clear();
			replacement.getPayments().add(new PaymentInfoTicket(1, "paperin", missing, 0));
			assertThatThrownBy(() -> sales.replaceTicket(replacement, original, "0", null))
					.isInstanceOf(BasicException.class)
					.hasMessage(com.openbravo.pos.forms.AppLocal.getIntString("message.vouchercoderequired"));
			assertThat(session.getConnection().getAutoCommit()).isTrue();
			assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
			assertThat(stock(session)).isEqualTo(inventory);
			assertThat(sales.findGiftVoucher(code).getBalance()).isEqualTo(29);
		}
		// An unidentified legacy tender must not insert null into the lock set.
		try (var sql = session.getConnection()
				.prepareStatement("UPDATE PAYMENTS SET TRANSID = NULL WHERE RECEIPT = ? AND PAYMENT = 'paperin'")) {
			sql.setString(1, original.getId());
			assertThat(sql.executeUpdate()).isEqualTo(1);
		}
		sales.replaceTicket(original.copyTicket(), original, "0", null);
		assertThat(session.getConnection().getAutoCommit()).isTrue();
		assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
		// SUM of fractional stock rows may differ in its last binary digit on MySQL.
		assertThat(stock(session)).isCloseTo(inventory, within(0.000001));
	}

	private void replacementAndSaleUseOneVoucherStockOrder(Fixture fixture, DataLogicSales sales) throws Exception {
		String code = issueAccountVoucher(fixture.session, sales);
		var original = voucherStockSale(code, 10);
		sales.saveTicket(original, "0");
		var replacement = original.copyTicket();
		double stockBefore = stock(fixture.session);
		var contender = new Session(fixture.url, fixture.user, fixture.password);
		var other = new DataLogicSales();
		other.init(contender);
		var voucherHeld = new java.util.concurrent.CountDownLatch(1);
		var releaseCorrection = new java.util.concurrent.CountDownLatch(1);
		var saleRequestedVoucher = new java.util.concurrent.CountDownLatch(1);
		var paused = new java.util.concurrent.atomic.AtomicBoolean();
		var saleTouchedStock = new java.util.concurrent.atomic.AtomicBoolean();
		Connection first = observeReceiptLocks(fixture.session, sql -> {
		}, sql -> {
			if (sql.startsWith("UPDATE GIFTVOUCHERS SET BALANCE = BALANCE WHERE")
					&& paused.compareAndSet(false, true)) {
				voucherHeld.countDown();
				try {
					if (!releaseCorrection.await(15, java.util.concurrent.TimeUnit.SECONDS))
						throw new IllegalStateException("Correction was not released");
				} catch (InterruptedException exception) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException(exception);
				}
			}
		});
		Connection second = observeReceiptLocks(contender, sql -> {
			if (sql.startsWith("UPDATE STOCKCURRENT"))
				saleTouchedStock.set(true);
			if (sql.startsWith("UPDATE GIFTVOUCHERS"))
				saleRequestedVoucher.countDown();
		}, sql -> {
		});
		var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
		try {
			var correction = executor.submit(() -> sales.replaceTicket(replacement, original, "0", null));
			assertThat(voucherHeld.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			var concurrent = voucherStockSale(code, 5);
			var sale = executor.submit(() -> {
				other.saveTicket(concurrent, "0");
				return concurrent;
			});
			assertThat(saleRequestedVoucher.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			assertThatThrownBy(() -> sale.get(300, java.util.concurrent.TimeUnit.MILLISECONDS))
					.isInstanceOf(java.util.concurrent.TimeoutException.class);
			// A correction holds V before its stock write. The ordinary sale must
			// wait for V without first taking P, rather than forming P -> V -> P.
			assertThat(saleTouchedStock.get()).isFalse();
			releaseCorrection.countDown();
			correction.get(20, java.util.concurrent.TimeUnit.SECONDS);
			assertThat(sale.get(20, java.util.concurrent.TimeUnit.SECONDS)).isSameAs(concurrent);
			assertThat(saleTouchedStock.get()).isTrue();
			assertThat(sales.findGiftVoucher(code).getBalance()).isEqualTo(15);
			assertThat(stock(fixture.session)).isCloseTo(stockBefore - 1, within(0.00000001));
			assertThat(sales.loadTicket(TicketInfo.RECEIPT_NORMAL, replacement.getTicketId())).isNotNull();
			assertThat(sales.loadTicket(TicketInfo.RECEIPT_NORMAL, concurrent.getTicketId())).isNotNull();
		} finally {
			releaseCorrection.countDown();
			executor.shutdownNow();
			executor.awaitTermination(25, java.util.concurrent.TimeUnit.SECONDS);
			var field = Session.class.getDeclaredField("m_c");
			field.setAccessible(true);
			field.set(fixture.session, first);
			field.set(contender, second);
			contender.close();
		}
	}

	private static TicketInfo voucherStockSale(String code, double amount) {
		var ticket = new TicketInfo();
		ticket.setUser(new UserInfo("0", "Administrator"));
		ticket.setActiveCash("visit-cash");
		var tax = new TaxInfo("000", "Tax Exempt", "000", new java.util.Date(0), null, null, 0, false, 0);
		ticket.addLine(new TicketLineInfo("gift-voucher-10", "Fictional stocked item", "000", 1, amount, tax));
		ticket.getPayments().add(new PaymentInfoTicket(amount, "paperin", code, 0));
		return ticket;
	}

	private Connection observeReceiptLocks(Session session, java.util.function.Consumer<String> before,
			java.util.function.Consumer<String> after) throws Exception {
		Connection physical = session.getConnection();
		Connection observed = (Connection) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{Connection.class}, (proxy, method, args) -> {
					Object result = invokeJdbc(physical, method, args);
					if (method.getName().equals("prepareStatement")) {
						String sql = (String) args[0];
						PreparedStatement statement = (PreparedStatement) result;
						return java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
								new Class<?>[]{PreparedStatement.class}, (ignored, call, values) -> {
									boolean execute = call.getName().startsWith("execute");
									if (execute)
										before.accept(sql);
									Object value = invokeJdbc(statement, call, values);
									if (execute)
										after.accept(sql);
									return value;
								});
					}
					return result;
				});
		var field = Session.class.getDeclaredField("m_c");
		field.setAccessible(true);
		field.set(session, observed);
		return physical;
	}

	private void voucherWriteLockSurvivesLookupClose(Fixture fixture, DataLogicSales sales) throws Exception {
		String code = issueAccountVoucher(fixture.session, sales);
		var connection = fixture.session.getConnection();
		var contender = new Session(fixture.url, fixture.user, fixture.password);
		var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		try {
			connection.setAutoCommit(false);
			sales.lockGiftVouchers(List.of(code));
			assertThat(sales.findGiftVoucher(code).getBalance()).isEqualTo(30);
			// findGiftVoucher has closed its result cursor; the write lock must remain.
			var started = new java.util.concurrent.CountDownLatch(1);
			var update = executor.submit(() -> {
				try (var sql = contender.getConnection()
						.prepareStatement("UPDATE GIFTVOUCHERS SET BALANCE = BALANCE - 5 WHERE CODE = ?")) {
					sql.setString(1, code);
					started.countDown();
					return sql.executeUpdate();
				}
			});
			assertThat(started.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			assertThatThrownBy(() -> update.get(300, java.util.concurrent.TimeUnit.MILLISECONDS))
					.isInstanceOf(java.util.concurrent.TimeoutException.class);
			try (var sql = connection
					.prepareStatement("UPDATE GIFTVOUCHERS SET BALANCE = BALANCE - 20 WHERE CODE = ?")) {
				sql.setString(1, code);
				assertThat(sql.executeUpdate()).isEqualTo(1);
			}
			assertThat(sales.findGiftVoucher(code).getBalance()).isEqualTo(10);
			connection.commit();
			assertThat(update.get(10, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(1);
			assertThat(sales.findGiftVoucher(code).getBalance()).isEqualTo(5);
		} finally {
			connection.rollback();
			connection.setAutoCommit(true);
			executor.shutdownNow();
			executor.awaitTermination(15, java.util.concurrent.TimeUnit.SECONDS);
			contender.close();
		}
	}
	private void fractionalReturnsAndOrdinaryExchange(Session session, DataLogicSales sales, CustomerVisit visit)
			throws Exception {
		String customer = customer(session);
		TicketInfo original = sale(sales, customer, 4, 50);
		double cash = sales.getCashTotal("visit-cash");
		visit.settle(customer, visit.load(customer), List.of(), BigDecimal.ZERO, new BigDecimal("20.00"), "magcard",
				"paperout", new UserInfo("0", "Administrator"), "visit-cash", "0", null);
		assertThat(sales.getCashTotal("visit-cash")).isEqualTo(cash);
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isEqualByComparingTo("180");
		var stale = visit.load(customer);
		TicketInfo refund = new TicketInfo();
		refund.setTicketType(TicketInfo.RECEIPT_REFUND);
		refund.setOriginalTicket(original.getId());
		refund.setCustomer(sales.loadCustomerExt(customer));
		refund.setUser(new UserInfo("0", "Administrator"));
		refund.setActiveCash("visit-cash");
		TicketLineInfo line = original.getLine(1).copyTicketLine();
		line.setMultiply(-0.5);
		line.setProperty("refund.originalLine", "1");
		refund.addLine(line);
		refund.getPayments().add(new PaymentInfoTicket(-25, "cashrefund"));
		sales.saveTicket(refund, "0");
		// Even when debt did not change, a cash return invalidates the pending list.
		assertThatThrownBy(() -> settle(visit, customer, stale,
				List.of(new CustomerVisit.Return(original.getTicketId(), 1, 1)), 0)).isInstanceOf(BasicException.class);
		var current = visit.load(customer);
		var partial = List.of(new CustomerVisit.Return(original.getTicketId(), 1, 0.25));
		assertThat(visit.quoteReturns(current, partial)).isEqualByComparingTo("12.50");
		settle(visit, customer, current, partial, 0);
		assertThat(visit.remaining(original)[1]).isEqualTo(0.25);
		assertThatThrownBy(
				() -> settle(visit, customer, visit.load(customer), List.of(partial.get(0), partial.get(0)), 0))
				.isInstanceOf(BasicException.class);
		TicketInfo exchange = new TicketInfo();
		exchange.setTicketType(TicketInfo.RECEIPT_REFUND);
		exchange.setOriginalTicket(original.getId());
		exchange.setCustomer(sales.loadCustomerExt(customer));
		exchange.setUser(new UserInfo("0", "Administrator"));
		exchange.setActiveCash("visit-cash");
		TicketLineInfo returned = original.getLine(0).copyTicketLine();
		returned.setMultiply(-1);
		returned.setProperty("refund.originalLine", "0");
		exchange.addLine(returned);
		TicketLineInfo replacement = original.getLine(0).copyTicketLine();
		replacement.setMultiply(2);
		exchange.addLine(replacement);
		exchange.classifyExchangeByBalance();
		exchange.getPayments().add(new PaymentInfoTicket(50, "cash"));
		sales.saveTicket(exchange, "0");
		assertThat(exchange.getTicketType()).isEqualTo(TicketInfo.RECEIPT_NORMAL);
		assertThat(visit.remaining(original)[0]).isZero();
		assertThat(sales.loadTicket(TicketInfo.RECEIPT_NORMAL, exchange.getTicketId()).getOriginalTicket())
				.isEqualTo(original.getId());
	}
	private void multipleSalesExcessAndRollback(Session session, DataLogicSales sales, CustomerVisit visit)
			throws Exception {
		String customer = customer(session);
		TicketInfo first = sale(sales, customer, 2, 50);
		TicketInfo second = sale(sales, customer, 2, 50);
		var snapshot = visit.load(customer);
		var selected = List.of(new CustomerVisit.Return(first.getTicketId(), 0, 1),
				new CustomerVisit.Return(second.getTicketId(), 0, 1));
		long receipts = count(session, "RECEIPTS");
		double stock = stock(session);
		// Fail only the collection insert, after both refunds and their stock writes.
		try (var sql = session.getConnection().createStatement()) {
			sql.executeUpdate("ALTER TABLE TICKETS ADD CONSTRAINT VISIT_ROLLBACK CHECK (CUSTOMER <> '" + customer
					+ "' OR TICKETTYPE <> 2)");
			try {
				assertThatThrownBy(() -> settle(visit, customer, snapshot, selected, 100))
						.isInstanceOf(BasicException.class);
			} finally {
				sql.executeUpdate("ALTER TABLE TICKETS DROP CONSTRAINT VISIT_ROLLBACK");
			}
		}
		assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
		assertThat(stock(session)).isEqualTo(stock);
		assertThat(visit.load(customer)).isEqualTo(snapshot);
		var result = settle(visit, customer, snapshot, selected, 0);
		assertThat(result.refunds()).hasSize(2);
		assertThat(visit.load(customer).items()).hasSize(2);
		assertThat(stock(session)).isEqualTo(stock + 2);
		// A linked return against the newer sale does not hide an older sale.
		assertThat(visit.load(customer).items()).extracting(CustomerVisit.Item::sale).contains(first.getTicketId(),
				second.getTicketId());
		// Collection is deliberately account-level; reduce balance to 20, then return
		// 50.
		settle(visit, customer, visit.load(customer), List.of(), 80);
		var pending = visit.load(customer).items().get(0);
		var excess = settle(visit, customer, visit.load(customer),
				List.of(new CustomerVisit.Return(pending.sale(), pending.line(), 1)), 0);
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
		assertThat(excess.refunds().get(0).getPayments()).extracting(p -> p.getName()).containsExactly("debt",
				"paperout");
		try (var sql = session.getConnection()
				.prepareStatement("SELECT BALANCE FROM GIFTVOUCHERS WHERE ISSUEDRECEIPT = ?")) {
			sql.setString(1, excess.refunds().get(0).getId());
			try (var row = sql.executeQuery()) {
				assertThat(row.next()).isTrue();
				assertThat(row.getDouble(1)).isEqualTo(30);
			}
		}
		assertThatThrownBy(() -> settle(visit, customer, snapshot, selected, 0)).isInstanceOf(BasicException.class);
	}
	static CustomerVisit.Result settle(CustomerVisit visit, String customer, CustomerVisit.Snapshot snapshot,
			List<CustomerVisit.Return> selected, double collect) throws BasicException {
		return visit.settle(customer, snapshot, selected, visit.quoteReturns(snapshot, selected),
				BigDecimal.valueOf(collect), "cash", "paperout", new UserInfo("0", "Administrator"), "visit-cash", "0",
				null);
	}

	private void discountedReturns(Session session, DataLogicSales sales, CustomerVisit visit) throws Exception {
		String customer = customer(session);
		TicketInfo original = new TicketInfo();
		original.setCustomer(sales.loadCustomerExt(customer));
		original.setUser(new UserInfo("0", "Administrator"));
		original.setActiveCash("visit-cash");
		TaxInfo tax = new TaxInfo("000", "Tax Exempt", "000", new java.util.Date(0), null, null, 0, false, null);
		original.addLine(new TicketLineInfo("gift-voucher-10", "Discounted product", "000", 1, 100, tax));
		TicketLineInfo discount = new TicketLineInfo("Total discount", "000", 1, -10, tax);
		discount.setProperty("discount.scope", "total");
		discount.setProperty("discount.percent", "10.0");
		original.addLine(discount);
		original.getPayments().add(new PaymentInfoTicket(90, "debt"));
		sales.saveTicket(original, "0");
		long vouchers = count(session, "GIFTVOUCHERS");
		for (int i = 0; i < 2; i++) {
			var snapshot = visit.load(customer);
			assertThat(snapshot.items()).singleElement().satisfies(item -> assertThat(item.unitPrice()).isEqualTo(100));
			var selected = List.of(new CustomerVisit.Return(original.getTicketId(), 0, 0.5));
			assertThat(visit.quoteReturns(snapshot, selected)).isEqualByComparingTo("50.00");
			var saved = settle(visit, customer, snapshot, selected, 0);
			assertThat(saved.refunds().get(0).getTotal()).isEqualTo(-50);
			assertThat(count(session, "GIFTVOUCHERS")).isEqualTo(vouchers + i);
		}
		assertThat(visit.load(customer).debt()).isZero();
		assertThat(visit.remaining(original)[0]).isZero();
		String centsCustomer = customer(session);
		TicketInfo cents = original.copyTicket();
		cents.setTicketId(0);
		cents.setCustomer(sales.loadCustomerExt(centsCustomer));
		cents.getLine(0).setMultiply(2);
		cents.getLine(0).setPrice(9.99);
		cents.getLine(1).setPrice(-1);
		cents.getPayments().clear();
		cents.getPayments().add(new PaymentInfoTicket(18.98, "debt"));
		sales.saveTicket(cents, "0");
		for (double amount : new double[]{9.99, 9.99}) {
			var selected = List.of(new CustomerVisit.Return(cents.getTicketId(), 0, 1));
			var snapshot = visit.load(centsCustomer);
			assertThat(visit.quoteReturns(snapshot, selected)).isEqualByComparingTo(Double.toString(amount));
			settle(visit, centsCustomer, snapshot, selected, 0);
		}
		assertThat(visit.load(centsCustomer).debt()).isZero();
		assertThat(count(session, "GIFTVOUCHERS")).isEqualTo(vouchers + 2);
		mixedDiscountedReturns(session, sales, visit, original);
	}
	private void mixedDiscountedReturns(Session session, DataLogicSales sales, CustomerVisit visit, TicketInfo template)
			throws Exception {
		for (boolean visitFirst : new boolean[]{true, false}) {
			String customer = customer(session);
			TicketInfo original = template.copyTicket();
			original.setTicketId(0);
			original.setCustomer(sales.loadCustomerExt(customer));
			sales.saveTicket(original, "0");
			var half = List.of(new CustomerVisit.Return(original.getTicketId(), 0, 0.5));
			if (visitFirst)
				settle(visit, customer, visit.load(customer), half, 0);
			TicketInfo ordinary = cashRefund(sales, original, 0.5);
			long receipts = count(session, "RECEIPTS");
			double stockBefore = stock(session);
			// A prorated price is no longer the merchandise's return price.
			ordinary.getLine(0).setPrice(90);
			assertThatThrownBy(() -> sales.validateLinkedReturn(ordinary, null)).isInstanceOf(BasicException.class);
			assertThatThrownBy(() -> sales.saveTicket(ordinary, "0")).isInstanceOf(BasicException.class);
			assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
			assertThat(stock(session)).isEqualTo(stockBefore);
			// Refund All must not automatically reverse a standalone discount.
			visit.priceLinkedReturn(ordinary, null);
			sales.validateLinkedReturn(ordinary, null);
			TicketLineInfo adjustment = original.getLine(1).copyTicketLine();
			adjustment.setMultiply(-1);
			adjustment.setProperty("refund.originalLine", "1");
			ordinary.addLine(adjustment);
			assertThatThrownBy(() -> sales.validateLinkedReturn(ordinary, null)).isInstanceOf(BasicException.class);
			visit.priceLinkedReturn(ordinary, null);
			assertThat(ordinary.getLines()).hasSize(1);
			assertThat(ordinary.getTotal()).isEqualTo(-50);
			ordinary.getPayments().clear();
			ordinary.getPayments().add(new PaymentInfoTicket(visitFirst ? -40 : -50, "debt"));
			if (visitFirst)
				ordinary.getPayments().add(new PaymentInfoTicket(-10, "cashrefund"));
			sales.validateLinkedReturn(ordinary, null);
			sales.saveTicket(ordinary, "0");
			if (!visitFirst) {
				TicketInfo edited = ordinary.copyTicket();
				visit.priceLinkedReturn(edited, ordinary.getId());
				sales.validateLinkedReturn(edited, ordinary.getId());
				sales.replaceTicket(edited, ordinary, "0", null);
			}
			if (!visitFirst) {
				var saved = settle(visit, customer, visit.load(customer), half, 0).refunds().get(0);
				assertThat(saved.getTotal()).isEqualTo(-50);
				assertThat(saved.getPayments()).anySatisfy(payment -> {
					assertThat(payment.getName()).isEqualTo("paperout");
					assertThat(payment.getTotal()).isEqualTo(-10);
				});
			}
			assertThat(visit.remaining(original)[0]).isZero();
			assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
			assertThat(CustomerAccount.load(session, sales.loadCustomerExt(customer)).matches()).isTrue();
		}
		// Returning the second item retains its original price, not a remainder.
		String customer = customer(session);
		TicketInfo cents = template.copyTicket();
		cents.setTicketId(0);
		cents.setCustomer(sales.loadCustomerExt(customer));
		cents.getLine(0).setMultiply(2);
		cents.getLine(0).setPrice(9.99);
		cents.getLine(1).setPrice(-1);
		cents.getPayments().clear();
		cents.getPayments().add(new PaymentInfoTicket(18.98, "debt"));
		sales.saveTicket(cents, "0");
		settle(visit, customer, visit.load(customer), List.of(new CustomerVisit.Return(cents.getTicketId(), 0, 1)), 0);
		TicketInfo last = cashRefund(sales, cents, 1);
		visit.priceLinkedReturn(last, null);
		assertThat(last.getTotal()).isEqualTo(-9.99);
		last.getPayments().clear();
		last.getPayments().add(new PaymentInfoTicket(-8.99, "debt"));
		last.getPayments().add(new PaymentInfoTicket(-1, "cashrefund"));
		sales.saveTicket(last, "0");
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
	}
	private void loyaltyReturns(Session session, DataLogicSales sales, CustomerVisit visit) throws Exception {
		for (boolean totalDiscount : new boolean[]{true, false}) {
			String customer = customer(session);
			TicketInfo original = new TicketInfo();
			original.setCustomer(sales.loadCustomerExt(customer));
			original.setUser(new UserInfo("0", "Administrator"));
			original.setActiveCash("visit-cash");
			TaxInfo tax = new TaxInfo("000", "Exempt", "000", new java.util.Date(0), null, null, 0, false, null);
			original.addLine(new TicketLineInfo("gift-voucher-10", "Loyalty product", "000", 1, 100, tax));
			TicketLineInfo loyalty = new TicketLineInfo("Loyalty redemption", "000", 1, -10, tax);
			LoyaltyStamps.markRedemption(loyalty);
			original.addLine(loyalty);
			if (totalDiscount) {
				TicketLineInfo discount = new TicketLineInfo("Total discount", "000", 1, -9, tax);
				discount.setProperty("discount.scope", "total");
				original.addLine(discount);
			}
			double value = totalDiscount ? 81 : 90;
			original.getPayments().add(new PaymentInfoTicket(value, "debt"));
			sales.saveTicket(original, "0");
			var snapshot = visit.load(customer);
			var half = List.of(new CustomerVisit.Return(original.getTicketId(), 0, 0.5));
			assertThat(visit.quoteReturns(snapshot, half)).isEqualByComparingTo("50.00");
			var first = settle(visit, customer, snapshot, half, 0).refunds().get(0);
			assertThat(first.getTotal()).isEqualTo(-50);
			TicketInfo last = cashRefund(sales, original, 0.5);
			TicketLineInfo reversal = loyalty.copyTicketLine();
			reversal.setMultiply(-1);
			reversal.setProperty("refund.originalLine", "1");
			last.addLine(reversal);
			visit.priceLinkedReturn(last, null);
			assertThat(last.getLines()).hasSize(1);
			assertThat(last.getTotal()).isEqualTo(-50);
			last.getPayments().clear();
			last.getPayments().add(new PaymentInfoTicket(-(value - 50), "debt"));
			last.getPayments().add(new PaymentInfoTicket(-(100 - value), "cashrefund"));
			sales.saveTicket(last, "0");
			assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
		}
		String customer = customer(session);
		TicketInfo fractional = sale(sales, customer, 1, 10);
		TicketInfo source = fractional.copyTicket();
		source.getLine(0).setMultiply(0.3);
		source.getPayments().clear();
		source.getPayments().add(new PaymentInfoTicket(3, "debt"));
		sales.replaceTicket(source, fractional, "0", null);
		for (double quantity : new double[]{0.1, 0.2}) {
			var saved = settle(visit, customer, visit.load(customer),
					List.of(new CustomerVisit.Return(source.getTicketId(), 0, quantity)), 0);
			assertThat(saved.refunds().get(0).getLine(0).getMultiply()).isEqualTo(-quantity);
		}
		assertThat(visit.remaining(source)[0]).isZero();
		assertThat(CustomerVisit.returnUnits(0.9999995, 1)).isEqualTo(0.9999995);
		assertThat(CustomerVisit.returnUnits(1.0000005, 1)).isEqualTo(1);
		assertThatThrownBy(() -> CustomerVisit.returnUnits(1.00001, 1)).isInstanceOf(IllegalArgumentException.class);
		mixedTaxLoyaltyReturns(session, sales, visit);
		loyaltyPositiveTaxGroup(session, sales, visit);
	}
	private void loyaltyPositiveTaxGroup(Session session, DataLogicSales sales, CustomerVisit visit) throws Exception {
		String customer = customer(session);
		TaxInfo exempt = new TaxInfo("000", "Exempt", "000", new java.util.Date(0), null, null, 0, false, null);
		String taxedId = UUID.randomUUID().toString();
		try (var sql = session.getConnection().createStatement()) {
			sql.executeUpdate("INSERT INTO TAXES (ID, NAME, CATEGORY, RATE) VALUES ('" + taxedId
					+ "', 'Positive discount test', '000', 0.21)");
		}
		TaxInfo taxed = new TaxInfo(taxedId, "Positive discount test", "000", new java.util.Date(0), null, null, 0.21,
				false, null);
		TicketInfo original = new TicketInfo();
		original.setCustomer(sales.loadCustomerExt(customer));
		original.setUser(new UserInfo("0", "Administrator"));
		original.setActiveCash("visit-cash");
		original.addLine(new TicketLineInfo("gift-voucher-10", "Exempt merchandise", "000", 1, 5, exempt));
		original.addLine(new TicketLineInfo("gift-voucher-10", "Taxed merchandise", "000", 1, 100, taxed));
		TicketLineInfo redemption = new TicketLineInfo("Loyalty", "000", 1, -10, exempt);
		LoyaltyStamps.markRedemption(redemption);
		original.addLine(redemption);
		TicketLineInfo exemptAdjustment = new TicketLineInfo("Total discount", "000", 1, 0.5, exempt);
		exemptAdjustment.setProperty("discount.scope", "total");
		original.addLine(exemptAdjustment);
		TicketLineInfo taxedAdjustment = new TicketLineInfo("Total discount", "000", 1, -10, taxed);
		taxedAdjustment.setProperty("discount.scope", "total");
		original.addLine(taxedAdjustment);
		var taxes = new com.openbravo.pos.sales.TaxesLogic(sales.getTaxList().list());
		taxes.calculateTaxes(original);
		BigDecimal paid = CustomerAccount.money(original.getTotal());
		original.getPayments().add(new PaymentInfoTicket(paid.doubleValue(), "debt"));
		sales.saveTicket(original, "0");
		var snapshot = visit.load(customer);
		var selected = List.of(new CustomerVisit.Return(original.getTicketId(), 0, 1),
				new CustomerVisit.Return(original.getTicketId(), 1, 1));
		assertThat(visit.quoteReturns(snapshot, selected)).isEqualByComparingTo("126.00");
		TicketInfo refund = settle(visit, customer, snapshot, selected, 0).refunds().get(0);
		assertThat(CustomerAccount.money(-refund.getTotal())).isEqualByComparingTo("126.00");
		assertThat(refund.getPayments()).anySatisfy(payment -> {
			assertThat(payment.getName()).isEqualTo("paperout");
			assertThat(payment.getTotal()).isEqualTo(-21.6);
		});
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
	}
	private void originalReceiptPricesSurviveLoyaltyReturns(Session session, DataLogicSales sales, CustomerVisit visit)
			throws Exception {
		String taxId = UUID.randomUUID().toString();
		try (var sql = session.getConnection().createStatement()) {
			sql.executeUpdate("INSERT INTO TAXES (ID, NAME, CATEGORY, RATE) VALUES ('" + taxId
					+ "', 'Original receipt VAT', '000', 0.21)");
		}
		TaxInfo tax = new TaxInfo(taxId, "Original receipt VAT", "000", new java.util.Date(0), null, null, .21, false,
				null);
		TicketInfo original = new TicketInfo();
		original.setUser(new UserInfo("0", "Administrator"));
		original.setActiveCash("visit-cash");
		original.addLine(new TicketLineInfo("gift-voucher-10", "Winter pyjama 2XL", "000", 2, 29.95 / 1.21, tax));
		original.addLine(new TicketLineInfo("gift-voucher-10", "Winter pyjama M", "000", 1, 28.95 / 1.21, tax));
		original.addLine(new TicketLineInfo("gift-voucher-10", "Boxers", "000", 1, 21.95 / 1.21, tax));
		original.addLine(new TicketLineInfo("Other article", "000", 1, 13.95 / 1.21, tax));
		TicketLineInfo redemption = new TicketLineInfo("Victorines", "000", 1, -5 / 1.21, tax);
		LoyaltyStamps.markRedemption(redemption);
		original.addLine(redemption);
		original.getPayments().add(new PaymentInfoTicket(119.75, "magcard"));
		sales.saveTicket(original, "0");
		original = sales.loadTicket(TicketInfo.RECEIPT_NORMAL, original.getTicketId());
		assertThat(CustomerAccount.money(original.getTotal())).isEqualByComparingTo("119.75");
		for (boolean exchange : new boolean[]{true, false}) {
			TicketInfo refund = cashRefund(sales, original, 1);
			// Reject the former prorated amount before saving or approving tender.
			refund.getLine(0).setPrice(28.75 / 1.21);
			assertThatThrownBy(() -> sales.validateLinkedReturn(refund, null)).isInstanceOf(BasicException.class);
			visit.priceLinkedReturn(refund, null);
			assertThat(refund.getLine(0).getPrice()).isEqualTo(original.getLine(0).getPrice());
			assertThat(CustomerAccount.money(-refund.getTotal())).isEqualByComparingTo("29.95");
			if (exchange) {
				refund.setTicketType(TicketInfo.RECEIPT_NORMAL);
				refund.addLine(new TicketLineInfo("gift-voucher-10", "Replacement XL", "000", 1, 31.95 / 1.21, tax));
			}
			visit.priceLinkedReturn(refund, null);
			refund.getPayments().clear();
			refund.getPayments().add(new PaymentInfoTicket(exchange ? 2 : -29.95, exchange ? "cash" : "cashrefund"));
			sales.saveTicket(refund, "0");
			TicketInfo saved = sales.loadTicket(refund.getTicketType(), refund.getTicketId());
			assertThat(saved.getOriginalTicket()).isEqualTo(original.getId());
			assertThat(saved.getLine(0).getProperty("refund.originalLine")).isEqualTo("0");
			assertThat(saved.getLine(0).getPrice()).isEqualTo(original.getLine(0).getPrice());
			assertThat(CustomerAccount.money(saved.getTotal())).isEqualByComparingTo(exchange ? "2.00" : "-29.95");
			assertThat(saved.getLines()).noneMatch(CustomerVisit::isReturnAdjustment);
		}
		assertThat(visit.remaining(original)[0]).isZero();
		TicketInfo duplicate = cashRefund(sales, original, 1);
		assertThatThrownBy(() -> sales.saveTicket(duplicate, "0")).isInstanceOf(BasicException.class);
	}
	private void totalDiscountBaseExcludesNegativeExchangeLines(Session session, DataLogicSales sales,
			CustomerVisit visit) throws Exception {
		String customer = customer(session);
		TicketInfo exchange = new TicketInfo();
		exchange.setCustomer(sales.loadCustomerExt(customer));
		exchange.setUser(new UserInfo("0", "Administrator"));
		exchange.setActiveCash("visit-cash");
		TaxInfo tax = new TaxInfo("000", "Exempt", "000", new java.util.Date(0), null, null, 0, false, null);
		exchange.addLine(new TicketLineInfo("gift-voucher-10", "Replacement merchandise", "000", 200, 1, tax));
		exchange.addLine(new TicketLineInfo("gift-voucher-10", "Returned merchandise", "000", -100, 1, tax));
		TicketLineInfo discount = new TicketLineInfo("Total discount", "000", 1, -10, tax);
		discount.setProperty("discount.scope", "total");
		exchange.addLine(discount);
		exchange.getPayments().add(new PaymentInfoTicket(90, "debt"));
		sales.saveTicket(exchange, "0");
		var snapshot = visit.load(customer);
		assertThat(snapshot.items()).singleElement().satisfies(item -> {
			assertThat(item.units()).isEqualTo(200);
			assertThat(item.unitPrice()).isEqualTo(1);
		});
		var selected = List.of(new CustomerVisit.Return(exchange.getTicketId(), 0, 200));
		assertThat(visit.quoteReturns(snapshot, selected)).isEqualByComparingTo("200.00");
		TicketInfo refund = settle(visit, customer, snapshot, selected, 0).refunds().get(0);
		assertThat(refund.getTotal()).isEqualTo(-200);
		assertThat(refund.getPayments()).anySatisfy(payment -> {
			assertThat(payment.getName()).isEqualTo("debt");
			assertThat(payment.getTotal()).isEqualTo(-90);
		});
		assertThat(refund.getPayments()).anySatisfy(payment -> {
			assertThat(payment.getName()).isEqualTo("paperout");
			assertThat(payment.getTotal()).isEqualTo(-110);
		});
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
	}
	private void mixedTaxLoyaltyReturns(Session session, DataLogicSales sales, CustomerVisit visit) throws Exception {
		List<TaxInfo> merchandiseTaxes = new ArrayList<>();
		for (double rate : new double[]{0.21, 0.1}) {
			String id = UUID.randomUUID().toString();
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate("INSERT INTO TAXES (ID, NAME, CATEGORY, RATE) VALUES ('" + id + "', 'Mixed loyalty "
						+ id + "', '000', " + rate + ")");
			}
			merchandiseTaxes
					.add(new TaxInfo(id, "Mixed loyalty", "000", new java.util.Date(0), null, null, rate, false, null));
		}
		for (boolean discount : new boolean[]{true, false}) {
			String customer = customer(session);
			TicketInfo original = new TicketInfo();
			original.setCustomer(sales.loadCustomerExt(customer));
			original.setUser(new UserInfo("0", "Administrator"));
			original.setActiveCash("visit-cash");
			for (TaxInfo tax : merchandiseTaxes)
				original.addLine(new TicketLineInfo("gift-voucher-10", "Taxed merchandise", "000", 1,
						50 / (1 + tax.getRate()), tax));
			TaxInfo exempt = new TaxInfo("000", "Exempt", "000", new java.util.Date(0), null, null, 0, false, null);
			TicketLineInfo redemption = new TicketLineInfo("Loyalty", "000", 1, -10, exempt);
			LoyaltyStamps.markRedemption(redemption);
			original.addLine(redemption);
			if (discount) {
				for (TaxInfo tax : merchandiseTaxes) {
					TicketLineInfo adjustment = new TicketLineInfo("Total discount", "000", 1, -5 / (1 + tax.getRate()),
							tax);
					adjustment.setProperty("discount.scope", "total");
					original.addLine(adjustment);
				}
				TicketLineInfo adjustment = new TicketLineInfo("Loyalty total discount", "000", 1, 1, exempt);
				adjustment.setProperty("discount.scope", "total");
				original.addLine(adjustment);
			}
			var taxes = new com.openbravo.pos.sales.TaxesLogic(sales.getTaxList().list());
			taxes.calculateTaxes(original);
			BigDecimal paid = CustomerAccount.money(original.getTotal());
			original.getPayments().add(new PaymentInfoTicket(paid.doubleValue(), "debt"));
			sales.saveTicket(original, "0");
			var snapshot = visit.load(customer);
			var all = List.of(new CustomerVisit.Return(original.getTicketId(), 0, 1),
					new CustomerVisit.Return(original.getTicketId(), 1, 1));
			assertThat(visit.quoteReturns(snapshot, all)).isEqualByComparingTo("100.00");
			var half = List.of(new CustomerVisit.Return(original.getTicketId(), 0, 0.5),
					new CustomerVisit.Return(original.getTicketId(), 1, 0.5));
			TicketInfo first = settle(visit, customer, snapshot, half, 0).refunds().get(0);
			TicketInfo last = cashRefund(sales, original, 0.5);
			TicketLineInfo second = original.getLine(1).copyTicketLine();
			second.setMultiply(-0.5);
			second.setProperty("refund.originalLine", "1");
			last.addLine(second);
			visit.priceLinkedReturn(last, null);
			BigDecimal finalAmount = CustomerAccount.money(-last.getTotal());
			last.getPayments().clear();
			last.getPayments().add(new PaymentInfoTicket(-(paid.doubleValue() - 50), "debt"));
			last.getPayments().add(new PaymentInfoTicket(-(100 - paid.doubleValue()), "cashrefund"));
			sales.saveTicket(last, "0");
			assertThat(CustomerAccount.money(-first.getTotal()).add(finalAmount)).isEqualByComparingTo("100.00");
			assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
		}
	}
	private void closedSessionCorrections(Fixture fixture, DataLogicSales sales) throws Exception {
		for (boolean closeFirst : new boolean[]{true, false}) {
			for (boolean replace : new boolean[]{true, false}) {
				String terminal = UUID.randomUUID().toString();
				try (var sql = fixture.session.getConnection().createStatement()) {
					sql.executeUpdate("INSERT INTO TERMINALS (ID, LEGACY_RESOURCE, LOCATION_ID) VALUES ('" + terminal
							+ "', '" + terminal + "', '0')");
				}
				String customer = customer(fixture.session);
				TicketInfo original = sale(sales, customer, 1, 50);
				TicketInfo draft = cashRefund(sales, original, 0.5);
				draft.getPayments().clear();
				draft.getPayments().add(new PaymentInfoTicket(-25, "debt"));
				sales.saveTicket(draft, "0", terminal);
				TicketInfo refund = sales.loadTicket(TicketInfo.RECEIPT_REFUND, draft.getTicketId());
				TicketInfo successor = refund.copyTicket();
				Session contender = new Session(fixture.url, fixture.user, fixture.password);
				contender.getConnection().setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
				DataLogicSales other = new DataLogicSales();
				other.init(contender);
				var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
				fixture.session.begin();
				try {
					if (closeFirst)
						CashSession.close(fixture.session, terminal, refund.getActiveCash());
					else if (replace)
						sales.replaceTicket(successor, refund, "0", terminal);
					else
						sales.deleteTicket(refund, "0");
					var started = new java.util.concurrent.CountDownLatch(1);
					var future = executor.submit(() -> {
						started.countDown();
						if (!closeFirst)
							CashSession.close(contender, terminal, refund.getActiveCash());
						else if (replace)
							other.replaceTicket(successor, refund, "0", terminal);
						else
							other.deleteTicket(refund, "0");
						return null;
					});
					assertThat(started.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
					assertThatThrownBy(() -> future.get(100, java.util.concurrent.TimeUnit.MILLISECONDS))
							.isInstanceOf(java.util.concurrent.TimeoutException.class);
					fixture.session.commit();
					if (closeFirst)
						assertThatThrownBy(() -> future.get(15, java.util.concurrent.TimeUnit.SECONDS))
								.isInstanceOf(java.util.concurrent.ExecutionException.class)
								.hasCauseInstanceOf(BasicException.class);
					else {
						try {
							future.get(15, java.util.concurrent.TimeUnit.SECONDS);
						} catch (java.util.concurrent.ExecutionException exception) {
							// PostgreSQL RR may abort the losing close rather than wait on
							// the updated row. Only that retryable serialization is valid.
							Throwable cause = exception.getCause();
							while (cause.getCause() != null)
								cause = cause.getCause();
							assertThat(cause).isInstanceOf(SQLException.class);
							assertThat(((SQLException) cause).getSQLState()).isEqualTo("40001");
							CashSession.close(contender, terminal, refund.getActiveCash());
						}
					}
					TicketInfo saved = sales.loadTicket(TicketInfo.RECEIPT_REFUND, refund.getTicketId());
					if (closeFirst) {
						assertThat(saved.getId()).isEqualTo(refund.getId());
						assertThatThrownBy(() -> sales.validateCurrentTicket(refund))
								.isInstanceOf(BasicException.class);
					} else if (replace)
						assertThat(saved.getId()).isEqualTo(successor.getId());
					else
						assertThat(saved).isNull();
					assertThat(sales.isCashActive(refund.getActiveCash())).isFalse();
				} finally {
					if (fixture.session.isTransaction())
						fixture.session.rollback();
					executor.shutdownNow();
					executor.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS);
					contender.close();
				}
			}
		}
	}
	private void vanishingRefundQuote(Fixture fixture, DataLogicSales sales, CustomerVisit visit) throws Exception {
		String customer = customer(fixture.session);
		TicketInfo original = sale(sales, customer, 1, 18.98);
		TicketInfo discounted = original.copyTicket();
		discounted.getLine(0).setMultiply(2);
		discounted.getLine(0).setPrice(9.99);
		TicketLineInfo adjustment = new TicketLineInfo("Total discount", "000", 1, -1,
				original.getLine(0).getTaxInfo());
		adjustment.setProperty("discount.scope", "total");
		discounted.addLine(adjustment);
		sales.replaceTicket(discounted, original, "0", null);
		TicketInfo prior = settle(visit, customer, visit.load(customer),
				List.of(new CustomerVisit.Return(discounted.getTicketId(), 0, 1)), 0).refunds().get(0);
		var snapshot = visit.load(customer);
		var remaining = List.of(new CustomerVisit.Return(discounted.getTicketId(), 0, 1));
		assertThat(visit.quoteReturns(snapshot, remaining)).isEqualByComparingTo("9.99");
		Session contender = new Session(fixture.url, fixture.user, fixture.password);
		DataLogicSales other = new DataLogicSales();
		other.init(contender);
		Connection physical = fixture.session.getConnection();
		var replaced = new java.util.concurrent.atomic.AtomicBoolean();
		Connection observed = (Connection) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{Connection.class}, (proxy, method, args) -> {
					Object result = invokeJdbc(physical, method, args);
					if (method.getName().equals("prepareStatement")
							&& ((String) args[0]).startsWith("SELECT L.TICKET, L.LINE")) {
						PreparedStatement statement = (PreparedStatement) result;
						var bound = new java.util.concurrent.atomic.AtomicReference<String>();
						return java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
								new Class<?>[]{PreparedStatement.class}, (ignored, call, values) -> {
									if (call.getName().equals("setString"))
										bound.set((String) values[1]);
									if (call.getName().startsWith("execute") && prior.getId().equals(bound.get())
											&& replaced.compareAndSet(false, true))
										other.replaceTicket(prior.copyTicket(), prior, "0", null);
									return invokeJdbc(statement, call, values);
								});
					}
					return result;
				});
		var connection = Session.class.getDeclaredField("m_c");
		connection.setAccessible(true);
		connection.set(fixture.session, observed);
		try {
			assertThatThrownBy(() -> visit.quoteReturns(snapshot, remaining)).isInstanceOf(BasicException.class);
			assertThat(replaced.get()).isTrue();
			assertThat(visit.quoteReturns(snapshot, remaining)).isEqualByComparingTo("9.99");
		} finally {
			connection.set(fixture.session, physical);
			contender.close();
		}
	}
	private void cardRefundCorrection(Session session, DataLogicSales sales, CustomerVisit visit) throws Exception {
		for (String payout : List.of("cashrefund", "magcardrefund")) {
			String customer = customer(session);
			TicketInfo original = sale(sales, customer, 1, 50);
			settle(visit, customer, visit.load(customer), List.of(), 40);
			var snapshot = visit.load(customer);
			var selected = List.of(new CustomerVisit.Return(original.getTicketId(), 0, 1));
			TicketInfo refund = visit
					.settle(customer, snapshot, selected, visit.quoteReturns(snapshot, selected), BigDecimal.ZERO,
							"cash", payout, new UserInfo("0", "Administrator"), "visit-cash", "0", null)
					.refunds().get(0);
			long receipts = count(session, "RECEIPTS");
			double stockBefore = stock(session);
			assertThatThrownBy(() -> sales.validateCurrentTicket(refund)).isInstanceOf(BasicException.class);
			assertThatThrownBy(() -> sales.deleteTicket(refund, "0")).isInstanceOf(BasicException.class);
			assertThatThrownBy(() -> sales.replaceTicket(refund.copyTicket(), refund, "0", null))
					.isInstanceOf(BasicException.class);
			assertThat(visit.remaining(original)[0]).isZero();
			assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
			assertThat(stock(session)).isEqualTo(stockBefore);
			assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isZero();
		}
	}
	private void ordinaryDebtSaleAfterCollection(Fixture fixture, DataLogicSales sales) throws Exception {
		String customer = customer(fixture.session);
		sale(sales, customer, 1, 50);
		CustomerInfoExt selectedCustomer = sales.loadCustomerExt(customer);
		Session collector = new Session(fixture.url, fixture.user, fixture.password);
		try {
			DataLogicSales other = new DataLogicSales();
			other.init(collector);
			TicketInfo payment = new TicketInfo();
			payment.setTicketType(TicketInfo.RECEIPT_PAYMENT);
			payment.setCustomer(other.loadCustomerExt(customer));
			payment.setUser(new UserInfo("0", "Administrator"));
			payment.setActiveCash("visit-cash");
			payment.getPayments().add(new com.openbravo.pos.payment.PaymentInfoCash(20, 20));
			payment.getPayments().add(new PaymentInfoTicket(-20, "debtpaid"));
			other.saveTicket(payment, "0");
		} finally {
			collector.close();
		}
		TicketInfo later = new TicketInfo();
		later.setCustomer(selectedCustomer);
		later.setUser(new UserInfo("0", "Administrator"));
		later.setActiveCash("visit-cash");
		TaxInfo tax = new TaxInfo("000", "Exempt", "000", new java.util.Date(0), null, null, 0, false, null);
		later.addLine(new TicketLineInfo("gift-voucher-10", "Later debt sale", "000", 1, 10, tax));
		later.getPayments().add(new PaymentInfoTicket(10, "debt"));
		sales.saveTicket(later, "0");
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isEqualByComparingTo("40");
	}
	private void reassignedMovementDoesNotLeak(Fixture fixture, DataLogicSales sales) throws Exception {
		String selected = customer(fixture.session);
		String reassigned = customer(fixture.session);
		TicketInfo original = sale(sales, selected, 1, 50);
		assertThat(new CustomerVisit(fixture.session, sales).load(selected, false).items()).isEmpty();
		TicketInfo successor = original.copyTicket();
		successor.setCustomer(sales.loadCustomerExt(reassigned));
		Session contender = new Session(fixture.url, fixture.user, fixture.password);
		DataLogicSales other = new DataLogicSales();
		other.init(contender);
		Connection physical = fixture.session.getConnection();
		var replaced = new java.util.concurrent.atomic.AtomicBoolean();
		Connection observed = (Connection) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{Connection.class}, (proxy, method, args) -> {
					Object result = invokeJdbc(physical, method, args);
					if (method.getName().equals("prepareStatement")
							&& ((String) args[0]).startsWith("SELECT T.ID, T.TICKETTYPE, T.TICKETID")) {
						PreparedStatement statement = (PreparedStatement) result;
						return java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
								new Class<?>[]{PreparedStatement.class}, (ignored, call, values) -> {
									if (call.getName().startsWith("execute") && replaced.compareAndSet(false, true))
										other.replaceTicket(successor, original, "0", null);
									return invokeJdbc(statement, call, values);
								});
					}
					return result;
				});
		var field = Session.class.getDeclaredField("m_c");
		field.setAccessible(true);
		field.set(fixture.session, observed);
		try {
			assertThatThrownBy(() -> new CustomerVisit(fixture.session, sales).load(selected))
					.isInstanceOf(BasicException.class);
			assertThat(replaced.get()).isTrue();
			assertThat(sales.loadTicket(TicketInfo.RECEIPT_NORMAL, original.getTicketId()).getCustomerId())
					.isEqualTo(reassigned);
		} finally {
			field.set(fixture.session, physical);
			contender.close();
		}
	}
	private void voucherCorrectionRace(Fixture fixture, DataLogicSales sales, CustomerVisit visit) throws Exception {
		for (boolean redemptionFirst : new boolean[]{true, false}) {
			String customer = customer(fixture.session);
			TicketInfo original = sale(sales, customer, 1, 50);
			settle(visit, customer, visit.load(customer), List.of(), 40);
			TicketInfo issued = settle(visit, customer, visit.load(customer),
					List.of(new CustomerVisit.Return(original.getTicketId(), 0, 1)), 0).refunds().get(0);
			TicketInfo replacement = issued.copyTicket();
			sales.replaceTicket(replacement, issued, "0", null);
			TicketInfo refund = sales.loadTicket(TicketInfo.RECEIPT_REFUND, replacement.getTicketId());
			String code = refund.getPayments().stream().filter(payment -> "paperout".equals(payment.getName()))
					.findFirst().orElseThrow().getTransactionID();
			TicketInfo redemption = new TicketInfo();
			redemption.setUser(new UserInfo("0", "Administrator"));
			redemption.setActiveCash("visit-cash");
			redemption.addLine(new TicketLineInfo("Voucher purchase", "000", 1, 5, original.getLine(0).getTaxInfo()));
			redemption.getPayments().add(new PaymentInfoTicket(5, "paperin", code));
			Session contender = new Session(fixture.url, fixture.user, fixture.password);
			contender.getConnection().setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
			DataLogicSales other = new DataLogicSales();
			other.init(contender);
			var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
			fixture.session.begin();
			try {
				if (redemptionFirst)
					sales.saveTicket(redemption, "0");
				else
					sales.deleteTicket(refund, "0");
				var started = new java.util.concurrent.CountDownLatch(1);
				var future = executor.submit(() -> {
					started.countDown();
					if (redemptionFirst)
						other.deleteTicket(refund, "0");
					else
						other.saveTicket(redemption, "0");
					return null;
				});
				assertThat(started.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
				assertThatThrownBy(() -> future.get(150, java.util.concurrent.TimeUnit.MILLISECONDS))
						.isInstanceOf(java.util.concurrent.TimeoutException.class);
				fixture.session.commit();
				assertThatThrownBy(() -> future.get(15, java.util.concurrent.TimeUnit.SECONDS))
						.isInstanceOf(java.util.concurrent.ExecutionException.class)
						.hasCauseInstanceOf(BasicException.class);
				assertThat(sales.loadTicket(TicketInfo.RECEIPT_REFUND, refund.getTicketId()) != null)
						.isEqualTo(redemptionFirst);
				assertThat(sales.loadTicket(TicketInfo.RECEIPT_NORMAL, redemption.getTicketId()) != null)
						.isEqualTo(redemptionFirst);
				assertThat(visit.remaining(original)[0]).isEqualTo(redemptionFirst ? 0 : 1);
			} finally {
				if (fixture.session.isTransaction())
					fixture.session.rollback();
				executor.shutdownNow();
				executor.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS);
				contender.close();
			}
		}
	}

	private void replacementsAreAtomic(Session session, DataLogicSales sales, CustomerVisit visit) throws Exception {
		String customer = customer(session);
		TicketInfo original = sale(sales, customer, 1, 50);
		TicketInfo first = cashRefund(sales, original, 0.5);
		first.getPayments().clear();
		first.getPayments().add(new PaymentInfoTicket(-25, "debt"));
		sales.saveTicket(first, "0");
		TicketInfo second = cashRefund(sales, original, 0.5);
		second.getPayments().clear();
		second.getPayments().add(new PaymentInfoTicket(-25, "debt"));
		sales.saveTicket(second, "0");
		double stockBefore = stock(session);
		long receipts = count(session, "RECEIPTS");
		TicketInfo edited = first.copyTicket();
		sales.validateLinkedReturn(edited, first.getId());
		assertThatThrownBy(() -> sales.validateLinkedReturn(edited, null)).isInstanceOf(BasicException.class);
		sales.replaceTicket(edited, first, "0", null);
		assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
		assertThat(stock(session)).isCloseTo(stockBefore, within(0.00000001));
		assertThat(visit.remaining(original)[0]).isZero();
		TicketInfo tooMany = edited.copyTicket();
		tooMany.getLine(0).setMultiply(-1);
		tooMany.getPayments().clear();
		tooMany.getPayments().add(new PaymentInfoTicket(-50, "cashrefund"));
		assertThatThrownBy(() -> sales.replaceTicket(tooMany, edited, "0", null)).isInstanceOf(BasicException.class);
		assertThat(sales.loadTicket(TicketInfo.RECEIPT_REFUND, edited.getTicketId()).getId()).isEqualTo(edited.getId());
		assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
		assertThat(stock(session)).isEqualTo(stockBefore);
		assertThatThrownBy(() -> sales.replaceTicket(original.copyTicket(), original, "0", null))
				.isInstanceOf(BasicException.class);
		assertThatThrownBy(() -> sales.deleteTicket(original, "0")).isInstanceOf(BasicException.class);
		assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
		assertThat(stock(session)).isEqualTo(stockBefore);
		assertThat(sales.loadTicket(TicketInfo.RECEIPT_NORMAL, original.getTicketId()).getId())
				.isEqualTo(original.getId());
		String accountCustomer = customer(session);
		TicketInfo accountSale = sale(sales, accountCustomer, 1, 50);
		TicketInfo accountReturn = settle(visit, accountCustomer, visit.load(accountCustomer),
				List.of(new CustomerVisit.Return(accountSale.getTicketId(), 0, 0.5)), 0).refunds().get(0);
		sales.replaceTicket(accountReturn.copyTicket(), accountReturn, "0", null);
		assertThat(CustomerAccount.money(sales.loadCustomerExt(accountCustomer).getCurdebt()))
				.isEqualByComparingTo("25");
		assertThat(CustomerAccount.load(session, sales.loadCustomerExt(accountCustomer)).matches()).isTrue();
		assertThat(visit.remaining(accountSale)[0]).isEqualTo(0.5);
		String editableCustomer = customer(session);
		TicketInfo editable = sale(sales, editableCustomer, 1, 50);
		var stale = visit.load(editableCustomer);
		TicketInfo successor = editable.copyTicket();
		successor.setLine(0, new TicketLineInfo("Visit article 0", "000", 1, 50, editable.getLine(0).getTaxInfo()));
		sales.replaceTicket(successor, editable, "0", null);
		assertThatThrownBy(() -> settle(visit, editableCustomer, stale,
				List.of(new CustomerVisit.Return(editable.getTicketId(), 0, 1)), 0)).isInstanceOf(BasicException.class);
		long beforeDelete = count(session, "RECEIPTS");
		sales.deleteTicket(successor, "0");
		assertThat(count(session, "RECEIPTS")).isEqualTo(beforeDelete - 1);
		assertThat(CustomerAccount.money(sales.loadCustomerExt(editableCustomer).getCurdebt())).isZero();
	}

	private void concurrentCollectionReplacement(Fixture fixture, DataLogicSales sales, CustomerVisit visit)
			throws Exception {
		String customer = customer(fixture.session);
		TicketInfo original = sale(sales, customer, 1, 50);
		TicketInfo refund = settle(visit, customer, visit.load(customer),
				List.of(new CustomerVisit.Return(original.getTicketId(), 0, 0.5)), 0).refunds().get(0);
		sale(sales, customer, 1, 50);
		TicketInfo collection = new TicketInfo();
		collection.setTicketType(TicketInfo.RECEIPT_PAYMENT);
		collection.setCustomer(sales.loadCustomerExt(customer));
		collection.setUser(new UserInfo("0", "Administrator"));
		collection.setActiveCash("visit-cash");
		collection.getPayments().add(new com.openbravo.pos.payment.PaymentInfoCash(20, 20));
		collection.getPayments().add(new PaymentInfoTicket(-20, "debtpaid"));
		Session contender = new Session(fixture.url, fixture.user, fixture.password);
		contender.getConnection().setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
		DataLogicSales other = new DataLogicSales();
		other.init(contender);
		var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		fixture.session.begin();
		try {
			sales.saveTicket(collection, "0");
			var started = new java.util.concurrent.CountDownLatch(1);
			var future = executor.submit(() -> {
				started.countDown();
				return other.replaceTicket(refund.copyTicket(), refund, "0", null);
			});
			assertThat(started.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			assertThatThrownBy(() -> future.get(300, java.util.concurrent.TimeUnit.MILLISECONDS))
					.isInstanceOf(java.util.concurrent.TimeoutException.class);
			fixture.session.commit();
			try {
				future.get(15, java.util.concurrent.TimeUnit.SECONDS);
			} catch (java.util.concurrent.ExecutionException exception) {
				// PostgreSQL may abort an RR transaction whose locked row changed.
				assertThat(exception.getCause()).isInstanceOf(BasicException.class);
			}
			assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isEqualByComparingTo("55");
			assertThat(CustomerAccount.load(fixture.session, sales.loadCustomerExt(customer)).matches()).isTrue();
		} finally {
			if (fixture.session.isTransaction())
				fixture.session.rollback();
			executor.shutdownNow();
			executor.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS);
			contender.close();
		}
	}
	private void concurrentExchangeLocks(Fixture fixture, DataLogicSales sales) throws Exception {
		for (boolean deleting : new boolean[]{false, true}) {
			String customer = customer(fixture.session);
			TicketInfo first = new TicketInfo();
			TicketInfo second = new TicketInfo();
			TicketInfo original = first.getId().compareTo(second.getId()) > 0 ? first : second;
			TicketInfo exchange = original == first ? second : first;
			original.setCustomer(sales.loadCustomerExt(customer));
			original.setUser(new UserInfo("0", "Administrator"));
			original.setActiveCash("visit-cash");
			TaxInfo tax = new TaxInfo("000", "Exempt", "000", new java.util.Date(0), null, null, 0, false, null);
			original.addLine(new TicketLineInfo("gift-voucher-10", "Original", "000", 1, 50, tax));
			original.getPayments().add(new PaymentInfoTicket(50, "debt"));
			sales.saveTicket(original, "0");
			exchange.setOriginalTicket(original.getId());
			exchange.setCustomer(sales.loadCustomerExt(customer));
			exchange.setUser(original.getUser());
			exchange.setActiveCash("visit-cash");
			TicketLineInfo returned = original.getLine(0).copyTicketLine();
			returned.setMultiply(-0.5);
			returned.setProperty("refund.originalLine", "0");
			exchange.addLine(returned);
			exchange.addLine(original.getLine(0).copyTicketLine());
			exchange.getPayments().add(new PaymentInfoTicket(25, "debt"));
			sales.saveTicket(exchange, "0");
			Session contender = new Session(fixture.url, fixture.user, fixture.password);
			Connection physical = contender.getConnection();
			var attempted = new java.util.concurrent.CountDownLatch(1);
			var firstLock = new java.util.concurrent.atomic.AtomicReference<String>();
			List<String> lockExecutions = Collections.synchronizedList(new ArrayList<>());
			Connection observed = (Connection) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{Connection.class}, (proxy, method, args) -> {
						Object result = invokeJdbc(physical, method, args);
						if (method.getName().equals("prepareStatement")
								&& (((String) args[0]).startsWith("UPDATE TICKETS SET TICKETID = TICKETID")
										|| ((String) args[0]).startsWith("UPDATE CUSTOMERS SET ID = ID")
										|| ((String) args[0]).startsWith(
												"SELECT ID FROM TICKETS WHERE CUSTOMER = ? ORDER BY ID FOR UPDATE"))) {
							PreparedStatement statement = (PreparedStatement) result;
							String kind = ((String) args[0]).startsWith("SELECT")
									? "account:"
									: ((String) args[0]).contains("UPDATE TICKETS") ? "ticket:" : "customer:";
							var bound = new java.util.concurrent.atomic.AtomicReference<String>();
							return java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
									new Class<?>[]{PreparedStatement.class}, (ignored, call, values) -> {
										if (call.getName().equals("setString"))
											bound.set((String) values[1]);
										if (call.getName().startsWith("execute")) {
											lockExecutions.add(kind + bound.get());
											if (firstLock.compareAndSet(null, bound.get()))
												attempted.countDown();
										}
										return invokeJdbc(statement, call, values);
									});
						}
						return result;
					});
			var connection = Session.class.getDeclaredField("m_c");
			connection.setAccessible(true);
			connection.set(contender, observed);
			DataLogicSales other = new DataLogicSales();
			other.init(contender);
			var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
			fixture.session.begin();
			try {
				// Pause a settlement after its first selected UUID, E < A.
				sales.lockTickets(List.of(exchange.getId()));
				var future = executor.submit(() -> {
					if (deleting) {
						other.deleteTicket(exchange, "0");
						return null;
					}
					return other.replaceTicket(exchange.copyTicket(), exchange, "0", null);
				});
				assertThat(attempted.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
				// The contender must wait for E, rather than holding A and forming ABBA.
				assertThat(firstLock.get())
						.isEqualTo(fixture.url.startsWith("jdbc:derby:") ? exchange.getId() : customer);
				assertThatThrownBy(() -> future.get(100, java.util.concurrent.TimeUnit.MILLISECONDS))
						.isInstanceOf(java.util.concurrent.TimeoutException.class);
				sales.lockTickets(List.of(original.getId()));
				fixture.session.commit();
				future.get(15, java.util.concurrent.TimeUnit.SECONDS);
				if (fixture.url.startsWith("jdbc:derby:"))
					assertThat(lockExecutions.stream().distinct().toList()).startsWith("ticket:" + exchange.getId(),
							"ticket:" + original.getId(), "customer:" + customer);
				else
					assertThat(lockExecutions.stream().distinct().toList()).startsWith("account:" + customer,
							"ticket:" + exchange.getId(), "ticket:" + original.getId(), "customer:" + customer);
				assertThat(CustomerAccount.load(fixture.session, sales.loadCustomerExt(customer)).matches()).isTrue();
			} finally {
				if (fixture.session.isTransaction())
					fixture.session.rollback();
				executor.shutdownNow();
				executor.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS);
				contender.close();
			}
		}
	}
	private static Object invokeJdbc(Object target, java.lang.reflect.Method method, Object[] args) throws Throwable {
		try {
			return method.invoke(target, args);
		} catch (java.lang.reflect.InvocationTargetException exception) {
			throw exception.getCause();
		}
	}
	private void customerLockSurvivesCursorClose(Fixture fixture, DataLogicSales sales) throws Exception {
		String customer = customer(fixture.session);
		sale(sales, customer, 1, 50);
		TicketInfo collection = new TicketInfo();
		collection.setTicketType(TicketInfo.RECEIPT_PAYMENT);
		collection.setCustomer(sales.loadCustomerExt(customer));
		collection.setUser(new UserInfo("0", "Administrator"));
		collection.setActiveCash("visit-cash");
		collection.getPayments().add(new com.openbravo.pos.payment.PaymentInfoCash(20, 20));
		collection.getPayments().add(new PaymentInfoTicket(-20, "debtpaid"));
		Session contender = new Session(fixture.url, fixture.user, fixture.password);
		contender.getConnection().setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
		DataLogicSales other = new DataLogicSales();
		other.init(contender);
		var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
		fixture.session.begin();
		try {
			var lock = DataLogicSales.class.getDeclaredMethod("lockCustomer", String.class);
			lock.setAccessible(true);
			lock.invoke(sales, customer);
			var started = new java.util.concurrent.CountDownLatch(1);
			var future = executor.submit(() -> {
				started.countDown();
				other.saveTicket(collection, "0");
				return null;
			});
			assertThat(started.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			assertThatThrownBy(() -> future.get(300, java.util.concurrent.TimeUnit.MILLISECONDS))
					.isInstanceOf(java.util.concurrent.TimeoutException.class);
			fixture.session.commit();
			future.get(15, java.util.concurrent.TimeUnit.SECONDS);
			assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isEqualByComparingTo("30");
		} finally {
			if (fixture.session.isTransaction())
				fixture.session.rollback();
			executor.shutdownNow();
			executor.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS);
			contender.close();
		}
	}

	private static TicketInfo cashRefund(DataLogicSales sales, TicketInfo original, double units)
			throws BasicException {
		TicketInfo refund = new TicketInfo();
		refund.setTicketType(TicketInfo.RECEIPT_REFUND);
		refund.setOriginalTicket(original.getId());
		refund.setCustomer(sales.loadCustomerExt(original.getCustomerId()));
		refund.setUser(new UserInfo("0", "Administrator"));
		refund.setActiveCash("visit-cash");
		TicketLineInfo line = original.getLine(0).copyTicketLine();
		line.setMultiply(-units);
		line.setProperty("refund.originalLine", "0");
		refund.addLine(line);
		refund.getPayments().add(new PaymentInfoTicket(refund.getTotal(), "cashrefund"));
		return refund;
	}
	private void failedCommitBoundary(Fixture fixture) throws Exception {
		Session session = fixture.session;
		Connection physical = session.getConnection();
		try (var sql = physical.createStatement()) {
			sql.executeUpdate("CREATE TABLE RECOVERY_BOUNDARY (ID INTEGER PRIMARY KEY)");
		}
		var failCommit = new java.util.concurrent.atomic.AtomicBoolean(true);
		var failRollback = new java.util.concurrent.atomic.AtomicBoolean(false);
		Connection proxy = (Connection) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{Connection.class}, (instance, method, args) -> {
					if (method.getName().equals("commit") && failCommit.getAndSet(false))
						throw new SQLException("Injected failure before JDBC commit");
					if (method.getName().equals("rollback") && failRollback.get())
						throw new SQLException("Injected rollback failure");
					try {
						return method.invoke(physical, args);
					} catch (java.lang.reflect.InvocationTargetException exception) {
						throw exception.getCause();
					}
				});
		var field = Session.class.getDeclaredField("m_c");
		field.setAccessible(true);
		field.set(session, proxy);
		assertThatThrownBy(() -> recoveryInsert(session, 1)).isInstanceOf(BasicException.class);
		assertThat(session.isTransaction()).isFalse();
		assertThat(session.getConnection().getAutoCommit()).isFalse();
		com.openbravo.pos.payment.CardPaymentRecovery.cleanFailedSession(session);
		assertThat(session.getConnection().getAutoCommit()).isTrue();
		recoveryInsert(session, 2);
		failCommit.set(true);
		failRollback.set(true);
		assertThatThrownBy(() -> recoveryInsert(session, 3)).isInstanceOf(BasicException.class);
		com.openbravo.pos.payment.CardPaymentRecovery.cleanFailedSession(session);
		assertThat(session.getConnection()).isNotSameAs(proxy);
		recoveryInsert(session, 4);
		try (var sql = session.getConnection().createStatement();
				var rows = sql.executeQuery("SELECT ID FROM RECOVERY_BOUNDARY ORDER BY ID")) {
			List<Integer> ids = new ArrayList<>();
			while (rows.next())
				ids.add(rows.getInt(1));
			assertThat(ids).containsExactly(2, 4);
		}
	}
	private static void recoveryInsert(Session session, int id) throws BasicException {
		new com.openbravo.data.loader.Transaction<Void>(session) {
			@Override
			protected Void transact() throws BasicException {
				try (var sql = session.getConnection().createStatement()) {
					sql.executeUpdate("INSERT INTO RECOVERY_BOUNDARY VALUES (" + id + ")");
				} catch (SQLException exception) {
					throw new BasicException(exception);
				}
				return null;
			}
		}.execute();
	}
	private void quotedAmountMustMatch(Session session, DataLogicSales sales, CustomerVisit visit) throws Exception {
		String customer = customer(session);
		TicketInfo original = sale(sales, customer, 1, 50);
		String child = UUID.randomUUID().toString();
		String bool = session.getConnection().getMetaData().getDatabaseProductName().contains("Derby") ? "0" : "FALSE";
		try (var sql = session.getConnection().createStatement()) {
			sql.executeUpdate("INSERT INTO TAXES (ID, NAME, CATEGORY, PARENTID, RATE, RATECASCADE, RATEORDER) VALUES ('"
					+ child + "', 'Quote test " + child + "', '000', '000', 0, " + bool + ", 0)");
			try {
				var snapshot = visit.load(customer);
				var selected = List.of(new CustomerVisit.Return(original.getTicketId(), 0, 1));
				BigDecimal approved = visit.quoteReturns(snapshot, selected);
				assertThat(approved).isEqualByComparingTo("50");
				long receipts = count(session, "RECEIPTS");
				long vouchers = count(session, "GIFTVOUCHERS");
				double stockBefore = stock(session);
				sql.executeUpdate("UPDATE TAXES SET RATE = 0.1 WHERE ID = '" + child + "'");
				assertThat(visit.load(customer)).isEqualTo(snapshot);
				assertThat(visit.quoteReturns(snapshot, selected)).isEqualByComparingTo("55");
				assertThatThrownBy(() -> visit.settle(customer, snapshot, selected, approved, BigDecimal.ZERO, "cash",
						"paperout", new UserInfo("0", "Administrator"), "visit-cash", "0", null))
						.isInstanceOf(BasicException.class);
				assertThat(count(session, "RECEIPTS")).isEqualTo(receipts);
				assertThat(count(session, "GIFTVOUCHERS")).isEqualTo(vouchers);
				assertThat(stock(session)).isEqualTo(stockBefore);
			} finally {
				sql.executeUpdate("DELETE FROM TAXES WHERE ID = '" + child + "'");
			}
		}
	}
	private void collectionDoesNotDependOnItems(Session session, DataLogicSales sales, CustomerVisit visit)
			throws Exception {
		String customer = customer(session);
		TicketInfo original = sale(sales, customer, 1, 50);
		var snapshot = visit.load(customer);
		TicketInfo successor = original.copyTicket();
		successor.setLine(0, new TicketLineInfo("Visit article 0", "000", 1, 50, original.getLine(0).getTaxInfo()));
		sales.replaceTicket(successor, original, "0", null);
		assertThat(visit.load(customer)).isNotEqualTo(snapshot);
		var result = visit.settle(customer, snapshot, List.of(), BigDecimal.ZERO, new BigDecimal("20.00"), "magcard",
				"paperout", new UserInfo("0", "Administrator"), "visit-cash", "0", null);
		assertThat(result.collection()).isNotNull();
		assertThat(CustomerAccount.money(sales.loadCustomerExt(customer).getCurdebt())).isEqualByComparingTo("30");
	}

	private void concurrentReturns(Fixture fixture, DataLogicSales sales, CustomerVisit visit) throws Exception {
		for (boolean settlement : new boolean[]{false, true}) {
			String customer = customer(fixture.session);
			TicketInfo original = sale(sales, customer, 1, 50);
			var expected = visit.load(customer);
			var selected = List.of(new CustomerVisit.Return(original.getTicketId(), 0, 1));
			BigDecimal approved = visit.quoteReturns(expected, selected);
			TicketInfo first = cashRefund(sales, original, 1);
			TicketInfo second = cashRefund(sales, original, 1);
			long receipts = count(fixture.session, "RECEIPTS");
			double stockBefore = stock(fixture.session);
			Session contender = new Session(fixture.url, fixture.user, fixture.password);
			contender.getConnection().setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
			DataLogicSales other = new DataLogicSales();
			other.init(contender);
			var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
			fixture.session.begin();
			try {
				sales.saveTicket(first, "0");
				var started = new java.util.concurrent.CountDownLatch(1);
				var future = executor.submit(() -> {
					started.countDown();
					if (settlement) {
						new CustomerVisit(contender, other).settle(customer, expected, selected, approved,
								BigDecimal.ZERO, "cash", "paperout", new UserInfo("0", "Administrator"), "visit-cash",
								"0", null);
					} else {
						other.saveTicket(second, "0");
					}
					return null;
				});
				assertThat(started.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
				assertThatThrownBy(() -> future.get(300, java.util.concurrent.TimeUnit.MILLISECONDS))
						.isInstanceOf(java.util.concurrent.TimeoutException.class);
				fixture.session.commit();
				assertThatThrownBy(() -> future.get(15, java.util.concurrent.TimeUnit.SECONDS))
						.isInstanceOf(java.util.concurrent.ExecutionException.class)
						.hasCauseInstanceOf(BasicException.class);
				assertThat(count(fixture.session, "RECEIPTS")).isEqualTo(receipts + 1);
				assertThat(stock(fixture.session)).isCloseTo(stockBefore + 1, within(0.00000001));
				assertThat(visit.remaining(original)[0]).isZero();
			} finally {
				if (fixture.session.isTransaction())
					fixture.session.rollback();
				executor.shutdownNow();
				executor.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS);
				contender.close();
			}
		}
	}

	static String customer(Session session) throws Exception {
		String id = UUID.randomUUID().toString();
		try (var sql = session.getConnection().prepareStatement(
				"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, MAXDEBT, CURDEBT) VALUES (?, ?, 'Visit test', 1000, 0)")) {
			sql.setString(1, id);
			sql.setString(2, id);
			sql.executeUpdate();
		}
		return id;
	}
	static TicketInfo sale(DataLogicSales sales, String customer, int units, double price) throws BasicException {
		TicketInfo sale = new TicketInfo();
		sale.setCustomer(sales.loadCustomerExt(customer));
		sale.setUser(new UserInfo("0", "Administrator"));
		sale.setActiveCash("visit-cash");
		TaxInfo tax = new TaxInfo("000", "Tax Exempt", "000", new java.util.Date(0), null, null, 0, false, null);
		for (int i = 0; i < units; i++)
			sale.addLine(new TicketLineInfo("gift-voucher-10", "Visit article " + i, "000", 1, price, tax));
		sale.getPayments().add(new PaymentInfoTicket(units * price, "debt"));
		sales.saveTicket(sale, "0");
		return sale;
	}
	private static long count(Session session, String table) throws Exception {
		try (var sql = session.getConnection().createStatement();
				var row = sql.executeQuery("SELECT COUNT(*) FROM " + table)) {
			row.next();
			return row.getLong(1);
		}
	}
	private static double stock(Session session) throws Exception {
		try (var sql = session.getConnection().createStatement();
				var row = sql.executeQuery("SELECT SUM(UNITS) FROM STOCKDIARY WHERE PRODUCT = 'gift-voucher-10'")) {
			row.next();
			return row.getDouble(1);
		}
	}
	private static final class Fixture implements AutoCloseable {
		final String url;
		final Session session;
		final String legacyCustomer;
		final String schema = "visit_" + UUID.randomUUID().toString().replace("-", "");
		final String server;
		final String user;
		final String password;
		Fixture(String server, String user, String password, boolean upgrade) throws Exception {
			this.server = server;
			this.user = user;
			this.password = password;
			if (server == null) {
				url = "jdbc:derby:memory:" + schema + ";create=true";
			} else {
				try (var connection = DriverManager.getConnection(server, user, password);
						var sql = connection.createStatement()) {
					sql.executeUpdate(
							server.startsWith("jdbc:mysql:") ? "CREATE DATABASE " + schema : "CREATE SCHEMA " + schema);
				}
				// Legacy migrations inspect metadata with a null catalog. Restrict it
				// to this disposable database, even after other CI tests created pos.
				url = server.startsWith("jdbc:mysql:")
						? server.substring(0, server.lastIndexOf('/') + 1) + schema + "?nullDatabaseMeansCurrent=true"
								+ (server.contains("?") ? "&" + server.substring(server.indexOf('?') + 1) : "")
						: server + "?currentSchema=" + schema;
			}
			if (upgrade) {
				migrateTo("63");
			} else {
				DatabaseMigrator.migrate(url, user, password);
			}
			session = new Session(url, user, password);
			legacyCustomer = customer(session);
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CLOSEDCASH VALUES ('visit-cash', 'visit-host', 1, CURRENT_TIMESTAMP, NULL)");
				sql.executeUpdate(
						"INSERT INTO RECEIPTS (ID, MONEY, DATENEW) VALUES ('legacy-refund', 'visit-cash', CURRENT_TIMESTAMP)");
				sql.executeUpdate(
						"INSERT INTO TICKETS (ID, TICKETTYPE, TICKETID, PERSON, CUSTOMER) VALUES ('legacy-refund', 1, 99999, '0', '"
								+ legacyCustomer + "')");
			}
			String migratedCustomer = null;
			if (upgrade) {
				migrateTo("68");
				migratedCustomer = seedLegacyAllocations();
			}
			DatabaseMigrator.migrate(url, user, password);
			if (migratedCustomer != null) {
				var sales = new DataLogicSales();
				sales.init(session);
				var account = CustomerAccount.load(session, sales.loadCustomerExt(migratedCustomer));
				assertThat(account.matches()).isTrue();
				assertThat(account.storedBalance()).isEqualByComparingTo("50");
				assertThat(account.movements().stream().filter(m -> m.pending() != null)
						.map(m -> m.pending().doubleValue())).containsExactly(50.0, 0.0);
				DatabaseMigrator.migrate(url, user, password);
				assertThat(CustomerAccount.load(session, sales.loadCustomerExt(migratedCustomer))).isEqualTo(account);
			}
		}
		private void migrateTo(String version) throws Exception {
			var method = DatabaseMigrator.class.getDeclaredMethod("placeholdersFor", String.class);
			method.setAccessible(true);
			@SuppressWarnings("unchecked")
			Map<String, String> placeholders = (Map<String, String>) method.invoke(null, url);
			placeholders.put("app_id", AppLocal.APP_ID);
			placeholders.put("app_name", AppLocal.APP_NAME);
			placeholders.put("app_version", AppLocal.APP_VERSION);
			var configuration = Flyway.configure();
			if (server == null)
				configuration
						.dataSource(new org.flywaydb.core.internal.jdbc.DriverDataSource(getClass().getClassLoader(),
								"org.apache.derby.iapi.jdbc.AutoloadedDriver", url, user, password));
			else
				configuration.dataSource(url, user, password);
			configuration.locations("classpath:db/migration").placeholders(placeholders).target(version).load()
					.migrate();
		}
		private String seedLegacyAllocations() throws Exception {
			String customer = customer(session);
			String[] ids = {"alloc-old", "alloc-new", "alloc-payment", "alloc-return"};
			int[] types = {0, 0, 2, 1};
			double[] amounts = {40, 60, -45, -5};
			for (int index = 0; index < ids.length; index++) {
				try (var sql = session.getConnection()
						.prepareStatement("INSERT INTO RECEIPTS (ID, MONEY, DATENEW) VALUES (?, 'visit-cash', ?)")) {
					sql.setString(1, ids[index]);
					sql.setTimestamp(2, new Timestamp(1000000L + index * 1000L));
					sql.executeUpdate();
				}
				try (var sql = session.getConnection().prepareStatement(
						"INSERT INTO TICKETS (ID, TICKETTYPE, TICKETID, PERSON, CUSTOMER, ORIGINALTICKET) VALUES (?, ?, ?, '0', ?, ?)")) {
					sql.setString(1, ids[index]);
					sql.setInt(2, types[index]);
					sql.setInt(3, 90000 + index);
					sql.setString(4, customer);
					sql.setString(5, index == 3 ? ids[1] : null);
					sql.executeUpdate();
				}
				try (var sql = session.getConnection()
						.prepareStatement("INSERT INTO PAYMENTS (ID, RECEIPT, PAYMENT, TOTAL) VALUES (?, ?, ?, ?)")) {
					sql.setString(1, ids[index]);
					sql.setString(2, ids[index]);
					sql.setString(3, index == 2 ? "debtpaid" : "debt");
					sql.setDouble(4, amounts[index]);
					sql.executeUpdate();
				}
			}
			try (var sql = session.getConnection().prepareStatement("UPDATE CUSTOMERS SET CURDEBT = 50 WHERE ID = ?")) {
				sql.setString(1, customer);
				sql.executeUpdate();
			}
			return customer;
		}
		@Override
		public void close() throws Exception {
			session.close();
			if (server != null)
				try (var connection = DriverManager.getConnection(server, user, password);
						var sql = connection.createStatement()) {
					sql.executeUpdate(server.startsWith("jdbc:mysql:")
							? "DROP DATABASE " + schema
							: "DROP SCHEMA " + schema + " CASCADE");
				}
		}
	}
}
