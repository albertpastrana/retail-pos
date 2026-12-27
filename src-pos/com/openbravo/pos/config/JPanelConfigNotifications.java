package com.openbravo.pos.config;

import com.openbravo.data.user.DirtyManager;
import com.openbravo.pos.forms.AppConfig;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.inventory.PickupMessageSettings;
import java.awt.BorderLayout;
import java.awt.Component;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/** One plain, shop-wide pickup message; no template language. */
public final class JPanelConfigNotifications extends JPanel implements PanelConfig {
	private final DirtyManager dirty = new DirtyManager();
	private final JTextArea message = new JTextArea(4, 38);
	private final JTextArea help = new JTextArea(2, 38);

	public JPanelConfigNotifications() {
		super(new BorderLayout(8, 8));
		setBorder(BorderFactory.createTitledBorder(AppLocal.getIntString("pickup.config.title")));
		JLabel label = new JLabel(AppLocal.getIntString("pickup.config.message"));
		label.setLabelFor(message);
		message.setName("pickup.config.message");
		message.setLineWrap(true);
		message.setWrapStyleWord(true);
		message.getDocument().addDocumentListener(dirty);
		add(label, BorderLayout.NORTH);
		add(new JScrollPane(message), BorderLayout.CENTER);
		help.setLineWrap(true);
		help.setWrapStyleWord(true);
		help.setEditable(false);
		help.setFocusable(false);
		help.setOpaque(false);
		help.setText(AppLocal.getIntString("pickup.config.help"));
		add(help, BorderLayout.SOUTH);
	}

	public void setAvailable(boolean available) {
		message.setEnabled(available);
		message.setToolTipText(available ? null : AppLocal.getIntString("pickup.config.unavailable"));
		help.setText(AppLocal.getIntString(available ? "pickup.config.help" : "pickup.config.unavailable"));
	}

	@Override
	public void loadProperties(AppConfig config) {
		message.setText(PickupMessageSettings.message(config.getProperty(PickupMessageSettings.KEY)));
		dirty.setDirty(false);
	}

	@Override
	public void saveProperties(AppConfig config) {
		config.setProperty(PickupMessageSettings.KEY, PickupMessageSettings.message(message.getText()));
	}

	@Override
	public void markSaved() {
		dirty.setDirty(false);
	}

	@Override
	public boolean hasChanged() {
		return dirty.isDirty();
	}

	@Override
	public Component getConfigComponent() {
		return this;
	}
}
