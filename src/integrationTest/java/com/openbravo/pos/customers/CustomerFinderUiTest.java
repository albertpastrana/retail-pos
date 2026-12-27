package com.openbravo.pos.customers;

import static org.assertj.core.api.Assertions.assertThat;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.basic.BasicException;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import org.junit.jupiter.api.Test;

class CustomerFinderUiTest {
	@Test
	void translatedDialogsFitThemesAndScalesWithCancelLeftCreatePrimaryAndNameFocused() throws Exception {
		withTheme(() -> {
			String originalScale = System.getProperty("flatlaf.uiScale");
			var resetScale = UIScale.class.getDeclaredMethod("tests_uninitialize");
			resetScale.setAccessible(true);
			try {
				for (String scale : new String[]{"1", "1.25", "1.5", "2"}) {
					System.setProperty("flatlaf.uiScale", scale);
					resetScale.invoke(null);
					for (boolean dark : new boolean[]{false, true}) {
						UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
						RetailPOSTheme.applyFonts();
						for (String language : new String[]{"en", "es", "ca"}) {
							AppLocal.setLocale(Locale.forLanguageTag(language));
							RecordingCustomers data = new RecordingCustomers();
							JCustomerFinder finder = JCustomerFinder.getCustomerFinder(null, data);
							finder.search(null);
							withDialog(() -> finder.setVisible(true), dialog -> {
								List<JButton> actions = visibleButtons(dialog);
								assertThat(actions).extracting(JButton::getText).containsExactly(
										text("customer.cancel"), text("customer.new"), text("button.selectcustomer"));
								assertThat(actions.get(0).getX()).isLessThan(actions.get(1).getX());
								assertThat(actions.get(1).getX()).isLessThan(actions.get(2).getX());
								assertThat(actions.getLast().isEnabled()).isFalse();
								checkButtonFit(actions);
								assertThat(dialog.getMostRecentFocusOwner()).isSameAs(search(finder));
								search(finder).setText("+34 (655) 774-567");
								search(finder).postActionEvent();
								assertThat(data.searched).isEqualTo("+34 (655) 774-567");
								assertThat(components(dialog, JList.class).getFirst().getModel().getSize()).isZero();
								screenshot(dialog, language + "-" + dark + "-" + scale + "-search");
								withDialog(() -> actions.get(1).doClick(0), creation -> {
									List<JTextField> inputs = components(creation, JTextField.class);
									assertThat(inputs).hasSize(2);
									assertThat(inputs.getFirst().getText()).isEmpty();
									assertThat(inputs.getLast().getText()).isEqualTo("+34 (655) 774-567");
									assertThat(creation.getMostRecentFocusOwner()).isSameAs(inputs.getFirst());
									var policy = creation.getFocusTraversalPolicy();
									assertThat(policy.getComponentAfter(creation, inputs.getFirst()))
											.isSameAs(inputs.getLast());
									List<JButton> buttons = visibleButtons(creation);
									assertThat(buttons).extracting(JButton::getText)
											.containsExactly(text("customer.cancel"), text("customer.create"));
									assertThat(buttons.getFirst().getX()).isLessThan(buttons.getLast().getX());
									assertThat(policy.getComponentAfter(creation, inputs.getLast()))
											.isSameAs(buttons.getFirst());
									assertThat(policy.getComponentAfter(creation, buttons.getFirst()))
											.isSameAs(buttons.getLast());
									assertThat(creation.getRootPane().getDefaultButton()).isSameAs(buttons.getLast());
									assertThat(buttons.getLast().getBackground()).isEqualTo(RetailPOSColors.brand());
									checkButtonFit(buttons);
									for (JLabel label : components(creation, JLabel.class)) {
										assertThat(label.getWidth()).isGreaterThanOrEqualTo(
												label.getFontMetrics(label.getFont()).stringWidth(label.getText()));
									}
									screenshot(creation, language + "-" + dark + "-" + scale + "-create");
									buttons.getFirst().doClick(0);
								});
								assertThat(finder.getSelectedCustomer()).isNull();
								assertThat(search(finder).getText()).isEqualTo("+34 (655) 774-567");
								actions.getFirst().doClick(0);
							});
							assertThat(data.created).isZero();
						}
					}
				}
			} finally {
				if (originalScale == null)
					System.clearProperty("flatlaf.uiScale");
				else
					System.setProperty("flatlaf.uiScale", originalScale);
				resetScale.invoke(null);
			}
		});
	}

