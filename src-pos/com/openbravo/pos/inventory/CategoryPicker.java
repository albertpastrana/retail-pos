package com.openbravo.pos.inventory;

import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.ticket.CategoryInfo;
import com.openbravo.pos.util.PosIcons;
import java.awt.*;
import java.awt.event.*;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.swing.*;

/**
 * Shared category selection field. Dimensions below are logical touch-target
 * sizes.
 */
public final class CategoryPicker extends JPanel {
	private static final List<String> RECENT = new ArrayList<>();
	private CategoryPickerModel model = new CategoryPickerModel(List.of());
	private String selected;
	private String emptyLabel = AppLocal.getIntString("label.nullcategory");
	private String clearSelectionLabel;
	private boolean recentEnabled = true;
	private boolean categoryFilterMode;
	private String level;
	private final JButton field = button("");
	private final JPanel warning = new JPanel();
	private final List<ActionListener> listeners = new ArrayList<>();
	private JPopupMenu popup;
	private JTextField search;
	private JList<CategoryInfo> rows;
	private JPanel crumbs;
	private JPanel bottom;

	public CategoryPicker() {
		super(new BorderLayout(0, 4));
		setOpaque(false);
		warning.setLayout(new BoxLayout(warning, BoxLayout.Y_AXIS));
		warning.setOpaque(false);
		field.setHorizontalAlignment(SwingConstants.LEFT);
		field.setHorizontalTextPosition(SwingConstants.LEADING);
		field.setIcon(PosIcons.chevronDown());
		field.addActionListener(e -> openPopup());
		field.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "picker.open");
		field.getInputMap().put(KeyStroke.getKeyStroke("DOWN"), "picker.open");
		field.getActionMap().put("picker.open", new AbstractAction() {
			public void actionPerformed(ActionEvent e) {
				openPopup();
			}
		});
		add(field, BorderLayout.NORTH);
		add(warning, BorderLayout.CENTER);
		refreshField();
	}

	public void setCategories(List<CategoryInfo> categories) {
		model = new CategoryPickerModel(categories);
		setSelectedKey(selected);
		refreshField();
	}
	public void setEmptyLabel(String emptyLabel) {
		this.emptyLabel = emptyLabel == null ? AppLocal.getIntString("label.nullcategory") : emptyLabel;
		refreshField();
	}
	public void setClearSelectionLabel(String clearSelectionLabel) {
		this.clearSelectionLabel = clearSelectionLabel;
	}
	public void setRecentEnabled(boolean recentEnabled) {
		this.recentEnabled = recentEnabled;
	}
	public void setCategoryFilterMode(boolean categoryFilterMode) {
		this.categoryFilterMode = categoryFilterMode;
		refreshField();
	}
	public String getSelectedKey() {
		return selected;
	}
	public CategoryInfo getSelectedItem() {
		return model.get(selected);
	}
	public void setSelectedItem(CategoryInfo category) {
		setSelectedKey(category == null ? null : category.getID());
	}
	public void setSelectedKey(Object key) {
		String next = key instanceof String && model.get((String) key) != null ? (String) key : null;
		boolean changed = !Objects.equals(selected, next);
		selected = next;
		refreshField();
		if (changed)
			notifySelection();
	}
	private void notifySelection() {
		for (ActionListener listener : List.copyOf(listeners))
			listener.actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "category"));
	}
	public void addActionListener(ActionListener listener) {
		listeners.add(listener);
	}
	@Override
	public void setEnabled(boolean enabled) {
		super.setEnabled(enabled);
		if (field != null) {
			field.setEnabled(enabled);
			refreshField();
		}
		if (!enabled && popup != null)
			popup.setVisible(false);
	}
	@Override
	public boolean requestFocusInWindow() {
		return field.requestFocusInWindow();
	}

	private void refreshField() {
		CategoryInfo category = model.get(selected);
		String text = category == null ? emptyLabel : CategoryPickerModel.path(category);
		boolean incomplete = category != null && !categoryFilterMode && !model.isLeaf(selected);
		field.setText(text + (incomplete ? " › " + tr("choose") : ""));
		field.setToolTipText(text);
		warning.removeAll();
		if (incomplete) {
			JLabel label = new JLabel(tr("missing"));
			label.setForeground(RetailPOSColors.warning());
			warning.add(label);
			JPanel choices = new JPanel();
			choices.setLayout(new BoxLayout(choices, BoxLayout.Y_AXIS));
			choices.setOpaque(false);
			for (CategoryInfo child : model.children(selected)) {
				JButton choice = button(CategoryPickerModel.title(child));
				choice.setEnabled(isEnabled());
				choice.addFocusListener(new FocusAdapter() {
					@Override
					public void focusGained(FocusEvent e) {
						choice.scrollRectToVisible(new Rectangle(0, 0, choice.getWidth(), choice.getHeight()));
					}
				});
				choice.addActionListener(e -> {
					choose(child);
					if (!model.isLeaf(child.getID())) {
						openPopup();
						if (popup != null && popup.isVisible())
							navigate(child.getID());
					}
				});
				choices.add(choice);
			}
			// Reserve at most two touch rows; the remaining children stay scrollable.
			JScrollPane scroll = new JScrollPane(choices, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
					JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED) {
				@Override
				public Dimension getPreferredSize() {
					Dimension size = super.getPreferredSize();
					return new Dimension(size.width,
							Math.min(size.height, 2 * 48 + getHorizontalScrollBar().getPreferredSize().height));
				}
				@Override
				public Dimension getMaximumSize() {
					return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
				}
			};
			scroll.setBorder(null);
			scroll.setOpaque(false);
			scroll.getViewport().setOpaque(false);
			scroll.getVerticalScrollBar().setUnitIncrement(48);
			scroll.setAlignmentX(Component.LEFT_ALIGNMENT);
			warning.add(scroll);
		}
		warning.setVisible(incomplete);
		revalidate();
		repaint();
	}

	private void choose(CategoryInfo category) {
		boolean unchanged = Objects.equals(selected, category.getID());
		setSelectedItem(category);
		if (unchanged)
			notifySelection();
		if (recentEnabled) {
			RECENT.remove(category.getID());
			RECENT.add(0, category.getID());
			while (RECENT.size() > 3)
				RECENT.remove(RECENT.size() - 1);
		}
		if (popup != null)
			popup.setVisible(false);
		field.requestFocusInWindow();
	}

	private void openPopup() {
		if (!isEnabled() || !field.isShowing())
			return;
		if (popup != null && popup.isVisible()) {
			popup.setVisible(false);
			return;
		}
		popup = new JPopupMenu();
		popup.setLayout(new BorderLayout(0, 8));
		popup.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(RetailPOSColors.border()),
				BorderFactory.createEmptyBorder(12, 12, 12, 12)));
		search = new JTextField(30);
		search.putClientProperty("JTextField.placeholderText", tr("search"));
		search.getAccessibleContext().setAccessibleName(tr("search"));
		search.setPreferredSize(new Dimension(search.getPreferredSize().width, 48));
		crumbs = new JPanel();
		crumbs.setLayout(new BoxLayout(crumbs, BoxLayout.X_AXIS));
		JPanel top = new JPanel(new BorderLayout(0, 8));
		top.add(search, BorderLayout.NORTH);
		top.add(new JScrollPane(crumbs, JScrollPane.VERTICAL_SCROLLBAR_NEVER,
				JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED), BorderLayout.CENTER);
		popup.add(top, BorderLayout.NORTH);
		rows = new JList<>();
		rows.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		rows.setFixedCellHeight(52);
		rows.setVisibleRowCount(5);
		rows.setCellRenderer(new DefaultListCellRenderer() {
			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean active,
					boolean focus) {
				JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, active, focus);
				CategoryInfo c = (CategoryInfo) value;
				String name = escape(CategoryPickerModel.title(c));
				String suffix = model.isLeaf(c.getID())
						? ""
						: "&nbsp;&nbsp;&nbsp;" + model.children(c.getID()).size() + " ›";
				String path = search.getText().isBlank()
						? ""
						: "<br><small><font color='" + RetailPOSColors.toHex(RetailPOSColors.inkMuted()) + "'>"
								+ escape(CategoryPickerModel.parentPath(c)) + "</font></small>";
				label.setText("<html>" + name + suffix + path + "</html>");
				label.setToolTipText(CategoryPickerModel.path(c));
				label.setBackground(active ? RetailPOSColors.brandSubtle() : RetailPOSColors.surface100());
				label.setForeground(RetailPOSColors.ink());
				label.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
				return label;
			}
		});
		rows.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseReleased(MouseEvent e) {
				int index = rows.locationToIndex(e.getPoint());
				if (index >= 0 && rows.getCellBounds(index, index).contains(e.getPoint())) {
					rows.setSelectedIndex(index);
					activate();
				}
			}
		});
		popup.add(new JScrollPane(rows), BorderLayout.CENTER);
		bottom = new JPanel();
		bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
		popup.add(bottom, BorderLayout.SOUTH);
		ProductFormLayout.onEdit(search, this::refreshPopup);
		bind("UP", () -> move(-1));
		bind("DOWN", () -> move(1));
		bind("RIGHT", this::activate);
		bind("ENTER", this::activate);
		bind("LEFT", this::up);
		bind("BACK_SPACE", () -> {
			if (search.getText().isEmpty())
				up();
		});
		// Backspace in the text field must retain normal editing behaviour.
		search.getInputMap().put(KeyStroke.getKeyStroke("BACK_SPACE"), "picker.backspace");
		// Delegate non-empty deletion to the editor's standard action.
		search.getActionMap().put("picker.backspace", new AbstractAction() {
			public void actionPerformed(ActionEvent e) {
				if (search.getText().isEmpty())
					up();
				else
					search.getActionMap().get(javax.swing.text.DefaultEditorKit.deletePrevCharAction)
							.actionPerformed(e);
			}
		});
		bind("ESCAPE", () -> {
			if (!search.getText().isEmpty())
				search.setText("");
			else {
				popup.setVisible(false);
				field.requestFocusInWindow();
			}
		});
		popup.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
			public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
				SwingUtilities.invokeLater(() -> search.requestFocusInWindow());
			}
			public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {
			}
			public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {
			}
		});
		installTyping(popup);
		level = model.reopeningLevel(selected);
		refreshPopup();
		// Width derives from localized content; height from five 52px
		// rows.
		Dimension preferred = popup.getPreferredSize();
		Rectangle screen = field.getGraphicsConfiguration().getBounds();
		popup.setPopupSize(Math.min(screen.width, preferred.width), Math.min(screen.height, preferred.height));
		popup.show(field, 0, field.getHeight());
		SwingUtilities.invokeLater(() -> search.requestFocusInWindow());
	}

	private void installTyping(Container parent) {
		for (Component component : parent.getComponents()) {
			if (component != search)
				component.addKeyListener(new KeyAdapter() {
					@Override
					public void keyTyped(KeyEvent e) {
						if (!Character.isISOControl(e.getKeyChar()) && !e.isMetaDown() && !e.isControlDown()) {
							search.requestFocusInWindow();
							search.setText(search.getText() + e.getKeyChar());
							e.consume();
						}
					}
				});
			if (component instanceof Container container)
				installTyping(container);
		}
	}
	private void bind(String key, Runnable action) {
		String name = "picker." + key;
		for (JComponent component : new JComponent[]{search, rows, popup}) {
			component.getInputMap(component == popup ? WHEN_ANCESTOR_OF_FOCUSED_COMPONENT : WHEN_FOCUSED)
					.put(KeyStroke.getKeyStroke(key), name);
			component.getActionMap().put(name, new AbstractAction() {
				public void actionPerformed(ActionEvent e) {
					action.run();
				}
			});
		}
	}
	private void move(int delta) {
		if (rows.getModel().getSize() == 0)
			return;
		int index = Math.max(0, Math.min(rows.getModel().getSize() - 1, rows.getSelectedIndex() + delta));
		rows.setSelectedIndex(index);
		rows.ensureIndexIsVisible(index);
	}
	private void activate() {
		CategoryInfo category = rows.getSelectedValue();
		if (category == null)
			return;
		if (model.isLeaf(category.getID()))
			choose(category);
		else
			navigate(category.getID());
	}
	private void up() {
		navigate(model.parent(level));
	}
	private void navigate(String id) {
		level = id;
		search.setText("");
		refreshPopup();
	}
	private void refreshPopup() {
		List<CategoryInfo> values = search.getText().isBlank() ? model.children(level) : model.search(search.getText());
		rows.setListData(values.toArray(CategoryInfo[]::new));
		if (!values.isEmpty())
			rows.setSelectedIndex(0);
		crumbs.removeAll();
		JButton up = button("‹");
		up.setToolTipText(tr("up"));
		up.getAccessibleContext().setAccessibleName(tr("up"));
		up.setEnabled(level != null);
		up.addActionListener(e -> up());
		crumbs.add(up);
		crumb(tr("all"), null);
		for (CategoryInfo ancestor : model.ancestors(level)) {
			crumbs.add(new JLabel(" › "));
			crumb(CategoryPickerModel.title(ancestor), ancestor.getID());
		}
		bottom.removeAll();
		if (selected != null && clearSelectionLabel != null) {
			JButton clear = button(clearSelectionLabel);
			clear.addActionListener(e -> {
				setSelectedKey(null);
				popup.setVisible(false);
				field.requestFocusInWindow();
			});
			bottom.add(clear);
		}
		if (level != null && !model.isLeaf(level) && search.getText().isBlank()) {
			String parentAction = categoryFilterMode
					? tr("filter")
					: MessageFormat.format(tr("parent"), CategoryPickerModel.title(model.get(level)));
			JButton parent = button("<html><u>" + escape(parentAction) + "</u></html>");
			parent.setBorderPainted(false);
			parent.setContentAreaFilled(false);
			parent.addActionListener(e -> choose(model.get(level)));
			bottom.add(parent);
		}
		if (recentEnabled && level == null && search.getText().isBlank() && !RECENT.isEmpty()) {
			bottom.add(new JLabel(tr("recent")));
			for (String id : List.copyOf(RECENT))
				if (model.get(id) != null) {
					JButton recent = button(CategoryPickerModel.path(model.get(id)));
					recent.addActionListener(e -> choose(model.get(id)));
					bottom.add(recent);
				}
		}
		JLabel hints = new JLabel(tr("keys"));
		hints.setForeground(RetailPOSColors.inkMuted());
		bottom.add(hints);
		installTyping(crumbs);
		installTyping(bottom);
		crumbs.revalidate();
		bottom.revalidate();
		popup.revalidate();
		popup.repaint();
		if (popup.isVisible())
			resizePopup();
	}
	private void crumb(String text, String id) {
		if (Objects.equals(level, id))
			crumbs.add(new JLabel(text));
		else {
			JButton button = button(text);
			button.addActionListener(e -> navigate(id));
			crumbs.add(button);
		}
	}
	private static JButton button(String text) {
		JButton button = new JButton(text) {
			@Override
			public Dimension getMaximumSize() {
				return getPreferredSize();
			}
			@Override
			public Dimension getPreferredSize() {
				Dimension size = super.getPreferredSize();
				return new Dimension(Math.max(44, size.width), Math.max(48, size.height));
			}
		};
		button.setAlignmentX(Component.LEFT_ALIGNMENT);
		button.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "picker.click");
		button.getActionMap().put("picker.click", new AbstractAction() {
			public void actionPerformed(ActionEvent e) {
				button.doClick();
			}
		});
		return button;
	}
	private void resizePopup() {
		popup.setPreferredSize(null);
		Dimension size = popup.getLayout().preferredLayoutSize(popup);
		Rectangle screen = field.getGraphicsConfiguration().getBounds();
		popup.setPopupSize(Math.min(screen.width, size.width), Math.min(screen.height, size.height));
	}
	private static String tr(String key) {
		return AppLocal.getIntString("categorypicker." + key);
	}
	private static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
