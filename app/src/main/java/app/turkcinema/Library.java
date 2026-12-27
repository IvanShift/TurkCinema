package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.*;

/** Device-local library. The last episode pointer and its position are updated atomically. */
final class Library {
    private final SharedPreferences prefs, progress, stars;
    private static final String LANGUAGE = "language";
    private static final String INPUT = "inputMode", ADDRESS = "address:";
    private static final String POSTER_MODE = "posterMode";
    private static final String CHECK_UPDATES = "checkUpdates";
    private static final String FILTER = "favoriteFilter", SORT = "favoriteSort";
    private static final long WATCHED = -1L;
    private static final String PROXY = "proxy";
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
        android.util.DisplayMetrics metrics = base.getResources().getDisplayMetrics();
        config.densityDpi = InputMode.density(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi);
        return base.createConfigurationContext(config);
    }

    String language() { return prefs.getString(LANGUAGE, "ru"); }
    void language(String locale) { prefs.edit().putString(LANGUAGE, locale).apply(); }
    boolean simpleMode() { return prefs.getBoolean("simpleMode", false); }
    void simpleMode(boolean enabled) { prefs.edit().putBoolean("simpleMode", enabled).apply(); }
    boolean automaticChecks() { return prefs.getBoolean(CHECK_UPDATES, true); }
    void toggleChecks() { prefs.edit().putBoolean(CHECK_UPDATES, !automaticChecks()).apply(); }
    InputMode inputMode() { return InputMode.read(prefs.getString(INPUT, "")); }
    void inputMode(InputMode mode) { prefs.edit().putString(INPUT, mode.name()).apply(); }

    private <T extends Enum<T>> T enumPreference(String key, T fallback) {
        try {
            return Enum.valueOf(fallback.getDeclaringClass(), prefs.getString(key, fallback.name()));
        } catch (IllegalArgumentException | ClassCastException invalid) {
            return fallback;
        }
    }

    PosterStyle posterStyle() {
        return enumPreference(POSTER_MODE, PosterStyle.MIXED);
    }

    void posterStyle(PosterStyle style) {
        prefs.edit().putString(POSTER_MODE, style.name()).apply();
    }

    ProxySettings proxy() {
        ProxySettings saved = ProxySettings.parse(prefs.getString(PROXY, null));
        return saved == null ? ProxySettings.disabled() : saved;
    }

    void proxy(ProxySettings settings) {
        if (settings.enabled()) prefs.edit().putString(PROXY, settings.url()).apply();
        else prefs.edit().remove(PROXY).apply();
    }

    Map<String, String> addresses() {
        Map<String, String> result = new LinkedHashMap<>();
        for (String source : Sources.sites().keySet()) {
            String host = prefs.getString(ADDRESS + source, null);
            if (host != null) result.put(source, host);
        }
        return result;
    }

    /** Only store explicit overrides. The built-in address follows future releases. */
    void sourceAddress(String source, String host) {
        String key = ADDRESS + source;
        if (source.equals(host)) prefs.edit().remove(key).apply();
        else prefs.edit().putString(key, host).apply();
    }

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

    int refreshMinutes() {
        return RefreshSchedule.minutes(prefs.getInt("refreshMinutes", RefreshSchedule.DEFAULT_MINUTES));
    }
    void refreshMinutes(int value) { prefs.edit().putInt("refreshMinutes", RefreshSchedule.minutes(value)).apply(); }

    // Pre-0.7 path-based records can use the www spelling. Keep the original
    // record and its related keys together without rewriting saved episodes.
    private static String key(SharedPreferences store, Show show) {
        String id = show.id();
        String prefix = show.source + ":https://";
        if (!id.startsWith(prefix) || store.contains(id)) return id;
        String legacy = prefix + "www." + id.substring(prefix.length());
        return store.contains(legacy) ? legacy : id;
    }

    boolean favorite(Show show) { return stars.contains(key(stars, show)); }

    void followSources(List<Show> variants) {
        Set<String> selected = new HashSet<>();
        for (Show item : variants) selected.add(item.source);
        selectFavorites(variants, selected);
    }

    static final String EXCLUDED = "excludedSources";

    /** A site choice belongs to this show, independent of the site's current page URL. */
    Set<String> exclusions(List<Show> variants) {
        Set<String> excluded = new TreeSet<>();
        for (Show item : variants) {
            if (!favorite(item)) continue;
            try {
                JSONObject row = new JSONObject(stars.getString(key(stars, item), "{}"));
                JSONArray sites = row.optJSONArray(EXCLUDED);
                if (sites != null) for (int i = 0; i < sites.length(); i++) excluded.add(sites.getString(i));
            } catch (JSONException ignored) { /* A legacy row has no stored exclusions. */ }
        }
        for (Show item : variants) if (favorite(item)) excluded.remove(item.source);
        return excluded;
    }

    /** Change one group atomically. Preserve the category and episode baseline of existing stars. */
    void selectFavorites(List<Show> variants, Set<String> selected) {
        Set<String> excluded = exclusions(variants);
        for (Show item : variants) {
            if (selected.contains(item.source)) excluded.remove(item.source);
            else excluded.add(item.source);
        }
        Set<FavoriteLists.Group> groups = EnumSet.noneOf(FavoriteLists.Group.class);
        for (Show item : variants) if (favorite(item)) groups.add(category(item));
        FavoriteLists.Group inherited = groups.size() == 1 ? groups.iterator().next() : FavoriteLists.Group.DEFAULT;
        SharedPreferences.Editor edit = stars.edit();
        for (Show item : variants) {
            String id = key(stars, item);
            boolean add = selected.contains(item.source);
            if (!add) edit.remove(id).remove(BASELINE + id).remove(LATEST + id);
            else {
                try {
                    String existing = stars.getString(id, null);
                    JSONObject row = existing == null ? entry(item).put("category", inherited.name())
                            : new JSONObject(existing);
                    if (excluded.isEmpty()) row.remove(EXCLUDED);
                    else row.put(EXCLUDED, new JSONArray(excluded));
                    String updated = row.toString();
                    if (!updated.equals(existing)) edit.putString(id, updated);
                } catch (JSONException ignored) { /* Preserve unreadable local records. */ }
            }
        }
        edit.apply();
    }

    /** Caller verifies the show group and asks before using a different site's timeline. */
    int transferIndex(Details target, Record saved) {
        if (saved == null || saved.completed || saved.position <= 0
                || saved.show.source.equals(target.show.source)) return -1;
        int match = DetailSelection.shortcut(target, target.show.id(), saved.season, saved.number, false, 0);
        if (match < 0) return -1;
        Episode episode = target.episodes.get(match);
        return watched(target.show, episode) || position(target.show, episode) > 0 ? -1 : match;
    }

    FavoriteLists.Group favoriteFilter() {
        return enumPreference(FILTER, FavoriteLists.Group.ALL);
    }

    void filterFavorites(FavoriteLists.Group group) { prefs.edit().putString(FILTER, group.name()).apply(); }

    FavoriteLists.Sort favoriteOrder() { return enumPreference(SORT, FavoriteLists.Sort.ADDED); }

    void orderFavorites(FavoriteLists.Sort sort) { prefs.edit().putString(SORT, sort.name()).apply(); }

    FavoriteLists.Group category(Show show) {
        try {
            JSONObject record = new JSONObject(stars.getString(key(stars, show), "{}"));
            FavoriteLists.Group group = FavoriteLists.Group.valueOf(record.optString("category", "DEFAULT"));
            if (group != FavoriteLists.Group.ALL) return group;
        } catch (JSONException | IllegalArgumentException ignored) { /* Older or unknown category. */ }
        return FavoriteLists.Group.DEFAULT;
    }

    void classify(Show show, FavoriteLists.Group group) {
        if (!favorite(show) || group == FavoriteLists.Group.ALL) return;
        String id = key(stars, show);
        try {
            JSONObject record = new JSONObject(stars.getString(id, "{}"));
            stars.edit().putString(id, record.put("category", group.name()).toString()).apply();
        } catch (JSONException ignored) { /* Keep the original record if unreadable. */ }
    }

    void toggle(Show show) {
        selectFavorites(Collections.singletonList(show), favorite(show)
                ? Collections.emptySet() : Collections.singleton(show.source));
    }

    // Positive season and episode numbers sort lexicographically in one preference value.
    static long order(int season, int number) {
        return season > 0 && number > 0 ? ((long) season << 32) | number : 0;
    }

    /** Called on the UI thread. Only a change visible on the poster needs a redraw. */
    boolean observe(Details details) {
        if (details == null) return false;
        String id = key(stars, details.show);
        if (!stars.contains(id)) return false;
        long highest = 0;
        for (Episode episode : details.episodes) {
            if (episode.confirmed()) highest = Math.max(highest, order(episode.season, episode.number));
        }
        if (highest == 0) return false;
        long baseline = stars.getLong(BASELINE + id, 0);
        String history = key(progress, details.show);
        if (baseline == 0) {
            stars.edit().putLong(BASELINE + id, Math.max(highest, played(history))).apply();
            return false;
        }
        if (highest <= baseline || highest <= stars.getLong(LATEST + id, 0)
                || highest <= progress.getLong(PLAYED + history, 0)) return false;
        stars.edit().putLong(LATEST + id, highest).apply();
        return true;
    }

    Episode newEpisode(Show show) {
        long latest = stars.getLong(LATEST + key(stars, show), 0);
        if (latest == 0 || latest <= progress.getLong(PLAYED + key(progress, show), 0)) return null;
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

    private static String positionPrefix(String id) { return "pos:" + id + ":"; }

    private static String episodeKey(String id, Episode episode) {
        return positionPrefix(id) + episode.season + ":" + episode.number;
    }

    /** A history card represents all episodes of one show on one provider. */
    void removeHistory(Show show) {
        String id = key(progress, show);
        if (!progress.contains(id)) return;
        String star = key(stars, show);
        long baseline = stars.getLong(BASELINE + star, 0);
        long seen = played(id);
        // Keep acknowledged releases from reappearing as new when watch data is erased.
        if (baseline > 0 && seen > baseline) {
            SharedPreferences.Editor alerts = stars.edit().putLong(BASELINE + star, seen);
            if (stars.getLong(LATEST + star, 0) <= seen) alerts.remove(LATEST + star);
            alerts.apply();
        }
        SharedPreferences.Editor edit = progress.edit().remove(id).remove(PLAYED + id);
        String prefix = positionPrefix(id);
        for (String name : progress.getAll().keySet()) {
            if (name.startsWith(prefix) && name.substring(prefix.length()).matches("[0-9]+:[0-9]+"))
                edit.remove(name);
        }
        edit.apply();
    }

    /** Hide the sources represented by this card. A new playback record clears the flag. */
    void hideContinuing(List<Show> variants) {
        SharedPreferences.Editor edit = progress.edit();
        for (Show show : variants) {
            String id = key(progress, show);
            String saved = progress.getString(id, null);
            if (saved == null) continue;
            try {
                edit.putString(id, new JSONObject(saved).put("hidden", true).toString());
            } catch (JSONException ignored) { /* Leave unreadable history untouched. */ }
        }
        edit.apply();
    }

    void saveProgress(Details details, int index, long position, long duration, boolean completed) {
        Episode episode = details.episodes.get(index);
        if (completed) saveCompleted(details, episode, duration, progress.edit());
        else saveProgress(details.show, episode, position, duration, false, details.nextIndex(index) >= 0);
    }

    /** The old hasNext flag also includes gaps and unverified pages. Only name an exact successor. */
    private void saveCompleted(Details details, Episode episode, long duration, SharedPreferences.Editor edit) {
        int next = DetailSelection.shortcut(details, details.show.id(), episode.season, episode.number, true, 0);
        boolean more = details.resumeIndex(episode.season, episode.number, true) >= 0;
        saveProgress(details.show, episode, 0, duration, true, more,
                next >= 0 ? details.episodes.get(next).number : 0, edit);
    }

    void saveProgress(Show show, Episode episode, long positionMs, long durationMs,
                      boolean completed, boolean hasNext) {
        saveProgress(show, episode, positionMs, durationMs, completed, hasNext, 0, progress.edit());
    }

    private void saveProgress(Show show, Episode episode, long positionMs, long durationMs,
                              boolean completed, boolean hasNext, int nextEpisode, SharedPreferences.Editor edit) {
        try {
            long position = completed ? 0 : PlayerRules.resume(positionMs, durationMs);
            JSONObject value = entry(show).put("season", episode.season).put("number", episode.number)
                    .put("position", position).put("duration", durationMs).put("completed", completed)
                    .put("hasNext", hasNext);
            if (nextEpisode > 0) value.put("nextEpisode", nextEpisode);
            String id = key(progress, show);
            long highest = played(id);
            if (started(positionMs, completed) && episode.confirmed())
                highest = Math.max(highest, order(episode.season, episode.number));
            edit.putString(id, value.toString()).putLong(PLAYED + id, highest)
                    .putLong(episodeKey(id, episode), completed ? WATCHED : position).apply();
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    long position(Show show, Episode episode) {
        return Math.max(0, progress.getLong(episodeKey(key(progress, show), episode), 0));
    }

    boolean watched(Show show, Episode episode) {
        return progress.getLong(episodeKey(key(progress, show), episode), 0) == WATCHED;
    }

    /** Mark confirmed entries in a single edit, keeping an unrelated later resume point intact. */
    void markWatched(Details details, Episode target, boolean entireSeason) {
        if (!target.confirmed()) return;
        Show show = details.show;
        String id = key(progress, show);
        SharedPreferences.Editor edit = progress.edit();
        Episode lastMarked = null;
        for (Episode episode : details.episodes) {
            if (!episode.confirmed() || episode.season != target.season
                    || (!entireSeason && episode.number != target.number)) continue;
            edit.putLong(episodeKey(id, episode), WATCHED);
            if (lastMarked == null || episode.number > lastMarked.number) lastMarked = episode;
        }
        if (lastMarked == null) return;
        Record last = last(show);
        long highest = order(lastMarked.season, lastMarked.number);
        if (last != null && order(last.season, last.number) > highest) {
            edit.putLong(PLAYED + id, Math.max(played(id), highest)).apply();
            return;
        }
        saveCompleted(details, lastMarked, 0, edit);
    }

    static final class Record {
        final Show show;
        final int season, number, nextEpisode;
        final long time, position, duration;
        final boolean completed, hasNext, hidden;

        private Record(JSONObject obj) throws JSONException {
            show = Show.fromJson(obj.getJSONObject("show"));
            season = obj.optInt("season");
            number = obj.optInt("number");
            time = obj.optLong("time");
            position = obj.optLong("position");
            duration = obj.optLong("duration");
            completed = obj.optBoolean("completed");
            hasNext = obj.optBoolean("hasNext");
            hidden = obj.optBoolean("hidden");
            int next = obj.optInt("nextEpisode");
            nextEpisode = completed && hasNext && next > 0 && next == number + 1 ? next : 0;
        }

        static Record read(String data) {
            if (data == null) return null;
            try { return new Record(new JSONObject(data)); }
            catch (JSONException invalid) { return null; }
        }
    }

    Record last(Show show) { return Record.read(progress.getString(key(progress, show), null)); }

    List<Show> history() { return ordered(progress, false); }
    List<Show> continuing() { return ordered(progress, true); }
    List<Show> favorites() { return ordered(stars, false); }

    private static List<Show> ordered(SharedPreferences store, boolean unfinishedOnly) {
        List<Record> records = new ArrayList<>();
        for (Object raw : store.getAll().values()) {
            if (!(raw instanceof String)) continue;
            Record item = Record.read((String) raw);
            if (item != null && (!unfinishedOnly || !item.hidden && (!item.completed || item.hasNext)))
                records.add(item);
        }
        records.sort(Comparator.comparingLong((Record item) -> item.time).reversed());
        List<Show> items = new ArrayList<>();
        for (Record item : records) items.add(item.show);
        return items;
    }
}
