# Restore public access to the project website

Captured: 2026-12-04

Related: `tickets/done/3.0.0-launch-documentation.md`

## Goal

The published Retail POS homepage, release notes and operator guides are reachable over valid HTTPS at the intended public URL.

## Observed facts

- Website workflow `47414402246` successfully built and deployed the 3.0.0 website to GitHub Pages.
- Requests to `https://albertpastrana.github.io/retail-pos/` and its `releases/3.0.0/` page redirect to `http://albertpastrana.com/retail-pos/...`, followed by an HTTPS redirect.
- HTTPS validation then fails because the certificate does not match `albertpastrana.com`.
- The project Pages API has `cname: null` and an inherited `html_url` under `http://albertpastrana.com/retail-pos/`. The account website's Pages configuration has `cname: albertpastrana.com` and `https_enforced: false`.

## Context

Decide the intended hosting/domain arrangement before changing account-wide Pages or DNS settings, which also affect the personal website. Do not remove the account's custom domain merely to make this project accessible, and do not bypass certificate validation. Align site/canonical/base configuration with the chosen public URL after resolving the hosting configuration.

## Done when

- The homepage, 3.0.0 notes, English/Catalan guides and PDF downloads return the expected content over valid HTTPS.
- Redirects, canonical URLs and internal links remain on the intended domain/path.
- The hosting change is verified without disrupting the personal website, and its target and rollback are recorded here.
