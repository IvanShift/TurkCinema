# Turk Cinema · release plan

Make it easy to find a series, resume an episode and move to the next one from a sofa. All the main actions must be reachable with a directional pad, OK and Back. Support Android TV and TV boxes running Android 9 (API 28) or later on a 16∶9 screen.

## 1. Check the sources

| Source | Address | What to verify |
| --- | --- | --- |
| TurokTV | https://turoktv.com | Latest titles, paged episodes and dynamic players |
| RuTurkSerial | https://ruturkserial.net | Redirects, listings, search and episode metadata |
| TurSerial | https://turserial.ru | Listings, episode pages and playable streams |
| TurkishTV | https://turkishtv.cc | Series details and compatible embedded players |
| HD TurkSerial | https://hd.turkserial.pro | Catalogue and actual episodes versus trailers |

Prioritize the first three providers. Initial HTTP requests returned 403 for two of them, so include the other two in this iteration. Check each provider separately. Preserve other results when a source fails. Do not bypass access checks, store sign-in data or mirror videos.

## 2. Establish the application

- Initialize Git and create a native Android TV project with a Gradle wrapper, launcher icon and banner. Use JDK 17.
- Define a shared model for shows, episodes and playback options. Keep adapters independent of the UI.
- Use legible typography, distinct focus and predictable Back behavior. Offer Russian and English for the app interface. Preserve the original language of source content.

## 3. Browse and search

- Show recent updates and a path to resume watching. Load sites concurrently and handle empty responses, timeouts and failures separately.
- Provide a remote-friendly keyboard, cross-source search, source selection, genre and year filters on available metadata, and pagination.
- Cache posters and recent results. Keep history and favorites accessible when the network fails.

## 4. Watch and resume

- Show a synopsis, poster and episode picker. Offer to continue from the saved position.
- Use Media3 ExoPlayer for direct streams and WebView for compatible players. Some embeds may not expose playback progress, end events or quality options.
- Support pause, seeking, player selection, size and quality where available. Allow users to disable automatic progression after confirmed completion.
- Offer Android’s installed-player chooser for direct links. Third-party players may not return progress or end events.
- Store favorites and progress locally with separate identifiers for sources, shows and episodes.

## 5. Verify and deliver

1. Test parsing, persistence, search and progression. Build the APK, run lint and verify the signature.
2. Check TV navigation, search, filters, details, playback, language, favorites and history on an emulator. Record actual results per source.
3. Prepare version 0.1 and display it in Settings. Provide commands to publish the repository and configure automated GitHub Releases for version tags. Check the version and certificate before uploading the APK, checksum and release notes. Exclude SDKs, local data and signing credentials.
4. Before relying on the app on the target TV, check hardware decoding, audio and wake behavior. Recheck providers after markup or WebView changes.

See the [technical plan](docs/superpowers/plans/2026-12-26-turk-cinema.md), [Android TV navigation](https://developer.android.com/training/tv/get-started/navigation), [TV setup](https://developer.android.com/training/tv/get-started/create) and [Media3](https://developer.android.com/media/media3/ui/androidtv).

## Release roadmap

The [0.10 to 1.0 delivery plan](docs/superpowers/plans/2026-12-27-roadmap-to-1.0.md) records each milestone and its acceptance checks. [Release notes](docs/releases) describe the shipped features in Russian and English.

### 0.6 — Catalogue and episode updates

Follow the [episode update plan](docs/superpowers/plans/2026-12-27-episode-updates.md). Default to hourly checks while browsing. Keep the viewer in control of the interval, refresh actions and playback.

### 0.7 — Remote and touch controls

Follow the [touch and site address plan](docs/superpowers/plans/2026-12-27-touch-and-addresses.md). Keep one landscape APK and update path for TVs and tablets. Provide Auto, Remote and Touch modes. Allow changing the HTTPS domain of a provider while preserving its identity. Check for new app versions at each opening and on demand. Stop playback at the last available episode of the season.

### 0.8 — Optional proxy settings

Follow the [optional proxy plan](docs/superpowers/plans/2026-12-27-proxy.md). Keep proxy use off by default. Apply the selected endpoint to catalogue requests, posters, Media3 and updates. Require WebView override support for embedded playback while using a proxy. Explain external player limitations. Verify routing with controlled test proxies on Android 9 and a newer Android release.

### 0.9 — Adaptive poster layouts

Follow the [poster layout plan](docs/superpowers/plans/2026-12-27-poster-layouts.md). Default to large cards in mixed rows and allow four layouts with two independent sizes. Use source hints and locally measured images to render the catalogue without waiting for downloads. Check navigation and touch controls on Android 9.
