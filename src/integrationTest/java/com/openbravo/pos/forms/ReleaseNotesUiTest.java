package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import org.junit.jupiter.api.Test;

class ReleaseNotesUiTest {
	@Test
	void realLoginWaitsUntilAuthenticationAndShowsIndependentlyOnEachTerminal() throws Exception {
		assertThat(System.getenv(ConfigurationStore.CONFIG_ENVIRONMENT_VARIABLE)).isNull();
		String originalHome = System.getProperty("user.home");
		Locale originalLocale = Locale.getDefault();
		AppLocal.setLocale(Locale.ENGLISH);
		Path temporary = Files.createTempDirectory("release-notes-login-");
		String database = "jdbc:derby:" + temporary.resolve("shop") + ";create=true";
		try {
			for (int run = 0; run < 3; run++) {
				boolean expected = run != 1;
				System.setProperty("user.home",
						temporary.resolve(run == 2 ? "terminal-two" : "terminal-one").toString());
				AppConfig config = ConfigurationStore.load();
				config.setProperty("db.URL", database);
				config.setProperty("db.user", "");
				config.setProperty("db.password", "");
				config.setProperty("machine.display", "Not defined");
				config.setProperty("machine.printer", "screen");
				config.setProperty("update.check", "false");
				if (run == 0) {
					config.setProperty(ReleaseNotes.LAST_SEEN_KEY, "3.2.0");
				}
				var session = AppViewConnection.createSession(config);
				try {
					// Model the first terminal as an existing shop installation with legacy state.
					if (run == 0) {
						java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
						new java.util.Properties().storeToXML(bytes, "Existing terminal");
						try (var statement = session.getConnection().prepareStatement(
								"INSERT INTO RESOURCES(ID, NAME, RESTYPE, CONTENT) VALUES (?, ?, 0, ?)")) {
							statement.setString(1, java.util.UUID.randomUUID().toString());
							statement.setString(2, config.getProperty("machine.hostname") + "/properties");
							statement.setBytes(3, bytes.toByteArray());
							statement.executeUpdate();
						}
					}
					TerminalConfiguration.load(config, session);
				} finally {
					session.close();
				}
				ConfigurationStore.save(config);
				AtomicReference<Throwable> failure = new AtomicReference<>();
				SwingUtilities.invokeAndWait(() -> {
					JFrame frame = new JFrame();
					JRootApp root = new JRootApp();
					frame.setContentPane(root);
					frame.setSize(1024, 768);
					frame.setVisible(true);
					int[] shown = {0};
					Timer closer = new Timer(250, event -> {
						for (Window window : Window.getWindows()) {
							if (!(window instanceof JDialog dialog) || !dialog.isShowing()) {
								continue;
							}
							try {
								assertThat(root.getAppUserView()).isNotNull();
								assertThat(((JPrincipalApp) root.getAppUserView())
										.isCurrentTask("com.openbravo.pos.sales.JPanelTicketSales")).isFalse();
								assertSummaryForCurrentVersion(dialog);
								shown[0]++;
								dialog.getRootPane().getDefaultButton().doClick();
							} catch (Throwable e) {
								failure.set(e);
								dialog.dispose();
							}
						}
					});
					try {
						assertThat(root.initApp(config)).isTrue();
						assertThat(root.getAppUserView()).isNull();
						assertThat(java.util.Arrays.stream(Window.getWindows())
								.anyMatch(window -> window instanceof JDialog && window.isShowing())).isFalse();
						closer.start();
						root.openSalesView();
						assertThat(shown[0]).isEqualTo(expected ? 1 : 0);
						assertThat(config.getProperty(ReleaseNotes.LAST_SEEN_KEY)).isEqualTo(AppLocal.APP_VERSION);
					} finally {
						closer.stop();
						root.tryToClose();
						frame.dispose();
					}
				});
				if (failure.get() != null) {
					throw new AssertionError(failure.get());
				}
			}
		} finally {
			System.setProperty("user.home", originalHome);
			AppLocal.setLocale(originalLocale);
		}
	}

