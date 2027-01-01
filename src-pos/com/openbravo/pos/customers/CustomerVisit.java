package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.*;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.CashSession;
import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.pos.payment.PaymentInfoCash;
import com.openbravo.pos.payment.PaymentInfoExternalVoucher;
import com.openbravo.pos.payment.PaymentInfoTicket;
import com.openbravo.pos.sales.TaxesLogic;
import com.openbravo.pos.sales.TaxesException;
import com.openbravo.pos.ticket.*;
import java.math.BigDecimal;
import java.util.*;

/**
 * One account-level settlement, with a separate traceable refund for each sale.
 */
public final class CustomerVisit {
	public record Item(int sale, int line, String name, double units, double unitPrice, String ticketId,
			String productId) {
	}
	public record Return(int sale, int line, double units) {
	}
	public record Snapshot(BigDecimal debt, List<Item> items, String ticketId, BigDecimal pending) {
		public Snapshot(BigDecimal debt, List<Item> items) {
			this(debt, items, null, null);
		}
		public BigDecimal payable() {
			return ticketId == null ? debt : pending;
		}
	}
	public record Result(List<TicketInfo> refunds, TicketInfo collection, CashSession cash) {
	}
	public record CollectionPart(String tender, BigDecimal amount, BigDecimal cashReceived, String voucherLabel,
			String voucherCode) {
	}
	private final Session session;
	private final DataLogicSales sales;
	public CustomerVisit(Session session, DataLogicSales sales) {
		this.session = session;
		this.sales = sales;
	}
	public Snapshot load(String customerId) throws BasicException {
		return load(customerId, true);
	}
	public Snapshot load(String customerId, boolean includeSaleLines) throws BasicException {
		return load(customerId, null, includeSaleLines);
	}

	public Snapshot load(String customerId, String selectedTicket, boolean includeSaleLines) throws BasicException {
		CustomerInfoExt customer = sales.loadCustomerExt(customerId);
		if (customer == null)
			throw changed();
		CustomerAccount account = CustomerAccount.load(session, customer);
		BigDecimal pending = null;
		if (selectedTicket != null) {
			pending = account.movements().stream()
					.filter(m -> selectedTicket.equals(m.ticketId()) && m.type() == TicketInfo.RECEIPT_NORMAL
							&& m.pending() != null && m.pending().signum() > 0)
					.map(CustomerAccount.Movement::pending).findFirst().orElseThrow(CustomerVisit::changed)
					.setScale(2, java.math.RoundingMode.HALF_UP);
		}
		List<Item> items = new ArrayList<>();
		if (includeSaleLines && account.storedBalance().signum() > 0) {
			for (var movement : account.movements()) {
				if (movement.type() != TicketInfo.RECEIPT_NORMAL || movement.pending() == null
						|| movement.pending().signum() <= 0
						|| selectedTicket != null && !selectedTicket.equals(movement.ticketId()))
					continue;
				TicketInfo sale = loadExpectedTicket(TicketInfo.RECEIPT_NORMAL, movement.number(), movement.ticketId());
				if (sale == null || !Objects.equals(sale.getId(), movement.ticketId())
						|| !Objects.equals(customerId, sale.getCustomerId()))
					throw changed();
				double[] remaining = remaining(sale);
				for (int i = 0; i < remaining.length; i++) {
					TicketLineInfo line = sale.getLine(i);
					if (remaining[i] > 0 && !line.isGiftVoucher() && line.getPriceTax() >= 0
							&& !"total".equals(line.getProperty("discount.scope")))
						items.add(new Item(sale.getTicketId(), i, line.getProductName(), remaining[i],
								line.getPriceTax(), sale.getId(), line.getProductID()));
				}
			}
		}
		return new Snapshot(account.storedBalance().setScale(2, java.math.RoundingMode.HALF_UP), List.copyOf(items),
				selectedTicket, pending);
	}
	/**
	 * Quantity is tracked by original line, never by product (which can repeat).
	 */
	public double[] remaining(TicketInfo original) throws BasicException {
		return remaining(original, null);
	}
	public double[] remaining(TicketInfo original, String excludedRefund) throws BasicException {
		return remainingUnits(original, priorRefunds(original, excludedRefund));
	}
	private List<TicketInfo> priorRefunds(TicketInfo original, String excludedRefund) throws BasicException {
		List<TicketInfo> history = new ArrayList<>();
		List<Object[]> refunds = new PreparedSentence(session,
				"SELECT TICKETTYPE, TICKETID, ID FROM TICKETS WHERE ORIGINALTICKET = ?", SerializerWriteString.INSTANCE,
				new SerializerReadBasic(new Datas[]{Datas.INT, Datas.INT, Datas.STRING})).list(original.getId());
		for (Object[] refund : refunds) {
			if (Objects.equals(excludedRefund, refund[2]))
				continue;
			TicketInfo prior = loadExpectedTicket((Integer) refund[0], (Integer) refund[1], (String) refund[2]);
			history.add(prior);
		}
		return history;
	}
	private TicketInfo loadExpectedTicket(int type, int number, String id) throws BasicException {
		TicketInfo ticket = sales.loadTicket(type, number);
		// loadTicket hydrates the header, lines and payments separately at READ
		// COMMITTED. Reject a receipt removed while those pieces were read.
		if (ticket == null || !Objects.equals(ticket.getId(), id)
				|| new PreparedSentence(session, "SELECT ID FROM TICKETS WHERE ID = ?", SerializerWriteString.INSTANCE,
						SerializerReadString.INSTANCE).find(id) == null)
			throw changed();
		return ticket;
	}
	private double[] remainingUnits(TicketInfo original, List<TicketInfo> history) throws BasicException {
		BigDecimal[] units = original.getLines().stream().map(l -> BigDecimal.valueOf(Math.max(0, l.getMultiply())))
				.toArray(BigDecimal[]::new);
		for (TicketInfo prior : history) {
			for (TicketLineInfo line : prior.getLines()) {
				String index = line.getProperty("refund.originalLine");
				if (index != null) {
					try {
						int i = Integer.parseInt(index);
						if (i >= 0 && i < units.length)
							units[i] = units[i].add(BigDecimal.valueOf(Math.min(0, line.getMultiply())))
									.max(BigDecimal.ZERO);
					} catch (NumberFormatException exception) {
						throw changed();
					}
				}
			}
		}
		return Arrays.stream(units).mapToDouble(BigDecimal::doubleValue).toArray();
	}
	public static double returnUnits(double requested, double remaining) {
		if (!Double.isFinite(requested) || requested <= 0 || requested > remaining + 0.000001)
			throw new IllegalArgumentException();
		return Math.min(requested, remaining);
	}
	public static boolean isReturnAdjustment(TicketLineInfo line) {
		return "total".equals(line.getProperty("discount.scope")) || LoyaltyStamps.isRedemption(line);
	}
	public Result settle(String customerId, Snapshot expected, List<Return> returns, BigDecimal quotedReturn,
			BigDecimal collect, String tender, String excessTender, UserInfo user, String cashId, String location,
			String terminal) throws BasicException {
		return settle(customerId, expected, returns, quotedReturn, collect, tender, excessTender, collect,
				com.openbravo.pos.payment.ExternalVoucher.name(null), user, cashId, location, terminal);
	}

