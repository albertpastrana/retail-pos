# Disable macOS Metal rendering

Captured: 2026-12-27

Implementation branch: `fix/macos-disable-metal`

## Goal

Launch Retail POS on macOS without the Java2D Metal pipeline.

## Context

Two Retail POS 3.3.0 crashes on a MacBook Air M1, with Temurin 21.0.13.1
and macOS 27.0.1, failed in the Java2D Queue Flusher at
`Java_sun_java2d_metal_MTLRenderQueue_flushBuffer`.
The user accepted the appearance of a local test with Metal disabled and
OpenGL enabled. This is a mitigation, not a confirmed upstream root-cause fix.
Apply the tested options to native app bundles and macOS portable/source
launches only. Leave other platforms and application/database behaviour unchanged.
Do not change the bundled JDK, database schema, or configuration.

## Done when

- Both macOS launch paths disable Metal and request OpenGL.
- Automated launcher checks cover macOS and unchanged non-macOS arguments.
- Native bundle verification checks the packaged rendering options.
- Operational documentation explains the mitigation and its limitations.

## Shipped

- Added the tested rendering options to `scripts/package-macos.sh` and to
  `start.sh` on Darwin only; Windows and Linux defaults are unchanged.
- Quoted the launcher's script path after the regression test exposed its
  existing failure when the installation directory contains spaces.
- Added `scripts/test-launcher.sh` to CI, covering macOS/Linux, bundled/system
  Java, and installation paths with spaces, without running Java or a database.
- Native bundle verification now requires both packaged Java2D options.
- Documented the mitigation, deployment requirements, and remaining uncertainty
  in `docs/operations/logging.md`.

## Verification

- Passed `sh scripts/test-launcher.sh` (all four launcher combinations).
- Passed shell syntax checks and `git diff --check`.
- Passed `./gradlew jar check`.
- Built `dist/RetailPOS-3.5.0-metal-preview-macos-arm64.dmg` with Temurin 21.0.9.
  Packaging passed `verify-macos-app.sh`, including a real bundled-runtime
  launch of an isolated probe from a path with spaces. No shop database used.
- User reported the prior local OpenGL preview looked approximately the same;
  its console confirmed `OpenGL pipeline enabled on screen 1`.
- Not verified: long-running stability on the affected Air, native Intel macOS
  packaging, or a full keyboard/focus/resize and EN/ES/CA visual regression.
  No labels, layouts, colours, or application logic were changed.