	@Test
	void onlyPhoneQueriesPrefillAndEveryCancellationPathLeavesSelectionUntouched() throws Exception {
		withTheme(() -> {
			for (String query : new String[]{"", "Maria", "Maria 2", "()", "+", "655774567", "655.774.567"}) {
				for (String cancel : new String[]{"button", "escape", "close"}) {
					RecordingCustomers data = new RecordingCustomers();
					JCustomerFinder finder = JCustomerFinder.getCustomerFinder(null, data);
					finder.search(null);
					withDialog(() -> finder.setVisible(true), dialog -> {
						search(finder).setText(query);
						search(finder).postActionEvent();
						withDialog(() -> button(dialog, "customer.new").doClick(0), creation -> {
							List<JTextField> inputs = components(creation, JTextField.class);
							assertThat(inputs.getFirst().getText()).isEmpty();
							assertThat(inputs.getLast().getText()).isEqualTo(query.startsWith("655") ? query : "");
							if (cancel.equals("button"))
								button(creation, "customer.cancel").doClick(0);
							else if (cancel.equals("escape"))
								escape(creation.getRootPane());
							else
								creation.dispatchEvent(new WindowEvent(creation, WindowEvent.WINDOW_CLOSING));
						});
						assertThat(dialog.isShowing()).isTrue();
						assertThat(finder.getSelectedCustomer()).isNull();
						assertThat(finder.isRemoveRequested()).isFalse();
						escape(dialog.getRootPane());
					});
					assertThat(data.created).isZero();
				}
			}
		});
	}

	@Test
	void createUsesTheDefaultActionAndNormalizesThePrefilledPhone() throws Exception {
		withTheme(() -> {
			RecordingCustomers data = new RecordingCustomers();
			JCustomerFinder finder = JCustomerFinder.getCustomerFinder(null, data);
			finder.search(null);
			withDialog(() -> finder.setVisible(true), dialog -> {
				search(finder).setText(" +34 (655) 774-567 ");
				search(finder).postActionEvent();
				withDialog(() -> button(dialog, "customer.new").doClick(0), creation -> {
					components(creation, JTextField.class).getFirst().setText("Maria");
					invokeKey(creation.getRootPane(), "pressed ENTER");
				});
			});
			assertThat(data.created).isEqualTo(1);
			assertThat(data.savedPhone).isEqualTo("34655774567");
			assertThat(finder.getSelectedCustomer().getName()).isEqualTo("Maria");
			assertThat(finder.getSelectedCustomer().getPhone()).isEqualTo("34655774567");
		});
	}

	@Test
	void duplicatePromptIsLocalizedAndPreservesCancelSelectAndCreateResults() throws Exception {
		withTheme(() -> {
			for (String language : new String[]{"en", "es", "ca"}) {
				AppLocal.setLocale(Locale.forLanguageTag(language));
				for (String action : new String[]{"customer.cancel", "customer.selectExisting",
						"customer.createAnyway"}) {
					RecordingCustomers data = new RecordingCustomers();
					CustomerInfo existing = new CustomerInfo("existing");
					existing.setName("Clienta existent");
					data.duplicates = List.of(existing);
					JCustomerFinder finder = JCustomerFinder.getCustomerFinder(null, data);
					finder.search(null);
					withDialog(() -> finder.setVisible(true), dialog -> {
						withDialog(() -> withDialog(() -> button(dialog, "customer.new").doClick(0), creation -> {
							List<JTextField> fields = components(creation, JTextField.class);
							fields.getFirst().setText("Maria");
							fields.getLast().setText("655774567");
							button(creation, "customer.create").doClick(0);
						}), candidate -> !components(candidate, JOptionPane.class).isEmpty(), duplicate -> {
							assertThat(components(duplicate, JLabel.class).stream().map(JLabel::getText))
									.contains(text("customer.duplicatePhone"));
							assertThat(visibleButtons(duplicate)).extracting(JButton::getText).containsExactly(
									text("customer.cancel"), text("customer.selectExisting"),
									text("customer.createAnyway"));
							assertThat(duplicate.getRootPane().getDefaultButton())
									.isSameAs(button(duplicate, "customer.cancel"));
							button(duplicate, action).doClick(0);
						});
					});
					if (action.equals("customer.cancel")) {
						assertThat(finder.getSelectedCustomer()).isNull();
						assertThat(data.created).isZero();
					} else if (action.equals("customer.selectExisting")) {
						assertThat(finder.getSelectedCustomer()).isSameAs(existing);
						assertThat(data.created).isZero();
					} else {
						assertThat(finder.getSelectedCustomer().getName()).isEqualTo("Maria");
						assertThat(data.created).isEqualTo(1);
					}
				}
			}
		});
	}

