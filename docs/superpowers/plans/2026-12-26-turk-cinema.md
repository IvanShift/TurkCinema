# Turk Cinema implementation plan

> For agentic workers, use Superpowers for parallel tasks, test-driven development and verification. The [release plan](../../../PLAN.md) defines the scope.

**Goal** — Build a bilingual TV experience that can be extended to new sites without changing application screens.

**Architecture** — A registry supplies domain adapters. They map HTML to immutable models. Common catalogue and library rules manage results and local state. Activities own navigation and playback lifecycles.

**Stack** — Android API 28+, Java 17, Android Views, OkHttp, Jsoup and Media3.

## Review focus

- Moving a numeric article to a new path should retain its identity.
- Matching numeric IDs from different domains should keep separate records.
- An outdated request must not overwrite newer results.
- Finishing the last episode must not loop to the beginning.
- Only direct media URLs can go to installed apps. A missing handler must leave the player usable.

## Task 1. Model and library

- [x] Define ModelTest cases for an article moving from /a/42-test.html to /b/42-test.html, separate sites, playback session persistence and season boundaries.
- [x] Implement Show, Details, Episode and Stream in Models.java, then save activity through Library.saveProgress. Use Show.id() and season/episode for progress keys.
- [x] Verify the cases with JUnit before integrating the UI.

## Task 2. Provider modules

- [x] Cover URL validation, catalogue parsing, episode order and trailer-only pages using short synthetic fixtures in the sources test package.
- [x] Implement Sources.sites(), catalog(source,page), search(source,query,page), details(show) and resolve(episode). Use a single registry for names, domain keys and adapters.
- [x] Compare parser tests to real HTTPS responses and capture availability separately.

## Task 3. Catalogue and navigation

- [x] Check that interleaving preserves unique shows, genre filters use exact entries, Russian search recognizes ё/е and stale responses are discarded.
- [x] Build home, search, favorites, history and detail screens. Launch PlayerActivity.open(Activity,Details,int,long) for a selected episode.
- [ ] Check remote-only transitions and focus restoration on Android TV.

## Task 4. Video

- [x] Cover seek boundaries, unsafe embedded navigation, external intents and autoplay in PlayerRulesTest.
- [x] Implement native and embedded playback, device-local progress and ACTION_VIEW for direct streams.
- [ ] Exercise pause, seek, menu, resume, unavailable players and end-of-episode behavior where supported.

## Task 5. Delivery

- [ ] Run `./gradlew testDebugUnitTest lintDebug assembleDebug`. Verify the signed APK with apksigner and install in the TV emulator.
- [ ] Review tracked files and record coverage and limitations in the README. Include GitHub Actions and provide commands for the first push.
