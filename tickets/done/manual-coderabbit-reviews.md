# Run CodeRabbit reviews only on request

Captured: 2026-12-26

## Goal

CodeRabbit reviews pull requests only after an explicit review command, never
automatically on opening a pull request or pushing more commits.

## Context

- Follow the official V2 schema and manual-only budget guidance.
- Disable automatic reviews, incremental reviews, label opt-ins and description
  keyword opt-ins. Require mentions for chat responses.
- Use balanced, actionable reviews with little walkthrough noise. Preserve
  coverage of migrations, runtime resources, packaging and lockfiles.
- Reuse repository guidelines and add focused Java/Swing and migration guidance.
- This controls triggers, not who may invoke commands; it is not an author ACL.
- Do not change application behaviour, CI or repository protection rules.

## Done when

- The root configuration validates against the official CodeRabbit JSON schema.
- Automated assertions verify manual-only triggers and mention-only chat.
- The development guide documents incremental/full review commands, activation
  after merge, and the distinction between trigger control and access control.

## References

- https://docs.coderabbit.ai/management/guides/use-coderabbit-budget-efficiently
- https://docs.coderabbit.ai/pr-reviews/when-reviews-run
- https://docs.coderabbit.ai/reference/configuration
- https://www.coderabbit.ai/integrations/schema.v2.json

## Shipped

- Added `.coderabbit.yaml` with explicit manual-only review controls,
  mention-only chat, disabled automatic auxiliary runs, balanced feedback and
  focused Java/Swing and migration instructions.
- Documented commands, activation and access-control limits in
  `docs/development.md`.
- Verification: parsed YAML and validated against the official V2 JSON Schema
  with PyYAML/jsonschema in an isolated `uv run` environment; all 14 assertions
  for triggers, noise controls and retained path coverage passed.
- `git diff --check` passed. No Java/application changes, so Gradle and database
  checks are not applicable. Hosted command/push behaviour was not exercised:
  no review was requested or CodeRabbit account settings changed.
