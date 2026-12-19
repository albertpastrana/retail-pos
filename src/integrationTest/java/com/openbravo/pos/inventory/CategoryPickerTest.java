package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.ticket.CategoryInfo;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

class CategoryPickerTest {
	private static List<CategoryInfo> categories() {
		return List.of(category("shirts", "Samarretes", null), category("women", "Samarretes / Dona", "shirts"),
				category("short", "Samarretes / Dona / Màniga curta", "women"),
				category("long", "Samarretes / Dona / Màniga llarga", "women"), category("coats", "Abrics", null));
	}
	private static CategoryInfo category(String id, String path, String parent) {
		return new CategoryInfo(id, path, parent, null);
	}

	@Test
	void buildsLevelsAndKeepsOrphansAndCyclesReachable() {
		List<CategoryInfo> values = new ArrayList<>(categories());
		values.add(category("orphan", "Orphan", "absent"));
		values.add(category("a", "A", "b"));
		values.add(category("b", "B", "a"));
		values.add(category("self", "Self", "self"));
		CategoryPickerModel model = new CategoryPickerModel(values);
		assertEquals(List.of("shirts", "coats", "orphan", "a", "b", "self"), ids(model.children(null)));
		assertEquals(List.of("women"), ids(model.children("shirts")));
		assertEquals(List.of("short", "long"), ids(model.children("women")));
		assertEquals(List.of("shirts", "women", "short"), ids(model.ancestors("short")));
		assertEquals(List.of("a"), ids(model.ancestors("a")));
	}

	@Test
	void searchesOnlyCurrentLevelNamesIgnoringCaseAndAccentsInCategoryOrder() {
		CategoryPickerModel model = new CategoryPickerModel(categories());
		assertEquals(List.of("shirts"), ids(model.search(null, "samarretes")));
		assertTrue(model.search("shirts", "samarretes").isEmpty());
		assertEquals(List.of("women"), ids(model.search("shirts", "DÓNA")));
		assertEquals(List.of("short", "long"), ids(model.search("women", "MANIGA")));
		assertTrue(model.search("women", "samarretes").isEmpty());
		assertTrue(model.search("women", "missing").isEmpty());
	}

	@Test
	void reopensAtSelectedCategoryParentAtEveryDepth() {
		CategoryPickerModel model = new CategoryPickerModel(categories());
		assertNull(model.reopeningLevel(null));
		assertNull(model.reopeningLevel("shirts"));
		assertEquals("shirts", model.reopeningLevel("women"));
		assertEquals("women", model.reopeningLevel("short"));
		assertNull(model.reopeningLevel("absent"));
	}

	@Test
	void onlyExistingCategoriesWithoutChildrenAreLeaves() {
		CategoryPickerModel model = new CategoryPickerModel(categories());
		assertFalse(model.isLeaf(null));
		assertFalse(model.isLeaf("absent"));
		assertFalse(model.isLeaf("shirts"));
		assertFalse(model.isLeaf("women"));
		assertTrue(model.isLeaf("short"));
		assertTrue(model.isLeaf("coats"));
	}

