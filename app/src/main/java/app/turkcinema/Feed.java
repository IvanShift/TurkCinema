package app.turkcinema;

import android.os.Handler;
import android.os.Looper;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import app.turkcinema.sources.SnapshotPolicy;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Federated catalogue. Requests run independently, and a failed site never clears other results. */
final class Feed {
    Map<String, String> sites = Collections.emptyMap();
    private final Library library;
    final Map<String, String> status = new LinkedHashMap<>();
    private final List<Future<?>> pending = new ArrayList<>();
    private final CinemaApp app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Catalog.Session session = new Catalog.Session();
    private final FeedRefresh redraw;
    private final Consumer<List<Show>> discovered;
    private int discovery;
    private final Map<String,Show> opened = new HashMap<>();
    private final Map<String, List<Show>> remembered = new LinkedHashMap<>();
    private SiteLinks links = SiteLinks.EMPTY;
    private long cacheGeneration = CatalogCache.generation();
    private Sources catalogOwner;
    private List<Show> catalog = Collections.emptyList();
    private List<Show> local = Collections.emptyList();
    private int token, remaining;
    private boolean refreshing;

    Feed(CinemaApp app, Library library, Runnable changed, Consumer<List<Show>> discovered) {
        this.app = app;
        this.library = library;
        this.discovered = discovered;
        // Cache hits and network responses arrive independently. Paint a burst together.
        redraw = new FeedRefresh(task -> main.postDelayed(task, 40), main::removeCallbacks, changed);
    }

    void start(String query) {
        List<Show> matches = query.isEmpty() ? Collections.emptyList() : searchIndex().matches(query);
        cancel();
        local = matches;
        catalogOwner = app.sources;
        // Freeze the same selection for cache reads, network requests and pagination.
        sites = library.enabledSources();
        token = session.start(query);
        status.clear();
        for (String site : sites.keySet()) session.seed(site, Collections.emptyList());
        more();
    }

    void cancel() {
        discovery++;
        redraw.cancel();
        if (catalogOwner != app.sources) {
            catalog = Collections.emptyList();
            opened.clear();
            remembered.clear();
            links = SiteLinks.EMPTY;
        } else if (!query().isEmpty() && busy()) {
            rememberSearch();
        } else if (query().isEmpty()) {
            List<Show> home = session.results();
            if (!home.isEmpty()) catalog = home;
        }
        local = Collections.emptyList();
        for (Future<?> job : pending) job.cancel(true);
        pending.clear();
        remaining = 0;
        session.start("");
    }

    String query() { return session.query(); }
    boolean busy() { return remaining > 0; }
    int readyCount() {
        int count = 0;
        for (String result : status.values()) if (result.isEmpty()) count++;
        return count;
    }

    void remember(Show item) {
        checkCache();
        opened.put(item.id(), item);
        // The user may have tapped the heart before the last provider responded.
        if (!busy() && library.favorite(item)) discover();
    }

    private void discover() {
        Set<String> enabled = library.enabledSources().keySet();
        if (enabled.size() < 2 || catalogOwner != app.sources) return;
        int batch = ++discovery;
        long generation = CatalogCache.generation();
        List<Show> page = known(enabled);
        app.io.submit(() -> {
            FavoriteDiscovery matches = FavoriteDiscovery.match(library.favorites(), page, enabled);
            main.post(() -> {
                if (batch != discovery || generation != CatalogCache.generation() || catalogOwner != app.sources
                        || !enabled.equals(library.enabledSources().keySet())) return;
                List<Show> added = matches.apply(library, new EpisodeAlerts(app));
                if (!added.isEmpty()) discovered.accept(added);
            });
        });
    }

    SearchIndex searchIndex() {
        Set<String> active = library.enabledSources().keySet();
        return new SearchIndex(SearchIndex.combine(active, known(active), library.favorites(), library.history()));
    }

    /** Include previously opened pages and the last home catalogue even from the Favorites tab. */
    List<Show> known(Set<String> active) {
        if (catalogOwner != app.sources) return Collections.emptyList();
        List<Show> page = items();
        return SearchIndex.combine(active, page, alternatives(page).get());
    }

    /** Only attach alternatives to real results. Cached lookups must not become new home tiles. */
    Supplier<List<Show>> alternatives(List<Show> page) {
        if (catalogOwner != app.sources) return Collections::emptyList;
        checkCache();
        List<Show> extra = new ArrayList<>(opened.values());
        // Favorites and History have no page of their own, but still need the last home catalogue.
        if (page.isEmpty() || !query().isEmpty()) extra.addAll(catalog);
        for (List<Show> site : remembered.values()) extra.addAll(site);
        SiteLinks snapshot = links;
        return () -> {
            List<Show> result = new ArrayList<>(extra);
            result.addAll(snapshot.alternatives(page));
            return result;
        };
    }

    private void checkCache() {
        long generation = CatalogCache.generation();
        if (cacheGeneration != generation) {
            remembered.clear();
            catalog = Collections.emptyList();
            opened.clear();
            links = SiteLinks.EMPTY;
            cacheGeneration = generation;
        }
    }

    private void recall(int request, CatalogCache cache, String site, List<Show> matches) {
        if (!session.current(request) || !cache.current() || catalogOwner != app.sources) return;
        checkCache();
        List<Show> previous = remembered.put(site, matches);
        if (!matches.isEmpty() || (previous != null && !previous.isEmpty())) redraw.request();
    }

