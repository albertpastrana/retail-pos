package com.openbravo.data.gui;

import com.formdev.flatlaf.ui.FlatFileChooserUI;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.theme.RetailPOSColors;
import java.awt.Component;
import java.awt.Container;
import java.awt.FlowLayout;
import java.io.File;
import javax.swing.JButton;
import javax.swing.JFileChooser;

/**
 * Standard file navigation with the product's cancel-left/approve-right footer.
 */
public class JPosFileChooser extends JFileChooser {

	public JPosFileChooser() {
		super();
	}

	public JPosFileChooser(File directory) {
		super(directory);
	}

	@Override
	public void updateUI() {
		super.updateUI();
		// Only adjust the known two-button footer of our supported LookAndFeel.
		// Other delegates retain their native layout and navigation.
		if (!(getUI() instanceof FlatFileChooserUI))
			return;
		JButton approve = getUI().getDefaultButton(this);
		if (approve == null || approve.getParent() == null)
			return;
		Container footer = approve.getParent();
		if (footer.getComponentCount() != 2)
			return;
		JButton cancel = null;
		for (Component child : footer.getComponents())
			if (child instanceof JButton button && button != approve)
				cancel = button;
		if (cancel == null)
			return;
		footer.removeAll();
		footer.setLayout(new FlowLayout(FlowLayout.TRAILING, UIScale.scale(8), 0));
		RetailPOSColors.secondaryButton(cancel);
		RetailPOSColors.primaryButton(approve);
		cancel.putClientProperty("JComponent.minimumHeight", 48);
		approve.putClientProperty("JComponent.minimumHeight", 48);
		footer.add(cancel);
		footer.add(approve);
	}
}
