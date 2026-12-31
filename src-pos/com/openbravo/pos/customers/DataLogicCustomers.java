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

package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.DataParams;
import com.openbravo.data.loader.DataRead;
import com.openbravo.data.loader.Datas;
import com.openbravo.data.loader.PreparedSentence;
import com.openbravo.data.loader.SerializerRead;
import com.openbravo.data.loader.SerializerWriteParams;
import com.openbravo.data.loader.SerializerWriteString;
import com.openbravo.data.loader.Session;
import com.openbravo.data.loader.TableDefinition;
import com.openbravo.format.Formats;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.BeanFactoryDataSingle;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 *
 * @author adrianromero
 */
public class DataLogicCustomers extends BeanFactoryDataSingle {

	private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
	protected Session s;
	private TableDefinition tcustomers;

	public void init(Session s) {

		this.s = s;
		tcustomers = new TableDefinition(s, "CUSTOMERS",
				new String[]{"ID", "TAXID", "SEARCHKEY", "NAME", "NOTES", "VISIBLE", "CARD", "MAXDEBT", "CURDATE",
						"CURDEBT", "FIRSTNAME", "LASTNAME", "EMAIL", "PHONE", "PHONE2", "FAX", "ADDRESS", "ADDRESS2",
						"POSTAL", "CITY", "REGION", "COUNTRY", "TAXCATEGORY"},
				new String[]{"ID", AppLocal.getIntString("label.taxid"), AppLocal.getIntString("label.searchkey"),
						AppLocal.getIntString("label.name"), AppLocal.getIntString("label.notes"), "VISIBLE", "CARD",
						AppLocal.getIntString("label.maxdebt"), AppLocal.getIntString("label.curdate"),
						AppLocal.getIntString("label.curdebt"), AppLocal.getIntString("label.firstname"),
						AppLocal.getIntString("label.lastname"), AppLocal.getIntString("label.email"),
						AppLocal.getIntString("label.phone"), AppLocal.getIntString("label.phone2"),
						AppLocal.getIntString("label.fax"), AppLocal.getIntString("label.address"),
						AppLocal.getIntString("label.address2"), AppLocal.getIntString("label.postal"),
						AppLocal.getIntString("label.city"), AppLocal.getIntString("label.region"),
						AppLocal.getIntString("label.country"), "TAXCATEGORY"},
				new Datas[]{Datas.STRING, Datas.STRING, Datas.STRING, Datas.STRING, Datas.STRING, Datas.BOOLEAN,
						Datas.STRING, Datas.DOUBLE, Datas.TIMESTAMP, Datas.DOUBLE, Datas.STRING, Datas.STRING,
						Datas.STRING, Datas.STRING, Datas.STRING, Datas.STRING, Datas.STRING, Datas.STRING,
						Datas.STRING, Datas.STRING, Datas.STRING, Datas.STRING, Datas.STRING},
				new Formats[]{Formats.STRING, Formats.STRING, Formats.STRING, Formats.STRING, Formats.STRING,
						Formats.BOOLEAN, Formats.STRING, Formats.CURRENCY, Formats.TIMESTAMP, Formats.CURRENCY,
						Formats.STRING, Formats.STRING, Formats.STRING, Formats.STRING, Formats.STRING, Formats.STRING,
						Formats.STRING, Formats.STRING, Formats.STRING, Formats.STRING, Formats.STRING, Formats.STRING,
						Formats.STRING},
				new int[]{0});

	}

	public List<CustomerInfo> searchCustomers(final String value) throws BasicException {
		List<CustomerInfo> customers = new PreparedSentence(s,
				"SELECT ID, NAME, PHONE FROM CUSTOMERS WHERE VISIBLE = " + s.DB.TRUE() + " ORDER BY NAME", null,
				new SerializerRead() {
					public Object readValues(DataRead dr) throws BasicException {
						CustomerInfo c = new CustomerInfo(dr.getString(1));
						c.setName(dr.getString(2));
						c.setPhone(dr.getString(3));
						return c;
					}
				}).list();
		return filterCustomers(customers, value);
	}

	private static String normalizeSearchName(String value) {
		return COMBINING_MARKS.matcher(Normalizer.normalize(value, Normalizer.Form.NFD)).replaceAll("")
				.toLowerCase(Locale.ROOT);
	}

	private static <T extends CustomerInfo> List<T> filterCustomers(List<T> customers, String value) {
		String search = value == null ? "" : value.trim();
		String nameSearch = normalizeSearchName(search);
		String phoneSearch = CustomerInfo.normalizePhone(search);
		// Retain the existing LIKE wildcards, but quote all other regex characters.
		Pattern namePattern = Pattern
				.compile(Pattern.quote(nameSearch).replace("%", "\\E.*\\Q").replace("_", "\\E.\\Q"), Pattern.DOTALL);
		// Filter only after fetching candidates: SQL UPPER/LIKE can discard accented
		// matches before Java sees them, depending on the database collation.
		customers.removeIf(customer -> !(customer.getName() != null
				&& namePattern.matcher(normalizeSearchName(customer.getName())).find())
				&& (phoneSearch.isEmpty() || customer.getPhone() == null
						|| !customer.getPhone().contains(phoneSearch)));
		return customers;
	}

