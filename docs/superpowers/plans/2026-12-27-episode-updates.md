# Episode updates for Turk Cinema 0.6

**Goal** — Surface new episodes of favorite shows without interrupting playback.

**Architecture** — Keep a local record of the highest confirmed episode per favorite. Refresh visible screens with a shared foreground clock. Existing adapters own episode parsing and transport. The home row and poster badges read the same local state.

**Tech stack** — Java 17, Android TV API 28+, Android views, OkHttp and JUnit.

## Behavior

Refresh the first catalogue page and check selected favorites while browsing. Default to one hour. Offer 15 or 30 minutes, 1, 2, 4 or 6 hours and manual mode. Catch up after a long absence. Keep loaded pages, filters, focus and usable results on failure. Fetch a fresh episode list when returning from the player and on demand. Show a new episode until the viewer starts that episode or a later one. On first observation, establish a baseline without marking an entire library as new. Preserve settings, history and favorites across updates. Keep all UI navigable by D-pad in both languages.

## Implementation and checks

- [x] Test and implement episode ordering, first observation, late responses, season changes, removal and actual playback in the library. Ignore tentative entries and failed results.
- [x] Test the refresh interval, overdue checks, page merges and failures. Use a lifecycle-aware schedule. Limit concurrent favorite requests and skip disabled sources.
- [x] Add a home row and green poster badges. Preserve selection when the row arrives, changes or disappears. Verify D-pad access, new episode selection and empty states.
- [x] Add a manual detail refresh and refresh after playback. Preserve selected season and grid position on ordinary refreshes. Keep a usable list if a request fails.
- [x] Rename the pagination button, localize all labels and bundle bilingual notes for code 8, version 0.6.
- [x] Run both Gradle variants, lint, web fixtures and Android TV 9 remote tests. Simulate a newly published episode in an isolated fixture. Verify the signed release build independently.
- [x] Review the changes. Check that interrupted favorite scans catch up, retry targets the correct page and a redirected refresh cannot replace the current playlist with a different show.

## Release procedure

Publish the checked commit and annotated tag. Verify GitHub jobs, release files, certificate, checksum and upgrade from 0.5.
