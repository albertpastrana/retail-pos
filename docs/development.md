# Development guide

Build, test and maintain Retail POS from source. For installation, configuration, catalogue tools and receipt resources, see [Installation and maintenance](operations/installation-and-maintenance.md). For everyday shop workflows, start with the [operator guide](user/en/index.md).

Unless stated otherwise, run commands from the repository root.

## Requirements

- JDK 21 to build and launch the source checkout. Gradle can download the required JDK (`gradle/gradle-daemon-jvm.properties`). SDKMAN users can use the Temurin 21 version pinned in `.sdkmanrc` with `sdk env`, or enable `sdkman_auto_env=true`.
- The [Gradle Wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html), `./gradlew`; no local Gradle installation is needed. On Windows, use `gradlew.bat`.
- Access to Maven Central when dependencies are not already cached.
- Docker Compose for MySQL/PostgreSQL integration checks. Fast and local Derby tests do not require external database services.

Portable release packages include their own Java runtime. These requirements apply to development from source.

## Build and run

```sh
./gradlew jar
./start.sh
```

The build produces `retail-pos.jar` and `locales.jar` next to the launchers and resolves the runtime libraries through Gradle. The `locales/` directory is also on the classpath, so a source checkout can resolve translations even when only the application jar is present.

On Windows, launch with `start.bat`. Open configuration with `./configure.sh` or `configure.bat`.

Before launching a source checkout, copy the [tracked development template](../dev.properties.example) to `dev.properties` and set `RETAIL_POS_CONFIG`. The template uses a separate embedded Derby database under `build/devdb` and on-screen devices:

```sh
cp dev.properties.example dev.properties
RETAIL_POS_CONFIG="$PWD/dev.properties" ./start.sh
```

