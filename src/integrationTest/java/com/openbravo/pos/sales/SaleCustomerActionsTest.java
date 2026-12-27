package com.openbravo.pos.sales;

import static org.assertj.core.api.Assertions.assertThat;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.customers.CustomersPanel;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.AppUserView;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.ticket.TaxInfo;
import com.openbravo.pos.ticket.TicketInfo;
import com.openbravo.pos.ticket.TicketLineInfo;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import org.junit.jupiter.api.Test;

class SaleCustomerActionsTest {
	@Test
	void onlyTwoTouchActionsFitTranslatedThemesAndScalesWithoutDestructiveDefault() throws Exception {
		Locale originalLocale = Locale.getDefault();
		var originalTheme = UIManager.getLookAndFeel();
		String originalScale = System.getProperty("flatlaf.uiScale");
		var resetScale = UIScale.class.getDeclaredMethod("tests_uninitialize");
		resetScale.setAccessible(true);
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					for (String scale : new String[]{"1", "1.25", "1.5", "2"}) {
						System.setProperty("flatlaf.uiScale", scale);
						resetScale.invoke(null);
						for (boolean dark : new boolean[]{false, true}) {
							UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
							RetailPOSTheme.applyFonts();
							for (String language : new String[]{"en", "es", "ca"}) {
								AppLocal.setLocale(Locale.forLanguageTag(language));
								for (boolean permitted : new boolean[]{true, false}) {
									withDialog(() -> assertThat(
											SaleCustomerActions.show(null, "Clienta de prova", permitted))
											.isEqualTo(SaleCustomerActions.Action.CANCEL), dialog -> {
												List<JButton> buttons = buttons(dialog);
												assertThat(buttons).extracting(JButton::getText).containsExactly(
														AppLocal.getIntString("customer.viewdetails"),
														AppLocal.getIntString("customer.removefromsale"));
												assertThat(buttons.getFirst().isEnabled()).isEqualTo(permitted);
												assertThat(buttons.getLast().isEnabled()).isTrue();
												assertThat(dialog.getRootPane().getDefaultButton())
														.isEqualTo(permitted ? buttons.getFirst() : null);
												if (!permitted)
													assertThat(dialog.getFocusOwner()).isNotSameAs(buttons.getLast());
												for (JButton button : buttons) {
													assertThat(button.getHeight())
															.isGreaterThanOrEqualTo(UIScale.scale(48));
													var insets = button.getInsets();
													assertThat(button.getWidth() - insets.left - insets.right)
															.isGreaterThanOrEqualTo(
																	button.getFontMetrics(button.getFont())
																			.stringWidth(button.getText()));
												}
												var content = dialog.getContentPane();
												assertThat(content.getWidth()).isLessThanOrEqualTo(UIScale.scale(900));
												BufferedImage image = new BufferedImage(content.getWidth(),
														content.getHeight(), BufferedImage.TYPE_INT_RGB);
												var graphics = image.createGraphics();
												content.paint(graphics);
												graphics.dispose();
												Path output = Path.of("build/reports/sale-customer-actions");
												Files.createDirectories(output);
												ImageIO.write(image, "png", output.resolve(
														language + "-" + dark + "-" + scale + "-" + permitted + ".png")
														.toFile());
												JOptionPane pane = findPane(dialog);
												Object binding = pane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
														.get(KeyStroke.getKeyStroke("ESCAPE"));
												assertThat(binding).isNotNull();
												pane.getActionMap().get(binding).actionPerformed(
														new java.awt.event.ActionEvent(pane, 0, "escape"));
											});
								}
							}
						}
					}
				} catch (Exception exception) {
					throw new AssertionError(exception);
				}
			});
		} finally {
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			resetScale.invoke(null);
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
		}
	}

	@Test
	void closingKeepsTheCustomerAndRemovalOnlyChangesTheSaleReference() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				for (boolean permitted : new boolean[]{true, false}) {
					var panel = new JPanelTicketSales() {
						@Override
						protected boolean canOpenCustomerAccount() {
							return permitted;
						}
						@Override
						protected void resetSouthComponent() {
						}
					};
					var tax = new TaxInfo("tax", "Tax", "cat", new java.util.Date(0), null, null, 0, false, null);
					var ticket = new TicketInfo();
					var customer = new CustomerInfoExt("fictional");
					customer.setName("Clienta de prova");
					customer.setCurdebt(25.0);
					ticket.setCustomer(customer);
					var line = new TicketLineInfo("Fictional item", "cat", 2, 10, tax);
					ticket.addLine(line);
					setField(panel, "m_oTicket", ticket);
					setField(panel, "m_ticketlines", new JTicketLines());
					setField(panel, "taxeslogic", new TaxesLogic(List.of(tax)));
					var changed = new AtomicInteger();
					panel.setTicketChangeListener(changed::incrementAndGet);
					JButton customerButton = (JButton) field(panel, "btnCustomer");
					withDialog(() -> customerButton.doClick(0),
							dialog -> dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING)));
					assertThat(ticket.getCustomer()).isSameAs(customer);
					assertThat(changed.get()).isZero();
					withDialog(() -> customerButton.doClick(0), dialog -> buttons(dialog).getLast().doClick(0));
					assertThat(ticket.getCustomer()).isNull();
					assertThat(ticket.getLines()).containsExactly(line);
					assertThat(line.getPrice()).isEqualTo(10);
					assertThat(line.getMultiply()).isEqualTo(2);
					assertThat(customer.getCurdebt()).isEqualTo(25);
					assertThat(changed.get()).isEqualTo(1);
					setField(panel, "dlCustomers", new com.openbravo.pos.customers.DataLogicCustomers() {
						@Override
						public List<com.openbravo.pos.customers.CustomerInfo> searchCustomers(String query) {
							assertThat(query).isEqualTo("Clienta");
							return List.of(customer);
						}
					});
					setField(panel, "dlSales", new com.openbravo.pos.forms.DataLogicSales() {
						@Override
						public CustomerInfoExt loadCustomerExt(String id) {
							assertThat(id).isEqualTo(customer.getId());
							return customer;
						}
					});
					withDialog(() -> customerButton.doClick(0), dialog -> {
						assertThat(dialog).isInstanceOf(com.openbravo.pos.customers.JCustomerFinder.class);
						assertThat(buttons(dialog).stream().filter(JButton::isVisible).map(JButton::getText))
								.doesNotContain(AppLocal.getIntString("customer.remove"));
						dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING));
					});
					assertThat(ticket.getCustomer()).isNull();
					withDialog(() -> customerButton.doClick(0), dialog -> {
						var field = dialog.getClass().getDeclaredField("searchField");
						field.setAccessible(true);
						var search = (javax.swing.JTextField) field.get(dialog);
						search.setText("Clienta");
						search.postActionEvent();
						buttons(dialog).stream().filter(
								button -> AppLocal.getIntString("button.selectcustomer").equals(button.getText()))
								.findFirst().orElseThrow().doClick(0);
					});
					assertThat(ticket.getCustomer()).isSameAs(customer);
					assertThat(ticket.getLines()).containsExactly(line);
				}
			} catch (Exception exception) {
				throw new AssertionError(exception);
			}
		});
	}

	@Test
	void unknownPhoneCreationAssignsTheNewCustomerToTheCurrentSale() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				var panel = new JPanelTicketSales() {
					@Override
					protected void resetSouthComponent() {
					}
				};
				var tax = new TaxInfo("tax", "Tax", "cat", new java.util.Date(0), null, null, 0, false, null);
				var ticket = new TicketInfo();
				var line = new TicketLineInfo("Fictional item", "cat", 2, 10, tax);
				ticket.addLine(line);
				var created = new CustomerInfoExt("new-customer");
				AtomicInteger changed = new AtomicInteger();
				panel.setTicketChangeListener(changed::incrementAndGet);
				setField(panel, "m_oTicket", ticket);
				setField(panel, "m_ticketlines", new JTicketLines());
				setField(panel, "taxeslogic", new TaxesLogic(List.of(tax)));
				setField(panel, "dlCustomers", new com.openbravo.pos.customers.DataLogicCustomers() {
					@Override
					public List<com.openbravo.pos.customers.CustomerInfo> searchCustomers(String query) {
						assertThat(query).isEqualTo("655 774 567");
						return List.of();
					}
					@Override
					public List<com.openbravo.pos.customers.CustomerInfo> findCustomersByPhone(String phone) {
						assertThat(phone).isEqualTo("655774567");
						return List.of();
					}
					@Override
					public CustomerInfoExt createCustomer(String name, String phone) {
						created.setName(name);
						created.setPhone(phone);
						return created;
					}
				});
				setField(panel, "dlSales", new com.openbravo.pos.forms.DataLogicSales() {
					@Override
					public CustomerInfoExt loadCustomerExt(String id) {
						assertThat(id).isEqualTo(created.getId());
						return created;
					}
				});
				withDialog(() -> ((JButton) field(panel, "btnCustomer")).doClick(0), finder -> {
					var searchField = finder.getClass().getDeclaredField("searchField");
					searchField.setAccessible(true);
					var search = (javax.swing.JTextField) searchField.get(finder);
					search.setText("655 774 567");
					search.postActionEvent();
					withDialog(() -> buttons(finder).stream()
							.filter(button -> AppLocal.getIntString("customer.new").equals(button.getText()))
							.findFirst().orElseThrow().doClick(0), creation -> {
								input(creation, "customer.name").setText("Maria");
								assertThat(input(creation, "customer.phone").getText()).isEqualTo("655 774 567");
								creation.getRootPane().getDefaultButton().doClick(0);
							});
				});
				assertThat(ticket.getCustomer()).isSameAs(created);
				assertThat(created.getName()).isEqualTo("Maria");
				assertThat(created.getPhone()).isEqualTo("655774567");
				assertThat(ticket.getLines()).containsExactly(line);
				assertThat(changed.get()).isEqualTo(1);
			} catch (Exception exception) {
				throw new AssertionError(exception);
			}
		});
	}

	private static javax.swing.JTextField input(Container container, String labelKey) {
		for (Component child : container.getComponents()) {
			if (child instanceof javax.swing.JLabel label && AppLocal.getIntString(labelKey).equals(label.getText()))
				return (javax.swing.JTextField) label.getLabelFor();
			if (child instanceof Container nested) {
				var field = input(nested, labelKey);
				if (field != null)
					return field;
			}
		}
		return null;
	}

	@Test
	void viewingUsesTheExistingScopedSaleHandoffAndClearsItAfterNavigation() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				var ticket = new TicketInfo();
				var customer = new CustomerInfoExt("fictional");
				customer.setName("Clienta de prova");
				ticket.setCustomer(customer);
				var navigations = new AtomicInteger();
				AtomicReference<AppUserView> owner = new AtomicReference<>();
				owner.set((AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
						new Class<?>[]{AppUserView.class}, (proxy, method, args) -> {
							if (method.getName().equals("showTask")) {
								assertThat(args[0]).isEqualTo(CustomersPanel.class.getName());
								var request = JPanelTicketSales.consumeCustomerAccountRequest(owner.get());
								assertThat(request.customerId()).isEqualTo(customer.getId());
								assertThat(request.ticket()).isNotSameAs(ticket);
								assertThat(request.ticket().getCustomer().getId()).isEqualTo(customer.getId());
								assertThat(request.ticket().getLinesCount()).isZero();
								assertThat(request.sharedTicketId()).isNull();
								navigations.incrementAndGet();
							}
							return null;
						}));
				AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(),
						new Class<?>[]{AppView.class},
						(proxy, method, args) -> method.getName().equals("getAppUserView") ? owner.get() : null);
				var panel = new JPanelTicketSales() {
					@Override
					protected boolean canOpenCustomerAccount() {
						return true;
					}
				};
				setField(panel, "m_App", app);
				setField(panel, "m_oTicket", ticket);
				withDialog(() -> ((JButton) field(panel, "btnCustomer")).doClick(0),
						dialog -> buttons(dialog).getFirst().doClick(0));
				assertThat(navigations.get()).isEqualTo(1);
				assertThat(ticket.getCustomer()).isSameAs(customer);
				assertThat(JPanelTicketSales.consumeCustomerAccountRequest(owner.get())).isNull();
			} catch (Exception exception) {
				throw new AssertionError(exception);
			}
		});
	}

	private interface CheckedRunnable {
		void run() throws Exception;
	}
	private interface DialogCheck {
		void accept(JDialog dialog) throws Exception;
	}
	private static void withDialog(CheckedRunnable open, DialogCheck check) throws Exception {
		var alreadyOpen = java.util.Arrays.stream(Window.getWindows()).filter(Window::isShowing).toList();
		AtomicReference<Throwable> failure = new AtomicReference<>();
		AtomicInteger inspected = new AtomicInteger();
		Timer timer = new Timer(40, null);
		timer.addActionListener(event -> {
			for (Window window : Window.getWindows()) {
				if (!(window instanceof JDialog dialog) || !dialog.isShowing() || alreadyOpen.contains(window))
					continue;
				timer.stop();
				inspected.incrementAndGet();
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
			timer.start();
			open.run();
		} finally {
			timer.stop();
		}
		if (failure.get() != null)
			throw new AssertionError(failure.get());
		assertThat(inspected.get()).isEqualTo(1);
	}
	private static List<JButton> buttons(Container container) {
		var result = new ArrayList<JButton>();
		for (Component child : container.getComponents()) {
			if (child instanceof JButton button)
				result.add(button);
			else if (child instanceof Container nested)
				result.addAll(buttons(nested));
		}
		return result;
	}
	private static JOptionPane findPane(Container container) {
		if (container instanceof JOptionPane pane)
			return pane;
		for (Component child : container.getComponents()) {
			if (child instanceof Container nested) {
				var pane = findPane(nested);
				if (pane != null)
					return pane;
			}
		}
		return null;
	}
	private static Object field(Object target, String name) throws Exception {
		var field = JPanelTicket.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(target);
	}
	private static void setField(Object target, String name, Object value) throws Exception {
		var field = JPanelTicket.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}
}
