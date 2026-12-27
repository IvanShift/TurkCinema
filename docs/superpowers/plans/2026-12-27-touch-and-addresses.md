# Touch controls and source addresses for Turk Cinema 0.7

Keep one package and signature for Android TV and regular Android. Preserve remote-only navigation. Save a device preference for Auto, Remote or Touch. In Auto, start with the most likely input for the device and follow input changes. Make the landscape UI usable on tablets, including visible navigation and playback controls.

Keep the registered provider key and canonical show links stable. Store an optional HTTPS root per active provider and route requests through the selected address. Validate input and redirects and keep unrelated media hosts unchanged. Offer an explicit reset. A redesigned site may still require a parser update.

## Checks

- Cover mode selection, switching, settings persistence and layout sizing with unit tests.
- Exercise host validation, catalogue, search, details, poster and playback routing with deterministic fixtures. Check saved shows across address changes.
- Build and lint both variants. Run player fixtures and verify the signed APK.
- Test D-pad navigation on Android TV 9 and touch navigation on a separate Android 9 tablet. Verify the update from the released 0.6 APK and keep diagnostics outside version control.
- Count checks after separate foreground sessions. Keep automatic checks independent of catalogue timers and manual requests.
- Verify the last available episode with both Next and natural completion. Keep the current season and display a localized message instead of restarting the playlist.
