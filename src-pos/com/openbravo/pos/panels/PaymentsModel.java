//    Openbravo POS is a point of sales application designed for touch screens.
//    Copyright (C) 2007-2009 Openbravo, S.L.
//    http://www.openbravo.com/product/pos
//
//    This file is part of Openbravo POS.
//
//    Openbravo POS is free software: you can redistribute it and/or modify
//    it under the terms of the GNU General Public License as published by
//    the Free Software Foundation, either version 3 of the License, or
//    (at your option) any later version.
//
//    Openbravo POS is distributed in the hope that it will be useful,
//    but WITHOUT ANY WARRANTY; without even the implied warranty of
//    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
//    GNU General Public License for more details.
//
//    You should have received a copy of the GNU General Public License
//    along with Openbravo POS.  If not, see <http://www.gnu.org/licenses/>.

package com.openbravo.pos.panels;

import java.util.*;
import javax.swing.table.AbstractTableModel;
import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.*;
import com.openbravo.format.Formats;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.util.StringUtils;

/**
 *
 * @author adrianromero
 */
public class PaymentsModel {

	private String m_sHost;
	private int m_iSeq;
	private Date m_dDateStart;
	private Date m_dDateEnd;

	private Integer m_iPayments;
	private Double m_dPaymentsTotal;
	private java.util.List<PaymentsLine> m_lpayments;
	private int receiptCount;
	private double salesPaymentsTotal;
	private java.util.List<PaymentsLine> salesPaymentLines;

	private final static String[] PAYMENTHEADERS = {"Label.Payment", "label.totalcash"};

	private Integer m_iSales;
	private Double m_dSalesBase;
	private Double m_dSalesTaxes;
	private java.util.List<SalesLine> m_lsales;

	private final static String[] SALEHEADERS = {"label.taxcash", "label.totalcash"};

	private PaymentsModel() {
	}

	public static PaymentsModel emptyInstance() {

		PaymentsModel p = new PaymentsModel();

		p.m_iPayments = new Integer(0);
		p.m_dPaymentsTotal = new Double(0.0);
		p.m_lpayments = new ArrayList<PaymentsLine>();
		p.salesPaymentLines = new ArrayList<PaymentsLine>();

		p.m_iSales = null;
		p.m_dSalesBase = null;
		p.m_dSalesTaxes = null;
		p.m_lsales = new ArrayList<SalesLine>();

		return p;
	}

	public static PaymentsModel loadInstance(AppView app) throws BasicException {
		return loadInstance(app, app.getActiveCashIndex(), app.getProperties().getHost(), app.getActiveCashSequence(),
				app.getActiveCashDateStart(), null);
	}

	public static PaymentsModel loadInstance(AppView app, ClosedCashInfo closed) throws BasicException {
		return loadInstance(app, closed.getMoney(), closed.getHost(), closed.getSequence(), closed.getDateStart(),
				closed.getDateEnd());
	}