    List<Show> items() {
        checkCache();
        List<Show> result = session.results();
        if (!local.isEmpty()) result = SearchIndex.combine(sites.keySet(), result, local);
        if (!opened.isEmpty()) result.replaceAll(show -> Catalog.enrich(show, opened.get(show.id())));
        return result;
    }

    boolean cached(String source) { return session.cached(source); }

    private boolean hasPage(String site) {
        int page = session.nextPage(site);
        return page == 1 || (page > 1 && Sources.paged(site));
    }

    boolean canLoad() { return sites.keySet().stream().anyMatch(this::hasPage); }

    // Retry the same operation when all first-page checks failed after pagination.
    boolean retryRefresh() { return refreshing && readyCount() == 0; }

    void more() {
        load(false);
    }

    void refresh() {
        load(true);
    }

    private Map<String,String> hosts() {
        Map<String,String> hosts = new LinkedHashMap<>();
        for (String key : sites.keySet()) hosts.put(key, catalogOwner.address(key));
        return hosts;
    }

    private void rememberSearch() {
        if (query().isEmpty() || catalogOwner != app.sources || readyCount() == 0) return;
        List<Show> matches = items();
        Map<String,String> active = hosts();
        CatalogCache cache = new CatalogCache(app);
        Sources savedOwner = catalogOwner;
        app.io.execute(() -> {
            SiteLinks.record(cache, active, matches);
            SiteLinks found = SiteLinks.load(cache, active);
            main.post(() -> {
                // A quick Back can finish loading Home before this search has been written.
                if (!cache.current() || savedOwner != app.sources || catalogOwner != savedOwner
                        || !query().isEmpty() || !sites.keySet().equals(active.keySet())) return;
                checkCache();
                links = found;
                redraw.request();
            });
        });
    }

    private void load(boolean refresh) {
        if (busy()) return;
        discovery++;
        refreshing = refresh;
        int request = token;
        String search = query();
        Sources sources = app.sources;
        pending.clear();
        if (search.isEmpty()) {
            CatalogCache cache = new CatalogCache(app);
            Map<String,String> active = hosts();
            pending.add(app.io.submit(() -> {
                SiteLinks found = SiteLinks.load(cache, active);
                main.post(() -> {
                    if (!session.current(request) || !cache.current() || catalogOwner != app.sources) return;
                    checkCache();
                    links = found;
                    redraw.request();
                });
            }));
        }
        for (String site : sites.keySet()) {
            if (!refresh && !hasPage(site)) continue;
            int number = refresh ? 1 : session.nextPage(site);
            remaining++;
            if (!refresh) status.remove(site);
            CatalogCache cache = new CatalogCache(app);
            pending.add(app.io.submit(() -> {
                String host = sources.address(site);
                KnownShows index = new KnownShows(cache);
                if (number == 1) {
                    List<Show> previous = index.list(site, host);
                    main.post(() -> recall(request, cache, site, previous));
                }
                if (!refresh && number == 1) {
                    List<Show> hits = cache.page(site, host, search);
                    // Local title matches outlive a successful but empty provider response.
                    List<Show> known = search.isEmpty() ? Collections.emptyList()
                            : Catalog.match(cache.page(site, host, ""), search);
                    List<Show> preview = hits;
                    if (!preview.isEmpty() || !known.isEmpty()) main.post(() -> {
                        if (session.current(request) && session.nextPage(site) == 1) {
                            local = SearchIndex.combine(sites.keySet(), local, known);
                            session.seed(site, preview.isEmpty() ? known : preview);
                            redraw.request();
                        }
                    });
                }
                try (SnapshotPolicy policy = new SnapshotPolicy(() -> {
                    if (number == 1) cache.storePage(site, host, search, Collections.emptyList());
                    index.discard(site, host, search, number);
                    List<Show> retained = index.list(site, host);
                    main.post(() -> recall(request, cache, site, retained));
                })) {
                    List<Show> result = search.isEmpty() ? sources.catalog(site, number)
                            : sources.search(site, search, number);
                    if (policy.allowed() && !Thread.currentThread().isInterrupted()) {
                        if (number == 1) cache.storePage(site, host, search, result);
                        index.remember(site, host, search, number, result);
                    }
                    main.post(() -> completed(request, site, refresh, result, ""));
                } catch (IOException | RuntimeException e) {
                    main.post(() -> completed(request, site, refresh, Collections.emptyList(),
                            Sources.accessDenied(e) ? "403" : "error"));
                }
            }));
        }
        redraw.now();
    }

    private void completed(int request, String site, boolean refresh, List<Show> shows, String error) {
        if (!session.current(request)) return;
        if (error.isEmpty()) {
            if (refresh) session.refresh(request, site, shows);
            else session.accept(request, site, shows);
        }
        if (!error.isEmpty()) Diagnostics.session.record("403".equals(error)
                ? Diagnostics.Failure.DENIED : Diagnostics.Failure.CATALOGUE);
        status.put(site, error);
        remaining--;
        if (!busy() && readyCount() > 0) {
            rememberSearch();
            discover();
        }
        redraw.request();
    }
}
