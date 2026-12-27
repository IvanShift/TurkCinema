# Turk Cinema

Turk Cinema brings four providers of Turkish series into one native Android TV catalogue. Browse and search with a remote, save favorites and resume an episode where you left off. Media3 plays direct streams. Compatible embedded players run in a restricted WebView.

[Download the latest release](https://github.com/IvanShift/TurkCinema/releases/latest) · [Release notes](docs/releases) · [Build status](https://github.com/IvanShift/TurkCinema/actions)

**Requirements** — Android 9 or newer, an internet connection, a D-pad remote or touchscreen, and a working Android System WebView for embedded players. The interface defaults to Russian. Choose **Настройки → Язык → English** to switch languages. Show names, plot summaries and provider-supplied video stay in their original language.

## Install on a TV

For installation or sharing, use the signed APK from **Releases → Assets**. The recipient needs no signing key, GitHub account or development tools. A fresh installation starts with an empty library. The Settings title shows the installed version.

1. Download the latest `TurkCinema-<version>.apk`. The companion `.sha256` file is an optional checksum.
2. Copy the APK to the TV box, for example via a USB drive. Open it with a file manager. If Android prompts for permission, allow installs for that file manager and revoke that permission afterwards.
3. Launch **Turk Cinema** from the TV home screen. For updates, install the new APK over the existing app. If Android reports a signature conflict, ask for a build signed with the original key. Uninstalling clears local history and favorites.

## Update from the remote

**Android 9 and other affected TVs** — If versions 0.2 through 0.4 block a valid download with a package, version or signature message, install the signed APK from 0.4.1 or later over the existing app once. Keep the app installed to preserve your library. The currently installed version performs the check, so it needs this one-time manual update.

Version 0.1 needs one manual upgrade to 0.2 or later. Starting with 0.7, release builds check GitHub when you open the app or return from the launcher. A check waits for the catalogue if you return directly to a show or player. Automatic offers appear on Home. In 1.4, **Settings → Check for updates on launch** controls automatic checks in either mode. It defaults to on. Use **Check for updates** at any time. Catalogue refresh intervals are independent of app updates.

Starting with 0.3, the update prompt shows the changes from the GitHub release in the selected app language. Use Up and Down to scroll the notes and Left and Right to choose an action. **Settings → Changelog** shows the notes packaged with the installed version, including when offline. Version 0.2 still uses its original update prompt when installing 0.3.

Select **Update** to download the APK from GitHub. On the first update, Android may ask you to allow installation from this source. Allow Turk Cinema and press Back to continue. The app verifies the download, then Android asks you to confirm the installation. You can revoke this permission afterwards. **In 24 hours** postpones this release only. A newer version can still appear. Press **Back** to cancel a download. When updating from 1.1 or later, Android runs the installer separately so its Done and Open actions can remain on screen. The final screen depends on the device firmware. If your device blocks installation from other apps, use the manual steps above.

The [updater](app/src/main/java/app/turkcinema/updates) sends anonymous release requests to GitHub and stores the downloaded APK in the private app cache. No library or viewing data is sent to GitHub. It accepts only matching release assets with a verified checksum, the same package and signing certificate, and a higher Android version code. Only the system installer receives temporary read access to the verified file.

An ADB install on a test device already connected to your PC is also possible.

```powershell
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

## Touch and remote controls

From 0.7 the same APK supports TVs and tablets in landscape. Choose **Settings → Control mode → Auto**, **Remote** or **Touch**. Auto uses the device type initially and follows subsequent D-pad or touch input. Tap a poster, choose an episode and tap the video to reveal the controls. Drag the Media3 timeline or use the 10-second buttons. Embedded and external players may have their own controls.

## When a site moves

Open **Settings → Source addresses**, select a source and choose **Edit**. Enter the trusted replacement domain or the root HTTPS address of the same service. Do not include a show path, query string or account information. Select **Save**, or use **Reset** to restore the original address. Provider keys, history and favorites stay on the device. The setting does not verify site ownership. If paths, markup or player integrations change, the adapter may need an update.

## Optional proxy

Open **Settings → Proxy**. Choose HTTP (CONNECT), HTTPS (TLS) or SOCKS5. Enter a host and port, for example `proxy.example:8080`. Pasting a full proxy URL selects the corresponding type. Only proxies without credentials are supported. **Test connection** checks GitHub without changing your current settings. Choose **Save and enable** to apply the route. The default is off.

The setting covers catalogue pages, artwork, episode lookups, Media3 streams and app updates. A failing proxy can make them unavailable until you choose **Disable proxy**. Some Android versions may be incompatible with particular SOCKS5 servers. Test your endpoint before saving it.

Web playback and some dynamic episode lookups require Android System WebView with proxy override support. If the override is unavailable, Turk Cinema can still use known direct streams. It will keep the web player closed while the proxy is enabled. External players use their own network configuration.

## Use the remote

| Where | What to press |
| --- | --- |
| Home | Arrows move the mint focus. OK opens the selected show. Up from the first row opens the filters. Back from the grid jumps to the top navigation. |
| Sources | Open the source filter or **Settings → Select sources**. Toggle sites with OK, then select **Apply**. Back discards changes. Home and Search use the saved set, including after restart. History and favorites remain available for all sites. The counter opens loading status and refresh. |
| Search | Use the on-screen keyboard. Switch layouts, enter spaces and numbers, delete or clear, then choose Search. |
| Show | Choose a season and episode or select Continue. A question mark means that an older episode link is checked on demand. The heart saves all matching sites. Use More to edit individual sites. |
| Media3 countdown | Wait for playback or press an arrow to highlight a lower quality or WebView, then press OK to switch immediately. OK alone leaves the current attempt running. |
| TurkishTV with Kodik | Wait for the play button to appear, then press OK once to start the episode. |
| Playing | OK pauses or resumes. Left and right seek by ten seconds. Hold for longer jumps. |
| Player menu | Up or down opens options. Choose Quality to select a resolution when available. Player switches between available playback options. Back closes the menu, then returns to the show. |
| Settings | Change language, autoplay, default player, ad filtering and catalogue appearance. Check for updates or view the controls. |

## Choose a poster layout

Open **Settings → Catalogue layout**. Your choice applies to Home, Search, Favorites and History. Cards always use the large size, including when restoring older preferences.

| Layout | How the cards fit |
| --- | --- |
| Mixed row (default) | Landscape covers take two slots and portrait covers take one. Shows stay in feed order. |
| Separate rows | Landscape and portrait rows alternate, keeping the order within each group. |
| Uniform width | Every card has the same width. Landscape covers leave room for a larger title and the year when available. |
| Dense grid | A narrower slot fits more shows per row while retaining mixed widths and feed order. |

The app uses the measured size of a poster when available. For unfamiliar artwork it uses the majority orientation of at least three distinct posters from that site, falling back to the source hint. The last 512 measurements are kept locally. Images load without moving the selection. The next layout can use the new measurements. Press Left or Right to move within a row and Up or Down to stay near the same horizontal position.

## Storage and cache

Under **Settings → Storage and cache**, choose a 50, 100, 200 or 500 MB poster limit. The default is 100 MB. Older, less recently used pictures are removed first, with preference for keeping favorites. Poster storage respects HTTP caching restrictions and caps reuse at 30 days. Disable preloading to avoid fetching the next row. Turning off poster caching also stops preloading. Clear existing files explicitly to free space.

Home and show descriptions can be displayed from a saved copy for up to a week. Search results are retained for an hour. The episode preview follows the catalogue refresh interval, up to a week in manual mode. These previews load while the app checks the site. The player requires fresh episode information.

The catalogue total includes the shared HTTP cache, which may contain older artwork after upgrading from 0.9. Clear both caches to remove both stores. Items already displayed may stay on screen. New requests can refill the caches. Clearing caches preserves favorites, history, playback positions and settings.

## Make the interface easier to read

Turn on **Simple mode** at the top of Settings. It enlarges smaller text, raises contrast, strengthens the focus outline and reduces the top menu to Home, My shows, Search and Settings. Switch between favorites and history in **My shows**. Home shows Continue, New episodes, Favorites and the catalogue. Empty rows disappear. A clear match with a known year can open the previously watched or favorited site automatically. Ambiguous matches still ask.

Press Back to return to navigation. A second Back on Home asks before exiting. Use **All settings** for the full set of options. Turning Simple mode off restores the regular layout and filters.

## Personalize Home and Favorites

Under **Settings → Home screen**, choose a startup section, rearrange the Continue, New episodes and Favorites rows or hide individual rows. Empty rows disappear. Classic mode preserves your choices. Use Up and Down to move between rows, and Left and Right to browse a row. Continue opens a known episode after a fresh check. When the match is uncertain, choose the episode on the show page.

Continue shows the percentage and time left when the duration is known. A completed episode can point to the next confirmed episode. Hold OK or long-press the card to open details, start over, switch source or hide the show. Hiding keeps the history, favorites and bookmarks. Playback brings the card back.

Open **Favorites** to select a list or sort by date added, last watched, new episodes, title or year. A show can stay uncategorized or belong to Watching, Plan to watch, Watched, Paused or Dropped. Moving a title does not remove its star. **More** on the show page also lets you mark an episode or a season as watched. Hold OK on a numbered episode for a shortcut and confirm your choice.

## Search from the couch

The keyboard suggests matching titles from loaded catalogues and your library. For longer queries the local search allows a one-character typo. Original titles and cast names are searchable when supplied by a site. Select **Recent searches** to repeat or clear the ten most recent queries. Proxy and site address entries are excluded.

**Voice** appears only if a compatible speech recognizer is installed. Its provider may use the network even when offline recognition is requested. Review the text on the keyboard before submitting it to enabled sites.

## Choose a source for a show

Matching results from different sites share a poster. Select the poster to see the sources, favorite markers and progress. The count reflects sources already found in the loaded results or library. Matching uses translated names, original titles when available and release years. Ambiguous versions stay separate. The heart adds the known matches from enabled sites. As of 1.5, later catalogue loads and searches automatically include new matches from enabled sites. Use **More → Sites in favorites** to exclude individual sites. Reopen the picker or use **Add all** to undo a choice. Earlier versions did not record exclusions, so review them once after upgrading. Existing progress and release baselines stay separate. If the same season and episode are available elsewhere, confirm the suggested position before continuing on another site. Different cuts and dubbing can shift the timing.

## Manage viewing history

Open **History → Remove from history** and select a show. Hold **OK** or long-press a poster for a menu. For a grouped show, remove all matching history entries or choose one site. Confirmation clears the episode positions for the selected records. Favorites stay unchanged.

## Find new episodes

Add a show to Favorites. The first successful check records its highest numbered episode for that source. An episode in a later season or with a higher number in the same season appears in **New episodes of your shows** on Home. Select it with OK to focus the episode. The green badge stays until the app records playback of that episode or a later one. External players may not report progress. Removing a favorite clears its tracking data.

**Settings → Catalogue refresh interval** offers 15 or 30 minutes, 1 hour (default), 2, 4 or 6 hours and Manual. The catalogue screen checks the first page and favorites from enabled sources. The show screen checks the open show. Timers pause during playback and while the app is in the background. Returning from playback always reloads the episode list.

Use **Refresh** in Favorites, on a show page or in the source status menu to check immediately. **Load more** fetches the next page with the current filters.

## Optional episode notifications

Open **Settings → New episode notifications** to enable background checks for favorites. They start off and are scheduled separately from catalogue refreshes. Choose 15 or 30 minutes, or 1, 2, 4, 6, 12 or 24 hours. Actual timing depends on connectivity and Android scheduling. Grant notification access if prompted. On a show page, open **More** to mute notifications for the saved matches together. The first check establishes a baseline. An alert opens the show at the newest episode. Some TVs hide system notifications. **Favorites → Actions** also lists shows with new episodes.

## Playback preferences

If the connection drops, leave the player open to wait for reconnection. The built-in player keeps the bookmark and requests a fresh episode link. You can retry manually or go back to the show.

In Media3, pause at the end of the opening credits and choose **Up → Intro → Remember intro end**. The marker is local to the show, season and source. Pick a point between 5 seconds and the first third of the episode, up to 20 minutes. At the beginning of a later episode, press **Down → OK** or tap **Skip intro**. The default is Ask. The Intro menu also lets you disable the prompt, clear the marker or skip automatically with a four-second countdown. Resuming from a bookmark keeps your position. An uncertain edition always asks before skipping.

Media3 is the default for all four sources. When both resolutions are available, it waits up to **30 seconds for 720p to start**. If that attempt times out, it gives **480p another 30 seconds** to start. A playback error triggers the next attempt immediately. If 480p is missing, the app can try the next lower resolution. After the native attempts, it can switch to an available WebView player. Use the arrows and OK during the countdown to switch early.

Some sites need WebView to locate the video. On TurkishTV, the app opens Kodik inside the original show page. Wait for the play button and press **OK**. With the default settings, a compatible stream then opens in Media3. Episodes available only in a web player stay in WebView.

**Settings → Playback settings** changes the per-attempt timeout to 5, 10, 15, 30 or 60 seconds. Choose the standard order, Auto, highest available, a preferred ceiling or data saver. If every stream exceeds the chosen ceiling, the player can use the lowest available one. When the default player is Media3, grouped shows can try a direct stream from another enabled source before WebView. This requires a confirmed episode match. A different edition or numbering requires confirmation. Local aggregate startup results help rank fallback sites.

Use **Settings → Default player** to prefer WebView or a compatible installed video app. External players receive only a direct HTTPS media URL. If the chosen app is missing or cannot open that type of link, Turk Cinema tries its built-in players. After a successful handoff, the other app controls video playback, seeking and quality. Turk Cinema cannot reliably track progress, detect a failure or advance to the next episode in another app.

**Quality** lists the available resolutions. Adaptive playlists also offer **Auto**. The provider's quality label can differ from the actual video frame size. Switching between playlists keeps the playback position. The quality option stays hidden when only one resolution is available.

**Settings → Ad blocking** is on by default. The web player blocks recognized ad requests and presses enabled skip buttons in compatible players. Retries keep your chosen setting. If a site has trouble starting, you can turn filtering off yourself. Recognized ads do not update playback history. Ads included in the video itself may remain.

Use **Find on other sites** if a provider has no playable episodes. The same title can have different numbering or voice tracks on each site. History is kept separately so that moving between providers does not corrupt a bookmark.

## During an episode

Open the player menu with Up or Down. Media3 offers 0.5× to 2× speed, the video frame dimensions and an estimated finishing time when available. Choose the seek step under **Playback settings**. Audio and subtitle controls appear when the stream exposes supported alternatives. A unique language and track label can restore the last audio choice. Choose **Auto** to clear it.

Use **Sleep timer** to stop at the end of the episode or after 15–120 minutes. When autoplay is enabled, a ten-second prompt lets you cancel or start the next episode now. On the remote, press Down and OK to cancel. Automatic advance still requires a confirmed end event.

## Back up your library

Open **Settings → Backup** to save or restore a JSON file with favorites, viewing positions, history and common preferences. It also contains show links and any custom site addresses. Keep the unencrypted file private. The export excludes video URLs, the proxy, cache, intro markers and external player choices. If your TV lacks a document picker, confirm saving in the app folder shown on screen. Copy that file elsewhere before uninstalling. Apps with storage access on older devices may also read it. To restore on a TV without a picker, place the file in the displayed folder as `TurkCinema.json`, or select a dated backup created on that TV.

Review the counts before merging a file. Existing local records and preferences take priority. Importing custom addresses requires another confirmation. Limits are 2 MiB, 1,000 favorites, 1,000 history entries and 10,000 episode positions.

## Check a connection

**Settings → Diagnostics** shows network, proxy and player status. Each enabled site is sampled through its catalogue, show details and list of numbered episodes. This checks metadata only. Use **Refresh** for a manual check. Daily checks run one site at a time while Home has focus, pause with manual catalogue refresh and can be switched off in Diagnostics. Each sample is limited to two shows, six requests and 15 seconds. Going offline preserves previous results. Timings of 2.5 seconds or more appear as slow. The optional error log holds up to 12 categories in memory and starts disabled. Disabling it clears the entries. The share button opens the system chooser with a text report. It excludes URLs, headers, proxy addresses and watch history.

## Provider coverage

The following checks used a Windows-hosted Android TV API 36 emulator. Results can vary by episode, region, connection and installed WebView version.

| Adapter | Catalogue and search | Playback observed |
| --- | --- | --- |
| TurokTV | Single listing with local title matching. Older episode links are verified when selected. | Episode 76 of “Далёкий город” played at 720p in Media3. |
| RuTurkSerial | Local matching on provider listing pages. Use Load more to search additional pages. | An earlier check confirmed 720p playback in Media3. |
| TurSerial | Provider search with title filtering. | “Невеста” played in Media3. Tested pause, seek, resume, quality, scaling, manual next and automatic progression from episode 2 to 3. The alternate embed returned an error. |
| TurkishTV | Provider search and a multi-season episode picker. | Pressing OK in Kodik started “Невеста” (S1E1) and “Между” (S2E1 and S2E2) in Media3 at 360p. |

Version 0.5 removes **HD TurkSerial** from the catalogue and search. All four shows checked offered only trailers or empty players. Existing favorites and viewing history remain on the device.

Genre and year filters use the information on loaded pages. Some listings omit these fields. Opening a show can fill in missing metadata during the current session. A single numbered sequence is displayed as season 1 if the provider publishes no separate seasons.

A web player can implement its own controls and may not expose time, quality or completion. Autoplay requires a confirmed end event. Both autoplay and Next stay in the current season and choose the next higher episode number. At the last available episode, playback stops and the show page opens. Choose another season explicitly. Public VK Video embeds are recognized. Direct playback depends on a compatible published media URL.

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
2. Register the adapter once in [Sources](app/src/main/java/app/turkcinema/sources/Sources.java) with `registry.register("default.domain", Provider::new, true)`. Accept a `SiteAddress` in the provider constructor and pass it to the base adapter. Its source key is permanent. Its host comes from settings. Retired adapters can still resolve saved shows. Keep adapters stateless because requests run concurrently.
3. Reuse [Pages](app/src/main/java/app/turkcinema/sources/Pages.java) for HTTPS and same-site redirect checks. Keep host-specific player extraction in the sources package. Return ordered episodes and label direct versus embedded streams explicitly. Never treat trailers as episodes.
4. Add synthetic markup cases in [SourcesTest](app/src/test/java/app/turkcinema/sources/SourcesTest.java) and verify a live example separately. Unit tests must be independent of network availability.

[Catalog](app/src/main/java/app/turkcinema/Catalog.java) owns title matching, filtering, merging and page state. [Feed](app/src/main/java/app/turkcinema/Feed.java) coordinates requests and cache replacement. [Library](app/src/main/java/app/turkcinema/Library.java) owns device storage. The TV activities use shared focus and style helpers. PlayerActivity owns the lifecycle and delegates to PlayerNative, PlayerWeb, PlayerRemote and PlayerControls.

[Release plan](PLAN.md) · [Implementation checklist](docs/superpowers/plans/2026-12-26-turk-cinema.md) · [GitHub Actions](.github/workflows/android.yml)
