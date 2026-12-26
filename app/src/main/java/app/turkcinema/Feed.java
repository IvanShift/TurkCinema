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
    final Map<String, String> sites = Sources.sites();
    final Map<String, String> status = new LinkedHashMap<>();
    private final List<Future<?>> pending = new ArrayList<>();
    private final CinemaApp app;
    private final SharedPreferences cache;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Catalog.Session session = new Catalog.Session();
    private final Runnable changed;
    private List<Show> fallback = Collections.emptyList();
    private int token, page, remaining;

    Feed(CinemaApp app, Runnable changed) {
        this.app = app;
        this.changed = changed;
        cache = app.getSharedPreferences("catalog", Context.MODE_PRIVATE);
    }

    void start(String query) {
        cancel();
        token = session.start(query);
        fallback = Catalog.match(readCache(), query);
        page = 0;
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

    List<Show> items() {
        List<Show> items = session.results();
        return items.isEmpty() ? fallback : items;
    }

    boolean cached() { return !fallback.isEmpty() && session.results().isEmpty(); }

    void more() {
        if (busy()) return;
        int number = ++page;
        int request = token;
        String search = query();
        remaining = sites.size();
        status.clear();
        pending.clear();
        for (String site : sites.keySet()) {
            // Reserve each place in the registry order, regardless of network timing.
            session.accept(request, site, Collections.emptyList());
            pending.add(app.io.submit(() -> {
                try {
                    List<Show> result = search.isEmpty() ? app.sources.catalog(site, number)
                            : app.sources.search(site, search, number);
                    if (number == 1 && search.isEmpty() && !result.isEmpty()) store(site, result);
                    main.post(() -> completed(request, site, result, ""));
                } catch (IOException | RuntimeException e) {
                    main.post(() -> completed(request, site, Collections.emptyList(),
                            "HTTP 403".equals(e.getMessage()) ? "403" : "error"));
                }
            }));
        }
        changed.run();
    }

    private void completed(int request, String site, List<Show> shows, String error) {
        if (!session.accept(request, site, shows)) return;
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

    private List<Show> readCache() {
        List<List<Show>> rows = new ArrayList<>();
        for (String site : sites.keySet()) {
            try {
                JSONArray data = new JSONArray(cache.getString(site, "[]"));
                List<Show> entries = new ArrayList<>();
                for (int i = 0; i < data.length(); i++) entries.add(Show.fromJson(data.getJSONObject(i)));
                rows.add(entries);
            } catch (JSONException ignored) { /* Ignore only the damaged site's cache. */ }
        }
        return Catalog.mix(rows);
    }
}
