package app.turkcinema;

import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Portable allow-listed schema. Never serialize an entire preferences file or trust incoming preference keys. */
final class BackupData {
    static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_TITLES = 1000, MAX_POSITIONS = 10000;
    private static final long MAX_DURATION = 7 * 24 * 3600 * 1000L;
    private static final List<String> KEYS = Arrays.asList("language", "inputMode", "posterMode",
            "favoriteFilter", "favoriteSort", "refreshMinutes", "enabledSources", "autoplay", "defaultPlayer",
            "skipAds", "homeLayout", "posterLimit", "posterCache", "preload",
            "startQuality", "startTimeout", "playbackSpeed", "seekStep");
    private static final String FORMAT = "TurkCinema/1";

    final Map<String,Object> settings = new HashMap<>();
    final Map<String,String> addresses = new LinkedHashMap<>();
    final Map<String,Map<String,Object>> stars = new LinkedHashMap<>(), history = new LinkedHashMap<>();
    private int positions;

    static String read(InputStream stream) throws IOException {
        if (stream == null) throw new IOException();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] part = new byte[8192];
        for (int n; (n = stream.read(part)) != -1;) {
            if (n == 0 || buffer.size() + n > MAX_BYTES) throw new IOException();
            buffer.write(part, 0, n);
        }
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(buffer.toByteArray())).toString();
    }

    static String export(Map<String,?> prefs, Map<String,?> stars, Map<String,?> watch) throws JSONException {
        JSONObject settings = new JSONObject(), addresses = new JSONObject();
        for (String key : KEYS) {
            Object value = prefs.get(key);
            if (value == null) continue;
            if ("defaultPlayer".equals(key) && !"media3".equals(value) && !"web".equals(value)) continue;
            settings.put(key, value instanceof Set<?> set ? new JSONArray(set) : value);
        }
        for (String site : Sources.sites().keySet()) addresses.put(site, prefs.get("address:" + site));
        String text = new JSONObject().put("format", FORMAT).put("settings", settings).put("addresses", addresses)
                .put("favorites", rows(stars, false)).put("history", rows(watch, true)).toString();
        parse(text); // Refuse an export that this version could not read back.
        return text;
    }

    private static JSONArray rows(Map<String,?> data, boolean progress) throws JSONException {
        JSONArray rows = new JSONArray();
        Map<String,JSONObject> positions = new HashMap<>();
        for (Map.Entry<String,?> entry : data.entrySet()) {
            if (!(entry.getValue() instanceof String text)) continue;
            String id = entry.getKey();
            Library.Record record = Library.Record.read(text);
            if (record == null) continue;
            require(rows.length() < MAX_TITLES);
            Show show = record.show;
            String url = clean(show.url), poster = clean(show.poster);
            if (!poster.isEmpty() && !allowed(poster, show.source, true)) poster = "";
            JSONObject title = new JSONObject().put("source", show.source).put("url", url)
                    .put("title", show.title).put("poster", poster).put("year", show.year);
            // Keep cross-site title matching stable after a restore, including translated names.
            if (!show.originalTitle.isEmpty()) title.put("originalTitle", show.originalTitle);
            JSONObject row = new JSONObject().put("show", title).put("time", record.time);
            if (progress) {
                JSONObject values = new JSONObject();
                positions.put(id, values);
                row.put("season", record.season).put("number", record.number).put("position", record.position)
                        .put("duration", Math.max(0, record.duration)).put("completed", record.completed)
                        .put("hasNext", record.hasNext).put("positions", values).put("played", data.get(Library.PLAYED + id));
                if (record.hidden) row.put("hidden", true);
                if (record.nextEpisode > 0) row.put("nextEpisode", record.nextEpisode);
            } else {
                JSONObject stored = new JSONObject(text);
                row.put(Library.EXCLUDED, stored.optJSONArray(Library.EXCLUDED));
                row.put("category", stored.optString("category", "DEFAULT"))
                        .put("baseline", data.get(Library.BASELINE + id)).put("latest", data.get(Library.LATEST + id));
            }
            rows.put(row);
        }
        int count = 0;
        for (String key : data.keySet()) {
            if (!progress || !key.startsWith(Library.POSITION)) continue;
            int end = key.lastIndexOf(':', key.lastIndexOf(':') - 1);
            if (end <= Library.POSITION.length()) continue;
            JSONObject values = positions.get(key.substring(Library.POSITION.length(), end));
            if (values != null) {
                require(++count <= MAX_POSITIONS);
                values.put(key.substring(end + 1), data.get(key));
            }
        }
        return rows;
    }

    private static String clean(String url) { return url == null ? "" : url.split("[?#]", 2)[0]; }

    private static boolean allowed(String url, String source, boolean image) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getRawUserInfo() == null
                    && uri.getPort() == -1 && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && (source.equals(host) || ("www." + source).equals(host) || image && host.endsWith("." + source))
                    && !uri.getPath().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(m3u8|mpd|mp4|ts|mkv)$");
        } catch (IllegalArgumentException invalid) { return false; }
    }

    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid backup");
    }

    // Bound nesting before passing untrusted input to the recursive Android JSON parser.
    private static void checkSize(String text) {
        require(text.length() <= MAX_BYTES && text.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES);
        int depth = 0, tokens = 0;
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') quoted = !quoted;
            else if (quoted && c == '\\') i++;
            else if (!quoted) {
                if (c == '{' || c == '[') require(++depth <= 6);
                if (c == '}' || c == ']') require(--depth >= 0);
                if (c == ',' || c == ':') require(++tokens <= 120000);
                require(c != '#' && c != '/' && c != '\'' && c != 0);
            }
        }
        require(!quoted && depth == 0);
    }

    static BackupData parse(String text) throws JSONException {
        checkSize(text);
        JSONTokener reader = new JSONTokener(text);
        JSONObject root = new JSONObject(reader);
        require(reader.nextClean() == 0 && root.length() == 5 && FORMAT.equals(root.get("format")));
        BackupData copy = new BackupData();
        JSONObject settings = root.getJSONObject("settings"), addresses = root.getJSONObject("addresses");
        for (Iterator<String> it = settings.keys(); it.hasNext();) {
            String key = it.next();
            Object value = settings.get(key);
            // Older backups include this retired option. Validate without restoring it.
            if ("posterSize".equals(key)) require("LARGE".equals(value) || "COMPACT".equals(value));
            else copy.settings.put(key, preference(key, value));
        }
        for (Iterator<String> it = addresses.keys(); it.hasNext();) {
            String site = it.next(), host = string(addresses, site, 253);
            require(Sources.sites().containsKey(site) && host.equals(Sources.normalizeAddress(host))
                    && !Sources.sites().containsKey(host) && !copy.addresses.containsValue(host));
            copy.addresses.put(site, host);
        }
        copy.collect(root.getJSONArray("favorites"), false);
        copy.collect(root.getJSONArray("history"), true);
        return copy;
    }

    private static Object preference(String key, Object value) throws JSONException {
        require(KEYS.contains(key));
        switch (key) {
            case "enabledSources":
                JSONArray names = (JSONArray) value;
                Set<String> result = new HashSet<>();
                require(names.length() > 0 && names.length() <= Sources.sites().size());
                for (int i = 0; i < names.length(); i++) {
                    String site = (String) names.get(i);
                    require(Sources.sites().containsKey(site) && result.add(site));
                }
                return result;
            case "language": require("ru".equals(value) || "en".equals(value)); break;
            case "defaultPlayer": require("media3".equals(value) || "web".equals(value)); break;
            case "inputMode": InputMode.valueOf((String) value); break;
            case "posterMode": PosterStyle.valueOf((String) value); break;
            case "favoriteFilter": FavoriteLists.Group.valueOf((String) value); break;
            case "favoriteSort": FavoriteLists.Sort.valueOf((String) value); break;
            case "homeLayout": require(HomeLayout.read((String) value).encode().equals(value)); break;
            case "refreshMinutes": require(RefreshSchedule.OPTIONS.contains(value)); break;
            case "posterLimit": require(CacheOptions.LIMITS.contains(value)); break;
            case "startQuality": PlaybackPolicy.valueOf((String) value); break;
            case "startTimeout": require(PlaybackPolicy.TIMEOUTS.contains(value)); break;
            case "playbackSpeed": require(PlaybackTiming.SPEEDS.contains(value)); break;
            case "seekStep": require(PlaybackTiming.STEPS.contains(value)); break;
            default: require(value instanceof Boolean);
        }
        return value;
    }

    private static String string(JSONObject object, String key, int max) throws JSONException {
        String value = (String) object.get(key);
        require(value.length() <= max && !value.matches("(?s).*\\p{Cntrl}.*"));
        return value;
    }

    private static long number(JSONObject record, String key, long min, long max) throws JSONException {
        Object value = record.get(key);
        require(value instanceof Integer || value instanceof Long);
        long n = ((Number) value).longValue();
        require(n >= min && n <= max);
        return n;
    }

    private void collect(JSONArray rows, boolean progress) throws JSONException {
        require(rows.length() <= MAX_TITLES);
        Map<String,Map<String,Object>> target = progress ? history : stars;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            JSONObject title = row.getJSONObject("show");
            String site = string(title, "source", 253);
            if (title.has("originalTitle")) string(title, "originalTitle", 512);
            require(title.length() == (title.has("originalTitle") ? 6 : 5));
            require(Sources.known(site));
            require(allowed(string(title, "url", 2048), site, false));
            String poster = string(title, "poster", 2048);
            require(poster.isEmpty() || allowed(poster, site, true));
            require(!string(title, "title", 512).trim().isEmpty());
            string(title, "year", 48);
            String id = Show.fromJson(title).id();
            Map<String,Object> group = new HashMap<>();
            require(target.put(id, group) == null);
            number(row, "time", 0, 32503680000000L);
            for (String key : progress ? new String[]{"played"} : new String[]{"baseline", "latest"}) {
                if (!row.has(key)) continue;
                long mark = number(row, key, 0, Long.MAX_VALUE);
                require(mark == 0 || (mark >>> 32) > 0 && (mark >>> 32) <= 9999
                        && (int) mark >= 1 && (int) mark <= 1000000);
                group.put(key + ":" + id, mark);
                row.remove(key);
            }
            if (progress) {
                int fields = 9;
                if (row.has("hidden")) {
                    fields++;
                    require(row.get("hidden") instanceof Boolean);
                }
                if (row.has("nextEpisode")) {
                    fields++;
                    require(Boolean.TRUE.equals(row.get("completed")) && Boolean.TRUE.equals(row.get("hasNext"))
                            && number(row, "nextEpisode", 2, 1000000) == number(row, "number", 1, 999999) + 1);
                }
                require(row.length() == fields && row.get("completed") instanceof Boolean && row.get("hasNext") instanceof Boolean);
                number(row, "season", 1, 9999);
                number(row, "number", 1, 1000000);
                number(row, "duration", 0, MAX_DURATION);
                number(row, "position", 0, MAX_DURATION);
                JSONObject saved = row.getJSONObject("positions");
                for (Iterator<String> it = saved.keys(); it.hasNext();) {
                    String key = it.next();
                    require(++positions <= MAX_POSITIONS && key.matches("[1-9][0-9]{0,3}:([1-9][0-9]{0,5}|1000000)"));
                    group.put(Library.POSITION + id + ":" + key, number(saved, key, -1, MAX_DURATION));
                }
                row.remove("positions");
            } else {
                if (row.has(Library.EXCLUDED)) {
                    JSONArray skip = row.getJSONArray(Library.EXCLUDED);
                    Set<String> unique = new HashSet<>();
                    for (int n = 0; n < skip.length(); n++) {
                        String source = (String) skip.get(n);
                        require(!site.equals(source) && Sources.known(source) && unique.add(source));
                    }
                }
                require(row.length() == (row.has(Library.EXCLUDED) ? 4 : 3)
                        && FavoriteLists.Group.valueOf(string(row, "category", 16))
                        != FavoriteLists.Group.ALL);
            }
            group.put(id, row.toString());
        }
    }

    /** A local show wins as one unit, including all child positions and notification state. */
    Map<String,Object> missing(Map<String,Map<String,Object>> incoming, Map<String,?> local) {
        Set<String> existing = new HashSet<>(local.keySet());
        for (Object value : local.values()) if (value instanceof String text) {
            Library.Record entry = Library.Record.read(text);
            if (entry != null) existing.add(entry.show.id());
        }
        Map<String,Object> result = new HashMap<>();
        for (String id : incoming.keySet()) if (!existing.contains(id)) result.putAll(incoming.get(id));
        return result;
    }
}