	public static PaymentsModel loadInstance(AppView app, String money, String host, int seq, Date dateStart,
			Date dateEnd) throws BasicException {

		PaymentsModel p = new PaymentsModel();

		// Propiedades globales
		p.m_sHost = host;
		p.m_iSeq = seq;
		p.m_dDateStart = dateStart;
		p.m_dDateEnd = dateEnd;

		// Keep operational payment totals/counts, including manual drawer movements,
		// separate from sales takings. Internal voucher movements remain excluded.
		Object[] valtickets = (Object[]) new StaticSentence(app.getSession(), "SELECT COUNT(P.PAYMENT), SUM(P.TOTAL), "
				+ "COUNT(DISTINCT CASE WHEN T.TICKETTYPE IN (0, 1) THEN T.ID ELSE NULL END), "
				+ "SUM(CASE WHEN T.TICKETTYPE IN (0, 1) AND P.PAYMENT NOT IN ('cashin', 'cashout') THEN P.TOTAL ELSE 0 END) "
				+ "FROM RECEIPTS R LEFT JOIN TICKETS T ON T.ID = R.ID "
				+ "LEFT JOIN PAYMENTS P ON P.RECEIPT = R.ID AND P.PAYMENT NOT IN ('paperin', 'paperout') "
				+ "WHERE R.MONEY = ?", SerializerWriteString.INSTANCE,
				new SerializerReadBasic(new Datas[]{Datas.INT, Datas.DOUBLE, Datas.INT, Datas.DOUBLE})).find(money);

		if (valtickets == null) {
			p.m_iPayments = new Integer(0);
			p.m_dPaymentsTotal = new Double(0.0);
		} else {
			p.m_iPayments = (Integer) valtickets[0];
			p.m_dPaymentsTotal = valtickets[1] == null ? new Double(0.0) : (Double) valtickets[1];
			p.receiptCount = (Integer) valtickets[2];
			p.salesPaymentsTotal = valtickets[3] == null ? 0.0 : (Double) valtickets[3];
		}

		List l = new StaticSentence(app.getSession(),
				"SELECT PAYMENTS.PAYMENT, SUM(PAYMENTS.TOTAL), PAYMENTS.PAYMENTLABEL, COUNT(*) "
						+ "FROM PAYMENTS, RECEIPTS " + "WHERE PAYMENTS.RECEIPT = RECEIPTS.ID AND RECEIPTS.MONEY = ? "
						+ "GROUP BY PAYMENTS.PAYMENT, PAYMENTS.PAYMENTLABEL",
				SerializerWriteString.INSTANCE, new SerializerReadClass(PaymentsModel.PaymentsLine.class)) // new
																											// SerializerReadBasic(new
																											// Datas[]
																											// {Datas.STRING,
																											// Datas.DOUBLE}))
				.list(money);

		if (l == null) {
			p.m_lpayments = new ArrayList();
		} else {
			p.m_lpayments = l;
		}
		p.salesPaymentLines = new StaticSentence(app.getSession(),
				"SELECT P.PAYMENT, SUM(P.TOTAL), P.PAYMENTLABEL, COUNT(*) FROM PAYMENTS P "
						+ "JOIN RECEIPTS R ON R.ID = P.RECEIPT JOIN TICKETS T ON T.ID = R.ID "
						+ "WHERE R.MONEY = ? AND T.TICKETTYPE IN (0, 1) "
						+ "AND P.PAYMENT NOT IN ('paperin', 'paperout', 'cashin', 'cashout') "
						+ "GROUP BY P.PAYMENT, P.PAYMENTLABEL",
				SerializerWriteString.INSTANCE, new SerializerReadClass(PaymentsModel.PaymentsLine.class)).list(money);

		// Sales
		Object[] recsales = (Object[]) new StaticSentence(app.getSession(),
				"SELECT COUNT(DISTINCT RECEIPTS.ID), SUM(TICKETLINES.UNITS * TICKETLINES.PRICE) "
						+ "FROM RECEIPTS, TICKETLINES WHERE RECEIPTS.ID = TICKETLINES.TICKET AND RECEIPTS.MONEY = ?",
				SerializerWriteString.INSTANCE, new SerializerReadBasic(new Datas[]{Datas.INT, Datas.DOUBLE}))
				.find(money);
		if (recsales == null) {
			p.m_iSales = null;
			p.m_dSalesBase = null;
		} else {
			p.m_iSales = (Integer) recsales[0];
			p.m_dSalesBase = (Double) recsales[1];
		}

		// Taxes
		Object[] rectaxes = (Object[]) new StaticSentence(app.getSession(),
				"SELECT SUM(TAXLINES.AMOUNT) "
						+ "FROM RECEIPTS, TAXLINES WHERE RECEIPTS.ID = TAXLINES.RECEIPT AND RECEIPTS.MONEY = ?",
				SerializerWriteString.INSTANCE, new SerializerReadBasic(new Datas[]{Datas.DOUBLE})).find(money);
		if (rectaxes == null) {
			p.m_dSalesTaxes = null;
		} else {
			p.m_dSalesTaxes = (Double) rectaxes[0];
		}

		p.m_lsales = loadCategorySales(app, money);

		// Billing is money in (cash/card), not ticket lines paid with a voucher.
		Object[] recbilling = (Object[]) new StaticSentence(app.getSession(),
				"SELECT SUM(PAYMENTS.TOTAL) FROM PAYMENTS, RECEIPTS, TICKETS "
						+ "WHERE PAYMENTS.RECEIPT = RECEIPTS.ID AND TICKETS.ID = RECEIPTS.ID "
						+ "AND TICKETS.TICKETTYPE IN (0, 1) AND RECEIPTS.MONEY = ? "
						+ "AND PAYMENTS.PAYMENT IN ('cash', 'magcard', 'cheque', 'externalvoucher', 'cashrefund', 'magcardrefund', 'chequerefund')",
				SerializerWriteString.INSTANCE, new SerializerReadBasic(new Datas[]{Datas.DOUBLE})).find(money);
		double moneyIn = (recbilling == null || recbilling[0] == null) ? 0.0 : ((Double) recbilling[0]).doubleValue();
		double origBase = p.m_dSalesBase == null ? 0.0 : p.m_dSalesBase.doubleValue();
		double origTax = p.m_dSalesTaxes == null ? 0.0 : p.m_dSalesTaxes.doubleValue();
		double origGross = origBase + origTax;
		if (origGross == 0.0) {
			p.m_dSalesBase = new Double(moneyIn);
			p.m_dSalesTaxes = new Double(0.0);
		} else {
			double scale = moneyIn / origGross;
			p.m_dSalesTaxes = new Double(origTax * scale);
			p.m_dSalesBase = new Double(moneyIn - p.m_dSalesTaxes.doubleValue());
			for (SalesLine line : p.m_lsales) {
				line.scale(scale);
			}
		}

		return p;
	}

