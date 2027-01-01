package com.openbravo.pos.theme;

import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.WindowEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLayeredPane;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Application-wide visual companion to Swing's existing modality. Does not
 * replace glass panes, change focus, or implement its own input blocking.
 */
final class ModalDialogEmphasis implements AWTEventListener {
	private static ModalDialogEmphasis installed;
	private final Map<JLayeredPane, Scrim> scrims = new HashMap<>();

	static void install() {
		if (installed != null)
			return;
		installed = new ModalDialogEmphasis();
		Toolkit.getDefaultToolkit().addAWTEventListener(installed,
				AWTEvent.WINDOW_EVENT_MASK | AWTEvent.COMPONENT_EVENT_MASK | AWTEvent.HIERARCHY_EVENT_MASK);
		ModalDialogEmphasis listener = installed;
		if (SwingUtilities.isEventDispatchThread())
			listener.refresh();
		else
			SwingUtilities.invokeLater(listener::refresh);
	}

	/** Used by the local comparison preview and tests, not a new user setting. */
	static void uninstall() {
		if (installed == null)
			return;
		Toolkit.getDefaultToolkit().removeAWTEventListener(installed);
		installed.scrims.forEach((pane, scrim) -> scrim.detach(pane));
		installed.scrims.clear();
		installed = null;
	}

	@Override
	public void eventDispatched(AWTEvent event) {
		if (!(event.getSource() instanceof Window))
			return;
		int id = event.getID();
		if (id == WindowEvent.WINDOW_OPENED || id == WindowEvent.WINDOW_CLOSED || id == ComponentEvent.COMPONENT_SHOWN
				|| id == ComponentEvent.COMPONENT_HIDDEN || event instanceof HierarchyEvent hierarchy
						&& (hierarchy.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0)
			refresh();
	}

	private void refresh() {
		if (installed != this)
			return;
		Set<JLayeredPane> dimmed = new HashSet<>();
		for (Window window : Window.getWindows()) {
			if (!(window instanceof JDialog dialog) || !dialog.isShowing() || !dialog.isModal())
				continue;
			// A second modal dims its parent dialog as well as the main window.
			// A set ensures the main window is never darkened twice.
			for (Window owner = dialog.getOwner(); owner != null; owner = owner.getOwner())
				if (owner.isShowing() && owner instanceof RootPaneContainer root)
					dimmed.add(root.getLayeredPane());
		}
		scrims.entrySet().removeIf(entry -> {
			if (dimmed.contains(entry.getKey()))
				return false;
			entry.getValue().detach(entry.getKey());
			return true;
		});
		for (JLayeredPane pane : dimmed)
			scrims.computeIfAbsent(pane, key -> {
				Scrim scrim = new Scrim();
				scrim.attach(key);
				return scrim;
			});
	}

	private static final class Scrim extends JComponent {
		private final ComponentAdapter resize = new ComponentAdapter() {
			@Override
			public void componentResized(ComponentEvent event) {
				setBounds(0, 0, event.getComponent().getWidth(), event.getComponent().getHeight());
			}
		};

		Scrim() {
			setName("retailpos.modalScrim");
			setFocusable(false);
			setOpaque(false);
		}

		void attach(JLayeredPane pane) {
			// Above content/popups, below any existing root-pane glass pane.
			pane.add(this, Integer.valueOf(Integer.MAX_VALUE));
			setBounds(0, 0, pane.getWidth(), pane.getHeight());
			pane.addComponentListener(resize);
			pane.repaint();
		}

		void detach(JLayeredPane pane) {
			pane.removeComponentListener(resize);
			pane.remove(this);
			pane.repaint();
		}

		@Override
		protected void paintComponent(Graphics graphics) {
			Color color = UIManager.getColor("retailpos.modalScrim");
			if (color != null) {
				graphics.setColor(color);
				graphics.fillRect(0, 0, getWidth(), getHeight());
			}
		}
	}
}
