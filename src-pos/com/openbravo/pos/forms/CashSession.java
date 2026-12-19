package com.openbravo.pos.forms;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.data.loader.Transaction;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Date;
import java.util.UUID;

/**
 * Till session lifecycle. Writers hold the terminal row until their receipt
 * commits.
 */
public final class CashSession {

	public static final class ChangedException extends BasicException {
		private ChangedException() {
			super(AppLocal.getIntString("message.cashsessionchanged"));
		}
	}

	private final String id;
	private final int sequence;
	private final Date start;
	private final Date operationTime;

	private CashSession(String id, int sequence, Date start) {
		this(id, sequence, start, null);
	}

	private CashSession(String id, int sequence, Date start, Date operationTime) {
		this.id = id;
		this.sequence = sequence;
		this.start = start;
		this.operationTime = operationTime;
	}

	public String getId() {
		return id;
	}

	public Date getOperationTime() {
		return operationTime == null ? null : new Date(operationTime.getTime());
	}

	public void applyTo(AppView app) {
		app.setActiveCash(id, sequence, start, null);
	}

	/** Read only: a missing, closed or foreign session is not an active session. */
	public static CashSession find(Session session, String terminal) throws BasicException {
		try (PreparedStatement query = session.getConnection()
				.prepareStatement("SELECT C.MONEY, C.HOSTSEQUENCE, C.DATESTART FROM TERMINALS T JOIN CLOSEDCASH C "
						+ "ON T.ACTIVE_CASH = C.MONEY WHERE T.ID = ? AND C.HOST = T.ID AND C.DATEEND IS NULL")) {
			query.setString(1, terminal);
			try (ResultSet result = query.executeQuery()) {
				return result.next()
						? new CashSession(result.getString(1), result.getInt(2), result.getTimestamp(3))
						: null;
			}
		} catch (SQLException e) {
			throw new BasicException("Cannot read active till session", e);
		}
	}

	/**
	 * Must run in the same transaction as the first operation, never on a read
	 * path.
	 */
	static CashSession require(Session session, String terminal) throws BasicException {
		return require(session, terminal, null);
	}

	static CashSession require(Session session, String terminal, String expectedId) throws BasicException {
		lockTerminal(session, terminal);
		CashSession active = find(session, terminal);
		if (expectedId != null && (active == null || !expectedId.equals(active.id))) {
			throw new ChangedException();
		}
		try {
			Connection connection = session.getConnection();
			Date operationTime = new Date();
			int next;
			try (PreparedStatement query = connection
					.prepareStatement("SELECT MAX(HOSTSEQUENCE), MAX(DATEEND) FROM CLOSEDCASH WHERE HOST = ?")) {
				query.setString(1, terminal);
				try (ResultSet result = query.executeQuery()) {
					result.next();
					next = result.getInt(1) + 1;
					Date lastClose = result.getTimestamp(2);
					// Time is assigned under the lock, not when a dialog was confirmed.
					// MySQL can round a whole-second DATEEND up; clamp to the persisted
					// boundary so a fresh operation is never rejected or backdated.
					if (lastClose != null && operationTime.before(lastClose)) {
						operationTime = new Date(lastClose.getTime());
					}
				}
			}
			if (active != null) {
				return new CashSession(active.id, active.sequence, active.start, operationTime);
			}
			CashSession created = new CashSession(UUID.randomUUID().toString(), next, operationTime, operationTime);
			try (PreparedStatement insert = connection.prepareStatement(
					"INSERT INTO CLOSEDCASH (MONEY, HOST, HOSTSEQUENCE, DATESTART, DATEEND) VALUES (?, ?, ?, ?, NULL)")) {
				insert.setString(1, created.id);
				insert.setString(2, terminal);
				insert.setInt(3, next);
				insert.setTimestamp(4, new Timestamp(operationTime.getTime()));
				insert.executeUpdate();
			}
			TerminalConfiguration.setActiveCash(session, terminal, created.id);
			return created;
		} catch (SQLException e) {
			throw new BasicException("Cannot open till session", e);
		}
	}

	public static Date close(Session session, String terminal, String expectedId) throws BasicException {
		return new Transaction<Date>(session) {
			@Override
			protected Date transact() throws BasicException {
				lockTerminal(session, terminal);
				CashSession active = find(session, terminal);
				if (active == null || !active.id.equals(expectedId)) {
					throw new BasicException("Active till session changed; reload before closing");
				}
				Date end = new Date(Math.max(System.currentTimeMillis(), active.start.getTime()));
				try (PreparedStatement update = session.getConnection().prepareStatement(
						"UPDATE CLOSEDCASH SET DATEEND = ? WHERE MONEY = ? AND HOST = ? AND DATEEND IS NULL")) {
					update.setTimestamp(1, new Timestamp(end.getTime()));
					update.setString(2, expectedId);
					update.setString(3, terminal);
					if (update.executeUpdate() != 1) {
						throw new BasicException("Till session could not be closed");
					}
					TerminalConfiguration.setActiveCash(session, terminal, null);
				} catch (SQLException e) {
					throw new BasicException("Cannot close till session", e);
				}
				return end;
			}
		}.execute();
	}

	/**
	 * Lock without starting a consistent-read snapshot before caller's customer
	 * locks.
	 */
	public static void lockTerminal(Session session, String terminal) throws BasicException {
		if (!session.isTransaction()) {
			throw new BasicException("Till operations require a transaction");
		}
		// A no-op UPDATE takes a write lock on Derby, MySQL and PostgreSQL alike.
		try (PreparedStatement lock = session.getConnection()
				.prepareStatement("UPDATE TERMINALS SET ACTIVE_CASH = ACTIVE_CASH WHERE ID = ?")) {
			lock.setString(1, terminal);
			lock.executeUpdate();
			// MySQL useAffectedRows=true returns zero for the lock's self-assignment.
			// Confirm existence separately while retaining the write lock until commit.
			try (PreparedStatement query = session.getConnection()
					.prepareStatement("SELECT ID FROM TERMINALS WHERE ID = ? FOR UPDATE")) {
				query.setString(1, terminal);
				try (ResultSet result = query.executeQuery()) {
					if (!result.next()) {
						throw new BasicException("Terminal is not registered");
					}
				}
			}
		} catch (SQLException e) {
			throw new BasicException("Cannot lock till session", e);
		}
	}
}
