package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.data.loader.Transaction;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.inventory.ReplenishmentEntry;
import com.openbravo.pos.sales.DataLogicReceipts;
import com.openbravo.pos.ticket.LineDiscount;
import com.openbravo.pos.sales.TaxesLogic;
import com.openbravo.pos.ticket.ProductInfoExt;
import com.openbravo.pos.ticket.TicketInfo;
import com.openbravo.pos.ticket.TicketLineInfo;
import java.util.List;
import java.util.ArrayList;
import java.util.Properties;
import java.util.UUID;

/**
 * Delivery ends the request immediately, not when the resulting sale is paid.
 */
public final class CustomerOrderPickup {
	private static final String PICKUP_KEY = "customer.pickup";
	private static final String MANUAL_PREFIX = "customer.pickup.manual.";

	public static boolean isPickup(TicketInfo ticket) {
		return ticket != null && "true".equals(ticket.getProperty(PICKUP_KEY));
	}

	public static Properties receiptProperties(TicketInfo ticket) {
		Properties properties = (Properties) ticket.getProperties().clone();
		properties.keySet().removeIf(
				key -> key instanceof String name && (name.equals(PICKUP_KEY) || name.startsWith(PICKUP_KEY + ".")));
		return properties;
	}

	public static List<String> manualProducts(TicketInfo ticket) {
		List<String> products = new ArrayList<>();
		for (int index = 0;; index++) {
			String name = ticket.getProperty(MANUAL_PREFIX + index);
			if (name == null)
				return List.copyOf(products);
			String origin = ticket.getProperty(MANUAL_PREFIX + index + ".customer.id");
			products.add(origin != null && !java.util.Objects.equals(origin, ticket.getCustomerId())
					? ticket.getProperty(MANUAL_PREFIX + index + ".customer.name") + ": " + name
					: name);
		}
	}
	public static final class PickupException extends BasicException {
		private PickupException(String message) {
			super(message);
		}
	}
	public record Result(String sharedId, TicketInfo ticket, List<String> manualProducts) {
		public Result {
			manualProducts = List.copyOf(manualProducts);
		}
	}

	/**
	 * Exact row version selected in request details, independently of lifecycle.
	 */
	public record SelectedOrder(String id, String status, java.time.Instant updatedAt) {
		public static SelectedOrder from(ReplenishmentEntry entry) {
			return new SelectedOrder(entry.id, entry.status, entry.updatedAt.toInstant());
		}
	}

	private final Session session;
	private final DataLogicSales sales;
	private final DataLogicReceipts receipts;
	private final DataLogicReplenishment orders;
	private final TaxesLogic taxSnapshot;

	public CustomerOrderPickup(Session session, DataLogicSales sales, DataLogicReceipts receipts,
			DataLogicReplenishment orders) {
		this(session, sales, receipts, orders, null);
	}

	public CustomerOrderPickup(Session session, DataLogicSales sales, DataLogicReceipts receipts,
			DataLogicReplenishment orders, TaxesLogic taxSnapshot) {
		this.session = session;
		this.sales = sales;
		this.receipts = receipts;
		this.orders = orders;
		this.taxSnapshot = taxSnapshot;
	}

	public Result transfer(String customerId, List<String> expectedIds, TicketInfo current, String currentId,
			boolean reclaim, boolean shared, String host, String user) throws BasicException {
		return transfer(customerId, expectedIds, current, currentId, reclaim, shared, host, user, null);
	}

