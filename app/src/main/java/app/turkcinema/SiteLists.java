package app.turkcinema;

import app.turkcinema.sources.Sources;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Moved sites and new ad hosts published in lists/sites.json between releases. They only extend the built-in rules. */
final class SiteLists {
    static final SiteLists NONE = new SiteLists();
    private static final int FORMAT = 1, LIMIT = 200;
    private static final Pattern PATH = Pattern.compile("/[A-Za-z0-9._~/-]{1,200}");

    final Map<String, String> addresses = new LinkedHashMap<>();
    /** Domains that serve video ads under the usual paths, exact host/path pairs, and banner hosts of a site page. */
    final Set<String> networks = new HashSet<>(), endpoints = new HashSet<>(), banners = new HashSet<>();

    private SiteLists() {}

    /** One bad entry must not discard the others. An unknown format is left to a newer app. */
    static SiteLists parse(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        if (root.getInt("format") != FORMAT) throw new JSONException("Unsupported lists");
        SiteLists lists = new SiteLists();
        JSONObject moved = root.optJSONObject("addresses");
        if (moved != null) for (Iterator<String> it = moved.keys(); it.hasNext();) {
            String site = it.next(), host = Sources.normalizeAddress(moved.optString(site));
            if (host != null && Sources.sites().containsKey(site)) lists.addresses.put(site, host);
        }
        for (String host : strings(root, "adNetworks")) if (exact(host)) lists.networks.add(host);
        for (String host : strings(root, "pageBanners")) if (adHost(host)) lists.banners.add(host);
        for (String entry : strings(root, "adEndpoints")) {
            int path = entry.indexOf('/');
            if (path > 0 && adHost(entry.substring(0, path)) && PATH.matcher(entry.substring(path)).matches())
                lists.endpoints.add(entry);
        }
        return lists;
    }

    private static boolean exact(String host) { return host.equals(Sources.normalizeAddress(host)); }

    /** These lists match the whole host name, and a site address never keeps its "www." prefix. */
    private static boolean adHost(String host) { return exact(host.startsWith("www.") ? host.substring(4) : host); }

    private static Set<String> strings(JSONObject root, String key) {
        Set<String> values = new HashSet<>();
        JSONArray list = root.optJSONArray(key);
        for (int i = 0; list != null && i < Math.min(LIMIT, list.length()); i++) values.add(list.optString(i));
        return values;
    }

    String standard(String site) { return addresses.getOrDefault(site, site); }

    /** The viewer's own addresses win, even when a published one names the same host for another site. */
    Map<String, String> routes(Map<String, String> chosen) {
        Map<String, String> routes = new LinkedHashMap<>(addresses);
        routes.values().removeAll(chosen.values());
        routes.putAll(chosen);
        return routes;
    }
}
