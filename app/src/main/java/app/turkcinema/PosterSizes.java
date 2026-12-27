package app.turkcinema;

import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;

import org.json.JSONArray;
import org.json.JSONException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** One vote per measured image. Attribute it to the active site, including its address override. */
final class PosterSizes {
    private static final int LIMIT = 512;
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9+/]{43}=");
    private static final Pattern HOST = Pattern.compile("[a-z0-9.-]{1,253}");
    private final Map<String, Size> images = new LinkedHashMap<>();
    private final Map<String, Votes> sites = new HashMap<>();
    private final MessageDigest digest;

    private static final class Size {
        final String host;
        final int width, height;

        Size(String host, int width, int height) {
            this.host = host;
            this.width = width;
            this.height = height;
        }

        boolean wide() { return width > height; }
    }

    private static final class Votes {
        int total, wide;
    }

    PosterSizes() {
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new AssertionError(unavailable);
        }
    }

    // Preserve the full URL's identity without writing signed paths or queries to storage.
    private String key(String url) {
        return Base64.getEncoder().encodeToString(digest.digest(url.getBytes(StandardCharsets.UTF_8)));
    }

    boolean wide(Sources sources, Show show) {
        if (show == null) return false;
        String url = sources.posterUrl(show);
        synchronized (this) {
            Size exact = url.isEmpty() ? null : images.get(key(url));
            if (exact != null) return exact.wide();
            Votes votes = sites.get(sources.address(show.source));
            if (votes != null && votes.total >= 3 && votes.wide * 2 != votes.total)
                return votes.wide * 2 > votes.total;
        }
        return sources.widePosters(show.source);
    }

    synchronized boolean record(String host, String url, int width, int height) {
        if (url == null || url.isEmpty() || host == null || host.isEmpty()) return false;
        return put(key(url), host, width, height);
    }

    private boolean put(String key, String host, int width, int height) {
        if (width <= 0 || height <= 0) return false;
        Size old = images.get(key);
        if (old != null) {
            if (old.width == width && old.height == height && old.host.equals(host)) return false;
            forget(key);
        }
        if (images.size() == LIMIT) forget(images.keySet().iterator().next());
        Size size = new Size(host, width, height);
        images.put(key, size);
        Votes votes = sites.computeIfAbsent(host, ignored -> new Votes());
        votes.total++;
        if (size.wide()) votes.wide++;
        return true;
    }

    private void forget(String key) {
        Size old = images.remove(key);
        Votes votes = sites.get(old.host);
        if (old.wide()) votes.wide--;
        if (--votes.total == 0) sites.remove(old.host);
    }

    // The single writer serializes in eviction order. Lookups never wait for JSON or disk I/O.
    String encode() {
        JSONArray rows = new JSONArray();
        for (Map.Entry<String, Size> entry : images.entrySet()) {
            Size size = entry.getValue();
            rows.put(new JSONArray().put(entry.getKey()).put(size.host).put(size.width).put(size.height));
        }
        return rows.toString();
    }

    static PosterSizes restore(String data) {
        PosterSizes result = new PosterSizes();
        if (data == null || data.length() > LIMIT * 512) return result;
        try {
            JSONArray rows = new JSONArray(data);
            for (int i = Math.max(0, rows.length() - LIMIT); i < rows.length(); i++) {
                JSONArray row = rows.optJSONArray(i);
                if (row == null) continue;
                String key = row.optString(0), host = row.optString(1);
                if (KEY.matcher(key).matches() && HOST.matcher(host).matches())
                    result.put(key, host, row.optInt(2), row.optInt(3));
            }
        } catch (JSONException ignored) {
            // A corrupt cache can be rebuilt from future downloads.
        }
        return result;
    }
}
