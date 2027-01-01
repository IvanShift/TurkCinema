# Turk Cinema 2.2 user guide

**English** · [Русский](GUIDE.ru.md) · [Download the latest APK](https://github.com/IvanShift/TurkCinema/releases/latest) · [Release notes](releases/)

Use the same APK on an Android TV, TV box, phone or tablet running Android 9 or later. The app uses landscape orientation. A remote with arrows, OK and Back is enough. Touch controls are also available.

**The interface starts in Russian.** Choose **Настройки → Вид и управление → Язык → English**. The language setting changes the interface and release notes. Sites supply the titles, descriptions, soundtracks and subtitles.

The guide also opens inside the app, even on a TV without a browser. Choose **Settings → About and updates → Guide → Open**. A QR code there lets you read on a phone.

## Contents

| Getting started | Shows and playback | Maintenance |
| --- | --- | --- |
| [Installation](#installation) | [Show page and seasons](#show-page-and-seasons) | [Sources and proxy](#sources-and-proxy) |
| [Remote and touch](#remote-and-touch) | [Favorites](#favorites) | [Storage and cache](#storage-and-cache) |
| [Home and Simple mode](#home-and-simple-mode) | [New episodes](#new-episodes) | [Backup and restore](#backup-and-restore) |
| [Settings](#settings) | [Check intervals](#check-intervals) | [App updates](#app-updates) |
| [Catalogue and search](#catalogue-and-search) | [Continue watching and History](#continue-watching-and-history) | [Diagnostics](#diagnostics) |
| [Poster layouts](#poster-layouts) | [Players and quality](#players-and-quality) | [Troubleshooting](#troubleshooting) |
| | [Playback options](#playback-options) | [Privacy](#privacy) |
| | [Intros and autoplay](#intros-and-autoplay) | |

## Installation

1. Open [GitHub Releases](https://github.com/IvanShift/TurkCinema/releases/latest). Under **Assets**, download `TurkCinema-<version>.apk`. The `.sha256` file contains its checksum. A friend can install the same signed APK without a signing key or GitHub account.
2. On a TV, transfer the APK by USB or another file transfer method. Open it in a file manager. If Android asks, allow installation from that app, confirm installation and revoke the permission afterwards if you wish.
3. Start **Turk Cinema**. The title of **Settings** shows the installed version. When upgrading, install over the existing copy to keep your library.
4. On Home, choose a poster in **Catalogue**, select a site if prompted and press **Play** or choose an episode. Use **Back** to return to the show.
5. Press the heart to add the show to [favorites](#favorites). The app then offers to announce its [new episodes](#new-episodes).

An internet connection is required for video. Embedded players and some episode lookups also need a working Android System WebView. The app does not download episodes for offline viewing.

## Remote and touch

**Settings → Look and controls → Control mode** starts in **Auto**. It follows the device type and switches the on-screen controls when you use the remote or touchscreen. **Remote** and **Touch** keep the chosen presentation. You can still use both input methods. **Settings → About and updates → Buttons and gestures** displays the current shortcuts.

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

The regular tabs are **Home**, **Search**, **Favorites**, **History** and **Settings**. The selected poster shows a preview above the grid. **Home** can show up to three rows above the catalogue: **Continue watching**, **New episodes of your shows** and **Favorites**. Empty rows disappear. Move between rows with ↑ and ↓ and browse each row with ← and →.

### Rows and opening screen

Open **Settings → Home screen** to customize the rows and choose where to start.

- **Layout → Rows** is the default. Select any of the three rows and choose **Move up**, **Move down**, **Hide row** or **Show row**. Hiding a row preserves its contents.
- **Layout → Classic** keeps the catalogue and the new-episode row when available. A **Continue** button replaces the row of unfinished shows. This layout has no Favorites row, and your saved shows stay on the **Favorites** tab. Returning to Rows restores your previous choices. The chapter [Favorites](#favorites) compares both layouts.
- **Open on launch** can focus the first available row (default), last watched show, catalogue, favorites or history. **Last watched show** highlights its card in Continue watching. If the card is not there, for example after you finished the last episode or hid the show, History opens instead. Video never starts by itself.
- **Continue watching on the TV home screen** controls the cards of started shows in the system **Play Next** row. It is on by default and appears only on devices with that row.

### Simple mode

It enlarges small text, increases contrast, strengthens the focus outline and removes extra buttons. Turn it on in **Settings → Look and controls → Simple mode**. It is off by default.

- **Top bar.** It keeps **Home**, **Favorites**, **Search** and **Settings**. A button on the **Favorites** tab opens History, and a similar button brings you back.
- **Home always shows rows** in the default order: **Continue watching**, **New episodes of your shows**, **Favorites**. This applies even if you have chosen the **Classic** layout. Your layout, row order and **Open on launch** choice are kept and return when you turn Simple mode off. **Settings → Home screen → Layout** says so too.
- **Hidden** are the genre and year filters, the source counter, and the lists and sorting of favorites.
- **The site is chosen for you** if every site gives the same year. The app opens the site you watched last or, if you have not watched yet, the one in favorites. If the year is missing or differs, it asks you to choose.
- **Exit needs a confirmation.** Pressing Back while the top bar of Home is selected asks before exiting.
- **Settings.** They start with **Basics**, which holds the most useful ones. The other sections are available too.

### Performance

Open **Settings → Look and controls → Performance**. **Auto** is the default. The name in parentheses shows which mode is active, for example **Auto (Standard)**. One mode applies to the whole catalogue.

At startup, **Auto** selects **Lightweight** when Android classifies the device as low on RAM or gives the app a memory limit of 128 MB or less. Other devices start in **Standard**. If Android reports low memory while the app is running, Auto switches to Lightweight until the app fully restarts. Leaving Turk Cinema for the TV home screen and coming back keeps Lightweight on.

| Feature | Standard | Lightweight |
| --- | --- | --- |
| Catalogue header | Text and a background image with gradients | Text only |
| Catalogue card corners | Rounded | Square |
| Next row preloading | After 450 ms of inactivity if caching and preloading are enabled | Off |
| Concurrent poster downloads | Up to 4 | Up to 2 |
| Poster cache in RAM | Up to 1/8 of the app memory limit, capped at 32 MiB | Up to 1/16 of the limit, capped at 12 MiB |

A manual selection takes effect immediately, stays on this device and is included in backups. Either mode works with Simple mode. Your video quality, player and disk cache limit stay the same.

## Settings

Open **Settings** in the top bar. Sections are on the left, their settings with the current values on the right. Changes are saved at once.

| Section | What it holds |
| --- | --- |
| **Basics** | Only in Simple mode. The mode itself, performance and update checks. |
| **Playback** | Default player, preferred quality, Media3 startup timeout, speed, seek step, next episode, ad blocking. |
| **New episodes** | New episode notifications, muted shows, catalogue refresh interval. |
| **Home screen** | Layout, order and visibility of the rows, the opening screen, Continue watching cards on the TV home screen. |
| **Look and controls** | Simple mode, catalogue layout, performance, language, control mode. |
| **Sites and network** | Sources, site addresses, proxy, diagnostics. |
| **Storage and backup** | Poster and catalogue cache, backup and restore. |
| **About and updates** | Guide, buttons and gestures, update checks, change log. |

Three settings are worth a look after installation:

1. **Sites and network → Select sources.** Keep the sites that you use. The others will not slow down the catalogue.
2. **New episodes → New episode notifications.** Background checks are off by default.
3. **Home screen → Layout.** Choose which rows appear above the catalogue.

## Catalogue and search

**Catalogue** lists the shows returned by the selected sites, including older series. You will find it on Home below your rows.

### Sites

Choose **All sources** above the grid or **Settings → Sites and network → Select sources** to change the saved selection. Check at least one site, choose **Apply** or press Back to discard. The selection affects Home, Search and episode checks. Disabling a site leaves its history and saved shows on the device.

| Source | Default domain | How to find shows |
| --- | --- | --- |
| TurokTV | `turoktv.com` | A single listing is searched locally. Older episodes can require verification. |
| RuTurkSerial | `ruturkserial.net` | Listing pages are searched locally. Load more to extend the search. |
| TurSerial | `turserial.ru` | The site handles search requests. |
| TurkishTV | `turkishtv.cc` | The site handles search requests. Some players require a separate start action. |

HD TurkSerial is retired from the catalogue. Entries saved from it stay in favorites and History.

### Buttons above the grid

- **Sources 3/4** means three of four selected sites responded successfully. Open the counter for individual status, a temporary view of one source or **Refresh**. The separate source selector changes the saved selection.
- **Genre** and **Year** search the loaded pages. Shows without this information are hidden by the filter. Once you open such a show, the app remembers what was missing. Choose **All genres** and **All years** to clear the filters.
- **Load more** requests another page where available and keeps the filters. **Refresh** checks the first page again. **Try again** retries after a failure. If a site is unreachable, **Saved catalogue** appears instead of an empty grid: the pages left from last time, up to a week old.

### One poster for several sites

**Sites · 3** under a poster means three matching sources are known. Translations, original titles and years help match shows. Conflicting versions or uncertain remakes may appear separately.

- Matches from the catalogue, searches, previously opened shows, history and favorites count toward a visible title. Unrelated search results stay out of Home.
- Filters apply to both the caption under the poster and the list of sites on the show page.
- Up to 160 pages per site can be remembered for seven days. For a site that disallows caching responses, only navigation links between matching pages from your search are remembered. Clearing the catalogue cache removes these records and keeps history and favorites.

### Search

Open **Search** and type with the on-screen keyboard. Select a suggestion or press **Search**. Switch between Russian and Latin letters, including Turkish characters. Use **Space**, **Backspace** and **Clear** to edit.

Local suggestions use loaded pages, favorites and history. Longer titles allow a small typo. Original names and actors are searchable when provided by the site. For an actor, enter at least three characters.

**Recent searches → Clear history** clears up to ten recent searches and keeps viewing history. Site addresses and proxy entries stay out of this list.

**Voice** appears if Android has a compatible speech recognizer. Review and edit the transcript before submitting it. The recognition service may use the network.

## Poster layouts

**Settings → Look and controls → Catalogue layout** applies to the grids in Home, Search, Favorites and History. Cards always use the large size.

| Layout | Effect |
| --- | --- |
| **Mixed row** (default) | Portrait covers take one slot, landscape covers take two. Feed order is preserved. |
| **Separate rows** | Portrait and landscape rows alternate, preserving order within each group. |
| **Uniform width** | Every card is the same width. Landscape covers leave room for text. |
| **Dense grid** | Narrower slots fit more titles per row while keeping mixed widths. |

The shape of the picture sets the width of its card. Until the picture is loaded, the app goes by other posters of the same site, so you may see margins around it. They disappear the next time the list opens. The app remembers the size of the latest 512 posters.

## Show page and seasons

Choose a site on a grouped poster to see its episodes. **Synopsis** opens the full description when available. Select a season, then an episode. If a site numbers all episodes in one sequence, they appear as Season 1.

A question mark next to a number means that the episode is not confirmed yet: the app checks the link when you open it. **Refresh** loads a fresh list. If that fails, the previous list stays and a message says so.

- **Play**, **Watch new**, **Continue** or **Replay** shows which episode the main button will open.
- A started episode shows a progress bar and the minutes left. The others say **Watched** or **New**. Episodes started before version 2.0 can show the stop time instead until you play them again.
- **Sites · …** tells how many sites list the show and opens it on another one. It also offers a search. With a single known site, **Find on other sites** takes its place.
- Hold OK on a confirmed episode, or open **More → Mark an episode as watched**. **Mark this season as watched** covers the currently available numbered episodes of that season. Confirmation clears the selected playback positions.
- **Watched** appears once the player reaches the very end of an episode. If you leave during the credits or start the next episode yourself, the progress bar stays. You can mark such an episode by hand.
- If **More → Resume from …** appears, confirm to use the saved position of the matching episode on another site. Check the timing because edits, dubbing and episode numbering can differ.

## Favorites

Favorites are the shows you follow. Only for them does the app count new episodes, show them on Home and, if you allow it, check in the background.

### Add and remove a show

Open the show page and press the button with the heart. If several sites list the show, it is saved from all the enabled ones at once. The label tells what is already saved.

| Button label | What is saved | What a press does |
| --- | --- | --- |
| **♡ Add to favorites** | Nothing. One site is known. | Saves the show. |
| **♡ Add all to favorites (3)** | Nothing. Three sites are known. | Saves the show from all three. |
| **♥ 1/3 · Add all** | One site of three. | Adds the others, including those you excluded. |
| **♥ In favorites** | The only known site. | Removes the show at once, without a question. |
| **♥ In favorites (3)** | All three sites. | Asks first, then removes the show from every site. |

Posters of saved shows carry a heart in the catalogue, Search and History.

Removing a show keeps its history and watch positions but clears its episode tracking. If you save it again, counting starts from the episodes that are already out.

### One show on several sites

Each site keeps its own episode list, watch position and starting point for new episodes. On screen it is still one show.

**New sites are added automatically.** Suppose only one site listed the show when you saved it. If the app later clearly recognizes it on two more enabled sites during catalogue loading, refresh, pagination or search, it adds them to favorites. New matches inherit the category if the saved entries agree. The app can only link shows on pages it has seen. If a match is missing, search for the show or try **Load more**.

**You can leave a site out.** Open **More → Sites in favorites**, uncheck it and press **Apply**. The site stays excluded from automatic additions while the show remains saved. Bring it back in the same place or with **Add all**.

**If you upgraded from a version earlier than 1.5,** check **Sites in favorites** once. Older versions did not remember which sites you had unchecked.

![Sites in favorites](assets/en-favorites.jpg)

### Where favorites appear

Home shows favorites differently depending on **Settings → Home screen → Layout**.

| What is shown | Rows | Classic | Simple mode |
| --- | --- | --- | --- |
| **Favorites** tab with every saved show | Yes | Yes | Yes |
| **Favorites** row on Home | Yes, can be hidden or moved | No | Yes |
| **New episodes of your shows** row | Yes, can be hidden or moved | Yes | Yes |
| Unfinished shows | **Continue watching** row | **Continue** button | **Continue watching** row |

Empty rows are hidden, so the row of new episodes appears only when there are some. A TV screen usually fits two rows. Press ↓ to reach the third.

**Rows** layout:

![Home with rows](assets/en-rows.jpg)

**Classic** layout:

![Home in the Classic layout](assets/en-classic.jpg)

### Lists and sorting

Open the **Favorites** tab and choose **Lists and sorting**.

- **List** keeps one category on the tab: **Uncategorized**, **Watching**, **Plan to watch**, **Watched**, **On hold** or **Dropped**. **All favorites** brings back the full list.
- **Sort by** offers **Recently added** (default), **Recently watched**, **New episodes first**, **Title** and **Newest year first**.
- **Shows with new episodes** appears when there are any. Select a show to go to its new episode.
- **Change category** sets the category of a show on a particular site. The show page has the same command under **More → Change category**.
- **Refresh** checks every saved show for new episodes right away. The button says **Checking episodes…** until the check ends.

New shows start as **Uncategorized**. The app never changes a category by itself, even after you finish a show. The Watched category only organizes your list. Mark watched episodes on the show page.

The chosen list and sorting affect only the tab. The row on Home and the checks for new episodes cover all favorites, including those on hold and dropped. To hear no more about such a show, mute its notifications or remove it from favorites.

Simple mode has no lists, and its tab shows all favorites. The **History** button takes the place of this menu.

### Moving to another device

A backup contains favorites, categories, excluded sites and the starting points for new episodes. Notification settings are not included, so turn them on again on the new device.

## New episodes

The app follows the shows in your favorites on enabled sites. The marks inside the app always work. Notifications and cards on the TV home screen are turned on separately.

### What counts as new

When you save a show, the app remembers the latest episode that is out. This is the starting point. An episode is new if its number is higher than the starting point and higher than the last episode you started.

Suppose you saved a show when seven episodes of season 2 were out.

| What happened | What the app shows |
| --- | --- |
| You have not seen episodes 4–7. | No mark. They were out before you saved the show. |
| Episode 8 is out. | **New episode** |
| Episodes 8, 9 and 10 are out. | **New episodes · 3**, and **S2 · E8–10** in the row on Home |
| You started episode 8. | **New episodes · 2** |
| You went straight to episode 10. | The mark disappears, for episodes 8 and 9 too. |
| The site added a missing episode 5. | No mark. |
| Season 3 began. | **New episode** with the number of the latest episode of that season. |

- Episodes with a question mark do not count until their number is confirmed.
- If a web player does not report the playback time, the mark can stay. Then mark the episode yourself: hold OK on it or choose **More → Mark an episode as watched**.
- Episodes you have watched do not become new again after you remove the show from History.

**If a show is saved from several sites,** their episodes are not added up. The app counts on the site that is furthest ahead, from the earliest starting point. Watching on one site counts for the others. This needs the same season number on both.

### Where new episodes appear

- **Favorites tab.** The number next to its name tells how many shows have new episodes.
- **New episodes of your shows on Home.** A card names the episodes and the site. It opens the earliest new episode, so the later ones are not spoiled.
- **Poster.** In the catalogue, Search, Favorites and History it carries **New episode** or **New episodes · 3**. Simple mode uses a shorter label: **New · 3**.
- **Show page.** New episodes are highlighted and labelled **New**. If the next episode in order is new, the main button says **Watch new**.
- **Favorites menu.** Open **Favorites → Lists and sorting → Shows with new episodes**.
- **Android TV home screen** and **Android notifications.** They appear if background checks are on.

![Favorites tab with new episodes](assets/en-library.jpg)

### Turn on notifications

When you save your first show, the app offers once to turn on notifications with an hourly check. Later you can turn them on, change or turn them off in Settings.

1. Open **Settings → New episodes → New episode notifications**.
2. Choose an interval: 15 or 30 minutes, 1, 2, 4, 6, 12 or 24 hours. **Off** stops background checks.
3. Grant the notification permission if Android asks. After a refusal the setting can say **Notifications blocked**. Then allow them in Android settings and choose the interval again.

Selecting a notification opens the show page at the new episode. The app announces an episode number once, even if several sites release it.

![New episodes section of Settings](assets/en-alerts.jpg)

### TV home screen

Android TV usually hides app notifications. While notifications are on, new episodes therefore appear on the TV home screen in the **Play Next** row.

- A card opens the show and disappears once you start the new episode.
- If the row already has the show as a started one, there is no second card. The first one mentions the new episodes.
- A card that you remove returns only with the next episode.
- The row holds up to ten shows with new episodes.

If the row is missing, check the home screen settings of your TV. Some firmware turns it off or lacks it.

### Mute one show

Open the show page and choose **More → Mute notifications for this show**. The command is visible while notifications are on and covers every saved site. Sites added later are muted too. The marks inside the app keep working.

To undo this, choose **Notify me about this show** in the same menu or find the show under **Settings → New episodes → Muted shows**.

### Why a notification may be missing

- **The app was open.** Then it finds the episodes itself and shows the marks on screen without an Android notification.
- **The check has not run yet.** Android picks the moment and can delay it to save power or until there is a network.
- **The app was force-stopped.** Android removes its schedule. Open Turk Cinema to resume the checks.
- **It was the first check of the show.** It only records the starting point.
- **The site is turned off** in **Settings → Sites and network → Select sources** or does not respond.
- **The show is muted** or Android blocks the notifications.
- **This episode number was announced before,** for example for another site.

## Check intervals

Two independent settings in **Settings → New episodes** look for new episodes. The first works while the app is on screen, the second while it is closed.

| | Catalogue refresh interval | New episode notifications |
| --- | --- | --- |
| Default | 1 hour | Off |
| Choices | 15 or 30 minutes, 1, 2, 4 or 6 hours, Manual | 15 or 30 minutes, 1, 2, 4, 6, 12 or 24 hours, Off |
| When it works | The app is open | The app is closed or in the background and there is a network |
| What it checks | On the tabs of the app, the catalogue and all favorites. On a show page, only that show. | Favorites on enabled sites, except muted shows |
| What you see | Marks, the row of new episodes, a fresh catalogue | The same, and a notification or a card on the TV home screen |

At launch the app loads the catalogue and checks favorites. Then it repeats the check at the chosen interval. Shows are checked one at a time, so with many favorites the marks appear gradually. The check pauses while you watch or while the app is in the background and continues when you return. If it came due in the meantime, it starts at once.

**With Manual,** the catalogue still loads at launch, but favorites are not checked by themselves. New episodes are found when you open a show page or choose **Refresh**. Background notifications do not depend on this setting.

**To check right now,** choose **Refresh**:

- in **Favorites → Lists and sorting** for all favorites;
- under the source counter above the catalogue for the catalogue and all favorites;
- on a show page for that show.

### Other checks

| Setting | Default | What it does |
| --- | --- | --- |
| **About and updates → Check for updates on launch** | On | Checks GitHub for a new app version, moved sites and new ad networks at opening. Manual checks remain available. |
| **Sites and network → Diagnostics → Daily check on Home** | On | Samples enabled sites while Home has focus. Pauses with manual catalogue refresh. |

## Continue watching and History

### Continue watching row

Select a card in the **Continue watching** row and the episode starts where you left off. When the duration is known, the card shows the minutes left and a progress bar.

After you finish an episode, the card names the next one, for example **Up next · S1 · E15**. If the app is not sure of the next number, it says **Check available episodes** instead. Then the show page opens and you choose the episode there.

Hold OK or long-press a Continue card for **Show details**, **Restart episode**, **Choose source** or **Hide from Continue watching**. A hidden show returns when you play it again. Its history, bookmarks and favorites remain intact.

### TV home screen

On Android TV, up to five started shows also appear on the TV home screen in the **Play Next** row. A card appears after two minutes or 3% of an episode and resumes playback at once. After a finished episode it names the next one, if the app knows it. A card that you remove on the TV returns after you watch more. A show hidden from Continue watching leaves that row too. Turn these cards off in **Settings → Home screen → Continue watching on the TV home screen**.

### History

The **History** tab lists every show you have played, latest first. In Simple mode it opens from **Favorites**.

To erase saved positions, hold OK or long-press a poster, then choose **Remove from history**. For a group, you can select **Remove from one site only**. Check the confirmation carefully. This resets positions for the selected records and preserves favorites. The regular History screen also has a separate **Remove from history** button.

## Players and quality

**Settings → Playback → Default player** sets the first choice for new playback sessions.

| Player | What to expect |
| --- | --- |
| **Media3** (default) | Built-in playback of direct streams. This gives the app the most control over quality, tracks, seeking and bookmarks. |
| **WebView** | Starts with a compatible embedded player. Sites can handle their own controls, advertisements and reporting. |
| **Installed video app** | Choose a compatible player detected by Android. It must accept the actual direct HTTPS video link. If launch fails, Turk Cinema tries the built-in players. After handoff the external player manages playback and networking. Progress, failure detection and autoplay in Turk Cinema may be unavailable. |

**While a video starts**, the countdown identifies the current attempt. Use ← or → and OK to switch to a lower quality or WebView early if offered. A tap selects the button directly. If you do not choose a button, the wait continues. After an error the app moves to the next option at once, without waiting for the countdown.

Open **Settings → Playback → Preferred quality**.

| Choice | How it starts |
| --- | --- |
| **Standard · 720p → 480p** | Tries 720p first when available, then 480p on failure. If neither exists, the app takes another available resolution. |
| **Auto** | Prefers a stream that can adapt during playback. |
| **Highest available** | Prefers the highest advertised resolution. |
| **Up to 1080p**, **Up to 720p**, **Up to 480p** | Prefers the best resolution at or below the limit. If every option exceeds it, the lowest one plays. |
| **Data saver** | Prefers the lowest available resolution. |

**Media3 start timeout** is 30 seconds per attempt by default. Choose 5, 10, 15, 30 or 60 seconds. With both standard resolutions available, two full waits can take a minute. Site loading and finding the video take additional time.

With Media3 as the default, the app looks for a direct stream of the same episode on other enabled sites before falling back to WebView. It checks the show, season and episode number. If the edition, dubbing or numbering may differ, it asks whether to play the episode it found. Choose **Skip** if unsure.

The watch position is always saved for the site whose page you opened. The app first tries the site whose videos have started most reliably and quickly on this device.

Some sites first open a web player to find a stream. For TurkishTV with Kodik, wait for the play button or the Media3 hint and press OK once. A compatible stream may then open in Media3. Other videos, including some VK Video embeds, can remain in the web player.

**Settings → Playback → Ad blocking** is on by default. In compatible web players the app filters known ad requests and presses enabled skip buttons. The list of ad networks is extended from GitHub together with the update check. Recognized ads do not update the episode bookmark. While the app looks for a player on a site's page, it does not load the banners and counters of that page. Unrecognized ads and ads edited into the video may still play. Media3 never shows web player ads. If the web player fails to start, try disabling this option temporarily.

## Playback options

Open the player menu with ↑ or ↓. The available items depend on the player and video. If a web player cannot report time or completion, seeking, progress and automatic advance may be limited.

| Option | Action |
| --- | --- |
| **Quality** | Choose a Media3 resolution when there are alternatives. Adaptive streams also offer **Auto**. The label can differ from the actual frame dimensions. |
| **Fit**, **Zoom**, **Stretch** | Press OK repeatedly to cycle. Fit shows the whole picture, Zoom fills the screen by cropping, Stretch can change proportions. |
| **Player 1/…** | Cycle through the players that the site offers for this episode. Quality is chosen separately. |
| **Open in another player** | Send an available direct link to a compatible installed app for this session. |
| **Speed** | Media3 offers 0.5× to 2× in 0.25× steps. The app remembers your choice. Normal speed is 1×. |
| **Audio** | Choose between supported tracks. The app remembers the choice and applies it to later episodes that have exactly one track with the same language and name. **Auto** clears it. |
| **Subtitles** | Pick a supported track or **Off**. |
| **Sleep timer** | Choose **Off**, **End of this episode**, or 15, 30, 45, 60, 90 or 120 minutes. A timed stop uses elapsed time, including pauses. It closes the player and leaves the TV on. |
| **Intro** | Save or adjust the point for skipping opening credits in later episodes. |
| **Next episode** | Advance within the current season. A manual jump keeps your current position. |

**Settings → Playback** also sets the default **Speed** and **Seek step**. Choose 5, 10 (default), 15, 30 or 60 seconds. When the duration is known, the playback bar shows when the episode will end at the chosen speed.

## Intros and autoplay

To teach Media3 where an intro ends, use a numbered episode with a known duration and working seek controls on the original site.

1. Pause at the end of the opening credits. Press ↑ or open **Playback options**.
2. Choose **Intro → Remember intro end**. The time must be at least five seconds and no later than one third of the episode or 20 minutes, whichever comes first.
3. In a later episode of the same show, site and season, press ↓ then OK or tap **Skip intro**. The default mode is **Ask**. The prompt stays visible for up to 12 seconds.
4. In **Intro → Later episodes**, select **Off**, **Ask** or **Automatically**. Automatic skipping gives you four seconds to cancel with ↓, Back or **Cancel**. If the episode comes from a different player or edition, the app asks first, even in automatic mode. Choose **Clear marker** to forget the time.

Each marker records the time from the start of the episode. It does not recognize opening credits by sound or picture. Resuming a bookmark skips the prompt. If the opening changes, save a new marker. Intro controls are unavailable for an automatic fallback to a different site.

**Settings → Playback → Autoplay next episode** is on by default. When timing is available the last ten seconds can show a countdown. Press ↓ then OK to cancel for this episode, or ↓, ← and OK for **Watch now**. Touch users can tap the action. Without a manual choice, automatic advance requires the player to confirm the end. A sleep timer due by then takes priority.

At the last available episode the app returns to the show page. Choose another season yourself. If the site publishes another episode later, refresh the list.

## Sources and proxy

### When a site moves

The new address of a moved site is published in the Turk Cinema repository on GitHub. The app reads it during the update check and uses it from then on. You do not need to do anything. If you entered an address yourself, the app uses yours.

You can also set an address by hand. Open **Settings → Sites and network → Source addresses**, select the site and choose **Edit**. Enter a trusted replacement domain for the same service or its HTTPS root address. Omit the article path, credentials and query string. Each site needs a distinct domain. Choose **Save** or **Reset** to return to the default address. History and favorites stay in place.

A replacement address redirects future site requests. Check who operates it before saving. The app cannot establish ownership or adapt to a completely different site design through this setting.

### Optional proxy

**Settings → Sites and network → Proxy** starts off. To configure it, choose **Proxy type** (HTTP CONNECT, HTTPS with TLS, or SOCKS5) and **Address and port**. Enter a host and port such as `proxy.example:8080`. A full proxy URL can set the type. Username, password and paths are unsupported.

**Test connection** tries GitHub through the proposed proxy without saving changes. A successful test confirms GitHub access only. Choose **Save and enable** to apply or **Disable proxy** to return to direct connections.

The proxy handles catalogue pages, artwork, episode requests, Media3 and app updates. WebView needs device support for a proxy override. If it is unavailable, web playback and some lookups stay unavailable while the proxy is on. Known direct streams may still work. External players have separate network settings.

## Storage and cache

**Settings → Storage and backup → Storage and cache** shows local usage. **Cache posters** and **Preload the next row** are on by default. The poster limit starts at 100 MB. Choose 50, 100, 200 or 500 MB. Disabling poster caching also stops preloading. Clear existing files explicitly to reclaim space.

Lightweight mode does not preload, and the setting is called **Preload in Standard mode**. Your choice takes effect once Standard mode is on.

The device caches images as well as their dimensions. Reuse depends on site cache rules, available space and a 30-day maximum age. Home and show previews can persist for up to a week, search results for up to an hour. While a show page loads, the app shows the previous list of episodes if it is not older than the catalogue refresh interval. With Manual, a list up to a week old will do. Episode data is always requested again before a video starts.

Choose **Clear poster cache**, **Clear catalogue cache** or **Clear both caches**. Clearing keeps your settings, favorites, history and positions. Visible images can stay on screen. Later requests can refill the caches.

## Backup and restore

**Settings → Storage and backup → Backup and restore → Save a backup** creates an unencrypted JSON file. Keep it private. It can include show titles and links, favorites, site exclusions, viewing history, playback positions, common preferences, Simple mode, the performance mode, update checks and custom site addresses. Video files, direct stream links, cache, proxy, external player selection, intro markers and notification preferences are excluded.

1. Choose a private destination. If the TV has no system file picker, or the picker closes at once, choose **App folder**. The path is shown on screen. Copy the file elsewhere before uninstalling. Other apps with storage access on older devices may be able to read that folder.
2. On the destination device choose **Restore from a file**. Without a file picker, choose **App folder**, put `TurkCinema.json` in the displayed folder or select a dated backup created on that TV.
3. Review the counts. **Merge** adds from the file what the device does not have. If a show from the same site or a setting is already there, the copy on the device stays, even if the one in the file is newer. To include custom domains choose **With sites**, check each address and confirm **Add and merge**.
4. Check your proxy, notification preferences and external player on the destination device.

Import limits are 2 MiB, 1,000 favorite entries, 1,000 history entries and 10,000 episode positions. Each site can have its own record for the same series.

## App updates

Release builds check GitHub when you open the app or return from the launcher. The automatic offer waits for Home so it does not interrupt a show. Disable **Settings → About and updates → Check for updates on launch** to stop automatic checks, including those for moved sites and ad networks. **Check for updates** works either way and reads these lists too. **Changelog** shows the installed release notes offline.

- Read **What’s new** in the selected language. Use ↑ and ↓ to scroll and ← and → to choose an action.
- **In 24 hours** defers the offer for this version. A newer version can still appear. A manual check ignores the delay.
- **Update** downloads and verifies the APK. Back can cancel the download. If Android asks, allow installation from Turk Cinema and press Back. Confirm installation in the system installer. You can revoke this permission later.

The app checks the checksum, package, signing certificate and number of the new version. If anything does not match, the installation does not start.

Very old versions, up to 0.4, may fail to update by themselves. Then install the new APK from Releases over the old copy once. If Android reports a signature conflict, do not remove the app before you save a backup.

### Where the downloaded update is stored

The file goes to the private cache of the app: `/data/data/app.turkcinema/cache/updates/TurkCinema.apk`. It is not in Downloads, and a file manager without root access does not show this folder.

- **Space.** There is only one file, currently about 13 MB. The next update replaces it. If you cancel the download or it fails, the downloaded part is deleted at once.
- **Removal.** At launch the app deletes the file if it is more than a day old. It stays right after the installation because the system installer may still be reading it.
- **Removing it sooner.** In the Android settings choose **Apps → Turk Cinema → Clear cache**. History, favorites and settings stay. Do not choose **Clear data** or **Clear storage**: that deletes them too. The buttons in [Storage and cache](#storage-and-cache) do not touch this file.

To move the app to another device, download the APK from the [latest release page](https://github.com/IvanShift/TurkCinema/releases/latest).

## Diagnostics

**Settings → Sites and network → Diagnostics** shows the device network, proxy status, playback components and latest site results. **Refresh** checks enabled sites immediately. Each sample follows the catalogue to a show page and looks for a confirmed numbered episode. It does not play the video.

**Daily check on Home** checks one site at a time while Home is active. It can be disabled here. A sample allows up to two shows, six requests and 15 seconds. Results at 2.5 seconds or more can show as slow. An offline device keeps previous results. Check their timestamps.

**Error log** is off by default. When enabled, it keeps up to 12 recent catalogue and playback errors in memory for the session. Turning it off clears them. **Share report** opens the Android share menu. The report excludes URLs, headers, proxy addresses and watch history.

## Troubleshooting

| Symptom | What to try |
| --- | --- |
| No posters or missing titles | Check the saved source selection, reset genre and year, load more pages and open the source counter. Check Diagnostics for an access error or outdated result. |
| A favorite is missing | Choose **Lists and sorting → List → All favorites**. Check the sites saved for the show. A newly discovered match needs a clear identity. |
| Home has no row of favorites or new episodes | The row of new episodes appears only when there are some. Press ↓, as the row can be lower. Check **Settings → Home screen**: the row may be hidden, and the Classic layout has no Favorites row. |
| An episode is out but has no mark | Choose **Favorites → Lists and sorting → Refresh**. Make sure that the show is in favorites, its site is enabled and the episode has a confirmed number. Episodes that were out before you saved the show are not marked. |
| The new episode mark stays | Start that episode, or hold OK on it to mark it as watched. If sites number seasons differently, watching on one does not count for the other. |
| No notifications | On a TV, look at the **Play Next** row of the home screen. The chapter [New episodes](#new-episodes) lists the other reasons. |
| No internet during playback | Leave the player open. The app keeps the last confirmed position, requests a fresh link on reconnect and preserves a manual pause. OK retries and Back returns to the series. |
| Web player stalls or shows ads | Check Android System WebView, proxy support and whether the site needs an explicit play action. Try another player or site. |
| Playback failed | Follow the available hints. OK retries, Back returns, ← switches player, → tries the next episode and ↑ can open an external player when available. |
| No quality, subtitles or Intro | Check the current player and whether the stream has alternative tracks or a seekable timeline. |
| An update fails | Check connectivity, available storage and Android installation permission. Verify the APK came from this project's Releases. If signatures differ, keep your data and find a build signed with the original key. |

## Privacy

Favorites, history, bookmarks, settings, recently used searches and the last playback session are stored locally. There is no Turk Cinema account or cloud sync. Catalogue providers, image and video servers receive requests. Embedded pages can load third-party content. The selected speech recognizer, external players and proxy use their own services. GitHub receives release requests without your viewing history or favorites.

To move your library, use a private backup. Uninstalling or clearing app data can remove the library. Clearing the cache from Turk Cinema preserves it.

[Back to contents](#contents) · [Русская версия](GUIDE.ru.md)
