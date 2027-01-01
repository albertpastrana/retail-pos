package com.openbravo.pos.forms;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.io.IOException;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

/**
 * Runs synchronously between authentication and the first task, never from an
 * update callback.
 */
final class ReleaseNotesDialog {
	private static final Logger LOG = Logger.getLogger(ReleaseNotesDialog.class.getName());

	private ReleaseNotesDialog() {
	}

	static void showAfterLogin(Component parent, AppConfig config) {
		if (!parent.isShowing()) {
			return;
		}
		String previous = config.getProperty(ReleaseNotes.LAST_SEEN_KEY);
		if (!ReleaseNotes.shouldShow(AppLocal.APP_VERSION, previous)) {
			return;
		}
		try {
			ReleaseNotes.Note note = new ReleaseNotes().note(AppLocal.APP_VERSION, Locale.getDefault());
			JDialog dialog = summary(parent, note, previous);
			dialog.setVisible(true);
			// Copy and apply only after a successful atomic write. Failure remains
			// retryable.
			AppConfig saved = config.copy();
			saved.setProperty(ReleaseNotes.LAST_SEEN_KEY, AppLocal.APP_VERSION);
			ConfigurationStore.save(saved);
			config.apply(saved);
		} catch (IOException e) {
			LOG.log(Level.WARNING, "event=release_notes_failed", e);
		}
	}

	static JDialog summary(Component parent, ReleaseNotes.Note note, String previous) {
		JDialog dialog = dialog(parent);
		JPanel page = new JPanel(new BorderLayout(0, 16));
		page.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		JPanel heading = new JPanel(new BorderLayout(0, 8));
		heading.add(new JLabel(AppLocal.getIntString("whatsnew.installed", note.version())), BorderLayout.NORTH);
		heading.add(new JLabel(previous == null || previous.isBlank()
				? AppLocal.getIntString("whatsnew.firstRun")
				: AppLocal.getIntString("whatsnew.previous", previous)), BorderLayout.SOUTH);
		page.add(heading, BorderLayout.NORTH);
		JEditorPane content = JPanelReleaseNotes.reader();
		content.setText(JPanelReleaseNotes.document(ReleaseNotes.html(note.summary())));
		content.setCaretPosition(0);
		page.add(new JScrollPane(content), BorderLayout.CENTER);
		JPanel actions = new JPanel(new java.awt.GridLayout(1, 2, 12, 0));
		JButton all = button("whatsnew.seeAll");
		JButton gotIt = button("whatsnew.gotIt");
		all.addActionListener(event -> {
			dialog.dispose();
			showAll(parent);
		});
		gotIt.addActionListener(event -> dialog.dispose());
		actions.add(all);
		actions.add(gotIt);
		page.add(actions, BorderLayout.SOUTH);
		dialog.setContentPane(page);
		dialog.getRootPane().setDefaultButton(gotIt);
		dialog.setFocusTraversalPolicy(new javax.swing.LayoutFocusTraversalPolicy() {
			@Override
			public Component getDefaultComponent(java.awt.Container container) {
				return gotIt;
			}
		});
		dialog.addWindowFocusListener(new java.awt.event.WindowAdapter() {
			@Override
			public void windowGainedFocus(java.awt.event.WindowEvent event) {
				// Native activation may arrive after windowOpened (notably on macOS).
				// Set initial focus only once; never steal it when returning later.
				SwingUtilities.invokeLater(() -> {
					if (gotIt.requestFocusInWindow()) {
						dialog.removeWindowFocusListener(this);
					}
				});
			}
		});
		fit(dialog, parent, 700, 600);
		return dialog;
	}

	private static void showAll(Component parent) {
		JDialog dialog = dialog(parent);
		JPanel page = new JPanel(new BorderLayout());
		page.add(new JPanelReleaseNotes(), BorderLayout.CENTER);
		JButton close = button("whatsnew.close");
		close.addActionListener(event -> dialog.dispose());
		JPanel footer = new JPanel(new BorderLayout());
		footer.setBorder(BorderFactory.createEmptyBorder(0, 16, 16, 16));
		footer.add(close, BorderLayout.LINE_END);
		page.add(footer, BorderLayout.SOUTH);
		dialog.setContentPane(page);
		fit(dialog, parent, 900, 700);
		dialog.setVisible(true);
	}

	private static JDialog dialog(Component parent) {
		JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), AppLocal.getIntString("Menu.WhatsNew"),
				Dialog.ModalityType.APPLICATION_MODAL);
		dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"),
				JComponent.WHEN_IN_FOCUSED_WINDOW);
		return dialog;
	}

	private static JButton button(String key) {
		JButton button = new JButton(AppLocal.getIntString(key));
		Dimension size = button.getPreferredSize();
		button.setPreferredSize(new Dimension(size.width, Math.max(48, size.height)));
		return button;
	}

	private static void fit(JDialog dialog, Component parent, int width, int height) {
		// Initial reading viewport only; all content uses layouts and internal
		// scrolling.
		Rectangle bounds = parent.getGraphicsConfiguration().getBounds();
		java.awt.Insets insets = java.awt.Toolkit.getDefaultToolkit()
				.getScreenInsets(parent.getGraphicsConfiguration());
		int availableWidth = bounds.width - insets.left - insets.right;
		int availableHeight = bounds.height - insets.top - insets.bottom;
		dialog.getContentPane().setPreferredSize(
				new Dimension(Math.min(width, availableWidth - 64), Math.min(height, availableHeight - 80)));
		dialog.pack();
		dialog.setLocationRelativeTo(parent);
	}
}
