package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ReleaseNotesTest {
	@Test
	void prefersBundledTranslationAndFallsBackPerVersion() throws Exception {
		var resources = java.util.Map.of("index.txt", "3.1.0 en\n3.0.0 en\n3.0.0 ca\n3.0.0 es\n",
				"release-notes-3.1.0-en.md", "# New version\n\nEnglish lead.", "release-notes-3.0.0-en.md",
				"# Previous version\n\nEnglish lead.", "release-notes-3.0.0-ca.md",
				"# Versió anterior\n\nNovetats en català.", "release-notes-3.0.0-es.md",
				"# Versión anterior\n\nNovedades en español.");
		ReleaseNotes notes = new ReleaseNotes(resources::get);
		assertThat(notes.note("3.0.0", Locale.forLanguageTag("ca-ES")).markdown()).contains("Novetats en català");
		assertThat(notes.note("3.0.0", Locale.forLanguageTag("es-ES")).markdown()).contains("Novedades en español");
		assertThat(notes.note("3.0.0", Locale.FRENCH).markdown()).contains("English lead");
		assertThat(notes.note("3.1.0", Locale.forLanguageTag("ca-ES")).markdown()).contains("English lead");
	}

	@Test
	void bundlesHistoryWithLocalLanguageAndEnglishFallback() throws Exception {
		ReleaseNotes notes = new ReleaseNotes();
		assertThat(notes.versions()).containsExactly("3.8.0", "3.7.0", "3.6.2", "3.6.1", "3.6.0", "3.5.0", "3.4.0",
				"3.3.0", "3.2.0", "3.1.0", "3.0.0");
		ReleaseNotes.Note english = notes.note("3.1.0", Locale.ENGLISH);
		assertThat(english.markdown()).contains("Back up the shop database before upgrading.");
		assertThat(english.summary())
				.contains("Clearer cash control.", "## Keep brands consistent with less effort",
						"Correcting a brand no longer means repeating the same change product by product.")
				.doesNotContain("Managers can rename it", "Portable packages");
		for (String language : new String[]{"ca", "es", "en"}) {
			Locale locale = Locale.forLanguageTag(language);
			ReleaseNotes.Note latestMinor = notes.note("3.8.0", locale);
			assertThat(latestMinor.language()).isEqualTo(language);
			String latestMinorLead = switch (language) {
				case "ca" ->
					"Gestiona quantitats de comandes, liquida un tiquet concret del compte i combina pagaments amb targeta.";
				case "es" ->
					"Gestiona cantidades de pedidos, liquida un ticket concreto de la cuenta y combina pagos con tarjeta.";
				default -> "Track order quantities, settle a selected account ticket and split card payments.";
			};
			assertThat(latestMinor.markdown()).contains(latestMinorLead, "3.7.0", "V68", "V69", "V70", "Button.Print",
					"Button.OpenDrawer");
			assertThat(latestMinor.summary()).contains(latestMinorLead);
			ReleaseNotes.Note minor = notes.note("3.7.0", locale);
			assertThat(minor.language()).isEqualTo(language);
			String minorLead = switch (language) {
				case "ca" ->
					"Comptabilitza els productes rebuts i deixa els codis desconeguts pendents al mateix albarà.";
				case "es" ->
					"Contabiliza los productos recibidos y deja los códigos desconocidos pendientes en el mismo albarán.";
				default -> "Post received products now and leave unknown codes pending on the same receipt.";
			};
			assertThat(minor.markdown()).contains(minorLead, "3.6.2");
			assertThat(minor.summary()).contains(minorLead);
			ReleaseNotes.Note currentPatch = notes.note("3.6.2", locale);
			assertThat(currentPatch.language()).isEqualTo(language);
			String currentPatchLead = switch (language) {
				case "ca" -> "Retorna els articles al preu original i conserva els emojis dels missatges de WhatsApp.";
				case "es" ->
					"Devuelve los artículos a su precio original y conserva los emojis de los mensajes de WhatsApp.";
				default -> "Return merchandise at its original price and preserve emojis in WhatsApp messages.";
			};
			assertThat(currentPatch.markdown()).contains(currentPatchLead, "3.6.1", "Unicode");
			assertThat(currentPatch.summary()).contains(currentPatchLead);
			ReleaseNotes.Note patch = notes.note("3.6.1", locale);
			assertThat(patch.language()).isEqualTo(language);
			String patchLead = switch (language) {
				case "ca" -> "Obre Reposició sense bloquejos i mantén visible el filtre seleccionat.";
				case "es" -> "Abre Reposición sin bloqueos y mantén visible el filtro seleccionado.";
				default -> "Open Replenishment without freezes and keep the selected filter visible.";
			};
			assertThat(patch.markdown()).contains(patchLead, "3.5.0", "3.6.0", "V66", "V67", "StackOverflowError");
			assertThat(patch.summary()).contains(patchLead);
			ReleaseNotes.Note release = notes.note("3.6.0", locale);
			assertThat(release.language()).isEqualTo(language);
			String releaseLead = switch (language) {
				case "ca" ->
					"Gestiona els comptes de clients, la recollida de comandes i els avisos d’arribada en un mateix flux.";
				case "es" ->
					"Gestiona las cuentas de clientes, la recogida de pedidos y los avisos de llegada en un mismo flujo.";
				default -> "Manage customer accounts, order pickup and arrival notifications from one workflow.";
			};
			assertThat(release.markdown()).contains(releaseLead, "3.5.0", "V66", "V67");
			assertThat(release.summary()).contains(releaseLead);
			ReleaseNotes.Note latest = notes.note("3.5.0", locale);
			assertThat(latest.language()).isEqualTo(language);
			String latestLead = switch (language) {
				case "ca" -> "Contacta amb els clients per WhatsApp i duplica productes més fàcilment.";
				case "es" -> "Contacta con los clientes por WhatsApp y duplica productos más fácilmente.";
				default -> "Contact customers on WhatsApp and duplicate products more easily.";
			};
			assertThat(latest.markdown()).contains(latestLead, "3.4.0");
			assertThat(latest.summary()).contains(latestLead);
			ReleaseNotes.Note current = notes.note("3.4.0", locale);
			assertThat(current.language()).isEqualTo(language);
			String lead = switch (language) {
				case "ca" -> "Obre la llista de clients directament des de la pantalla de venda.";
				case "es" -> "Abre la lista de clientes directamente desde la pantalla de venta.";
				default -> "Open the customer list directly from the sales screen.";
			};
			assertThat(current.markdown()).contains(lead, "V65");
			assertThat(current.summary()).contains(lead);
			for (String version : notes.versions()) {
				ReleaseNotes.Note note = notes.note(version, locale);
				String expectedLanguage = bundledLanguage(version, locale);
				assertThat(note.language()).isEqualTo(expectedLanguage);
				try (var input = ReleaseNotesTest.class.getResourceAsStream(
						"/release-notes/release-notes-" + version + "-" + expectedLanguage + ".md")) {
					assertThat(input).isNotNull();
					assertThat(note.markdown())
							.isEqualTo(new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
				}
			}
		}
	}

	static String bundledLanguage(String version, Locale locale) {
		return ReleaseNotesTest.class
				.getResource("/release-notes/release-notes-" + version + "-" + locale.getLanguage() + ".md") == null
						? "en"
						: locale.getLanguage();
	}

	@Test
	void gatesFirstRunUpgradeRepeatAndDowngradeNumerically() {
		assertThat(ReleaseNotes.shouldShow("3.1.0", null)).isTrue();
		assertThat(ReleaseNotes.shouldShow("3.1.0", "")).isTrue();
		assertThat(ReleaseNotes.shouldShow("3.1.0", "invalid")).isTrue();
		assertThat(ReleaseNotes.shouldShow("3.1.0", "3.0.0")).isTrue();
		assertThat(ReleaseNotes.shouldShow("3.10.0", "3.9.0")).isTrue();
		assertThat(ReleaseNotes.shouldShow("3.1.0", "3.1.0")).isFalse();
		assertThat(ReleaseNotes.shouldShow("3.0.0", "3.1.0")).isFalse();
		assertThat(ReleaseNotes.shouldShow("3.1.0", "3.1.0+build2")).isFalse();
	}

	@Test
	void terminalBootstrapPersistsSeenVersionWithoutSharingIt() throws Exception {
		AppConfig first = new AppConfig();
		first.load(null);
		first.ensureTerminalId();
		first.setProperty(ReleaseNotes.LAST_SEEN_KEY, "3.1.0");
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		first.store(output);
		AppConfig restarted = new AppConfig();
		restarted.load(new ByteArrayInputStream(output.toByteArray()));
		assertThat(restarted.getProperty(ReleaseNotes.LAST_SEEN_KEY)).isEqualTo("3.1.0");
		assertThat(ReleaseNotes.shouldShow("3.1.0", restarted.getProperty(ReleaseNotes.LAST_SEEN_KEY))).isFalse();
		AppConfig second = new AppConfig();
		second.load(null);
		second.ensureTerminalId();
		assertThat(second.getHost()).isNotEqualTo(first.getHost());
		assertThat(ReleaseNotes.shouldShow("3.1.0", second.getProperty(ReleaseNotes.LAST_SEEN_KEY))).isTrue();
	}

	@Test
	void fullNotesRenderTablesListsAndWarningsWithoutLoadingExternalContent() throws Exception {
		String html = ReleaseNotes.html(new ReleaseNotes().note("3.0.0", Locale.ENGLISH).markdown());
		assertThat(html).contains("<table", "<li>", "Keep a backup before the transition", "development guide")
				.doesNotContain("href=", "src=");
		assertThat(ReleaseNotes.html("<img src='https://invalid/image'>\n\n**Warning:** A & B"))
				.contains("&lt;img", "<b>Warning:</b>", "A &amp; B").doesNotContain("<img");
	}

	@Test
	void historyNeedsNoRolePermissionInEitherWorkspace() {
		for (String role : new String[]{AppUser.ROLE_SELLER, AppUser.ROLE_MANAGER, AppUser.ROLE_ADMINISTRATOR,
				"custom"}) {
			AppUser user = new AppUser("test", "test", null, null, role, null);
			for (boolean administration : new boolean[]{true, false}) {
				user.setAdministrationMode(administration);
				assertThat(user.hasPermission(JPanelReleaseNotes.class.getName())).isTrue();
			}
		}
	}
}
