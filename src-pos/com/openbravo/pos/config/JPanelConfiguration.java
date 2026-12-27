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

package com.openbravo.pos.config;

import javax.swing.*;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;

import com.openbravo.pos.forms.*;
import com.openbravo.data.gui.MessageInf;
import com.openbravo.data.gui.JMessageDialog;
import com.openbravo.data.gui.JConfirmationDialog;
import com.openbravo.pos.ticket.LoyaltyConfiguration;
import com.openbravo.pos.ticket.LoyaltyStamps;
import com.openbravo.pos.ticket.LoyaltySettings;
import com.openbravo.pos.payment.ExternalVoucher;

/**
 *
 * @author adrianromero
 */
public class JPanelConfiguration extends JPanel implements JPanelView {

	private List<PanelConfig> m_panelconfig;

	private AppConfig config;
	private DataLogicSystem loyaltyDataLogic;
	private JPanelConfigPayment paymentPanel;
	private JPanelConfigNotifications notificationsPanel;
	private Session loyaltySession;
	private Session settingsSession;

	/** Creates new form JPanelConfiguration */
	public JPanelConfiguration(AppView app) {
		this((AppConfig) app.getProperties());
	}

	public JPanelConfiguration(AppConfig props) {

		config = props;

		initComponents();

		// Inicio lista de paneles
		m_panelconfig = new ArrayList<PanelConfig>();
		m_panelconfig.add(new JPanelConfigDatabase());
		m_panelconfig.add(new JPanelConfigGeneral());
		m_panelconfig.add(new JPanelConfigLoyalty());
		m_panelconfig.add(new JPanelConfigLocale());
		paymentPanel = new JPanelConfigPayment();
		m_panelconfig.add(paymentPanel);
		notificationsPanel = new JPanelConfigNotifications();
		m_panelconfig.add(notificationsPanel);

		// paneles auxiliares
		for (PanelConfig c : m_panelconfig) {
			m_jConfigOptions.add(c.getConfigComponent());
		}
	}

