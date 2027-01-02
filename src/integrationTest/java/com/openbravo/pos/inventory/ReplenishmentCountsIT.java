package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.loader.Session;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReplenishmentCountsIT {
	private static final List<String> FILTERS = List.of("ALL", "OPEN", "PENDING", "ORDERED", "RECEIVED", "DELIVERED",
			"AWAITING_PICKUP", "AWAITING_NOTIFICATION", "HISTORY");
	private static final Timestamp CUTOFF = Timestamp.valueOf("2026-12-01 00:00:00");

	@Test
	void derby() throws Exception {
		String url = "jdbc:derby:memory:counts" + UUID.randomUUID();
		try {
			verify(url + ";create=true", null, null);
		} finally {
			SQLException dropped = assertThrows(SQLException.class,
					() -> DriverManager.getConnection(url + ";drop=true"));
			assertEquals("08006", dropped.getSQLState());
		}
	}

	@Test
	void mysql() throws Exception {
		verify(System.getProperty("pos.mysql.url"), System.getProperty("pos.mysql.user"),
				System.getProperty("pos.mysql.password"));
	}

	@Test
	void postgres() throws Exception {
		verify(System.getProperty("pos.postgres.url"), System.getProperty("pos.postgres.user"),
				System.getProperty("pos.postgres.password"));
	}

	private void verify(String url, String user, String password) throws Exception {
		RecordingSession session = new RecordingSession(url, user, password);
		Connection connection = session.getConnection();
		boolean mysql = url.startsWith("jdbc:mysql:");
		String original = mysql ? connection.getCatalog() : connection.getSchema();
		String schema = "counts" + UUID.randomUUID().toString().replace("-", "");
		if (url.startsWith("jdbc:derby:"))
			schema = schema.toUpperCase(java.util.Locale.ROOT);
		try {
			try (Statement sql = connection.createStatement()) {
				sql.executeUpdate("CREATE SCHEMA " + schema);
			}
			if (mysql)
				connection.setCatalog(schema);
			else
				connection.setSchema(schema);
			createFixture(connection);
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			verifyParity(data);
			verifyQueryShapeAndVolume(data, session);
		} finally {
			try {
				try (Statement sql = connection.createStatement()) {
					for (String table : List.of("REPLENISHMENT_ENTRIES", "PRODUCTS", "CUSTOMERS", "PEOPLE"))
						sql.executeUpdate("DROP TABLE " + table);
				}
				if (mysql)
					connection.setCatalog(original);
				else
					connection.setSchema(original);
				try (Statement sql = connection.createStatement()) {
					sql.executeUpdate("DROP SCHEMA " + schema + (mysql ? "" : " RESTRICT"));
				}
			} finally {
				session.close();
			}
		}
	}

	private void createFixture(Connection connection) throws Exception {
		try (Statement sql = connection.createStatement()) {
			sql.executeUpdate("CREATE TABLE PEOPLE (ID VARCHAR(40) PRIMARY KEY, NAME VARCHAR(80))");
			sql.executeUpdate("CREATE TABLE CUSTOMERS (ID VARCHAR(40) PRIMARY KEY, PHONE VARCHAR(40))");
			sql.executeUpdate(
					"CREATE TABLE PRODUCTS (ID VARCHAR(40) PRIMARY KEY, BRAND VARCHAR(80), FAMILY VARCHAR(80))");
			sql.executeUpdate("CREATE TABLE REPLENISHMENT_ENTRIES (ID VARCHAR(40) PRIMARY KEY, PRODUCT_ID VARCHAR(40), "
					+ "PRODUCT_REFERENCE VARCHAR(40), PRODUCT_NAME VARCHAR(80), PRODUCT_EAN VARCHAR(40), "
					+ "VARIANT_SIZE VARCHAR(40), VARIANT_COLOUR VARCHAR(40), MANUAL_DESCRIPTION VARCHAR(80), "
					+ "MANUAL_EAN VARCHAR(40), NOTE VARCHAR(80), CUSTOMER_ID VARCHAR(40), CUSTOMER_NAME VARCHAR(80), "
					+ "STATUS VARCHAR(20), RECEIVED_AT TIMESTAMP, NOTIFIED_AT TIMESTAMP, NOTIFIED_BY VARCHAR(40), "
					+ "CREATED_AT TIMESTAMP, UPDATED_AT TIMESTAMP, CREATED_BY VARCHAR(40), UPDATED_BY VARCHAR(40), "
					+ "SUPPLIER_ID VARCHAR(40), QUANTITY INTEGER DEFAULT 1 NOT NULL)");
			sql.executeUpdate("INSERT INTO PRODUCTS VALUES ('product', 'BrandNeedle', 'Family')");
			sql.executeUpdate("INSERT INTO CUSTOMERS VALUES ('customer', '+34612345678')");
			sql.executeUpdate("INSERT INTO PEOPLE VALUES ('creator', 'Creator'), ('notifier', 'Notifier')");
		}
		try (PreparedStatement ps = connection.prepareStatement("INSERT INTO REPLENISHMENT_ENTRIES "
				+ "(ID, PRODUCT_ID, CUSTOMER_ID, CUSTOMER_NAME, STATUS, SUPPLIER_ID, CREATED_AT, UPDATED_AT, "
				+ "NOTIFIED_AT, CREATED_BY, NOTIFIED_BY, PRODUCT_REFERENCE, PRODUCT_NAME, PRODUCT_EAN, "
				+ "MANUAL_DESCRIPTION, MANUAL_EAN, NOTE) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
			int id = 0;
			for (String status : List.of("PENDING", "ORDERED", "RECEIVED", "DELIVERED")) {
				for (String customer : Arrays.asList(null, "customer")) {
					if (customer == null && "DELIVERED".equals(status))
						continue;
					for (String supplier : Arrays.asList(null, "supplier-a", "supplier-b")) {
						ps.setString(1, "entry" + id);
						ps.setString(2, id % 2 == 0 ? "product" : "missing-product");
						ps.setString(3, customer);
						ps.setString(4, customer == null ? null : "CustomerNeedle");
						ps.setString(5, status);
						ps.setString(6, supplier);
						ps.setTimestamp(7, new Timestamp(CUTOFF.getTime() - id * 1000L));
						ps.setTimestamp(8, new Timestamp(CUTOFF.getTime() + (id % 3 - 1) * 1000L));
						ps.setTimestamp(9, id % 2 == 0 ? CUTOFF : null);
						ps.setString(10, "creator");
						ps.setString(11, id % 2 == 0 ? "notifier" : null);
						ps.setString(12, "RefNeedle");
						ps.setString(13, "NameNeedle");
						ps.setString(14, "EanNeedle");
						ps.setString(15, "ManualNeedle");
						ps.setString(16, "ManualCodeNeedle");
						ps.setString(17, "NoteNeedle");
						ps.addBatch();
						id++;
					}
				}
			}
			ps.executeBatch();
		}
		// All nullable search fields and missing joins must still match a blank search.
		try (Statement sql = connection.createStatement()) {
			sql.executeUpdate("INSERT INTO REPLENISHMENT_ENTRIES (ID, STATUS, CREATED_AT, UPDATED_AT) "
					+ "VALUES ('empty', 'PENDING', '2026-12-01 00:00:00', '2026-12-01 00:00:00')");
		}
	}

	private void verifyParity(DataLogicReplenishment data) throws Exception {
		List<String> searches = Arrays.asList(null, "", " \t ", "refneedle", "nameneedle", "eanneedle", "brandneedle",
				"manualneedle", "manualcodeneedle", "customerneedle", "noteneedle", "+34 612", "612345", "not-found");
		for (String search : searches) {
			for (String type : List.of("ALL", "REPLENISHMENT", "ENCARGO")) {
				for (String supplier : Arrays.asList(null, "ALL", "NONE", "supplier-a", "missing-supplier")) {
					List<ReplenishmentEntry> all = data.list(search, type, "ALL", supplier);
					for (Date since : Arrays.asList(null, CUTOFF)) {
						Map<String, Long> counts = data.statusCounts(search, type, supplier, since);
						assertEquals(FILTERS.size(), counts.size());
						for (String filter : FILTERS) {
							long expected = all.stream().filter(e -> e.matchesStatusFilter(filter)).filter(
									e -> !"HISTORY".equals(filter) || since == null || !e.updatedAt.before(since))
									.count();
							assertEquals(expected, counts.get(filter),
									() -> search + "/" + type + "/" + supplier + "/" + filter + "/" + since);
						}
					}
				}
				for (String status : FILTERS) {
					Date since = "HISTORY".equals(status) ? CUTOFF : null;
					List<ReplenishmentEntry> visible = data.list(search, type, status, "ALL", since);
					Map<String, Long> expected = new HashMap<>();
					for (ReplenishmentEntry entry : visible)
						expected.merge(entry.supplierId, 1L, Long::sum);
					assertEquals(expected, data.supplierCounts(search, type, status, since));
					assertEquals(ids(visible), ids(data.listForExport(search, type, status, "ALL", since)));
				}
			}
			if (search != null && !search.isBlank() && !"not-found".equals(search))
				assertFalse(data.list(search, "ALL", "ALL").isEmpty(), "Search field must still match: " + search);
		}
		assertEquals(ids(data.list(null, "ALL", "ALL")), ids(data.list(" \t ", "ALL", "ALL")));
		assertTrue(ids(data.list("", "ALL", "ALL")).contains("empty"));
		assertEquals(4L, data.statusCounts("", "ALL", "ALL", CUTOFF).get("HISTORY"),
				"Only history is date-limited; include the exact boundary, exclude earlier rows");
	}

	private void verifyQueryShapeAndVolume(DataLogicReplenishment data, RecordingSession session) throws Exception {
		try (PreparedStatement ps = session.getConnection().prepareStatement("INSERT INTO REPLENISHMENT_ENTRIES "
				+ "(ID, STATUS, CREATED_AT, UPDATED_AT) VALUES (?, 'DELIVERED', ?, ?)")) {
			for (int i = 0; i < 1000; i++) {
				ps.setString(1, "history" + i);
				ps.setTimestamp(2, CUTOFF);
				ps.setTimestamp(3, CUTOFF);
				ps.addBatch();
			}
			ps.executeBatch();
		}
		session.reset();
		Map<String, Long> counts = data.statusCounts(" ", "ALL", "ALL", CUTOFF);
		assertEquals(1, session.rowsRead, "One aggregate row regardless of historical volume");
		assertEquals(1004L, counts.get("HISTORY"));
		assertEquals(1, session.queries.size());
		String sql = session.queries.get(0);
		assertFalse(sql.contains("JOIN"), "Blank-search counts only need the requests table");
		assertFalse(sql.contains("LIKE"));
		assertFalse(sql.contains("ORDER BY"));
		session.reset();
		data.supplierCounts("brandneedle", "ALL", "OPEN", null);
		assertTrue(session.rowsRead <= 3, "Only supplier groups, never individual requests");
		sql = session.queries.get(0);
		assertTrue(sql.contains("GROUP BY R.SUPPLIER_ID"));
		assertFalse(sql.contains("PEOPLE"));
		assertFalse(sql.contains("ORDER BY"));
		session.reset();
		assertEquals(16, data.list("", "ALL", "OPEN", "ALL", null).size());
		assertEquals(16, session.rowsRead, "The visible list does not load historical rows");
		assertFalse(session.queries.get(0).contains("LIKE"));
	}

	private static List<String> ids(List<ReplenishmentEntry> rows) {
		return rows.stream().map(e -> e.id).sorted().toList();
	}

	private static final class RecordingSession extends Session {
		private Connection recording;
		final List<String> queries = new ArrayList<>();
		int rowsRead;

		RecordingSession(String url, String user, String password) throws SQLException {
			super(url, user, password);
			recording = proxy(Connection.class, super.getConnection(), (method, result, args) -> {
				if (!method.equals("prepareStatement"))
					return result;
				queries.add((String) args[0]);
				return proxy(PreparedStatement.class, result, (name, value, arguments) -> {
					if (!name.equals("executeQuery"))
						return value;
					return proxy(ResultSet.class, value, (operation, row, ignored) -> {
						if (operation.equals("next") && Boolean.TRUE.equals(row))
							rowsRead++;
						return row;
					});
				});
			});
		}

		@Override
		public Connection getConnection() throws SQLException {
			return recording == null ? super.getConnection() : recording;
		}

		void reset() {
			queries.clear();
			rowsRead = 0;
		}

		private interface Result {
			Object apply(String method, Object result, Object[] args);
		}

		private static <T> T proxy(Class<T> type, Object target, Result result) {
			return type
					.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
						try {
							return result.apply(method.getName(), method.invoke(target, args), args);
						} catch (InvocationTargetException ex) {
							throw ex.getCause();
						}
					}));
		}
	}
}
