package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.loader.Session;
import com.openbravo.data.user.BrowsableEditableData;
import com.openbravo.data.user.DirtyManager;
import com.openbravo.data.user.EditorRecord;
import com.openbravo.data.user.ListProviderCreator;
import com.openbravo.data.user.SaveProvider;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.DataLogicSales;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.sql.Statement;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import java.awt.datatransfer.StringSelection;
import org.junit.jupiter.api.Test;

class CategoryOrderUiTest {
	@Test
	void keyboardAutosavesGlobalRootOrderWithoutSavingEditorAndSearchPreventsMoves() throws Exception {
		Session session = new Session("jdbc:derby:memory:categoryOrderUi" + UUID.randomUUID() + ";create=true", null,
				null);
		Locale previous = Locale.getDefault();
		try {
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"CREATE TABLE CATEGORIES (ID VARCHAR(30) PRIMARY KEY, NAME VARCHAR(30), PARENTID VARCHAR(30), IMAGE BLOB, SORT_ORDER INTEGER)");
				sql.executeUpdate(
						"INSERT INTO CATEGORIES(ID, NAME) VALUES ('a', 'Alpha'), ('b', 'Beta'), ('c', 'Gamma')");
				sql.executeUpdate("INSERT INTO CATEGORIES(ID, NAME, PARENTID) VALUES ('a1', 'Child', 'a')");
			}
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("es"), Locale.forLanguageTag("ca"))) {
				AppLocal.setLocale(locale);
				SwingUtilities.invokeAndWait(() -> {
					try {
						DirtyManager dirty = new DirtyManager();
						BrowsableEditableData data = new BrowsableEditableData(
								new ListProviderCreator(sales.getTableCategories()),
								new SaveProvider(sales.getTableCategories()), new UnsavedEditor(), dirty);
						data.loadData();
						CategoryTreeNavigator navigator = new CategoryTreeNavigator(data, sales);
						JTree tree = (JTree) ((JScrollPane) navigator.getComponent(1)).getViewport().getView();
						assertEquals(javax.swing.DropMode.INSERT, tree.getDropMode());
						assertFalse(tree.getTransferHandler()
								.canImport(new TransferHandler.TransferSupport(tree, new StringSelection("external"))));
						tree.setSelectionRow(0);
						tree.expandRow(0);
						dirty.setDirty(true);
						move(tree, KeyEvent.VK_DOWN);
						assertTrue(dirty.isDirty());
						assertEquals(List.of("b", "a", "c"),
								sales.getRootCategories().stream().map(c -> c.getID()).toList());
						assertTrue(tree.isExpanded(tree.getSelectionPath()));
						navigator.setFilter("Alpha");
						move(tree, KeyEvent.VK_UP);
						assertEquals(List.of("b", "a", "c"),
								sales.getRootCategories().stream().map(c -> c.getID()).toList());
						navigator.setFilter("");
						move(tree, KeyEvent.VK_UP);
						assertEquals(List.of("a", "b", "c"),
								sales.getRootCategories().stream().map(c -> c.getID()).toList());
						assertTrue(dirty.isDirty());
						assertTrue(tree.getToolTipText().contains("Alt+"));
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				});
			}
		} finally {
			AppLocal.setLocale(previous);
			session.close();
		}
	}

	private static void move(JTree tree, int key) {
		Object action = tree.getInputMap().get(KeyStroke.getKeyStroke(key, InputEvent.ALT_DOWN_MASK));
		tree.getActionMap().get(action).actionPerformed(new ActionEvent(tree, ActionEvent.ACTION_PERFORMED, "move"));
	}

	private static final class UnsavedEditor implements EditorRecord {
		public Object createValue() {
			throw new AssertionError("Ordering must not save the editor");
		}
		public void writeValueEOF() {
		}
		public void writeValueInsert() {
		}
		public void writeValueEdit(Object value) {
		}
		public void writeValueDelete(Object value) {
		}
		public void refresh() {
		}
		public Component getComponent() {
			return new JPanel();
		}
	}
}
