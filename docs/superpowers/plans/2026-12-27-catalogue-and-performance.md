# Catalogue and performance implementation plan

**Goal** — Show the same known providers on catalogue cards and inside a show. Keep navigation responsive on Android 9 TV and touch devices.

**Architecture** — Keep ShowGroups responsible for identity and ambiguity. Attach known enabled matches to visible results only. Share the catalogue cache lifecycle and the existing poster pipeline. Keep video quality independent from catalogue rendering.

**Stack** — Java 17, Android Views, API 28+, Media3, WebView, JUnit and local Android TV and tablet emulators. Retain bilingual resources, offline release notes and the existing release path. Private test data stays local.

## 1.7 Catalogue and artwork

- [x] Reproduce a title present on one home page and two search results. Add regression tests for navigation, refresh, filters, disabled providers and remakes. Preserve focus and explicit exclusions.
- [x] Reuse bounded metadata after searches, opening details and relaunches. Respect mirrors, no-store and cache clearing. Keep the original home order and issue no extra provider requests.
- [x] Delay banner artwork during repeated navigation, simplify cards, reuse unchanged rows, prioritize visible art and decode for display sizes. Check focus, image reuse, cache behavior and the simple layout.
- [x] Review dependency compatibility, fixed orientation and editor-only view constructors. Check both lint variants, unit tests, WebView fixtures, Android 9 TV and tablet. Verify the signed upgrade and bilingual release.

## 1.8 Performance profiles and lifecycle

- [ ] Test and implement Auto, Standard and Lightweight modes separately from Simple mode. Use device memory and trim pressure for Auto. Keep playback preferences, manual cache limits and accessibility options intact.
- [ ] Reduce drawing, poster memory and speculative work in Lightweight. Prepare large online catalogue groups off the UI thread and reject stale work.
- [ ] Audit player cleanup across Media3 and WebView transitions. Exercise repeated starts, seek, return and navigation on Android 9. Record memory and frame timing limitations locally.
- [ ] Update both guides and release notes. Check tests, lint, web controls, signed OTA and GitHub assets. No user-facing benchmark or 1.9 milestone.
