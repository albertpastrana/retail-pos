package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;
import java.awt.Component;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.data.loader.Session;
import com.openbravo.format.Formats;
import com.openbravo.pos.customers.CustomerAccountPanel;
import com.openbravo.pos.customers.CustomersPanel;
import com.openbravo.pos.customers.CustomerVisit;
import com.openbravo.pos.customers.CustomerVisitPanel;
import com.openbravo.pos.customers.JCustomerFinder;
import com.openbravo.pos.panels.JPanelCloseMoney;
import com.openbravo.pos.payment.JPaymentAccountRefund;
import com.openbravo.pos.payment.JPaymentSelect;
import com.openbravo.pos.sales.JPanelTicket;
import com.openbravo.pos.sales.JPanelTicketEdits;
import com.openbravo.pos.sales.JPanelTicketSales;
import com.openbravo.pos.sales.JRefundLines;
import com.openbravo.pos.sales.JTicketLines;
import com.openbravo.pos.sales.JTicketsBagTicket;
import com.openbravo.pos.sales.JTicketLines;
import com.openbravo.pos.sales.RefundTablesLayoutTest;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.ticket.TicketInfo;

/**
 * Real application, real UI input and real persistence; only master data is
 * seeded.
 */
public class CreditReturnEndToEndTest {
	private JRootApp app;
	private JFrame frame;
	private JFrame printerWindow;
	private Robot robot;
	private Component keyboardTarget;
	private Path output;
	private final List<String> steps = new ArrayList<>();
	private final List<String> titles = new ArrayList<>();
	private final List<String> checks = new ArrayList<>();
	private static final java.util.Map<String, String> DOC_IMAGES = java.util.Map.ofEntries(
			java.util.Map.entry("05.png", "sale-on-account.png"), java.util.Map.entry("11.png", "refund-items.png"),
			java.util.Map.entry("12.png", "reduce-account.png"), java.util.Map.entry("13.png", "refund-balance.png"),
			java.util.Map.entry("14.png", "cash-after-return.png"), java.util.Map.entry("18.png", "pay-account.png"),
			java.util.Map.entry("19.png", "account-settled.png"), java.util.Map.entry("25.png", "partial-payment.png"),
			java.util.Map.entry("26.png", "partial-balance.png"), java.util.Map.entry("29.png", "refund-excess.png"),
			java.util.Map.entry("30.png", "voucher-remainder.png"),
			java.util.Map.entry("31.png", "refund-voucher.png"));