	public Result transfer(String customerId, List<String> expectedIds, TicketInfo current, String currentId,
			boolean reclaim, boolean shared, String host, String user, SelectedOrder selected) throws BasicException {
		if (!shared)
			throw new PickupException(AppLocal.getIntString("customers.pickup.requiresShared"));
		return new Transaction<Result>(session) {
			@Override
			protected Result transact() throws BasicException {
				List<ReplenishmentEntry> received;
				if (selected == null) {
					received = orders.awaitingPickup(customerId);
					if (expectedIds.isEmpty() || !received.stream().map(e -> e.id).sorted().toList()
							.equals(expectedIds.stream().distinct().sorted().toList()))
						throw changed();
				} else {
					ReplenishmentEntry entry = orders.customerOrder(selected.id());
					if (entry == null || customerId == null || !customerId.equals(entry.customerId)
							|| !selected.equals(SelectedOrder.from(entry))
							|| !expectedIds.equals(List.of(selected.id())))
						throw changed();
					received = List.of(entry);
				}
				CustomerInfoExt customer = sales.loadCustomerExt(customerId);
				if (customer == null || !customer.isVisible())
					throw changed();
				TicketInfo source = reclaim ? receipts.reclaimParkedTicket(currentId, host) : current;
				if (source == null || source.getTicketType() != TicketInfo.RECEIPT_NORMAL)
					throw changed();
				boolean newSale = source.getCustomer() != null;
				TicketInfo draft = newSale ? new TicketInfo() : source.copyTicket();
				if (newSale) {
					draft.setUser(source.getUser());
					draft.setActiveCash(source.getActiveCash());
				}
				draft.setCustomer(customer);
				draft.setDate(new java.util.Date());
				TaxesLogic taxes = taxSnapshot == null ? new TaxesLogic(sales.getTaxList().list()) : taxSnapshot;
				List<String> manualProducts = new ArrayList<>();
				for (ReplenishmentEntry entry : received) {
					ProductInfoExt product = entry.productId == null
							? entry.manualEan == null || entry.manualEan.isBlank()
									? null
									: sales.getProductInfoByCode(entry.manualEan)
							: sales.getProductInfo(entry.productId);
					if (product == null) {
						if (selected != null)
							throw new PickupException(AppLocal.getIntString("customers.pickup.missingProduct",
									entry.productId == null ? entry.manualDescription : entry.name));
						String name = entry.productId == null ? entry.manualDescription : entry.name;
						String code = entry.productId == null ? entry.manualEan : entry.ean;
						if (name == null || name.isBlank())
							name = AppLocal.getIntString("customers.pickup.unnamedProduct");
						manualProducts.add((entry.quantity == 1 ? "" : entry.quantity + " × ") + name
								+ (code == null || code.isBlank() ? "" : " (" + code + ")"));
						continue;
					}
					if (product.isCom())
						throw new PickupException(AppLocal.getIntString("customers.pickup.missingProduct",
								entry.productId == null ? entry.manualDescription : entry.name));
					var tax = taxes.getTaxInfo(product.getTaxCategoryID(), draft.getDate(), customer);
					if (tax == null)
						throw new PickupException(
								AppLocal.getIntString("customers.pickup.missingProduct", product.getName()));
					TicketLineInfo line = new TicketLineInfo(product, entry.quantity, product.getPriceSell(), tax,
							(Properties) product.getProperties().clone());
					if (LineDiscount.shouldApplyCatalogSale(product.getPriceSell(), product.getPriceSell(),
							product.getSalePercent()))
						LineDiscount.applyPercent(line, product.getSalePercent());
					draft.addLine(line);
				}
				for (TicketLineInfo line : draft.getLines()) {
					var tax = taxes.getTaxInfo(line.getProductTaxCategoryID(), draft.getDate(), customer);
					if (tax == null)
						throw new PickupException(
								AppLocal.getIntString("customers.pickup.missingProduct", line.getProductName()));
					line.setTaxInfo(tax);
				}
				try {
					taxes.calculateTaxes(draft);
				} catch (com.openbravo.pos.sales.TaxesException failure) {
					throw new PickupException(AppLocal.getIntString("customers.pickup.error"));
				}
				draft.setProperty(PICKUP_KEY, "true");
				int nextReminder = 0;
				while (draft.getProperty(MANUAL_PREFIX + nextReminder) != null)
					nextReminder++;
				for (String name : manualProducts) {
					String key = MANUAL_PREFIX + nextReminder++;
					draft.setProperty(key, name);
					draft.setProperty(key + ".customer.id", customer.getId());
					draft.setProperty(key + ".customer.name", customer.getName());
				}
				String targetId = newSale ? UUID.randomUUID().toString() : currentId;
				// Neither publish a partial draft nor commit delivery separately from
				// the shared sale. Conditional updates also reject concurrent pickups.
				if (selected == null)
					orders.deliverPickup(received, user);
				else
					orders.deliverSelectedPickup(received.getFirst(), user);
				if (newSale && !receipts.parkSharedTicket(currentId, source, host, !reclaim))
					throw changed();
				if (shared && !receipts.saveSharedTicket(targetId, draft, host, newSale || !reclaim))
					throw changed();
				return new Result(targetId, draft, manualProducts(draft));
			}
		}.execute();
	}

	private static BasicException changed() {
		return new PickupException(AppLocal.getIntString("customers.pickup.changed"));
	}
}
