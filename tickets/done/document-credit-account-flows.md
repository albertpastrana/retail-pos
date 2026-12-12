# Document customer-account sales, returns and payments on the website

Captured: 2026-12-12

Status: published to the principal website and verified.

Related: `tickets/todo/credit-return-to-account.md`

## Goal

The operator website explains the verified credit-account flows with current
screenshots, in its existing English and Catalan guides and downloadable PDFs.

## Context

- The user requested the website documentation update after reviewing the running
  preview. Source pages live in `docs/user/`; `website/scripts/prepare-docs.mjs`
  generates the Astro/Starlight site and navigation from their index files.
- Explain selling on account, returning to Reduce account, collecting the full
  balance, paying €20 of €50, and returning more than the debt (normal refund of
  the remainder, voucher by default). Preserve supervisor-authorisation details.
- Document only current behaviour: one customer account, no per-receipt payment
  allocation, no negative balances. Account history tabs and a combined settle-
  visit screen are future tickets, not shipped controls.
- Use actual corrected E2E screenshots with fictitious data. Keep assets working
  in repository Markdown, the root Netlify site, the GitHub Pages base path and
  the English/Catalan PDFs. Clarify that the shared screenshots use Catalan UI.
- Production publication requires reviewed source merged to latest `origin/main`
  per `docs/development.md`; provide a validated preview while source is local.

## Done when

- Both guides include the new account flow and link it from customer, refund,
  mixed-payment and cash-closing pages.
- Examples explicitly demonstrate €200 − €150 − €50 = €0, €50 − €20 = €30, and
  a €50 return against €30 debt producing €30 reduction plus a €20 voucher.
- Corrected screenshots render without broken paths in the website and PDFs.
- Site build, links, search, responsive pages, image loading and PDFs pass checks.
- Record the verified preview and any remaining production publication step.

## Implementation and verification

- Added `docs/user/en/use-cases/customer-account.md` and the matching Catalan
  `docs/user/ca/use-cases/compte-client.md`, covering every requested account flow,
  supervisor prompts, full versus partial collection, refund defaults, excess
  vouchers, historical receipt balances and actual drawer cash.
- Updated both guide indexes and their customer, refund, mixed-payment and
  cash-closing pages. The guides explicitly distinguish a partial debt collection
  from adding another payment method within the same collection.
- Added 12 actual E2E PNGs under `docs/user/assets/credit-account/`. The source
  examples use the corrected payment selector and tables with fictitious data.
  Regenerate them with `./gradlew visualE2eTest -PexportDocsImages=true`; that run
  passes. Normal E2E execution does not overwrite the source assets.
- `prepare-docs.mjs` copies guide images to a generated public directory and
  rewrites their source-relative links for the configured base. `build-pdf.mjs`
  embeds PNG data and verifies image decoding before printing, with page-sized
  image limits. Generated website assets and Netlify local state are ignored.
- Both full builds pass: the GitHub Pages `/retail-pos` base and the root Netlify
  base. Each verifies 43 pages, internal links/image sources, search assets, both
  PDFs and browser flows. New browser checks cover both guides at 1280px/390px,
  screenshot decoding, overflow and the partial-payment heading anchors.
- Draft deploy on the existing `retail-pos-docs` project:
  https://6b1d7eb63012b569f09321ff--retail-pos-docs.netlify.app
  Deploy ID: `6b1d7eb63012b569f09321ff`; state `ready`, context `deploy-preview`.
  The production deployment was not replaced.
- The complete browser suite passes against that actual remote preview via
  `SITE_BASE=/ CHECK_ORIGIN=https://6b1d7eb63012b569f09321ff--retail-pos-docs.netlify.app npm run check:browser`.
  Both deployed PDF downloads return HTTP 200 with `application/pdf` content.
- Development instructions document reproducible screenshots and remote preview
  checking. Unrelated worktree data and tickets are preserved; no commit or PR
  has been created in this session.

## Production publication decision

- The user authorised committing, pushing, opening the documentation PR and
  merging it with rebase after checks pass, then publishing the principal site.
- Isolated branch `docs/publish-credit-account-flows` starts at latest
  `origin/main` (`9cd70a42`). Only guides, screenshots, website scripts, ignore
  rules, development documentation and this ticket are included. Application
  code, Gradle changes, E2E harness changes and unrelated work remain in the
  original dirty feature worktree.
- Preserve the newer 3.2.0 release-note documentation already on main. Because
  the published application does not yet contain Reduce account, both new
  guides and affected existing sections explicitly mark that workflow as
  upcoming. The screenshot-export command belongs to the local feature harness
  and is not documented as an available main-branch Gradle task in this PR.
- Clean-worktree verification passed after `npm ci`: default `/retail-pos` full
  build and `SITE_URL=https://retail-pos-docs.netlify.app SITE_BASE=/ npm run build`.
  Both checked 43 pages, links and image sources, search, screenshots, responsive
  browser flows and the English/Catalan PDFs. No application source or build
  configuration changes are included in this publication branch.
- PR #205's first pull-request Derby run failed in the pre-existing
  `ReplenishmentModesLayoutTest.selectedRequestRemainsVisibleWhenDetailDockNarrowsScrolledList`;
  the identical push run passed and rerunning the failed pull-request job passed.
- Review corrections match the English cash input's actual `Given` label and
  keep this publication ticket's status consistent with its `in-progress/` path.

## Shipped

- Documentation PR: https://github.com/albertpastrana/retail-pos/pull/205.
  Both commits were merged with GitHub rebase after website, formatting, fast,
  Derby, external-database and check jobs passed. The two valid review comments
  were corrected before merging.
- Built again from clean, latest `origin/main` at
  `69cb126af35e67990a4b112c0db6cb1b29a4f49f`, preserving newer release notes.
  Checked immediately before publishing that main had not advanced and the
  production deploy was still `6b13330753a23e191bcb22dd`.
- Production deploy: `6b1da98c3e59208ed53c2dad`, published 2026-12-12 with source
  commit and PR recorded in the deploy message. Netlify reports it as the current
  ready deploy of the existing `retail-pos-docs` site.
- Live guides:
  https://retail-pos-docs.netlify.app/docs/ca/use-cases/compte-client/
  and https://retail-pos-docs.netlify.app/docs/en/use-cases/customer-account/.
- Post-publication verification passed against the actual principal hostname:
  `SITE_BASE=/ CHECK_ORIGIN=https://retail-pos-docs.netlify.app npm run check:browser`.
  This checks desktop/mobile layouts, light/dark themes, screenshots, navigation,
  partial-payment anchors, print view, search and PDF links. Both published PDF
  downloads returned HTTP 200 with `application/pdf` content.
- Verified the release-status notice is visible on the principal Catalan guide;
  account-return application changes remain separate from this docs publication.