	@Test
	void searchAndCreateErrorsAreLocalizedAndDoNotSelectACustomer() throws Exception {
		withTheme(() -> {
			for (String language : new String[]{"en", "es", "ca"}) {
				AppLocal.setLocale(Locale.forLanguageTag(language));
				for (boolean searchFailure : new boolean[]{true, false}) {
					RecordingCustomers data = new RecordingCustomers() {
						@Override
						public List<CustomerInfo> searchCustomers(String query) throws BasicException {
							if (searchFailure)
								throw new BasicException("Synthetic search failure");
							return List.of();
						}
						@Override
						public CustomerInfoExt createCustomer(String name, String phone) throws BasicException {
							throw new BasicException("Synthetic creation failure");
						}
					};
					JCustomerFinder finder = JCustomerFinder.getCustomerFinder(null, data);
					finder.search(null);
					withDialog(() -> finder.setVisible(true), dialog -> {
						CheckedRunnable operation;
						if (searchFailure) {
							operation = () -> search(finder).postActionEvent();
						} else {
							operation = () -> withDialog(() -> button(dialog, "customer.new").doClick(0), creation -> {
								List<JTextField> fields = components(creation, JTextField.class);
								fields.getFirst().setText("Maria");
								fields.getLast().setText("655774567");
								button(creation, "customer.create").doClick(0);
							});
						}
						withDialog(operation, candidate -> !components(candidate, JOptionPane.class).isEmpty(),
								warning -> assertThat(components(warning, JLabel.class).stream().map(JLabel::getText))
										.contains(text(searchFailure ? "customer.finderror" : "customer.createerror")));
						assertThat(finder.getSelectedCustomer()).isNull();
					});
					assertThat(data.created).isZero();
				}
			}
		});
	}

	@Test
	void selectionRemovalAndRequiredFieldValidationKeepTheirExistingContract() throws Exception {
		withTheme(() -> {
			RecordingCustomers data = new RecordingCustomers();
			CustomerInfo existing = new CustomerInfo("existing");
			existing.setName("Maria");
			data.results = List.of(existing);
			for (boolean remove : new boolean[]{false, true}) {
				JCustomerFinder finder = JCustomerFinder.getCustomerFinder(null, data);
				finder.search(existing);
				withDialog(() -> finder.setVisible(true), dialog -> {
					assertThat(visibleButtons(dialog)).extracting(JButton::getText).containsExactly(
							text("customer.cancel"), text("customer.new"), text("customer.remove"),
							text("button.selectcustomer"));
					search(finder).postActionEvent();
					button(dialog, remove ? "customer.remove" : "button.selectcustomer").doClick(0);
				});
				assertThat(finder.isRemoveRequested()).isEqualTo(remove);
				assertThat(finder.getSelectedCustomer()).isSameAs(remove ? null : existing);
			}
			for (boolean omitName : new boolean[]{true, false}) {
				JCustomerFinder finder = JCustomerFinder.getCustomerFinder(null, data);
				finder.search(null);
				withDialog(() -> finder.setVisible(true), dialog -> {
					withDialog(() -> withDialog(() -> button(dialog, "customer.new").doClick(0), creation -> {
						List<JTextField> fields = components(creation, JTextField.class);
						fields.get(omitName ? 1 : 0).setText(omitName ? "655774567" : "Maria");
						button(creation, "customer.create").doClick(0);
					}), candidate -> !components(candidate, JOptionPane.class).isEmpty(), warning -> {
						assertThat(components(warning, JLabel.class).stream().map(JLabel::getText))
								.contains(text("customer.required"));
					});
				});
				assertThat(finder.getSelectedCustomer()).isNull();
				assertThat(data.created).isZero();
			}
		});
	}

