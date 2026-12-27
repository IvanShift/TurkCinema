package app.turkcinema;

import android.os.Handler;
import android.os.Looper;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import app.turkcinema.sources.SnapshotPolicy;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.Future;

/** Federated catalogue. Requests run independently, and a failed site never clears other results. */
final class Feed {
    Map<String, String> sites = Collections.emptyMap();
    private final Library library;
    final Map<String, String> status = new LinkedHashMap<>();
    private final List<Future<?>> pending = new ArrayList<>();
    private final CinemaApp app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Catalog.Session session = new Catalog.Session();
    private final Runnable changed;
    private final Map<String,Show> opened = new HashMap<>();
    private int token, remaining;
    private boolean refreshing;

    Feed(CinemaApp app, Library library, Runnable changed) {
        this.app = app;
        this.library = library;
        this.changed = changed;
    }

    void start(String query) {
        cancel();
        // Freeze the same selection for cache reads, network requests and pagination.
        sites = library.enabledSources();
        token = session.start(query);
        status.clear();
        for (String site : sites.keySet()) session.seed(site, Collections.emptyList());
        more();
    }

    void cancel() {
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

    void remember(Show item) { opened.put(item.id(), item); }

    List<Show> items() {
        List<Show> result = session.results();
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

    private void load(boolean refresh) {
        if (busy()) return;
        refreshing = refresh;
        int request = token;
        String search = query();
        Sources sources = app.sources;
        pending.clear();
        for (String site : sites.keySet()) {
            if (!refresh && !hasPage(site)) continue;
            int number = refresh ? 1 : session.nextPage(site);
            remaining++;
            if (!refresh) status.remove(site);
            pending.add(app.io.submit(() -> {
                String host = sources.address(site);
                CatalogCache cache = new CatalogCache(app);
                if (!refresh && number == 1) {
                    List<Show> hits = cache.page(site, host, search);
                    if (hits.isEmpty() && !search.isEmpty())
                        hits = Catalog.match(cache.page(site, host, ""), search);
                    List<Show> preview = hits;
                    if (!preview.isEmpty()) main.post(() -> {
                        if (session.current(request) && session.nextPage(site) == 1) {
                            session.seed(site, preview);
                            changed.run();
                        }
                    });
                }
                try (SnapshotPolicy policy = new SnapshotPolicy(() -> {
                    if (number == 1) cache.storePage(site, host, search, Collections.emptyList());
                })) {
                    List<Show> result = search.isEmpty() ? sources.catalog(site, number)
                            : sources.search(site, search, number);
                    if (number == 1 && policy.allowed()) cache.storePage(site, host, search, result);
                    main.post(() -> completed(request, site, refresh, result, ""));
                } catch (IOException | RuntimeException e) {
                    main.post(() -> completed(request, site, refresh, Collections.emptyList(),
                            Sources.accessDenied(e) ? "403" : "error"));
                }
            }));
        }
        changed.run();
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
        changed.run();
    }
}
