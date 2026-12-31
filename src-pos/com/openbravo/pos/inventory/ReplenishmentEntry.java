package com.openbravo.pos.inventory;

import java.util.Date;

public class ReplenishmentEntry {
	public int quantity = 1;
	public String id, productId, reference, name, ean, size, colour, manualDescription, manualEan, note;
	public String customerId, customerName, customerPhone, status, createdBy, updatedBy, openProductId;
	public String creatorName;
	public String notifiedBy, notifierName;
	public String supplierId;
	public String brand, family;
	public Date createdAt, updatedAt, receivedAt, notifiedAt;

	public boolean matchesStatusFilter(String filter) {
		return switch (filter) {
			case "OPEN" -> "PENDING".equals(status) || "ORDERED".equals(status)
					|| ("RECEIVED".equals(status) && customerId != null);
			case "AWAITING_PICKUP" -> "RECEIVED".equals(status) && customerId != null;
			case "AWAITING_NOTIFICATION" -> "RECEIVED".equals(status) && customerId != null && notifiedAt == null;
			case "HISTORY" -> "DELIVERED".equals(status) || ("RECEIVED".equals(status) && customerId == null);
			case "ALL" -> true;
			default -> filter.equals(status);
		};
	}

	public String displayName() {
		if (productId == null)
			return "Manual: " + (manualDescription == null ? "" : manualDescription);
		return (reference == null ? "" : reference) + " " + (name == null ? "" : name);
	}
}