	@Test
	@Timeout(180)
	void cashierSellsReturnsCollectsAndRefundsExcessWithScreenshots() throws Exception {
		Locale before = Locale.getDefault();
		var lookAndFeel = UIManager.getLookAndFeel();
		try {
			startApplication("credit-return-e2e");
			capture("Inici de l'aplicació amb base de dades de prova", frame);
			click(field(app, "m_jSalesMode", AbstractButton.class));
			await(() -> app.getAppUserView() != null, "login");
			capture("Sessió de caixa iniciada amb venedor seleccionat", frame);

			JPanelTicketSales sale = navigate(JPanelTicketSales.class);
			selectCustomer(sale);
			for (int i = 1; i <= 4; i++)
				scan(sale, "88000000000" + i);
			assertThat(edt(sale::getActiveTicket).getTotal()).isEqualTo(200);
			capture("Venda: quatre articles de 50 €, total 200 €", frame);
			edt(() -> {
				assertTicketTables(frame);
				return null;
			});
			checkout(sale);
			JPaymentSelect payment = awaitWindow(JPaymentSelect.class);
			selectTab(payment, AppLocal.getIntString("tab.debt"));
			capture("Venda de 200 €: pagament a compte", payment);
			JPaymentSelect salePayment = payment;
			click(edt(() -> salePayment.getRootPane().getDefaultButton()));
			await(() -> receiptCount(0) == 1, "sale saved");
			checkDebt(200);
			TicketInfo original = latest(0);
			capture("Venda registrada al visor d'impressió", printer());

			selectCustomer(sale);
			openCustomerSheet(sale);
			CustomersPanel sheet = awaitAccountScreen();
			capture("Fitxa del client: deute de 200 €", sheet);
			backToSale(sheet);

			JPanelTicketEdits refunds = openReceipt(original);
			capture("Recuperació del tiquet original de 200 €", frame);
			startReturn(refunds, 3);
			assertThat(edt(refunds::getActiveTicket).getTotal()).isEqualTo(-150);
			capture("Selecció dels tres articles retornats: −150 €", frame);
			edt(() -> {
				assertTicketTables(frame);
				frame.setSize(1024, 900);
				return null;
			});
			robot.waitForIdle();
			edt(() -> {
				assertTicketTables(frame);
				frame.setSize(1280, 900);
				return null;
			});
			robot.waitForIdle();
			checkout(refunds);
			payment = awaitWindow(JPaymentSelect.class);
			JPaymentSelect accountPayment = payment;
			assertThat(edt(() -> find(accountPayment, JTabbedPane.class).getSelectedComponent()))
					.isInstanceOf(JPaymentAccountRefund.class);
			capture("Reduir deute preseleccionat: saldo posterior de 50 €", payment);
			click(edt(() -> accountPayment.getRootPane().getDefaultButton()));
			await(() -> receiptCount(1) == 1, "refund saved");
			checkDebt(50);
			assertThat(cash()).isZero();
			checks.add("Devolució −150 €: deute 50 €; efectiu 0 €; cap pagament cashrefund.");
			capture("Rebut de devolució amb el nou saldo de 50 €", printer());
			JPanelCloseMoney closing = navigate(JPanelCloseMoney.class);
			assertClosingCash(closing, 0);
			capture("Caixa després de la devolució: cap sortida d'efectiu", frame);

			sale = navigate(JPanelTicketSales.class);
			ensureCustomer(sale);
			openCustomerSheet(sale);
			sheet = awaitAccountScreen();
			capture("Fitxa abans de cobrar: 50 € pendents", sheet);
			collect(sheet, 50, "Cobrament dels 50 € pendents");
			checkDebt(0);
			capture("Fitxa després del cobrament: deute zero", sheet);
			backToSale(sheet);
			assertThat(cash()).isEqualTo(50);
			checks.add("Flux principal: venda 200 €, devolució 150 €, cobrament 50 € → deute 0 €, efectiu +50 €.");

			// A second UI-only sale supplies the partial-payment and excess-return cases.
			edt(() -> {
				UIManager.setLookAndFeel(new FlatDarkLaf());
				RetailPOSTheme.applyFonts();
				SwingUtilities.updateComponentTreeUI(frame);
				return null;
			});
			scan(sale, "880000000001");
			capture("Segona venda de 50 € en tema fosc", frame);
			checkout(sale);
			payment = awaitWindow(JPaymentSelect.class);
			selectTab(payment, AppLocal.getIntString("tab.debt"));
			JPaymentSelect secondPayment = payment;
			capture("Segona venda: 50 € a compte", payment);
			click(edt(() -> secondPayment.getRootPane().getDefaultButton()));
			await(() -> receiptCount(0) == 2, "second sale saved");
			checkDebt(50);
			TicketInfo second = latest(0);
			selectCustomer(sale);
			openCustomerSheet(sale);
			sheet = awaitAccountScreen();
			capture("Pagament parcial: saldo inicial de 50 €", sheet);
			collect(sheet, 20, "Pagament parcial de 20 € sobre un deute de 50 €");
			checkDebt(30);
			capture("Pagament parcial confirmat: queden 30 €", sheet);
			backToSale(sheet);
			checks.add("Pagament parcial des de la fitxa real: 20 € de 50 € → saldo 30 €.");

			refunds = openReceipt(second);
			startReturn(refunds, 1);
			capture("Devolució de 50 € quan només queden 30 € de deute", frame);
			checkout(refunds);
			payment = awaitWindow(JPaymentSelect.class);
			JPaymentSelect excessPayment = payment;
			JPaymentAccountRefund panel = edt(() -> find(excessPayment, JPaymentAccountRefund.class));
			capture("Límit al saldo: reduir 30 € i retornar els 20 € restants", payment);
			click(edt(() -> find(panel, AbstractButton.class)));
			assertThat(edt(() -> find(excessPayment, JTabbedPane.class).getSelectedIndex())).isZero();
			capture("Excés de 20 €: val preseleccionat", payment);
			click(edt(() -> excessPayment.getRootPane().getDefaultButton()));
			await(() -> receiptCount(1) == 2, "excess refund saved");
			checkDebt(0);
			assertThat(cash()).isEqualTo(70);
			assertThat(number("SELECT SUM(BALANCE) FROM GIFTVOUCHERS")).isEqualTo(20);
			assertThat(number("SELECT COUNT(*) FROM PAYMENTS WHERE PAYMENT = 'cashrefund'")).isZero();
			assertThat(number("SELECT SUM(TOTAL) FROM PAYMENTS WHERE PAYMENT IN ('debt', 'debtpaid')")).isZero();
			assertThat(number("SELECT UNITS FROM STOCKCURRENT WHERE PRODUCT = 'e2e-4'")).isEqualTo(9);
			assertThat(number("SELECT SUM(UNITS) FROM STOCKCURRENT WHERE PRODUCT IN ('e2e-1','e2e-2','e2e-3')"))
					.isEqualTo(30);
			capture("Rebut amb val de 20 € i deute final zero", printer());
			navigate(JPanelCloseMoney.class);
			capture("Caixa final: 70 € cobrats i cap devolució en efectiu", frame);
			checks.add("Excés: devolució 50 € = reducció del deute 30 € + val 20 €; deute final 0 €.");
			checks.add(
					"Caixa final 70 € = 50 € + 20 € cobrats; cap sortida d'efectiu. Estoc: 3 articles retornats i 1 conservat.");
			writeReport("PASS");
		} catch (Throwable error) {
			if (frame != null)
				capture("ERROR — estat de l'aplicació", frame);
			for (Window window : Window.getWindows())
				if (window instanceof JDialog && window.isShowing())
					capture("ERROR — diàleg obert", window);
			checks.add(error.toString());
			writeReport("FAIL");
			throw error;
		} finally {
			edt(() -> {
				for (Window window : Window.getWindows())
					window.dispose();
				if (app != null && app.getSession() != null)
					app.getSession().close();
				UIManager.setLookAndFeel(lookAndFeel);
				return null;
			});
			AppLocal.setLocale(before);
			Formats.setCurrencyPattern(null);
		}
	}

