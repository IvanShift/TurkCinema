# Adding a catalogue source

[Русский](SOURCES.ru.md) · [Turk Cinema](../README.md)

A source supplies show cards, details and episodes. One source may use several video providers, and several sources may share a player. Register the catalogue once. The source picker, address editor, refresh, diagnostics and search all use the same list.

If an existing site moved and kept its page layout, use **Settings → Sites and network → Source addresses**. A different layout requires an adapter change. A site outside the registry needs a new app build.

## 1. Choose the adapter

The package is [app.turkcinema.sources](../app/src/main/java/app/turkcinema/sources). The app calls [Sources](../app/src/main/java/app/turkcinema/sources/Sources.java) on worker threads. The facade routes each request to a [SourceAdapter](../app/src/main/java/app/turkcinema/sources/SourceAdapter.java).

| Site structure | Starting point |
| --- | --- |
| Standard DataLife Engine (DLE) | Use [DleSite](../app/src/main/java/app/turkcinema/sources/DleSite.java) directly. Check links, metadata and the episode list against a fixture. |
| DLE with custom selectors, page paths or search | Extend `DleSite`. [TurSerial](../app/src/main/java/app/turkcinema/sources/TurSerial.java) shows small overrides. |
| DLE with a different episode layout | Override `episodes`. See [RuTurkSerial](../app/src/main/java/app/turkcinema/sources/RuTurkSerial.java) for multiple versions grouped under one episode number. |
| Different markup family | Implement `SourceAdapter`. Retain the supplied `SiteAddress` object and return it from `address()`. |

Adapters are shared. Keep per-request documents, lists and selections local to the call. Never store an activity, a user's selection or a mutable playlist in the adapter.

## 2. Register the permanent key

Add one entry to `BUILT_IN` in [SourceRegistry.java](../app/src/main/java/app/turkcinema/sources/SourceRegistry.java). This example uses a reserved documentation domain. Replace it with the provider's verified domain before release.

```java
new Site("series.example.org", "Example", DleSite::new)
```

The first argument is the permanent key and initial hostname. Use the lowercase domain without `www.`, scheme, path or port. The second is the display name. The last required argument is the adapter factory. Declaration order determines menu order and resolves conflicting mirror assignments. Keep the original key when a site moves. Changing it would separate existing favorites and watch positions from the new records.

Optional flags follow the factory. Combine them only when supported by the site.

| Flag | Effect |
| --- | --- |
| No flags | Paged catalogue, remote search, portrait hint and normal year matching. |
| `SINGLE_PAGE` | The standard catalogue loader skips later pages. Combine with `LOCAL_SEARCH` for a single-page site without a usable search form. |
| `LOCAL_SEARCH` | Search loads the corresponding catalogue page. The app filters the results. This route still needs network access for uncached listings. |
| `WIDE_POSTERS` | Initial hint for landscape artwork. Measured dimensions take priority. |
| `CATEGORY_YEAR` | Catalogue years can describe activity. Grouping treats them more cautiously than a premiere date. |
| `RETIRED` | Hide from catalogue, search and configuration. Keep the label, original address and adapter for existing library entries. |

`Sources.sites()` exposes active providers. `Sources.known(key)` also recognizes retired providers. A custom host is a network destination and never becomes a new provider key.

### Move a site without a release

Apps from 2.1 on read [lists/sites.json](../lists/sites.json) from the `main` branch during the update check. A change takes effect once it is on that branch. No new version is needed.

| Field | Contents |
| --- | --- |
| `addresses` | The new address of a site. The permanent key from `SourceRegistry` is on the left, the domain on the right: `"turoktv.com": "turoktv.example"`. |
| `adNetworks` | Ad network domains, including subdomains. Their requests are blocked under the usual ad paths. |
| `adEndpoints` | Exact ad requests written as `domain/path`. |
| `pageBanners` | Exact domains of banners and counters on site pages. List subdomains separately, `www.` included. |

The lists extend the built-in rules and never cancel them. Write domains in lower case without a protocol. An invalid entry is skipped and the others still apply. Keep `format` as it is, because the app ignores a file with an unknown format. `SiteListsTest` checks that the file has no entry the app would drop. Run it before the change reaches `main`.

Publish an address only when you are sure the new domain belongs to the same site. Every installed app will contact it.

## 3. Handle a custom layout

For a DLE site with its own link selector, create `ExampleSite.java` next to the other adapters and register `ExampleSite::new` in place of `DleSite::new`.

```java
package app.turkcinema.sources;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

final class ExampleSite extends DleSite {
    ExampleSite(SiteAddress address) { super(address); }

    @Override String links(Document doc) { return "article a.show[href]"; }

    @Override boolean accepts(Element link, String path) {
        return path.startsWith("/shows/") && super.accepts(link, path);
    }
}
```

- `links` chooses cards. `accepts` excludes news, cast pages, individual episodes and unrelated URLs. The base DLE matcher expects a numbered article such as `/shows/18-demo.html`.
- `paginationRoot` changes the path for subsequent pages. `searchPage` sets remote search parameters. Use the configured `domain()` for links.
- Reuse the metadata helpers for title, year, genres, poster and description. Preserve the original title and cast where supplied. The app uses original titles and years to distinguish translated titles and remakes.
- Return episodes with the site's actual positive season and episode numbers. Group alternate versions under the same episode. Omit trailers and previews. Leave an unavailable list empty. Confirm the exact episode before playback if its listing was provisional.

## 4. Keep addresses and requests consistent

[SiteAddress](../app/src/main/java/app/turkcinema/sources/SiteAddress.java) separates `source` (permanent key) from `host` (configured destination). Use `storePage`, `storePoster` and `storeDetails` for saved metadata. Use `page` and `poster` for outgoing requests. A replacement host cannot claim another registered source's permanent address, including a retired one.

Use [Pages](../app/src/main/java/app/turkcinema/sources/Pages.java) for HTML. It enforces HTTPS, checks redirects, limits response size and propagates cancellation. Keep the application's network client so proxy and cache choices apply. `parseCatalog`, `parseDetails` and `parseStreams` receive supplied HTML. If `pages` is null, do no extra I/O.

Use the existing media handling only for compatible, authorized playback. Return the correct direct or embedded stream type. Never broaden another site's player permissions for an unrelated provider. Catalogue diagnostics establish whether a sample has confirmed episodes. They do not test video playback.

## 5. Test before release

1. Use [SourceRegistryTest](../app/src/test/java/app/turkcinema/sources/SourceRegistryTest.java) to test registration, duplicate keys, replacement hosts and retired providers.
2. Add synthetic HTML to [SourcesTest](../app/src/test/java/app/turkcinema/sources/SourcesTest.java). Update expected provider order and counts for a new active entry. Test valid and rejected cards, missing metadata, empty results, search, page two, a mirror, season boundaries and a trailer. Check that a saved show keeps its ID after the host changes.
3. Run the checks from the repository root with the project's JDK and Android SDK configured.

```powershell
.\gradlew.bat testDebugUnitTest --tests "app.turkcinema.sources.*"
.\gradlew.bat testDebugUnitTest testReleaseUnitTest lintDebug lintRelease assembleDebug
node scripts/test-player-web-script.mjs
```

4. On Android TV 9, select the source, refresh, search, open a show, select a season and episode, play, pause, seek and resume. Verify Favorites, History, disabling the source and reopening a saved card. Repeat touch navigation on Android 9. Check diagnostics and both interface languages.
5. Keep private recordings, live responses, playback links and local research logs out of version control.
