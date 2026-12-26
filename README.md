# Turk Cinema

A remote-first Android TV client for Turkish series. The app opens into a native catalogue. It combines five independent providers and uses Media3 for direct media. Compatible third-party embeds run in a restricted WebView.

[Download the latest release](https://github.com/IvanShift/TurkCinema/releases/latest) · [Release notes](docs/releases) · [Build status](https://github.com/IvanShift/TurkCinema/actions)

**Requirements** — Android 9 or newer, an internet connection, a D-pad remote with OK and Back, and a working Android System WebView for embedded players. The interface defaults to Russian. Choose **Настройки → Язык → English** to switch languages. Show names, plot summaries and provider-supplied video stay in their original language.

## Install on a TV

For installation or sharing, use the signed APK from **Releases → Assets**. The recipient needs no signing key, GitHub account or development tools. A fresh installation starts with an empty library. The Settings title shows the installed version.

1. Download the latest `TurkCinema-<version>.apk`. The companion `.sha256` file is an optional checksum.
2. Copy the APK to the TV box, for example via a USB drive. Open it with a file manager. If Android prompts for permission, allow installs for that file manager and revoke that permission afterwards.
3. Launch **Turk Cinema** from the TV home screen. For updates, install the new APK over the existing app. If Android reports a signature conflict, ask for a build signed with the original key. Uninstalling clears local history and favorites.

## Update from the remote

**Android 9 and other affected TVs** — If versions 0.2 through 0.4 block a valid download with a package, version or signature message, install the signed APK from 0.4.1 or later over the existing app once. Keep the app installed to preserve your library. The currently installed version performs the check, so it needs this one-time manual update.

Version 0.1 needs one manual upgrade to 0.2 or later. From 0.2 onward, the app checks for stable releases on Home once a day. If a request fails, it can retry after an hour on a later visit. It does not run a background service or interrupt playback. Open **Settings → Check for updates** to check immediately. **Check automatically** turns scheduled checks on or off.

Starting with 0.3, the update prompt shows the changes from the GitHub release in the selected app language. Use Up and Down to scroll the notes and Left and Right to choose an action. **Settings → What’s new** shows the notes packaged with the installed version, including when offline. Version 0.2 still uses its original update prompt when installing 0.3.

Select **Update** to download the APK from GitHub. On the first update, Android may ask you to allow installation from this source. Allow Turk Cinema and press Back to continue. The app verifies the download, then Android asks you to confirm the installation. You can revoke this permission afterwards. Use **Later** to postpone or **Back** to cancel a download. If your device blocks installation from other apps, use the manual steps above.

The [updater](app/src/main/java/app/turkcinema/updates) sends anonymous release requests to GitHub and stores the downloaded APK in the private app cache. No library or viewing data is sent to GitHub. It accepts only matching release assets with a verified checksum, the same package and signing certificate, and a higher Android version code. Only the system installer receives temporary read access to the verified file.

An ADB install on a test device already connected to your PC is also possible.

```powershell
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

## Use the remote

| Where | What to press |
| --- | --- |
| Home | Arrows move the mint focus. OK opens the selected show. Up from the first row opens the filters. Back from the grid jumps to the top navigation. |
| Sources | Select one provider or all. The source counter opens loading status and refresh. Load more requests the next page where supported. |
| Search | Use the on-screen keyboard. Switch layouts, enter spaces and numbers, delete or clear, then choose Search. |
| Show | Choose a season and episode or select Continue. A question mark means that an older episode link is checked on demand. The heart toggles favorites. |
| Playing | OK pauses or resumes. Left and right seek by ten seconds. Hold for longer jumps. |
| Player menu | Up or down opens options. Choose Quality to select a resolution when available. Player switches between available playback options. Back closes the menu, then returns to the show. |
| Settings | Change language, autoplay, default player or video ad filtering. Check for updates, toggle automatic checks or view the controls. |

## Playback preferences

Media3 is the default across all five sources. The resolver checks the selected episode for a published video file or playlist. Some sites require a temporary background WebView to locate the player. If native playback fails, the app tries the available alternatives, including WebView. A web-only episode opens its player directly. Press OK once to start. Additional presses during loading request playback without opening another copy.

Use **Settings → Default player** to prefer WebView or a compatible installed video app. External players receive only a direct HTTPS media URL. If the chosen app is missing or cannot open that type of link, Turk Cinema tries its built-in players. After a successful handoff, the other app controls video playback, seeking and quality. Turk Cinema cannot reliably track progress, detect a failure or advance to the next episode in another app.

**Quality** lists the available renditions of the current video. Adaptive tracks include Auto. Switching between separate playlists keeps the playback position. When only one resolution is available the quality option stays hidden.

Video ad filtering is on by default. The web player can return an empty response to identified ad requests and press an enabled skip control in compatible layouts. A failed startup after a filtered request gets one retry without filtering. Recognized ads do not update playback history. Advertising included in the video itself may remain. Disable filtering in Settings if a provider behaves unexpectedly.

Use **Find on other sites** if a provider has no playable episodes. The same title can have different numbering or voice tracks on each site. History is kept separately so that moving between providers does not corrupt a bookmark.

## Provider coverage

The following checks used a Windows-hosted Android TV API 36 emulator. Outcomes depend on the site, episode, region, connectivity and installed WebView. These checks are examples, not a guarantee for every episode.

| Adapter | Catalogue and search | Playback observed |
| --- | --- | --- |
| TurokTV | Single listing with local title matching. Older episode links are verified when selected. | First episode of “Далекий город” started in the embedded player. |
| RuTurkSerial | Local matching on provider listing pages. Use Load more to search additional pages. | First episode of “Невеста” started in the embedded player. |
| TurSerial | Provider search with title filtering. | “Невеста” played in Media3. Tested pause, seek, resume, quality, scaling, manual next and automatic progression from episode 2 to 3. The alternate embed returned an error. |
| TurkishTV | Provider search and a multi-season episode picker. | The tested Kodik embed for “Невеста” season 2 episode 1 reported that the page was unavailable. |
| HD TurkSerial | Provider search and metadata. | Two tested entries exposed only trailers. They did not count as full episodes. |

Genre and year filters use the information on loaded pages. Some listings omit these fields. Opening a show can fill in missing metadata during the current session. A single numbered sequence is displayed as season 1 if the provider publishes no separate seasons.

A web player can implement its own controls and may not expose time, quality or completion. Autoplay requires a confirmed end event. Public VK Video embeds are recognized. Direct playback depends on a compatible published media URL.

Favorites, settings and history are local to the device. The app caches recent listing data and images, and stores the most recent playback session for process recovery. There is no account or video download feature. As with visiting a site, catalogue, image and video hosts receive network requests, and embedded players can load third-party content.

## Develop and build

On the original development PC, run `.\build-tv.ps1` in PowerShell to use the isolated toolchain and signing identity under `.tools`. It runs the checks and copies the APK to `dist/TurkCinema-debug.apk`.

On a fresh checkout, use JDK 17, Android SDK platform 35, build tools 35.0.0 and platform tools. Set `ANDROID_HOME` or configure the SDK path in your local Android Studio installation. Run from the repository root.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --continue
node scripts/test-player-web-script.mjs
```

The installable test build is `app/build/outputs/apk/debug/app-debug.apk`. The project uses the checked-in Gradle wrapper. Machine-local SDKs and signing keys are ignored. Branch and pull request builds use temporary signing keys. Version tags publish non-debuggable APKs with a stable signing identity. See [GitHub setup and compatible updates](docs/GITHUB.md).

## Extend the catalogue

1. Read [SourceAdapter](app/src/main/java/app/turkcinema/sources/SourceAdapter.java). For another DataLife Engine template, extend [DleSite](app/src/main/java/app/turkcinema/sources/DleSite.java) and override the differing selectors. [TurSerial](app/src/main/java/app/turkcinema/sources/TurSerial.java) is a compact example.
2. Register the adapter once in [Sources](app/src/main/java/app/turkcinema/sources/Sources.java). That registry supplies the application’s list of sites. Keep adapters stateless because requests run concurrently.
3. Reuse [Pages](app/src/main/java/app/turkcinema/sources/Pages.java) for HTTPS and same-site redirect checks. Keep host-specific player extraction in the sources package. Return ordered episodes and label direct versus embedded streams explicitly. Never treat trailers as episodes.
4. Add synthetic markup cases in [SourcesTest](app/src/test/java/app/turkcinema/sources/SourcesTest.java) and verify a live example separately. Unit tests must be independent of network availability.

[Catalog](app/src/main/java/app/turkcinema/Catalog.java) owns title matching, filtering, merging and page state. [Feed](app/src/main/java/app/turkcinema/Feed.java) coordinates requests and cache replacement. [Library](app/src/main/java/app/turkcinema/Library.java) owns device storage. The TV activities use shared focus and style helpers. PlayerActivity owns the lifecycle and delegates to PlayerNative, PlayerWeb, PlayerRemote and PlayerControls.

[Release plan](PLAN.md) · [Implementation checklist](docs/superpowers/plans/2026-12-26-turk-cinema.md) · [GitHub Actions](.github/workflows/android.yml)
