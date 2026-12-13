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

import com.openbravo.basic.BasicException;
import com.openbravo.data.gui.JConfirmationDialog;
import com.openbravo.data.gui.MessageInf;
import com.openbravo.pos.forms.*;
import com.openbravo.pos.printer.TicketParser;
import com.openbravo.pos.printer.TicketPrinterException;
import com.openbravo.pos.scripting.*;
import java.util.Date;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.*;

/**
 * Cash-session overview. Closing retains the existing authorization/print flow.
 */
public class JPanelCloseMoney extends JPanel implements JPanelView, BeanFactoryApp {

	private static final Logger LOGGER = Logger.getLogger(JPanelCloseMoney.class.getName());
	private AppView m_App;
	private DataLogicSystem m_dlSystem;
	private PaymentsModel m_PaymentsToClose;
	private TicketParser m_TTP;
	private final CloseCashView overview;

	public JPanelCloseMoney() {
		super(new java.awt.BorderLayout());
		overview = new CloseCashView(() -> printPayments("Printer.PartialCash"), this::closeCash,
				() -> m_App.getAppUserView().showTask(com.openbravo.pos.sales.JPanelTicketSales.class.getName(),
						com.openbravo.pos.sales.JPanelTicketSales.class));
		add(overview);
	}

	public void init(AppView app) throws BeanFactoryException {
		m_App = app;
		m_dlSystem = app.getBean(DataLogicSystem.class);
		m_TTP = new TicketParser(app.getDeviceTicket(), m_dlSystem);
	}

	public Object getBean() {
		return this;
	}
	public JComponent getComponent() {
		return this;
	}
	public String getTitle() {
		return AppLocal.getIntString("Menu.CloseTPV");
	}
	public void activate() throws BasicException {
		loadData();
	}
	public boolean deactivate() {
		return true;
	}

	private void loadData() throws BasicException {
		m_PaymentsToClose = null;
		// Clear stale actions before querying; a failed refresh must not close old
		// data.
		overview.showUnavailable();
		m_App.refreshActiveCash();
		if (m_App.getActiveCashIndex() == null) {
			ClosedCashInfo latest = m_dlSystem.findLastClosedCash(m_App.getProperties().getHost());
			overview.showUnopened(latest);
		} else {
			m_PaymentsToClose = PaymentsModel.loadInstance(m_App);
			overview.showSession(m_PaymentsToClose);
		}
	}

	private void printPayments(String report) {
		if (m_PaymentsToClose == null)
			return;
		String sresource = m_dlSystem.getResourceAsXML(report);
		if (sresource == null) {
			new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("message.cannotprintticket")).show(this);
		} else {
			try {
				ScriptEngine script = ScriptFactory.getScriptEngine(ScriptFactory.VELOCITY);
				script.put("payments", m_PaymentsToClose);
				m_TTP.printTicket(script.eval(sresource).toString());
			} catch (ScriptException | TicketPrinterException e) {
				new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("message.cannotprintticket"), e)
						.show(this);
			}
		}
	}

	private void closeCash() {
		if (m_App.getActiveCashIndex() == null || m_PaymentsToClose == null)
			return;
		LOGGER.info("event=cash_close_start cashId=" + m_App.getActiveCashIndex() + " sequence="
				+ m_App.getActiveCashSequence());
		if (!SupervisorAuthorization.authorize(this, m_App, AppLocal.getIntString("message.authorizedcash"))) {
			LOGGER.warning("event=cash_close_denied reason=supervisor_authorization");
			return;
		}
		int res = JConfirmationDialog.show(this, AppLocal.getIntString("message.wannaclosecash"),
				AppLocal.getIntString("message.title"), AppLocal.getIntString("confirm.cancel"),
				AppLocal.getIntString("confirm.closecash"), false);
		if (res == JOptionPane.YES_OPTION) {
			try {
				String cashId = m_App.getActiveCashIndex();
				Date dNow = CashSession.close(m_App.getSession(), m_App.getProperties().getHost(), cashId);
				m_App.setActiveCash(null, 0, null, null);
				m_PaymentsToClose.setDateEnd(dNow);
				printPayments("Printer.CloseCash");
				JOptionPane.showMessageDialog(this, AppLocal.getIntString("message.closecashok"),
						AppLocal.getIntString("message.title"), JOptionPane.INFORMATION_MESSAGE);
				DatabaseBackup.runDailyBackupIfDue(m_App.getProperties());
				LOGGER.info("event=cash_close_success cashId=" + cashId);
			} catch (BasicException e) {
				LOGGER.log(Level.SEVERE, "event=cash_close_failed phase=close_cash", e);
				new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.cannotclosecash"), e).show(this);
			}
			try {
				loadData();
			} catch (BasicException e) {
				new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("label.noticketstoclose"), e).show(this);
			}
		} else {
			LOGGER.info("event=cash_close_cancelled reason=confirmation");
		}
	}
}
