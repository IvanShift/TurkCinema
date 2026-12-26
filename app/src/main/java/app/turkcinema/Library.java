package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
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

    Library(Context context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        progress = context.getSharedPreferences("watch", Context.MODE_PRIVATE);
        stars = context.getSharedPreferences("favorites", Context.MODE_PRIVATE);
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
        if (favorite(show)) stars.edit().remove(show.id()).apply();
        else stars.edit().putString(show.id(), entry(show).toString()).apply();
    }

    private static JSONObject entry(Show show) {
        try {
            return new JSONObject().put("show", show.toJson()).put("time", System.currentTimeMillis());
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private static String episodeKey(Show show, Episode episode) {
        return "pos:" + show.id() + ":" + episode.season + ":" + episode.number;
    }

    void saveProgress(Show show, Episode episode, long positionMs, long durationMs,
                      boolean completed, boolean hasNext) {
        try {
            long position = completed ? 0 : PlayerRules.resume(positionMs, durationMs);
            JSONObject value = entry(show).put("season", episode.season).put("number", episode.number)
                    .put("position", position).put("duration", durationMs).put("completed", completed)
                    .put("hasNext", hasNext);
            progress.edit().putString(show.id(), value.toString())
                    .putLong(episodeKey(show, episode), position).apply();
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    long position(Show show, Episode episode) {
        return progress.getLong(episodeKey(show, episode), 0);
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
