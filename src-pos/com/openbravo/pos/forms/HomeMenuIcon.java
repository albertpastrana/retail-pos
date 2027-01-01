package com.openbravo.pos.forms;

import java.awt.Component;
import java.awt.Graphics;
import javax.swing.Icon;

/**
 * A theme-aware home icon at the same on-screen size as the other menu icons.
 */
final class HomeMenuIcon implements Icon {
	private static final int SIZE = 24;
	private final Icon delegate = com.openbravo.pos.util.PosIcons.home();

	@Override
	public int getIconWidth() {
		return SIZE;
	}

	@Override
	public int getIconHeight() {
		return SIZE;
	}

	@Override
	public void paintIcon(Component component, Graphics graphics, int x, int y) {
		delegate.paintIcon(component, graphics, x, y);
	}
}
