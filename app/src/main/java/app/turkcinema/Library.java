package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.*;

/** Device-local library. The last episode pointer and its position are updated atomically. */
final class Library {
    private final SharedPreferences prefs, progress, stars;
    private static final String LANGUAGE = "language";
    private static final String SOURCES = "enabledSources";
    private static final String BASELINE = "baseline:", LATEST = "latest:", PLAYED = "played:";

    Library(Context context) {
        this(context.getSharedPreferences("settings", Context.MODE_PRIVATE),
                context.getSharedPreferences("watch", Context.MODE_PRIVATE),
                context.getSharedPreferences("favorites", Context.MODE_PRIVATE));
    }

    Library(SharedPreferences prefs, SharedPreferences progress, SharedPreferences stars) {
        this.prefs = prefs;
        this.progress = progress;
        this.stars = stars;
    }

    static Context localized(Context base) {
        Library library = new Library(base);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag(library.language()));
        return base.createConfigurationContext(config);
    }

    String language() { return prefs.getString(LANGUAGE, "ru"); }
    void language(String locale) { prefs.edit().putString(LANGUAGE, locale).apply(); }
    boolean autoplay() { return prefs.getBoolean("autoplay", true); }
    void toggleAutoplay() { prefs.edit().putBoolean("autoplay", !autoplay()).apply(); }

    Map<String, String> enabledSources() {
        return Sources.selected(prefs.getStringSet(SOURCES, Collections.emptySet()));
    }

    void selectSources(Set<String> domains) {
        // "All" follows future registry additions without a preference migration.
        if (domains.containsAll(Sources.sites().keySet())) prefs.edit().remove(SOURCES).apply();
        else prefs.edit().putStringSet(SOURCES, new HashSet<>(domains)).apply();
    }

    boolean automaticChecks() { return prefs.getBoolean("checkUpdates", true); }
    int refreshMinutes() {
        return RefreshSchedule.minutes(prefs.getInt("refreshMinutes", RefreshSchedule.DEFAULT_MINUTES));
    }
    void refreshMinutes(int value) { prefs.edit().putInt("refreshMinutes", RefreshSchedule.minutes(value)).apply(); }
    void toggleChecks() { prefs.edit().putBoolean("checkUpdates", !automaticChecks()).apply(); }
    boolean checkDue() {
        return UpdateSchedule.due(automaticChecks(), System.currentTimeMillis(),
                prefs.getLong("updateSuccess", 0), prefs.getLong("updateAttempt", 0));
    }

    void recordCheck(boolean success) {
        long now = System.currentTimeMillis();
        SharedPreferences.Editor editor = prefs.edit().putLong("updateAttempt", now);
        if (success) editor.putLong("updateSuccess", now);
        editor.apply();
    }

    boolean favorite(Show show) { return stars.contains(show.id()); }

    void toggle(Show show) {
        String id = show.id();
        if (stars.contains(id)) stars.edit().remove(id).remove(BASELINE + id).remove(LATEST + id).apply();
        else stars.edit().putString(id, entry(show).toString()).apply();
    }

    // Positive season and episode numbers sort lexicographically in one preference value.
    private static long order(int season, int number) {
        return season > 0 && number > 0 ? ((long) season << 32) | number : 0;
    }

    /** Called on the UI thread. Only a change visible on the poster needs a redraw. */
    boolean observe(Details details) {
        if (details == null) return false;
        String id = details.show.id();
        if (!stars.contains(id)) return false;
        long highest = 0;
        for (Episode episode : details.episodes) {
            if (episode.confirmed()) highest = Math.max(highest, order(episode.season, episode.number));
        }
        if (highest == 0) return false;
        long baseline = stars.getLong(BASELINE + id, 0);
        if (baseline == 0) {
            stars.edit().putLong(BASELINE + id, Math.max(highest, played(id))).apply();
            return false;
        }
        if (highest <= baseline || highest <= stars.getLong(LATEST + id, 0)
                || highest <= progress.getLong(PLAYED + id, 0)) return false;
        stars.edit().putLong(LATEST + id, highest).apply();
        return true;
    }

    Episode newEpisode(Show show) {
        String id = show.id();
        long latest = stars.getLong(LATEST + id, 0);
        if (latest == 0 || latest <= progress.getLong(PLAYED + id, 0)) return null;
        return new Episode((int) (latest >>> 32), (int) latest, "", "", Collections.emptyList());
    }

    private static boolean started(long position, boolean completed) {
        return position > 0 || completed;
    }

    private long played(String id) {
        long highest = progress.getLong(PLAYED + id, -1);
        if (highest >= 0) return highest;
        // Before 0.6 only the most recent episode was recorded alongside its completion state.
        Record previous = Record.read(progress.getString(id, null));
        if (previous == null || !started(previous.position, previous.completed)) return 0;
        return order(previous.season, previous.number);
    }

    private static JSONObject entry(Show show) {
        try {
            return new JSONObject().put("show", show.toJson()).put("time", System.currentTimeMillis());
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private static String episodeKey(String id, Episode episode) {
        return "pos:" + id + ":" + episode.season + ":" + episode.number;
    }

    void saveProgress(Show show, Episode episode, long positionMs, long durationMs,
                      boolean completed, boolean hasNext) {
        try {
            long position = completed ? 0 : PlayerRules.resume(positionMs, durationMs);
            JSONObject value = entry(show).put("season", episode.season).put("number", episode.number)
                    .put("position", position).put("duration", durationMs).put("completed", completed)
                    .put("hasNext", hasNext);
            String id = show.id();
            long highest = played(id);
            if (started(positionMs, completed) && episode.confirmed())
                highest = Math.max(highest, order(episode.season, episode.number));
            progress.edit().putString(id, value.toString()).putLong(PLAYED + id, highest)
                    .putLong(episodeKey(id, episode), position).apply();
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    long position(Show show, Episode episode) {
        return progress.getLong(episodeKey(show.id(), episode), 0);
    }

    static final class Record {
        final Show show;
        final int season, number;
        final long time, position, duration;
        final boolean completed, hasNext;

        private Record(JSONObject obj) throws JSONException {
            show = Show.fromJson(obj.getJSONObject("show"));
            season = obj.optInt("season");
            number = obj.optInt("number");
            time = obj.optLong("time");
            position = obj.optLong("position");
            duration = obj.optLong("duration");
            completed = obj.optBoolean("completed");
            hasNext = obj.optBoolean("hasNext");
        }

        static Record read(String data) {
            if (data == null) return null;
            try { return new Record(new JSONObject(data)); }
            catch (JSONException invalid) { return null; }
        }
    }

    Record last(Show show) { return Record.read(progress.getString(show.id(), null)); }

    List<Show> history() { return ordered(progress, false); }
    List<Show> continuing() { return ordered(progress, true); }
    List<Show> favorites() { return ordered(stars, false); }

    private static List<Show> ordered(SharedPreferences store, boolean unfinishedOnly) {
        List<Record> records = new ArrayList<>();
        for (Object raw : store.getAll().values()) {
            if (!(raw instanceof String)) continue;
            Record item = Record.read((String) raw);
            if (item != null && (!unfinishedOnly || !item.completed || item.hasNext)) records.add(item);
        }
        records.sort(Comparator.comparingLong((Record item) -> item.time).reversed());
        List<Show> items = new ArrayList<>();
        for (Record item : records) items.add(item.show);
        return items;
    }
}