	@Test
	void parentChoiceWarnsWithoutRejectingTheIdAndDisabledChildrenStayDisabled() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			Locale previous = Locale.getDefault();
			try {
				for (String language : List.of("en", "es", "ca")) {
					AppLocal.setLocale(Locale.forLanguageTag(language));
					CategoryPicker picker = new CategoryPicker();
					picker.setCategories(categories());
					AtomicInteger changes = new AtomicInteger();
					picker.addActionListener(e -> changes.incrementAndGet());
					picker.setSelectedKey("shirts");
					assertEquals("shirts", picker.getSelectedKey());
					assertTrue(
							buttons(picker).get(0).getText().contains(AppLocal.getIntString("categorypicker.choose")));
					assertEquals(2, buttons(picker).size());
					picker.setEnabled(false);
					assertTrue(buttons(picker).stream().noneMatch(Component::isEnabled));
					picker.setEnabled(true);
					buttons(picker).get(1).doClick();
					assertEquals("women", picker.getSelectedKey());
					picker.setSelectedKey("short");
					assertEquals("short", picker.getSelectedItem().getID());
					assertEquals(1, buttons(picker).size());
					picker.setSelectedKey("missing-fallback-id");
					assertNull(picker.getSelectedItem());
					assertEquals(4, changes.get());
					assertTrue(buttons(picker).get(0).getPreferredSize().height >= 44);
				}
			} finally {
				AppLocal.setLocale(previous);
			}
		});
	}

	@Test
	void popupKeyboardNavigatesSearchesAndSelectsAcrossThreeLevels() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			JFrame frame = new JFrame("Category picker verification");
			try {
				CategoryPicker picker = new CategoryPicker();
				picker.setCategories(categories());
				frame.add(picker);
				frame.pack();
				frame.setVisible(true);
				buttons(picker).get(0).doClick();
				JPopupMenu popup = value(picker, "popup", JPopupMenu.class);
				JTextField search = value(picker, "search", JTextField.class);
				assertTrue(popup.isVisible());
				action(search, "RIGHT");
				assertEquals("shirts", value(picker, "level", String.class));
				action(search, "ENTER");
				assertEquals("women", value(picker, "level", String.class));
				action(search, "DOWN");
				action(search, "ENTER");
				assertEquals("long", picker.getSelectedKey());
				assertFalse(popup.isVisible());
				buttons(picker).get(0).doClick();
				search = value(picker, "search", JTextField.class);
				assertEquals("women", value(picker, "level", String.class));
				action(search, "LEFT");
				assertEquals("shirts", value(picker, "level", String.class));
				search.setText("maniga");
				assertEquals(0, value(picker, "rows", JList.class).getModel().getSize());
				search.setText("");
				action(search, "ENTER");
				assertEquals("women", value(picker, "level", String.class));
				assertTrue(search.getText().isEmpty());
				search.setText("maniga");
				assertEquals(2, value(picker, "rows", JList.class).getModel().getSize());
				action(search, "ESCAPE");
				assertTrue(search.getText().isEmpty());
				assertTrue(value(picker, "popup", JPopupMenu.class).isVisible());
				action(search, "ESCAPE");
				assertFalse(value(picker, "popup", JPopupMenu.class).isVisible());
				picker.setEmptyLabel(AppLocal.getIntString("product.search.allCategories"));
				picker.setClearSelectionLabel(AppLocal.getIntString("product.search.allCategories"));
				buttons(picker).get(0).doClick();
				JPanel bottom = value(picker, "bottom", JPanel.class);
				JButton clear = buttons(bottom).stream().filter(
						button -> AppLocal.getIntString("product.search.allCategories").equals(button.getText()))
						.findFirst().orElseThrow();
				clear.doClick();
				assertNull(picker.getSelectedKey());
				assertEquals(AppLocal.getIntString("product.search.allCategories"), buttons(picker).get(0).getText());
				assertFalse(value(picker, "popup", JPopupMenu.class).isVisible());
				picker.setCategoryFilterMode(true);
				picker.setSelectedKey("shirts");
				assertFalse(value(picker, "warning", JPanel.class).isVisible());
				assertFalse(buttons(picker).get(0).getText().contains(AppLocal.getIntString("categorypicker.choose")));
				buttons(picker).get(0).doClick();
				search = value(picker, "search", JTextField.class);
				action(search, "ENTER");
				JButton filterParent = buttons(value(picker, "bottom", JPanel.class)).stream()
						.filter(button -> button.getText().contains(AppLocal.getIntString("categorypicker.filter")))
						.findFirst().orElseThrow();
				filterParent.doClick();
				assertEquals("shirts", picker.getSelectedKey());
				assertFalse(value(picker, "popup", JPopupMenu.class).isVisible());
				Locale previous = Locale.getDefault();
				try {
					for (String language : List.of("en", "es", "ca")) {
						AppLocal.setLocale(Locale.forLanguageTag(language));
						CategoryPicker localized = new CategoryPicker();
						localized.setCategories(categories());
						localized.setCategoryFilterMode(true);
						frame.getContentPane().removeAll();
						frame.add(localized);
						frame.pack();
						buttons(localized).get(0).doClick();
						JTextField localizedSearch = value(localized, "search", JTextField.class);
						action(localizedSearch, "ENTER");
						JButton filterAction = buttons(value(localized, "bottom", JPanel.class)).stream().filter(
								button -> button.getText().contains(AppLocal.getIntString("categorypicker.filter")))
								.findFirst().orElseThrow();
						filterAction.doClick();
						assertEquals("shirts", localized.getSelectedKey());
					}
				} finally {
					AppLocal.setLocale(previous);
				}
			} finally {
				frame.dispose();
			}
		});
	}

	private static void action(JComponent component, String key) {
		component.getActionMap().get("picker." + key).actionPerformed(new ActionEvent(component, 0, key));
	}

	@Test
	void userReselectionNotifiesOnceWhileProgrammaticReselectionDoesNot() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			JFrame frame = new JFrame("Category reselection verification");
			try {
				CategoryPicker picker = new CategoryPicker();
				picker.setCategories(categories());
				picker.setSelectedKey("short");
				AtomicInteger changes = new AtomicInteger();
				picker.addActionListener(e -> changes.incrementAndGet());
				picker.setSelectedKey("short");
				assertEquals(0, changes.get());
				frame.add(picker);
				frame.pack();
				frame.setVisible(true);
				buttons(picker).get(0).doClick();
				action(value(picker, "search", JTextField.class), "ENTER");
				assertEquals("short", picker.getSelectedKey());
				assertEquals(1, changes.get());
				buttons(picker).get(0).doClick();
				action(value(picker, "search", JTextField.class), "DOWN");
				action(value(picker, "search", JTextField.class), "ENTER");
				assertEquals("long", picker.getSelectedKey());
				assertEquals(2, changes.get());
			} finally {
				frame.dispose();
			}
		});
	}

	@Test
	void enterOnFocusedPopupButtonUsesThatButtonsAction() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			JFrame frame = new JFrame("Category parent action verification");
			try {
				CategoryPicker picker = new CategoryPicker();
				picker.setCategories(categories());
				picker.setSelectedKey("short");
				frame.add(picker);
				frame.pack();
				frame.setVisible(true);
				buttons(picker).get(0).doClick();
				JPanel bottom = value(picker, "bottom", JPanel.class);
				JButton parent = buttons(bottom).get(0);
				Object binding = parent.getInputMap().get(KeyStroke.getKeyStroke("ENTER"));
				assertNotNull(binding);
				parent.getActionMap().get(binding).actionPerformed(new ActionEvent(parent, 0, "ENTER"));
				assertEquals("women", picker.getSelectedKey());
				assertFalse(value(picker, "popup", JPopupMenu.class).isVisible());
			} finally {
				frame.dispose();
			}
		});
	}

	@Test
	void inlineChildrenAreBoundedAndTheLastChildRemainsReachable() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			JFrame frame = new JFrame("Category child scrolling verification");
			try {
				List<CategoryInfo> categories = new ArrayList<>();
				categories.add(category("parent", "Parent", null));
				for (int i = 0; i < 30; i++)
					categories.add(category("child-" + i, "Parent / Child " + i, "parent"));
				CategoryPicker picker = new CategoryPicker();
				picker.setCategories(categories);
				picker.setSelectedKey("parent");
				frame.add(picker);
				frame.pack();
				frame.setVisible(true);
				frame.validate();
				JPanel warning = value(picker, "warning", JPanel.class);
				JScrollPane scroll = (JScrollPane) warning.getComponent(1);
				assertTrue(scroll.getHeight() < 150);
				assertTrue(scroll.getVerticalScrollBar().isVisible());
				JButton last = buttons(picker).get(30);
				last.scrollRectToVisible(new java.awt.Rectangle(0, 0, last.getWidth(), last.getHeight()));
				assertTrue(scroll.getViewport().getViewPosition().y > 0);
				assertEquals("parent", picker.getSelectedKey());
				last.doClick();
				assertEquals("child-29", picker.getSelectedKey());
			} finally {
				frame.dispose();
			}
		});
	}

	@Test
	@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "pos.test.robot", matches = "true")
	void physicalKeyboardCanOpenNavigateSearchAndEscape() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		java.awt.Robot robot = new java.awt.Robot();
		robot.setAutoDelay(100);
		JFrame[] frame = new JFrame[1];
		CategoryPicker[] picker = new CategoryPicker[1];
		try {
			SwingUtilities.invokeAndWait(() -> {
				picker[0] = new CategoryPicker();
				picker[0].setCategories(categories());
				frame[0] = new JFrame("Category picker keyboard verification");
				frame[0].add(picker[0]);
				frame[0].pack();
				frame[0].setLocationRelativeTo(null);
				frame[0].setVisible(true);
				if (java.awt.Desktop.isDesktopSupported()
						&& java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.APP_REQUEST_FOREGROUND))
					java.awt.Desktop.getDesktop().requestForeground(true);
				frame[0].toFront();
				picker[0].requestFocusInWindow();
			});
			robot.waitForIdle();
			robot.delay(400);
			java.awt.Point[] location = new java.awt.Point[1];
			SwingUtilities.invokeAndWait(() -> {
				JButton field = buttons(picker[0]).get(0);
				location[0] = field.getLocationOnScreen();
				location[0].translate(field.getWidth() / 2, field.getHeight() / 2);
			});
			robot.mouseMove(location[0].x, location[0].y);
			robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
			robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
			robot.waitForIdle();
			SwingUtilities.invokeAndWait(() -> {
				JPopupMenu popup = value(picker[0], "popup", JPopupMenu.class);
				if (popup != null)
					popup.setVisible(false);
				frame[0].toFront();
				picker[0].requestFocusInWindow();
			});
			boolean[] focused = {false};
			for (int i = 0; i < 50 && !focused[0]; i++) {
				robot.delay(100);
				SwingUtilities.invokeAndWait(() -> focused[0] = buttons(picker[0]).get(0).isFocusOwner());
			}
			assertTrue(focused[0], "The desktop must focus the picker before physical keyboard input");
			key(robot, java.awt.event.KeyEvent.VK_ENTER);
			SwingUtilities.invokeAndWait(() -> assertTrue(value(picker[0], "popup", JPopupMenu.class).isVisible()));
			key(robot, java.awt.event.KeyEvent.VK_RIGHT);
			SwingUtilities.invokeAndWait(() -> assertEquals("shirts", value(picker[0], "level", String.class)));
			key(robot, java.awt.event.KeyEvent.VK_ENTER);
			SwingUtilities.invokeAndWait(() -> assertEquals("women", value(picker[0], "level", String.class)));
			key(robot, java.awt.event.KeyEvent.VK_DOWN);
			key(robot, java.awt.event.KeyEvent.VK_ENTER);
			SwingUtilities.invokeAndWait(() -> assertEquals("long", picker[0].getSelectedKey()));
			key(robot, java.awt.event.KeyEvent.VK_ENTER);
			robot.delay(200);
			SwingUtilities.invokeAndWait(() -> value(picker[0], "rows", JList.class).requestFocusInWindow());
			awaitFocus(robot, value(picker[0], "rows", JList.class));
			key(robot, java.awt.event.KeyEvent.VK_M);
			SwingUtilities
					.invokeAndWait(() -> assertEquals("m", value(picker[0], "search", JTextField.class).getText()));
			key(robot, java.awt.event.KeyEvent.VK_BACK_SPACE);
			SwingUtilities
					.invokeAndWait(() -> assertEquals("", value(picker[0], "search", JTextField.class).getText()));
			key(robot, java.awt.event.KeyEvent.VK_BACK_SPACE);
			SwingUtilities.invokeAndWait(() -> assertEquals("shirts", value(picker[0], "level", String.class)));
			key(robot, java.awt.event.KeyEvent.VK_D);
			key(robot, java.awt.event.KeyEvent.VK_ESCAPE);
			SwingUtilities.invokeAndWait(() -> {
				assertEquals("", value(picker[0], "search", JTextField.class).getText());
				assertTrue(value(picker[0], "popup", JPopupMenu.class).isVisible());
			});
			key(robot, java.awt.event.KeyEvent.VK_ESCAPE);
			SwingUtilities.invokeAndWait(() -> assertFalse(value(picker[0], "popup", JPopupMenu.class).isVisible()));
			key(robot, java.awt.event.KeyEvent.VK_ENTER);
			SwingUtilities.invokeAndWait(
					() -> buttons(value(picker[0], "bottom", JPanel.class)).get(0).requestFocusInWindow());
			awaitFocus(robot, buttons(value(picker[0], "bottom", JPanel.class)).get(0));
			key(robot, java.awt.event.KeyEvent.VK_ENTER);
			SwingUtilities.invokeAndWait(() -> assertEquals("women", picker[0].getSelectedKey()));
		} finally {
			SwingUtilities.invokeAndWait(() -> {
				if (frame[0] != null)
					frame[0].dispose();
			});
		}
	}
	private static void key(java.awt.Robot robot, int code) {
		robot.keyPress(code);
		robot.keyRelease(code);
		robot.waitForIdle();
		robot.delay(100);
	}
	private static void awaitFocus(java.awt.Robot robot, Component component) throws Exception {
		boolean[] focused = {false};
		for (int i = 0; i < 50 && !focused[0]; i++) {
			robot.delay(100);
			SwingUtilities.invokeAndWait(() -> focused[0] = component.isFocusOwner());
		}
		assertTrue(focused[0], "Desktop focus must reach the requested popup control");
	}

	@Test
	void productEditorKeepsParentSelectionDirtyStateAndRecordStateEnabling() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				com.openbravo.data.user.DirtyManager dirty = new com.openbravo.data.user.DirtyManager();
				com.openbravo.pos.forms.AppView app = (com.openbravo.pos.forms.AppView) java.lang.reflect.Proxy
						.newProxyInstance(getClass().getClassLoader(),
								new Class<?>[]{com.openbravo.pos.forms.AppView.class},
								(proxy, method, args) -> method.getName().equals("getInventoryLocation")
										? "test-location"
										: null);
				ProductsEditor editor = new ProductsEditor(app, new com.openbravo.pos.forms.DataLogicSales(), dirty);
				CategoryPicker picker = value(editor, "m_jCategory", CategoryPicker.class);
				picker.setCategories(categories());
				assertFalse(picker.isEnabled());
				editor.writeValueInsert();
				assertTrue(picker.isEnabled());
				dirty.setDirty(false);
				picker.setSelectedKey("shirts");
				assertTrue(dirty.isDirty());
				Object[] product = (Object[]) editor.createValue();
				assertEquals("shirts", product[7]);
				editor.writeValueEOF();
				assertFalse(picker.isEnabled());
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
	}
	private static <T> T value(Object object, String name, Class<T> type) {
		try {
			var field = object.getClass().getDeclaredField(name);
			field.setAccessible(true);
			return type.cast(field.get(object));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
	private static List<String> ids(List<CategoryInfo> values) {
		return values.stream().map(CategoryInfo::getID).toList();
	}
	private static List<JButton> buttons(Container container) {
		List<JButton> result = new ArrayList<>();
		for (Component component : container.getComponents()) {
			if (!component.isVisible())
				continue;
			if (component instanceof JButton button) {
				if (button.getActionMap().get("picker.click") != null)
					result.add(button);
			} else if (component instanceof Container child)
				result.addAll(buttons(child));
		}
		return result;
	}
}
