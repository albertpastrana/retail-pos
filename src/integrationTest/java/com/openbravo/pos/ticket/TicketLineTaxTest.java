package com.openbravo.pos.ticket;

import com.openbravo.pos.sales.TaxesLogic;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

public class TicketLineTaxTest {

	private static final TaxInfo STANDARD_TAX = new TaxInfo("001", "Tax Standard", "001", new Date(0L), null, null,
			0.21, false, null);

	@Test
	public void calculatesGrossValueFromNetPriceAndTax() {
		TicketLineInfo line = new TicketLineInfo("Product", "001", 2.0, 10.0, STANDARD_TAX);

		assertThat(line.getSubValue()).isEqualTo(20.0);
		assertThat(line.getTax()).isEqualTo(4.2);
		assertThat(line.getValue()).isEqualTo(24.2);
		assertThat(line.getPriceTax()).isEqualTo(12.1);
	}

	@Test
	public void setsNetPriceFromGrossPrice() {
		TicketLineInfo line = new TicketLineInfo("Product", "001", 1.0, 0.0, STANDARD_TAX);

		line.setPriceTax(12.1);

		assertThat(line.getPrice()).isEqualTo(10.0);
		assertThat(line.getValue()).isEqualTo(12.1);
	}

	@Test
	public void keepsRefundTaxAndValueNegative() {
		TicketLineInfo line = new TicketLineInfo("Product", "001", -1.0, 10.0, STANDARD_TAX);

		assertThat(line.getSubValue()).isEqualTo(-10.0);
		assertThat(line.getTax()).isEqualTo(-2.1);
		assertThat(line.getValue()).isEqualTo(-12.1);
	}

	@ParameterizedTest
	@ValueSource(strings = {"add", "insert", "replace", "quantity", "remove", "setLines"})
	void lineChangesInvalidatePreviouslyCalculatedTaxes(String change) throws Exception {
		TicketInfo ticket = new TicketInfo();
		ticket.addLine(new TicketLineInfo("Original", "001", 1, 10, STANDARD_TAX));
		new TaxesLogic(List.of(STANDARD_TAX)).calculateTaxes(ticket);
		assertThat(ticket.hasTaxesCalculated()).isTrue();
		assertThat(ticket.getTotal()).isEqualTo(12.1);
		TicketLineInfo added = new TicketLineInfo("Added", "001", 1, 20, STANDARD_TAX);
		double expectedNet = switch (change) {
			case "add" -> {
				ticket.addLine(added);
				yield 30;
			}
			case "insert" -> {
				ticket.insertLine(0, added);
				yield 30;
			}
			case "replace" -> {
				ticket.setLine(0, added);
				yield 20;
			}
			case "quantity" -> {
				TicketLineInfo line = ticket.getLine(0);
				line.setMultiply(3);
				ticket.setLine(0, line);
				yield 30;
			}
			case "remove" -> {
				ticket.removeLine(0);
				yield 0;
			}
			case "setLines" -> {
				ticket.setLines(new ArrayList<>(List.of(added)));
				yield 20;
			}
			default -> throw new AssertionError(change);
		};
		assertThat(ticket.hasTaxesCalculated()).isFalse();
		assertThat(ticket.getSubTotal()).isEqualTo(expectedNet);
		assertThat(ticket.getTax()).isCloseTo(expectedNet * 0.21, org.assertj.core.data.Offset.offset(0.00001));
		assertThat(ticket.getTotal()).isCloseTo(expectedNet * 1.21, org.assertj.core.data.Offset.offset(0.00001));
		new TaxesLogic(List.of(STANDARD_TAX)).calculateTaxes(ticket);
		assertThat(ticket.hasTaxesCalculated()).isTrue();
		assertThat(ticket.getTotal()).isCloseTo(expectedNet * 1.21, org.assertj.core.data.Offset.offset(0.00001));
	}
}
