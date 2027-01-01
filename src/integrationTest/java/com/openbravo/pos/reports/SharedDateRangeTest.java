package com.openbravo.pos.reports;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.gui.ListQBFModelNumber;
import com.openbravo.data.loader.QBFCompareEnum;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.panels.JTicketsFinder;
import java.awt.Component;
import java.awt.Container;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.swing.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

public class SharedDateRangeTest {

	@Test
	public void calendarDayNumbersFitNaturalGridCellsInBothThemesAndTranslatedLocales() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		Locale original = Locale.getDefault();
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		Object originalFont = UIManager.get("defaultFont");
		try {
			com.openbravo.pos.theme.RetailPOSTheme.registerDefaultsSource();
			for (Locale locale : new Locale[]{Locale.ENGLISH, Locale.forLanguageTag("es-ES"),
					Locale.forLanguageTag("ca-ES")}) {
				AppLocal.setLocale(locale);
				for (boolean dark : new boolean[]{false, true}) {
					for (float fontSize : new float[]{15f, 19f, 23f}) {
						SwingUtilities.invokeAndWait(() -> {
							if (dark)
								com.formdev.flatlaf.FlatDarkLaf.setup();
							else
								com.formdev.flatlaf.FlatLightLaf.setup();
							UIManager.put("defaultFont",
									com.openbravo.pos.theme.RetailPOSTheme.MANROPE_MEDIUM.deriveFont(fontSize));
							JDialog dialog = newRangeDialog();
							try {
								layout(dialog);
								checkCalendarDays(dialog);
								clickDay(dialog, LocalDate.of(2026, 12, 10));
								layout(dialog);
								checkCalendarDays(dialog);
								clickDay(dialog, LocalDate.of(2026, 12, 24));
								layout(dialog);
								checkCalendarDays(dialog);
							} finally {
								dialog.dispose();
							}
						});
					}
				}
			}
		} finally {
			AppLocal.setLocale(original);
			SwingUtilities.invokeAndWait(() -> {
				try {
					UIManager.put("defaultFont", originalFont);
					UIManager.setLookAndFeel(originalTheme);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
		}
	}

	private static JDialog newRangeDialog() {
		try {
			var constructor = ReportDateRangeDialog.class.getDeclaredConstructor(Component.class, LocalDate.class,
					LocalDate.class);
			constructor.setAccessible(true);
			return constructor.newInstance(new JPanel(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private static void checkCalendarDays(JDialog dialog) {
		int count = 0;
		for (Component child : ((JPanel) field(dialog, "days")).getComponents()) {
			if (child instanceof JToggleButton day) {
				count++;
				assertFalse(day.isPreferredSizeSet(), "Day sizing must remain content-derived");
				assertTrue(day.getHeight() >= com.formdev.flatlaf.util.UIScale.scale(48), day.getText());
				var insets = day.getInsets();
				assertTrue(
						day.getFontMetrics(day.getFont()).stringWidth(day.getText()) + insets.left + insets.right <= day
								.getWidth(),
						() -> "Clipped day " + day.getText() + " at " + day.getFont().getSize() + "pt");
			}
		}
		assertEquals(42, count);
	}

	@Test
	public void reportsApplyBothDatesOnceAndCancelKeepsTheAppliedRange() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			AtomicInteger loads = new AtomicInteger();
			ReportPeriodSelector selector = new ReportPeriodSelector(loads::incrementAndGet);
			JPanel presets = (JPanel) ((JPanel) selector.getComponent(0)).getComponent(0);
			((JToggleButton) presets.getComponent(5)).doClick();
			loads.set(0);
			JButton picker = (JButton) ((JPanel) ((JPanel) selector.getComponent(1)).getComponent(1)).getComponent(0);
			LocalDate first = selector.getParameters().getStartInclusive().toInstant().atZone(ZoneId.systemDefault())
					.toLocalDate();
			withDialog(picker, dialog -> {
				clickDay(dialog, first.plusDays(9));
				assertFalse(((JButton) field(dialog, "apply")).isEnabled());
				clickDay(dialog, first.plusDays(3));
				((JButton) field(dialog, "apply")).doClick();
			});
			assertEquals(1, loads.get());
			assertEquals(midnight(first.plusDays(3)), selector.getParameters().getStartInclusive());
			assertEquals(midnight(first.plusDays(10)), selector.getParameters().getEndExclusive());
			withDialog(picker, dialog -> {
				clickDay(dialog, first.plusDays(6));
				dialog.dispatchEvent(new java.awt.event.WindowEvent(dialog, java.awt.event.WindowEvent.WINDOW_CLOSING));
			});
			assertEquals(1, loads.get());
			assertEquals(midnight(first.plusDays(3)), selector.getParameters().getStartInclusive());
			assertEquals(midnight(first.plusDays(10)), selector.getParameters().getEndExclusive());

			ReportPeriodSelector manual = new ReportPeriodSelector();
			JPanel controls = (JPanel) manual.getComponent(0);
			JButton load = new JButton("Load");
			load.addActionListener(e -> loads.incrementAndGet());
			manual.addActionButton(load);
			LocalDate yesterday = LocalDate.now().minusDays(1);
			withDialog((JButton) controls.getComponent(0), dialog -> ((JButton) field(dialog, "apply")).doClick());
			assertEquals(1, loads.get());
			assertEquals(midnight(yesterday), manual.getParameters().getStartInclusive());
			load.doClick();
			assertEquals(2, loads.get());
		});
	}

	@Test
	public void receiptSearchUsesInclusiveWholeDaysAcrossDstAndCanClearOrCancel() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		TimeZone original = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"));
			SwingUtilities.invokeAndWait(() -> {
				JTicketsFinder finder = newFinder();
				try {
					Object[] unrestricted = parameters(finder);
					assertEquals(QBFCompareEnum.COMP_NONE, unrestricted[6]);
					assertEquals(QBFCompareEnum.COMP_NONE, unrestricted[8]);
					JButton picker = (JButton) field(finder, "dateRangeButton");
					JButton clear = (JButton) field(finder, "clearDatesButton");
					assertFalse(clear.isEnabled());
					Timer timer = (Timer) field(finder, "searchTimer");
					for (LocalDate day : new LocalDate[]{LocalDate.of(2026, 3, 29), LocalDate.of(2026, 10, 25)}) {
						setField(finder, "startDate", day);
						setField(finder, "endDate", day);
						withDialog(picker, dialog -> {
							clickDay(dialog, day);
							clickDay(dialog, day);
							((JButton) field(dialog, "apply")).doClick();
						});
						assertTrue(timer.isRunning());
						timer.stop();
						Object[] applied = parameters(finder);
						assertEquals(QBFCompareEnum.COMP_GREATEROREQUALS, applied[6]);
						assertEquals(QBFCompareEnum.COMP_LESS, applied[8]);
						assertEquals(midnight(day), applied[7]);
						assertEquals(midnight(day.plusDays(1)), applied[9]);
						long hours = (((Date) applied[9]).getTime() - ((Date) applied[7]).getTime()) / 3_600_000;
						assertEquals(day.getMonthValue() == 3 ? 23 : 25, hours);
						assertTrue(clear.isEnabled());
						withDialog(picker, dialog -> {
							clickDay(dialog, day.minusDays(1));
							Object escape = dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
									.get(KeyStroke.getKeyStroke("ESCAPE"));
							dialog.getRootPane().getActionMap().get(escape).actionPerformed(null);
						});
						assertFalse(timer.isRunning());
						assertArrayEquals(applied, parameters(finder));
					}
					clear.doClick();
					assertTrue(timer.isRunning());
					timer.stop();
					assertFalse(clear.isEnabled());
					assertEquals(QBFCompareEnum.COMP_NONE, parameters(finder)[6]);
					assertEquals(QBFCompareEnum.COMP_NONE, parameters(finder)[8]);
					assertNull(parameters(finder)[7]);
					assertNull(parameters(finder)[9]);
				} finally {
					((Timer) field(finder, "searchTimer")).stop();
					finder.dispose();
				}
			});
		} finally {
			TimeZone.setDefault(original);
		}
	}

	@Test
	public void translatedRangeActionsFitReportsAndReceiptSearchInBothThemes() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		Locale original = Locale.getDefault();
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		try {
			for (Locale locale : new Locale[]{Locale.ENGLISH, Locale.forLanguageTag("es-ES"),
					Locale.forLanguageTag("ca-ES")}) {
				AppLocal.setLocale(locale);
				for (boolean dark : new boolean[]{false, true}) {
					SwingUtilities.invokeAndWait(() -> {
						if (dark)
							com.formdev.flatlaf.FlatDarkLaf.setup();
						else
							com.formdev.flatlaf.FlatLightLaf.setup();
						JTicketsFinder finder = newFinder();
						try {
							setField(finder, "startDate", LocalDate.of(2025, 12, 31));
							setField(finder, "endDate", LocalDate.of(2026, 12, 31));
							invoke(finder, "updateDateRange");
							finder.pack();
							finder.setSize(800, finder.getHeight());
							layout(finder);
							checkButton((JButton) field(finder, "dateRangeButton"));
							checkButton((JButton) field(finder, "clearDatesButton"));
							for (JPanel report : new JPanel[]{new JPanelProductSales(), new JPanelPaymentSales(),
									new JPanelTaxSummary()}) {
								report.setSize(1000, 720);
								layout(report);
								checkRangeButtons(report);
								assertNotNull(findSelector(report));
							}
						} finally {
							finder.dispose();
						}
					});
				}
			}
		} finally {
			AppLocal.setLocale(original);
			SwingUtilities.invokeAndWait(() -> {
				try {
					UIManager.setLookAndFeel(originalTheme);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
		}
	}

	private static ReportPeriodSelector findSelector(Container parent) {
		for (Component child : parent.getComponents()) {
			if (child instanceof ReportPeriodSelector selector)
				return selector;
			if (child instanceof Container container) {
				ReportPeriodSelector found = findSelector(container);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private static void checkRangeButtons(Container parent) {
		ReportPeriodSelector selector = findSelector(parent);
		assertNotNull(selector);
		if (field(selector, "presets") != null) {
			((JToggleButton[]) field(selector, "presets"))[5].doClick();
			layout(parent);
		}
		checkButton((JButton) field(selector, "rangePicker"));
	}

	private static void checkButton(JButton button) {
		assertTrue(button.getWidth() >= button.getPreferredSize().width, button.getText());
		assertTrue(button.getHeight() >= 48, button.getText());
		assertTrue(button.getFontMetrics(button.getFont()).stringWidth(button.getText()) + button.getInsets().left
				+ button.getInsets().right <= button.getWidth(), button.getText());
	}

	private static void layout(Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents())
			if (child instanceof Container container)
				layout(container);
	}

	private static JTicketsFinder newFinder() {
		try {
			var constructor = JTicketsFinder.class.getDeclaredConstructor(Frame.class, boolean.class);
			constructor.setAccessible(true);
			JTicketsFinder finder = constructor.newInstance(null, true);
			invoke(finder, "initComponents");
			((JComboBox) field(finder, "ticketTypeCombo")).addItem("Sales");
			((JComboBox) field(finder, "moneyCompareCombo")).setModel(ListQBFModelNumber.getMandatoryNumber());
			setField(finder, "searchTimer", new Timer(300, e -> {
			}));
			return finder;
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private static Object[] parameters(JTicketsFinder finder) {
		try {
			return (Object[]) finder.createValue();
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private static Date midnight(LocalDate day) {
		return Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	private static void withDialog(JButton opener, Consumer<JDialog> action) {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		AtomicInteger found = new AtomicInteger();
		Timer timer = new Timer(100, e -> {
			for (Window window : Window.getWindows()) {
				if (window instanceof ReportDateRangeDialog dialog && dialog.isShowing()) {
					found.incrementAndGet();
					try {
						action.accept(dialog);
					} catch (Throwable t) {
						failure.set(t);
					} finally {
						dialog.dispose();
					}
				}
			}
		});
		timer.setRepeats(false);
		timer.start();
		opener.doClick();
		timer.stop();
		assertEquals(1, found.get(), "Expected shared range dialog");
		if (failure.get() != null)
			throw new AssertionError(failure.get());
	}

	private static void clickDay(JDialog dialog, LocalDate day) {
		for (Component child : ((JPanel) field(dialog, "days")).getComponents()) {
			if (child instanceof JToggleButton button && day.equals(button.getClientProperty("report.date"))) {
				button.doClick();
				return;
			}
		}
		throw new AssertionError("Missing day " + day);
	}

	private static Object field(Object target, String name) {
		try {
			var field = target.getClass().getDeclaredField(name);
			field.setAccessible(true);
			return field.get(target);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private static void setField(Object target, String name, Object value) {
		try {
			var field = target.getClass().getDeclaredField(name);
			field.setAccessible(true);
			field.set(target, value);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private static void invoke(Object target, String name) {
		try {
			var method = target.getClass().getDeclaredMethod(name);
			method.setAccessible(true);
			method.invoke(target);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}
