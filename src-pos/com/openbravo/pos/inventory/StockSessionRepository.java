package com.openbravo.pos.inventory;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Shared persisted scanning sessions; only posting a receipt touches stock. */
final class StockSessionRepository {
	static final class Session {
		String id, type, name, supplier, note, location;
		Timestamp started;
		int lines;
	}

	static final class Line {
		String id, product, code, barcode, name, reference, brand;
		double units, stock;
		Double retailPrice;
		boolean ticked;
		Timestamp scanned;
	}

	record CustomerOrderPreview(String id, String product, String customer, String status, boolean included,
			String customerId, String phone, Timestamp updatedAt, int quantity, String productId, String note) {
		CustomerOrderPreview(String id, String product, String customer, String status, boolean included,
				String customerId, String phone, Timestamp updatedAt) {
			this(id, product, customer, status, included, customerId, phone, updatedAt, 1, null, null);
		}
		CustomerOrderPreview(String id, String product, String customer, String status, boolean included,
				String customerId, String phone, Timestamp updatedAt, int quantity) {
			this(id, product, customer, status, included, customerId, phone, updatedAt, quantity, null, null);
		}
	}

	/** Read-only scan/review, including matches that will not be auto-received. */
	List<CustomerOrderPreview> previewCustomerOrders(List<Line> lines) throws SQLException {
		java.util.Map<String, Double> units = new java.util.LinkedHashMap<>();
		java.util.Map<String, Line> products = new java.util.LinkedHashMap<>();
		for (Line line : lines) {
			if (line.product != null) {
				units.merge(line.product, line.units, Double::sum);
				products.putIfAbsent(line.product, line);
			}
		}
		if (units.isEmpty())
			return List.of();
		java.util.Map<String, List<CustomerOrderPreview>> matches = new java.util.LinkedHashMap<>();
		try (PreparedStatement ps = connection.prepareStatement(
				"SELECT R.ID,R.OPEN_PRODUCT_ID,R.CUSTOMER_NAME,R.CUSTOMER_ID,R.STATUS,R.UPDATED_AT,R.QUANTITY,R.NOTE,C.PHONE "
						+ "FROM REPLENISHMENT_ENTRIES R LEFT JOIN CUSTOMERS C ON C.ID=R.CUSTOMER_ID WHERE R.OPEN_PRODUCT_ID IN ("
						+ String.join(",", java.util.Collections.nCopies(units.size(), "?")) + ") "
						+ "AND R.CUSTOMER_ID IS NOT NULL AND R.STATUS IN ('PENDING','ORDERED') "
						+ "ORDER BY CASE WHEN R.STATUS='ORDERED' THEN 0 ELSE 1 END,R.CREATED_AT,R.ID")) {
			int parameter = 1;
			for (String product : units.keySet())
				ps.setString(parameter++, product);
			// One query per refresh, not one round trip per previously scanned product.
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					String product = rs.getString("OPEN_PRODUCT_ID");
					Line line = products.get(product);
					String name = (line.reference == null || line.reference.isBlank() ? "" : line.reference + " · ")
							+ line.name;
					int quantity = rs.getInt("QUANTITY");
					boolean receive = quantity <= units.get(product);
					if (receive)
						units.compute(product, (key, remaining) -> remaining - quantity);
					matches.computeIfAbsent(product, ignored -> new ArrayList<>())
							.add(new CustomerOrderPreview(rs.getString("ID"), name, rs.getString("CUSTOMER_NAME"),
									rs.getString("STATUS"), receive, rs.getString("CUSTOMER_ID"), rs.getString("PHONE"),
									rs.getTimestamp("UPDATED_AT"), quantity, product, rs.getString("NOTE")));
				}
			}
		}
		List<CustomerOrderPreview> result = new ArrayList<>();
		for (String product : products.keySet())
			result.addAll(matches.getOrDefault(product, List.of()));
		return result;
	}

	record PendingCustomerOrder(String id, String customerId, String product, int quantity) {
	}

	/**
	 * Read-only context for covered customers, never additional receipt matches.
	 */
	List<PendingCustomerOrder> pendingCustomerOrders(List<CustomerOrderPreview> preview) throws SQLException {
		Set<String> covered = new HashSet<>();
		Set<String> customers = new java.util.LinkedHashSet<>();
		for (var order : preview) {
			if (order.included()) {
				covered.add(order.id());
				customers.add(order.customerId());
			}
		}
		if (customers.isEmpty())
			return List.of();
		List<PendingCustomerOrder> pending = new ArrayList<>();
		try (PreparedStatement ps = connection.prepareStatement(
				"SELECT ID,CUSTOMER_ID,PRODUCT_ID,PRODUCT_REFERENCE,PRODUCT_NAME,MANUAL_DESCRIPTION,QUANTITY "
						+ "FROM REPLENISHMENT_ENTRIES WHERE CUSTOMER_ID IN ("
						+ String.join(",", java.util.Collections.nCopies(customers.size(), "?"))
						+ ") AND STATUS IN ('PENDING','ORDERED') ORDER BY CREATED_AT,ID")) {
			int parameter = 1;
			for (String customer : customers)
				ps.setString(parameter++, customer);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					if (covered.contains(rs.getString("ID")))
						continue;
					String name = rs
							.getString(rs.getString("PRODUCT_ID") == null ? "MANUAL_DESCRIPTION" : "PRODUCT_NAME");
					if (name == null || name.isBlank())
						name = rs.getString("MANUAL_DESCRIPTION");
					String reference = rs.getString("PRODUCT_REFERENCE");
					String product = (reference == null || reference.isBlank() ? "" : reference + " · ")
							+ (name == null ? "" : name);
					pending.add(new PendingCustomerOrder(rs.getString("ID"), rs.getString("CUSTOMER_ID"), product,
							rs.getInt("QUANTITY")));
				}
			}
		}
		return pending;
	}

	private final Connection connection;

	StockSessionRepository(Connection connection) {
		this.connection = connection;
	}

	Session open(String supplier, String note, String location, String user) throws SQLException {
		if (supplier == null || supplier.isBlank() || note == null || note.isBlank())
			throw new IllegalArgumentException("Supplier and delivery note are required");
		String id = UUID.randomUUID().toString();
		try (PreparedStatement sql = connection.prepareStatement(
				"INSERT INTO STOCKSESSION " + "(ID,TYPE,NAME,SUPPLIER,DELIVERYNOTE,LOCATION,DATESTART,STATUS,APPUSER) "
						+ "VALUES (?,'RECEIPT',?,?,?,?,?,'OPEN',?)")) {
			sql.setString(1, id);
			sql.setString(2, supplier.trim());
			sql.setString(3, supplier.trim());
			sql.setString(4, note.trim());
			sql.setString(5, location);
			sql.setTimestamp(6, new Timestamp(System.currentTimeMillis()));
			sql.setString(7, user);
			sql.executeUpdate();
		}
		return get(id);
	}

	List<Session> openSessions() throws SQLException {
		List<Session> sessions = new ArrayList<>();
		try (PreparedStatement sql = connection.prepareStatement("SELECT S.ID,S.TYPE,S.NAME,S.SUPPLIER,"
				+ "S.DELIVERYNOTE,S.LOCATION,S.DATESTART,COUNT(L.ID) AS LINE_COUNT FROM STOCKSESSION S "
				+ "LEFT JOIN STOCKSESSIONLINE L ON L.STOCKSESSION=S.ID WHERE S.STATUS='OPEN' "
				+ "GROUP BY S.ID,S.TYPE,S.NAME,S.SUPPLIER,S.DELIVERYNOTE,S.LOCATION,S.DATESTART "
				+ "ORDER BY S.DATESTART DESC"); ResultSet rs = sql.executeQuery()) {
			while (rs.next())
				sessions.add(session(rs));
		}
		return sessions;
	}

	Session get(String id) throws SQLException {
		try (PreparedStatement sql = connection.prepareStatement("SELECT S.ID,S.TYPE,S.NAME,S.SUPPLIER,"
				+ "S.DELIVERYNOTE,S.LOCATION,S.DATESTART,COUNT(L.ID) AS LINE_COUNT FROM STOCKSESSION S "
				+ "LEFT JOIN STOCKSESSIONLINE L ON L.STOCKSESSION=S.ID WHERE S.ID=? AND S.STATUS='OPEN' "
				+ "GROUP BY S.ID,S.TYPE,S.NAME,S.SUPPLIER,S.DELIVERYNOTE,S.LOCATION,S.DATESTART")) {
			sql.setString(1, id);
			try (ResultSet rs = sql.executeQuery()) {
				return rs.next() ? session(rs) : null;
			}
		}
	}

	private static Session session(ResultSet rs) throws SQLException {
		Session s = new Session();
		s.id = rs.getString("ID");
		s.type = rs.getString("TYPE");
		s.name = rs.getString("NAME");
		s.supplier = rs.getString("SUPPLIER");
		s.note = rs.getString("DELIVERYNOTE");
		s.location = rs.getString("LOCATION");
		s.started = rs.getTimestamp("DATESTART");
		s.lines = rs.getInt("LINE_COUNT");
		return s;
	}

	List<Line> lines(String session, boolean byName) throws SQLException {
		return withLockedSession(session, () -> readLines(session, byName));
	}

	private List<Line> readLines(String session, boolean byName) throws SQLException {
		List<Line> result = new ArrayList<>();
		Session s = get(session);
		if (s == null)
			throw new IllegalStateException("Session is no longer open");
		resolveUnknowns(session);
		String variant = hasCurrentVariantColumn() ? " AND S.ATTRIBUTESETINSTANCE_ID IS NULL" : "";
		Set<String> productColumns = productColumns();
		String brand = productColumns.contains("BRAND") ? "P.BRAND" : "CAST(NULL AS CHAR(1))";
		String price = productColumns.contains("PRICESELL") ? "P.PRICESELL" : "CAST(NULL AS DECIMAL(18,4))";
		String tax = productColumns.contains("TAXCAT") && hasTaxRates()
				? "(SELECT MAX(T.RATE) FROM TAXES T WHERE T.CATEGORY=P.TAXCAT "
						+ "AND T.CUSTCATEGORY IS NULL AND T.VALIDFROM <= CURRENT_TIMESTAMP "
						+ "AND T.VALIDFROM=(SELECT MAX(T2.VALIDFROM) FROM TAXES T2 "
						+ "WHERE T2.CATEGORY=P.TAXCAT AND T2.CUSTCATEGORY IS NULL "
						+ "AND T2.VALIDFROM <= CURRENT_TIMESTAMP))"
				: "CAST(NULL AS DECIMAL(18,4))";
		try (PreparedStatement sql = connection.prepareStatement("SELECT L.ID,L.PRODUCT,L.CODE,L.UNITS,L.TICKED,"
				+ "L.DATELAST,P.NAME,P.REFERENCE,P.CODE," + brand + " AS BRAND," + price + " AS PRICESELL," + tax
				+ " AS TAX_RATE,COALESCE((SELECT SUM(S.UNITS) FROM STOCKCURRENT S "
				+ "WHERE S.PRODUCT=L.PRODUCT AND S.LOCATION=?" + variant + "),0) AS CURRENTUNITS "
				+ "FROM STOCKSESSIONLINE L LEFT JOIN PRODUCTS P ON P.ID=L.PRODUCT " + "WHERE L.STOCKSESSION=? ORDER BY "
				+ (byName ? "P.NAME,L.CODE" : "L.DATELAST DESC,L.ID DESC"))) {
			sql.setString(1, s.location);
			sql.setString(2, session);
			try (ResultSet rs = sql.executeQuery()) {
				while (rs.next()) {
					Line line = new Line();
					line.id = rs.getString(1);
					line.product = rs.getString(2);
					line.code = rs.getString(3);
					line.units = rs.getDouble(4);
					line.ticked = rs.getInt(5) == 1;
					line.scanned = rs.getTimestamp(6);
					line.name = rs.getString(7);
					line.reference = rs.getString(8);
					line.barcode = line.product == null ? line.code : rs.getString(9);
					line.brand = rs.getString(10);
					Double priceSell = rs.getObject(11) == null ? null : rs.getDouble(11);
					Double taxRate = rs.getObject(12) == null ? null : rs.getDouble(12);
					line.retailPrice = priceSell == null || taxRate == null ? null : priceSell * (1 + taxRate);
					line.stock = rs.getDouble(13);
					result.add(line);
				}
			}
		}
		return result;
	}

	private Set<String> productColumns() throws SQLException {
		Set<String> columns = new HashSet<>();
		try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM PRODUCTS WHERE 1=0");
				ResultSet rows = statement.executeQuery()) {
			java.sql.ResultSetMetaData metadata = rows.getMetaData();
			for (int index = 1; index <= metadata.getColumnCount(); index++)
				columns.add(metadata.getColumnName(index).toUpperCase(java.util.Locale.ROOT));
		}
		return columns;
	}

	private boolean hasTaxRates() throws SQLException {
		// A failed SELECT would abort the open receipt transaction on PostgreSQL.
		DatabaseMetaData metadata = connection.getMetaData();
		for (String table : new String[]{"TAXES", "taxes"}) {
			Set<String> columns = new HashSet<>();
			try (ResultSet rows = metadata.getColumns(connection.getCatalog(), connection.getSchema(), table, "%")) {
				while (rows.next())
					columns.add(rows.getString("COLUMN_NAME").toUpperCase(java.util.Locale.ROOT));
			}
			if (columns.containsAll(Set.of("CATEGORY", "CUSTCATEGORY", "VALIDFROM", "RATE")))
				return true;
		}
		return false;
	}

	private boolean hasCurrentVariantColumn() throws SQLException {
		// Installed catalogues may predate the stock variant column. Inspect the
		// connected schema rather than assuming the migration baseline's shape.
		try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM STOCKCURRENT WHERE 1=0");
				ResultSet rows = statement.executeQuery()) {
			java.sql.ResultSetMetaData columns = rows.getMetaData();
			for (int i = 1; i <= columns.getColumnCount(); i++)
				if ("ATTRIBUTESETINSTANCE_ID".equalsIgnoreCase(columns.getColumnName(i)))
					return true;
		}
		return false;
	}

	private void resolveUnknowns(String session) throws SQLException {
		try (PreparedStatement unknown = connection.prepareStatement(
				"SELECT ID,CODE,UNITS FROM STOCKSESSIONLINE WHERE STOCKSESSION=? AND PRODUCT IS NULL")) {
			unknown.setString(1, session);
			try (ResultSet rows = unknown.executeQuery()) {
				while (rows.next()) {
					try (PreparedStatement match = connection
							.prepareStatement("SELECT ID FROM PRODUCTS WHERE CODE=?")) {
						match.setString(1, rows.getString(2));
						try (ResultSet products = match.executeQuery()) {
							if (!products.next())
								continue;
							String product = products.getString(1);
							if (products.next())
								continue;
							try (PreparedStatement merge = connection.prepareStatement(
									"UPDATE STOCKSESSIONLINE SET UNITS=UNITS+? WHERE STOCKSESSION=? AND PRODUCT=?")) {
								merge.setDouble(1, rows.getDouble(3));
								merge.setString(2, session);
								merge.setString(3, product);
								if (merge.executeUpdate() != 0) {
									remove(session, rows.getString(1));
									continue;
								}
							}
							try (PreparedStatement resolve = connection
									.prepareStatement("UPDATE STOCKSESSIONLINE SET PRODUCT=? WHERE ID=?")) {
								resolve.setString(1, product);
								resolve.setString(2, rows.getString(1));
								resolve.executeUpdate();
							}
						}
					}
				}
			}
		}
	}

	void scan(String session, String code, double quantity, boolean override) throws SQLException {
		scanProduct(session, null, code, quantity, override);
	}

	void scanProduct(String session, String productId, String code, double quantity, boolean override)
			throws SQLException {
		if ((productId == null && (code == null || code.isBlank())) || !wholeQuantity(quantity))
			throw new IllegalArgumentException("Enter a code and a positive quantity");
		withLockedSession(session, () -> {
			scanLocked(session, productId, code, quantity, override);
			return null;
		});
	}

	private void scanLocked(String session, String productId, String code, double quantity, boolean override)
			throws SQLException {
		Session s = get(session);
		if (s == null || !"RECEIPT".equals(s.type))
			throw new IllegalStateException("Receipt is no longer open");
		resolveUnknowns(session);
		String normalized = code == null || code.isBlank() ? productId : code.trim();
		String product = null;
		try (PreparedStatement lookup = connection.prepareStatement(
				productId == null ? "SELECT ID FROM PRODUCTS WHERE CODE=?" : "SELECT ID FROM PRODUCTS WHERE ID=?")) {
			lookup.setString(1, productId == null ? normalized : productId);
			try (ResultSet rs = lookup.executeQuery()) {
				if (rs.next()) {
					product = rs.getString(1);
					if (productId == null && rs.next())
						throw new IllegalArgumentException("Code matches more than one product");
				} else if (productId != null)
					throw new IllegalArgumentException("Product no longer exists");
			}
		}
		Timestamp now = new Timestamp(System.currentTimeMillis());
		// Finder selection and barcode scans accumulate on the same product line.
		try (PreparedStatement update = connection.prepareStatement("UPDATE STOCKSESSIONLINE SET UNITS="
				+ (override ? "?" : "UNITS+?") + ",DATELAST=? WHERE STOCKSESSION=? AND "
				+ (product == null ? "PRODUCT IS NULL AND CODE=?" : "PRODUCT=?"))) {
			update.setDouble(1, quantity);
			update.setTimestamp(2, now);
			update.setString(3, session);
			update.setString(4, product == null ? normalized : product);
			if (update.executeUpdate() != 0)
				return;
		}
		try (PreparedStatement insert = connection.prepareStatement("INSERT INTO STOCKSESSIONLINE "
				+ "(ID,STOCKSESSION,PRODUCT,CODE,UNITS,TICKED,DATEFIRST,DATELAST) VALUES (?,?,?,?,?,0,?,?)")) {
			insert.setString(1, UUID.randomUUID().toString());
			insert.setString(2, session);
			insert.setString(3, product);
			// Resolved lines are identified by product. The original scanned code
			// may be shared by another product, while unknown lines retain that code.
			insert.setString(4, product == null ? normalized : product);
			insert.setDouble(5, quantity);
			insert.setTimestamp(6, now);
			insert.setTimestamp(7, now);
			insert.executeUpdate();
		}
	}

	void quantity(String session, String line, double quantity) throws SQLException {
		if (!wholeQuantity(quantity))
			throw new IllegalArgumentException("Enter a positive quantity");
		change("UPDATE STOCKSESSIONLINE SET UNITS=? WHERE ID=? AND STOCKSESSION=?", session, line, quantity);
	}

	private static boolean wholeQuantity(double quantity) {
		return Double.isFinite(quantity) && quantity > 0 && quantity == Math.rint(quantity);
	}

	void tick(String session, String line, boolean checked) throws SQLException {
		change("UPDATE STOCKSESSIONLINE SET TICKED=? WHERE ID=? AND STOCKSESSION=?", session, line, checked ? 1 : 0);
	}

	void tickAll(String session, boolean checked) throws SQLException {
		withLockedSession(session, () -> {
			try (PreparedStatement sql = connection
					.prepareStatement("UPDATE STOCKSESSIONLINE SET TICKED=? WHERE STOCKSESSION=?")) {
				sql.setInt(1, checked ? 1 : 0);
				sql.setString(2, session);
				sql.executeUpdate();
			}
			return null;
		});
	}

	private void change(String statement, String session, String line, double value) throws SQLException {
		withLockedSession(session, () -> {
			try (PreparedStatement sql = connection.prepareStatement(statement)) {
				sql.setDouble(1, value);
				sql.setString(2, line);
				sql.setString(3, session);
				if (sql.executeUpdate() != 1)
					throw new IllegalArgumentException("Line no longer exists");
			}
			return null;
		});
	}

	void remove(String session, String line) throws SQLException {
		withLockedSession(session, () -> {
			try (PreparedStatement sql = connection
					.prepareStatement("DELETE FROM STOCKSESSIONLINE WHERE ID=? AND STOCKSESSION=?")) {
				sql.setString(1, line);
				sql.setString(2, session);
				sql.executeUpdate();
			}
			return null;
		});
	}

	@FunctionalInterface
	private interface SqlAction<T> {
		T run() throws SQLException;
	}

	private <T> T withLockedSession(String session, SqlAction<T> action) throws SQLException {
		boolean ownTransaction = connection.getAutoCommit();
		try {
			if (ownTransaction)
				connection.setAutoCommit(false);
			try (PreparedStatement lock = connection
					.prepareStatement("SELECT ID FROM STOCKSESSION WHERE ID=? AND STATUS='OPEN' FOR UPDATE")) {
				lock.setString(1, session);
				try (ResultSet rs = lock.executeQuery()) {
					if (!rs.next())
						throw new IllegalStateException("Session is no longer open");
				}
			}
			T result = action.run();
			if (ownTransaction)
				connection.commit();
			return result;
		} catch (SQLException | RuntimeException ex) {
			if (ownTransaction)
				connection.rollback();
			throw ex;
		} finally {
			if (ownTransaction)
				connection.setAutoCommit(true);
		}
	}

	void discard(String session) throws SQLException {
		boolean auto = connection.getAutoCommit();
		try {
			if (auto)
				connection.setAutoCommit(false);
			try (PreparedStatement lock = connection.prepareStatement(
					"SELECT ID FROM STOCKSESSION WHERE ID=? AND TYPE='RECEIPT' AND STATUS='OPEN' FOR UPDATE")) {
				lock.setString(1, session);
				try (ResultSet rs = lock.executeQuery()) {
					if (!rs.next())
						throw new IllegalStateException("Receipt is no longer open");
				}
			}
			try (PreparedStatement lines = connection
					.prepareStatement("DELETE FROM STOCKSESSIONLINE WHERE STOCKSESSION=?")) {
				lines.setString(1, session);
				lines.executeUpdate();
			}
			try (PreparedStatement receipt = connection
					.prepareStatement("DELETE FROM STOCKSESSION WHERE ID=? AND TYPE='RECEIPT' AND STATUS='OPEN'")) {
				receipt.setString(1, session);
				if (receipt.executeUpdate() != 1)
					throw new IllegalStateException("Receipt is no longer open");
			}
			if (auto)
				connection.commit();
		} catch (SQLException | RuntimeException ex) {
			if (auto)
				connection.rollback();
			throw ex;
		} finally {
			if (auto)
				connection.setAutoCommit(true);
		}
	}

	List<String> post(String session, String user) throws SQLException {
		return post(session, user, List.of());
	}

	List<String> post(String session, String user, List<CustomerOrderPreview> notified) throws SQLException {
		boolean auto = connection.getAutoCommit();
		try {
			if (auto)
				connection.setAutoCommit(false);
			Session s;
			try (PreparedStatement lock = connection.prepareStatement(
					"SELECT ID FROM STOCKSESSION WHERE ID=? AND TYPE='RECEIPT' AND STATUS='OPEN' FOR UPDATE")) {
				lock.setString(1, session);
				try (ResultSet rs = lock.executeQuery()) {
					if (!rs.next())
						throw new IllegalStateException("Receipt is no longer open");
				}
			}
			s = get(session);
			validateNotificationDraft(notified, user);
			List<Line> lines = lines(session, false);
			String variant = hasCurrentVariantColumn() ? " AND ATTRIBUTESETINSTANCE_ID IS NULL" : "";
			if (lines.isEmpty())
				throw new IllegalArgumentException("Add at least one product");
			List<Line> receivable = new ArrayList<>();
			for (Line line : lines) {
				if (line.product == null)
					continue;
				if (!wholeQuantity(line.units))
					throw new IllegalArgumentException("Invalid quantity: " + line.code);
				try (PreparedStatement check = connection.prepareStatement("SELECT ID FROM PRODUCTS WHERE ID=?")) {
					check.setString(1, line.product);
					try (ResultSet rs = check.executeQuery()) {
						if (!rs.next())
							throw new IllegalArgumentException("Product removed: " + line.code);
					}
				}
				receivable.add(line);
			}
			if (receivable.isEmpty())
				throw new IllegalArgumentException("Add at least one known product");
			for (Line line : receivable) {
				try (PreparedStatement update = connection.prepareStatement(
						"UPDATE STOCKCURRENT SET UNITS=UNITS+? " + "WHERE LOCATION=? AND PRODUCT=?" + variant)) {
					update.setDouble(1, line.units);
					update.setString(2, s.location);
					update.setString(3, line.product);
					if (update.executeUpdate() == 0) {
						try (PreparedStatement insert = connection.prepareStatement(
								"INSERT INTO STOCKCURRENT " + "(LOCATION,PRODUCT,UNITS) VALUES (?,?,?)")) {
							insert.setString(1, s.location);
							insert.setString(2, line.product);
							insert.setDouble(3, line.units);
							insert.executeUpdate();
						}
					}
				}
				try (PreparedStatement diary = connection.prepareStatement("INSERT INTO STOCKDIARY "
						+ "(ID,DATENEW,REASON,LOCATION,PRODUCT,UNITS,PRICE,SUPPLIER,DELIVERYNOTE,STOCKSESSION) "
						+ "VALUES (?,?,1,?,?,?,0,?,?,?)")) {
					diary.setString(1, UUID.randomUUID().toString());
					diary.setTimestamp(2, new Timestamp(System.currentTimeMillis()));
					diary.setString(3, s.location);
					diary.setString(4, line.product);
					diary.setDouble(5, line.units);
					diary.setString(6, s.supplier);
					diary.setString(7, s.note);
					diary.setString(8, session);
					diary.executeUpdate();
				}
			}
			java.util.Map<String, Double> receivedUnits = new java.util.LinkedHashMap<>();
			for (Line line : receivable)
				receivedUnits.merge(line.product, line.units, Double::sum);
			List<String> receivedCustomers = new ArrayList<>();
			for (var product : receivedUnits.entrySet())
				receivedCustomers.addAll(receiveRequests(product.getKey(), product.getValue(), user));
			if (!receivedCustomers.containsAll(notified.stream().map(CustomerOrderPreview::id).toList()))
				throw new IllegalArgumentException("Receipt customer orders changed");
			try (PreparedStatement ps = connection.prepareStatement(
					"UPDATE REPLENISHMENT_ENTRIES SET NOTIFIED_AT=?,NOTIFIED_BY=?,UPDATED_AT=?,UPDATED_BY=? "
							+ "WHERE ID=? AND STATUS='RECEIVED' AND CUSTOMER_ID=? AND NOTIFIED_AT IS NULL")) {
				Timestamp now = new Timestamp(System.currentTimeMillis());
				for (CustomerOrderPreview request : notified) {
					ps.setTimestamp(1, now);
					ps.setString(2, user);
					ps.setTimestamp(3, now);
					ps.setString(4, user);
					ps.setString(5, request.id());
					ps.setString(6, request.customerId());
					if (ps.executeUpdate() != 1)
						throw new IllegalArgumentException("Receipt customer orders changed");
				}
			}
			try (PreparedStatement remove = connection
					.prepareStatement("DELETE FROM STOCKSESSIONLINE WHERE ID=? AND STOCKSESSION=?")) {
				for (Line line : receivable) {
					remove.setString(1, line.id);
					remove.setString(2, session);
					remove.addBatch();
				}
				remove.executeBatch();
			}
			try (PreparedStatement remaining = connection
					.prepareStatement("SELECT COUNT(*) FROM STOCKSESSIONLINE WHERE STOCKSESSION=?")) {
				remaining.setString(1, session);
				try (ResultSet rs = remaining.executeQuery()) {
					rs.next();
					if (rs.getInt(1) == 0) {
						try (PreparedStatement finish = connection
								.prepareStatement("UPDATE STOCKSESSION SET STATUS='POSTED',DATEEND=? WHERE ID=?")) {
							finish.setTimestamp(1, new Timestamp(System.currentTimeMillis()));
							finish.setString(2, session);
							finish.executeUpdate();
						}
					}
				}
			}
			if (auto)
				connection.commit();
			return receivedCustomers;
		} catch (SQLException | RuntimeException ex) {
			if (auto)
				connection.rollback();
			throw ex;
		} finally {
			if (auto)
				connection.setAutoCommit(true);
		}
	}

	private void validateNotificationDraft(List<CustomerOrderPreview> notified, String user) throws SQLException {
		if (!notified.isEmpty() && (user == null || user.isBlank()))
			throw new IllegalArgumentException("Missing notification operator");
		Set<String> seen = new HashSet<>();
		try (PreparedStatement ps = connection.prepareStatement(
				"SELECT CUSTOMER_ID,STATUS,UPDATED_AT,QUANTITY FROM REPLENISHMENT_ENTRIES WHERE ID=? FOR UPDATE")) {
			for (CustomerOrderPreview request : notified) {
				if (!request.included() || request.customerId() == null || request.updatedAt() == null
						|| !seen.add(request.id()))
					throw new IllegalArgumentException("Receipt customer orders changed");
				ps.setString(1, request.id());
				try (ResultSet rs = ps.executeQuery()) {
					if (!rs.next() || !request.customerId().equals(rs.getString(1))
							|| !request.status().equals(rs.getString(2))
							|| !request.updatedAt().equals(rs.getTimestamp(3)) || request.quantity() != rs.getInt(4))
						throw new IllegalArgumentException("Receipt customer orders changed");
				}
			}
		}
	}

	/**
	 * Complete requests only; customer orders take priority over store
	 * replenishment.
	 */
	private List<String> receiveRequests(String product, double units, String user) throws SQLException {
		List<String> customers = new ArrayList<>();
		List<String> candidates = new ArrayList<>();
		try (PreparedStatement ps = connection
				.prepareStatement("SELECT ID FROM REPLENISHMENT_ENTRIES WHERE OPEN_PRODUCT_ID=? "
						+ "AND (STATUS='ORDERED' OR (STATUS='PENDING' AND CUSTOMER_ID IS NOT NULL)) "
						+ "ORDER BY CASE WHEN CUSTOMER_ID IS NULL THEN 1 ELSE 0 END,"
						+ "CASE WHEN STATUS='ORDERED' THEN 0 ELSE 1 END,CREATED_AT,ID")) {
			ps.setString(1, product);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next())
					candidates.add(rs.getString(1));
			}
		}
		// Derby cannot combine ORDER BY and FOR UPDATE. Lock/recheck each candidate
		// in the same deterministic order instead, on every supported engine.
		try (PreparedStatement lock = connection.prepareStatement(
				"SELECT CUSTOMER_ID,QUANTITY FROM REPLENISHMENT_ENTRIES WHERE ID=? AND OPEN_PRODUCT_ID=? "
						+ "AND (STATUS='ORDERED' OR (STATUS='PENDING' AND CUSTOMER_ID IS NOT NULL)) FOR UPDATE");
				PreparedStatement ps = connection.prepareStatement(
						"UPDATE REPLENISHMENT_ENTRIES SET STATUS='RECEIVED',OPEN_PRODUCT_ID=NULL,OPEN_UNIQUE_KEY=?,"
								+ "RECEIVED_AT=?,UPDATED_AT=?,UPDATED_BY=?,NOTIFIED_AT=NULL,NOTIFIED_BY=NULL "
								+ "WHERE ID=? AND STATUS IN ('PENDING','ORDERED')")) {
			Timestamp now = new Timestamp(System.currentTimeMillis());
			for (String id : candidates) {
				lock.setString(1, id);
				lock.setString(2, product);
				try (ResultSet rs = lock.executeQuery()) {
					if (rs.next() && rs.getInt(2) <= units) {
						boolean customer = rs.getString(1) != null;
						units -= rs.getInt(2);
						ps.setString(1, "I:" + id);
						ps.setTimestamp(2, now);
						ps.setTimestamp(3, now);
						ps.setString(4, user);
						ps.setString(5, id);
						if (ps.executeUpdate() != 1)
							throw new SQLException("Ordered request changed during receipt");
						if (customer)
							customers.add(id);
					}
				}
			}
		}
		return customers;
	}
}
