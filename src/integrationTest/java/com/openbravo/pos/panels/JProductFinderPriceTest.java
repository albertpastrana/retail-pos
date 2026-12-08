package com.openbravo.pos.panels;

import java.util.Collections;
import java.util.Date;

import org.junit.jupiter.api.Test;

import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.sales.TaxesLogic;
import com.openbravo.pos.ticket.ProductInfoExt;
import com.openbravo.pos.ticket.TaxInfo;

import static org.assertj.core.api.Assertions.assertThat;

public class JProductFinderPriceTest {

	@Test
	public void displaysSellPriceIncludingApplicableTax() {
		ProductInfoExt product = new ProductInfoExt();
		product.setPriceSell(10.0);
		product.setTaxCategoryID("standard");
		TaxInfo tax = new TaxInfo("tax", "Standard", "standard", new Date(0L), null, null, 0.21, false, null);
		TaxesLogic taxesLogic = new TaxesLogic(Collections.singletonList(tax));

		String displayedPrice = JProductFinder.formatPrice(product, taxesLogic, new Date(), null);

		assertThat(displayedPrice).isEqualTo(product.printPriceSellTax(tax));
	}

	@Test
	public void usesCustomerTaxValidAtTicketDate() {
		ProductInfoExt product = new ProductInfoExt();
		product.setPriceSell(10.0);
		product.setTaxCategoryID("standard");
		Date ticketDate = new Date(10_000L);
		TaxInfo standardTax = new TaxInfo("standard-tax", "Standard", "standard", new Date(0L), null, null, 0.21, false,
				null);
		TaxInfo customerTax = new TaxInfo("customer-tax", "Customer", "standard", new Date(0L), "special", null, 0.10,
				false, null);
		TaxesLogic taxesLogic = new TaxesLogic(java.util.Arrays.asList(standardTax, customerTax));
		CustomerInfoExt customer = new CustomerInfoExt("customer");
		customer.setTaxCustomerID("special");

		String displayedPrice = JProductFinder.formatPrice(product, taxesLogic, ticketDate, customer);

		assertThat(displayedPrice).isEqualTo(product.printPriceSellTax(customerTax));
	}

}
