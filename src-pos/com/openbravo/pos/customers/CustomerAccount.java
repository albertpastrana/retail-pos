package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Datas;
import com.openbravo.data.loader.PreparedSentence;
import com.openbravo.data.loader.SerializerReadBasic;
import com.openbravo.data.loader.SerializerWriteString;
import com.openbravo.data.loader.Session;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Read-only account ledger. References identify receipts, never payment
 * allocations.
 */
public record CustomerAccount(BigDecimal balance, BigDecimal storedBalance, Double debtLimit, Date debtDate,
		List<Movement> movements) {
	public record Movement(Date date, int type, int number, String payment, BigDecimal amount, BigDecimal balance,
			BigDecimal pending) {
	}

	public boolean matches() {
		return balance.setScale(2, RoundingMode.HALF_UP)
				.compareTo(storedBalance.setScale(2, RoundingMode.HALF_UP)) == 0;
	}

	public static BigDecimal money(Double value) {
		return BigDecimal.valueOf(value == null ? 0 : value).setScale(2, RoundingMode.HALF_UP);
	}

	public static CustomerAccount load(Session session, CustomerInfoExt customer) throws BasicException {
		List<Object[]> rows = new PreparedSentence(session,
				"SELECT R.DATENEW, T.TICKETTYPE, T.TICKETID, P.PAYMENT, SUM(P.TOTAL), C.CURDEBT, C.MAXDEBT, C.CURDATE FROM CUSTOMERS C LEFT JOIN TICKETS T ON T.CUSTOMER = C.ID LEFT JOIN RECEIPTS R ON R.ID = T.ID LEFT JOIN PAYMENTS P ON P.RECEIPT = R.ID AND P.PAYMENT IN ('debt', 'debtpaid') WHERE C.ID = ? GROUP BY C.CURDEBT, C.MAXDEBT, C.CURDATE, R.DATENEW, T.TICKETTYPE, T.TICKETID, P.PAYMENT, R.ID ORDER BY R.DATENEW, T.TICKETTYPE, T.TICKETID, R.ID, P.PAYMENT",
				SerializerWriteString.INSTANCE, new SerializerReadBasic(new Datas[]{Datas.TIMESTAMP, Datas.INT,
						Datas.INT, Datas.STRING, Datas.DOUBLE, Datas.DOUBLE, Datas.DOUBLE, Datas.TIMESTAMP}))
				.list(customer.getId());
		if (rows.isEmpty())
			throw new BasicException("Customer account not found");
		Object[] current = rows.get(0);
		return fromRows(rows.stream().filter(row -> row[3] != null).toList(), decimal((Double) current[5]),
				(Double) current[6], (Date) current[7]);
	}

	private static BigDecimal decimal(Double value) {
		return BigDecimal.valueOf(value == null ? 0 : value);
	}

	private static CustomerAccount fromRows(List<Object[]> rows, BigDecimal stored, Double debtLimit, Date debtDate) {
		// Keep persisted precision throughout the ledger; round only for
		// comparison/display.
		BigDecimal covered = rows.stream().map(row -> decimal((Double) row[4])).filter(n -> n.signum() < 0)
				.reduce(BigDecimal.ZERO, BigDecimal::add).negate();
		BigDecimal balance = money(0.0);
		List<Movement> movements = new ArrayList<>();
		for (Object[] row : rows) {
			BigDecimal amount = decimal((Double) row[4]);
			balance = balance.add(amount);
			BigDecimal pending = null;
			if ("debt".equals(row[3]) && amount.signum() > 0) {
				BigDecimal applied = covered.min(amount);
				pending = amount.subtract(applied);
				covered = covered.subtract(applied);
			}
			movements.add(new Movement((Date) row[0], (Integer) row[1], (Integer) row[2], (String) row[3], amount,
					balance, pending));
		}
		java.util.Collections.reverse(movements);
		return new CustomerAccount(balance, stored, debtLimit, debtDate, List.copyOf(movements));
	}
}