	private interface CheckedRunnable {
		void run() throws Exception;
	}
	private interface DialogCheck {
		void accept(JDialog dialog) throws Exception;
	}
	private static void withTheme(CheckedRunnable action) throws Exception {
		Locale originalLocale = Locale.getDefault();
		var originalTheme = UIManager.getLookAndFeel();
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					UIManager.setLookAndFeel(new FlatLightLaf());
					RetailPOSTheme.applyFonts();
					AppLocal.setLocale(Locale.ENGLISH);
					action.run();
				} catch (Exception exception) {
					throw new AssertionError(exception);
				} finally {
					for (Window window : Window.getWindows())
						if (window instanceof JDialog)
							window.dispose();
				}
			});
		} finally {
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
		}
	}

	private static void withDialog(CheckedRunnable open, DialogCheck check) throws Exception {
		withDialog(open, dialog -> true, check);
	}

	private static void withDialog(CheckedRunnable open, Predicate<JDialog> matches, DialogCheck check)
			throws Exception {
		Set<Window> alreadyOpen = Arrays.stream(Window.getWindows()).filter(Window::isShowing)
				.collect(Collectors.toSet());
		AtomicReference<Throwable> failure = new AtomicReference<>();
		boolean[] inspected = {false};
		Set<Window> seen = new HashSet<>();
		Timer watchdog = new Timer(10000, event -> {
			failure.compareAndSet(null, new AssertionError("Timed out waiting for dialog"));
			for (Window window : Window.getWindows())
				if (window instanceof JDialog && !alreadyOpen.contains(window))
					window.dispose();
		});
		Timer timer = new Timer(100, null);
		timer.addActionListener(event -> {
			for (Window window : Window.getWindows()) {
				if (!(window instanceof JDialog dialog) || !dialog.isShowing() || alreadyOpen.contains(window)
						|| !matches.test(dialog))
					continue;
				// Let native WINDOW_OPENED/focus events settle before inspecting the modal.
				if (seen.add(window))
					continue;
				timer.stop();
				inspected[0] = true;
				try {
					check.accept(dialog);
				} catch (Throwable exception) {
					failure.set(exception);
				} finally {
					if (dialog.isShowing())
						dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING));
				}
				break;
			}
		});
		try {
			watchdog.start();
			timer.start();
			open.run();
		} finally {
			timer.stop();
			watchdog.stop();
		}
		if (failure.get() != null)
			throw new AssertionError(failure.get());
		assertThat(inspected[0]).isTrue();
	}

	private static void escape(JComponent component) {
		invokeKey(component, "ESCAPE");
	}
	private static void invokeKey(JComponent component, String stroke) {
		Object binding = component.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(stroke));
		assertThat(binding).isNotNull();
		component.getActionMap().get(binding).actionPerformed(new java.awt.event.ActionEvent(component, 0, stroke));
	}
	private static JTextField search(JCustomerFinder finder) {
		return components(finder, JTextField.class).getFirst();
	}
	private static JButton button(Container container, String key) {
		return visibleButtons(container).stream().filter(button -> text(key).equals(button.getText())).findFirst()
				.orElseThrow();
	}
	private static String text(String key) {
		return AppLocal.getIntString(key);
	}
	private static List<JButton> visibleButtons(Container container) {
		return components(container, JButton.class).stream().filter(Component::isShowing)
				.filter(button -> button.getText() != null && !button.getText().isEmpty()).toList();
	}
	private static <T> List<T> components(Container container, Class<T> type) {
		List<T> result = new ArrayList<>();
		for (Component child : container.getComponents()) {
			if (type.isInstance(child))
				result.add(type.cast(child));
			if (child instanceof Container nested)
				result.addAll(components(nested, type));
		}
		return result;
	}
	private static void checkButtonFit(List<JButton> buttons) {
		for (JButton button : buttons) {
			assertThat(button.getHeight()).isGreaterThanOrEqualTo(UIScale.scale(48));
			var insets = button.getInsets();
			assertThat(button.getWidth() - insets.left - insets.right)
					.isGreaterThanOrEqualTo(button.getFontMetrics(button.getFont()).stringWidth(button.getText()));
			assertThat(button.getX() + button.getWidth()).isLessThanOrEqualTo(button.getParent().getWidth());
		}
	}
	private static void screenshot(JDialog dialog, String name) throws Exception {
		var content = dialog.getContentPane();
		BufferedImage image = new BufferedImage(content.getWidth(), content.getHeight(), BufferedImage.TYPE_INT_RGB);
		var graphics = image.createGraphics();
		content.paint(graphics);
		graphics.dispose();
		Path output = Path.of("build/reports/customer-finder-ui");
		Files.createDirectories(output);
		ImageIO.write(image, "png", output.resolve(name + ".png").toFile());
	}

	private static class RecordingCustomers extends DataLogicCustomers {
		List<CustomerInfo> results = List.of();
		List<CustomerInfo> duplicates = List.of();
		String searched;
		int created;
		String savedPhone;

		@Override
		public List<CustomerInfo> searchCustomers(String query) throws BasicException {
			searched = query;
			return results;
		}
		@Override
		public List<CustomerInfo> findCustomersByPhone(String phone) {
			return duplicates;
		}
		@Override
		public CustomerInfoExt createCustomer(String name, String phone) throws BasicException {
			created++;
			savedPhone = phone;
			CustomerInfoExt customer = new CustomerInfoExt("created");
			customer.setName(name);
			customer.setPhone(phone);
			return customer;
		}
	}
}
