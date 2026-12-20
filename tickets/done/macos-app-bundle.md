# Native macOS application bundle

Captured: 2026-12-20

Related: `tickets/done/portable-packaging-and-releases.md`

## Goal

Run Retail POS on macOS by opening `Retail POS.app` in Finder or the Dock,
with no terminal command or separately installed Java runtime.

## Context

- Keep Gradle, Swing and Java 21. Use the JDK's `jpackage` for a native launcher
  and a DMG containing the application, for Apple Silicon and Intel releases.
- Keep existing portable archives available. The app includes the same jars,
  runtime dependencies, translations, logging configuration and licenses.
- Keep user configuration and databases external. App-bundle logs belong under
  `~/Library/Logs/Retail POS/`, not inside the application bundle.
- App bundles use the existing remote release notification and browser download
  flow. Replace the whole app from the next DMG; portable archive replacement
  must not be offered for this layout.
- Use the existing application icon. Signing/notarization requires a Developer
  ID and Apple credentials; unsigned development builds must be identified
  honestly and must not be described as Gatekeeper-approved releases.

## Done when

- A repeatable macOS packaging command produces `Retail POS.app` and a DMG,
  with architecture-specific release filenames and SHA256 checksums.
- Automated verification checks the native launcher, bundled Java 21, classpath,
  application metadata, translations, licenses and execution from a path with
  spaces without accessing a shop database or configuration.
- Release CI builds and verifies the macOS app before publishing its DMG.
- Installation, updating and local packaging instructions describe the app
  bundle and the signing/notarization status accurately.

## Shipped

- `scripts/package-macos.sh` generates a Java 21 app image and DMG with the
  shared vector icon rendered at native/Retina resolutions. Artifacts retain
  the release version and architecture, with SHA256 sidecars.
- `scripts/verify-macos-app.sh` and `scripts/macos/` verify a copy of the real
  native launcher with an isolated home, including paths with spaces, runtime,
  jars, database drivers, migration resource, translations, logging and portable
  update exclusion. The probe never starts the POS or connects to a database.
- `FileLogging`, `UpdateChecker` and `DemoModeAction` accommodate the native
  layout and preserve its launch settings across demo restarts.
- Release CI now creates DMGs alongside existing portable packages; the macOS
  package workflow adds Apple Silicon/Intel verification on relevant PRs.
- README, development, installation and logging documentation cover installation,
  whole-app replacement updates and unsigned/not-notarized status.

### Verification

On an Apple Silicon Mac, with Temurin 21.0.9:

- `./gradlew spotlessApply` — passed.
- `./gradlew integrationTest --tests com.openbravo.pos.forms.UpdateCheckerTest --tests com.openbravo.pos.forms.LoggingTest check` — passed.
- `MACOS_VERIFY_FINDER=1 bash scripts/package-macos.sh 3.2.0 arm64` — passed;
  produced `dist/RetailPOS-3.2.0-macos-arm64.dmg` and its checksum.
- The enhanced final probe also passed through both the native executable and
  Finder/LaunchServices, including portable-update exclusion and control case.
- Mounted the DMG read-only: it contains `Retail POS.app` and the Applications
  link. Ran the launcher/LaunchServices probe against a copy from that DMG and
  detached the volume afterwards. SHA256 verification passed.
- `bash -n scripts/package-macos.sh scripts/verify-macos-app.sh` and
  `git diff --check` — passed.

PR #215 initially exposed a `jpackage` constraint in CI: the synthetic test
version cannot start with zero. Packaging CI now uses `1.0.0`, and the packaging
script rejects a zero major version before preparing files. The PR's checks
must pass before the authorized rebase integration.

Intel execution and GitHub CI verification are pending on the PR. Full cashier
screens, database startup, demo-mode restart, physical devices, keyboard/focus,
resize and translated-label rendering were not exercised; locale-resource
availability was checked for English, Spanish and Catalan. Developer ID signing,
notarization and Gatekeeper acceptance of a downloaded app remain unverified
and require Apple distribution credentials.
