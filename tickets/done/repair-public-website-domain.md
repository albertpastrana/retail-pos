# Align the published documentation with its production host

Captured: 2026-12-04

Related: `tickets/done/3.0.0-launch-documentation.md`

## Goal

The website linked by the application, `https://retail-pos-docs.netlify.app/`, serves the updated 3.0.0 homepage, notes and operator guides, and project documentation identifies that production host correctly.

## Observed facts

- The user confirmed that the page opened from the application worked. Tracing `JRootApp.DOCUMENTATION_URL` confirms that it opens `https://retail-pos-docs.netlify.app/`, unchanged from RC16 to 3.0.0.
- The original `tickets/done/website-documentation.md` explicitly records Netlify as production and GitHub Pages as an initial deployment with an inherited personal-domain redirect. Earlier investigation incorrectly treated the README's GitHub Pages URL as the application's production URL.
- Netlify currently serves the old homepage, guides, PDFs and search over valid HTTPS. Its 3.0.0 release route is absent. The site has no linked Git build settings, and its published deployment is `6acb82f60f83c2b1c6e6c32d`, created 2026-10-11. The recent release updated only GitHub Pages.
- Existing authenticated Netlify CLI access identifies production site `retail-pos-docs`, ID `93147a57-f525-4129-9944-bf7aa6a5dbab`. Use this existing site, not a new hostname or the personal site.

## Earlier secondary-URL observations

- Website workflow `47414402246` successfully built and deployed the 3.0.0 website to GitHub Pages.
- Requests to `https://albertpastrana.github.io/retail-pos/` and its `releases/3.0.0/` page redirect to `http://albertpastrana.com/retail-pos/...`, followed by an HTTPS redirect.
- Initial HTTPS validation failed because the certificate did not match `albertpastrana.com`. The user fixed that certificate; the personal-domain `/retail-pos/` route now returns a Netlify 404. This is separate from the working production documentation hostname.
- The project Pages API has `cname: null` and an inherited `html_url` under `http://albertpastrana.com/retail-pos/`. The account website's Pages configuration has `cname: albertpastrana.com` and `https_enforced: false`.

## Context

Preserve the established Netlify production hostname and the application's Help link. Build with `SITE_URL=https://retail-pos-docs.netlify.app` and root `SITE_BASE=/`. Correct the README/developer references through their PR. The website source and release-note content already merged in main are published to the existing Netlify site; no unmerged website changes are deployed. Do not alter the personal domain, DNS, certificates or account-wide GitHub Pages association.

Rollback: the currently published Netlify deployment `6acb82f60f83c2b1c6e6c32d` can be restored from that site's deployment history if the new production verification fails. No application package or release tag changes are required.

## Done when

- The homepage, 3.0.0 notes, English/Catalan guides and PDF downloads return the expected content over valid HTTPS.
- Redirects, canonical URLs and internal links remain on the Netlify production hostname with the root base path.
- The hosting change is verified without disrupting the personal website, and its target and rollback are recorded here.

## Shipped

- Confirmed the real production URL from both `JRootApp.DOCUMENTATION_URL` and the original website ticket. RC16 and 3.0.0 use the same Netlify Help URL. The user's previously working page was not the GitHub Pages URL checked in the earlier diagnosis; that initial scope/conclusion was incorrect.
- Updated README production links and documented the explicit root-base Netlify build/deploy procedure in `docs/development.md`. The current GitHub workflow publishes a secondary Pages deployment and does not update the manually published Netlify site; this distinction is now explicit.
- `SITE_URL=https://retail-pos-docs.netlify.app SITE_BASE=/ npm run build` passed, including generated guides, both PDFs, 41-page link checking, search and browser flows. Documentation link/anchor checks passed. Verified that the website, operator-guide and release-note inputs match the reviewed main source before deployment; only README/developer/ticket text is changed by this correction.
- Published to existing site `93147a57-f525-4129-9944-bf7aa6a5dbab` using the already authenticated CLI, with no token exposed or stored in the repository. New production deployment: `6b13330753a23e191bcb22dd`; immutable preview: `https://6b13330753a23e191bcb22dd--retail-pos-docs.netlify.app`. The previous deployment remains the rollback target noted above.
- Live checks against `https://retail-pos-docs.netlify.app/` passed without disabling TLS validation: homepage, 3.0.0 notes, docs index, English/Catalan indexes, both actual PDF bodies and the Pagefind module all return 200 without redirects. A real Chromium session checked the new headline, root-base canonical URLs, keyboard skip link, release/download navigation, EN/CA guides, PDF links, live search, print controls, light/dark themes and 390px mobile layout, with no failed same-origin resources. A production screenshot is under `build/reports/website/netlify-production-mobile-dark.png`.
- No application code, release tag/package, personal website, DNS, certificate or account-wide Pages setting was changed. The 3.0.0 application and GitHub release remain valid; no new application release is needed for this static-site correction.
- Review clarified the manual publication order: use the latest merged main, build immediately before publishing, allow only one publisher, recheck both main and the current deployment before promotion, and discard stale output rather than replacing a newer publication. The deploy message records the source commit.