	@Test
	void keyboardReachesBothActionsAndHistoryAndEscapeClosesIt() throws Exception {
		java.awt.Robot robot = new java.awt.Robot();
		robot.setAutoDelay(100);
		AtomicReference<JFrame> owner = new AtomicReference<>();
		AtomicReference<JDialog> summary = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			JFrame frame = new JFrame();
			frame.setSize(1024, 768);
			frame.setVisible(true);
			owner.set(frame);
		});
		try {
			// A Gradle-launched JVM can start behind the active macOS application.
			// Activate the owner before showing the modal window, without forcing
			// focus onto any control or bypassing the initial-focus assertion.
			requestForeground();
			SwingUtilities.invokeAndWait(() -> {
				owner.get().toFront();
				owner.get().requestFocus();
			});
			await(() -> owner.get().isFocused());
			SwingUtilities.invokeAndWait(() -> {
				try {
					summary.set(ReleaseNotesDialog.summary(owner.get().getRootPane(),
							new ReleaseNotes().note(AppLocal.APP_VERSION, Locale.getDefault()), "3.1.0"));
					SwingUtilities.invokeLater(() -> summary.get().setVisible(true));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			await(() -> summary.get().isShowing());
			requestForeground();
			SwingUtilities.invokeAndWait(() -> {
				summary.get().toFront();
			});
			AtomicReference<java.awt.Point> titleBar = new AtomicReference<>();
			SwingUtilities.invokeAndWait(() -> {
				JDialog dialog = summary.get();
				java.awt.Point point = dialog.getLocationOnScreen();
				point.translate(dialog.getWidth() / 2, Math.max(1, dialog.getInsets().top / 2));
				titleBar.set(point);
			});
			robot.mouseMove(titleBar.get().x, titleBar.get().y);
			robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
			robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
			robot.waitForIdle();
			await(() -> summary.get().getRootPane().getDefaultButton().isFocusOwner());
			robot.keyPress(java.awt.event.KeyEvent.VK_SHIFT);
			robot.keyPress(java.awt.event.KeyEvent.VK_TAB);
			robot.keyRelease(java.awt.event.KeyEvent.VK_TAB);
			robot.keyRelease(java.awt.event.KeyEvent.VK_SHIFT);
			await(() -> children(summary.get(), JButton.class).stream().anyMatch(button -> button.isFocusOwner()
					&& AppLocal.getIntString("whatsnew.seeAll").equals(button.getText())));
			robot.keyPress(java.awt.event.KeyEvent.VK_SPACE);
			robot.keyRelease(java.awt.event.KeyEvent.VK_SPACE);
			await(() -> java.util.Arrays.stream(Window.getWindows()).anyMatch(window -> window.isShowing()
					&& window instanceof JDialog dialog && !children(dialog, JComboBox.class).isEmpty()));
			robot.keyPress(java.awt.event.KeyEvent.VK_ESCAPE);
			robot.keyRelease(java.awt.event.KeyEvent.VK_ESCAPE);
			await(() -> java.util.Arrays.stream(Window.getWindows())
					.noneMatch(window -> window instanceof JDialog && window.isShowing()));
			SwingUtilities.invokeAndWait(() -> {
				try {
					summary.set(ReleaseNotesDialog.summary(owner.get().getRootPane(),
							new ReleaseNotes().note(AppLocal.APP_VERSION, Locale.getDefault()), "3.1.0"));
					SwingUtilities.invokeLater(() -> summary.get().setVisible(true));
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			await(() -> summary.get().getRootPane().getDefaultButton().isFocusOwner());
			robot.keyPress(java.awt.event.KeyEvent.VK_ENTER);
			robot.keyRelease(java.awt.event.KeyEvent.VK_ENTER);
			await(() -> !summary.get().isShowing());
		} finally {
			SwingUtilities.invokeAndWait(() -> {
				for (Window window : Window.getWindows()) {
					if (window instanceof JDialog) {
						window.dispose();
					}
				}
				owner.get().dispose();
			});
		}
	}

	private static void requestForeground() {
		if (java.awt.Desktop.isDesktopSupported()) {
			var desktop = java.awt.Desktop.getDesktop();
			if (desktop.isSupported(java.awt.Desktop.Action.APP_REQUEST_FOREGROUND))
				desktop.requestForeground(true);
		}
	}

	private static void await(java.util.function.BooleanSupplier condition) throws Exception {
		for (int i = 0; i < 100; i++) {
			AtomicReference<Boolean> success = new AtomicReference<>(false);
			SwingUtilities.invokeAndWait(() -> success.set(condition.getAsBoolean()));
			if (success.get()) {
				return;
			}
			Thread.sleep(50);
		}
		var focus = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager();
		throw new AssertionError("Timed out waiting for the keyboard/focus action: activeWindow="
				+ focus.getActiveWindow() + ", focusedWindow=" + focus.getFocusedWindow() + ", focusOwner="
				+ focus.getFocusOwner() + ", windows=" + java.util.Arrays.toString(Window.getWindows()));
	}

	@Test
	void rendersScrollableSummaryAndHistoryInAllLanguagesAndThemes() throws Exception {
		RetailPOSTheme.registerDefaultsSource();
		Locale original = Locale.getDefault();
		try {
			for (boolean dark : new boolean[]{false, true}) {
				UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
				RetailPOSTheme.applyFonts();
				for (String language : new String[]{"ca", "es", "en"}) {
					AppLocal.setLocale(Locale.forLanguageTag(language));
					SwingUtilities.invokeAndWait(() -> {
						JFrame owner = new JFrame();
						owner.setSize(1024, 768);
						owner.setVisible(true);
						try {
							ReleaseNotes.Note note = new ReleaseNotes().note(AppLocal.APP_VERSION, Locale.getDefault());
							assertThat(note.language()).isEqualTo(
									ReleaseNotesTest.bundledLanguage(AppLocal.APP_VERSION, Locale.getDefault()));
							JDialog summary = ReleaseNotesDialog.summary(owner.getRootPane(), note, "3.1.0");
							try {
								String previousLabel = switch (language) {
									case "ca" -> "Versió mostrada anteriorment: 3.1.0";
									case "es" -> "Versión mostrada anteriormente: 3.1.0";
									default -> "Previously shown version: 3.1.0";
								};
								assertThat(children(summary, javax.swing.JLabel.class).stream()
										.map(javax.swing.JLabel::getText)).contains(previousLabel);
								String prefix = (dark ? "dark-" : "light-") + language;
								for (Dimension size : new Dimension[]{new Dimension(700, 600),
										new Dimension(560, 420)}) {
									summary.setSize(size);
									layout(summary);
									for (JButton button : children(summary, JButton.class)) {
										if (button.getText() == null || button.getText().isEmpty()) {
											continue;
										}
										assertThat(button.isFocusable()).isTrue();
										assertThat(button.getHeight()).isGreaterThanOrEqualTo(48);
										assertThat(button.getWidth())
												.isGreaterThanOrEqualTo(button.getPreferredSize().width);
									}
									snapshot(summary.getContentPane(), prefix + "-summary-" + size.width);
								}
								assertThat(summary.getRootPane().getDefaultButton().getText())
										.isEqualTo(AppLocal.getIntString("whatsnew.gotIt"));
								assertSummaryForCurrentVersion(summary);
							} finally {
								summary.dispose();
							}
							JPanelReleaseNotes full = new JPanelReleaseNotes();
							assertMenuRoutes();
							JComboBox<?> versions = children(full, JComboBox.class).getFirst();
							assertThat(versions.getSelectedItem()).isEqualTo(AppLocal.APP_VERSION);
							List<String> bundledVersions = new ReleaseNotes().versions();
							assertThat(versions.getItemCount()).isEqualTo(bundledVersions.size());
							for (int version = 0; version < versions.getItemCount(); version++) {
								assertThat(versions.getItemAt(version)).isEqualTo(bundledVersions.get(version));
								versions.setSelectedIndex(version);
								for (Dimension size : new Dimension[]{new Dimension(760, 600),
										new Dimension(560, 420)}) {
									full.setSize(size);
									layout(full);
									JScrollPane scroll = children(full, JScrollPane.class).getFirst();
									if (scroll.getViewport().getViewSize().height > scroll.getViewport()
											.getExtentSize().height) {
										assertThat(scroll.getVerticalScrollBar().isVisible()).isTrue();
									}
									assertThat(scroll.getHorizontalScrollBar().isVisible()).isFalse();
									JEditorPane reader = children(full, JEditorPane.class).getFirst();
									assertThat(reader.getCaretPosition()).isZero();
									assertThat(reader.getDocument().getProperty("releaseNotes.language")).isEqualTo(
											ReleaseNotesTest.bundledLanguage((String) versions.getSelectedItem(),
													Locale.getDefault()));
									snapshot(full, (dark ? "dark-" : "light-") + language + "-full-" + version + "-"
											+ size.width);
								}
							}
						} catch (Exception e) {
							throw new RuntimeException(e);
						} finally {
							owner.dispose();
						}
					});
				}
			}
		} finally {
			AppLocal.setLocale(original);
		}
	}

	private static void assertMenuRoutes() {
		for (String role : new String[]{AppUser.ROLE_SELLER, AppUser.ROLE_MANAGER, AppUser.ROLE_ADMINISTRATOR,
				"custom"}) {
			for (boolean administration : new boolean[]{true, false}) {
				AppConfig config = new AppConfig();
				config.load(null);
				AtomicReference<JPrincipalApp> principal = new AtomicReference<>();
				DataLogicSystem system = new DataLogicSystem();
				JRootApp app = new JRootApp() {
					@Override
					public <T> T getBean(Class<T> type) {
						return type == DataLogicSystem.class ? type.cast(system) : super.getBean(type);
					}
					@Override
					public AppProperties getProperties() {
						return config;
					}
					@Override
					public AppUserView getAppUserView() {
						return principal.get();
					}
				};
				AppUser user = new AppUser("test", "test", null, null, role, null) {
					@Override
					public void fillPermissions(DataLogicSystem logic) {
					}
				};
				user.setAdministrationMode(administration);
				JPrincipalApp workspace = new JPrincipalApp(app, user);
				principal.set(workspace);
				var action = workspace.getTaskAction(JPanelReleaseNotes.class.getName());
				assertThat(action).isNotNull();
				action.actionPerformed(null);
				assertThat(workspace.isCurrentTask(JPanelReleaseNotes.class.getName())).isTrue();
				assertThat(children(workspace, JPanelReleaseNotes.class)).hasSize(1);
			}
		}
	}

	@Test
	void postLoginShowsOnceWithUpdateChecksDisabledAndSeeAllOpensHistory() throws Exception {
		assertThat(System.getenv(ConfigurationStore.CONFIG_ENVIRONMENT_VARIABLE)).isNull();
		String home = System.getProperty("user.home");
		Locale originalLocale = Locale.getDefault();
		AppLocal.setLocale(Locale.ENGLISH);
		Path temporary = Files.createTempDirectory("release-notes-terminal-");
		System.setProperty("user.home", temporary.toString());
		try {
			AtomicReference<Throwable> failure = new AtomicReference<>();
			SwingUtilities.invokeAndWait(() -> {
				JFrame owner = new JFrame();
				owner.setSize(1024, 768);
				owner.setVisible(true);
				AppConfig config = ConfigurationStore.load();
				config.setProperty("update.check", "false");
				config.setProperty(ReleaseNotes.LAST_SEEN_KEY, "3.2.0");
				Timer closer = new Timer(250, null);
				int[] stage = {0};
				closer.addActionListener(event -> {
					for (Window window : Window.getWindows()) {
						if (!(window instanceof JDialog dialog) || !dialog.isShowing()) {
							continue;
						}
						try {
							if (stage[0] == 0) {
								assertSummaryForCurrentVersion(dialog);
								stage[0]++;
								JButton seeAll = children(dialog, JButton.class).stream().filter(
										button -> AppLocal.getIntString("whatsnew.seeAll").equals(button.getText()))
										.findFirst().orElseThrow();
								SwingUtilities.invokeLater(seeAll::doClick);
							} else {
								assertThat(children(dialog, JComboBox.class)).hasSize(1);
								stage[0]++;
								closer.stop();
								dialog.dispose();
							}
						} catch (Throwable e) {
							failure.set(e);
							closer.stop();
							dialog.dispose();
						}
					}
				});
				try {
					closer.start();
					ReleaseNotesDialog.showAfterLogin(owner.getRootPane(), config);
					assertThat(stage[0]).isEqualTo(2);
					AppConfig restarted = ConfigurationStore.load();
					assertThat(restarted.getProperty(ReleaseNotes.LAST_SEEN_KEY)).isEqualTo(AppLocal.APP_VERSION);
					ReleaseNotesDialog.showAfterLogin(owner.getRootPane(), restarted);
					assertThat(stage[0]).isEqualTo(2);
				} finally {
					closer.stop();
					owner.dispose();
				}
			});
			if (failure.get() != null) {
				throw new AssertionError(failure.get());
			}
		} finally {
			System.setProperty("user.home", home);
			AppLocal.setLocale(originalLocale);
		}
	}

	private static void assertSummaryForCurrentVersion(JDialog dialog) throws Exception {
		ReleaseNotes.Note note = new ReleaseNotes().note(AppLocal.APP_VERSION, Locale.getDefault());
		String firstHeading = note.markdown().lines().filter(line -> line.startsWith("## ")).findFirst().orElseThrow()
				.substring(3);
		var document = children(dialog, JEditorPane.class).getFirst().getDocument();
		assertThat(document.getText(0, document.getLength()).replaceAll("\\s+", " ")).contains(firstHeading);
	}

	private static void layout(Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents()) {
			if (child instanceof Container container) {
				layout(container);
			}
		}
	}

	private static <T> List<T> children(Container parent, Class<T> type) {
		List<T> result = new ArrayList<>();
		for (Component child : parent.getComponents()) {
			if (type.isInstance(child)) {
				result.add(type.cast(child));
			}
			if (child instanceof Container container) {
				result.addAll(children(container, type));
			}
		}
		return result;
	}

	private static void snapshot(Container panel, String name) throws Exception {
		Path directory = Path.of(System.getProperty("pos.test.outputDir", "build"), "release-notes-ui");
		Files.createDirectories(directory);
		BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
		var graphics = image.createGraphics();
		panel.paint(graphics);
		graphics.dispose();
		ImageIO.write(image, "png", directory.resolve(name + ".png").toFile());
	}
}