	public Result settle(String customerId, Snapshot expected, List<Return> returns, BigDecimal quotedReturn,
			BigDecimal collect, String tender, String excessTender, BigDecimal cashReceived, String voucherLabel,
			UserInfo user, String cashId, String location, String terminal) throws BasicException {
		return settle(customerId, expected, returns, quotedReturn, collect, tender, excessTender, cashReceived,
				voucherLabel, null, user, cashId, location, terminal);
	}

	public Result settle(String customerId, Snapshot expected, List<Return> returns, BigDecimal quotedReturn,
			BigDecimal collect, String tender, String excessTender, BigDecimal cashReceived, String voucherLabel,
			String voucherCode, UserInfo user, String cashId, String location, String terminal) throws BasicException {
		if (collect == null || collect.signum() < 0 || collect.scale() > 2 || !List
				.of("cash", "magcard", "paperin", com.openbravo.pos.payment.ExternalVoucher.PAYMENT).contains(tender))
			throw changed();
		return settle(customerId, expected, returns, quotedReturn,
				collect.signum() == 0
						? List.of()
						: List.of(new CollectionPart(tender, collect, cashReceived, voucherLabel, voucherCode)),
				excessTender, user, cashId, location, terminal);
	}

	public Result settle(String customerId, Snapshot expected, List<Return> returns, BigDecimal quotedReturn,
			List<CollectionPart> collectionParts, String excessTender, UserInfo user, String cashId, String location,
			String terminal) throws BasicException {
		var parts = List.copyOf(collectionParts);
		BigDecimal collect = BigDecimal.ZERO;
		for (var part : parts) {
			if (part.amount() == null || part.amount().signum() <= 0 || part.amount().scale() > 2
					|| !List.of("cash", "magcard", "paperin", com.openbravo.pos.payment.ExternalVoucher.PAYMENT)
							.contains(part.tender())
					|| ("cash".equals(part.tender()) && (part.cashReceived() == null
							|| part.cashReceived().compareTo(part.amount()) < 0 || part.cashReceived().scale() > 2)))
				throw changed();
			collect = collect.add(part.amount());
		}
		final BigDecimal collectionTotal = collect;
		if (quotedReturn == null || quotedReturn.signum() < 0 || quotedReturn.scale() > 2 || collect == null
				|| collect.signum() < 0 || collect.scale() > 2
				|| !List.of("paperout", "cashrefund", "magcardrefund").contains(excessTender))
			throw changed();
		return new Transaction<Result>(session) {
			@Override
			protected Result transact() throws BasicException {
				sales.lockAccountTickets(customerId);
				// Lock selected originals before any consistent read establishes a
				// MySQL REPEATABLE READ snapshot. Ordinary refunds lock these too.
				Set<String> originals = new TreeSet<>();
				for (Return selection : returns)
					originals.add(expected.items().stream()
							.filter(item -> item.sale() == selection.sale() && item.line() == selection.line())
							.findFirst().orElseThrow(CustomerVisit::changed).ticketId());
				sales.lockTickets(originals);
				if (terminal != null)
					CashSession.lockTerminal(session, terminal);
				// All ticket UUID locks precede customer locks, including exchanges.
				new PreparedSentence(session, "UPDATE CUSTOMERS SET ID = ID WHERE ID = ?",
						SerializerWriteString.INSTANCE).exec(customerId);
				Object[] locked = (Object[]) new PreparedSentence(session,
						"SELECT ID, CURDEBT FROM CUSTOMERS WHERE ID = ?", SerializerWriteString.INSTANCE,
						new SerializerReadBasic(new Datas[]{Datas.STRING, Datas.DOUBLE})).find(customerId);
				if (locked == null || expected.debt().compareTo(CustomerAccount.money((Double) locked[1])) != 0)
					throw changed();
				CustomerInfoExt customer = sales.loadCustomerExt(customerId);
				Snapshot current = expected.ticketId() != null
						? load(customerId, expected.ticketId(), !returns.isEmpty())
						: returns.isEmpty()
								? new Snapshot(CustomerAccount.money(customer.getCurdebt()), List.of())
								: load(customerId);
				if (expected.ticketId() != null && !current.payable().equals(expected.payable()))
					throw changed();
				if (!returns.isEmpty() && !current.equals(expected))
					throw changed();
				List<TicketInfo> refunds = prepareRefunds(current, returns, customer, user, cashId);
				BigDecimal returned = totalReturned(refunds);
				if (returned.compareTo(quotedReturn) != 0)
					throw changed();
				BigDecimal balance = current.payable().subtract(returned).max(BigDecimal.ZERO);
				if (collectionTotal.compareTo(balance) > 0 || (refunds.isEmpty() && collectionTotal.signum() == 0))
					throw changed();
				BigDecimal available = current.payable();
				CashSession cash = null;
				// Match ordinary saves/replacements: vouchers precede every stock write,
				// including the returns saved before this visit's collection receipt.
				Set<String> voucherCodes = new TreeSet<>();
				for (var part : parts)
					if ("paperin".equals(part.tender()))
						voucherCodes.add(voucherCode(part));
				sales.lockGiftVouchers(voucherCodes);
				for (TicketInfo refund : refunds) {
					refund.setAccountTicket(expected.ticketId());
					BigDecimal value = CustomerAccount.money(-refund.getTotal());
					BigDecimal reduction = value.min(available);
					if (reduction.signum() > 0)
						refund.getPayments().add(new PaymentInfoTicket(-reduction.doubleValue(), "debt"));
					if (value.compareTo(reduction) > 0)
						refund.getPayments()
								.add(new PaymentInfoTicket(-value.subtract(reduction).doubleValue(), excessTender));
					available = available.subtract(reduction);
					cash = sales.saveTicket(refund, location, terminal);
					applyCash(refund, cash);
				}
				TicketInfo collection = null;
				if (collectionTotal.signum() > 0) {
					// Locking reads see the current balance under MySQL REPEATABLE READ.
					// Order voucher locks consistently, including multi-voucher collections.
					Map<String, BigDecimal> voucherBalances = new TreeMap<>();
					for (var part : parts)
						if ("paperin".equals(part.tender()))
							voucherBalances.put(voucherCode(part), BigDecimal.ZERO);
					sales.lockGiftVouchers(voucherBalances.keySet());
					for (String code : voucherBalances.keySet()) {
						Object[] row = (Object[]) new PreparedSentence(session,
								"SELECT CODE, BALANCE FROM GIFTVOUCHERS WHERE CODE = ? FOR UPDATE",
								SerializerWriteString.INSTANCE,
								new SerializerReadBasic(new Datas[]{Datas.STRING, Datas.DOUBLE})).find(code);
						if (row == null)
							throw changed();
						voucherBalances.put(code, CustomerAccount.money((Double) row[1]));
					}
					collection = receipt(TicketInfo.RECEIPT_PAYMENT, sales.loadCustomerExt(customerId), user, cashId);
					collection.setAccountTicket(expected.ticketId());
					for (var part : parts) {
						if ("paperin".equals(part.tender())) {
							String code = voucherCode(part);
							BigDecimal remaining = voucherBalances.get(code).subtract(part.amount());
							if (remaining.signum() < 0)
								throw changed();
							voucherBalances.put(code, remaining);
							collection.getPayments().add(new PaymentInfoTicket(part.amount().doubleValue(), "paperin",
									code, remaining.doubleValue()));
						} else if ("cash".equals(part.tender()))
							collection.getPayments().add(new PaymentInfoCash(part.amount().doubleValue(),
									part.cashReceived().doubleValue()));
						else if (com.openbravo.pos.payment.ExternalVoucher.PAYMENT.equals(part.tender()))
							collection.getPayments().add(
									new PaymentInfoExternalVoucher(part.amount().doubleValue(), part.voucherLabel()));
						else
							collection.getPayments()
									.add(new PaymentInfoTicket(part.amount().doubleValue(), part.tender()));
					}
					collection.getPayments().add(new PaymentInfoTicket(-collectionTotal.doubleValue(), "debtpaid"));
					cash = sales.saveTicket(collection, location, terminal);
					applyCash(collection, cash);
				}
				return new Result(List.copyOf(refunds), collection, cash);
			}
		}.execute();
	}
	private static String voucherCode(CollectionPart part) {
		return part.voucherCode() == null ? "" : part.voucherCode().trim().toUpperCase(Locale.ROOT);
	}
	/** Use the very same tax calculation and per-receipt rounding on screen. */
	public BigDecimal quoteReturns(Snapshot snapshot, List<Return> returns) throws BasicException {
		return totalReturned(prepareRefunds(snapshot, returns, null, null, null));
	}
	private static BigDecimal totalReturned(List<TicketInfo> refunds) {
		return refunds.stream().map(refund -> CustomerAccount.money(-refund.getTotal())).reduce(BigDecimal.ZERO,
				BigDecimal::add);
	}
	private List<TicketInfo> prepareRefunds(Snapshot snapshot, List<Return> returns, CustomerInfoExt customer,
			UserInfo user, String cashId) throws BasicException {
		Map<Integer, TicketInfo> refunds = new TreeMap<>();
		Set<String> selected = new HashSet<>();
		for (Return selection : returns) {
			Item item = snapshot.items().stream()
					.filter(i -> i.sale() == selection.sale() && i.line() == selection.line()).findFirst()
					.orElseThrow(CustomerVisit::changed);
			double quantity;
			try {
				quantity = returnUnits(selection.units(), item.units());
			} catch (IllegalArgumentException exception) {
				throw changed();
			}
			if (!selected.add(selection.sale() + ":" + selection.line()))
				throw changed();
			TicketInfo original = sales.loadTicket(TicketInfo.RECEIPT_NORMAL, selection.sale());
			if (original == null || !original.getId().equals(item.ticketId()) || selection.line() < 0
					|| selection.line() >= original.getLinesCount()
					|| !Objects.equals(original.getLine(selection.line()).getProductID(), item.productId()))
				throw changed();
			if (quantity > remaining(original)[selection.line()] + 0.000001)
				throw changed();
			TicketInfo refund = refunds.get(selection.sale());
			if (refund == null) {
				refund = receipt(TicketInfo.RECEIPT_REFUND, customer, user, cashId);
				refund.setOriginalTicket(original.getId());
				refunds.put(selection.sale(), refund);
			}
			TicketLineInfo line = original.getLine(selection.line()).copyTicketLine();
			line.setMultiply(-quantity);
			line.setProperty("refund.originalLine", Integer.toString(selection.line()));
			refund.addLine(line);
		}
		if (!refunds.isEmpty()) {
			TaxesLogic taxes = new TaxesLogic(sales.getTaxList().list());
			for (TicketInfo refund : refunds.values()) {
				try {
					taxes.calculateTaxes(refund);
				} catch (TaxesException exception) {
					throw new BasicException(exception);
				}
			}
		}
		return List.copyOf(refunds.values());
	}
	/**
	 * Preserve original merchandise prices in both visit and Sales History returns.
	 * Standalone discounts are separate, not allocated to returned items.
	 */
	private TicketInfo pricedReturn(TicketInfo original, TicketInfo refund, String excludedRefund)
			throws BasicException {
		if (original == null || !Objects.equals(original.getId(), refund.getOriginalTicket()))
			throw changed();
		if (original.getLines().stream().noneMatch(CustomerVisit::isReturnAdjustment))
			return null;
		TicketInfo priced = refund.copyTicket();
		while (priced.getLinesCount() > 0)
			priced.removeLine(0);
		for (TicketLineInfo line : refund.getLines()) {
			if (!Double.isFinite(line.getMultiply()))
				throw changed();
			if (line.getMultiply() >= 0)
				continue;
			int index;
			try {
				index = Integer.parseInt(line.getProperty("refund.originalLine"));
			} catch (NumberFormatException exception) {
				throw changed();
			}
			if (index < 0 || index >= original.getLinesCount())
				throw changed();
			TicketLineInfo source = original.getLine(index);
			if (isReturnAdjustment(source))
				continue;
			if (!Objects.equals(source.getProductID(), line.getProductID()))
				throw changed();
			TicketLineInfo canonical = source.copyTicketLine();
			canonical.setMultiply(line.getMultiply());
			canonical.setProperty("refund.originalLine", Integer.toString(index));
			priced.addLine(canonical);
		}
		try {
			TaxesLogic taxes = new TaxesLogic(sales.getTaxList().list());
			taxes.calculateTaxes(priced);
		} catch (TaxesException exception) {
			throw new BasicException(exception);
		}
		return priced;
	}
	/**
	 * Reprice before tender; persistence only validates, never changes an approved
	 * tender.
	 */
	public void priceLinkedReturn(TicketInfo refund, String excludedRefund) throws BasicException {
		if (refund == null || refund.getOriginalTicket() == null)
			return;
		Object[] row = (Object[]) new PreparedSentence(session, "SELECT TICKETTYPE, TICKETID FROM TICKETS WHERE ID = ?",
				SerializerWriteString.INSTANCE, new SerializerReadBasic(new Datas[]{Datas.INT, Datas.INT}))
				.find(refund.getOriginalTicket());
		if (row == null)
			throw changed();
		TicketInfo original = loadExpectedTicket((Integer) row[0], (Integer) row[1], refund.getOriginalTicket());
		TicketInfo priced = pricedReturn(original, refund, excludedRefund);
		if (priced == null)
			return;
		int next = 0;
		for (int i = 0; i < refund.getLinesCount(); i++) {
			TicketLineInfo line = refund.getLine(i);
			if (line.getMultiply() >= 0)
				continue;
			int index = Integer.parseInt(line.getProperty("refund.originalLine"));
			if (isReturnAdjustment(original.getLine(index))) {
				refund.removeLine(i--);
			} else {
				refund.setLine(i, priced.getLine(next++));
			}
		}
		try {
			new TaxesLogic(sales.getTaxList().list()).calculateTaxes(refund);
		} catch (TaxesException exception) {
			throw new BasicException(exception);
		}
	}
	public void validateReturnValue(TicketInfo original, TicketInfo refund, String excludedRefund)
			throws BasicException {
		TicketInfo priced = pricedReturn(original, refund, excludedRefund);
		if (priced == null)
			return;
		TicketInfo actual = refund.copyTicket();
		for (int i = actual.getLinesCount() - 1; i >= 0; i--)
			if (actual.getLine(i).getMultiply() >= 0)
				actual.removeLine(i);
		try {
			new TaxesLogic(sales.getTaxList().list()).calculateTaxes(actual);
		} catch (TaxesException exception) {
			throw new BasicException(exception);
		}
		if (CustomerAccount.money(actual.getTotal()).compareTo(CustomerAccount.money(priced.getTotal())) != 0)
			throw changed();
	}
	private static TicketInfo receipt(int type, CustomerInfoExt customer, UserInfo user, String cashId) {
		TicketInfo receipt = new TicketInfo();
		receipt.setTicketType(type);
		receipt.setCustomer(customer);
		receipt.setUser(user);
		receipt.setActiveCash(cashId);
		return receipt;
	}
	private static void applyCash(TicketInfo ticket, CashSession cash) {
		if (cash != null) {
			ticket.setActiveCash(cash.getId());
			ticket.setDate(cash.getOperationTime());
		}
	}
	private static BasicException changed() {
		return new BasicException(AppLocal.getIntString("customer.visit.changed"));
	}
}
