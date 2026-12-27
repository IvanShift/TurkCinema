package app.turkcinema;

import app.turkcinema.Models.Show;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Worker-only index of recently encountered pages. The caller selects the active sites and hosts. */
final class KnownShows {
    private static final int PER_SITE = 160, MAX_HOSTS = 12;
    private static final Object MERGE = new Object();
    private final CatalogCache cache;

    KnownShows(CatalogCache cache) { this.cache = cache; }

    private static final class Entry {
        final Show show;
        final long seen;
        final String origin;

        Entry(Show show, long seen, String origin) {
            this.show = show;
            this.seen = seen;
            this.origin = origin;
        }
    }

    List<Show> list(String site, String host) {
        List<Show> result = new ArrayList<>();
        for (Entry entry : read(site, cache.key("known", host, site)).values()) result.add(entry.show);
        return result;
    }

    void remember(String site, String host, String query, int number, List<Show> shows) {
        if (!shows.isEmpty()) update(site, host, page(query, number), shows);
    }

    void remember(String host, Show show) {
        update(show.source, host, detail(show), Collections.singletonList(show));
    }

    // A no-store response invalidates only the records last supplied by this request.
    void discard(String site, String host, String query, int number) {
        update(site, host, page(query, number), Collections.emptyList());
    }

    void discard(String host, Show show) {
        update(show.source, host, detail(show), Collections.emptyList());
    }

    private static String page(String query, int number) {
        return CatalogCache.opaque("page-" + number, CatalogCache.term(query));
    }

    private static String detail(Show show) { return CatalogCache.opaque("detail", show.id()); }

    private static Show brief(String site, Show item) {
        // An alternative can be saved as a favorite and must fit the portable backup schema.
        if (!site.equals(item.source) || item.title.trim().isEmpty() || item.title.length() > StoredShow.MAX_TITLE
                || item.originalTitle.length() > StoredShow.MAX_TITLE || item.year.length() > StoredShow.MAX_YEAR
                || item.genres.length() > 512) return null;
        String url = StoredShow.clean(item.url);
        if (url.length() > StoredShow.MAX_URL || !StoredShow.allowed(url, site, false)) return null;
        return new Show(site, url, item.title, StoredShow.poster(item), "", item.year, item.genres, item.originalTitle, "");
    }

    private Map<String, Entry> read(String site, File file) {
        Map<String, Entry> entries = new LinkedHashMap<>();
        JSONObject data = cache.read(file, CatalogCache.WEEK);
        if (data == null) return entries;
        long now = cache.now();
        try {
            JSONArray items = data.getJSONArray("items");
            for (int i = 0; i < items.length() && entries.size() < PER_SITE; i++) {
                JSONObject row = items.getJSONObject(i);
                long seen = row.getLong("seen");
                if (seen > now || now - seen >= CatalogCache.WEEK) continue;
                Show show = brief(site, Show.fromJson(row));
                if (show != null) entries.putIfAbsent(show.id(), new Entry(show, seen, row.getString("origin")));
            }
        } catch (JSONException invalid) { /* Preserve any complete rows. */ }
        return entries;
    }

    private void update(String site, String host, String origin, List<Show> shows) {
        File file = cache.key("known", host, site);
        // A page and a detail request can finish together on two workers with separate cache handles.
        synchronized (MERGE) {
            if (!cache.current()) return;
            Map<String, Entry> prior = read(site, file);
            if (shows.isEmpty()) {
                if (prior.values().removeIf(entry -> entry.origin.equals(origin))) save(file, prior);
                return;
            }
            Map<String, Entry> next = new LinkedHashMap<>();
            long now = cache.now();
            for (Show item : shows) {
                Show show = brief(site, item);
                if (show == null) continue;
                Entry old = prior.get(show.id());
                if (old != null) show = Catalog.enrich(show, old.show);
                next.putIfAbsent(show.id(), new Entry(show, now, origin));
                if (next.size() == PER_SITE) break;
            }
            if (next.isEmpty()) return;
            for (Entry entry : prior.values()) next.putIfAbsent(entry.show.id(), entry);
            save(file, next);
        }
    }

    private void save(File file, Map<String, Entry> entries) {
        try {
            JSONArray items = new JSONArray();
            int budget = CatalogCache.MAX_BYTES - 64; // Reserve the enclosing object and its timestamp.
            for (Entry entry : entries.values()) {
                JSONObject row = entry.show.toJson().put("seen", entry.seen).put("origin", entry.origin);
                int cost = row.toString().getBytes(UTF_8).length + 1;
                if (cost > budget) continue;
                items.put(row);
                budget -= cost;
                if (items.length() == PER_SITE) break;
            }
            if (items.length() == 0) cache.discard(file);
            else cache.write(file, new JSONObject().put("items", items), MAX_HOSTS);
        } catch (JSONException invalid) { /* A failed update must not block browsing. */ }
    }
}
