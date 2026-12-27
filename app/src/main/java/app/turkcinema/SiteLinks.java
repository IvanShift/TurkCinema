package app.turkcinema;

import app.turkcinema.Models.Show;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Local navigation links learned from the user's searches. A link never supplies page content. */
final class SiteLinks {
    static final SiteLinks EMPTY = new SiteLinks();
    private static final int LIMIT = 320;
    private static final class Target {
        final String site, url;
        Target(String site, String url) { this.site = site; this.url = url; }
    }

    private final Map<String, List<Target>> peers = new HashMap<>();

    private static File file(CatalogCache cache) { return cache.key("links", "user", "v1"); }

    private static String key(Show show) {
        return CatalogCache.opaque(show.id(), new ShowIdentity(show).name);
    }

    private static JSONArray rows(CatalogCache cache) {
        JSONObject data = cache.read(file(cache), CatalogCache.WEEK);
        JSONArray rows = data == null ? null : data.optJSONArray("links");
        return rows == null ? new JSONArray() : rows;
    }

    private static boolean recent(JSONObject row, long now) {
        long time = row.optLong("time", -1);
        return time >= 0 && time <= now && now - time < CatalogCache.WEEK;
    }

    static SiteLinks load(CatalogCache cache, Map<String,String> hosts) {
        SiteLinks links = new SiteLinks();
        JSONArray rows = rows(cache);
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null || !recent(row, cache.now())) continue;
            String from = row.optString("from"), to = row.optString("to"), url = row.optString("url");
            if (from.equals(to) || !row.optString("a").equals(hosts.get(from))
                    || !row.optString("b").equals(hosts.get(to)) || !StoredShow.allowed(url, to, false)) continue;
            links.peers.computeIfAbsent(row.optString("key"), k -> new ArrayList<>()).add(new Target(to, url));
        }
        return links;
    }

    /** Anchor each synthetic shortcut to a currently visible, independently supplied title. */
    List<Show> alternatives(List<Show> page) {
        if (peers.isEmpty()) return Collections.emptyList();
        List<Show> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Show show : page) seen.add(show.id());
        for (Show show : page) {
            List<Target> targets = peers.get(key(show));
            if (targets == null) continue;
            for (Target target : targets) {
                Show peer = new Show(target.site, target.url,
                        show.title, "", "", "", "");
                if (seen.add(peer.id())) result.add(peer);
            }
        }
        return result;
    }

    static synchronized void record(CatalogCache cache, Map<String,String> hosts, List<Show> results) {
        if (!cache.current() || results.size() < 2) return;
        ShowGroups groups = ShowGroups.of(results, Collections.emptyList(), Collections.emptyList(), null);
        Map<String, JSONObject> changes = new LinkedHashMap<>();
        try {
            for (Show show : results) {
                if (!hosts.containsKey(show.source)) continue;
                for (Show peer : groups.variants(show)) {
                    if (peer.source.equals(show.source) || !hosts.containsKey(peer.source)) continue;
                    String url = StoredShow.clean(peer.url);
                    if (url.length() > StoredShow.MAX_URL || !StoredShow.allowed(url, peer.source, false)) continue;
                    String key = key(show);
                    changes.put(key + peer.source, new JSONObject().put("time", cache.now()).put("key", key)
                            .put("from", show.source).put("a", hosts.get(show.source))
                            .put("to", peer.source).put("b", hosts.get(peer.source)).put("url", url));
                }
            }
            if (changes.isEmpty()) return;
            JSONArray existing = rows(cache);
            for (int i = 0; i < existing.length() && changes.size() < LIMIT; i++) {
                JSONObject row = existing.optJSONObject(i);
                if (row != null && recent(row, cache.now()))
                    changes.putIfAbsent(row.optString("key") + row.optString("to"), row);
            }
            JSONArray links = new JSONArray();
            int remaining = CatalogCache.MAX_BYTES - 100;
            for (JSONObject row : changes.values()) {
                remaining -= row.toString().getBytes(UTF_8).length + 1;
                if (remaining < 0 || links.length() >= LIMIT) break;
                links.put(row);
            }
            cache.write(file(cache), new JSONObject().put("links", links), 1);
        } catch (JSONException ignored) { /* Keep the last complete set of shortcuts. */ }
    }
}
