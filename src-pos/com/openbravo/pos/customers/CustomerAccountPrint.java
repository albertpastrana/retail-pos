package com.openbravo.pos.customers;

import com.openbravo.format.Formats;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.ticket.TicketInfo;
import java.math.BigDecimal;

/** Printer XML built from the same ledger shown on screen. */
public final class CustomerAccountPrint {
	private CustomerAccountPrint() {
	}
	public static String amount(BigDecimal value) {
		return Formats.CURRENCY.formatValue(value.doubleValue());
	}
	public static String movement(CustomerAccount.Movement item) {
		if (item.originalNumber() != null && item.amount().signum() < 0)
			return java.text.MessageFormat.format(AppLocal.getIntString("customer.account.returnof"),
					item.originalNumber().toString());
		return AppLocal.getIntString("customer.account."
				+ ("debtpaid".equals(item.payment()) ? "payment" : item.amount().signum() < 0 ? "return" : "sale"));
	}
	public static String reference(CustomerAccount.Movement item) {
		return item.type() == TicketInfo.RECEIPT_REFUND ? "R" + item.number() : "#" + item.number();
	}
	public static String status(CustomerAccount.Movement item) {
		return item.pending() == null
				? ""
				: item.pending().signum() == 0
						? AppLocal.getIntString("customer.account.paid")
						: AppLocal.getIntString("customer.account.pending") + " " + amount(item.pending());
	}
	public static String document(CustomerInfoExt customer, CustomerAccount account, TicketInfo collected) {
		StringBuilder xml = new StringBuilder("<output><ticket>");
		line(xml, " ");
		line(xml, AppLocal.getIntString("customer.account.tab"));
		line(xml, customer.getName());
		line(xml, Formats.TIMESTAMP.formatValue(collected == null ? new java.util.Date() : collected.getDate()));
		if (collected != null) {
			line(xml, AppLocal.getIntString("customer.account.receipt.2") + " " + collected.getTicketId());
			if (collected.getAccountTicket() != null)
				account.movements().stream().filter(m -> collected.getAccountTicket().equals(m.ticketId())).findFirst()
						.ifPresent(
								sale -> line(xml, AppLocal.getIntString("customer.visit.sale") + " #" + sale.number()));
			double total = -collected.getPayments().stream().filter(p -> "debtpaid".equals(p.getName()))
					.mapToDouble(p -> p.getTotal()).sum();
			line(xml, AppLocal.getIntString("customer.account.payment") + " " + amount(CustomerAccount.money(total)));
		}
		line(xml, AppLocal.getIntString("customer.debt") + " " + amount(
				collected == null ? account.storedBalance() : CustomerAccount.money(collected.getAccountBalance())));
		line(xml, AppLocal.getIntString("customer.account.limit") + " "
				+ amount(CustomerAccount.money(account.debtLimit())));
		if (collected == null && !account.matches())
			line(xml, AppLocal.getIntString("customer.account.mismatch") + " " + amount(account.balance()));
		if (collected == null)
			for (var item : account.movements()) {
				line(xml, Formats.TIMESTAMP.formatValue(item.date()));
				line(xml, movement(item) + " - " + reference(item));
				line(xml, AppLocal.getIntString("customer.account.amount") + " " + amount(item.amount()));
				line(xml, AppLocal.getIntString("customer.account.balance") + " " + amount(item.balance()));
				if (item.pending() != null)
					line(xml, status(item));
			}
		return xml.append("</ticket></output>").toString();
	}
	private static void line(StringBuilder xml, String text) {
		// Standard receipt paper has 42 columns; wrap before escaping XML entities.
		for (int start = 0; start < text.length();) {
			int end = Math.min(start + 42, text.length());
			if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1)))
				end--;
			String part = text.substring(start, end);
			xml.append("<line><text>").append(part.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"))
					.append("</text></line>");
			start = end;
		}
	}
}
