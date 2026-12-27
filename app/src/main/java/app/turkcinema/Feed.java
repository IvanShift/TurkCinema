package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import org.json.JSONArray;
import org.json.JSONException;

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
    private final SharedPreferences cache;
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
        cache = app.getSharedPreferences("catalog", Context.MODE_PRIVATE);
    }

    void start(String query) {
        cancel();
        // Freeze the same selection for cache reads, network requests and pagination.
        sites = library.enabledSources();
        token = session.start(query);
        status.clear();
        for (String site : sites.keySet()) session.seed(site, Catalog.match(readCache(site), query));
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
        pending.clear();
        for (String site : sites.keySet()) {
            if (!refresh && !hasPage(site)) continue;
            int number = refresh ? 1 : session.nextPage(site);
            remaining++;
            if (!refresh) status.remove(site);
            pending.add(app.io.submit(() -> {
                try {
                    List<Show> result = search.isEmpty() ? app.sources.catalog(site, number)
                            : app.sources.search(site, search, number);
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
            boolean first = (refresh || session.nextPage(site) == 1) && query().isEmpty();
            if (refresh) session.refresh(request, site, shows);
            else session.accept(request, site, shows);
            if (first && !shows.isEmpty()) store(site, shows);
        }
        status.put(site, error);
        remaining--;
        changed.run();
    }

    private void store(String domain, List<Show> items) {
        JSONArray data = new JSONArray();
        try {
            for (Show item : items) data.put(item.toJson());
            cache.edit().putString(domain, data.toString()).apply();
        } catch (JSONException ignored) { /* A cache write is optional. */ }
    }

    private List<Show> readCache(String site) {
        List<Show> entries = new ArrayList<>();
        try {
            JSONArray data = new JSONArray(cache.getString(site, "[]"));
            for (int i = 0; i < data.length(); i++) entries.add(Show.fromJson(data.getJSONObject(i)));
        } catch (JSONException ignored) { /* Keep the valid prefix of a damaged site cache. */ }
        return entries;
    }
}
