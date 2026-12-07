package com.openbravo.pos.inventory;

/** Stored model identity, independent of supplier reference parsing. */
public final class CatalogFamily {

	private CatalogFamily() {
	}

	public static String of(String model, String brand) {
		if (model == null || model.isBlank() || brand == null || brand.isBlank())
			return null;
		return brand.strip() + "|" + model.strip();
	}

	public static String model(String family, String brand) {
		if (family == null || family.isBlank())
			return null;
		if (brand != null) {
			// Current writers strip Unicode whitespace; frozen V36 used trim().
			for (String prefix : new String[]{brand.strip() + "|", brand.trim() + "|"})
				if (family.startsWith(prefix))
					return family.substring(prefix.length());
		}
		return family;
	}

	/**
	 * Missing identities start with the whole reference, never a brand convention.
	 */
	public static String rebrand(String family, String reference, String oldBrand, String newBrand) {
		String model = model(family, oldBrand);
		return of(model == null ? reference : model, newBrand);
	}
}
