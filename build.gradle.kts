import org.apache.tools.ant.filters.ReplaceTokens
import java.time.Duration

plugins {
    java
    id("com.diffplug.spotless") version "8.12.0"
}

version = providers.gradleProperty("appVersion").orElse("3.8.0").get()
description = "Retail POS"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

repositories {
    mavenCentral()
}

spotless {
    java {
        // Eclipse formats layout. It does not sort imports (no importOrder /
        // removeUnusedImports) and does not reflow string literals the way
        // google-java-format does.
        eclipse()
    }
}

val gitRevision: Provider<String> =
    providers
        .exec {
            commandLine("git", "rev-list", "--count", "HEAD")
            isIgnoreExitValue = true
        }.standardOutput.asText
        .map { it.trim().ifEmpty { "0" } }

sourceSets {
    main {
        java.setSrcDirs(listOf("src-beans", "src-data", "src-pos"))
        resources {
            setSrcDirs(listOf("src-beans", "src-data", "src-pos", "resources"))
            exclude("**/*.java")
            exclude("**/Thumbs.db")
            exclude("**/filesystem.attributes")
        }
    }
    create("dataHelpers") {
        java.setSrcDirs(listOf("data"))
        compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
        runtimeClasspath += output + compileClasspath + sourceSets.main.get().runtimeClasspath
    }
    create("integrationTest") {
        java.setSrcDirs(listOf("src/integrationTest/java"))
		compileClasspath += sourceSets["dataHelpers"].output
        compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
        runtimeClasspath += output + compileClasspath + sourceSets.main.get().runtimeClasspath
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:-options")
}

dependencies {
    implementation("org.apache.derby:derby:10.17.1.0")
    implementation("org.flywaydb:flyway-core:9.22.3")
    implementation("org.flywaydb:flyway-mysql:9.22.3")
    listOf(
        "net.sourceforge.barbecue:barbecue:1.5-beta1",
        "commons-codec:commons-codec:1.23.0",
        "commons-collections:commons-collections:3.2.2",
        "commons-discovery:commons-discovery:0.5",
        "commons-lang:commons-lang:2.6",
        "commons-logging:commons-logging:1.4.0",
        "com.formdev:flatlaf:3.8",
        "oro:oro:2.0.8",
        "org.apache.velocity:velocity:1.7",
        "wsdl4j:wsdl4j:1.6.3",
        "axis:axis:1.4",
        "org.apache.axis:axis-jaxrpc:1.4",
        "org.apache.axis:axis-saaj:1.4",
        "net.sf.barcode4j:barcode4j-light:2.0",
    ).forEach { coord ->
        implementation(coord) {
            isTransitive = false
        }
    }
    implementation("com.formdev:flatlaf-extras:3.8")
    runtimeOnly("com.mysql:mysql-connector-j:8.4.0")
    runtimeOnly("org.postgresql:postgresql:42.7.15")
    "dataHelpersImplementation"("org.apache.derby:derby:10.17.1.0")
    "dataHelpersImplementation"("org.postgresql:postgresql:42.7.15")
    "dataHelpersImplementation"("com.mysql:mysql-connector-j:8.4.0")
    "integrationTestImplementation"("org.junit.jupiter:junit-jupiter:6.1.3")
    "integrationTestImplementation"("org.assertj:assertj-core:3.27.7")
    "integrationTestRuntimeOnly"("org.junit.platform:junit-platform-launcher:6.1.3")
}

val runtimeLibs by tasks.registering(Sync::class) {
    from(configurations.runtimeClasspath)
    into(layout.buildDirectory.dir("runtime-libs"))
}

val bundleReleaseNotes by tasks.registering {
    val notes = fileTree("docs") { include("release-notes-*-*.md") }
    val output = layout.buildDirectory.dir("generated/release-notes")
    inputs.files(notes)
    inputs.property("appVersion", version.toString())
    outputs.dir(output)
    doLast {
        val pattern = Regex("release-notes-(.+)-([a-z]{2}).md")
        val files = notes.files.sortedBy { it.name }
        val entries = files.map { file ->
            val match = pattern.matchEntire(file.name) ?: error("Invalid release notes filename: ${file.name}")
            Triple(match.groupValues[1], match.groupValues[2], file)
        }
        val english = entries.filter { it.second == "en" }.map { it.first }.toSet()
        check(version.toString() in english) { "Missing English release notes for ${version}" }
        entries.forEach { check(it.first in english) { "Missing English release notes for ${it.first}" } }
        project.delete(output)
        val directory = output.get().dir("release-notes").asFile
        directory.mkdirs()
        entries.forEach { it.third.copyTo(directory.resolve(it.third.name)) }
        directory.resolve("index.txt").writeText(entries.joinToString("\n") { "${it.first} ${it.second}" } + "\n")
    }
}

tasks.processResources {
    dependsOn(bundleReleaseNotes)
    from(layout.buildDirectory.dir("generated/release-notes"))
    val appVersion = version.toString()
    val revision = gitRevision
    inputs.property("appVersion", appVersion)
    inputs.property("gitRevision", revision)
    filesMatching("version.properties") {
        filter(ReplaceTokens::class, "tokens" to mapOf("APP_VERSION" to appVersion, "GIT_REVISION" to revision.get()))
    }
}

tasks.jar {
    archiveFileName.set("retail-pos.jar")
    destinationDirectory.set(layout.buildDirectory.dir("jar"))
    manifest {
        attributes(
            "Implementation-Vendor" to "Retail POS",
            "Implementation-Title" to "Retail POS",
            "Implementation-Version" to version,
            "Main-Class" to "com.openbravo.pos.forms.StartPOS",
        )
    }
}

val localesJar by tasks.registering(Jar::class) {
    archiveFileName.set("locales.jar")
    destinationDirectory.set(layout.buildDirectory.dir("jar"))
    from("locales")
}

val syncRunJars by tasks.registering(Copy::class) {
    doNotTrackState("Copies the runnable jars into the project directory for local launchers")
    dependsOn(tasks.jar, localesJar, runtimeLibs)
    from(layout.buildDirectory.dir("jar")) {
        include("retail-pos.jar", "locales.jar")
    }
    into(layout.projectDirectory)
}

tasks.jar {
    finalizedBy(syncRunJars)
}

tasks.assemble {
    dependsOn(localesJar, syncRunJars)
}

tasks.check {
    dependsOn(tasks.jar, localesJar, runtimeLibs, syncRunJars, "compileDataHelpersJava")
    dependsOn("checkMigrationChecksums")
}

tasks.register<Exec>("checkMigrationChecksums") {
    group = "verification"
    description = "Ensure applied Flyway migrations are immutable."
    commandLine("bash", "scripts/check-migration-checksums.sh")
}

tasks.named("compileDataHelpersJava") {
    mustRunAfter(syncRunJars)
}

tasks.named("compileTestJava") {
    dependsOn(syncRunJars)
}

tasks.named("processTestResources") {
    dependsOn(syncRunJars)
}

tasks.named("processIntegrationTestResources") {
    dependsOn(syncRunJars)
}

tasks.named("processDataHelpersResources") {
    dependsOn(syncRunJars)
}

tasks.named("compileIntegrationTestJava") {
    mustRunAfter(syncRunJars)
}

tasks.named("spotlessJava") {
    mustRunAfter(syncRunJars)
}

val integrationTestClasspath = sourceSets["integrationTest"].runtimeClasspath + files("locales")

fun registerTestLane(
	taskName: String,
	description: String,
	testPatterns: List<String>,
	needsExternalDatabase: Boolean = false,
) = tasks.register<Test>(taskName) {
	group = "verification"
	this.description = description
	maxHeapSize = "1g"
	testClassesDirs = sourceSets["integrationTest"].output.classesDirs
	classpath = integrationTestClasspath
	useJUnitPlatform()
	systemProperty("pos.test.lane", taskName)
	systemProperty("pos.projectDir", layout.projectDirectory.asFile.absolutePath)
	systemProperty("pos.test.outputDir", layout.buildDirectory.get().asFile.absolutePath)
	filter {
		testPatterns.forEach { includeTestsMatching(it) }
	}
	if (needsExternalDatabase) {
		timeout.set(Duration.ofMinutes(10))
		systemProperty("pos.mysql.url", "jdbc:mysql://127.0.0.1:13306/pos")
		systemProperty("pos.mysql.user", "root")
		systemProperty("pos.mysql.password", "pos")
		systemProperty("pos.postgres.url", "jdbc:postgresql://127.0.0.1:15432/pos")
		systemProperty("pos.postgres.user", "pos")
		systemProperty("pos.postgres.password", "pos")
	}
}

val fastTestPatterns = listOf(
	"com.openbravo.pos.panels.CloseCashViewTest",
	"com.openbravo.pos.sales.EmbeddedBarcodeTest",
	"com.openbravo.data.loader.DatabaseLoggingTest",
	"com.openbravo.data.loader.ImageUtilsTest",
	"com.openbravo.pos.admin.AdminEditorLayoutTest",
	"com.openbravo.pos.admin.ResourceOriginalTest",
	"com.openbravo.pos.admin.RolePermissionsTest",
	"com.openbravo.pos.config.TerminalConfigurationUiTest",
	"com.openbravo.pos.customers.CustomersPanelLayoutTest",
	"com.openbravo.pos.customers.CustomersPanelSelectionTest",
	"com.openbravo.pos.customers.CustomerWhatsAppTest.translatedIconButtonKeepsCompactSizeAndSpaceBindingAtSupportedScales",
	"com.openbravo.pos.customers.CustomerWhatsAppTest.normalizesOnlyPhoneNumbersWithoutAddingMessages",
	"com.openbravo.pos.customers.CustomerWhatsAppTest.prefilledMessagesBypassShortLinkRedirectAndPreserveUnicode",
	"com.openbravo.pos.customers.CustomerWhatsAppTest.clickUsesCurrentPhoneAndDisabledButtonDoesNothing",
	"com.openbravo.pos.customers.CustomerWhatsAppTest.customerDetailsFitTranslatedActionAndRefreshWhenPhoneChanges",
	"com.openbravo.pos.forms.AdministrationWelcomeCatalogueEntryTest",
	"com.openbravo.pos.forms.ReplenishmentSidebarIconTest",
	"com.openbravo.pos.forms.SidebarIconsTest",
	"com.openbravo.pos.forms.UiIconConsistencyTest",
	"com.openbravo.pos.forms.ButtonIconResourcesMigrationIT.derby",
	"com.openbravo.pos.forms.CatalogTsvParserTest",
	"com.openbravo.pos.forms.ConfigurationStoreTest",
	"com.openbravo.pos.forms.DemoModeTest",
	"com.openbravo.pos.forms.InitialScreenLayoutTest",
	"com.openbravo.pos.forms.LoggingTest",
	"com.openbravo.pos.forms.SellerSalesPermissionsTest",
	"com.openbravo.pos.forms.SupervisorAuthorizationTest",
	"com.openbravo.pos.forms.TypeSafeBeanLookupTest",
	"com.openbravo.pos.forms.UpdateCheckerTest",
	"com.openbravo.pos.forms.ReleaseNotesTest",
	"com.openbravo.pos.forms.WorkflowCatalogueTest",
	"com.openbravo.pos.inventory.CatalogVariantModelTest",
	"com.openbravo.pos.inventory.CategoryPickerTest",
	"com.openbravo.pos.inventory.ProductBatchDraftTest",
	"com.openbravo.pos.inventory.ProductPriceMathTest",
	"com.openbravo.pos.inventory.ReplenishmentFailureLoggingTest",
	"com.openbravo.pos.inventory.StockWelcomeLayoutTest",
	"com.openbravo.pos.panels.JProductFinderPriceTest",
	"com.openbravo.pos.panels.SalesCatalogLayoutTest",
	"com.openbravo.pos.payment.JPaymentExternalVoucherTest",
	"com.openbravo.pos.payment.PartialCardPaymentTest",
	"com.openbravo.pos.reports.LowStockTest",
	"com.openbravo.pos.reports.PaymentSalesTest",
	"com.openbravo.pos.reports.ReportsWelcomeLabelsTest",
	"com.openbravo.pos.reports.ReportsWelcomeLayoutTest",
	"com.openbravo.pos.reports.ReportsWelcomePeriodTest",
	"com.openbravo.pos.reports.SalesSummaryTest",
	"com.openbravo.pos.reports.SalesTrendChartTest",
	"com.openbravo.pos.reports.TaxSummaryTest",
	"com.openbravo.pos.reports.ProductSalesTest.keepsRefundsAsNegativeProductSales",
	"com.openbravo.pos.reports.ProductSalesTest.formatsProductUnitsForTheCatalanCaption",
	"com.openbravo.pos.reports.ProductSalesTest.formatsSharesAsPercentagesForTheCatalanLocale",
	"com.openbravo.pos.reports.ProductSalesTest.searchesReferencesNamesCategoryPathsAndBrandsWithoutChangingTotals",
	"com.openbravo.pos.reports.ProductSalesTest.categoryAndProductOrderUsesAmountAndLeavesManualLinesLast",
	"com.openbravo.pos.reports.ProductSalesTest.categoryHierarchyRollsUpSubcategoriesWithoutCountingProductsTwice",
	"com.openbravo.pos.reports.ProductSalesTest.presetSelectionLoadsOnceAndSharedSelectorKeepsManualButtonMode",
	"com.openbravo.pos.reports.ProductSalesTest.reportControlsAndAmountsFitMinimumWidthInAllLanguages",
	"com.openbravo.pos.reports.ProductSalesTest.groupShareUsesOneDecimalAndTheLanguagePercentSuffix",
	"com.openbravo.pos.reports.ProductSalesTest.stripsOnlyTheStoredReferenceSuffixInThisReport",
	"com.openbravo.pos.reports.ProductSalesTest.reportTableKeepsManualRowsAtEndWithTotalsAndSortIndicators",
	"com.openbravo.pos.sales.GiftReceiptSelectionTest",
	"com.openbravo.pos.sales.ScannerSpacePaymentTest",
	"com.openbravo.pos.sales.RefundTablesLayoutTest",
	"com.openbravo.pos.ticket.GiftVoucherProductTest",
	"com.openbravo.pos.ticket.LineDiscountTest",
	"com.openbravo.pos.ticket.LoyaltyStampsTest",
	"com.openbravo.pos.ticket.ProductFilterTest",
	"com.openbravo.pos.ticket.ReceiptBarcodeTest",
	"com.openbravo.pos.printer.escpos.BarcodeAlignmentTest",
	"com.openbravo.pos.ticket.TicketLineTaxTest",
	"com.openbravo.pos.util.XmlParserFactoryTest",
	"com.openbravo.pos.forms.AdHocSqlMigrationImporterIT.importsSignedMigrationOnceAndRecordsChecksum",
	"com.openbravo.pos.forms.AdHocSqlMigrationImporterIT.rollsBackWholeMigrationWhenAStatementFails",
	"com.openbravo.pos.forms.AdHocSqlMigrationImporterIT.rejectsUnsignedMigration",
	"com.openbravo.pos.forms.DatabaseMigratorIT.migratesEmptyDerby",
	"com.openbravo.pos.forms.DatabaseMigratorIT.addsExternalVoucherToCustomizedReceiptConditionsOnlyOnce",
	"com.openbravo.pos.forms.DatabaseMigratorIT.addsCustomerListPermissionToExistingCustomizedEmployeeRoleOnlyOnce",
	"com.openbravo.pos.forms.DatabaseMigratorIT.readsFallbackCatalogPriceOverlay",
	"com.openbravo.pos.forms.DatabaseMigratorIT.readsFallbackCatalogFamilyByFamilyKey",
	"com.openbravo.pos.forms.DatabaseMigratorIT.doesNotTreatBlankFallbackFamilyAsFamilyKey",
	"com.openbravo.pos.forms.DatabaseMigratorIT.adoptsDerbySchemaCreatedBeforeFlyway",
	"com.openbravo.pos.forms.DatabaseMigratorIT.ignoresObjectsLeftInOtherSchemas",
	"com.openbravo.pos.forms.TerminalConfigurationIT.failedCashCreationRollsBackAndClaimCanBeRetried",
	"com.openbravo.pos.forms.TerminalConfigurationIT.derby",
)

val derbyTestPatterns = listOf(
	"com.openbravo.pos.inventory.ReplenishmentCountsIT.derby",
	"com.openbravo.pos.forms.TicketSearchIT.derby",
	"com.openbravo.pos.sales.TicketSearchUiTest",
	"com.openbravo.pos.theme.ModalDialogEmphasisTest",
	"com.openbravo.pos.inventory.ReplenishmentQuantityFieldTest",
	"com.openbravo.pos.inventory.ReplenishmentQuantitiesIT.derby",
	"com.openbravo.pos.forms.CustomerSearchIT.derby",
	"com.openbravo.data.gui.CancelActionUiTest",
	"com.openbravo.pos.inventory.ReceiptNotificationIT.derby",
	"com.openbravo.pos.inventory.ReceiptNotificationsUiTest",
	"com.openbravo.pos.forms.ReplenishmentStatusViewportTest",
	"com.openbravo.pos.forms.ReplenishmentNotificationIT.derby",
	"com.openbravo.pos.forms.ReplenishmentNotificationUiTest",
	"com.openbravo.pos.sales.SaleCustomerActionsTest",
	"com.openbravo.pos.customers.CustomerFinderUiTest",
	"com.openbravo.pos.forms.CustomerOrderPickupIT",
	"com.openbravo.pos.forms.ReplenishmentDetailActionsTest",
	"com.openbravo.pos.customers.CustomerWhatsAppTest.browserFailureShowsSelectableLink",
	"com.openbravo.pos.inventory.ReplenishmentCustomerWhatsAppTest",
	"com.openbravo.pos.forms.CustomerVisitIT.derby",
	"com.openbravo.pos.forms.CustomerVisitUiTest",
	"com.openbravo.pos.forms.CustomerAccountNavigationTest",
	"com.openbravo.pos.forms.ReleaseNotesUiTest",
	"com.openbravo.data.user.PendingChangesDialogTest",
	"com.openbravo.pos.forms.CatalogModelHelpersIT",
	"com.openbravo.pos.sales.ScannerBarcodeIT",
	"com.openbravo.pos.forms.ProductSearchIT.derby",
	"com.openbravo.pos.inventory.CategoryOrderUiTest",
	"com.openbravo.pos.forms.CategoryOrderIT.derby",
	"com.openbravo.pos.forms.CategoryOrderIT.upgradesExistingCategoriesAndRepeatingMigrationPreservesTheirOrder",
	"com.openbravo.pos.forms.OnDemandCashIT.derby",
	"com.openbravo.pos.forms.OnDemandCashIT.closingAndMovementViewsHandleUnopenedAndMovementOnlySessions",
	"com.openbravo.pos.inventory.BrandEditingUiTest",
	"com.openbravo.pos.inventory.ProductDuplicationUiTest",
	"com.openbravo.pos.inventory.ProductStatisticsUiTest",
	"com.openbravo.pos.forms.ProductStatisticsIT.derby",
	"com.openbravo.pos.forms.BrandServiceTest.derby",
	"com.openbravo.pos.forms.BrandServiceTest.cleanupFailuresReportCommittedRenameWithoutRollingItBack",
	"com.openbravo.pos.forms.BrandServiceTest.bulkRepricingReadsRuleMembershipInsideSerializableTransaction",
	"com.openbravo.pos.forms.BrandServiceTest.renamePreservesModelsWhenEnteringAndLeavingSpecialBrandConventions",
	"db.migration.LoyaltyRedemptionFlagTest",
	"db.migration.ProductNameCleanupTest",
	"com.openbravo.pos.forms.CatalogFileImporterIT",
	"com.openbravo.pos.forms.CategoryNamesIT",
	"com.openbravo.pos.forms.AttributeManagementPersistenceTest",
	"com.openbravo.pos.forms.DataLogicSalesPaymentValidationTest",
	"com.openbravo.pos.forms.DataLogicSalesPersistenceIT",
	"com.openbravo.pos.forms.CreditReturnIT",
	"com.openbravo.pos.forms.CreditReturnUiTest",
	"com.openbravo.pos.forms.PartialCardPaymentUiTest",
	"com.openbravo.pos.forms.DatabaseBackupTest",
	"com.openbravo.pos.forms.ExchangePersistenceIT",
	"com.openbravo.pos.forms.ReplenishmentPanelLayoutTest",
	"com.openbravo.pos.forms.ReplenishmentModesLayoutTest",
	"com.openbravo.pos.forms.ReplenishmentPanelScaleTest",
	"com.openbravo.pos.forms.ReplenishmentSupplierFlowTest",
	"com.openbravo.pos.forms.ReplenishmentSupplierTest",
	"com.openbravo.pos.forms.ReplenishmentStatusTest",
	"com.openbravo.pos.forms.SharedTicketsIT",
	"com.openbravo.pos.inventory.PriceRuleServiceTest",
	"com.openbravo.pos.inventory.CategoryPickerDialogTest",
	"com.openbravo.pos.inventory.ProductBatchNavigatorUiTest",
	"com.openbravo.pos.inventory.ProductBatchUpdateTest",
	"com.openbravo.pos.inventory.ReplenishmentExportOrderTest",
	"com.openbravo.pos.inventory.StockReceivingLayoutTest",
	"com.openbravo.pos.inventory.StockSessionRepositoryTest",
	"com.openbravo.pos.inventory.StockWelcomeRepositoryTest",
	"com.openbravo.pos.reports.CashClosingTest",
	"com.openbravo.pos.reports.SharedDateRangeTest",
	"com.openbravo.pos.reports.CustomerDebtTest",
	"com.openbravo.pos.reports.ReportsWelcomeElapsedComparisonTest",
	"com.openbravo.pos.reports.ReportsWelcomeScreenshotsTest",
	"com.openbravo.pos.reports.SalesTrendRepositoryTest",
	"com.openbravo.pos.reports.WelcomeSalesRepositoryTest",
	"com.openbravo.pos.reports.ProductSalesTest.repositoryLoadsManualLineCountsPathsBrandsAndPeriodBoundaries",
)

val externalDatabaseTestPatterns = listOf(
	"com.openbravo.pos.inventory.ReplenishmentCountsIT.mysql",
	"com.openbravo.pos.inventory.ReplenishmentCountsIT.postgres",
	"com.openbravo.pos.forms.TicketSearchIT.mysql",
	"com.openbravo.pos.forms.TicketSearchIT.postgres",
	"com.openbravo.pos.inventory.ReplenishmentQuantitiesIT.mysql",
	"com.openbravo.pos.inventory.ReplenishmentQuantitiesIT.postgres",
	"com.openbravo.pos.forms.ButtonIconResourcesMigrationIT.mysql",
	"com.openbravo.pos.forms.ButtonIconResourcesMigrationIT.postgres",
	"com.openbravo.pos.forms.CustomerSearchIT.mysql",
	"com.openbravo.pos.forms.CustomerSearchIT.postgres",
	"com.openbravo.pos.inventory.ReceiptNotificationIT.mysql",
	"com.openbravo.pos.inventory.ReceiptNotificationIT.postgres",
	"com.openbravo.pos.forms.ReplenishmentNotificationIT.mysql",
	"com.openbravo.pos.forms.ReplenishmentNotificationIT.postgres",
	"com.openbravo.pos.forms.ProductStatisticsIT.mysql",
	"com.openbravo.pos.forms.ProductStatisticsIT.postgres",
	"com.openbravo.pos.forms.CustomerVisitIT.mysql",
	"com.openbravo.pos.forms.CustomerVisitIT.postgres",
	"com.openbravo.pos.forms.ProductSearchIT.mysql",
	"com.openbravo.pos.forms.ProductSearchIT.postgres",
	"com.openbravo.pos.forms.CategoryOrderIT.mysql",
	"com.openbravo.pos.forms.CategoryOrderIT.postgres",
	"com.openbravo.pos.forms.OnDemandCashIT.mysql",
	"com.openbravo.pos.forms.OnDemandCashIT.mysqlAffectedRows",
	"com.openbravo.pos.forms.OnDemandCashIT.postgres",
	"com.openbravo.pos.forms.BrandServiceTest.mysql",
	"com.openbravo.pos.forms.BrandServiceTest.postgres",
	"com.openbravo.pos.forms.AdHocSqlMigrationImporterIT.importsSignedMigrationOnConfiguredDatabaseServers",
	"com.openbravo.pos.forms.DatabaseMigratorIT.migratesEmptyMysql",
	"com.openbravo.pos.forms.DatabaseMigratorIT.migratesEmptyPostgres",
	"com.openbravo.pos.forms.DatabaseMigratorIT.repairsOldPostgresReplenishmentCheck",
	"com.openbravo.pos.forms.TerminalConfigurationIT.mysql",
	"com.openbravo.pos.forms.TerminalConfigurationIT.postgres",
)

val visualE2eTestPatterns = listOf("com.openbravo.pos.forms.CreditReturnEndToEndTest")
val allTestLanePatterns = fastTestPatterns + derbyTestPatterns + externalDatabaseTestPatterns + visualE2eTestPatterns

tasks.register("verifyTestLaneCoverage") {
	group = "verification"
	description = "Fail when an integration test method is missing from, or duplicated across, a test lane."
	doLast {
		val methodPattern = Regex(
			"""@Test[\s\S]*?(?:public\s+|protected\s+|private\s+)?(?:static\s+)?[\w<>\[\], ?]+\s+(\w+)\s*\(""",
		)
		val classPattern = Regex("""(?:public\s+)?class\s+(\w+)""")
		val packagePattern = Regex("""package\s+([\w.]+)\s*;""")
		val tests = project.fileTree("src/integrationTest/java")
			.matching { include("**/*.java") }
			.files
			.flatMap { file ->
				val source = file.readText()
				val packageName = packagePattern.find(source)?.groupValues?.get(1)
					?: error("Missing package declaration in $file")
				val className = classPattern.find(source)?.groupValues?.get(1)
					?: error("Missing test class declaration in $file")
				val qualifiedName = "$packageName.$className"
				methodPattern.findAll(source).map { "$qualifiedName.${it.groupValues[1]}" }.toList()
			}
		val uncovered = tests.filter { test -> allTestLanePatterns.count { pattern ->
			pattern == test || test.startsWith("$pattern.")
		} != 1 }
		if (uncovered.isNotEmpty()) {
			error("Every integration test must belong to exactly one test lane. Unassigned or duplicated: $uncovered")
		}
	}
}

registerTestLane("fastTest", "Run tests that do not require a database service.", fastTestPatterns)
registerTestLane("derbyTest", "Run tests backed by local, in-memory or temporary Derby.", derbyTestPatterns).configure {
	// Bound retained embedded databases and Swing state without increasing the heap.
	forkEvery = 1
}
registerTestLane("visualE2eTest", "Run the real Swing application on a desktop and capture every E2E step.", visualE2eTestPatterns).configure {
	systemProperty("pos.e2e.exportDocsImages", providers.gradleProperty("exportDocsImages").orElse("false").get())
}
registerTestLane(
	"externalDatabaseTest",
	"Run MySQL and PostgreSQL integration tests. Start Compose first: docker compose up -d --wait",
	externalDatabaseTestPatterns,
	true,
)

val integrationTest by tasks.registering(Test::class) {
    group = "verification"
    description = "Apply Flyway to Derby, MySQL, and PostgreSQL. Start Compose first: docker compose up -d --wait"
    // The full suite retains in-memory Derby databases across test classes.
    maxHeapSize = "1g"
    testClassesDirs = sourceSets["integrationTest"].output.classesDirs
	classpath = integrationTestClasspath
    useJUnitPlatform()
    systemProperty("pos.mysql.url", "jdbc:mysql://127.0.0.1:13306/pos")
    systemProperty("pos.mysql.user", "root")
    systemProperty("pos.mysql.password", "pos")
    systemProperty("pos.postgres.url", "jdbc:postgresql://127.0.0.1:15432/pos")
    systemProperty("pos.postgres.user", "pos")
    systemProperty("pos.postgres.password", "pos")
}

tasks.register("ciCheck") {
	group = "verification"
	description = "Run the normal checks and all independent test lanes."
	dependsOn(tasks.check, "verifyTestLaneCoverage", "fastTest", "derbyTest", "externalDatabaseTest")
}

fun dataHelper(
    taskName: String,
    main: String,
    description: String,
    defaultArgs: List<String> = emptyList(),
    requireArgs: Boolean = false,
    checkLock: Boolean = true,
) {
    tasks.register<JavaExec>(taskName) {
        group = "pos"
        this.description = description
        classpath = sourceSets["dataHelpers"].runtimeClasspath
        mainClass.set(main)
        workingDir = layout.projectDirectory.asFile
        systemProperty("pos.home", layout.projectDirectory.asFile.absolutePath)
        if (defaultArgs.isNotEmpty()) {
            args(defaultArgs)
        }
        doFirst {
            val taskArgs = args.orEmpty()
            if (requireArgs && taskArgs.isEmpty()) {
                throw GradleException("Pass arguments with --args. See: ./gradlew help --task $taskName")
            }
            val db = taskArgs.getOrNull(0)
            if (checkLock && db != null) {
                val lockFile = workingDir.resolve(db).resolve("db.lck")
                if (lockFile.exists()) {
                    throw GradleException("Quit the POS first (Derby lock at $lockFile).")
                }
            }
        }
    }
}

dataHelper(
    "previewDialogs",
    "com.openbravo.pos.theme.DialogEmphasisPreview",
    "Open the database-free dialog comparison. Optional --args='ca dark' (en/es/ca).",
    checkLock = false,
)

tasks.named<JavaExec>("previewDialogs") {
    classpath += files("locales")
}

dataHelper(
    "applyStoreResources",
    "ApplyStoreResources",
    "Upsert ticket/logo/button templates and add discount permissions to Administrator and Manager.",
    listOf("data/retail-pos-database"),
)
dataHelper(
    "importCatalog",
    "ImportCatalog",
    "Wipe products and stock, then load the TSV catalogue. Destructive. Quit the POS first.",
    listOf("data/retail-pos-database", "data/import-categories.tsv", "data/import-products.tsv"),
)
dataHelper(
    "insertCatalogRows",
    "InsertCatalogRows",
    "Insert or update PRODUCTS from a batch TSV. Pass: --args='JDBC_URL USER PASSWORD categories.tsv batch.tsv'",
    requireArgs = true,
    checkLock = false,
)
dataHelper(
    "loadFallbackCatalog",
    "LoadFallbackCatalog",
    "Replace the shared fallback catalogue from categories, products, and prices TSVs.",
    requireArgs = true,
    checkLock = false,
)
dataHelper(
    "keepCatalog",
    "KeepCatalog",
    "Drop products whose REFERENCE is not in a keep CSV. Pass: --args='data/retail-pos-database path/to/keep.csv'",
    requireArgs = true,
)
dataHelper(
    "updateResource",
    "UpdateResource",
    "Replace one RESOURCES row. Pass: --args='data/retail-pos-database NAME file'",
    requireArgs = true,
)
dataHelper(
    "dumpResource",
    "DumpResource",
    "Write named RESOURCES to a directory. Pass: --args='data/retail-pos-database outdir NAME...'",
    requireArgs = true,
)
dataHelper(
    "dumpAllResources",
    "DumpAllResources",
    "Dump all RESOURCES. Pass: --args='org.apache.derby.jdbc.EmbeddedDriver jdbc:derby:data/retail-pos-database outdir'",
    requireArgs = true,
    checkLock = false,
)
dataHelper(
    "showResource",
    "ShowResource",
    "Print named RESOURCES. Pass: --args='data/retail-pos-database NAME...'",
    requireArgs = true,
)