	/**
	 * A category row describes sales, not the sum of child-tax assessment bases.
	 * Allocate stored child tax amounts to the tax rule selected on the sale line,
	 * as the product-sales report does. Even cascading children therefore retain
	 * one original net sale base; their stored tax amounts are never recalculated.
	 */
	private static List<SalesLine> loadCategorySales(AppView app, String money) throws BasicException {
		List<Object[]> definitions = new StaticSentence(app.getSession(),
				"SELECT T.ID, T.PARENTID, C.NAME FROM TAXES T JOIN TAXCATEGORIES C ON C.ID = T.CATEGORY", null,
				new SerializerReadBasic(new Datas[]{Datas.STRING, Datas.STRING, Datas.STRING})).list();
		Map<String, Object[]> taxes = new HashMap<>();
		for (Object[] definition : definitions)
			taxes.put((String) definition[0], definition);

		List<Object[]> bases = new StaticSentence(app.getSession(),
				"SELECT L.TICKET, L.TAXID, SUM(L.UNITS * L.PRICE) FROM TICKETLINES L "
						+ "JOIN RECEIPTS R ON R.ID = L.TICKET WHERE R.MONEY = ? GROUP BY L.TICKET, L.TAXID",
				SerializerWriteString.INSTANCE,
				new SerializerReadBasic(new Datas[]{Datas.STRING, Datas.STRING, Datas.DOUBLE})).list(money);
		Map<String, Set<String>> selectedTaxes = new HashMap<>();
		Map<String, SalesLine> categories = new TreeMap<>();
		for (Object[] row : bases) {
			String taxId = (String) row[1];
			Object[] definition = taxes.get(taxId);
			if (definition == null)
				continue;
			selectedTaxes.computeIfAbsent((String) row[0], ignored -> new HashSet<>()).add(taxId);
			SalesLine category = categories.computeIfAbsent((String) definition[2], SalesLine::new);
			category.base += row[2] == null ? 0.0 : (Double) row[2];
		}

		List<Object[]> amounts = new StaticSentence(app.getSession(),
				"SELECT L.RECEIPT, L.TAXID, SUM(L.AMOUNT) FROM TAXLINES L JOIN RECEIPTS R ON R.ID = L.RECEIPT "
						+ "WHERE R.MONEY = ? GROUP BY L.RECEIPT, L.TAXID",
				SerializerWriteString.INSTANCE,
				new SerializerReadBasic(new Datas[]{Datas.STRING, Datas.STRING, Datas.DOUBLE})).list(money);
		for (Object[] row : amounts) {
			String taxId = (String) row[1];
			Object[] original = taxes.get(taxId);
			Object[] definition = original;
			Set<String> selected = selectedTaxes.getOrDefault((String) row[0], Collections.emptySet());
			Set<String> visited = new HashSet<>();
			while (definition != null && !selected.contains(taxId) && visited.add(taxId)) {
				taxId = (String) definition[1];
				definition = taxes.get(taxId);
			}
			// Retain tax-only historical entries even when their sale line is absent.
			if (definition == null || !selected.contains(taxId))
				definition = original;
			if (definition != null) {
				SalesLine category = categories.computeIfAbsent((String) definition[2], SalesLine::new);
				category.m_SalesTaxes += row[2] == null ? 0.0 : (Double) row[2];
			}
		}
		return new ArrayList<>(categories.values());
	}

