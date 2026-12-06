package com.openbravo.pos.reports;

/** One product's sales for a selected period. */
public final class ProductSalesRow {

	private final String reference;
	private final String productId;
	private final String productName;
	private final String categoryName;
	private final String categoryId;
	private final String brand;
	private final String family;
	private final boolean manual;
	private final long lineCount;
	private final double units;
	private final double amount;

	public ProductSalesRow(String reference, String productName, String categoryName, double units, double amount) {
		this(null, reference, productName, categoryName, null, "", null, false, units, amount, 1);
	}

	public ProductSalesRow(String reference, String productName, String categoryName, String categoryId, String brand,
			boolean manual, double units, double amount) {
		this(null, reference, productName, categoryName, categoryId, brand, null, manual, units, amount, 1);
	}

	public ProductSalesRow(String reference, String productName, String categoryName, String categoryId, String brand,
			boolean manual, double units, double amount, long lineCount) {
		this(null, reference, productName, categoryName, categoryId, brand, null, manual, units, amount, lineCount);
	}

	ProductSalesRow(String productId, String reference, String productName, String categoryName, String categoryId,
			String brand, boolean manual, double units, double amount, long lineCount) {
		this(productId, reference, productName, categoryName, categoryId, brand, null, manual, units, amount,
				lineCount);
	}

	ProductSalesRow(String productId, String reference, String productName, String categoryName, String categoryId,
			String brand, String family, boolean manual, double units, double amount, long lineCount) {
		this.productId = productId;
		this.reference = reference;
		this.productName = productName;
		this.categoryName = categoryName;
		this.categoryId = categoryId;
		this.brand = brand;
		this.family = family;
		this.manual = manual;
		this.lineCount = lineCount;
		this.units = units;
		this.amount = amount;
	}

	public String getReference() {
		return reference;
	}

	public String getProductId() {
		return productId;
	}

	public String getProductName() {
		return productName;
	}

	public String getCategoryName() {
		return categoryName;
	}

	public String getCategoryId() {
		return categoryId;
	}

	public String getBrand() {
		return brand;
	}

	public String getFamily() {
		return family;
	}

	public boolean isManual() {
		return manual;
	}

	public long getLineCount() {
		return lineCount;
	}

	public double getUnits() {
		return units;
	}

	public double getAmount() {
		return amount;
	}
}
