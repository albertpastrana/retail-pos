package com.openbravo.pos.inventory;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.CustomerInfo;
import com.openbravo.pos.forms.BeanFactoryDataSingle;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class DataLogicReplenishment extends BeanFactoryDataSingle {
	static final String STORE_REPLENISHMENT_EXISTS = "REPLENISHMENT_STORE_ALREADY_EXISTS";
	private Session session;

	@Override
	public void init(Session s) {
		session = s;
	}

	public List<ReplenishmentEntry> awaitingPickup(String customerId) throws BasicException {
		List<ReplenishmentEntry> result = new ArrayList<>();
		try (PreparedStatement ps = connection().prepareStatement(
				"SELECT R.*, P.NAME AS CREATOR_NAME, N.NAME AS NOTIFIER_NAME, CU.PHONE AS CUSTOMER_PHONE "
						+ "FROM REPLENISHMENT_ENTRIES R LEFT JOIN PEOPLE P ON P.ID=R.CREATED_BY "
						+ "LEFT JOIN PEOPLE N ON N.ID=R.NOTIFIED_BY " + "LEFT JOIN CUSTOMERS CU ON CU.ID=R.CUSTOMER_ID "
						+ "WHERE R.CUSTOMER_ID=? AND R.STATUS='RECEIVED' ORDER BY R.ID")) {
			ps.setString(1, customerId);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next())
					result.add(read(rs, false));
			}
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
		return result;
	}

	/** Must participate in the pickup transaction, including ticket persistence. */
	public void deliverPickup(List<ReplenishmentEntry> entries, String user) throws BasicException {
		deliverPickup(entries, user, false);
	}

	public ReplenishmentEntry customerOrder(String id) throws BasicException {
		try {
			ReplenishmentEntry entry = get(id);
			return entry != null && entry.customerId != null ? entry : null;
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	/** Explicit single-order transfer is allowed from every lifecycle state. */
	public void deliverSelectedPickup(ReplenishmentEntry entry, String user) throws BasicException {
		if (entry.customerId == null || !isValidStatus(entry.status))
			throw new BasicException("Invalid customer order");
		deliverPickup(List.of(entry), user, true);
	}

	private void deliverPickup(List<ReplenishmentEntry> entries, String user, boolean selected) throws BasicException {
		if (!session.isTransaction())
			throw new BasicException("Pickup delivery requires a transaction");
		try (PreparedStatement ps = connection()
				.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET STATUS='DELIVERED', OPEN_PRODUCT_ID=NULL, "
						+ "OPEN_UNIQUE_KEY=?, UPDATED_AT=?, UPDATED_BY=? "
						+ "WHERE ID=? AND CUSTOMER_ID=? AND STATUS=? AND UPDATED_AT=?")) {
			Timestamp now = new Timestamp(System.currentTimeMillis());
			for (ReplenishmentEntry entry : entries) {
				ps.setString(1, "I:" + entry.id);
				// Selected orders can already be delivered: advance at least a whole
				// second so repeating that snapshot is rejected even on MySQL.
				ps.setTimestamp(2,
						new Timestamp(Math.max(now.getTime(), entry.updatedAt.getTime() + (selected ? 1000 : 1))));
				ps.setString(3, user);
				ps.setString(4, entry.id);
				ps.setString(5, entry.customerId);
				ps.setString(6, selected ? entry.status : "RECEIVED");
				ps.setTimestamp(7,
						entry.updatedAt instanceof Timestamp timestamp
								? timestamp
								: new Timestamp(entry.updatedAt.getTime()));
				if (ps.executeUpdate() != 1)
					throw new BasicException(com.openbravo.pos.forms.AppLocal.getIntString("customers.pickup.changed"));
			}
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	public List<ReplenishmentEntry> list(String search, boolean received) throws BasicException {
		return list(search, "ALL", received ? "ALL" : "OPEN");
	}

	public List<ReplenishmentEntry> list(String search, String type, String status) throws BasicException {
		return list(search, type, status, false, null);
	}

	public List<ReplenishmentEntry> listForExport(String search, String type, String status) throws BasicException {
		return list(search, type, status, true, null);
	}

	public List<ReplenishmentEntry> list(String search, String type, String status, String supplierId)
			throws BasicException {
		return list(search, type, status, supplierId != null && !"ALL".equals(supplierId) && !"NONE".equals(supplierId),
				supplierId);
	}

	public List<ReplenishmentEntry> listForExport(String search, String type, String status, String supplierId)
			throws BasicException {
		return list(search, type, status, true, supplierId);
	}

	private List<ReplenishmentEntry> list(String search, String type, String status, boolean exportOrder,
			String supplierId) throws BasicException {
		return list(search, type, status, exportOrder, supplierId, null);
	}

	public List<ReplenishmentEntry> list(String search, String type, String status, String supplierId,
			Date updatedSince) throws BasicException {
		return list(search, type, status, supplierId != null && !"ALL".equals(supplierId) && !"NONE".equals(supplierId),
				supplierId, updatedSince);
	}

	public List<ReplenishmentEntry> listForExport(String search, String type, String status, String supplierId,
			Date updatedSince) throws BasicException {
		return list(search, type, status, true, supplierId, updatedSince);
	}

	private List<ReplenishmentEntry> list(String search, String type, String status, boolean exportOrder,
			String supplierId, Date updatedSince) throws BasicException {
		List<ReplenishmentEntry> result = new ArrayList<ReplenishmentEntry>();
		Query query = query(search, type, status, supplierId, updatedSince, true);
		String sql = "SELECT R.*, P.NAME AS CREATOR_NAME, N.NAME AS NOTIFIER_NAME, CU.PHONE AS CUSTOMER_PHONE, C.BRAND AS CATALOGUE_BRAND, C.FAMILY AS CATALOGUE_FAMILY "
				+ query.sql()
				+ (exportOrder
						? "ORDER BY CASE WHEN C.BRAND IS NULL OR TRIM(C.BRAND) = '' THEN 1 ELSE 0 END, "
								+ "UPPER(C.BRAND), CASE WHEN C.FAMILY IS NULL OR TRIM(C.FAMILY) = '' THEN 1 ELSE 0 END, "
								+ "UPPER(C.FAMILY), R.CREATED_AT DESC, R.ID"
						: "HISTORY".equals(status) ? "ORDER BY R.UPDATED_AT DESC, R.ID" : "ORDER BY R.CREATED_AT DESC");
		try (PreparedStatement ps = connection().prepareStatement(sql)) {
			query.bind(ps, 1);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next())
					result.add(read(rs, true));
			}
		} catch (SQLException e) {
			throw new BasicException(e);
		}
		return result;
	}

	private static final List<String> COUNT_FILTERS = List.of("ALL", "OPEN", "PENDING", "ORDERED", "RECEIVED",
			"DELIVERED", "AWAITING_PICKUP", "AWAITING_NOTIFICATION", "HISTORY");

	/**
	 * Counts all status tabs without materializing or sorting historical entries.
	 */
	public Map<String, Long> statusCounts(String search, String type, String supplierId, Date historySince)
			throws BasicException {
		Query query = query(search, type, "ALL", supplierId, null, false);
		List<String> columns = new ArrayList<>();
		for (String filter : COUNT_FILTERS) {
			String condition = statusCondition(filter);
			if ("HISTORY".equals(filter) && historySince != null)
				condition = "(" + condition + ") AND R.UPDATED_AT >= ?";
			columns.add("SUM(CASE WHEN " + condition + " THEN 1 ELSE 0 END)");
		}
		Map<String, Long> counts = new LinkedHashMap<>();
		try (PreparedStatement ps = connection()
				.prepareStatement("SELECT " + String.join(", ", columns) + " " + query.sql())) {
			int parameter = 1;
			if (historySince != null)
				ps.setTimestamp(parameter++, new Timestamp(historySince.getTime()));
			query.bind(ps, parameter);
			try (ResultSet rs = ps.executeQuery()) {
				rs.next();
				for (int i = 0; i < COUNT_FILTERS.size(); i++)
					counts.put(COUNT_FILTERS.get(i), rs.getLong(i + 1));
			}
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
		return counts;
	}

	/**
	 * Supplier navigation counts ignore the selected supplier, not other filters.
	 */
	public Map<String, Long> supplierCounts(String search, String type, String status, Date updatedSince)
			throws BasicException {
		Query query = query(search, type, status, "ALL", updatedSince, false);
		Map<String, Long> counts = new LinkedHashMap<>();
		try (PreparedStatement ps = connection()
				.prepareStatement("SELECT R.SUPPLIER_ID, COUNT(*) " + query.sql() + "GROUP BY R.SUPPLIER_ID")) {
			query.bind(ps, 1);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next())
					counts.put(rs.getString(1), rs.getLong(2));
			}
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
		return counts;
	}

	private static String statusCondition(String status) {
		return switch (status) {
			case "OPEN" -> "R.STATUS IN ('PENDING', 'ORDERED') OR (R.STATUS='RECEIVED' AND R.CUSTOMER_ID IS NOT NULL)";
			case "AWAITING_PICKUP" -> "R.STATUS='RECEIVED' AND R.CUSTOMER_ID IS NOT NULL";
			case "AWAITING_NOTIFICATION" ->
				"R.STATUS='RECEIVED' AND R.CUSTOMER_ID IS NOT NULL AND R.NOTIFIED_AT IS NULL";
			case "HISTORY" -> "R.STATUS='DELIVERED' OR (R.STATUS='RECEIVED' AND R.CUSTOMER_ID IS NULL)";
			case "PENDING", "ORDERED", "RECEIVED", "DELIVERED" -> "R.STATUS='" + status + "'";
			default -> "1=1";
		};
	}

	private static Query query(String search, String type, String status, String supplierId, Date updatedSince,
			boolean details) {
		String term = search == null ? "" : search.trim();
		StringBuilder sql = new StringBuilder("FROM REPLENISHMENT_ENTRIES R ");
		List<Object> parameters = new ArrayList<>();
		if (details || !term.isEmpty()) {
			sql.append("LEFT JOIN PRODUCTS C ON C.ID=R.PRODUCT_ID ");
			sql.append("LEFT JOIN CUSTOMERS CU ON CU.ID=R.CUSTOMER_ID ");
		}
		if (details) {
			sql.append("LEFT JOIN PEOPLE P ON P.ID=R.CREATED_BY ");
			sql.append("LEFT JOIN PEOPLE N ON N.ID=R.NOTIFIED_BY ");
		}
		sql.append("WHERE (").append(statusCondition(status)).append(") ");
		if (!term.isEmpty()) {
			sql.append("AND (UPPER(COALESCE(R.PRODUCT_REFERENCE,'')) LIKE UPPER(?) ")
					.append("OR UPPER(COALESCE(R.PRODUCT_NAME,'')) LIKE UPPER(?) ")
					.append("OR UPPER(COALESCE(R.PRODUCT_EAN,'')) LIKE UPPER(?) ")
					.append("OR UPPER(COALESCE(C.BRAND,'')) LIKE UPPER(?) ")
					.append("OR UPPER(COALESCE(R.MANUAL_DESCRIPTION,'')) LIKE UPPER(?) ")
					.append("OR UPPER(COALESCE(R.MANUAL_EAN,'')) LIKE UPPER(?) ")
					.append("OR UPPER(COALESCE(R.CUSTOMER_NAME,'')) LIKE UPPER(?) ")
					.append("OR UPPER(COALESCE(R.NOTE,'')) LIKE UPPER(?) ")
					.append("OR UPPER(COALESCE(CU.PHONE,'')) LIKE UPPER(?) OR CU.PHONE LIKE ?) ");
			for (int i = 0; i < 9; i++)
				parameters.add("%" + term + "%");
			String digits = CustomerInfo.normalizePhone(term);
			parameters.add(digits.isEmpty() ? "!" : "%" + digits + "%");
		}
		if ("REPLENISHMENT".equals(type))
			sql.append("AND R.CUSTOMER_ID IS NULL ");
		else if ("ENCARGO".equals(type))
			sql.append("AND R.CUSTOMER_ID IS NOT NULL ");
		if ("NONE".equals(supplierId))
			sql.append("AND R.SUPPLIER_ID IS NULL ");
		else if (supplierId != null && !"ALL".equals(supplierId)) {
			sql.append("AND R.SUPPLIER_ID=? ");
			parameters.add(supplierId);
		}
		if (updatedSince != null) {
			sql.append("AND R.UPDATED_AT >= ? ");
			parameters.add(new Timestamp(updatedSince.getTime()));
		}
		return new Query(sql.toString(), parameters);
	}

	private record Query(String sql, List<Object> parameters) {
		void bind(PreparedStatement statement, int start) throws SQLException {
			for (Object parameter : parameters) {
				if (parameter instanceof Timestamp timestamp)
					statement.setTimestamp(start++, timestamp);
				else
					statement.setString(start++, (String) parameter);
			}
		}
	}

	public List<ReplenishmentSupplier> suppliers() throws BasicException {
		List<ReplenishmentSupplier> result = new ArrayList<>();
		try (PreparedStatement ps = connection()
				.prepareStatement("SELECT ID, NAME, CONTACT_FIRST_NAME, CONTACT_LAST_NAME, WHATSAPP, WHATSAPP_2, EMAIL "
						+ "FROM REPLENISHMENT_SUPPLIERS ORDER BY UPPER(NAME), ID");
				ResultSet rs = ps.executeQuery()) {
			while (rs.next()) {
				ReplenishmentSupplier supplier = new ReplenishmentSupplier();
				supplier.id = rs.getString(1);
				supplier.name = rs.getString(2);
				supplier.contactFirstName = rs.getString(3);
				supplier.contactLastName = rs.getString(4);
				supplier.whatsapp = rs.getString(5);
				supplier.whatsapp2 = rs.getString(6);
				supplier.email = rs.getString(7);
				result.add(supplier);
			}
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
		return result;
	}

	public void saveSupplier(ReplenishmentSupplier supplier) throws BasicException {
		if (supplier.name == null || supplier.name.isBlank() || supplier.contactFirstName == null
				|| supplier.contactFirstName.isBlank() || supplier.contactLastName == null
				|| supplier.contactLastName.isBlank())
			throw new BasicException("Supplier name and contact are required");
		boolean insert = supplier.id == null;
		if (insert)
			supplier.id = UUID.randomUUID().toString();
		String sql = insert
				? "INSERT INTO REPLENISHMENT_SUPPLIERS (NAME, CONTACT_FIRST_NAME, CONTACT_LAST_NAME, WHATSAPP, WHATSAPP_2, EMAIL, ID) VALUES (?,?,?,?,?,?,?)"
				: "UPDATE REPLENISHMENT_SUPPLIERS SET NAME=?, CONTACT_FIRST_NAME=?, CONTACT_LAST_NAME=?, WHATSAPP=?, WHATSAPP_2=?, EMAIL=? WHERE ID=?";
		try (PreparedStatement ps = connection().prepareStatement(sql)) {
			ps.setString(1, supplier.name.trim());
			ps.setString(2, supplier.contactFirstName.trim());
			ps.setString(3, supplier.contactLastName.trim());
			ps.setString(4, supplier.whatsapp == null ? null : supplier.whatsapp.trim());
			ps.setString(5, supplier.whatsapp2 == null ? null : supplier.whatsapp2.trim());
			ps.setString(6, supplier.email == null ? null : supplier.email.trim());
			ps.setString(7, supplier.id);
			if (ps.executeUpdate() != 1)
				throw new BasicException("Supplier no longer exists");
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	/**
	 * Unassign requests before removing a contact, leaving their history intact.
	 */
	public void deleteSupplier(String id, String user) throws BasicException {
		Connection c;
		try {
			c = connection();
			boolean autoCommit = c.getAutoCommit();
			try {
				c.setAutoCommit(false);
				try (PreparedStatement unassign = c.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET "
						+ "SUPPLIER_ID=NULL, UPDATED_AT=?, UPDATED_BY=? WHERE SUPPLIER_ID=?");
						PreparedStatement delete = c
								.prepareStatement("DELETE FROM REPLENISHMENT_SUPPLIERS WHERE ID=?")) {
					unassign.setTimestamp(1, new Timestamp(System.currentTimeMillis()));
					unassign.setString(2, user);
					unassign.setString(3, id);
					unassign.executeUpdate();
					delete.setString(1, id);
					if (delete.executeUpdate() != 1)
						throw new SQLException("Supplier no longer exists");
				}
				c.commit();
			} catch (SQLException | RuntimeException failure) {
				c.rollback();
				throw failure;
			} finally {
				c.setAutoCommit(autoCommit);
			}
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	/**
	 * Change only pending selected entries, without affecting their customer or
	 * status.
	 */
	public void assignSupplier(List<String> ids, String supplierId, String user) throws BasicException {
		if (ids.isEmpty())
			return;
		Connection c;
		try {
			c = connection();
			boolean autoCommit = c.getAutoCommit();
			try {
				c.setAutoCommit(false);
				try (PreparedStatement ps = c.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET SUPPLIER_ID=?, "
						+ "UPDATED_AT=?, UPDATED_BY=? WHERE ID=? AND STATUS='PENDING'")) {
					Timestamp now = new Timestamp(System.currentTimeMillis());
					for (String id : ids) {
						ps.setString(1, supplierId);
						ps.setTimestamp(2, now);
						ps.setString(3, user);
						ps.setString(4, id);
						if (ps.executeUpdate() != 1)
							throw new SQLException("Selected request is no longer pending");
					}
				}
				c.commit();
			} catch (SQLException | RuntimeException failure) {
				c.rollback();
				throw failure;
			} finally {
				c.setAutoCommit(autoCommit);
			}
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	/**
	 * Mark the included pending requests as ordered; other statuses are untouched.
	 */
	public void markExportedPending(List<ReplenishmentEntry> exported, String user) throws BasicException {
		if (exported.isEmpty())
			return;
		Connection c;
		try {
			c = connection();
			boolean autoCommit = c.getAutoCommit();
			try {
				c.setAutoCommit(false);
				try (PreparedStatement ps = c.prepareStatement("UPDATE REPLENISHMENT_ENTRIES "
						+ "SET STATUS='ORDERED', UPDATED_AT=?, UPDATED_BY=? WHERE ID=? AND STATUS='PENDING'")) {
					Timestamp now = new Timestamp(System.currentTimeMillis());
					for (ReplenishmentEntry entry : exported) {
						if (!"PENDING".equals(entry.status))
							continue;
						ps.setTimestamp(1, now);
						ps.setString(2, user);
						ps.setString(3, entry.id);
						ps.executeUpdate();
					}
				}
				c.commit();
			} catch (SQLException | RuntimeException failure) {
				c.rollback();
				throw failure;
			} finally {
				c.setAutoCommit(autoCommit);
			}
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	public ReplenishmentEntry add(ReplenishmentEntry e) throws BasicException {
		validateQuantity(e.quantity);
		if (e.id == null)
			e.id = UUID.randomUUID().toString();
		e.status = "PENDING";
		e.createdAt = new Date();
		e.updatedAt = e.createdAt;
		e.updatedBy = e.createdBy;
		e.openProductId = e.productId;
		Connection c;
		try {
			c = connection();
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
		try {
			c.setAutoCommit(false);
			if (e.productId != null && e.customerId == null) {
				try (PreparedStatement find = c
						.prepareStatement("SELECT * FROM REPLENISHMENT_ENTRIES WHERE OPEN_UNIQUE_KEY = ? FOR UPDATE")) {
					find.setString(1, openKey(e.productId, e.customerId, e.id));
					try (ResultSet rs = find.executeQuery()) {
						if (rs.next()) {
							throw new BasicException(STORE_REPLENISHMENT_EXISTS);
						}
					}
				}
			}
			insert(c, e);
			c.commit();
			return e;
		} catch (BasicException ex) {
			try {
				c.rollback();
			} catch (SQLException ignored) {
			}
			throw ex;
		} catch (SQLException ex) {
			try {
				c.rollback();
			} catch (SQLException ignored) {
			}
			throw new BasicException(ex);
		} finally {
			try {
				c.setAutoCommit(true);
			} catch (SQLException ignored) {
			}
		}
	}

	/**
	 * Record an external notification, never send a message or change order status.
	 */
	public void setCustomerNotified(ReplenishmentEntry expected, boolean notified, String user) throws BasicException {
		if (!"RECEIVED".equals(expected.status) || expected.customerId == null || user == null || user.isBlank()
				|| notified == (expected.notifiedAt != null))
			throw new BasicException("Replenishment.NotificationChanged");
		try (PreparedStatement ps = connection().prepareStatement(
				"UPDATE REPLENISHMENT_ENTRIES SET NOTIFIED_AT=?, NOTIFIED_BY=?, UPDATED_AT=?, UPDATED_BY=? "
						+ "WHERE ID=? AND STATUS='RECEIVED' AND CUSTOMER_ID=? AND UPDATED_AT=? AND "
						+ (notified ? "NOTIFIED_AT IS NULL" : "NOTIFIED_AT=?"))) {
			Timestamp now = new Timestamp(Math.max(System.currentTimeMillis(), expected.updatedAt.getTime() + 1));
			ps.setTimestamp(1, notified ? now : null);
			ps.setString(2, notified ? user : null);
			ps.setTimestamp(3, now);
			ps.setString(4, user);
			ps.setString(5, expected.id);
			ps.setString(6, expected.customerId);
			ps.setTimestamp(7, timestamp(expected.updatedAt));
			if (!notified)
				ps.setTimestamp(8, timestamp(expected.notifiedAt));
			if (ps.executeUpdate() != 1)
				throw new BasicException("Replenishment.NotificationChanged");
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	/**
	 * Exact receipt scope, reread to avoid displaying stale contact/status data.
	 */
	public List<ReplenishmentEntry> receivedCustomerOrders(List<String> ids) throws BasicException {
		List<ReplenishmentEntry> result = new ArrayList<>();
		try {
			for (String id : ids) {
				ReplenishmentEntry entry = get(id);
				if (entry != null && "RECEIVED".equals(entry.status) && entry.customerId != null)
					result.add(entry);
			}
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
		return result;
	}

	/**
	 * One customer confirmation is all-or-nothing, including stale-write guards.
	 */
	public void notifyCustomerOrders(List<ReplenishmentEntry> entries, String user) throws BasicException {
		if (entries.isEmpty())
			return;
		String customer = entries.get(0).customerId;
		new com.openbravo.data.loader.Transaction<Void>(session) {
			@Override
			public Void transact() throws BasicException {
				for (ReplenishmentEntry entry : entries) {
					if (customer == null || !customer.equals(entry.customerId))
						throw new BasicException("Replenishment.NotificationChanged");
					setCustomerNotified(entry, true, user);
				}
				return null;
			}
		}.execute();
	}

	// Status is validated against the fixed enum before constructing this
	// expression.
	// Put these assignments before CUSTOMER_ID: MySQL evaluates SET from left to
	// right.
	private String notificationAssignments(String status, boolean changeCustomer) {
		String keep = "'" + status + "' IN ('RECEIVED','DELIVERED')" + (changeCustomer ? " AND ?=CUSTOMER_ID" : "");
		return "NOTIFIED_AT=CASE WHEN " + keep + " THEN NOTIFIED_AT ELSE NULL END, " + "NOTIFIED_BY=CASE WHEN " + keep
				+ " THEN NOTIFIED_BY ELSE NULL END, ";
	}

	public void updateStatus(String id, String status, String user) throws BasicException {
		if (!isValidStatus(status))
			throw new BasicException("Invalid replenishment status");
		try (PreparedStatement ps = connection().prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET "
				+ notificationAssignments(status, false)
				+ "RECEIVED_AT=CASE WHEN ?='RECEIVED' AND STATUS<>'RECEIVED' THEN ? WHEN ? NOT IN ('RECEIVED', 'DELIVERED') THEN NULL ELSE RECEIVED_AT END, STATUS=?, OPEN_PRODUCT_ID=CASE WHEN ? IN ('RECEIVED', 'DELIVERED') THEN NULL ELSE PRODUCT_ID END, OPEN_UNIQUE_KEY=CASE WHEN ? IN ('RECEIVED', 'DELIVERED') THEN ? ELSE "
				+ openKeyExpression()
				+ " END, UPDATED_AT=?, UPDATED_BY=? WHERE ID=? AND (? <> 'DELIVERED' OR (CUSTOMER_ID IS NOT NULL AND STATUS='RECEIVED'))")) {
			ps.setString(1, status);
			Timestamp now = new Timestamp(System.currentTimeMillis());
			ps.setTimestamp(2, now);
			ps.setString(3, status);
			ps.setString(4, status);
			ps.setString(5, status);
			ps.setString(6, status);
			ps.setString(7, "I:" + id);
			ps.setTimestamp(8, now);
			ps.setString(9, user);
			ps.setString(10, id);
			ps.setString(11, status);
			if (ps.executeUpdate() == 0 && "DELIVERED".equals(status))
				throw new BasicException("Only customer orders can be delivered");
		} catch (SQLException e) {
			throw new BasicException(e);
		}
	}

	/**
	 * Apply a status to every selected request, or leave every request unchanged.
	 */
	public void updateStatuses(List<String> ids, String status, String user) throws BasicException {
		if (!isValidStatus(status))
			throw new BasicException("Invalid replenishment status");
		if (ids.isEmpty())
			return;
		Connection c;
		try {
			c = connection();
			boolean autoCommit = c.getAutoCommit();
			try {
				c.setAutoCommit(false);
				try (PreparedStatement ps = c.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET "
						+ notificationAssignments(status, false)
						+ "RECEIVED_AT=CASE WHEN ?='RECEIVED' AND STATUS<>'RECEIVED' THEN ? WHEN ? NOT IN ('RECEIVED', 'DELIVERED') THEN NULL ELSE RECEIVED_AT END, STATUS=?, OPEN_PRODUCT_ID=CASE WHEN ? IN ('RECEIVED', 'DELIVERED') THEN NULL ELSE PRODUCT_ID END, OPEN_UNIQUE_KEY=CASE WHEN ? IN ('RECEIVED', 'DELIVERED') THEN ? ELSE "
						+ openKeyExpression()
						+ " END, UPDATED_AT=?, UPDATED_BY=? WHERE ID=? AND (? <> 'DELIVERED' OR (CUSTOMER_ID IS NOT NULL AND STATUS='RECEIVED'))")) {
					Timestamp now = new Timestamp(System.currentTimeMillis());
					for (String id : ids) {
						ps.setString(1, status);
						ps.setTimestamp(2, now);
						ps.setString(3, status);
						ps.setString(4, status);
						ps.setString(5, status);
						ps.setString(6, status);
						ps.setString(7, "I:" + id);
						ps.setTimestamp(8, now);
						ps.setString(9, user);
						ps.setString(10, id);
						ps.setString(11, status);
						if (ps.executeUpdate() != 1)
							throw new SQLException("Selected request changed or is no longer eligible");
					}
				}
				c.commit();
			} catch (SQLException | RuntimeException failure) {
				try {
					c.rollback();
				} catch (SQLException rollbackFailure) {
					failure.addSuppressed(rollbackFailure);
				}
				throw failure;
			} finally {
				c.setAutoCommit(autoCommit);
			}
		} catch (SQLException e) {
			throw new BasicException(e);
		}
	}

	public void deleteAll(List<String> ids) throws BasicException {
		if (ids.isEmpty())
			return;
		try {
			Connection c = connection();
			boolean autoCommit = c.getAutoCommit();
			try {
				c.setAutoCommit(false);
				try (PreparedStatement ps = c.prepareStatement("DELETE FROM REPLENISHMENT_ENTRIES WHERE ID=?")) {
					for (String id : ids) {
						ps.setString(1, id);
						if (ps.executeUpdate() != 1)
							throw new SQLException("Selected request no longer exists");
					}
				}
				c.commit();
			} catch (SQLException | RuntimeException failure) {
				try {
					c.rollback();
				} catch (SQLException rollbackFailure) {
					failure.addSuppressed(rollbackFailure);
				}
				throw failure;
			} finally {
				c.setAutoCommit(autoCommit);
			}
		} catch (SQLException e) {
			throw new BasicException(e);
		}
	}

	public void update(ReplenishmentEntry e, String user, String expectedStatus) throws BasicException {
		validateQuantity(e.quantity);
		if (!isValidStatus(e.status) || ("DELIVERED".equals(e.status) && e.customerId == null))
			throw new BasicException("Only customer orders can be delivered");
		try (PreparedStatement ps = connection().prepareStatement(
				"UPDATE REPLENISHMENT_ENTRIES SET PRODUCT_ID=?, PRODUCT_REFERENCE=?, PRODUCT_NAME=?, PRODUCT_EAN=?, MANUAL_DESCRIPTION=?, MANUAL_EAN=?, NOTE=?, "
						+ notificationAssignments(e.status, true)
						+ "CUSTOMER_ID=?, CUSTOMER_NAME=?, RECEIVED_AT=CASE WHEN ?='RECEIVED' AND STATUS<>'RECEIVED' THEN ? WHEN ? NOT IN ('RECEIVED', 'DELIVERED') THEN NULL ELSE RECEIVED_AT END, STATUS=?, OPEN_PRODUCT_ID=CASE WHEN ? IN ('RECEIVED', 'DELIVERED') THEN NULL ELSE PRODUCT_ID END, OPEN_UNIQUE_KEY=?, UPDATED_AT=?, UPDATED_BY=?, QUANTITY=? WHERE ID=? AND (? <> 'DELIVERED' OR (CUSTOMER_ID IS NOT NULL AND STATUS='RECEIVED')) AND UPDATED_AT=? AND STATUS=?")) {
			ps.setString(1, e.productId);
			ps.setString(2, e.reference);
			ps.setString(3, e.name);
			ps.setString(4, e.ean);
			ps.setString(5, e.manualDescription);
			ps.setString(6, e.manualEan);
			ps.setString(7, e.note);
			ps.setString(8, e.customerId);
			ps.setString(9, e.customerId);
			ps.setString(10, e.customerId);
			ps.setString(11, e.customerName);
			ps.setString(12, e.status);
			Timestamp now = new Timestamp(System.currentTimeMillis());
			ps.setTimestamp(13, now);
			ps.setString(14, e.status);
			ps.setString(15, e.status);
			ps.setString(16, e.status);
			ps.setString(17,
					"RECEIVED".equals(e.status) || "DELIVERED".equals(e.status) || e.productId == null
							? "I:" + e.id
							: openKey(e.productId, e.customerId, e.id));
			ps.setTimestamp(18, now);
			ps.setString(19, user);
			ps.setInt(20, e.quantity);
			ps.setString(21, e.id);
			ps.setString(22, e.status);
			ps.setTimestamp(23, timestamp(e.updatedAt));
			ps.setString(24, expectedStatus);
			if (ps.executeUpdate() != 1)
				throw new BasicException("Selected request changed; reload before saving");
			e.updatedAt = now;
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	/**
	 * Saved requests keep their product and status; only customer and note can be
	 * edited here.
	 */
	public void updateDetails(String id, String note, String customerId, String customerName, String user)
			throws BasicException {
		try (PreparedStatement ps = connection().prepareStatement(
				"UPDATE REPLENISHMENT_ENTRIES SET NOTIFIED_AT=CASE WHEN ?=CUSTOMER_ID THEN NOTIFIED_AT ELSE NULL END, "
						+ "NOTIFIED_BY=CASE WHEN ?=CUSTOMER_ID THEN NOTIFIED_BY ELSE NULL END, "
						+ "NOTE=?, CUSTOMER_ID=?, CUSTOMER_NAME=?, UPDATED_AT=?, UPDATED_BY=? WHERE ID=? AND (STATUS <> 'DELIVERED' OR ? IS NOT NULL)")) {
			ps.setString(1, customerId);
			ps.setString(2, customerId);
			ps.setString(3, note);
			ps.setString(4, customerId);
			ps.setString(5, customerName);
			ps.setTimestamp(6, new Timestamp(System.currentTimeMillis()));
			ps.setString(7, user);
			ps.setString(8, id);
			ps.setString(9, customerId);
			if (ps.executeUpdate() == 0)
				throw new BasicException("Cannot remove the customer from a delivered order");
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	/**
	 * Save the editable fields of an existing request without changing its product.
	 */
	public void updateDetailsAndStatus(String id, String note, String customerId, String customerName, String status,
			String user) throws BasicException {
		updateDetailsSupplierAndStatus(id, note, customerId, customerName, null, status, user, false);
	}

	public void updateDetailsAndStatus(String id, String note, String customerId, String customerName, String status,
			String user, Date expectedUpdatedAt, String expectedStatus) throws BasicException {
		updateDetailsSupplierAndStatus(id, note, customerId, customerName, null, status, user, false, expectedUpdatedAt,
				expectedStatus);
	}

	public void updateDetailsSupplierAndStatus(String id, String note, String customerId, String customerName,
			String supplierId, String status, String user) throws BasicException {
		updateDetailsSupplierAndStatus(id, note, customerId, customerName, supplierId, status, user, true);
	}

	public void updateDetailsSupplierAndStatus(String id, String note, String customerId, String customerName,
			String supplierId, String status, String user, Date expectedUpdatedAt, String expectedStatus)
			throws BasicException {
		updateDetailsSupplierAndStatus(id, note, customerId, customerName, supplierId, status, user, true,
				expectedUpdatedAt, expectedStatus);
	}

	private void updateDetailsSupplierAndStatus(String id, String note, String customerId, String customerName,
			String supplierId, String status, String user, boolean changeSupplier) throws BasicException {
		try {
			var expected = get(id);
			if (expected == null)
				throw new BasicException("Selected request changed; reload before saving");
			updateDetailsSupplierAndStatus(id, note, customerId, customerName, supplierId, status, user, changeSupplier,
					expected.updatedAt, expected.status);
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	private void updateDetailsSupplierAndStatus(String id, String note, String customerId, String customerName,
			String supplierId, String status, String user, boolean changeSupplier, Date expectedUpdatedAt,
			String expectedStatus) throws BasicException {
		updateDetailsSupplierAndStatus(id, note, customerId, customerName, supplierId, status, user, changeSupplier,
				expectedUpdatedAt, expectedStatus, null);
	}

	public void updateDetailsAndStatus(String id, String note, String customerId, String customerName, String status,
			String user, Date expectedUpdatedAt, String expectedStatus, int quantity) throws BasicException {
		updateDetailsSupplierAndStatus(id, note, customerId, customerName, null, status, user, false, expectedUpdatedAt,
				expectedStatus, quantity);
	}

	public void updateDetailsSupplierAndStatus(String id, String note, String customerId, String customerName,
			String supplierId, String status, String user, Date expectedUpdatedAt, String expectedStatus, int quantity)
			throws BasicException {
		updateDetailsSupplierAndStatus(id, note, customerId, customerName, supplierId, status, user, true,
				expectedUpdatedAt, expectedStatus, quantity);
	}

	private void updateDetailsSupplierAndStatus(String id, String note, String customerId, String customerName,
			String supplierId, String status, String user, boolean changeSupplier, Date expectedUpdatedAt,
			String expectedStatus, Integer quantity) throws BasicException {
		if (quantity != null)
			validateQuantity(quantity);
		if (!isValidStatus(status) || ("DELIVERED".equals(status) && customerId == null))
			throw new BasicException("Invalid customer order status");
		try (PreparedStatement ps = connection().prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET "
				+ notificationAssignments(status, true) + (quantity == null ? "" : "QUANTITY=?, ")
				+ "NOTE=?, CUSTOMER_ID=?, CUSTOMER_NAME=?, " + (changeSupplier ? "SUPPLIER_ID=?, " : "")
				+ "RECEIVED_AT=CASE WHEN ?='RECEIVED' AND STATUS<>'RECEIVED' THEN ? WHEN ? NOT IN ('RECEIVED', 'DELIVERED') THEN NULL ELSE RECEIVED_AT END, STATUS=?, OPEN_PRODUCT_ID=CASE WHEN ? IN ('RECEIVED', 'DELIVERED') THEN NULL ELSE PRODUCT_ID END, OPEN_UNIQUE_KEY=CASE WHEN ? IN ('RECEIVED', 'DELIVERED') THEN ? ELSE "
				+ openKeyExpression()
				+ " END, UPDATED_AT=?, UPDATED_BY=? WHERE ID=? AND (? <> 'DELIVERED' OR STATUS IN ('RECEIVED', 'DELIVERED')) AND UPDATED_AT=? AND STATUS=?")) {
			int param = 1;
			ps.setString(param++, customerId);
			ps.setString(param++, customerId);
			if (quantity != null)
				ps.setInt(param++, quantity);
			ps.setString(param++, note);
			ps.setString(param++, customerId);
			ps.setString(param++, customerName);
			if (changeSupplier)
				ps.setString(param++, supplierId);
			ps.setString(param++, status);
			Timestamp now = new Timestamp(System.currentTimeMillis());
			ps.setTimestamp(param++, now);
			ps.setString(param++, status);
			ps.setString(param++, status);
			ps.setString(param++, status);
			ps.setString(param++, status);
			ps.setString(param++, "I:" + id);
			ps.setTimestamp(param++, now);
			ps.setString(param++, user);
			ps.setString(param++, id);
			ps.setString(param++, status);
			ps.setTimestamp(param++, timestamp(expectedUpdatedAt));
			ps.setString(param, expectedStatus);
			if (ps.executeUpdate() == 0)
				throw new BasicException("Invalid customer order status");
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	private static Timestamp timestamp(Date date) throws BasicException {
		if (date == null)
			throw new BasicException("Missing request version; reload before saving");
		return date instanceof Timestamp value ? value : new Timestamp(date.getTime());
	}

	public void delete(String id) throws BasicException {
		if (id == null)
			return;
		try (PreparedStatement ps = connection().prepareStatement("DELETE FROM REPLENISHMENT_ENTRIES WHERE ID=?")) {
			ps.setString(1, id);
			ps.executeUpdate();
		} catch (SQLException ex) {
			throw new BasicException(ex);
		}
	}

	private void insert(Connection c, ReplenishmentEntry e) throws SQLException {
		String sql = "INSERT INTO REPLENISHMENT_ENTRIES (ID,PRODUCT_ID,PRODUCT_REFERENCE,PRODUCT_NAME,PRODUCT_EAN,VARIANT_SIZE,VARIANT_COLOUR,MANUAL_DESCRIPTION,MANUAL_EAN,NOTE,CUSTOMER_ID,CUSTOMER_NAME,STATUS,RECEIVED_AT,OPEN_PRODUCT_ID,CREATED_AT,UPDATED_AT,CREATED_BY,UPDATED_BY,OPEN_UNIQUE_KEY,QUANTITY) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
		try (PreparedStatement ps = c.prepareStatement(sql)) {
			String[] values = {e.id, e.productId, e.reference, e.name, e.ean, e.size, e.colour, e.manualDescription,
					e.manualEan, e.note, e.customerId, e.customerName, e.status, e.openProductId, e.createdBy,
					e.updatedBy};
			for (int i = 0; i < 13; i++)
				ps.setString(i + 1, values[i]);
			ps.setTimestamp(14, e.receivedAt == null ? null : new Timestamp(e.receivedAt.getTime()));
			ps.setString(15, e.openProductId);
			ps.setTimestamp(16, new Timestamp(e.createdAt.getTime()));
			ps.setTimestamp(17, new Timestamp(e.updatedAt.getTime()));
			ps.setString(18, e.createdBy);
			ps.setString(19, e.updatedBy);
			ps.setString(20, openKey(e.productId, e.customerId, e.id));
			ps.setInt(21, e.quantity);
			ps.executeUpdate();
		}
	}
	private ReplenishmentEntry get(String id) throws SQLException {
		try (PreparedStatement ps = connection().prepareStatement(
				"SELECT R.*, P.NAME AS CREATOR_NAME, N.NAME AS NOTIFIER_NAME, CU.PHONE AS CUSTOMER_PHONE, C.BRAND AS CATALOGUE_BRAND, C.FAMILY AS CATALOGUE_FAMILY "
						+ "FROM REPLENISHMENT_ENTRIES R LEFT JOIN PRODUCTS C ON C.ID = R.PRODUCT_ID "
						+ "LEFT JOIN PEOPLE P ON P.ID = R.CREATED_BY " + "LEFT JOIN PEOPLE N ON N.ID = R.NOTIFIED_BY "
						+ "LEFT JOIN CUSTOMERS CU ON CU.ID = R.CUSTOMER_ID WHERE R.ID=?")) {
			ps.setString(1, id);
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? read(rs, true) : null;
			}
		}
	}
	private ReplenishmentEntry read(ResultSet r, boolean catalogue) throws SQLException {
		ReplenishmentEntry e = new ReplenishmentEntry();
		e.id = r.getString("ID");
		e.quantity = r.getInt("QUANTITY");
		e.productId = r.getString("PRODUCT_ID");
		e.reference = r.getString("PRODUCT_REFERENCE");
		e.name = r.getString("PRODUCT_NAME");
		e.ean = r.getString("PRODUCT_EAN");
		e.size = r.getString("VARIANT_SIZE");
		e.colour = r.getString("VARIANT_COLOUR");
		e.manualDescription = r.getString("MANUAL_DESCRIPTION");
		e.manualEan = r.getString("MANUAL_EAN");
		e.note = r.getString("NOTE");
		e.customerId = r.getString("CUSTOMER_ID");
		e.customerName = r.getString("CUSTOMER_NAME");
		e.customerPhone = r.getString("CUSTOMER_PHONE");
		e.status = r.getString("STATUS");
		e.receivedAt = r.getTimestamp("RECEIVED_AT");
		e.notifiedAt = r.getTimestamp("NOTIFIED_AT");
		e.notifiedBy = r.getString("NOTIFIED_BY");
		e.notifierName = r.getString("NOTIFIER_NAME");
		e.createdAt = r.getTimestamp("CREATED_AT");
		e.updatedAt = r.getTimestamp("UPDATED_AT");
		e.createdBy = r.getString("CREATED_BY");
		e.creatorName = r.getString("CREATOR_NAME");
		e.updatedBy = r.getString("UPDATED_BY");
		e.supplierId = r.getString("SUPPLIER_ID");
		if (catalogue) {
			e.brand = r.getString("CATALOGUE_BRAND");
			e.family = r.getString("CATALOGUE_FAMILY");
		}
		return e;
	}
	private Connection connection() throws SQLException {
		return session.getConnection();
	}
	private String openKeyExpression() throws SQLException {
		return connection().getMetaData().getDatabaseProductName().equalsIgnoreCase("MySQL")
				? "CASE WHEN PRODUCT_ID IS NULL OR CUSTOMER_ID IS NOT NULL OR STATUS IN ('RECEIVED', 'DELIVERED') THEN CONCAT('I:', ID) ELSE CONCAT('P:R:', PRODUCT_ID) END"
				: "CASE WHEN PRODUCT_ID IS NULL OR CUSTOMER_ID IS NOT NULL OR STATUS IN ('RECEIVED', 'DELIVERED') THEN 'I:' || ID ELSE 'P:R:' || PRODUCT_ID END";
	}

	private String openKey(String productId, String customerId, String id) {
		return productId != null && customerId == null ? "P:R:" + productId : "I:" + id;
	}

	private boolean isValidStatus(String status) {
		return "PENDING".equals(status) || "ORDERED".equals(status) || "RECEIVED".equals(status)
				|| "DELIVERED".equals(status);
	}

	private static void validateQuantity(int quantity) throws BasicException {
		if (quantity < 1)
			throw new BasicException("Replenishment.InvalidQuantity");
	}
}