	public int getPayments() {
		return m_iPayments.intValue();
	}

	public double getTotal() {
		return m_dPaymentsTotal.doubleValue();
	}

	/** Sales receipt count and total captured by the same aggregate query. */
	public int getReceiptCount() {
		return receiptCount;
	}

	public double getSalesPaymentsTotal() {
		return salesPaymentsTotal;
	}

	public java.util.List<PaymentsLine> getSalesPaymentLines() {
		return salesPaymentLines;
	}

	public String getHost() {
		return m_sHost;
	}

	public int getSequence() {
		return m_iSeq;
	}

	public Date getDateStart() {
		return m_dDateStart;
	}

	public void setDateEnd(Date dValue) {
		m_dDateEnd = dValue;
	}

	public Date getDateEnd() {
		return m_dDateEnd;
	}

	public String printHost() {
		return StringUtils.encodeXML(m_sHost);
	}

	public String printSequence() {
		return Formats.INT.formatValue(m_iSeq);
	}

	public String printDateStart() {
		return Formats.TIMESTAMP.formatValue(m_dDateStart);
	}

	public String printDateEnd() {
		return Formats.TIMESTAMP.formatValue(m_dDateEnd);
	}

	public String printPayments() {
		return Formats.INT.formatValue(m_iPayments);
	}

	public String printPaymentsTotal() {
		return Formats.CURRENCY.formatValue(m_dPaymentsTotal);
	}

	public double getExpectedCash() {
		double expected = 0.0;
		for (PaymentsLine line : m_lpayments) {
			String type = line.getType();
			Double value = line.getValue();
			if (value != null && ("cash".equals(type) || "cashrefund".equals(type) || "cashin".equals(type)
					|| "cashout".equals(type))) {
				expected += value;
			}
		}
		return expected;
	}

	public String printExpectedCash() {
		return Formats.CURRENCY.formatValue(getExpectedCash());
	}

	public String printExpectedCashLabel() {
		return AppLocal.getIntString("closecash.expected");
	}

	public List<PaymentsLine> getPaymentLines() {
		return m_lpayments;
	}

	public int getSales() {
		return m_iSales == null ? 0 : m_iSales.intValue();
	}

	public String printSales() {
		return Formats.INT.formatValue(m_iSales);
	}

	public String printSalesBase() {
		return Formats.CURRENCY.formatValue(m_dSalesBase);
	}

	public double getSalesBase() {
		return m_dSalesBase == null ? 0.0 : m_dSalesBase;
	}