Keep machine-specific paths and credentials out of version control. The [configuration reference](operations/installation-and-maintenance.md#configuration) explains database setup, terminal settings and first-launch migrations.

### Bundled release notes

Add `docs/release-notes-<version>-en.md` before building a new application version.
`processResources` bundles all `release-notes-<version>-<language>.md` files and
generates the offline history index; it fails if the running version or any
bundled version lacks English notes. Optional `ca` and `es` files are selected by
the application locale, falling back to English separately for each version.

The in-app renderer supports headings, paragraphs, emphasis, lists, tables and
link labels. Raw HTML is escaped and links are displayed as text, so reading
notes never requires a network connection. Keep the lead paragraph short and
put the most useful sentence first under each second-level heading: these form
the post-login summary.

The local bootstrap property `whatsnew.lastSeenVersion` records the last version
shown on that terminal. It is independent of database settings and update checks.

## Checks and test lanes

| Task | Purpose |
| --- | --- |
| `./gradlew jar` | Build runnable application and locale jars. |
| `./gradlew check` | Run normal build checks, including Java formatting, data-helper compilation and migration checksums. This is not the complete three-lane test suite. |
| `./gradlew spotlessApply` | Format Java source sets with the shared Eclipse formatter. |
| `./gradlew spotlessCheck` | Check Java formatting without changing files. |
| `./gradlew fastTest` | Run service, model, formatting and layout checks without external database services. |
| `./gradlew derbyTest` | Run tests backed by local, in-memory or temporary Derby. |
| `./gradlew visualE2eTest` | Opt-in real Swing credit-return flow with step-by-step screenshots on a desktop. It is not part of `ciCheck`. |
| `./gradlew externalDatabaseTest` | Run the selected MySQL/PostgreSQL integration checks; start Compose first. |
| `./gradlew verifyTestLaneCoverage` | Check that every inventoried test method belongs to exactly one lane. This checks test assignment, not code coverage. |
| `./gradlew ciCheck` | Run normal checks, the lane-assignment guard and all three test lanes. |

Tests use JUnit Jupiter and AssertJ. They live under `src/integrationTest/java`, including fast tests; the source-directory name does not determine the lane. Membership is explicit in `build.gradle.kts`. See [Test lanes](testing/test-lanes.md) for the lane model; the build definitions are authoritative for current membership and counts.

After Java changes, run `./gradlew spotlessApply` and then the narrowest relevant checks. To run a particular test class through the existing integration-test task, for example:

```sh
./gradlew integrationTest --tests com.openbravo.pos.ticket.LoyaltyStampsTest
```

That example uses a self-contained test; selecting a test that requires MySQL or PostgreSQL still requires the corresponding services.

### Full database verification

Use the disposable Compose databases to run the same full check task used by release CI:

```sh
docker compose up -d --wait
./gradlew ciCheck
docker compose down -v
```

Compose exposes PostgreSQL at `127.0.0.1:15432` with user/password/database `pos`, and MySQL at `127.0.0.1:13306` with user `root`, password `pos` and database `pos`. These are development containers. `docker compose down -v` removes their data volumes; stop and remove them after verification, including after a failed check.

Some Swing tests need a display. On headless Linux, run the Derby lane or full suite under a virtual display, as CI does:

```sh
xvfb-run -a ./gradlew derbyTest
xvfb-run -a ./gradlew ciCheck
```

The full-suite command still needs the Compose services running. Automated layout and persistence checks do not replace manual scanner, printer, keyboard/focus, resize and translated-label checks for the affected screens.

## Continuous integration

[The application workflow](../.github/workflows/build.yml) runs on pushes and pull requests. It checks formatting separately, runs the fast lane first, then starts the Derby, external-database and normal-check jobs. Derby Swing tests run under Xvfb; the external lane creates and removes disposable MySQL/PostgreSQL services.

Each test lane uploads JUnit XML and Gradle HTML reports, including on failure. Reports are available locally under `build/test-results/<task>` and `build/reports/tests/<task>`. External-database failures also retain database logs in the job output. Fixture and generated-output paths are supplied by Gradle rather than relying on the caller's working directory.

Dependency-update proposals are configured for Gradle, GitHub Actions and Docker Compose in [Dependabot](../.github/dependabot.yml). They still require review and passing checks.

### CodeRabbit reviews (manual only)

[`.coderabbit.yaml`](../.coderabbit.yaml) disables automatic reviews on PR
creation and subsequent pushes, including after a manually requested review.
Labels and description keywords do not opt PRs in. Chat requires an explicit
mention; automatic Verify runs and issue planning are disabled too.

When the changes are ready, post a PR comment:

- `@coderabbitai review` — review changes since the previous review (also works
  for the first review).
- `@coderabbitai full review` — review the entire PR again from scratch.

Prefer incremental reviews to keep cost and repeated feedback down. Request a
full review after major rework when a fresh pass is useful. Neither command
enables automatic reviews for later commits.

Reviews use English, balanced feedback and repository guidelines, with focused
Java/Swing and database-migration checks. Summaries stay in the bot's collapsed
walkthrough instead of modifying the PR description. Static-analysis defaults
remain enabled; no extra path exclusions hide runtime resources or lockfiles.

Merge the configuration into the default branch to establish the repository
policy; the CodeRabbit app must already be installed with repository access.
This is trigger control, not a per-user allowlist: other users permitted by
CodeRabbit can still request reviews. Existing reviews already running are not
cancelled by this file; use `@coderabbitai pause` on existing PRs as needed.
GitHub CI and branch-protection requirements are unchanged.

The manual-only setup follows CodeRabbit's
[budget guidance](https://docs.coderabbit.ai/management/guides/use-coderabbit-budget-efficiently)
and [automatic review controls](https://docs.coderabbit.ai/pr-reviews/when-reviews-run).

## Database migrations

Versioned migrations live in `src-pos/db/migration/`. Flyway runs them at startup. `V1__baseline.sql` is shared by Derby, MySQL and PostgreSQL; the migrator supplies database-specific types, boolean literals and ticket-number definitions through the existing dialect handling and placeholders. Versioned Java migrations handle resources and other changes that need application code.

- Never edit a migration that has been committed or released. Add the next versioned migration.
- Keep schema and data changes in the migration; do not rely on a local TSV import or a manually prepared database.
- Keep changes safe for Derby, MySQL and PostgreSQL, using the existing database branches or placeholders where required.
- Add every new versioned migration to `migration-checksums.sha256`. `checkMigrationChecksums` verifies both file contents and manifest completeness.
- Cover a fresh database, any required existing-database upgrade path, and running migrations a second time. Assert usable schema and representative data rather than a fixed number of Flyway history rows.
- Finish migration work with the full Compose/`ciCheck`/cleanup sequence above.

The checksum guard catches changes relative to the manifest; preserving released migrations is also a review responsibility. Migration tests include new databases across the three engines and representative upgrade cases, such as adopting an older pre-Flyway Derby schema. They are not a guarantee for every historical shop customisation. See [first launch and upgrades](operations/installation-and-maintenance.md#first-launch-and-upgrades) before working with an existing installation.

## Source layout

| Path | Contents |
| --- | --- |
| `src-pos/` | Desktop application, sales, catalogue, stock, reports and configuration. |
| `src-data/` | Persistence, database sessions and shared data-access components. |
| `src-beans/` | Shared Swing and formatting components. |
| `src/integrationTest/java/` | Fast, Derby and external-database tests. |
| `src-pos/db/migration/` | Versioned schema, data and resource migrations. |
| `locales/` | UI translations. |
| `data/` | Catalogue/resource helper tools and local data; shop datasets are not bundled product data. |
| `design-system/` | Shared visual design reference and assets. |
| `website/` | Documentation website and PDF generation. |
| `.github/workflows/` | Application CI, portable releases and website publication. |

Core application flows use typed component lookup and code-owned navigation and sales actions. Customisable receipt templates and role permissions remain database-backed runtime resources. Consult the [receipt-resource reference](operations/installation-and-maintenance.md#receipt-customisation) before assuming a source template is the one a deployed till uses.

## Website and operator documentation

The production site is [retail-pos-docs.netlify.app](https://retail-pos-docs.netlify.app/), the hostname opened by the application's Help action. It uses Astro and Starlight. Its guides come from [English](user/en/index.md) and [Catalan](user/ca/index.md) Markdown sources. Navigation is generated from their index files; there is no separate website copy of the guides to edit.

Guide screenshots live in `docs/user/assets/`. Link them relatively from the
source Markdown so GitHub can display them. The preparation script copies them
to the site's `docs-assets/` directory and applies the configured site base;
the PDF builder embeds the same PNGs so downloaded guides do not depend on image
URLs or a running website. The credit-account screenshots were captured from the
verified development application using fictitious data; their guide explicitly
identifies features that are not yet in the published 3.2.0 application.

To regenerate these fictitious-data screenshots on a desktop, run
`./gradlew visualE2eTest -PexportDocsImages=true` from the repository root. Normal
runs write only the gallery under `build/reports/credit-return-e2e/`; the explicit
export flag also refreshes `docs/user/assets/credit-account/`. Review exported
images before including them in a documentation change.

Run the following from `website/`, with Node.js 22 or later:

```sh
npm ci
npm run dev
```

For a production build, install Playwright's Chromium once:

```sh
npx playwright install chromium
npm run build
```

On Linux, use `npx playwright install --with-deps chromium` instead. The build produces the site, Pagefind search index and English/Catalan complete-guide PDFs, then checks links, search and representative browser flows. Output is in `website/dist/`, with PDFs at `downloads/documentation-en.pdf` and `downloads/documentation-ca.pdf`. `npm run build:pdf` regenerates the PDFs after a site build. Each guide page also supports browser printing.

After deploying a draft, the same browser checks can verify its actual public
pages, screenshot loading, search and download links. For a root-based Netlify
preview, run from `website/`:

```sh
SITE_BASE=/ CHECK_ORIGIN=https://DEPLOY-ID--retail-pos-docs.netlify.app npm run check:browser
```

### Publish the production site

Publish Netlify production updates sequentially, with only one publisher at a time. After the source change has passed review and merged, start from a clean checkout of the latest `origin/main` and build from `website/` immediately before publication, using the correct origin and root base path:

```sh
SITE_URL=https://retail-pos-docs.netlify.app SITE_BASE=/ npm run build
```

Before deploying, fetch the remote refs and confirm that the checkout still matches `origin/main` and no other production publication has occurred since the build began. If main or the published deployment has advanced, discard the older output and rebuild from the latest merged main. Never replace a newer publication with an older build. Deploy the verified output using an authenticated Netlify CLI and record its source commit in the message:

```sh
netlify deploy --site 93147a57-f525-4129-9944-bf7aa6a5dbab --prod --dir dist --no-build --message "Production docs from $(git rev-parse HEAD)"
```

The CLI must be installed and authenticated; do not put its access token in source files or command examples. Verify the public homepage, release notes, English/Catalan guides, PDFs, search and canonical URLs after publication. The previous deployment can be restored from the same site's deployment history if required.

The current Netlify project is published separately, not automatically from the GitHub Pages job. [The website workflow](../.github/workflows/website.yml) validates relevant pull requests and also publishes a secondary GitHub Pages deployment from `main`. That secondary URL inherits the account's personal-domain redirect and is not the production documentation address. A green Pages deployment alone does not establish that Netlify was updated.

For that secondary GitHub Pages build, the existing defaults are `SITE_URL=https://albertpastrana.github.io` and `SITE_BASE=/retail-pos`, with guides under `/retail-pos/docs/`. Always supply the explicit Netlify values above when preparing production output.

## Packaging and releases

Pushing a tag such as `v3.0.0-RC3` starts [the release workflow](../.github/workflows/release.yml). Before packaging, it starts clean MySQL/PostgreSQL services and runs `ciCheck` under Xvfb. Packaging depends on that integration job; publication depends on the platform packages succeeding.

The workflow builds portable x86_64 packages for Linux, Windows and macOS, plus an arm64 package for Apple Silicon macOS. It also builds native macOS DMGs for both Mac architectures. Every package includes Java 21. The packages and SHA256 checksums are published to the GitHub Release.

### Native macOS application

On a Mac with JDK 21 selected in `JAVA_HOME`, build the application and package
it for that Mac's architecture:

```sh
./gradlew check
bash scripts/package-macos.sh 3.2.0
```

The script creates `build/macos-app-<architecture>/images/Retail POS.app` and
`dist/RetailPOS-3.2.0-macos-<architecture>.dmg`, plus a SHA256 checksum. The
native launcher, application icon, jars, translations, licenses and Java runtime
are inside the app. No external Java installation or terminal launcher is needed
to run it. Release-candidate suffixes remain in the artifact filename and Java
application version; macOS bundle metadata uses the numeric version prefix.

`scripts/verify-macos-app.sh` runs automatically before creating the DMG. It
checks metadata and executable permissions, then exercises a copy of the native
launcher from a path with spaces using an isolated home and a probe main class.
It verifies Java 21, the bundled runtime, classpath, English/Spanish/Catalan
resources and external log output without starting the POS or opening a database.
It also verifies that app bundles ignore portable updates while portable installs
still recognize them. On a logged-in Mac, set `MACOS_VERIFY_FINDER=1` to exercise
the isolated probe through Finder's LaunchServices (`open`) as well. This verifies
packaging, not cashier flows or physical devices. The macOS package workflow
checks both architectures on relevant pull requests and can also be run manually.

These are unsigned development bundles, not Developer ID-signed or notarized
releases. macOS may block a downloaded copy under Gatekeeper. Trusted public
distribution still needs Apple Developer ID signing and notarization credentials
and verification on the downloaded artifact.

Native app bundles use remote update notifications and browser downloads. Quit
Retail POS and replace the whole app with the one from the new DMG; the portable
archive replacement updater is not used for this layout. Configuration and
databases stay external, and logs use `~/Library/Logs/Retail POS/`.

The application checks remote release metadata and can open the download page. Locally supplied packages can be installed with checksum verification and rollback if replacement fails; this is distinct from an automatic internet download-and-install service. See [application configuration](operations/installation-and-maintenance.md#configuration) for update settings.

## Diagnostics and project workflow

Application logs rotate under `<install>/logs/` for portable installations and `~/Library/Logs/Retail POS/` for native macOS apps; portable updater diagnostics are written beside the application directory as `<install>.update.log`. [Application logging](operations/logging.md) describes event fields, levels, sensitive-data handling and temporary diagnostics. Optional Linux host/PostgreSQL/log collection is documented under [Grafana Alloy](../observability/alloy/).

Work items and design decisions live in [tickets](../tickets/README.md). Follow [AGENTS.md](../AGENTS.md) for contribution, verification and pull-request conventions. Runtime dependencies include database resources, XML templates, optional devices and packaging scripts as well as ordinary Java references.