	public CustomerInfoExt createCustomer(final String name, final String phone) throws BasicException {
		return createCustomer(name, phone, null);
	}

	public CustomerInfoExt createCustomer(final String name, final String phone, final String notes)
			throws BasicException {
		return createCustomer(name, phone, notes, 100.0);
	}

	public CustomerInfoExt createCustomer(final String name, final String phone, final String notes,
			final double maxDebt) throws BasicException {
		final String id = UUID.randomUUID().toString();
		final String normalizedPhone = CustomerInfo.normalizePhone(phone);
		new PreparedSentence(s,
				"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, PHONE, NOTES, VISIBLE, MAXDEBT) VALUES (?, ?, ?, ?, ?, "
						+ s.DB.TRUE() + ", ?)",
				SerializerWriteParams.INSTANCE).exec(new DataParams() {
					public void writeValues() throws BasicException {
						setString(1, id);
						setString(2, id);
						setString(3, name.trim());
						setString(4, normalizedPhone);
						setString(5, notes);
						setDouble(6, maxDebt);
					}
				});
		CustomerInfoExt customer = new CustomerInfoExt(id);
		customer.setName(name.trim());
		customer.setPhone(normalizedPhone);
		customer.setNotes(notes);
		customer.setVisible(true);
		customer.setMaxdebt(maxDebt);
		return customer;
	}

	public List<CustomerInfo> findCustomersByPhone(String phone) throws BasicException {
		final String normalized = CustomerInfo.normalizePhone(phone);
		return new PreparedSentence(s,
				"SELECT ID, NAME, PHONE FROM CUSTOMERS WHERE VISIBLE = " + s.DB.TRUE() + " AND PHONE = ? ORDER BY NAME",
				SerializerWriteParams.INSTANCE, new SerializerRead() {
					public Object readValues(DataRead dr) throws BasicException {
						CustomerInfo c = new CustomerInfo(dr.getString(1));
						c.setName(dr.getString(2));
						c.setPhone(dr.getString(3));
						return c;
					}
				}).list(new DataParams() {
					public void writeValues() throws BasicException {
						setString(1, normalized);
					}
				});
	}

	public List<CustomerInfoExt> searchCustomerSummaries(final String value) throws BasicException {
		return searchCustomerSummaries(value, false, false);
	}

	public CustomerInfo getCustomer(final String id) throws BasicException {
		return (CustomerInfo) new PreparedSentence(s, "SELECT ID, NAME, PHONE FROM CUSTOMERS WHERE ID = ?",
				SerializerWriteString.INSTANCE, new SerializerRead() {
					public Object readValues(DataRead dr) throws BasicException {
						CustomerInfo customer = new CustomerInfo(dr.getString(1));
						customer.setName(dr.getString(2));
						customer.setPhone(dr.getString(3));
						return customer;
					}
				}).find(id);
	}

	public List<CustomerInfoExt> searchCustomerSummaries(final String value, final boolean debtOnly,
			final boolean includeInactive) throws BasicException {
		List<CustomerInfoExt> customers = new PreparedSentence(s,
				"SELECT ID, NAME, PHONE, NOTES, CURDEBT, MAXDEBT, VISIBLE FROM CUSTOMERS WHERE "
						+ (includeInactive ? "1 = 1" : "VISIBLE = " + s.DB.TRUE())
						+ (debtOnly ? " AND COALESCE(CURDEBT, 0) > 0" : "") + " ORDER BY NAME",
				null, new SerializerRead() {
					public Object readValues(DataRead dr) throws BasicException {
						CustomerInfoExt c = new CustomerInfoExt(dr.getString(1));
						c.setName(dr.getString(2));
						c.setPhone(dr.getString(3));
						c.setNotes(dr.getString(4));
						c.setCurdebt(dr.getDouble(5));
						c.setMaxdebt(dr.getDouble(6));
						c.setVisible(dr.getBoolean(7).booleanValue());
						return c;
					}
				}).list();
		return filterCustomers(customers, value);
	}

	public int updateCustomer(final CustomerInfoExt customer) throws BasicException {
		return new PreparedSentence(s,
				"UPDATE CUSTOMERS SET NAME = ?, PHONE = ?, NOTES = ?, MAXDEBT = ?, VISIBLE = ? WHERE ID = ?",
				SerializerWriteParams.INSTANCE).exec(new DataParams() {
					public void writeValues() throws BasicException {
						setString(1, customer.getName());
						setString(2, CustomerInfo.normalizePhone(customer.getPhone()));
						setString(3, customer.getNotes());
						setDouble(4, customer.getMaxdebt() == null ? 0.0 : customer.getMaxdebt());
						setBoolean(5, customer.isVisible());
						setString(6, customer.getId());
					}
				});
	}

	public int deleteCustomer(final String id) throws BasicException {
		return new PreparedSentence(s, "UPDATE CUSTOMERS SET VISIBLE = " + s.DB.FALSE() + " WHERE ID = ?",
				SerializerWriteParams.INSTANCE).exec(new DataParams() {
					public void writeValues() throws BasicException {
						setString(1, id);
					}
				});
	}

	public final TableDefinition getTableCustomers() {
		return tcustomers;
	}
}
