package com.openbravo.pos.inventory;

import com.openbravo.basic.BasicException;
import com.openbravo.data.gui.MessageInf;
import com.openbravo.data.user.BrowseListener;
import com.openbravo.data.user.BrowsableEditableData;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.DataLogicSales;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.GraphicsEnvironment;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JLabel;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.ListModel;
import javax.swing.UIManager;
import javax.swing.AbstractAction;
import javax.swing.DropMode;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.TransferHandler;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeSelectionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeCellRenderer;
import javax.swing.tree.TreePath;

final class CategoryTreeNavigator extends JPanel implements CategoryNavigator, BrowseListener, TreeSelectionListener {
	private final BrowsableEditableData data;
	private final DataLogicSales sales;
	private final JTree tree;
	private String filter = "";
	private String[] filterTerms = new String[0];
	private boolean updating;
	private int matchCount;
	private int totalCount;
	private final JLabel results = new JLabel();
	private final JLabel orderHint = new JLabel();

	CategoryTreeNavigator(BrowsableEditableData data, DataLogicSales sales) {
		this.data = data;
		this.sales = sales;
		tree = new JTree(new DefaultTreeModel(new DefaultMutableTreeNode()));
		tree.setRootVisible(false);
		tree.setShowsRootHandles(true);
		tree.setRowHeight(24);
		tree.setCellRenderer(new CategoryTreeCellRenderer());
		tree.getSelectionModel().setSelectionMode(javax.swing.tree.TreeSelectionModel.SINGLE_TREE_SELECTION);
		tree.setDropMode(DropMode.INSERT);
		tree.setTransferHandler(new CategoryOrderTransferHandler());
		if (!GraphicsEnvironment.isHeadless())
			tree.setDragEnabled(true);
		installMoveKey(KeyEvent.VK_UP, -1);
		installMoveKey(KeyEvent.VK_DOWN, 1);
		tree.getSelectionModel().addTreeSelectionListener(this);
		data.addBrowseListener(this);
		data.getListModel().addListDataListener(new ListDataListener() {
			public void intervalAdded(ListDataEvent event) {
				rebuild();
			}

			public void intervalRemoved(ListDataEvent event) {
				rebuild();
			}

			public void contentsChanged(ListDataEvent event) {
				rebuild();
			}
		});
		JTextField search = new JTextField();
		search.setToolTipText(AppLocal.getIntString("category.search"));
		search.putClientProperty("JTextField.placeholderText", AppLocal.getIntString("category.search"));
		javax.swing.Timer timer = new javax.swing.Timer(300, new ActionListener() {
			public void actionPerformed(ActionEvent event) {
				setFilter(search.getText());
				updateResults();
			}
		});
		timer.setRepeats(false);
		search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
			public void insertUpdate(javax.swing.event.DocumentEvent event) {
				timer.restart();
			}
			public void removeUpdate(javax.swing.event.DocumentEvent event) {
				timer.restart();
			}
			public void changedUpdate(javax.swing.event.DocumentEvent event) {
				timer.restart();
			}
		});
		JButton collapse = new JButton("<html><u>" + AppLocal.getIntString("category.collapse") + "</u></html>");
		collapse.setFont(collapse.getFont().deriveFont(12f));
		collapse.setBorderPainted(false);
		collapse.setContentAreaFilled(false);
		collapse.setFocusPainted(false);
		collapse.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		collapse.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent event) {
				collapseAll();
			}
		});
		JPanel searchLine = new JPanel(new BorderLayout());
		searchLine.add(search, BorderLayout.CENTER);
		JPanel resultLine = new JPanel(new BorderLayout());
		results.setFont(results.getFont().deriveFont(12f));
		resultLine.add(results, BorderLayout.WEST);
		resultLine.add(collapse, BorderLayout.EAST);
		JPanel controls = new JPanel(new BorderLayout(0, 6));
		controls.add(searchLine, BorderLayout.NORTH);
		controls.add(resultLine, BorderLayout.CENTER);
		orderHint.setText(AppLocal.getIntString("category.orderhint"));
		orderHint.setToolTipText(AppLocal.getIntString("category.orderkeyboard"));
		tree.setToolTipText(AppLocal.getIntString("category.orderkeyboard"));
		controls.add(orderHint, BorderLayout.SOUTH);
		setLayout(new BorderLayout(0, 6));
		add(controls, BorderLayout.NORTH);
		add(new JScrollPane(tree), BorderLayout.CENTER);
		rebuild();
	}

	public void setFilter(String value) {
		filter = normalize(value);
		filterTerms = filter.isEmpty() ? new String[0] : filter.split("\\s+");
		orderHint.setText(AppLocal.getIntString(filter.isEmpty() ? "category.orderhint" : "category.orderfiltered"));
		rebuild();
	}

	public void collapseAll() {
		for (int row = tree.getRowCount() - 1; row >= 0; row--)
			tree.collapseRow(row);
	}

	public int getMatchCount() {
		return matchCount;
	}

	public int getTotalCount() {
		return totalCount;
	}

	private void updateResults() {
		results.setText(AppLocal.getIntString("category.results").replace("{0}", Integer.toString(matchCount))
				.replace("{1}", Integer.toString(totalCount)));
	}

	private void rebuild() {
		Set<String> expanded = new HashSet<>();
		for (int row = 0; row < tree.getRowCount(); row++) {
			TreePath path = tree.getPathForRow(row);
			if (tree.isExpanded(path)) {
				CategoryNode node = categoryNode(path);
				if (node != null)
					expanded.add(node.id());
			}
		}
		List<CategoryNode> categories = new ArrayList<CategoryNode>();
		Map<String, CategoryNode> byId = new HashMap<String, CategoryNode>();
		ListModel<?> model = data.getListModel();
		for (int i = 0; i < model.getSize(); i++) {
			CategoryNode node = new CategoryNode((Object[]) model.getElementAt(i), i, sales);
			categories.add(node);
			byId.put(node.id(), node);
		}
		try {
			List<String> order = sales.getCategoryDisplayOrder();
			Map<String, Integer> ranks = new HashMap<>();
			for (int i = 0; i < order.size(); i++)
				ranks.put(order.get(i), i);
			categories.sort(Comparator.comparingInt(node -> ranks.getOrDefault(node.id(), Integer.MAX_VALUE)));
		} catch (BasicException e) {
			new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("category.orderloadfailed"), e).show(this);
		}
		totalCount = categories.size();
		matchCount = 0;
		for (CategoryNode node : categories) {
			if (matches(node))
				matchCount++;
			CategoryNode parent = byId.get(node.parentId());
			if (parent != null) {
				node.parent = parent;
				parent.children.add(node);
			}
		}

		DefaultMutableTreeNode root = new DefaultMutableTreeNode();
		for (CategoryNode node : categories)
			if (node.parentId() == null || !byId.containsKey(node.parentId()))
				addNode(root, node);
		updating = true;
		try {
			tree.setModel(new DefaultTreeModel(root));
			for (String id : expanded) {
				TreePath path = findPath(root, id, new ArrayList<>());
				if (path != null)
					tree.expandPath(path);
			}
		} finally {
			updating = false;
		}
		if (!filter.isEmpty())
			expandAll();
		updateIndex(data.getIndex(), model.getSize());
		updateResults();
	}

	private void addNode(DefaultMutableTreeNode parent, CategoryNode node) {
		if (filter.isEmpty() || matches(node) || hasMatchingChild(node)) {
			DefaultMutableTreeNode treeNode = new DefaultMutableTreeNode(node);
			parent.add(treeNode);
			for (CategoryNode child : node.children)
				addNode(treeNode, child);
		}
	}

	private boolean hasMatchingChild(CategoryNode node) {
		if (matches(node))
			return true;
		for (CategoryNode child : node.children)
			if (hasMatchingChild(child))
				return true;
		return false;
	}

	private boolean matches(CategoryNode node) {
		String path = normalize(node.fullPath());
		for (String term : filterTerms)
			if (!path.contains(term))
				return false;
		return true;
	}

	private static String normalize(String value) {
		if (value == null)
			return "";
		return Normalizer.normalize(value.trim().toLowerCase(), Normalizer.Form.NFD)
				.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
	}

	private void expandAll() {
		for (int row = 0; row < tree.getRowCount(); row++)
			tree.expandRow(row);
	}

	public void updateIndex(int index, int count) {
		updating = true;
		try {
			tree.clearSelection();
			if (index < 0 || index >= count)
				return;
			String id = ((Object[]) data.getListModel().getElementAt(index))[0].toString();
			TreePath path = findPath((DefaultMutableTreeNode) tree.getModel().getRoot(), id, new ArrayList<Object>());
			if (path != null) {
				tree.setSelectionPath(path);
				tree.scrollPathToVisible(path);
			}
		} finally {
			updating = false;
		}
	}

	private TreePath findPath(DefaultMutableTreeNode node, String id, List<Object> path) {
		path.add(node);
		if (node.getUserObject() instanceof CategoryNode && id.equals(((CategoryNode) node.getUserObject()).id()))
			return new TreePath(path.toArray());
		for (int i = 0; i < node.getChildCount(); i++) {
			TreePath result = findPath((DefaultMutableTreeNode) node.getChildAt(i), id, path);
			if (result != null)
				return result;
		}
		path.remove(path.size() - 1);
		return null;
	}

	public void valueChanged(TreeSelectionEvent event) {
		if (event.getNewLeadSelectionPath() == null || updating || data.isAdjusting())
			return;
		Object value = ((DefaultMutableTreeNode) event.getNewLeadSelectionPath().getLastPathComponent())
				.getUserObject();
		if (!(value instanceof CategoryNode))
			return;
		CategoryNode node = (CategoryNode) value;
		try {
			data.moveTo(node.index);
			if (data.getIndex() != node.index)
				updateIndex(data.getIndex(), data.getListModel().getSize());
		} catch (BasicException e) {
			new MessageInf(MessageInf.SGN_NOTICE, AppLocal.getIntString("message.nomove"), e).show(this);
		}
	}

	private static CategoryNode categoryNode(TreePath path) {
		if (path == null)
			return null;
		Object value = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
		return value instanceof CategoryNode ? (CategoryNode) value : null;
	}

	private void installMoveKey(int key, int direction) {
		String action = "move-category-" + direction;
		tree.getInputMap().put(KeyStroke.getKeyStroke(key, InputEvent.ALT_DOWN_MASK), action);
		tree.getActionMap().put(action, new AbstractAction() {
			public void actionPerformed(ActionEvent event) {
				TreePath path = tree.getSelectionPath();
				if (!filter.isEmpty() || categoryNode(path) == null || !data.canUpdateData() || data.isAdjusting())
					return;
				DefaultMutableTreeNode node = (DefaultMutableTreeNode) path.getLastPathComponent();
				DefaultMutableTreeNode parent = (DefaultMutableTreeNode) node.getParent();
				int target = parent.getIndex(node) + direction;
				if (target >= 0 && target < parent.getChildCount())
					moveNode(node, parent, target + (direction > 0 ? 1 : 0), false);
			}
		});
	}

	private boolean moveNode(DefaultMutableTreeNode node, DefaultMutableTreeNode parent, int insertion,
			boolean dropping) {
		int previous = parent.getIndex(node);
		int destination = insertion > previous ? insertion - 1 : insertion;
		if (destination == previous)
			return false;
		DefaultMutableTreeNode target = (DefaultMutableTreeNode) parent
				.getChildAt(insertion == parent.getChildCount() ? insertion - 1 : insertion);
		try {
			sales.moveCategory(((CategoryNode) node.getUserObject()).id(), ((CategoryNode) target.getUserObject()).id(),
					insertion == parent.getChildCount());
		} catch (BasicException e) {
			new MessageInf(MessageInf.SGN_WARNING, AppLocal.getIntString("category.orderfailed"), e).show(this);
			return false;
		}
		// Swing clears its drop-line path after importData returns. Keep that model
		// alive until cleanup finishes, otherwise BasicTreeUI paints a stale path.
		if (dropping)
			javax.swing.SwingUtilities.invokeLater(this::rebuild);
		else
			rebuild();
		return true;
	}

	private final class CategoryOrderTransferHandler extends TransferHandler {
		private final DataFlavor flavor = new DataFlavor(
				DataFlavor.javaJVMLocalObjectMimeType + ";class=javax.swing.tree.DefaultMutableTreeNode",
				"Category order");
		private DefaultMutableTreeNode source;

		@Override
		public int getSourceActions(JComponent component) {
			return MOVE;
		}

		@Override
		protected Transferable createTransferable(JComponent component) {
			TreePath path = tree.getSelectionPath();
			CategoryNode node = categoryNode(path);
			if (!filter.isEmpty() || node == null || data.isAdjusting() || !data.canUpdateData()
					|| data.getIndex() != node.index)
				return null;
			source = (DefaultMutableTreeNode) path.getLastPathComponent();
			DefaultMutableTreeNode dragged = source;
			return new Transferable() {
				public DataFlavor[] getTransferDataFlavors() {
					return new DataFlavor[]{flavor};
				}
				public boolean isDataFlavorSupported(DataFlavor requested) {
					return flavor.equals(requested);
				}
				public Object getTransferData(DataFlavor requested)
						throws java.awt.datatransfer.UnsupportedFlavorException {
					if (!isDataFlavorSupported(requested))
						throw new java.awt.datatransfer.UnsupportedFlavorException(requested);
					return dragged;
				}
			};
		}

		@Override
		public boolean canImport(TransferSupport support) {
			if (!support.isDrop() || support.getComponent() != tree || !support.isDataFlavorSupported(flavor)
					|| source == null || !filter.isEmpty() || !data.canUpdateData()
					|| source.getRoot() != tree.getModel().getRoot())
				return false;
			try {
				if (support.getTransferable().getTransferData(flavor) != source)
					return false;
			} catch (java.awt.datatransfer.UnsupportedFlavorException | java.io.IOException e) {
				return false;
			}
			JTree.DropLocation drop = (JTree.DropLocation) support.getDropLocation();
			if (drop.getPath() == null || drop.getChildIndex() < 0
					|| drop.getPath().getLastPathComponent() != source.getParent())
				return false;
			int index = ((DefaultMutableTreeNode) source.getParent()).getIndex(source);
			return drop.getChildIndex() != index && drop.getChildIndex() != index + 1;
		}

		@Override
		public boolean importData(TransferSupport support) {
			if (!canImport(support))
				return false;
			JTree.DropLocation drop = (JTree.DropLocation) support.getDropLocation();
			return moveNode(source, (DefaultMutableTreeNode) source.getParent(), drop.getChildIndex(), true);
		}

		@Override
		protected void exportDone(JComponent component, Transferable transferable, int action) {
			source = null;
		}
	}

	private static final class CategoryTreeCellRenderer extends JPanel implements TreeCellRenderer {
		private final JLabel name = new JLabel();

		CategoryTreeCellRenderer() {
			setLayout(new BorderLayout());
			setOpaque(true);
			add(name, BorderLayout.CENTER);
		}

		public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded,
				boolean leaf, int row, boolean hasFocus) {
			Object userObject = ((DefaultMutableTreeNode) value).getUserObject();
			Color background = selected ? UIManager.getColor("Tree.selectionBackground") : tree.getBackground();
			if (background == null)
				background = tree.getBackground();
			Color foreground = selected ? UIManager.getColor("Tree.selectionForeground") : tree.getForeground();
			if (foreground == null)
				foreground = tree.getForeground();
			setBackground(background);
			name.setForeground(foreground);
			if (!(userObject instanceof CategoryNode)) {
				name.setText("");
				return this;
			}
			CategoryNode node = (CategoryNode) userObject;
			name.setText(node.name());
			return this;
		}
	}

	private static final class CategoryNode {
		private final Object[] value;
		private final int index;
		private final DataLogicSales sales;
		private final List<CategoryNode> children = new ArrayList<CategoryNode>();
		private CategoryNode parent;

		CategoryNode(Object[] value, int index, DataLogicSales sales) {
			this.value = value;
			this.index = index;
			this.sales = sales;
		}

		String id() {
			return (String) value[0];
		}

		String name() {
			return value[1] == null ? "" : value[1].toString();
		}

		String parentId() {
			return (String) value[2];
		}

		String fullPath() {
			return fullPath(new HashSet<String>());
		}

		private String fullPath(Set<String> visited) {
			if (!visited.add(id()))
				return name();
			return parent == null ? name() : parent.fullPath(visited) + " / " + name();
		}

		int products() {
			try {
				return sales.getCategoryProductCount(id());
			} catch (BasicException e) {
				return 0;
			}
		}
	}
}
