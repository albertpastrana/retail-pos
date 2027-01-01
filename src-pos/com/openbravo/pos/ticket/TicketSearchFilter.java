package com.openbravo.pos.ticket;

import java.time.LocalDate;
import com.openbravo.data.loader.QBFCompareEnum;

/**
 * Values captured from the inline receipt search; null type means sales and
 * refunds.
 */
public record TicketSearchFilter(String text, Integer ticketType, LocalDate start, LocalDate end,
		QBFCompareEnum amountCompare, Double amount) {
	public boolean recentOnly() {
		return (text == null || text.isBlank()) && ticketType != null && start == null && end == null && amount == null;
	}
}
