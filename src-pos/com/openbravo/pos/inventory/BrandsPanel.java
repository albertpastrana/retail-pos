package com.openbravo.pos.inventory;

import com.openbravo.basic.BasicException;
import com.openbravo.data.gui.JConfirmationDialog;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.forms.BeanFactoryApp;
import com.openbravo.pos.forms.BeanFactoryException;
import com.openbravo.pos.forms.JPanelView;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;

/**
 * Manager-only catalogue correction, with explicit merge and rule decisions.
 */
public class BrandsPanel extends JPanel implements JPanelView, BeanFactoryApp {

	private BrandService service;
	private final BrandsModel model = new BrandsModel();
	private final JTable table = new JTable(model);
	private final TableRowSorter<BrandsModel> sorter = new TableRowSorter<>(model);
	private final JTextField search = new JTextField(22);
	private final JButton rename = new JButton(tr("brands.rename")) {
		@Override
		public Dimension getPreferredSize() {
			Dimension size = super.getPreferredSize();
			size.height = Math.max(48, size.height);
			return size;
		}
	};
	private final JLabel status = new JLabel();

	public BrandsPanel() {
		super(new BorderLayout(12, 12));
		setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		JPanel toolbar = new JPanel(new BorderLayout(12, 0));
		JLabel label = new JLabel(tr("brands.search"));
		label.setLabelFor(search);
		search.setName("brands.search");
		search.getAccessibleContext().setAccessibleName(label.getText());
		JPanel filter = new JPanel(new BorderLayout(8, 0));
		filter.add(label, BorderLayout.WEST);
		filter.add(search, BorderLayout.CENTER);
		toolbar.add(filter, BorderLayout.CENTER);
		// Touch minimum is enforced above; width follows the current font/caption.
		rename.setName("brands.rename");
		rename.setEnabled(false);
		rename.addActionListener(e -> renameSelected());
		toolbar.add(rename, BorderLayout.EAST);
		add(toolbar, BorderLayout.NORTH);
		table.setName("brands.table");
		table.setRowSorter(sorter);
		table.setRowHeight(Math.max(48, table.getRowHeight()));
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		table.setFillsViewportHeight(true);
		table.getSelectionModel().addListSelectionListener(e -> rename.setEnabled(table.getSelectedRow() >= 0));
		JScrollPane scroll = new JScrollPane(table);
		scroll.setColumnHeaderView(table.getTableHeader());
		add(scroll, BorderLayout.CENTER);
		add(status, BorderLayout.SOUTH);
		search.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent e) {
				filter();
			}
			public void removeUpdate(DocumentEvent e) {
				filter();
			}
			public void changedUpdate(DocumentEvent e) {
				filter();
			}
		});
	}

	private static String tr(String key) {
		return AppLocal.getIntString(key);
	}

	private void filter() {
		String text = search.getText().trim();
		sorter.setRowFilter(text.isEmpty() ? null : RowFilter.regexFilter("(?iu)" + Pattern.quote(text), 0));
		updateStatus();
	}

	private void updateStatus() {
		status.setText(table.getRowCount() == 1
				? tr("brands.countOne")
				: AppLocal.getIntString("brands.count", table.getRowCount()));
	}

	@Override
	public void init(AppView app) throws BeanFactoryException {
		service = new BrandService(app.getSession(), () -> app.getAppUserView().getUser());
	}

	@Override
	public Object getBean() {
		return this;
	}
	@Override
	public String getTitle() {
		return tr("Menu.Brands");
	}
	@Override
	public JComponent getComponent() {
		return this;
	}
	@Override
	public boolean deactivate() {
		return true;
	}
	@Override
	public void activate() throws BasicException {
		try {
			model.rows = service.findAll();
			model.fireTableDataChanged();
			updateStatus();
		} catch (Exception error) {
			model.rows = List.of();
			model.fireTableDataChanged();
			throw new BasicException(tr("brands.loadError"), error);
		}
	}

	private void renameSelected() {
		int selected = table.getSelectedRow();
		if (selected < 0)
			return;
		String oldName = model.rows.get(table.convertRowIndexToModel(selected)).name();
		Object entered = JConfirmationDialog.showInput(this, tr("brands.newName"), tr("brands.rename"),
				JOptionPane.PLAIN_MESSAGE, tr("confirm.cancel"), tr("brands.confirm"), null, oldName);
		if (entered == null)
			return;
		try {
			BrandService.Preview preview = service.preview(oldName, entered.toString());
			BrandService.RuleChoice choice = null;
			if (preview.ruleConflict()) {
				String source = AppLocal.getIntString("brands.keepRule", preview.oldName());
				String target = AppLocal.getIntString("brands.keepRule", preview.newName());
				Object answer = JConfirmationDialog.showInput(this, tr("brands.ruleConflict"), tr("brands.rename"),
						JOptionPane.WARNING_MESSAGE, tr("confirm.cancel"), AppLocal.getIntString("Button.OK"),
						new Object[]{source, target}, null);
				if (source.equals(answer))
					choice = BrandService.RuleChoice.KEEP_SOURCE;
				else if (target.equals(answer))
					choice = BrandService.RuleChoice.KEEP_TARGET;
				else
					return;
			}
			BrandService.Counts counts = preview.counts();
			String message = AppLocal.getIntString("brands.preview", preview.oldName(), preview.newName(),
					counts.products(), counts.rules(), counts.fallbackProducts(), counts.fallbackPrices());
			if (preview.merge())
				message += "\n\n" + tr("brands.mergeWarning");
			if (JConfirmationDialog.show(this, message, tr("brands.rename"), tr("confirm.cancel"), tr("brands.confirm"),
					false) != JOptionPane.YES_OPTION)
				return;
			service.rename(preview, choice);
			activate();
			status.setText(AppLocal.getIntString("brands.renamed", oldName, preview.newName()));
		} catch (Exception error) {
			JOptionPane.showMessageDialog(this, error.getMessage(), tr("brands.rename"), JOptionPane.ERROR_MESSAGE);
		}
	}

	private static final class BrandsModel extends AbstractTableModel {
		private List<BrandService.Brand> rows = List.of();
		@Override
		public int getRowCount() {
			return rows.size();
		}
		@Override
		public int getColumnCount() {
			return 2;
		}
		@Override
		public String getColumnName(int column) {
			return tr(column == 0 ? "label.prodbrand" : "brands.products");
		}
		@Override
		public Class<?> getColumnClass(int column) {
			return column == 0 ? String.class : Integer.class;
		}
		@Override
		public Object getValueAt(int row, int column) {
			return column == 0 ? rows.get(row).name() : rows.get(row).products();
		}
	}
}
