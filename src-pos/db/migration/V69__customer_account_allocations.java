package db.migration;

import java.math.BigDecimal;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Freeze the legacy linked-return/oldest-first convention, without changing
 * receipts or CURDEBT.
 */
public class V69__customer_account_allocations extends BaseJavaMigration {
	private record Credit(String id, String original, BigDecimal amount) {
	}
	@Override
	public void migrate(Context context) throws Exception {
		Connection connection = context.getConnection();
		// MySQL DDL commits implicitly: permit a Flyway repair/retry after
		// interruption.
		if (!SchemaObjects.tableExists(connection, "CUSTOMERACCOUNTALLOCATIONS")) {
			try (var sql = connection.createStatement()) {
				sql.executeUpdate(
						"CREATE TABLE CUSTOMERACCOUNTALLOCATIONS (RECEIPT VARCHAR(255) NOT NULL, SALE VARCHAR(255) NOT NULL, AMOUNT DOUBLE PRECISION NOT NULL, PRIMARY KEY (RECEIPT, SALE), CONSTRAINT ACCOUNTALLOC_RECEIPT_FK FOREIGN KEY (RECEIPT) REFERENCES TICKETS (ID), CONSTRAINT ACCOUNTALLOC_SALE_FK FOREIGN KEY (SALE) REFERENCES TICKETS (ID), CONSTRAINT ACCOUNTALLOC_POSITIVE CHECK (AMOUNT > 0))");
			}
		}
		if (!SchemaObjects.indexExists(connection, "CUSTOMERACCOUNTALLOCATIONS", "ACCOUNTALLOC_SALE"))
			try (var sql = connection.createStatement()) {
				sql.executeUpdate("CREATE INDEX ACCOUNTALLOC_SALE ON CUSTOMERACCOUNTALLOCATIONS (SALE)");
			}
		// No application writes occur while Flyway upgrades. Rebuild only this new
		// derived table if a nontransactional database interrupted the backfill.
		try (var sql = connection.createStatement()) {
			sql.executeUpdate("DELETE FROM CUSTOMERACCOUNTALLOCATIONS");
		}
		// Isolated stock-module schemas have tickets but no customer accounts.
		if (!SchemaObjects.tableExists(connection, "CUSTOMERS"))
			return;
		List<String> customers = new ArrayList<>();
		try (var sql = connection.createStatement(); var rows = sql.executeQuery("SELECT ID FROM CUSTOMERS")) {
			while (rows.next())
				customers.add(rows.getString(1));
		}
		for (String customer : customers)
			backfill(connection, customer);
	}
	private void backfill(Connection connection, String customer) throws Exception {
		Map<String, BigDecimal> remaining = new LinkedHashMap<>();
		List<Credit> credits = new ArrayList<>();
		try (var sql = connection.prepareStatement(
				"SELECT T.ID, T.TICKETTYPE, T.ORIGINALTICKET, P.PAYMENT, SUM(P.TOTAL) FROM TICKETS T JOIN RECEIPTS R ON R.ID = T.ID JOIN PAYMENTS P ON P.RECEIPT = T.ID WHERE T.CUSTOMER = ? AND P.PAYMENT IN ('debt', 'debtpaid') GROUP BY T.ID, T.TICKETTYPE, T.TICKETID, T.ORIGINALTICKET, R.DATENEW, P.PAYMENT ORDER BY R.DATENEW, T.TICKETTYPE, T.TICKETID, T.ID, P.PAYMENT")) {
			sql.setString(1, customer);
			try (var rows = sql.executeQuery()) {
				while (rows.next()) {
					BigDecimal amount = BigDecimal.valueOf(rows.getDouble(5));
					if (amount.signum() > 0 && rows.getInt(2) == 0 && "debt".equals(rows.getString(4)))
						remaining.merge(rows.getString(1), amount, BigDecimal::add);
					else if (amount.signum() < 0)
						credits.add(new Credit(rows.getString(1), rows.getString(3), amount.negate()));
				}
			}
		}
		Map<String, Map<String, BigDecimal>> allocations = new LinkedHashMap<>();
		List<Credit> unallocated = new ArrayList<>();
		// Match the old ledger: reserve linked returns against their own sale first.
		for (Credit credit : credits) {
			BigDecimal used = allocate(allocations, remaining, credit.id(), credit.original(), credit.amount());
			unallocated.add(new Credit(credit.id(), null, credit.amount().subtract(used)));
		}
		for (Credit credit : unallocated) {
			BigDecimal available = credit.amount();
			for (String sale : remaining.keySet())
				available = available.subtract(allocate(allocations, remaining, credit.id(), sale, available));
		}
		try (var sql = connection
				.prepareStatement("INSERT INTO CUSTOMERACCOUNTALLOCATIONS (RECEIPT, SALE, AMOUNT) VALUES (?, ?, ?)")) {
			for (var receipt : allocations.entrySet())
				for (var sale : receipt.getValue().entrySet()) {
					sql.setString(1, receipt.getKey());
					sql.setString(2, sale.getKey());
					sql.setDouble(3, sale.getValue().doubleValue());
					sql.executeUpdate();
				}
		}
	}
	private BigDecimal allocate(Map<String, Map<String, BigDecimal>> allocations, Map<String, BigDecimal> remaining,
			String receipt, String sale, BigDecimal amount) {
		BigDecimal used = amount.min(remaining.getOrDefault(sale, BigDecimal.ZERO));
		if (used.signum() > 0) {
			allocations.computeIfAbsent(receipt, ignored -> new LinkedHashMap<>()).merge(sale, used, BigDecimal::add);
			remaining.put(sale, remaining.get(sale).subtract(used));
		}
		return used;
	}
}