	@Test
	@Timeout(240)
	void cashierSettlesVisitInLightThemeWithScreenshots() throws Exception {
		Locale before = Locale.getDefault();
		var lookAndFeel = UIManager.getLookAndFeel();
		try {
			startApplication("customer-visit-e2e");
			captureVisit("Aplicació real en tema clar",
					"Base de dades nova, quatre articles de 50 € i un client fictici sense deute.", frame);
			click(field(app, "m_jSalesMode", AbstractButton.class));
			await(() -> app.getAppUserView() != null, "seller login");
			assertThat(edt(() -> app.getAppUserView().getUser().isSellerSession())).isTrue();
			captureVisit("Sessió de caixa",
					"La sessió és de venedor: cada liquidació haurà de demanar una autorització de supervisor.", frame);
			JPanelTicketSales sale = navigate(JPanelTicketSales.class);
			TicketInfo original = sellVisitItems(sale, "A");
			checkDebt(200);
			scan(sale, "880000000001");
			scan(sale, "880000000002");
			String parkedId = edt(sale::getSharedTicketId);
			CustomersPanel sheet = visitSheet(sale);
			captureVisit("A · Compte abans de liquidar",
					"Deute de 200 €. L'acció Liquidar visita és accessible des del compte del client.", sheet);
			CustomerVisitPanel visit = openVisit(sheet);
			captureVisit("A · Liquidar visita: estat inicial",
					"Quatre articles pendents. Cap retorn marcat; per defecte es queda els articles i es cobraria tot el saldo.",
					visit);
			selectVisitReturns(visit, 3);
			assertVisitAmount(visit, "returned", 150);
			assertVisitAmount(visit, "balance", 50);
			assertVisitAmount(visit, "collect", 50);
			captureVisit("A · Retorna tres articles i paga la resta",
					"Devolució de 150 €, saldo després de la devolució de 50 € i cobrament de 50 €, en una sola pantalla.",
					visit);
			CustomerVisitPanel firstVisit = visit;
			edt(() -> {
				firstVisit.setSize(1024, 768);
				firstVisit.validate();
				AbstractButton confirm = field(firstVisit, "confirm", AbstractButton.class);
				assertThat(confirm.getX() + confirm.getWidth()).isLessThanOrEqualTo(confirm.getParent().getWidth());
				return null;
			});
			captureVisit("A · Revisió a 1024 × 768",
					"Les accions, els imports i la taula continuen accessibles en una finestra de caixa més petita.",
					visit);
			confirmVisit(visit, 1, 1);
			checkDebt(0);
			assertThat(cash()).isEqualTo(50);
			assertThat(latest(TicketInfo.RECEIPT_REFUND).getOriginalTicket()).isEqualTo(original.getId());
			assertThat(number("SELECT SUM(UNITS) FROM STOCKCURRENT WHERE PRODUCT IN ('e2e-1','e2e-2','e2e-3')"))
					.isEqualTo(30);
			assertThat(number("SELECT UNITS FROM STOCKCURRENT WHERE PRODUCT = 'e2e-4'")).isEqualTo(9);
			assertPending(0);
			assertReturnMovement(sheet, original.getTicketId());
			captureVisit("A · Visita liquidada",
					"Deute zero. El compte mostra la devolució vinculada a la venda original i el cobrament de 50 €. No queden articles pendents de liquidar.",
					sheet);
			captureVisit("A · Rebut real de la devolució",
					"Retorn de tres articles, sense sortida d'efectiu. El saldo després de la devolució és de 50 €.",
					previousPrinterReceipt());
			captureVisit("A · Rebut real del cobrament", "Cobrament de 50 €; saldo pendent final de 0 €.", printer());
			checks.add(
					"A · Venda 200 € − devolució 150 € − cobrament 50 € = deute 0 €. Estoc restaurat de tres articles; efectiu +50 €; pendents buits.");
			backToSale(sheet);
			assertThat(edt(sale::getSharedTicketId)).isEqualTo(parkedId);
			assertThat(edt(() -> sale.getActiveTicket().getLinesCount())).isEqualTo(2);
			assertThat(edt(() -> sale.getActiveTicket().getCustomer().getId())).isEqualTo("e2e-customer");
			assertThat(number("SELECT COUNT(*) FROM SHAREDTICKETS")).isEqualTo(1);
			edt(() -> {
				field(sale, "m_ticketsbag", com.openbravo.pos.sales.JTicketsBag.class).deleteTicket();
				return null;
			});
			TicketInfo second = sellVisitItems(sale, "B");
			checkDebt(200);
			sheet = visitSheet(sale);
			visit = openVisit(sheet);
			selectVisitReturns(visit, 3);
			CustomerVisitPanel noCollection = visit;
			edt(() -> {
				field(noCollection, "nothing", javax.swing.JToggleButton.class).setSelected(true);
				return null;
			});
			assertVisitAmount(visit, "returned", 150);
			assertVisitAmount(visit, "balance", 50);
			assertVisitAmount(visit, "collect", 0);
			captureVisit("B · Retorna tres articles i deixa el saldo a compte",
					"Seleccionat Res, deixar a compte: es retornen 150 €, no es cobra res i queden 50 € de deute.",
					visit);
			confirmVisit(visit, 2, 1);
			checkDebt(50);
			assertThat(cash()).isEqualTo(50);
			assertThat(latest(TicketInfo.RECEIPT_REFUND).getOriginalTicket()).isEqualTo(second.getId());
			assertPending(1);
			assertReturnMovement(sheet, second.getTicketId());
			captureVisit("B · Retorn desat sense cobrament",
					"El compte conserva 50 € pendents. Només s'ha generat la devolució: cap rebut de cobrament nou.",
					sheet);
			captureVisit("B · Rebut del retorn a compte", "La devolució mostra el saldo de 50 €; no retorna efectiu.",
					printer());
			checks.add(
					"B · Venda 200 € − devolució 150 €, sense cobrar = deute 50 €. Un article pendent; efectiu sense canvis; cap rebut de cobrament addicional.");
			visit = openVisit(sheet);
			captureVisit("C · L'article conservat continua pendent",
					"La visita només mostra el quart article de la segona venda. Els tres ja retornats no es poden retornar de nou.",
					visit);
			CustomerVisitPanel partialVisit = visit;
			edt(() -> {
				field(partialVisit, "partialChoice", javax.swing.JToggleButton.class).setSelected(true);
				return null;
			});
			type(field(visit, "partial", JTextField.class), "20,00");
			assertVisitAmount(visit, "collect", 20);
			captureVisit("C · Cobrament parcial de 20 €",
					"No es retorna cap article. Entrada amb coma decimal: cobrar 20,00 € dels 50 € pendents.", visit);
			confirmVisit(visit, 2, 2);
			checkDebt(30);
			assertThat(cash()).isEqualTo(70);
			assertPending(1);
			captureVisit("C · Queden 30 € pendents",
					"El cobrament parcial no crea cap devolució ni canvia l'estoc. El compte mostra 30 € de deute.",
					sheet);
			captureVisit("C · Rebut real del cobrament parcial", "Rebut de 20 € amb saldo pendent de 30 €.", printer());
			checks.add(
					"C · Cobrament parcial 20 € de 50 € = deute 30 €. Efectiu acumulat 70 €; el quart article continua pendent.");
			visit = openVisit(sheet);
			selectVisitReturns(visit, 1);
			assertVisitAmount(visit, "returned", 50);
			assertVisitAmount(visit, "balance", 0);
			assertVisitAmount(visit, "collect", 0);
			CustomerVisitPanel excessVisit = visit;
			assertThat(edt(() -> field(excessVisit, "voucherRefund", javax.swing.JToggleButton.class).isSelected()))
					.isTrue();
			captureVisit("D · El retorn supera el deute",
					"Article retornat de 50 €: es redueix el deute en 30 € i es retorna l'excés de 20 € amb un val, preseleccionat.",
					visit);
			confirmVisit(visit, 3, 2);
			checkDebt(0);
			assertThat(cash()).isEqualTo(70);
			assertThat(number("SELECT SUM(BALANCE) FROM GIFTVOUCHERS")).isEqualTo(20);
			assertThat(number("SELECT COUNT(*) FROM PAYMENTS WHERE PAYMENT = 'cashrefund'")).isZero();
			assertThat(number("SELECT SUM(TOTAL) FROM PAYMENTS WHERE PAYMENT IN ('debt','debtpaid')")).isZero();
			assertThat(number("SELECT COUNT(*) FROM TICKETS WHERE TICKETTYPE = 1 AND ORIGINALTICKET IS NOT NULL"))
					.isEqualTo(3);
			assertThat(latest(TicketInfo.RECEIPT_REFUND).getOriginalTicket()).isEqualTo(second.getId());
			assertThat(number("SELECT SUM(UNITS) FROM STOCKCURRENT WHERE PRODUCT IN ('e2e-1','e2e-2','e2e-3')"))
					.isEqualTo(30);
			assertThat(number("SELECT UNITS FROM STOCKCURRENT WHERE PRODUCT = 'e2e-4'")).isEqualTo(9);
			assertPending(0);
			captureVisit("D · Compte final saldat",
					"Deute zero i cap article pendent de liquidar. Les devolucions identifiquen la venda original.",
					sheet);
			captureVisit("D · Rebut real amb el val de 20 €",
					"El tiquet inclou el codi del val i el saldo final zero. No surt efectiu de caixa.", printer());
			checks.add(
					"D · Retorn 50 € = reducció del deute 30 € + val 20 €. Deute final 0 €; cap cashrefund; totes tres devolucions vinculades a la seva venda.");
			backToSale(sheet);
			JPanelCloseMoney closing = navigate(JPanelCloseMoney.class);
			assertClosingCash(closing, 70);
			captureVisit("Caixa final",
					"Efectiu real de 70 €: 50 € del primer cobrament i 20 € del parcial. Cap sortida d'efectiu per les devolucions a compte.",
					frame);
			checks.add(
					"Final · Caixa 70 €, val 20 €, deute 0 €. Estoc: articles 1–3 amb 10 unitats cadascun; article 4 amb 9 (una unitat conservada i pagada a la primera visita).");
			writeVisitReport("PASS");
		} catch (Throwable error) {
			if (frame != null)
				capture("ERROR — estat de l'aplicació", frame);
			for (Window window : Window.getWindows())
				if (window instanceof JDialog && window.isShowing())
					capture("ERROR — diàleg obert", window);
			checks.add(error.toString());
			writeVisitReport("FAIL");
			throw error;
		} finally {
			edt(() -> {
				for (Window window : Window.getWindows())
					window.dispose();
				if (app != null && app.getSession() != null)
					app.getSession().close();
				UIManager.setLookAndFeel(lookAndFeel);
				return null;
			});
			AppLocal.setLocale(before);
			Formats.setCurrencyPattern(null);
		}
	}
	private void startApplication(String reportDirectory) throws Exception {
		output = Path.of(System.getProperty("pos.test.outputDir", "build"), "reports", reportDirectory);
		Files.createDirectories(output);
		String url = "jdbc:derby:memory:creditE2E" + UUID.randomUUID().toString().replace("-", "") + ";create=true";
		DatabaseMigrator.migrate(url, null, null);
		AppConfig config = new AppConfig();
		config.load(null);
		config.setProperty("db.URL", url);
		config.setProperty("db.user", "");
		config.setProperty("db.password", "");
		config.setProperty("terminal.id", UUID.randomUUID().toString());
		config.setProperty("machine.hostname", "E2E — compte client");
		config.setProperty("whatsnew.lastSeenVersion", AppLocal.APP_VERSION);
		Session seed = new Session(url, null, null);
		try {
			TerminalConfiguration.load(config, seed);
			try (var sql = seed.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, MAXDEBT, CURDEBT, VISIBLE) VALUES ('e2e-customer', 'E2E', 'Client de prova E2E', 1000, 0, 1)");
				sql.executeUpdate("INSERT INTO CATEGORIES (ID, NAME) VALUES ('e2e-category', 'Articles de prova E2E')");
				for (int i = 1; i <= 4; i++) {
					sql.executeUpdate(
							"INSERT INTO PRODUCTS (ID, REFERENCE, CODE, NAME, PRICEBUY, PRICESELL, CATEGORY, TAXCAT) VALUES ('e2e-"
									+ i + "', 'E2E-" + i + "', '88000000000" + i + "', 'Article de prova " + i
									+ "', 25, 50, 'e2e-category', '000')");
					sql.executeUpdate(
							"INSERT INTO STOCKCURRENT (LOCATION, PRODUCT, UNITS) VALUES ('0', 'e2e-" + i + "', 10)");
				}
			}
		} finally {
			seed.close();
		}
		config.setProperty("backup.daily", "false");
		config.setProperty("machine.printer", "screen");
		config.setProperty("machine.display", "screen");
		config.setProperty("machine.ticketsbag", "standard");
		config.setProperty("catalog.import.directory", "");
		config.setProperty("adhoc.sql.directory", "");
		AppLocal.setLocale(Locale.forLanguageTag("ca-ES"));
		Formats.setCurrencyPattern("#,##0.00 ¤");
		robot = new Robot();
		robot.setAutoDelay(40);
		edt(() -> {
			RetailPOSTheme.registerDefaultsSource();
			UIManager.setLookAndFeel(new FlatLightLaf());
			RetailPOSTheme.applyFonts();
			app = new JRootApp();
			assertThat(app.initApp(config)).isTrue();
			frame = new JFrame("Retail POS — E2E aïllat");
			frame.setContentPane(app);
			frame.setSize(1280, 900);
			frame.setLocationRelativeTo(null);
			frame.setVisible(true);
			requestForeground();
			frame.toFront();
			frame.requestFocus();
			return null;
		});
	}
	private TicketInfo sellVisitItems(JPanelTicketSales sale, String scenario) throws Exception {
		int before = receiptCount(TicketInfo.RECEIPT_NORMAL);
		ensureCustomer(sale);
		for (int i = 1; i <= 4; i++)
			scan(sale, "88000000000" + i);
		assertThat(edt(sale::getActiveTicket).getTotal()).isEqualTo(200);
		captureVisit(scenario + " · Venda de quatre articles",
				"Quatre articles de 50 €, total 200 €, associats al client de prova.", frame);
		checkout(sale);
		JPaymentSelect payment = awaitWindow(JPaymentSelect.class);
		selectTab(payment, AppLocal.getIntString("tab.debt"));
		captureVisit(scenario + " · Venda a compte",
				"Es registra la venda de 200 € a compte; no s'introdueix efectiu a caixa.", payment);
		click(edt(() -> payment.getRootPane().getDefaultButton()));
		await(() -> receiptCount(TicketInfo.RECEIPT_NORMAL) == before + 1, "credit sale persisted");
		captureVisit(scenario + " · Rebut real de la venda",
				"Sortida de la impressora de l'aplicació: la venda de 200 € queda pendent al compte.", printer());
		return latest(TicketInfo.RECEIPT_NORMAL);
	}
	private CustomersPanel visitSheet(JPanelTicketSales sale) throws Exception {
		ensureCustomer(sale);
		openCustomerSheet(sale);
		return awaitAccountScreen();
	}
	private CustomersPanel awaitAccountScreen() throws Exception {
		await(() -> app.getAppUserView() instanceof JPrincipalApp principal
				&& principal.isCurrentTask(CustomersPanel.class.getName()), "customers screen");
		return edt(() -> app.getBean(CustomersPanel.class));
	}
	private void backToSale(CustomersPanel panel) throws Exception {
		click(awaitButton(panel, AppLocal.getIntString("customers.screen.backToSale")));
		await(() -> app.getAppUserView() instanceof JPrincipalApp principal
				&& principal.isCurrentTask(JPanelTicketSales.class.getName()), "return to sale");
	}
	private CustomerVisitPanel openVisit(CustomersPanel screen) throws Exception {
		CustomerAccountPanel account = edt(() -> find(screen, CustomerAccountPanel.class));
		click(awaitButton(account, AppLocal.getIntString("customer.visit.action")));
		CustomerVisitPanel dialog = edt(() -> find(screen, CustomerVisitPanel.class));
		assertThat(dialog).isNotNull();
		edt(() -> {
			javax.swing.JTable table = field(dialog, "table", javax.swing.JTable.class);
			for (int row = 0; row < table.getRowCount(); row++)
				assertThat(table.getValueAt(row, 3)).isEqualTo(false);
			return null;
		});
		return dialog;
	}
	private static <T> java.util.List<T> components(Component source, Class<T> type) {
		var result = new java.util.ArrayList<T>();
		if (type.isInstance(source))
			result.add(type.cast(source));
		if (source instanceof Container container)
			for (Component child : container.getComponents())
				result.addAll(components(child, type));
		return result;
	}

	private void selectVisitReturns(CustomerVisitPanel dialog, int count) throws Exception {
		edt(() -> {
			var choices = components(dialog, javax.swing.JToggleButton.class).stream()
					.filter(button -> AppLocal.getIntString("customer.visit.comesBack").equals(button.getText()))
					.toList();
			assertThat(choices.size()).isGreaterThanOrEqualTo(count);
			for (int row = 0; row < count; row++) {
				choices.get(row).doClick(0);
			}
			return null;
		});
	}
	private void confirmVisit(CustomerVisitPanel dialog, int refunds, int collections) throws Exception {
		click(field(dialog, "confirm", AbstractButton.class));
		authorize();
		await(() -> {
			try {
				return edt(dialog::getResult) != null;
			} catch (Exception exception) {
				throw new RuntimeException(exception);
			}
		}, "settlement saved after one approval");
		assertThat(receiptCount(TicketInfo.RECEIPT_REFUND)).isEqualTo(refunds);
		assertThat(receiptCount(TicketInfo.RECEIPT_PAYMENT)).isEqualTo(collections);
		assertThat(edt(dialog::getResult)).isNotNull();
	}
	private void assertVisitAmount(CustomerVisitPanel dialog, String fieldName, double expected) throws Exception {
		assertThat(edt(() -> field(dialog, fieldName, javax.swing.JLabel.class).getText()))
				.isEqualTo(("collect".equals(fieldName) ? AppLocal.getIntString("customer.visit.collect") + ": " : "")
						+ Formats.CURRENCY.formatValue(expected));
	}
	private void assertPending(int expected) throws Exception {
		assertThat(edt(() -> new CustomerVisit(app.getSession(), app.getBean(DataLogicSales.class)).load("e2e-customer")
				.items())).hasSize(expected);
	}
	private void assertClosingCash(JPanelCloseMoney closing, double expected) throws Exception {
		edt(() -> {
			javax.swing.JLabel heading = findLabel(closing, AppLocal.getIntString("closecash.cash"));
			assertThat(heading).isNotNull();
			assertThat(((javax.swing.JLabel) heading.getParent().getComponent(1)).getText())
					.isEqualTo(Formats.CURRENCY.formatValue(expected));
			return null;
		});
	}
	private static javax.swing.JLabel findLabel(Container parent, String text) {
		for (Component child : parent.getComponents()) {
			if (child instanceof javax.swing.JLabel label && text.equals(label.getText()))
				return label;
			if (child instanceof Container container) {
				javax.swing.JLabel found = findLabel(container, text);
				if (found != null)
					return found;
			}
		}
		return null;
	}
	private void assertReturnMovement(CustomersPanel sheet, int originalNumber) throws Exception {
		edt(() -> {
			javax.swing.JTable table = find(find(sheet, CustomerAccountPanel.class), javax.swing.JTable.class);
			String label = java.text.MessageFormat.format(AppLocal.getIntString("customer.account.returnof"),
					Integer.toString(originalNumber));
			boolean found = false;
			for (int row = 0; row < table.getRowCount(); row++)
				found |= label.equals(table.getValueAt(row, 1));
			assertThat(found).isTrue();
			return null;
		});
	}
	private Component previousPrinterReceipt() throws Exception {
		Component last = printer();
		return edt(() -> {
			Container container = last.getParent();
			return container.getComponent(container.getComponentCount() - 2);
		});
	}
	private void captureVisit(String title, String expected, Component component) throws Exception {
		assertThat(edt(UIManager::getLookAndFeel)).isInstanceOf(FlatLightLaf.class);
		capture(title, component);
		int last = steps.size() - 1;
		steps.set(last, steps.get(last).replace("</h2>",
				"</h2><p class='expectation'><strong>Resultat esperat:</strong> " + html(expected) + "</p>"));
	}
	private void writeVisitReport(String status) throws Exception {
		StringBuilder navigation = new StringBuilder();
		StringBuilder gallery = new StringBuilder();
		for (int i = 0; i < steps.size(); i++) {
			String number = String.format(Locale.ROOT, "%02d", i + 1);
			String file = number + ".png";
			String image = "data:image/png;base64,"
					+ java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(output.resolve(file)));
			navigation.append("<li><a href='#pas-").append(number).append("'>").append(number).append(" · ")
					.append(html(titles.get(i))).append("</a></li>");
			gallery.append(steps.get(i).replace("<section>", "<section id='pas-" + number + "'>")
					.replace("<a href='" + file + "'>", "<div class='capture'>").replace("</a>", "</div>")
					.replace("src='" + file + "'",
							"src='" + image + "' loading='lazy' alt='" + html(titles.get(i)) + "'"));
		}
		String verified = checks.stream().map(CreditReturnEndToEndTest::html).map(check -> "<li>" + check + "</li>")
				.collect(java.util.stream.Collectors.joining());
		Files.writeString(output.resolve("index.html"),
				"""
						<!doctype html>
						<html lang="ca"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
						<title>Liquidar visita · E2E en tema clar</title>
						<style>
						:root{color-scheme:light}*{box-sizing:border-box}html{scroll-behavior:smooth;scroll-padding-top:24px}
						body{margin:0;background:#f5f1ea;color:#241c14;font:16px/1.6 system-ui,sans-serif}
						main{max-width:1280px;margin:auto;padding:32px 24px}header,.summary,details,section{background:#fffdf9;border:1px solid #96896f;border-radius:16px;padding:24px;margin:0 0 24px}
						h1{font-size:clamp(28px,4vw,44px);line-height:1.2;margin:8px 0 16px}h2{font-size:22px;line-height:1.4;margin-top:0}
						.badge{display:inline-block;background:#1f6b5c;color:white;border-radius:8px;padding:4px 12px;font-weight:700}.fail{background:#8a2a22}
						.meta{color:#6b6154}a{color:#8f3216}li{margin:8px 0}.expectation{border-left:4px solid #b8481f;padding:8px 16px;background:#f5f1ea}
						.capture{text-align:center;overflow:auto}img{max-width:100%%;height:auto;border:1px solid #96896f;border-radius:8px}
						code{overflow-wrap:anywhere;font-size:13px}summary{cursor:pointer;font-weight:700}footer{text-align:center;padding:24px}
						@media print{body{background:white}details{display:none}section{break-inside:avoid}img{max-height:80vh;object-fit:contain}}
						</style></head><body><main><header><span class="badge %s">%s</span>
						<h1>Liquidar visita · tema clar</h1>
						<p>Prova E2E de l'aplicació real <strong>Retail POS / JRootApp</strong>, en català i amb el tema clar durant tot el recorregut.</p>
						<p class="meta">%s · %d captures numerades · sessió de venedor amb autorització de supervisor.</p>
						<p>Només s'han preparat dades mestres fictícies en una base Derby nova en memòria. Les vendes, devolucions i cobraments s'han creat des dels controls de l'aplicació. Les captures corresponen a components Swing realment mostrats i als rebuts reals del visor d'impressió. L'HTML incorpora les imatges i es pot revisar sense servidor.</p>
						</header><div class="summary"><h2>Resultats comprovats</h2><ul>%s</ul></div>
						<details><summary>Índex dels passos</summary><ol>%s</ol></details>%s
						<footer><p>Reproducció:</p><code>./gradlew visualE2eTest --tests 'com.openbravo.pos.forms.CreditReturnEndToEndTest.cashierSettlesVisitInLightThemeWithScreenshots'</code>
						<p>Comprovació automatitzada de controls, teclat Swing, persistència, estoc i caixa. Les captures es deixen per a revisió visual.</p></footer>
						</main></body></html>
						"""
						.formatted("PASS".equals(status) ? "" : "fail", status, java.time.OffsetDateTime.now(),
								steps.size(), verified, navigation, gallery));
	}
	private static String html(String value) {
		return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;").replace("\"",
				"&quot;");
	}
	private void selectCustomer(JPanelTicketSales sale) throws Exception {
		click(field(sale, "btnCustomer", AbstractButton.class));
		JCustomerFinder finder = awaitWindow(JCustomerFinder.class);
		type(edt(() -> find(finder, JTextField.class)), "E2E");
		await(() -> find(finder, JList.class).getModel().getSize() == 1, "customer search");
		capture("Selecció del client de prova", finder);
		click(awaitButton(finder, AppLocal.getIntString("button.selectcustomer")));
		await(() -> !finder.isVisible(), "customer selected");
	}

	private void ensureCustomer(JPanelTicketSales sale) throws Exception {
		if (edt(() -> sale.getActiveTicket().getCustomer()) == null)
			selectCustomer(sale);
	}

	private void openCustomerSheet(JPanelTicketSales sale) throws Exception {
		click(field(sale, "btnCustomer", AbstractButton.class));
		JDialog menu = awaitWindow(JDialog.class);
		click(awaitButton(menu, AppLocal.getIntString("customer.openaccount")));
	}

	private void collect(CustomersPanel screen, int amount, String title) throws Exception {
		int before = receiptCount(TicketInfo.RECEIPT_PAYMENT);
		CustomerVisitPanel visit = openVisit(screen);
		edt(() -> {
			field(visit, "partialChoice", javax.swing.JToggleButton.class).setSelected(true);
			field(visit, "partial", JTextField.class).setText(Integer.toString(amount));
			return null;
		});
		capture("Compte del client: saldo i liquidació integrada", visit);
		click(field(visit, "confirm", AbstractButton.class));
		authorize();
		await(() -> {
			try {
				return edt(visit::getResult) != null;
			} catch (Exception exception) {
				throw new RuntimeException(exception);
			}
		}, "customer collection confirmed");
		await(() -> receiptCount(TicketInfo.RECEIPT_PAYMENT) == before + 1, "customer collection persisted");
		capture("Rebut del cobrament amb el saldo pendent", printer());
		capture(title, screen);
	}

	private JPanelTicketEdits openReceipt(TicketInfo ticket) throws Exception {
		JPanelTicketEdits refunds = navigate(JPanelTicketEdits.class);
		JTicketsBagTicket bag = edt(() -> find(refunds, JTicketsBagTicket.class));
		edt(() -> {
			javax.swing.JTable recent = field(bag, "m_jRecentTickets", javax.swing.JTable.class);
			for (int row = 0; row < recent.getRowCount(); row++) {
				if (Integer.valueOf(ticket.getTicketId()).equals(recent.getValueAt(row, 0))) {
					recent.clearSelection();
					recent.setRowSelectionInterval(row, row);
					recent.scrollRectToVisible(recent.getCellRect(row, 0, true));
					return null;
				}
			}
			throw new AssertionError("Receipt missing from recent sales: " + ticket.getTicketId());
		});
		await(() -> {
			TicketInfo selected = fieldUnchecked(bag, "m_ticket", TicketInfo.class);
			return selected != null && selected.getId().equals(ticket.getId());
		}, "receipt found");
		return refunds;
	}

	private void startReturn(JPanelTicketEdits refunds, int count) throws Exception {
		click(awaitButton(refunds, AppLocal.getIntString("button.refund")));
		authorize();
		JRefundLines lines = edt(() -> find(refunds, JRefundLines.class));
		for (int i = 0; i < count; i++) {
			int row = i;
			edt(() -> {
				find(lines, JTicketLines.class).setSelectedIndex(row);
				return null;
			});
			click(awaitButton(lines, AppLocal.getIntString("button.refundone")));
		}
	}

	private void authorize() throws Exception {
		await(() -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog dialog && dialog.isShowing()
						&& AppLocal.getIntString("title.supervisorauthorization").equals(dialog.getTitle()))
					return true;
			return false;
		}, "supervisor authorization");
		JDialog dialog = edt(() -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog candidate && candidate.isShowing()
						&& AppLocal.getIntString("title.supervisorauthorization").equals(candidate.getTitle()))
					return candidate;
			throw new AssertionError("Authorization dialog disappeared");
		});
		capture("Autorització de supervisor requerida per l'operació", dialog);
		click(edt(() -> dialog.getRootPane().getDefaultButton()));
	}

	private void checkout(JPanelTicket ticket) throws Exception {
		JTextField code = field(ticket, "m_jKeyFactory", JTextField.class);
		type(code, "");
		press(KeyEvent.VK_EQUALS, '=');
	}

	private void scan(JPanelTicket ticket, String barcode) throws Exception {
		type(field(ticket, "m_jKeyFactory", JTextField.class), barcode);
		press(KeyEvent.VK_ENTER, '\n');
		robot.waitForIdle();
	}

	private void selectTab(JPaymentSelect dialog, String label) throws Exception {
		edt(() -> {
			JTabbedPane tabs = find(dialog, JTabbedPane.class);
			for (int i = 0; i < tabs.getTabCount(); i++)
				if (label.equals(tabs.getTitleAt(i))) {
					tabs.setSelectedIndex(i);
					return null;
				}
			throw new AssertionError("Missing tab: " + label);
		});
	}

	private <T extends JPanelView> T navigate(Class<T> type) throws Exception {
		edt(() -> {
			app.getAppUserView().showTask(type.getName(), type);
			return null;
		});
		return edt(() -> app.getBean(type));
	}

	private Component printer() throws Exception {
		return edt(() -> {
			Component device = app.getDeviceTicket().getDevicePrinter("1").getPrinterComponent();
			if (printerWindow == null) {
				printerWindow = new JFrame("Impressora de prova — sortida real");
				printerWindow.add(device);
				printerWindow.setSize(520, 800);
				printerWindow.setLocationRelativeTo(frame);
			}
			printerWindow.setVisible(true);
			printerWindow.validate();
			Container tickets = field(device, "m_jTicketContainer", Container.class);
			Component receipt = tickets.getComponent(tickets.getComponentCount() - 1);
			assertThat(receipt.getForeground()).isEqualTo(java.awt.Color.BLACK);
			return receipt;
		});
	}

	private void type(JTextField field, String value) throws Exception {
		edt(() -> {
			Window owner = SwingUtilities.getWindowAncestor(field);
			requestForeground();
			owner.setAlwaysOnTop(true);
			owner.toFront();
			field.requestFocus();
			field.selectAll();
			return null;
		});
		// macOS can keep a freshly shown Java process inactive despite a Swing
		// focus request. Activate the real field with a native pointer click first.
		java.awt.Point location = edt(() -> {
			java.awt.Point point = field.getLocationOnScreen();
			point.translate(Math.min(20, field.getWidth() / 2), field.getHeight() / 2);
			return point;
		});
		robot.mouseMove(location.x, location.y);
		robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
		robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);
		robot.waitForIdle();
		await(() -> {
			if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() == field)
				return true;
			field.requestFocus();
			return false;
		}, "text field focus");
		edt(() -> {
			field.selectAll();
			return null;
		});
		keyboardTarget = field;
		press(KeyEvent.VK_BACK_SPACE, '\b');
		for (char c : value.toCharArray()) {
			int key = KeyEvent.getExtendedKeyCodeForChar(c);
			press(key, c);
		}
		robot.waitForIdle();
		String typed = edt(field::getText);
		assertThat(typed).isEqualTo(value);
	}

	private void press(int code, char character) throws Exception {
		Component focused = edt(() -> keyboardTarget != null && keyboardTarget.isShowing()
				? keyboardTarget
				: KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner());
		assertThat(focused).isNotNull();
		SwingUtilities.invokeLater(() -> {
			long now = System.currentTimeMillis();
			KeyboardFocusManager manager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
			manager.redispatchEvent(focused, new KeyEvent(focused, KeyEvent.KEY_PRESSED, now, 0, code, character));
			manager.redispatchEvent(focused,
					new KeyEvent(focused, KeyEvent.KEY_TYPED, now, 0, KeyEvent.VK_UNDEFINED, character));
			manager.redispatchEvent(focused, new KeyEvent(focused, KeyEvent.KEY_RELEASED, now, 0, code, character));
		});
		robot.waitForIdle();
	}

	private void click(AbstractButton button) throws Exception {
		assertThat(button).isNotNull();
		edt(() -> {
			assertThat(button.isShowing()).isTrue();
			assertThat(button.isEnabled()).isTrue();
			return null;
		});
		SwingUtilities.invokeLater(button::doClick);
		robot.waitForIdle();
	}

	private void capture(String title, Component component) throws Exception {
		robot.waitForIdle();
		Thread.sleep(150);
		String file = String.format(Locale.ROOT, "%02d.png", steps.size() + 1);
		edt(() -> {
			if (component instanceof JPaymentSelect payment)
				CreditReturnUiTest.assertPaymentLayout(payment);
			Component target = component instanceof javax.swing.RootPaneContainer window
					? window.getRootPane()
					: component;
			assertThat(target.getWidth()).isPositive();
			assertThat(target.getHeight()).isPositive();
			BufferedImage image = new BufferedImage(target.getWidth(), target.getHeight(), BufferedImage.TYPE_INT_RGB);
			var graphics = image.createGraphics();
			target.printAll(graphics);
			graphics.dispose();
			ImageIO.write(image, "png", output.resolve(file).toFile());
			if (Boolean.getBoolean("pos.e2e.exportDocsImages")
					&& "credit-return-e2e".equals(output.getFileName().toString()) && DOC_IMAGES.containsKey(file)) {
				Path images = Path.of(System.getProperty("pos.projectDir", "."), "docs", "user", "assets",
						"credit-account");
				Files.createDirectories(images);
				ImageIO.write(image, "png", images.resolve(DOC_IMAGES.get(file)).toFile());
			}
			if (printerWindow != null && SwingUtilities.getWindowAncestor(target) == printerWindow) {
				printerWindow.setVisible(false);
				frame.toFront();
				frame.requestFocus();
			}
			return null;
		});
		steps.add("<section><h2>" + file.replace(".png", "") + " · " + title + "</h2><a href='" + file + "'><img src='"
				+ file + "'></a></section>");
		titles.add(title);
		System.out.println("E2E_CAPTURE " + file + " " + title);
	}

	private void writeReport(String status) throws Exception {
		Files.writeString(output.resolve("index.html"),
				"<!doctype html><html lang='ca'><meta charset='utf-8'><title>Devolució al compte — E2E</title><style>body{font:16px system-ui;margin:32px;background:#f5f1ea;color:#241c14}section{margin:40px 0}img{max-width:100%;border:1px solid #96896f}li{margin:10px 0}</style><h1>Devolució al compte — "
						+ status
						+ "</h1><p>Aplicació real JRootApp. Base Derby en memòria, dades fictícies. Accions dels controls i esdeveniments de teclat Swing sobre el component amb focus. Captures dels components Swing reals mostrats; no són maquetes.</p><ul><li>"
						+ String.join("</li><li>", checks) + "</li></ul>" + String.join("\n", steps) + "</html>");
	}

	private double number(String sql) throws Exception {
		return edt(() -> {
			try (var query = app.getSession().getConnection().createStatement(); var rows = query.executeQuery(sql)) {
				rows.next();
				return rows.getDouble(1);
			}
		});
	}

	private int receiptCount(int type) {
		try {
			return (int) number("SELECT COUNT(*) FROM TICKETS WHERE TICKETTYPE = " + type);
		} catch (Exception error) {
			throw new AssertionError(error);
		}
	}

	private double cash() throws Exception {
		return edt(() -> app.getBean(DataLogicSales.class).getCashTotal(app.getActiveCashIndex()));
	}

	private void checkDebt(double expected) throws Exception {
		assertThat(number("SELECT COALESCE(CURDEBT,0) FROM CUSTOMERS WHERE ID = 'e2e-customer'")).isEqualTo(expected);
	}

	private TicketInfo latest(int type) throws Exception {
		return edt(() -> {
			try (var sql = app.getSession().getConnection().createStatement();
					var rows = sql.executeQuery("SELECT MAX(TICKETID) FROM TICKETS WHERE TICKETTYPE = " + type)) {
				rows.next();
				return app.getBean(DataLogicSales.class).loadTicket(type, rows.getInt(1));
			}
		});
	}

	private AbstractButton awaitButton(Container parent, String text) throws Exception {
		await(() -> button(parent, text) != null, "button " + text);
		return edt(() -> button(parent, text));
	}

	private static AbstractButton button(Container parent, String text) {
		for (Component child : parent.getComponents()) {
			if (child instanceof AbstractButton button && child.isShowing()
					&& (text.equals(button.getText()) || text.equals(button.getToolTipText())
							|| button.getText() != null && button.getText().startsWith("<html>")
									&& button.getText().contains(text)))
				return button;
			if (child instanceof Container container) {
				AbstractButton found = button(container, text);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private <T extends Window> T awaitWindow(Class<T> type) throws Exception {
		AtomicWindow<T> found = new AtomicWindow<>();
		await(() -> {
			for (Window window : Window.getWindows())
				if (type.isInstance(window) && window.isShowing()) {
					found.value = type.cast(window);
					return true;
				}
			return false;
		}, "dialog " + type.getSimpleName());
		return found.value;
	}

	private static final class AtomicWindow<T> {
		T value;
	}

	private void await(BooleanSupplier condition, String reason) throws Exception {
		long until = System.nanoTime() + 15_000_000_000L;
		while (System.nanoTime() < until) {
			if (edt(condition::getAsBoolean))
				return;
			Thread.sleep(100);
		}
		throw new AssertionError("Timed out waiting for " + reason);
	}

	private static <T> T edt(Callable<T> action) throws Exception {
		if (SwingUtilities.isEventDispatchThread())
			return action.call();
		FutureTask<T> task = new FutureTask<>(action);
		SwingUtilities.invokeLater(task);
		return task.get(20, java.util.concurrent.TimeUnit.SECONDS);
	}

	private static void requestForeground() {
		if (java.awt.Desktop.isDesktopSupported()) {
			java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
			if (desktop.isSupported(java.awt.Desktop.Action.APP_REQUEST_FOREGROUND))
				desktop.requestForeground(true);
		}
	}

	private static <T> T field(Object target, String name, Class<T> type) throws Exception {
		for (Class<?> clazz = target.getClass(); clazz != null; clazz = clazz.getSuperclass()) {
			try {
				Field field = clazz.getDeclaredField(name);
				field.setAccessible(true);
				return type.cast(field.get(target));
			} catch (NoSuchFieldException ignored) {
			}
		}
		throw new NoSuchFieldException(name);
	}

	private static <T> T fieldUnchecked(Object target, String name, Class<T> type) {
		try {
			return field(target, name, type);
		} catch (Exception error) {
			throw new AssertionError(error);
		}
	}

	private static <T extends Component> T find(Container parent, Class<T> type) {
		for (Component child : parent.getComponents()) {
			if (type.isInstance(child))
				return type.cast(child);
			if (child instanceof Container container) {
				T found = find(container, type);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private static void assertTicketTables(Container parent) {
		if (parent instanceof JTicketLines lines && lines.isShowing()) {
			RefundTablesLayoutTest.assertReadable(find(lines, javax.swing.JTable.class));
		}
		for (Component child : parent.getComponents()) {
			if (child instanceof Container container)
				assertTicketTables(container);
		}
	}
}
