package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Worker-only, bounded snapshots. Never store playback URLs, stream lists or response bodies. */
final class CatalogCache {
    static final int MAX_BYTES = 192 * 1024;
    static final long WEEK = TimeUnit.DAYS.toMillis(7);
    private static final long HOUR = TimeUnit.HOURS.toMillis(1);
    private static final Object LOCK = new Object();
    private static volatile long generation;
    private final long version = generation;
    private final File directory;
    private final LongSupplier clock;

    CatalogCache(Context context) {
        this(new File(context.getCacheDir(), "catalogue"), System::currentTimeMillis);
    }

    CatalogCache(File directory, LongSupplier clock) {
        this.directory = directory;
        this.clock = clock;
    }

    boolean current() { return version == generation; }
    static long generation() { return generation; }
    long now() { return clock.getAsLong(); }

    // Retire the pre-0.10 preference cache on explicit clearing. It did not identify mirror hosts.
    private static SharedPreferences legacy(Context context) {
        return context.getSharedPreferences("catalog", Context.MODE_PRIVATE);
    }

    static long bytes(Context context) {
        long size = new CatalogCache(context).bytes();
        for (Object value : legacy(context).getAll().values())
            if (value instanceof String text) size += text.getBytes(UTF_8).length;
        return size;
    }

    static void clear(Context context) {
        new CatalogCache(context).clear();
        legacy(context).edit().clear().apply();
    }

    long bytes() {
        synchronized (LOCK) {
            long total = 0;
            for (File file : files("")) total += file.length();
            return total;
        }
    }

    void clear() {
        synchronized (LOCK) {
            generation++;
            for (File file : files("")) file.delete();
        }
    }

    private File[] files(String prefix) {
        File[] files = directory.listFiles((dir, name) -> name.startsWith(prefix));
        return files == null ? new File[0] : files;
    }

    // Stable opaque filenames keep search terms and show paths out of directory listings.
    File key(String kind, String host, String id) {
        return new File(directory, kind + "-" + opaque(host, id));
    }

    static String opaque(String scope, String id) {
        return UUID.nameUUIDFromBytes((scope + "\n" + id).getBytes(UTF_8)).toString();
    }

    static String term(String query) { return query.trim().toLowerCase(Locale.ROOT); }

    private File pageKey(String site, String host, String query) {
        String term = term(query);
        return key(term.isEmpty() ? "home" : "search", host, site + "\n" + term);
    }

    List<Show> page(String site, String host, String query) {
        JSONObject data = read(pageKey(site, host, query), query.trim().isEmpty() ? WEEK : HOUR);
        if (data == null) return Collections.emptyList();
        List<Show> items = new ArrayList<>();
        try {
            JSONArray rows = data.getJSONArray("items");
            for (int i = 0; i < rows.length(); i++) {
                Show show = Show.fromJson(rows.getJSONObject(i));
                if (site.equals(show.source)) items.add(show);
            }
        } catch (JSONException ignored) { /* Keep a valid prefix. */ }
        return items;
    }

    void storePage(String site, String host, String query, List<Show> shows) {
        File file = pageKey(site, host, query);
        if (shows.isEmpty()) { discard(file); return; }
        try {
            JSONArray items = new JSONArray();
            for (Show show : shows) items.put(show.toJson());
            write(file, new JSONObject().put("items", items), query.isEmpty() ? 12 : 32);
        } catch (JSONException ignored) { /* A missing preview never blocks a live response. */ }
    }

    Details details(String host, Show requested, int refreshMinutes) {
        JSONObject data = read(key("details", host, requested.id()), WEEK);
        if (data == null) return null;
        try {
            Show show = Show.fromJson(data.getJSONObject("show"));
            if (!show.id().equals(requested.id())) return null;
            List<Episode> numbers = new ArrayList<>();
            long age = now() - data.getLong("time");
            if (refreshMinutes == 0 || age < TimeUnit.MINUTES.toMillis(refreshMinutes)) {
                JSONArray rows = data.getJSONArray("numbers");
                for (int i = 0; i < rows.length(); i++) {
                    JSONArray pair = rows.getJSONArray(i);
                    numbers.add(new Episode(pair.getInt(0), pair.getInt(1), "", "", Collections.emptyList()));
                }
            }
            return new Details(Catalog.enrich(requested, show), numbers);
        } catch (JSONException ignored) { return null; }
    }

    void storeDetails(String host, Details details) {
        JSONArray numbers = new JSONArray();
        for (Episode episode : details.episodes)
            if (episode.confirmed()) numbers.put(new JSONArray().put(episode.season).put(episode.number));
        File target = key("details", host, details.show.id());
        try {
            // A provider outage leaves only an unnumbered player. Keep the episode list from the last good visit.
            if (numbers.length() == 0 && !details.episodes.isEmpty()) {
                JSONObject previous = read(target, WEEK);
                if (previous != null && previous.getJSONArray("numbers").length() > 0) return;
            }
            write(target, new JSONObject().put("show", details.show.toJson()).put("numbers", numbers), 64);
        } catch (JSONException ignored) { /* Never persist partial metadata. */ }
    }

    void discardDetails(String host, Show show) { discard(key("details", host, show.id())); }

    void discard(File file) {
        synchronized (LOCK) {
            if (current() && file.exists()) file.delete();
        }
    }

    JSONObject read(File file, long ttl) {
        try {
            byte[] bytes;
            synchronized (LOCK) {
                if (!current() || !file.isFile() || file.length() > MAX_BYTES) return null;
                bytes = Files.readAllBytes(file.toPath());
            }
            JSONObject data = new JSONObject(new String(bytes, UTF_8));
            long age = now() - data.getLong("time");
            return age >= 0 && age < ttl ? data : null;
        } catch (IOException | JSONException ignored) { return null; }
    }

    void write(File file, JSONObject data, int count) throws JSONException {
        long now = now();
        byte[] bytes = data.put("time", now).toString().getBytes(UTF_8);
        if (bytes.length > MAX_BYTES) { discard(file); return; }
        synchronized (LOCK) {
            if (!current() || Thread.currentThread().isInterrupted()) return;
            if (!directory.isDirectory() && !directory.mkdirs()) return;
            File pending = new File(directory, "pending.tmp");
            try {
                Files.write(pending.toPath(), bytes);
                Files.move(pending.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                file.setLastModified(now);
                File[] entries = files(file.getName().split("-", 2)[0] + "-");
                if (entries.length <= count) return;
                Arrays.sort(entries, Comparator.comparingLong(File::lastModified));
                for (int i = 0; i < entries.length - count; i++) entries[i].delete();
            } catch (IOException ignored) {
                // A full or reclaimed cache directory must not interrupt browsing.
                pending.delete();
            }
        }
    }
}
