package com.openbravo.pos.customers;

import com.openbravo.basic.BasicException;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.data.gui.JConfirmationDialog;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.theme.RetailPOSColors;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

public class JCustomerFinder extends JDialog {

	private final DataLogicCustomers dlCustomers;
	private final JTextField searchField = new JTextField();
	private final Timer searchTimer;
	private final DefaultListModel<CustomerInfo> customersModel = new DefaultListModel<CustomerInfo>();
	private final JList<CustomerInfo> customers = new JList<CustomerInfo>(customersModel);
	private final JButton removeButton = new JButton();
	private CustomerInfo selectedCustomer;
	private boolean removeRequested;

	private JCustomerFinder(Window parent, DataLogicCustomers dlCustomers) {
		super(parent, ModalityType.APPLICATION_MODAL);
		this.dlCustomers = dlCustomers;
		searchTimer = new Timer(300, e -> executeSearch());
		searchTimer.setRepeats(false);
		setTitle(AppLocal.getIntString("customer.title"));
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		setLayout(new BorderLayout(8, 8));
		setResizable(false);

		JPanel search = new JPanel(new BorderLayout(5, 5));
		search.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
		search.add(new JLabel(AppLocal.getIntString("customer.find")), BorderLayout.WEST);
		searchField.putClientProperty("JTextField.placeholderText", AppLocal.getIntString("customer.find"));
		search.add(searchField, BorderLayout.CENTER);
		add(search, BorderLayout.NORTH);

		customers.setVisibleRowCount(7);
		add(new JScrollPane(customers), BorderLayout.CENTER);

		JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		JButton newButton = actionButton("customer.new");
		JButton cancelButton = actionButton("customer.cancel");
		JButton selectButton = actionButton("button.selectcustomer");
		removeButton.setText(AppLocal.getIntString("customer.remove"));
		sizeButton(removeButton);
		actions.add(cancelButton);
		actions.add(newButton);
		removeButton.setVisible(false);
		actions.add(removeButton);
		actions.add(selectButton);
		add(actions, BorderLayout.SOUTH);

		searchField.addActionListener(e -> executeSearch());
		searchField.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent event) {
				searchTimer.restart();
			}

			@Override
			public void removeUpdate(DocumentEvent event) {
				searchTimer.restart();
			}

