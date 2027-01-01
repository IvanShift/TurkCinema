# Build and architecture

[Русский](DEVELOPMENT.ru.md) · [Repository](../README.md)

## Local build

Use JDK 17, Android SDK Platform 37.0, Build Tools 37.0.0, platform-tools and Node.js for the WebView checks. Set `ANDROID_HOME` or configure the SDK location in Android Studio. Run the checked-in Gradle wrapper from the repository root. The first build downloads dependencies.

**Windows PowerShell**

~~~powershell
.\gradlew.bat testDebugUnitTest testReleaseUnitTest lintDebug lintRelease assembleDebug
node scripts/test-player-web-script.mjs
~~~

**Linux or macOS**

~~~bash
./gradlew testDebugUnitTest testReleaseUnitTest lintDebug lintRelease assembleDebug
node scripts/test-player-web-script.mjs
~~~

The test APK is `app/build/outputs/apk/debug/app-debug.apk`. A local debug certificate normally differs from the published one. Test on a separate emulator if release data must be preserved. Install with `adb install -r app/build/outputs/apk/debug/app-debug.apk` on a single connected test device.

R8 shrinks the release build. It removes unused code and resources and keeps class names. Its rules are in [app/proguard-rules.pro](../app/proguard-rules.pro). Code reached only through reflection or JNI has to be listed there. The debug build is not shrunk, so after a library update test the release build on a TV.

## Where to make a change

| Area | Code and responsibilities |
| --- | --- |
| Home | `MainActivity` coordinates navigation and lifecycle. `SettingsMenu` sorts the settings into sections and `SettingsPanel` shows them. `EpisodeRow` draws a home shelf. `PosterRows` lays out covers and `PosterGrid` moves the focus. |
| Results | `Feed` owns concurrent requests. `Catalog.Session` merges pages. `SearchIndex` ranks local matches. `ShowIdentity` and `ShowGroups` validate cross-site matches. |
| Catalogue rendering | `CatalogueTasks` runs grouping on a single worker and rejects obsolete results. `PerformanceMode` resolves the device preference. `CinemaApp` applies it to artwork and responds to memory warnings. |
| Sources | `SourceRegistry` defines provider metadata. `Sources` routes requests to adapters. `SourceProbe` tests metadata without starting a player. `SiteLists` reads moved sites and ad networks from `lists/sites.json`. |
| Library | `LibrarySettings` stores preferences, `Library` coordinates progress and episode baselines, `FavoriteStore` applies site selections. `FavoriteDiscovery` matches off the UI thread and checks current selections on delivery. |
| New episodes | `NewEpisodes` is the unwatched range of one show. `ShowGroups.arrivals` picks one site per show, so every badge, shelf and alert names the same number. `EpisodeCheckJob` checks in the background, `EpisodeNotifications` posts Android alerts. `PlayNext` keeps the TV home screen row in step, `ResumeCards` picks the started shows for it, `Artwork` serves its posters and `OpenEpisode` handles its cards. |
| Show | `DetailLoader` owns requests. `DetailPlaylist` validates the current episode list. `DetailActions` handles menus, `EpisodeTiles` draws episodes with the time left and `DetailActivity` handles the screen lifecycle. |
| Playback | `PlayerActivity` coordinates playback. `PlayerScreen` owns the views, `PlayerInput` interprets the remote, `PlayerLookup` tracks pending requests, `PlayerOutput` owns players and `PlayerTimeline` protects bookmarks. `MediaControls` reports both players to Android and accepts its media commands. `AdFilter` lists the ad requests that web players must not complete. |
| Delivery | `UpdateController` manages offers. The `updates` package checks the release, verifies the downloaded APK and delegates installation to Android. |

Keep both resource sets in sync. Use synthetic, offline fixtures for provider changes. Test a clean installation and an upgrade on Android TV 9 and an Android 9 tablet. Verify startup, D-pad focus, touch, switching sources, an interrupted request, pause, seek, resume and retention of site exclusions. Test a signed upgrade separately. A successful catalogue probe alone does not validate playback.

## Releases

For an authorized release, increase both version fields in [app/build.gradle](../app/build.gradle). Add a matching `docs/releases/vX.Y.md` with `## Русский` and `## English`. The tag, notes and manifest must agree. Run the checks above, commit, fast-forward main, create an annotated version tag and run the [publisher](../scripts/Publish-Release.ps1) with `-Tag vX.Y` after substituting the real version.

[Android Actions](../.github/workflows/android.yml) produces debug artifacts on branches. Version tags use the protected release environment to sign the non-debuggable APK and publish its checksum. Verify both workflows, the published hash, certificate and package identity before offering an upgrade. A fork needs its own package, update repository, key and signing configuration. Never commit signing material, private recordings, live media URLs or logs.

## Documentation

Use Python 3.12 in a virtual environment. Edit the paired files under `docs`. Keep the same chapter order in both user guides. When adding a chapter, register its stable URL in `TOPICS` in [the site builder](../scripts/build-docs.py).

~~~bash
python -m pip install -r docs/requirements.txt
python scripts/build-docs.py
~~~

The builder validates links and creates `build/site/ru/` and `build/site/en/`. The [Pages workflow](../.github/workflows/pages.yml) publishes the generated site from main. Pull requests only build the documentation. The site does not need an Android signing key.
