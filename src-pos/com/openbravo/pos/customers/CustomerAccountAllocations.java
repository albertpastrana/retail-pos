package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.*;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.pos.ticket.TicketInfo;
import java.math.BigDecimal;
import java.util.*;

/** Called under the account writer's locks, inside receipt persistence. */
public final class CustomerAccountAllocations {
	private CustomerAccountAllocations() {
	}

	public static Map<String, BigDecimal> prepare(Session session, DataLogicSales sales, TicketInfo ticket)
			throws BasicException {
		BigDecimal reduction = ticket.getPayments().stream()
				.filter(p -> ("debt".equals(p.getName()) || "debtpaid".equals(p.getName())) && p.getTotal() < 0)
				.map(p -> BigDecimal.valueOf(-p.getTotal())).reduce(BigDecimal.ZERO, BigDecimal::add);
		String selected = ticket.getAccountTicket();
		boolean returnOrExchange = ticket.getTicketType() == TicketInfo.RECEIPT_REFUND
				|| ticket.getTicketType() == TicketInfo.RECEIPT_NORMAL
						&& ticket.getLines().stream().anyMatch(line -> line.getMultiply() < 0);
		if (selected != null && ticket.getTicketType() != TicketInfo.RECEIPT_PAYMENT
				&& (!returnOrExchange || !selected.equals(ticket.getOriginalTicket())))
			throw changed();
		if (reduction.signum() == 0)
			return Map.of();
		CustomerInfoExt customer = sales.loadCustomerExt(ticket.getCustomerId());
		if (customer == null)
			throw changed();
		CustomerAccount account = CustomerAccount.load(session, customer);
		Map<String, BigDecimal> remaining = new LinkedHashMap<>();
		var movements = new ArrayList<>(account.movements());
		Collections.reverse(movements);
		for (var movement : movements)
			if (movement.type() == TicketInfo.RECEIPT_NORMAL && movement.pending() != null
					&& movement.pending().signum() > 0)
				remaining.put(movement.ticketId(), movement.pending());
		Map<String, BigDecimal> result = new LinkedHashMap<>();
		if (selected != null) {
			if (reduction.compareTo(remaining.getOrDefault(selected, BigDecimal.ZERO)) > 0)
				throw changed();
			result.put(selected, reduction);
			return result;
		}
		// Ordinary account refunds prefer their original. Legacy account-wide
		// collections still use FIFO, but their distribution is now durable.
		BigDecimal used = allocate(result, remaining, ticket.getOriginalTicket(), reduction);
		reduction = reduction.subtract(used);
		for (String sale : remaining.keySet())
			reduction = reduction.subtract(allocate(result, remaining, sale, reduction));
		return result;
	}

	private static BigDecimal allocate(Map<String, BigDecimal> result, Map<String, BigDecimal> remaining, String sale,
			BigDecimal amount) {
		BigDecimal applied = remaining.getOrDefault(sale, BigDecimal.ZERO).min(amount);
		if (applied.signum() > 0) {
			result.merge(sale, applied, BigDecimal::add);
			remaining.put(sale, remaining.get(sale).subtract(applied));
		}
		return applied;
	}

	public static void save(Session session, String receipt, Map<String, BigDecimal> allocations)
			throws BasicException {
		for (var allocation : allocations.entrySet())
			new PreparedSentence(session,
					"INSERT INTO CUSTOMERACCOUNTALLOCATIONS (RECEIPT, SALE, AMOUNT) VALUES (?, ?, ?)",
					new SerializerWriteBasic(new Datas[]{Datas.STRING, Datas.STRING, Datas.DOUBLE}))
					.exec(receipt, allocation.getKey(), allocation.getValue().doubleValue());
	}

	public static boolean hasDependants(Session session, String sale) throws BasicException {
		return new PreparedSentence(session, "SELECT RECEIPT FROM CUSTOMERACCOUNTALLOCATIONS WHERE SALE = ?",
				SerializerWriteString.INSTANCE, SerializerReadString.INSTANCE).find(sale) != null;
	}

	private static BasicException changed() {
		return new BasicException(AppLocal.getIntString("customer.visit.changed"));
	}
}