			@Override
			public void changedUpdate(DocumentEvent event) {
				searchTimer.restart();
			}
		});
		selectButton.addActionListener(e -> selectCustomer());
		customers.addListSelectionListener(e -> selectButton.setEnabled(customers.getSelectedValue() != null));
		customers.addMouseListener(new java.awt.event.MouseAdapter() {
			@Override
			public void mouseClicked(java.awt.event.MouseEvent event) {
				if (event.getClickCount() == 2) {
					selectCustomer();
				}
			}
		});
		newButton.addActionListener(e -> createCustomer());
		removeButton.addActionListener(e -> {
			removeRequested = true;
			selectedCustomer = null;
			dispose();
		});
		cancelButton.addActionListener(e -> dispose());
		getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
				JComponent.WHEN_IN_FOCUSED_WINDOW);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowOpened(WindowEvent event) {
				searchField.requestFocusInWindow();
			}

			@Override
			public void windowClosed(WindowEvent event) {
				searchTimer.stop();
			}
		});
		selectButton.setEnabled(false);
		pack();
		// Keep room for search results, but never shrink content-sized translated
		// actions.
		setSize(Math.max(getWidth(), UIScale.scale(620)), Math.max(getHeight(), UIScale.scale(430)));
		// Centre the modal finder on the sales window that opened it.
		setLocationRelativeTo(parent);
	}

	public static JCustomerFinder getCustomerFinder(Component parent, DataLogicCustomers dlCustomers) {
		Window window = getWindow(parent);
		return new JCustomerFinder(window, dlCustomers);
	}

	public CustomerInfo getSelectedCustomer() {
		return selectedCustomer;
	}

	public boolean isRemoveRequested() {
		return removeRequested;
	}

	public void search(CustomerInfo customer) {
		selectedCustomer = null;
		removeRequested = false;
		searchField.setText(null);
		if (customer != null) {
			searchField.setText(customer.getName());
		}
		if (customer != null) {
			removeButton.setVisible(true);
		}
		searchTimer.stop();
		customersModel.clear();
		searchField.requestFocusInWindow();
	}

	private void executeSearch() {
		searchTimer.stop();
		try {
			customersModel.clear();
			List<CustomerInfo> result = dlCustomers.searchCustomers(searchField.getText());
			for (CustomerInfo customer : result) {
				customersModel.addElement(customer);
			}
			if (!result.isEmpty()) {
				customers.setSelectedIndex(0);
			}
		} catch (BasicException exception) {
			JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.finderror"),
					AppLocal.getIntString("customer.title"), JOptionPane.WARNING_MESSAGE);
		}
	}

	private void selectCustomer() {
		selectedCustomer = customers.getSelectedValue();
		if (selectedCustomer != null) {
			dispose();
		}
	}

	private void createCustomer() {
		searchTimer.stop();
		JTextField name = new JTextField(20);
		JTextField phone = new JTextField(20);
		String query = searchField.getText().trim();
		if (query.matches("[0-9+()\\s.\\-]+") && !CustomerInfo.normalizePhone(query).isEmpty()) {
			phone.setText(query);
		}
		if (!confirmCreateCustomer(name, phone)) {
			return;
		}
		String normalizedPhone = CustomerInfo.normalizePhone(phone.getText());
		if (name.getText().trim().isEmpty() || normalizedPhone.isEmpty()) {
			JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.required"),
					AppLocal.getIntString("customer.title"), JOptionPane.WARNING_MESSAGE);
			return;
		}
		try {
			List<CustomerInfo> existing = dlCustomers.findCustomersByPhone(normalizedPhone);
			if (!existing.isEmpty()) {
				StringBuilder message = new StringBuilder(AppLocal.getIntString("customer.duplicatePhone"))
						.append("\n");
				for (CustomerInfo c : existing)
					message.append(c.getName()).append("\n");
				int choice = JConfirmationDialog.show(this, message.toString(), AppLocal.getIntString("customer.title"),
						AppLocal.getIntString("customer.cancel"), AppLocal.getIntString("customer.selectExisting"),
						AppLocal.getIntString("customer.createAnyway"), false);
				if (choice == JOptionPane.NO_OPTION) {
					selectedCustomer = existing.get(0);
					dispose();
					return;
				}
				if (choice != JOptionPane.YES_OPTION)
					return;
			}
			CustomerInfoExt created = dlCustomers.createCustomer(name.getText(), normalizedPhone);
			selectedCustomer = created;
			dispose();
		} catch (BasicException exception) {
			JOptionPane.showMessageDialog(this, AppLocal.getIntString("customer.createerror"),
					AppLocal.getIntString("customer.title"), JOptionPane.WARNING_MESSAGE);
		}
	}

	private boolean confirmCreateCustomer(JTextField name, JTextField phone) {
		JDialog dialog = new JDialog(this, AppLocal.getIntString("customer.new"), ModalityType.APPLICATION_MODAL);
		dialog.setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		JPanel content = new JPanel(new BorderLayout(UIScale.scale(12), UIScale.scale(16)));
		content.setBorder(BorderFactory.createEmptyBorder(UIScale.scale(16), UIScale.scale(16), UIScale.scale(16),
				UIScale.scale(16)));
		JPanel fields = new JPanel(new GridBagLayout());
		GridBagConstraints constraints = new GridBagConstraints();
		constraints.anchor = GridBagConstraints.LINE_START;
		constraints.insets = new Insets(UIScale.scale(4), UIScale.scale(4), UIScale.scale(4), UIScale.scale(4));
		String[] labels = {"customer.name", "customer.phone"};
		JTextField[] inputs = {name, phone};
		for (int row = 0; row < inputs.length; row++) {
			constraints.gridy = row;
			constraints.gridx = 0;
			constraints.weightx = 0;
			constraints.fill = GridBagConstraints.NONE;
			JLabel label = new JLabel(AppLocal.getIntString(labels[row]));
			label.setLabelFor(inputs[row]);
			fields.add(label, constraints);
			constraints.gridx = 1;
			constraints.weightx = 1;
			constraints.fill = GridBagConstraints.HORIZONTAL;
			fields.add(inputs[row], constraints);
		}
		content.add(fields, BorderLayout.CENTER);
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIScale.scale(8), 0));
		JButton cancel = actionButton("customer.cancel");
		JButton create = actionButton("customer.create");
		RetailPOSColors.primaryButton(create);
		actions.add(cancel);
		actions.add(create);
		content.add(actions, BorderLayout.SOUTH);
		boolean[] accepted = {false};
		cancel.addActionListener(event -> dialog.dispose());
		create.addActionListener(event -> {
			accepted[0] = true;
			dialog.dispose();
		});
		dialog.setContentPane(content);
		dialog.getRootPane().setDefaultButton(create);
		dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"),
				JComponent.WHEN_IN_FOCUSED_WINDOW);
		dialog.addWindowListener(new WindowAdapter() {
			@Override
			public void windowOpened(WindowEvent event) {
				name.requestFocusInWindow();
			}
		});
		dialog.setResizable(false);
		dialog.pack();
		dialog.setLocationRelativeTo(this);
		try {
			dialog.setVisible(true);
			return accepted[0];
		} finally {
			dialog.dispose();
		}
	}

	private static JButton actionButton(String key) {
		JButton button = new JButton(AppLocal.getIntString(key));
		sizeButton(button);
		return button;
	}

	private static void sizeButton(JButton button) {
		Dimension preferred = button.getPreferredSize();
		Insets insets = button.getInsets();
		int textWidth = button.getFontMetrics(button.getFont()).stringWidth(button.getText());
		button.setPreferredSize(
				new Dimension(Math.max(preferred.width, textWidth + insets.left + insets.right + UIScale.scale(4)),
						Math.max(preferred.height, UIScale.scale(48))));
	}

	private static Window getWindow(Component parent) {
		if (parent == null) {
			return null;
		}
		if (parent instanceof Frame || parent instanceof Dialog) {
			return (Window) parent;
		}
		return getWindow(parent.getParent());
	}
}
