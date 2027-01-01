package com.openbravo.pos.theme;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.beans.JPasswordDialog;
import com.openbravo.data.gui.JConfirmationDialog;
import com.openbravo.data.gui.JPosFileChooser;
import com.openbravo.pos.forms.AppLocal;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Database-free visual experiment. None of the sample sale data is persisted.
 */
public final class DialogEmphasisPreview {
	private DialogEmphasisPreview() {
	}

	public static void main(String[] args) {
		String language = args.length == 0 ? "ca" : args[0];
		boolean dark = args.length > 1 && "dark".equals(args[1]);
		SwingUtilities.invokeLater(() -> {
			try {
				RetailPOSTheme.registerDefaultsSource();
				setTheme(dark);
				JFrame frame = createFrame(language);
				frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
				frame.setVisible(true);
				SwingUtilities.invokeLater(() -> showConfirmation(frame, language));
			} catch (Exception error) {
				throw new IllegalStateException(error);
			}
		});
	}

	static JFrame createFrame(String language) {
		AppLocal.setLocale(Locale.forLanguageTag(language));
		JFrame frame = new JFrame(text(language, "Dialog preview — sample data, no database",
				"Vista previa de diálogos — datos de ejemplo, sin base de datos",
				"Prova de diàlegs — dades d’exemple, sense base de dades"));
		JPanel root = new JPanel(new BorderLayout(UIScale.scale(16), UIScale.scale(16)));
		root.setBorder(BorderFactory.createEmptyBorder(UIScale.scale(16), UIScale.scale(16), UIScale.scale(16),
				UIScale.scale(16)));
		frame.setContentPane(root);

		JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, UIScale.scale(12), 0));
		JCheckBox dim = new JCheckBox(text(language, "Dim background", "Atenuar fondo", "Atenuar el fons"), true);
		dim.addActionListener(event -> {
			if (dim.isSelected())
				ModalDialogEmphasis.install();
			else
				ModalDialogEmphasis.uninstall();
		});
		JCheckBox dark = new JCheckBox(text(language, "Dark theme", "Tema oscuro", "Tema fosc"),
				UIManager.getLookAndFeel() instanceof FlatDarkLaf);
		dark.addActionListener(event -> setTheme(dark.isSelected()));
		controls.add(dim);
		controls.add(dark);
		root.add(controls, BorderLayout.NORTH);

		JPanel sale = new JPanel(new GridLayout(1, 2, UIScale.scale(16), 0));
		JPanel ticket = new JPanel(new BorderLayout(0, UIScale.scale(16)));
		JLabel title = new JLabel(text(language, "Current sale", "Venta actual", "Venda actual"));
		title.setFont(RetailPOSTheme.MANROPE_BOLD);
		ticket.add(title, BorderLayout.NORTH);
		JTable lines = new JTable(
				new Object[][]{{"Samarreta", "1", "24,90 €"}, {"Pantalons", "1", "39,90 €"},
						{"Mitjons", "2", "11,00 €"}},
				new String[]{text(language, "Product", "Producto", "Producte"),
						text(language, "Quantity", "Cantidad", "Quantitat"), "€"});
		lines.setRowHeight(UIScale.scale(48));
		ticket.add(new JScrollPane(lines));
		JLabel total = new JLabel("Total    75,80 €");
		total.setFont(RetailPOSTheme.PLEX_MONO_SEMIBOLD.deriveFont(UIScale.scale(28f)));
		ticket.add(total, BorderLayout.SOUTH);
		sale.add(ticket);

		JPanel products = new JPanel(new GridLayout(3, 2, UIScale.scale(12), UIScale.scale(12)));
		for (String product : new String[]{"Samarreta", "Pantalons", "Mitjons", "Jersei", "Camisa", "Jaqueta"}) {
			JButton tile = new JButton(product);
			tile.setFocusable(false);
			products.add(tile);
		}
		sale.add(products);
		root.add(sale);

		JPanel actions = new JPanel(new GridLayout(2, 2, UIScale.scale(12), UIScale.scale(12)));
		JButton confirmation = action(text(language, "Confirmation", "Confirmación", "Confirmació"),
				() -> showConfirmation(frame, language));
		actions.add(confirmation);
		actions.add(action(text(language, "Password", "Contraseña", "Contrasenya"),
				() -> JPasswordDialog.showEditPassword(frame, AppLocal.getIntString("Label.Password"))));
		actions.add(action(text(language, "Nested dialogs", "Diálogos encadenados", "Diàlegs encadenats"),
				() -> showNested(frame, language)));
		actions.add(action(text(language, "File chooser", "Selector de archivos", "Selector de fitxers"),
				() -> new JPosFileChooser().showOpenDialog(frame)));
		root.add(actions, BorderLayout.SOUTH);
		// Intentional initial comparison viewport, not production dialog geometry.
		root.setPreferredSize(new Dimension(UIScale.scale(1020), UIScale.scale(620)));
		frame.pack();
		frame.setLocationRelativeTo(null);
		return frame;
	}

	static int showConfirmation(java.awt.Component owner, String language) {
		return JConfirmationDialog.show(owner,
				text(language, "Apply a discount to the current sale?", "¿Aplicar un descuento a la venta actual?",
						"Vols aplicar un descompte a la venda actual?"),
				text(language, "Apply discount", "Aplicar descuento", "Aplicar descompte"),
				AppLocal.getIntString("confirm.cancel"),
				text(language, "Apply discount", "Aplicar descuento", "Aplicar descompte"), false);
	}

	private static void showNested(JFrame owner, String language) {
		JDialog dialog = new JDialog(owner,
				text(language, "Sale details", "Detalles de la venta", "Detalls de la venda"), true);
		JPanel content = new JPanel(new BorderLayout(UIScale.scale(16), UIScale.scale(16)));
		content.setBorder(BorderFactory.createEmptyBorder(UIScale.scale(24), UIScale.scale(24), UIScale.scale(24),
				UIScale.scale(24)));
		content.add(new JLabel(text(language, "Open a confirmation above this dialog.",
				"Abre una confirmación sobre este diálogo.", "Obre una confirmació damunt d’aquest diàleg.")));
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
		actions.add(action(AppLocal.getIntString("confirm.cancel"), dialog::dispose));
		actions.add(action(text(language, "Apply discount", "Aplicar descuento", "Aplicar descompte"),
				() -> showConfirmation(dialog, language)));
		content.add(actions, BorderLayout.SOUTH);
		dialog.setContentPane(content);
		dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(),
				javax.swing.KeyStroke.getKeyStroke("ESCAPE"), javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
		dialog.pack();
		dialog.setLocationRelativeTo(owner);
		try {
			dialog.setVisible(true);
		} finally {
			dialog.dispose();
		}
	}

	private static JButton action(String label, Runnable action) {
		JButton button = new JButton(label);
		RetailPOSTheme.touchHeight(button, 48);
		button.addActionListener(event -> action.run());
		return button;
	}

	static void setTheme(boolean dark) {
		try {
			UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
			RetailPOSTheme.applyFonts();
			FlatLaf.updateUI();
		} catch (javax.swing.UnsupportedLookAndFeelException error) {
			throw new IllegalStateException(error);
		}
	}

	private static String text(String language, String english, String spanish, String catalan) {
		return switch (language) {
			case "es" -> spanish;
			case "ca" -> catalan;
			default -> english;
		};
	}
}