	public double getSalesTaxes() {
		return m_dSalesTaxes == null ? 0.0 : m_dSalesTaxes;
	}

	public String printSalesSubtotal() {
		return printSalesBase();
	}

	public String printSalesTaxes() {
		return Formats.CURRENCY.formatValue(m_dSalesTaxes);
	}

	public String printSalesTotal() {
		return Formats.CURRENCY
				.formatValue((m_dSalesBase == null || m_dSalesTaxes == null) ? null : m_dSalesBase + m_dSalesTaxes);
	}

	public List<SalesLine> getSaleLines() {
		return m_lsales;
	}

	public AbstractTableModel getPaymentsModel() {
		return new AbstractTableModel() {
			public String getColumnName(int column) {
				return AppLocal.getIntString(PAYMENTHEADERS[column]);
			}

			public int getRowCount() {
				return m_lpayments.size();
			}

			public int getColumnCount() {
				return PAYMENTHEADERS.length;
			}

			public Object getValueAt(int row, int column) {
				PaymentsLine l = m_lpayments.get(row);
				switch (column) {
					case 0 :
						return l.printType();
					case 1 :
						return l.getValue();
					default :
						return null;
				}
			}
		};
	}

	public static class SalesLine implements SerializableRead {

		private String m_SalesTaxName;
		private Double m_SalesTaxes;
		private Double base;

		public SalesLine() {
		}

		private SalesLine(String name) {
			m_SalesTaxName = name;
			base = 0.0;
			m_SalesTaxes = 0.0;
		}

		public void readValues(DataRead dr) throws BasicException {
			m_SalesTaxName = dr.getString(1);
			m_SalesTaxes = dr.getDouble(2);
			base = dr.getDouble(3);
		}

		public String printTaxName() {
			return m_SalesTaxName;
		}

		public String printTaxes() {
			return Formats.CURRENCY.formatValue(m_SalesTaxes);
		}

		public String getTaxName() {
			return m_SalesTaxName;
		}

		public Double getTaxes() {
			return m_SalesTaxes;
		}

		public double getBase() {
			return base == null ? 0.0 : base;
		}

		private void scale(double factor) {
			if (base != null) {
				base *= factor;
			}
			if (m_SalesTaxes != null) {
				m_SalesTaxes = new Double(m_SalesTaxes.doubleValue() * factor);
			}
		}
	}

	public AbstractTableModel getSalesModel() {
		return new AbstractTableModel() {
			public String getColumnName(int column) {
				return AppLocal.getIntString(SALEHEADERS[column]);
			}

			public int getRowCount() {
				return m_lsales.size();
			}

			public int getColumnCount() {
				return SALEHEADERS.length;
			}

			public Object getValueAt(int row, int column) {
				SalesLine l = m_lsales.get(row);
				switch (column) {
					case 0 :
						return l.getTaxName();
					case 1 :
						return l.getTaxes();
					default :
						return null;
				}
			}
		};
	}

	public static class PaymentsLine implements SerializableRead {

		private String m_PaymentType;
		private Double m_PaymentValue;
		private String m_PaymentLabel;
		private int movements;

		public void readValues(DataRead dr) throws BasicException {
			m_PaymentType = dr.getString(1);
			m_PaymentValue = dr.getDouble(2);
			m_PaymentLabel = dr.getString(3);
			movements = dr.getInt(4);
		}

		public int getMovements() {
			return movements;
		}

		public String printType() {
			return com.openbravo.pos.payment.ExternalVoucher.PAYMENT.equals(m_PaymentType)
					? com.openbravo.pos.payment.ExternalVoucher.name(m_PaymentLabel)
					: AppLocal.getIntString("transpayment." + m_PaymentType);
		}

		public String getType() {
			return m_PaymentType;
		}

		public String printValue() {
			return Formats.CURRENCY.formatValue(m_PaymentValue);
		}

		public Double getValue() {
			return m_PaymentValue;
		}
	}
}
