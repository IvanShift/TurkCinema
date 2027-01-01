# Turk Cinema 2.1 user guide

**English** · [Русский](GUIDE.ru.md) · [Download the latest APK](https://github.com/IvanShift/TurkCinema/releases/latest) · [Release notes](releases/)

Use the same APK on an Android TV, TV box, phone or tablet running Android 9 or later. The app uses landscape orientation. A remote with arrows, OK and Back is enough. Touch controls are also available.

**The interface starts in Russian.** Choose **Настройки → Вид и управление → Язык → English**. The language setting changes the interface and release notes. Sites supply the titles, descriptions, soundtracks and subtitles.

## Contents

| Getting started | Watching | Maintenance |
| --- | --- | --- |
| [Installation](#installation) | [Show page and seasons](#show-page-and-seasons) | [Sources and proxy](#sources-and-proxy) |
| [Remote and touch](#remote-and-touch) | [Favorites](#favorites) | [Storage and cache](#storage-and-cache) |
| [Home and Simple mode](#home-and-simple-mode) | [New episodes](#new-episodes) | [Backup and restore](#backup-and-restore) |
| [Catalogue and search](#catalogue-and-search) | [Continue watching and History](#continue-watching-and-history) | [App updates](#app-updates) |
| [Poster layouts](#poster-layouts) | [Players and quality](#players-and-quality) | [Diagnostics](#diagnostics) |
| [Check intervals](#check-intervals) | [Playback options](#playback-options) | [Troubleshooting](#troubleshooting) |
| | [Intros and autoplay](#intros-and-autoplay) | [Privacy](#privacy) |

## Installation

1. Open [GitHub Releases](https://github.com/IvanShift/TurkCinema/releases/latest). Under **Assets**, download `TurkCinema-<version>.apk`. The `.sha256` file contains its checksum. A friend can install the same signed APK without a signing key or GitHub account.
2. On a TV, transfer the APK by USB or another file transfer method. Open it in a file manager. If Android asks, allow installation from that app, confirm installation and revoke the permission afterwards if you wish.
3. Start **Turk Cinema**. The title of **Settings** shows the installed version. When upgrading, install over the existing copy to keep your library.
4. Choose a poster in **Catalogue**, select a site if prompted and press **Play** or choose an episode. Use **Back** to return. The heart saves the show for later.

An internet connection is required for video. Embedded players and some episode lookups also need a working Android System WebView. The app does not download episodes for offline viewing.

## Remote and touch

**Settings → Look and controls → Control mode** starts in **Auto**. It follows the device type and switches the on-screen controls when you use the remote or touchscreen. **Remote** and **Touch** keep the chosen presentation. You can still use both input methods. **Settings → About and updates → Help** displays the current shortcuts.

| Action | Remote | Touch |
| --- | --- | --- |
| Browse | Move the mint highlight with the arrows. Press OK to select. | Swipe through rows or the grid. Tap a card. |
| Return | Back closes the current menu. From the grid, Back moves to the top tabs. | Use the on-screen back button where available or Android Back. |
| More actions | Hold OK on a Continue card, History poster or numbered episode. | Touch and hold the same item. |
| Play or pause | Press OK during playback. | Tap the picture to show controls, then tap Play or Pause. |
| Seek | Press ← or →. Hold to jump farther. | Tap a skip button or drag the timeline when available. |
| Media keys | Play, Pause, Stop, Rewind, Fast forward, Next and Previous work. Previous first returns to the start of the episode, and from there opens the previous one. | |
| App settings | Sections are on the left, their settings on the right. Press → or OK to enter a section, ← or Back to return to the list. | Tap a section, then a setting. |
| Player options | Press ↑ or ↓, then ← or → and OK. Back closes the menu. | Tap the video, then **Playback options**. |

A web player with its own controls may use the arrows and OK directly. Try ↑ for the app menu when the hint is visible. An external app controls its own shortcuts.

## Home and Simple mode

The regular tabs are **Home**, **Search**, **Favorites**, **History** and **Settings**. The selected poster shows a preview above the grid. **Home** can show up to three rows above the catalogue. Empty rows disappear. Move between rows with ↑ and ↓ and browse each row with ← and →.

Open **Settings → Home screen** to customize the rows and choose where to start.

- **Layout → Rows** is the default. Select **Continue watching**, **New episodes of your shows** or **Favorites** and choose **Move up**, **Move down**, **Hide row** or **Show row**. Hiding a row preserves its contents.
- **Layout → Classic** keeps the catalogue and the new-episode row when available. A **Continue** button gives access to unfinished shows. Returning to Rows restores your previous choices.
- **Open on launch** can focus the first available row (default), last watched show, catalogue, favorites or history. Last watched may open History if the show is outside Continue. Launch focus does not start video.
- **Continue watching on the TV home screen** controls the cards of started shows in the system **Play Next** row. It is on by default and appears only on devices with that row.

**Settings → Look and controls → Simple mode** is off by default. It enlarges small text, increases contrast and strengthens the focus outline. The tabs become **Home**, **Favorites**, **Search** and **Settings**. Open **Favorites → History** to view your history. Select **Favorites** to return. Home uses the default rows. If only Continue appears, check that you have favorites and that newer episodes have been found.

Simple mode hides the genre and year filters, source status counter and list sorting. For a clear match with a known year it can open the last watched or saved site directly. Back on the Home navigation asks before exiting. Settings start with a **Basics** section that holds the most useful ones, and the other sections stay in place. Turning Simple mode off brings back the regular layout.

### Performance

Open **Settings → Look and controls → Performance**. **Auto** is the default. The name in parentheses shows which mode is active, for example **Auto (Standard)**. One mode applies to the whole catalogue.

At startup, **Auto** selects **Lightweight** when Android classifies the device as low on RAM or gives the app a memory limit of 128 MB or less. Other devices start in **Standard**. If Android reports low memory while the app is running, Auto switches to Lightweight until the app process restarts. Returning from the TV home screen can reuse the same process.

| Feature | Standard | Lightweight |
| --- | --- | --- |
| Catalogue header | Text and a background image with gradients | Text only |
| Catalogue card corners | Rounded | Square |
| Next row preloading | After 450 ms of inactivity if caching and preloading are enabled | Off |
| Concurrent poster downloads | Up to 4 | Up to 2 |
| Poster cache in RAM | Up to 1/8 of the app memory limit, capped at 32 MiB | Up to 1/16 of the limit, capped at 12 MiB |

A manual selection takes effect immediately, stays on this device and is included in backups. Either mode works with Simple mode. Your video quality, player and disk cache limit stay the same.

## Catalogue and search

**Catalogue** lists the shows returned by the selected sites, including older series. Choose **All sources** above the grid or **Settings → Sites and network → Select sources** to change the saved selection. Check at least one site, choose **Apply** or press Back to discard. The selection affects Home, Search and episode checks. Disabling a site leaves its history and saved shows on the device.

| Source | Default domain | How to find shows |
| --- | --- | --- |
| TurokTV | `turoktv.com` | A single listing is searched locally. Older episodes can require verification. |
| RuTurkSerial | `ruturkserial.net` | Listing pages are searched locally. Load more to extend the search. |
| TurSerial | `turserial.ru` | The site handles search requests. |
| TurkishTV | `turkishtv.cc` | The site handles search requests. Some players require a separate start action. |

HD TurkSerial is retired from the catalogue. Old library entries can remain visible.

- **Sources 3/4** means three of four selected sites responded successfully. Open the counter for individual status, a temporary view of one source or **Refresh**. The separate source selector changes the saved selection.
- **Genre** and **Year** use metadata on loaded pages. A site can omit a field. Opening a show can fill in missing information. Choose **All genres** and **All years** to clear the filters.
- **Load more** requests another page where available and keeps the filters. **Refresh** checks the first page again. **Try again** retries after a failure. The app can show **Saved catalogue** while a site is unreachable.
- **Sites · 3** under a poster means three matching sources are known. Matches from searches, previously opened shows, history and favorites count toward a visible title. Filters apply to both the poster and its available sites. Unrelated search results stay out of Home. Up to 160 pages per site can be remembered for seven days. For a site that disallows caching responses, only navigation links between matching pages from your search are remembered. Clearing the catalogue cache removes these records and keeps history and favorites. Translations and original titles help match shows. Conflicting versions or uncertain remakes may appear separately.

Open **Search** and type with the on-screen keyboard. Switch between Russian and Latin letters, including Turkish characters. Use **Space**, **Backspace** and **Clear** to edit. Select a suggestion or press **Search**. Local suggestions use loaded pages, favorites and history. Longer titles allow a small typo. Original names and actors are searchable when provided by the site. For an actor, enter at least three characters. Search history only stores searches for shows. Site addresses and proxy entries stay out of this list. **Recent searches → Clear history** clears up to ten recent searches and keeps viewing history.

**Voice** appears if Android has a compatible speech recognizer. Review and edit the transcript before submitting it. The recognition service may use the network.

## Poster layouts

**Settings → Look and controls → Catalogue layout** applies to the grids in Home, Search, Favorites and History. Cards always use the large size.

| Layout | Effect |
| --- | --- |
| **Mixed row** (default) | Portrait covers take one slot, landscape covers take two. Feed order is preserved. |
| **Separate rows** | Portrait and landscape rows alternate, preserving order within each group. |
| **Uniform width** | Every card is the same width. Landscape covers leave room for text. |
| **Dense grid** | Narrower slots fit more titles per row while keeping mixed widths. |

The layout uses known poster dimensions, recent measurements from the same site and then a site hint. It remembers up to 512 measurements. Newly loaded artwork can affect the next layout without moving the current focus.

## Show page and seasons

Choose a site on a grouped poster to see its episodes. **Synopsis** opens the full description when available. Select a season, then an episode. Sites with a single numbered sequence can appear as Season 1. A question mark means the link will be checked when opened. Use **Refresh** to fetch the current list. If the check fails, the previous list can remain visible.

- **Play**, **Watch new**, **Continue** or **Replay** shows which episode the main button will open.
- A started episode shows a progress bar and the minutes left. The others say **Watched** or **New**. Episodes started before version 2.0 can show the stop time instead until you play them again.
- **Sites · …** tells how many sites list the show and opens it on another one. It also offers a search. With a single known site, **Find on other sites** takes its place.
- Hold OK on a confirmed episode, or open **More → Mark an episode as watched**. **Mark this season as watched** covers the currently available numbered episodes of that season. Confirmation clears the selected playback positions.
- If **More → Resume from …** appears, confirm to use the saved position of the matching episode on another site. Check the timing because edits, dubbing and episode numbering can differ.

## Favorites

Select the heart to save the show across matching enabled sites. Each site keeps its own episode list, watch position and reference for new episodes.

**Suppose only one site has been found.** Save the show now. If the app later identifies two more matching sites during catalogue loading, refresh, pagination or search, it adds them automatically. Only enabled sites qualify. New matches inherit the category if the saved entries agree. The app can only link shows on pages it has seen. If a match is missing, search for the show or try **Load more**.

**Upgrading from a version earlier than 1.5?** Existing favorites also gain new matches. Older versions could not distinguish a deliberate exclusion from a site that had yet to appear. Check **Sites in favorites** once after upgrading.

- Open **More → Sites in favorites** to choose individual sites. Press **Apply**. A site you explicitly uncheck stays excluded from automatic additions while the show remains saved.
- **1/3 · Add all** means one of three known matches is saved. Select it to include the others again. When all are selected, the heart can remove the group. Confirm group removal when prompted. Watch history remains.
- **Favorites → Lists and sorting → List** offers **All favorites**, **Uncategorized**, **Watching**, **Plan to watch**, **Watched**, **On hold** and **Dropped**. Use **Change category** for an individual site. The Watched category organizes your list. Mark watched episodes separately on the show page.
- Use **Sort by** to choose **Recently added** (default), **Recently watched**, **New episodes first**, **Title** or **Newest year first**.

## New episodes

The first successful check records the highest confirmed season and episode number on each saved site, taking account of already played episodes. If the first check finds season 2 episode 7, episode 8 or a later season can trigger a badge. Adding an older episode such as episode 5 will not. A new site establishes its own starting point.

Open **New episodes of your shows** on Home to focus the new episode. Selecting an Android alert opens the corresponding show. For matching sites, the app tries to send a single notification for the same season and episode. You can also use **Favorites → Lists and sorting → Shows with new episodes** when available. The poster and the shelf show how many episodes are new, as counted on the site that is furthest ahead. The **Favorites** tab shows how many shows have new episodes. The badge clears once you watch that episode or a later one. One site is enough when the others use the same season number. The show page highlights new episodes and opens at the earliest one. Removing a site from favorites clears its episode tracking.

When you save your first show, the app offers once to turn on alerts with an hourly check. You can always turn them on, change or turn them off: choose an interval in **Settings → New episodes → New episode notifications** and grant permission if asked. While alerts are enabled, **More → Mute notifications for this show** mutes the linked favorites, including matches added later. Select **Notify me about this show** to resume, or find it under **Settings → New episodes → Muted shows**. Muting leaves in-app badges available. Android can delay checks.

Android TV usually hides app notifications. While alerts are enabled, new episodes therefore also appear on the TV home screen in the **Play Next** row. A card opens the show and disappears after you watch it. A card that you remove returns only with the next episode. If the row is missing, check the home screen settings of your TV.

## Check intervals

| Setting | Default | Choices and effect |
| --- | --- | --- |
| **Catalogue refresh interval** | 1 hour | 15 or 30 minutes, 1, 2, 4 or 6 hours, or Manual. Refreshes the visible catalogue or show page and checks favorites from the main screen. |
| **New episode notifications** | Off | 15 or 30 minutes, 1, 2, 4, 6, 12 or 24 hours. Background checks for saved shows on enabled sites. |
| **Check for updates on launch** | On | Checks GitHub for a new app version, moved sites and new ad networks at opening. Manual checks remain available. |
| **Diagnostics → Daily check on Home** | On | Samples enabled sites while Home has focus. Pauses with manual catalogue refresh. |

The app loads the catalogue when you open Home. Foreground timers pause while watching or while the app is in the background. Returning from playback refreshes the episode list. For an immediate check use **Refresh** on a show page, under the source counter or in **Favorites → Lists and sorting**.

## Continue watching and History

Select a **Continue watching** card to resume after the app checks the episode. When the duration is known, the card shows the minutes left and a progress bar. After completion it can point to the next confirmed episode. If the match is uncertain, choose an episode on the show page.

Hold OK or long-press a Continue card for **Show details**, **Restart episode**, **Choose source** or **Hide from Continue watching**. A hidden show returns when you play it again. Its history, bookmarks and favorites remain intact.

On Android TV, up to five started shows also appear on the TV home screen in the **Play Next** row. A card appears after two minutes or 3% of an episode and resumes playback at once. After a finished episode it names the next one, if the app knows it. A card that you remove on the TV returns after you watch more. A show hidden from Continue watching leaves that row too.

To erase saved positions, hold OK or long-press the poster in **History**, then choose **Remove from history**. For a group, you can select **Remove from one site only**. Check the confirmation carefully. This resets positions for the selected records and preserves favorites. The regular History screen also has a separate **Remove from history** button.

## Players and quality

**Settings → Playback → Default player** sets the first choice for new playback sessions.

| Player | What to expect |
| --- | --- |
| **Media3** (default) | Built-in playback of direct streams. This gives the app the most control over quality, tracks, seeking and bookmarks. |
| **WebView** | Starts with a compatible embedded player. Sites can handle their own controls, advertisements and reporting. |
| **Installed video app** | Choose a compatible player detected by Android. It must accept the actual direct HTTPS video link. If launch fails, Turk Cinema tries the built-in players. After handoff the external player manages playback and networking. Progress, failure detection and autoplay in Turk Cinema may be unavailable. |

**While a video starts**, the countdown identifies the current attempt. Use ← or → and OK to switch to a lower quality or WebView early if offered. A tap selects the button directly. Pressing OK repeatedly without highlighting an option keeps the current attempt. A playback error can advance to the next attempt immediately.

Open **Settings → Playback → Preferred quality**.

| Choice | How it starts |
| --- | --- |
| **Standard · 720p → 480p** | Tries 720p first when available, then 480p on failure. If 480p is missing, a lower available resolution can be tried. Other available streams can still play. |
| **Auto** | Prefers a stream that can adapt during playback. |
| **Highest available** | Prefers the highest advertised resolution. |
| **Up to 1080p**, **Up to 720p**, **Up to 480p** | Prefers the best resolution at or below the limit. If every option exceeds it, the lowest available resolution can play. |
| **Data saver** | Prefers the lowest available resolution. |

**Media3 start timeout** is 30 seconds per attempt by default. Choose 5, 10, 15, 30 or 60 seconds. With both standard resolutions available, two full waits can take a minute. Site loading and finding the video take additional time.

With Media3 as the default, the app can look for a direct stream on another enabled site before falling back to WebView. It checks the same show, season and episode. A different edition, dubbing or numbering can trigger a prompt. Choose **Skip** if unsure. If the app switches sites during playback, it keeps saving progress under the show you opened. It uses local statistics on startup success, loading times and video dimensions to rank alternative sites.

Some sites first open a web player to find a stream. For TurkishTV with Kodik, wait for the play button or the Media3 hint and press OK once. A compatible stream may then open in Media3. Other videos, including some VK Video embeds, can remain in the web player.

**Settings → Playback → Ad blocking** is on by default. In compatible web players the app filters known ad requests and presses enabled skip buttons. The list of ad networks is extended from GitHub together with the update check. Recognized ads do not update the episode bookmark. While the app looks for a player on a site's page, it does not load the banners and counters of that page. Unrecognized ads and ads edited into the video may still play. Media3 never shows web player ads. If the web player fails to start, try disabling this option temporarily.

## Playback options

Open the player menu with ↑ or ↓. The available items depend on the player and video. If a web player cannot report time or completion, seeking, progress and automatic advance may be limited.

| Option | Action |
| --- | --- |
| **Quality** | Choose a Media3 resolution when there are alternatives. Adaptive streams also offer **Auto**. The label can differ from the actual frame dimensions. |
| **Fit**, **Zoom**, **Stretch** | Press OK repeatedly to cycle. Fit shows the whole picture, Zoom fills the screen by cropping, Stretch can change proportions. |
| **Player 1/…** | Cycle through available players for this episode. Multiple resolutions can belong to one player. |
| **Open in another player** | Send an available direct link to a compatible installed app for this session. |
| **Speed** | Media3 offers 0.5× to 2× in 0.25× steps. The app remembers your choice. Normal speed is 1×. |
| **Audio** | Choose between supported tracks. A unique language and track label can restore your choice. **Auto** clears it. |
| **Subtitles** | Pick a supported track or **Off**. |
| **Sleep timer** | Choose **Off**, **End of this episode**, or 15, 30, 45, 60, 90 or 120 minutes. A timed stop uses elapsed time, including pauses. It closes the player and leaves the TV on. |
| **Intro** | Save or adjust the point for skipping opening credits in later episodes. |
| **Next episode** | Advance within the current season. A manual jump keeps your current position. |

**Settings → Playback** also sets the default **Speed** and **Seek step**. Choose 5, 10 (default), 15, 30 or 60 seconds. The playback bar estimates the finish time from the speed and known duration.

## Intros and autoplay

To teach Media3 where an intro ends, use a numbered episode with a known duration and working seek controls on the original site.

1. Pause at the end of the opening credits. Press ↑ or open **Playback options**.
2. Choose **Intro → Remember intro end**. The time must be at least five seconds and no later than one third of the episode or 20 minutes, whichever comes first.
3. In a later episode of the same show, site and season, press ↓ then OK or tap **Skip intro**. The default mode is **Ask**. The prompt stays visible for up to 12 seconds.
4. In **Intro → Later episodes**, select **Off**, **Ask** or **Automatically**. Automatic skipping gives you four seconds to cancel with ↓, Back or **Cancel**. If the edition is uncertain, the app asks first. Choose **Clear marker** to forget the time.

Each marker records the time from the start of the episode. It does not recognize opening credits by sound or picture. Resuming a bookmark skips the prompt. If the opening changes, save a new marker. Intro controls are unavailable for an automatic fallback to a different site.

**Settings → Playback → Autoplay next episode** is on by default. When timing is available the last ten seconds can show a countdown. Press ↓ then OK to cancel for this episode, or ↓, ← and OK for **Watch now**. Touch users can tap the action. Without a manual choice, automatic advance requires the player to confirm the end. A sleep timer due by then takes priority.

At the last available episode the app returns to the show page. Choose another season yourself. If the site publishes another episode later, refresh the list.

## Sources and proxy

### When a site moves

The new address of a moved site is published in the Turk Cinema repository on GitHub. The app reads it during the update check and uses it for that site. An address you entered yourself is kept.

You can also set an address by hand. Open **Settings → Sites and network → Source addresses**, select the site and choose **Edit**. Enter a trusted replacement domain for the same service or its HTTPS root address. Omit the article path, credentials and query string. Each site needs a distinct domain. Choose **Save** or **Reset** to return to the default address. History and favorites use a stable site identity.

A replacement address redirects future site requests. Check who operates it before saving. The app cannot establish ownership or adapt to a completely different site design through this setting.

### Optional proxy

**Settings → Sites and network → Proxy** starts off. To configure it, choose **Proxy type** (HTTP CONNECT, HTTPS with TLS, or SOCKS5) and **Address and port**. Enter a host and port such as `proxy.example:8080`. A full proxy URL can set the type. Username, password and paths are unsupported.

**Test connection** tries GitHub through the proposed proxy without saving changes. A successful test confirms GitHub access only. Choose **Save and enable** to apply or **Disable proxy** to return to direct connections.

The proxy handles catalogue pages, artwork, episode requests, Media3 and app updates. WebView needs device support for a proxy override. If it is unavailable, web playback and some lookups stay unavailable while the proxy is on. Known direct streams may still work. External players have separate network settings.

## Storage and cache

**Settings → Storage and backup → Storage and cache** shows local usage. **Cache posters** and **Preload the next row** are on by default. The poster limit starts at 100 MB. Choose 50, 100, 200 or 500 MB. Disabling poster caching also stops preloading. Clear existing files explicitly to reclaim space.

In Lightweight mode, **Preload in Standard mode** saves your preference for later. Next row downloads resume in Standard mode if caching and preloading are both enabled.

The device caches images as well as their dimensions. Reuse depends on site cache rules, available space and a 30-day maximum age. Home and show previews can persist for up to a week, search results for up to an hour. Episode previews follow the catalogue interval with a maximum of a week in manual mode. Starting playback still requires current episode information.

Choose **Clear poster cache**, **Clear catalogue cache** or **Clear both caches**. Clearing keeps your settings, favorites, history and positions. Visible images can stay on screen. Later requests can refill the caches.

## Backup and restore

**Settings → Storage and backup → Backup and restore → Save a backup** creates an unencrypted JSON file. Keep it private. It can include show titles and links, favorites, site exclusions, viewing history, playback positions, common preferences, Simple mode, the performance mode, update checks and custom site addresses. Video files, direct stream links, cache, proxy, external player selection, intro markers and notification preferences are excluded.

1. Choose a private destination. If the TV has no system file picker, or the picker closes at once, choose **App folder**. The path is shown on screen. Copy the file elsewhere before uninstalling. Other apps with storage access on older devices may be able to read that folder.
2. On the destination device choose **Restore from a file**. Without a file picker, choose **App folder**, put `TurkCinema.json` in the displayed folder or select a dated backup created on that TV.
3. Review the counts. **Merge** keeps existing local records and settings when there is a conflict. To include custom domains choose **With sites**, check each address and confirm **Add and merge**.
4. Check your proxy, notification preferences and external player on the destination device.

Import limits are 2 MiB, 1,000 favorite entries, 1,000 history entries and 10,000 episode positions. Each site can have its own record for the same series.

## App updates

Release builds check GitHub when you open the app or return from the launcher. The automatic offer waits for Home so it does not interrupt a show. Disable **Settings → About and updates → Check for updates on launch** to stop automatic checks, including those for moved sites and ad networks. **Check for updates** works either way and reads these lists too. **Changelog** shows the installed release notes offline.

- Read **What’s new** in the selected language. Use ↑ and ↓ to scroll and ← and → to choose an action.
- **In 24 hours** defers the offer for this version. A newer version can still appear. A manual check ignores the delay.
- **Update** downloads and verifies the APK. Back can cancel the download. If Android asks, allow installation from Turk Cinema and press Back. Confirm installation in the system installer. You can revoke this permission later.

The updater verifies the checksum, package and signing certificate and requires a newer Android version code. Only release builds support in-app updates. From version 1.1 onwards, Turk Cinema starts the installer separately so the **Done** and **Open** buttons can remain visible. The final screen depends on the device firmware. Version 0.1 needs a manual update. If versions 0.2 to 0.4 block the APK on Android 9, install the current signed APK from Releases over the existing copy once. Keep your existing installation and back up before resolving any signature conflict.

## Diagnostics

**Settings → Sites and network → Diagnostics** shows the device network, proxy status, playback components and latest site results. **Refresh** checks enabled sites immediately. Each sample follows the catalogue to a show page and looks for a confirmed numbered episode. It does not play the video.

**Daily check on Home** checks one site at a time while Home is active. It can be disabled here. A sample allows up to two shows, six requests and 15 seconds. Results at 2.5 seconds or more can show as slow. An offline device keeps previous results. Check their timestamps.

**Error log** is off by default. When enabled, it keeps up to 12 recent catalogue and playback errors in memory for the session. Turning it off clears them. **Share report** opens the Android share menu. The report excludes URLs, headers, proxy addresses and watch history.

## Troubleshooting

| Symptom | What to try |
| --- | --- |
| No posters or missing titles | Check the saved source selection, reset genre and year, load more pages and open the source counter. Check Diagnostics for an access error or outdated result. |
| A favorite is missing | Choose **All favorites**, check the sites saved for the show and refresh. A newly discovered match needs a clear identity. |
| No notifications | On a TV, look at the **Play Next** row of the home screen. Check the background interval and Android permission. Verify that the site is enabled and the show is unmuted. The first check records a starting point. |
| No internet during playback | Leave the player open. The app keeps the last confirmed position, requests a fresh link on reconnect and preserves a manual pause. OK retries and Back returns to the series. |
| Web player stalls or shows ads | Check Android System WebView, proxy support and whether the site needs an explicit play action. Try another player or site. |
| Playback failed | Follow the available hints. OK retries, Back returns, ← switches player, → tries the next episode and ↑ can open an external player when available. |
| No quality, subtitles or Intro | Check the current player and whether the stream has alternative tracks or a seekable timeline. |
| An update fails | Check connectivity, available storage and Android installation permission. Verify the APK came from this project's Releases. If signatures differ, keep your data and find a build signed with the original key. |

## Privacy

Favorites, history, bookmarks, settings, recently used searches and the last playback session are stored locally. There is no Turk Cinema account or cloud sync. Catalogue providers, image and video servers receive requests. Embedded pages can load third-party content. The selected speech recognizer, external players and proxy use their own services. GitHub receives release requests without your viewing history or favorites.

To move your library, use a private backup. Uninstalling or clearing app data can remove the library. Clearing the cache from Turk Cinema preserves it.

[Back to contents](#contents) · [Русская версия](GUIDE.ru.md)
