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
public record CustomerAccount(BigDecimal balance, BigDecimal storedBalance, List<Movement> movements) {
	public record Movement(Date date, int type, int number, String payment, BigDecimal amount, BigDecimal balance,
			BigDecimal pending) {
	}

	public boolean matches() {
		return balance.compareTo(storedBalance) == 0;
	}

	public static BigDecimal money(Double value) {
		return BigDecimal.valueOf(value == null ? 0 : value).setScale(2, RoundingMode.HALF_UP);
	}

	public static CustomerAccount load(Session session, CustomerInfoExt customer) throws BasicException {
		List<Object[]> rows = new PreparedSentence(session,
				"SELECT R.DATENEW, T.TICKETTYPE, T.TICKETID, P.PAYMENT, SUM(P.TOTAL) FROM PAYMENTS P JOIN RECEIPTS R ON R.ID = P.RECEIPT JOIN TICKETS T ON T.ID = R.ID WHERE T.CUSTOMER = ? AND P.PAYMENT IN ('debt', 'debtpaid') GROUP BY R.DATENEW, T.TICKETTYPE, T.TICKETID, P.PAYMENT, R.ID ORDER BY R.DATENEW, T.TICKETTYPE, T.TICKETID, R.ID, P.PAYMENT",
				SerializerWriteString.INSTANCE,
				new SerializerReadBasic(new Datas[]{Datas.TIMESTAMP, Datas.INT, Datas.INT, Datas.STRING, Datas.DOUBLE}))
				.list(customer.getId());
		return fromRows(rows, money(customer.getCurdebt()));
	}

	private static CustomerAccount fromRows(List<Object[]> rows, BigDecimal stored) {
		BigDecimal covered = rows.stream().map(row -> money((Double) row[4])).filter(n -> n.signum() < 0)
				.reduce(BigDecimal.ZERO, BigDecimal::add).negate();
		BigDecimal balance = money(0.0);
		List<Movement> movements = new ArrayList<>();
		for (Object[] row : rows) {
			BigDecimal amount = money((Double) row[4]);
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
		return new CustomerAccount(balance, stored, List.copyOf(movements));
	}
}