	private void restoreProperties() {

		try {
			if (settingsSession == null) {
				throw new SQLException(AppLocal.getIntString("message.startupdatabase", ""));
			}
			TerminalConfiguration.restoreDefaults(config, settingsSession);
			loadProperties();
		} catch (SQLException e) {
			JMessageDialog.showMessage(this,
					new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("message.cannotsaveconfig"), e));
		}
	}

	private void loadProperties() {

		try {
			if (settingsSession == null) {
				settingsSession = AppViewConnection.createSession(config);
			}
			TerminalConfiguration.load(config, settingsSession);
			BackupPolicy policy = BackupPolicy.load(settingsSession);
			config.setProperty("backup.daily", Boolean.toString(policy.isEnabled()));
			config.setProperty("backup.hour", Integer.toString(policy.getHour()));
			config.setProperty("backup.retention", Integer.toString(policy.getRetentionDays()));
			config.setProperty("backup.central", Boolean.toString(config.getHost().equals(policy.getTerminalId())));
		} catch (BasicException | SQLException e) {
			JMessageDialog.showMessage(this, new MessageInf(MessageInf.SGN_DANGER,
					AppLocal.getIntString("message.startupdatabase", e.getMessage()), e));
		}
		loadLoyaltyDatabaseProperties();
		loadExternalVoucherDatabaseProperties();
		loadPickupMessage();

		// paneles auxiliares
		for (PanelConfig c : m_panelconfig) {
			c.loadProperties(config);
		}
	}

	private boolean saveProperties() {
		AppConfig pending = config.copy();
		boolean voucherNameChanged = paymentPanel.hasChanged();
		boolean pickupMessageChanged = notificationsPanel.hasChanged();

		// paneles auxiliares
		for (PanelConfig c : m_panelconfig) {
			c.saveProperties(pending);
		}

		try {
			if (settingsSession == null) {
				if (pickupMessageChanged)
					throw new SQLException(AppLocal.getIntString("pickup.config.unavailable"));
				preserveRecoveryVoucherName(config, pending, voucherNameChanged);
				ConfigurationStore.saveForDatabaseRecovery(pending);
				config.apply(pending);
				for (PanelConfig c : m_panelconfig) {
					c.markSaved();
				}
				JOptionPane.showMessageDialog(this, AppLocal.getIntString("message.restartchanges"),
						AppLocal.getIntString("message.title"), JOptionPane.INFORMATION_MESSAGE);
				return true;
			}
			BackupPolicy existing = BackupPolicy.load(settingsSession);
			String owner = "true".equals(pending.getProperty("backup.central"))
					? pending.getHost()
					: pending.getHost().equals(existing.getTerminalId()) ? null : existing.getTerminalId();
			if ("true".equals(pending.getProperty("backup.daily")) && owner == null) {
				throw new SQLException(AppLocal.getIntString("message.backupowner"));
			}
			int hour = Integer.parseInt(pending.getProperty("backup.hour"));
			int retention = Integer.parseInt(pending.getProperty("backup.retention"));
			settingsSession.begin();
			try {
				TerminalConfiguration.save(pending, settingsSession);
				if (pickupMessageChanged)
					com.openbravo.pos.inventory.PickupMessageSettings.save(settingsSession.getConnection(),
							pending.getProperty(com.openbravo.pos.inventory.PickupMessageSettings.KEY));
				BackupPolicy.save(settingsSession, "true".equals(pending.getProperty("backup.daily")), hour, retention,
						owner);
				if (loyaltyDataLogic != null || voucherNameChanged) {
					DataLogicSystem logic = new DataLogicSystem();
					logic.init(settingsSession);
					if (loyaltyDataLogic != null) {
						saveLoyaltyDatabaseProperties(logic, pending);
					}
					if (voucherNameChanged) {
						logic.setExternalVoucherName(pending.getProperty(ExternalVoucher.NAME_KEY));
					}
				}
				settingsSession.commit();
			} catch (SQLException | BasicException e) {
				settingsSession.rollback();
				throw e;
			}
			pending.setProperty(LoyaltyStamps.ENABLED_KEY, null);
			pending.setProperty(LoyaltyStamps.NAME_KEY, null);
			pending.setProperty(LoyaltyStamps.ELIGIBLE_SPEND_PER_STAMP_KEY, null);
			pending.setProperty(LoyaltyStamps.REDEMPTION_VALUE_KEY, null);
			pending.setProperty(ExternalVoucher.NAME_KEY, null);
			pending.setProperty(com.openbravo.pos.inventory.PickupMessageSettings.KEY, null);
			ConfigurationStore.save(pending);
			config.apply(pending);
			for (PanelConfig c : m_panelconfig) {
				c.markSaved();
			}
			JOptionPane.showMessageDialog(this, AppLocal.getIntString("message.restartchanges"),
					AppLocal.getIntString("message.title"), JOptionPane.INFORMATION_MESSAGE);
			return true;
		} catch (IOException | SQLException | BasicException | NumberFormatException e) {
			JMessageDialog.showMessage(this,
					new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("message.cannotsaveconfig"), e));
			return false;
		}
	}

	static void preserveRecoveryVoucherName(AppConfig current, AppConfig pending, boolean edited) {
		if (!edited) {
			pending.setProperty(ExternalVoucher.NAME_KEY, current.getProperty(ExternalVoucher.NAME_KEY));
		}
	}

	private void loadPickupMessage() {
		try {
			if (settingsSession == null)
				throw new SQLException("Database unavailable");
			config.setProperty(com.openbravo.pos.inventory.PickupMessageSettings.KEY,
					com.openbravo.pos.inventory.PickupMessageSettings.load(settingsSession.getConnection()));
			notificationsPanel.setAvailable(true);
		} catch (SQLException ex) {
			notificationsPanel.setAvailable(false);
		}
	}

	private void loadLoyaltyDatabaseProperties() {
		try {
			if (loyaltyDataLogic == null) {
				loyaltySession = AppViewConnection.createSession(config);
				loyaltyDataLogic = new DataLogicSystem();
				loyaltyDataLogic.init(loyaltySession);
			}
			Properties runtimeConfig = new Properties();
			LoyaltyConfiguration.apply(runtimeConfig, loyaltyDataLogic.getLoyaltySettings());
			copyIfPresent(runtimeConfig, config, LoyaltyStamps.ENABLED_KEY);
			copyIfPresent(runtimeConfig, config, LoyaltyStamps.NAME_KEY);
			copyIfPresent(runtimeConfig, config, LoyaltyStamps.ELIGIBLE_SPEND_PER_STAMP_KEY);
			copyIfPresent(runtimeConfig, config, LoyaltyStamps.REDEMPTION_VALUE_KEY);
		} catch (BasicException e) {
			// Loyalty stays disabled when the database is unavailable.
			loyaltyDataLogic = null;
			loyaltySession = null;
			config.setProperty(LoyaltyStamps.ENABLED_KEY, "false");
			config.setProperty(LoyaltyStamps.NAME_KEY, "");
		}
	}

	private void loadExternalVoucherDatabaseProperties() {
		if (settingsSession == null) {
			// A recovery-mode edit may have been saved in the local configuration.
			// Keep it until a database connection can persist the shared name.
			return;
		} else {
			DataLogicSystem logic = new DataLogicSystem();
			logic.init(settingsSession);
			config.setProperty(ExternalVoucher.NAME_KEY, logic.getExternalVoucherName());
		}
	}

	private void saveLoyaltyDatabaseProperties(DataLogicSystem logic, AppConfig pending) throws BasicException {
		logic.setLoyaltySettings(
				new LoyaltySettings(LoyaltyStamps.isEnabled(pending.getProperty(LoyaltyStamps.ENABLED_KEY)),
						LoyaltyStamps.name(pending.getProperty(LoyaltyStamps.NAME_KEY)),
						parse(pending.getProperty(LoyaltyStamps.ELIGIBLE_SPEND_PER_STAMP_KEY),
								LoyaltySettings.DEFAULT_ELIGIBLE_SPEND_PER_STAMP),
						parse(pending.getProperty(LoyaltyStamps.REDEMPTION_VALUE_KEY),
								LoyaltySettings.DEFAULT_REDEMPTION_VALUE)));
	}

	private static double parse(String value, double defaultValue) {
		try {
			double parsed = Double.parseDouble(value);
			return Double.isFinite(parsed) && parsed > 0.0 ? parsed : defaultValue;
		} catch (RuntimeException e) {
			return defaultValue;
		}
	}

	private static void copyIfPresent(AppProperties source, Properties target, String key) {
		String value = source.getProperty(key);
		if (value != null) {
			target.setProperty(key, value);
		}
	}

	private static void copyIfPresent(Properties source, AppConfig target, String key) {
		String value = source.getProperty(key);
		if (value != null) {
			target.setProperty(key, value);
		}
	}

	public void close() {
		if (settingsSession != null) {
			settingsSession.close();
			settingsSession = null;
		}
		if (loyaltySession != null) {
			loyaltySession.close();
			loyaltySession = null;
		}
	}

	public JComponent getComponent() {
		return this;
	}

	public String getTitle() {
		return AppLocal.getIntString("Menu.Configuration");
	}

	public void activate() throws BasicException {
		loadProperties();
	}

	public boolean deactivate() {

		boolean haschanged = false;
		for (PanelConfig c : m_panelconfig) {
			if (c.hasChanged()) {
				haschanged = true;
			}
		}

		if (haschanged) {
			int res = JConfirmationDialog.show(this, AppLocal.getIntString("message.wannasave"),
					AppLocal.getIntString("title.editor"), AppLocal.getIntString("confirm.cancel"),
					AppLocal.getIntString("confirm.discard"), AppLocal.getIntString("confirm.save"), false);
			if (res == JOptionPane.YES_OPTION) {
				return saveProperties();
			} else {
				return res == JOptionPane.NO_OPTION;
			}
		} else {
			return true;
		}
	}

	/**
	 * This method is called from within the constructor to initialize the form.
	 * WARNING: Do NOT modify this code. The content of this method is always
	 * regenerated by the Form Editor.
	 */
	// <editor-fold defaultstate="collapsed" desc="Generated
	// Code">//GEN-BEGIN:initComponents
	private void initComponents() {

		jScrollPane1 = new javax.swing.JScrollPane();
		m_jConfigOptions = new javax.swing.JPanel();
		jbtnCancel = new javax.swing.JButton();
		jbtnRestore = new javax.swing.JButton();
		jbtnSave = new javax.swing.JButton();

		m_jConfigOptions.setLayout(new javax.swing.BoxLayout(m_jConfigOptions, javax.swing.BoxLayout.Y_AXIS));
		jScrollPane1.setViewportView(m_jConfigOptions);

		jbtnCancel.setText(AppLocal.getIntString("Button.Restore")); // NOI18N
		jbtnCancel.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				jbtnCancelActionPerformed(evt);
			}
		});

		jbtnRestore.setText(AppLocal.getIntString("Button.Factory")); // NOI18N
		jbtnRestore.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				jbtnRestoreActionPerformed(evt);
			}
		});

		jbtnSave.setText(AppLocal.getIntString("Button.Save")); // NOI18N
		jbtnSave.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				jbtnSaveActionPerformed(evt);
			}
		});

		javax.swing.GroupLayout layout = new javax.swing.GroupLayout(this);
		this.setLayout(layout);
		layout.setHorizontalGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING).addGroup(
				javax.swing.GroupLayout.Alignment.TRAILING,
				layout.createSequentialGroup().addContainerGap()
						.addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
								.addComponent(jScrollPane1, javax.swing.GroupLayout.Alignment.LEADING,
										javax.swing.GroupLayout.DEFAULT_SIZE, 595, Short.MAX_VALUE)
								.addGroup(layout.createSequentialGroup().addComponent(jbtnSave)
										.addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
										.addComponent(jbtnRestore)
										.addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
										.addComponent(jbtnCancel)))
						.addContainerGap()));
		layout.setVerticalGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING).addGroup(
				javax.swing.GroupLayout.Alignment.TRAILING,
				layout.createSequentialGroup().addContainerGap()
						.addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 278, Short.MAX_VALUE)
						.addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
						.addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
								.addComponent(jbtnCancel).addComponent(jbtnRestore).addComponent(jbtnSave))
						.addContainerGap()));
	}// </editor-fold>//GEN-END:initComponents

	private void jbtnCancelActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_jbtnCancelActionPerformed

		if (JConfirmationDialog.show(this, AppLocal.getIntString("message.configrestore"),
				AppLocal.getIntString("message.title"), AppLocal.getIntString("confirm.cancel"),
				AppLocal.getIntString("confirm.restore"), true) == JOptionPane.YES_OPTION) {
			loadProperties();
		}

	}// GEN-LAST:event_jbtnCancelActionPerformed

	private void jbtnRestoreActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_jbtnRestoreActionPerformed

		if (JConfirmationDialog.show(this, AppLocal.getIntString("message.configfactory"),
				AppLocal.getIntString("message.title"), AppLocal.getIntString("confirm.cancel"),
				AppLocal.getIntString("confirm.restore"), true) == JOptionPane.YES_OPTION) {
			restoreProperties();
		}

	}// GEN-LAST:event_jbtnRestoreActionPerformed

	private void jbtnSaveActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_jbtnSaveActionPerformed

		saveProperties();

	}// GEN-LAST:event_jbtnSaveActionPerformed

	// Variables declaration - do not modify//GEN-BEGIN:variables
	private javax.swing.JScrollPane jScrollPane1;
	private javax.swing.JButton jbtnCancel;
	private javax.swing.JButton jbtnRestore;
	private javax.swing.JButton jbtnSave;
	private javax.swing.JPanel m_jConfigOptions;
	// End of variables declaration//GEN-END:variables

}
