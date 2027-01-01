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

/** Read-only ledger with persisted receipt-to-sale debt allocations. */
public record CustomerAccount(BigDecimal balance, BigDecimal storedBalance, Double debtLimit, Date debtDate,
		List<Movement> movements) {
	public record Movement(Date date, int type, int number, String payment, BigDecimal amount, BigDecimal balance,
			BigDecimal pending, Integer originalNumber, String ticketId) {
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
				"SELECT R.DATENEW, T.TICKETTYPE, T.TICKETID, P.PAYMENT, SUM(P.TOTAL), C.CURDEBT, C.MAXDEBT, C.CURDATE, O.TICKETID, R.ID FROM CUSTOMERS C LEFT JOIN TICKETS T ON T.CUSTOMER = C.ID LEFT JOIN TICKETS O ON O.ID = T.ORIGINALTICKET LEFT JOIN RECEIPTS R ON R.ID = T.ID LEFT JOIN PAYMENTS P ON P.RECEIPT = R.ID AND P.PAYMENT IN ('debt', 'debtpaid') WHERE C.ID = ? GROUP BY C.CURDEBT, C.MAXDEBT, C.CURDATE, R.DATENEW, T.TICKETTYPE, T.TICKETID, P.PAYMENT, R.ID, O.TICKETID ORDER BY R.DATENEW, T.TICKETTYPE, T.TICKETID, R.ID, P.PAYMENT",
				SerializerWriteString.INSTANCE,
				new SerializerReadBasic(new Datas[]{Datas.TIMESTAMP, Datas.INT, Datas.INT, Datas.STRING, Datas.DOUBLE,
						Datas.DOUBLE, Datas.DOUBLE, Datas.TIMESTAMP, Datas.INT, Datas.STRING}))
				.list(customer.getId());
		if (rows.isEmpty())
			throw new BasicException("Customer account not found");
		Object[] current = rows.get(0);
		List<Object[]> allocations = new PreparedSentence(session,
				"SELECT A.RECEIPT, A.SALE, A.AMOUNT FROM CUSTOMERACCOUNTALLOCATIONS A JOIN TICKETS R ON R.ID = A.RECEIPT JOIN TICKETS T ON T.ID = A.SALE WHERE R.CUSTOMER = ? AND T.CUSTOMER = ?",
				new com.openbravo.data.loader.SerializerWriteBasic(new Datas[]{Datas.STRING, Datas.STRING}),
				new SerializerReadBasic(new Datas[]{Datas.STRING, Datas.STRING, Datas.DOUBLE}))
				.list(new Object[]{customer.getId(), customer.getId()});
		return fromRows(rows.stream().filter(row -> row[3] != null).toList(), decimal((Double) current[5]),
				(Double) current[6], (Date) current[7], allocations);
	}

	private static BigDecimal decimal(Double value) {
		return BigDecimal.valueOf(value == null ? 0 : value);
	}

	private static CustomerAccount fromRows(List<Object[]> rows, BigDecimal stored, Double debtLimit, Date debtDate,
			List<Object[]> allocations) {
		java.util.Map<String, BigDecimal> appliedReceipts = new java.util.HashMap<>();
		java.util.Map<String, BigDecimal> appliedSales = new java.util.HashMap<>();
		for (Object[] allocation : allocations) {
			appliedReceipts.merge((String) allocation[0], decimal((Double) allocation[2]), BigDecimal::add);
			appliedSales.merge((String) allocation[1], decimal((Double) allocation[2]), BigDecimal::add);
		}
		java.util.Map<Object[], BigDecimal> unallocated = new java.util.IdentityHashMap<>();
		for (Object[] row : rows) {
			BigDecimal amount = decimal((Double) row[4]);
			if (amount.signum() < 0) {
				String receipt = (String) row[9];
				BigDecimal allocated = appliedReceipts.getOrDefault(receipt, BigDecimal.ZERO).min(amount.negate());
				appliedReceipts.put(receipt,
						appliedReceipts.getOrDefault(receipt, BigDecimal.ZERO).subtract(allocated));
				amount = amount.add(allocated);
			}
			unallocated.put(row, amount);
		}
		// Keep persisted precision throughout the ledger; round only for
		// comparison/display.
		BigDecimal covered = rows.stream().filter(row -> row[8] == null).map(unallocated::get)
				.filter(n -> n.signum() < 0).reduce(BigDecimal.ZERO, BigDecimal::add).negate();
		java.util.Map<Integer, BigDecimal> returned = new java.util.HashMap<>();
		for (Object[] row : rows)
			if (row[8] != null && unallocated.get(row).signum() < 0)
				returned.merge((Integer) row[8], unallocated.get(row).negate(), BigDecimal::add);
		// A linked return can also reduce debt from another sale (for example a
		// mixed cash/account original). Keep that excess as an unallocated credit.
		java.util.Map<Integer, BigDecimal> charges = new java.util.HashMap<>();
		for (Object[] row : rows)
			if (Integer.valueOf(0).equals(row[1]) && decimal((Double) row[4]).signum() > 0)
				charges.merge((Integer) row[2], decimal((Double) row[4]), BigDecimal::add);
		for (var credit : returned.entrySet())
			covered = covered.add(credit.getValue().subtract(charges.getOrDefault(credit.getKey(), BigDecimal.ZERO))
					.max(BigDecimal.ZERO));
		BigDecimal balance = money(0.0);
		List<Movement> movements = new ArrayList<>();
		for (Object[] row : rows) {
			BigDecimal amount = decimal((Double) row[4]);
			balance = balance.add(amount);
			BigDecimal pending = null;
			if ("debt".equals(row[3]) && amount.signum() > 0) {
				BigDecimal remaining = amount.subtract(returned.getOrDefault((Integer) row[2], BigDecimal.ZERO))
						.subtract(appliedSales.getOrDefault((String) row[9], BigDecimal.ZERO)).max(BigDecimal.ZERO);
				BigDecimal applied = covered.min(remaining);
				pending = remaining.subtract(applied);
				covered = covered.subtract(applied);
			}
			movements.add(new Movement((Date) row[0], (Integer) row[1], (Integer) row[2], (String) row[3], amount,
					balance, pending, (Integer) row[8], (String) row[9]));
		}
		java.util.Collections.reverse(movements);
		return new CustomerAccount(balance, stored, debtLimit, debtDate, List.copyOf(movements));
	}

}
