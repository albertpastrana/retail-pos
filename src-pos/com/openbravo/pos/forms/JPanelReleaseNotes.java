package com.openbravo.pos.forms;

import com.openbravo.pos.theme.RetailPOSColors;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.io.IOException;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/**
 * Full, offline release history; also used by the post-login dialog's See all
 * action.
 */
public class JPanelReleaseNotes extends JPanel implements JPanelView, BeanFactoryApp {
	private final JComboBox<String> versions = new JComboBox<>();
	private final JEditorPane content = reader();

	public JPanelReleaseNotes() {
		setLayout(new BorderLayout(0, 16));
		setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		JPanel header = new JPanel(new BorderLayout(12, 0));
		JLabel label = new JLabel(AppLocal.getIntString("whatsnew.version"));
		label.setLabelFor(versions);
		header.add(label, BorderLayout.LINE_START);
		header.add(versions, BorderLayout.CENTER);
		versions.setPreferredSize(new Dimension(versions.getPreferredSize().width, 48));
		versions.getAccessibleContext().setAccessibleName(label.getText());
		add(header, BorderLayout.NORTH);
		add(new JScrollPane(content), BorderLayout.CENTER);
		try {
			ReleaseNotes notes = new ReleaseNotes();
			notes.versions().forEach(versions::addItem);
			versions.addActionListener(event -> showVersion(notes));
			if (notes.versions().contains(AppLocal.APP_VERSION)) {
				versions.setSelectedItem(AppLocal.APP_VERSION);
			}
			showVersion(notes);
		} catch (IOException e) {
			content.setText(document(ReleaseNotes.escape(AppLocal.getIntString("whatsnew.unavailable"))));
		}
	}

	private void showVersion(ReleaseNotes notes) {
		try {
			ReleaseNotes.Note note = notes.note((String) versions.getSelectedItem(), Locale.getDefault());
			content.setText(document(ReleaseNotes.html(note.markdown())));
			content.getDocument().putProperty("releaseNotes.language", note.language());
			content.setCaretPosition(0);
		} catch (IOException e) {
			content.setText(document(ReleaseNotes.escape(AppLocal.getIntString("whatsnew.unavailable"))));
		}
	}

	static JEditorPane reader() {
		JEditorPane reader = new JEditorPane("text/html", "");
		reader.setEditable(false);
		reader.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true);
		reader.setBackground(RetailPOSColors.surface0());
		reader.setForeground(RetailPOSColors.ink());
		reader.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
		reader.getAccessibleContext().setAccessibleName(AppLocal.getIntString("Menu.WhatsNew"));
		return reader;
	}

	static String document(String body) {
		return "<html><head><style>body { color: " + RetailPOSColors.toHex(RetailPOSColors.ink())
				+ "; } h1 { font-size: 150%; } h2 { font-size: 120%; margin-top: 16px; }"
				+ " h3 { font-size: 110%; } p { margin-top: 8px; margin-bottom: 12px; }"
				+ " td { vertical-align: top; }</style></head><body>" + body + "</body></html>";
	}

	@Override
	public void init(AppView app) {
	}
	@Override
	public Object getBean() {
		return this;
	}
	@Override
	public String getTitle() {
		return AppLocal.getIntString("Menu.WhatsNew");
	}
	@Override
	public void activate() {
		versions.requestFocusInWindow();
	}
	@Override
	public boolean deactivate() {
		return true;
	}
	@Override
	public javax.swing.JComponent getComponent() {
		return this;
	}
}
