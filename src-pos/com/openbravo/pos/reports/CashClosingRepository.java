package com.openbravo.pos.reports;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Database boundary for cash/session closing totals. */
public final class CashClosingRepository {

	private static final String CLOSINGS_SQL = "SELECT C.MONEY, C.HOST, C.HOSTSEQUENCE, C.DATESTART, C.DATEEND, "
			+ "COUNT(DISTINCT T.ID), "
			+ "COALESCE(SUM(CASE WHEN T.ID IS NOT NULL AND P.TOTAL > 0 THEN P.TOTAL ELSE 0 END), 0), "
			+ "COALESCE(SUM(CASE WHEN T.ID IS NOT NULL AND P.TOTAL < 0 THEN P.TOTAL ELSE 0 END), 0) "
			+ "FROM CLOSEDCASH C " + "LEFT JOIN RECEIPTS R ON R.MONEY = C.MONEY "
			+ "LEFT JOIN TICKETS T ON T.ID = R.ID AND T.TICKETTYPE IN (0, 1) "
			+ "LEFT JOIN PAYMENTS P ON P.RECEIPT = R.ID "
			+ "AND P.PAYMENT NOT IN ('paperin', 'paperout', 'cashin', 'cashout') "
			+ "WHERE (C.DATEEND >= ? AND C.DATEEND < ?) OR C.DATEEND IS NULL "
			+ "GROUP BY C.MONEY, C.HOST, C.HOSTSEQUENCE, C.DATESTART, C.DATEEND "
			+ "ORDER BY CASE WHEN C.DATEEND IS NULL THEN 0 ELSE 1 END, C.DATEEND DESC, C.DATESTART DESC, C.HOST";

	public List<CashClosingRow> load(Connection connection, SalesSummaryParameters parameters) throws SQLException {
		List<CashClosingRow> rows = new ArrayList<CashClosingRow>();
		try (PreparedStatement statement = connection.prepareStatement(CLOSINGS_SQL)) {
			statement.setTimestamp(1, timestamp(parameters.getStartInclusive()));
			statement.setTimestamp(2, timestamp(parameters.getEndExclusive()));
			try (ResultSet result = statement.executeQuery()) {
				while (result.next()) {
					rows.add(new CashClosingRow(result.getString(1), result.getString(2), result.getInt(3),
							result.getTimestamp(4), result.getTimestamp(5), result.getInt(6), result.getDouble(7),
							result.getDouble(8)));
				}
			}
		}
		loadMethods(connection, parameters, rows);
		return rows;
	}

	private void loadMethods(Connection connection, SalesSummaryParameters parameters, List<CashClosingRow> rows)
			throws SQLException {
		java.util.Map<String, CashClosingRow> sessions = new java.util.HashMap<>();
		for (CashClosingRow row : rows) {
			sessions.put(row.getMoney(), row);
		}
		String sql = "SELECT C.MONEY, P.PAYMENT, SUM(P.TOTAL) FROM CLOSEDCASH C "
				+ "JOIN RECEIPTS R ON R.MONEY = C.MONEY JOIN PAYMENTS P ON P.RECEIPT = R.ID "
				+ "JOIN TICKETS T ON T.ID = R.ID AND T.TICKETTYPE IN (0, 1) "
				+ "WHERE ((C.DATEEND >= ? AND C.DATEEND < ?) OR C.DATEEND IS NULL) "
				+ "AND P.PAYMENT NOT IN ('paperin', 'paperout', 'cashin', 'cashout') GROUP BY C.MONEY, P.PAYMENT";
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			statement.setTimestamp(1, timestamp(parameters.getStartInclusive()));
			statement.setTimestamp(2, timestamp(parameters.getEndExclusive()));
			try (ResultSet result = statement.executeQuery()) {
				while (result.next()) {
					CashClosingRow row = sessions.get(result.getString(1));
					// An open session can be created while these read-only queries run.
					if (row != null)
						row.addPayment(result.getString(2), result.getDouble(3));
				}
			}
		}
	}

	public List<String> loadTills(Connection connection) throws SQLException {
		List<String> tills = new ArrayList<>();
		try (PreparedStatement statement = connection
				.prepareStatement("SELECT DISTINCT HOST FROM CLOSEDCASH ORDER BY HOST");
				ResultSet result = statement.executeQuery()) {
			while (result.next()) {
				tills.add(result.getString(1));
			}
		}
		return tills;
	}

	private static Timestamp timestamp(Date value) {
		return new Timestamp(value.getTime());
	}

	record Receipt(int number, int type, Date date, double total) {
	}

	List<Receipt> loadReceipts(Connection connection, String money) throws SQLException {
		List<Receipt> receipts = new ArrayList<>();
		try (PreparedStatement query = connection.prepareStatement(
				"SELECT T.TICKETID, T.TICKETTYPE, R.DATENEW, COALESCE(SUM(P.TOTAL), 0) FROM RECEIPTS R "
						+ "JOIN TICKETS T ON T.ID = R.ID LEFT JOIN PAYMENTS P ON P.RECEIPT = R.ID "
						+ "AND P.PAYMENT NOT IN ('paperin', 'paperout', 'cashin', 'cashout') WHERE R.MONEY = ? AND T.TICKETTYPE IN (0, 1) "
						+ "GROUP BY T.TICKETID, T.TICKETTYPE, R.DATENEW ORDER BY R.DATENEW DESC, T.TICKETID DESC")) {
			query.setString(1, money);
			try (ResultSet rows = query.executeQuery()) {
				while (rows.next())
					receipts.add(new Receipt(rows.getInt(1), rows.getInt(2), rows.getTimestamp(3), rows.getDouble(4)));
			}
		}
		return receipts;
	}
}
