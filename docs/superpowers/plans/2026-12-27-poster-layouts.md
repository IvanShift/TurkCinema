# Adaptive poster layouts implementation plan

**Goal** — Ship Turk Cinema 0.9 with four catalogue layouts and an independent Large or Compact card size. Use Mixed and Large by default.

**Design** — Mixed keeps feed order and gives landscape posters two slots. Separate rows alternates landscape and portrait groups in source order within each shape. Uniform keeps every card the same width and uses the space under a landscape poster for the title and year. Dense uses more slots than Mixed. All four keep artwork uncropped and captions below the image.

**Architecture** — The existing poster loader records dimensions as it decodes. A bounded local cache and source hints let the UI build rows before the network responds. A pure Java row planner supplies geometry and keyboard navigation to a recycling Android list. Reuse a single card renderer for all screens.

**Constraints** — Android 9 or newer, remote and touch, English and Russian. No waiting for thumbnails or reflow during navigation. Keep favorites, history, episode badges and focus restoration. Preserve the existing signed upgrade path.

## Tasks and verification

- [x] Test preference defaults, independent changes and invalid stored values. Add stable layout and size names to Library and two localized choices to Settings.
- [x] Test real URL dimensions, learned provider preferences, new providers, malformed data, eviction and persistence. Integrate with Posters and the existing source adapter registry. No extra image requests.
- [x] Test packing of mixed, landscape-only, sparse, and portrait-only data in all eight combinations. Cover incomplete rows, navigation through spans, and returning to the same show after a refresh.
- [x] Replace the fixed-column grid while keeping card actions, scroll anchors, progress, long OK, touch removal and empty-state navigation. Never use the order of network responses to resize a displayed row.
- [x] Check every mode and size on Android TV 9, touch interaction on API 28, then run both test variants, lint, the web player fixtures and signed assembly. Verify version code 12 and both release note languages.

## Release verification

Publish v0.9 on GitHub and compare the released certificate, SHA-256, tag and installed APK after updating from 0.8.1.
