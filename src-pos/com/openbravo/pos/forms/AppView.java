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

package com.openbravo.pos.forms;

import java.util.Date;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.printer.*;

/**
 *
 * @author adrianromero
 */
public interface AppView {

	public DeviceTicket getDeviceTicket();

	public Session getSession();
	public AppProperties getProperties();
	public <T> T getBean(Class<T> beanClass) throws BeanFactoryException;

	public void setActiveCash(String value, int iSeq, Date dStart, Date dEnd);
	public String getActiveCashIndex();
	public int getActiveCashSequence();
	public Date getActiveCashDateStart();
	public Date getActiveCashDateEnd();

	default void refreshActiveCash() throws com.openbravo.basic.BasicException {
		CashSession active = CashSession.find(getSession(), getProperties().getHost());
		if (active == null) {
			setActiveCash(null, 0, null, null);
		} else {
			active.applyTo(this);
		}
	}

	public String getInventoryLocation();

	public void waitCursorBegin();
	public void waitCursorEnd();

	public AppUserView getAppUserView();
}
