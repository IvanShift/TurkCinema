package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.*;

/** Device-local library. The last episode pointer and its position are updated atomically. */
final class Library extends LibrarySettings {
    static final String SETTINGS = "settings", WATCH = "watch", FAVORITES = "favorites";
    static final String EXCLUDED = "excludedSources";
    static final String BASELINE = "baseline:", LATEST = "latest:";
    static final String PLAYED = "played:", POSITION = "pos:", LENGTH = "length:";
    private static final long WATCHED = -1L;

    private final SharedPreferences progress;
    private final FavoriteStore stars;

    Library(Context context) {
        this(context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE),
                context.getSharedPreferences(WATCH, Context.MODE_PRIVATE),
                context.getSharedPreferences(FAVORITES, Context.MODE_PRIVATE));
    }

    Library(SharedPreferences prefs, SharedPreferences progress, SharedPreferences stars) {
        super(prefs);
        this.progress = progress;
        this.stars = new FavoriteStore(stars);
    }

    static Context localized(Context base) {
        Library library = new Library(base);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag(library.language()));
        android.util.DisplayMetrics metrics = base.getResources().getDisplayMetrics();
        config.densityDpi = InputMode.density(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi);
        return base.createConfigurationContext(config);
    }

    // Pre-0.7 path-based records can use the www spelling. Keep the original
    // record and its related keys together without rewriting saved episodes.
    static String key(SharedPreferences store, Show show) {
        String id = show.id();
        String prefix = show.source + ":https://";
        if (!id.startsWith(prefix) || store.contains(id)) return id;
        String legacy = prefix + "www." + id.substring(prefix.length());
        return store.contains(legacy) ? legacy : id;
    }

    boolean favorite(Show show) { return stars.contains(show); }

    void followSources(List<Show> variants) {
        Set<String> selected = new HashSet<>();
        for (Show item : variants) selected.add(item.source);
        selectFavorites(variants, selected);
    }

    Set<String> exclusions(List<Show> variants) { return stars.exclusions(variants); }

    void selectFavorites(List<Show> variants, Set<String> selected) { stars.select(variants, selected); }

    /** Caller verifies the show group and asks before using a different site's timeline. */
    int transferIndex(Details target, Record saved) {
        if (saved == null || saved.completed || saved.position <= 0
                || saved.show.source.equals(target.show.source)) return -1;
        int match = DetailSelection.shortcut(target, target.show.id(), saved.season, saved.number, false, 0);
        if (match < 0) return -1;
        Episode episode = target.episodes.get(match);
        return watched(target.show, episode) || position(target.show, episode) > 0 ? -1 : match;
    }

    FavoriteLists.Group category(Show show) { return stars.category(show); }

    void classify(Show show, FavoriteLists.Group group) { stars.classify(show, group); }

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
        String history = key(progress, details.show);
        return stars.observe(details, progress.getLong(PLAYED + history, 0), () -> played(history));
    }

    /** Everything after the starting point of a favorite and the furthest episode watched on this site. */
    NewEpisodes newEpisodes(Show show) { return newEpisodes(show, Collections.emptyList()); }

    /**
     * Matching sites share the earliest starting point and the furthest watched episode, so that each of them
     * names the same range. A site that numbers its seasons differently cannot be compared.
     */
    NewEpisodes newEpisodes(Show show, List<Show> variants) {
        long latest = stars.latest(show), start = stars.baseline(show);
        long played = progress.getLong(PLAYED + key(progress, show), 0);
        for (Show variant : variants) {
            long from = stars.baseline(variant), watched = progress.getLong(PLAYED + key(progress, variant), 0);
            if (from >>> 32 == latest >>> 32) start = Math.min(start, from);
            if (watched >>> 32 == latest >>> 32) played = Math.max(played, watched);
        }
        return NewEpisodes.between(Math.max(start, played), latest);
    }

    /** Sites list the same episodes. Count them on the one that is furthest ahead instead of adding them up. */
    Show newest(List<Show> variants) {
        Set<String> enabled = enabledSources().keySet();
        Show lead = null;
        NewEpisodes best = null;
        long watched = 0;
        for (Show show : variants) {
            NewEpisodes fresh = enabled.contains(show.source) ? newEpisodes(show, variants) : null;
            if (fresh == null || best != null && fresh.order() < best.order()) continue;
            Record last = last(show);
            long time = last == null ? 0 : last.time;
            // Of equally complete sites, stay with the one used last.
            if (best == null || fresh.order() > best.order() || time > watched) {
                lead = show;
                best = fresh;
                watched = time;
            }
        }
        return lead;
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

    static JSONObject entry(Show show) {
        try {
            return new JSONObject().put("show", show.toJson()).put("time", System.currentTimeMillis());
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private static String episodeKey(String id, Episode episode) { return episodeKey(POSITION, id, episode); }

    private static String episodeKey(String kind, String id, Episode episode) {
        return kind + id + ":" + episode.season + ":" + episode.number;
    }

    /** A history card represents all episodes of one show on one provider. */
    void removeHistory(Show show) {
        String id = key(progress, show);
        if (!progress.contains(id)) return;
        long seen = played(id);
        stars.acknowledge(show, seen);
        // The erased record also settled the same season on matching sites.
        for (Show variant : ShowGroups.arrivals(this).variants(show)) {
            long reached = Math.max(stars.baseline(variant), stars.latest(variant));
            if (reached >>> 32 == seen >>> 32) stars.acknowledge(variant, seen);
        }
        SharedPreferences.Editor edit = progress.edit().remove(id).remove(PLAYED + id);
        for (String name : progress.getAll().keySet()) {
            for (String kind : new String[]{POSITION, LENGTH}) {
                String prefix = kind + id + ":";
                if (name.startsWith(prefix) && name.substring(prefix.length()).matches("[0-9]+:[0-9]+"))
                    edit.remove(name);
            }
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
        if (completed) saveCompleted(details, episode, duration, false, progress.edit());
        else saveProgress(details.show, episode, position, duration, false, details.nextIndex(index) >= 0);
    }

    /** The old hasNext flag also includes gaps and unverified pages. Only name an exact successor. */
    private void saveCompleted(Details details, Episode episode, long duration, boolean hidden,
                               SharedPreferences.Editor edit) {
        int next = DetailSelection.shortcut(details, details.show.id(), episode.season, episode.number, true, 0);
        boolean more = details.resumeIndex(episode.season, episode.number, true) >= 0;
        saveProgress(details.show, episode, 0, duration, true, more,
                next >= 0 ? details.episodes.get(next).number : 0, hidden, edit);
    }

    void saveProgress(Show show, Episode episode, long positionMs, long durationMs,
                      boolean completed, boolean hasNext) {
        saveProgress(show, episode, positionMs, durationMs, completed, hasNext, 0, false, progress.edit());
    }

    private void saveProgress(Show show, Episode episode, long positionMs, long durationMs,
                              boolean completed, boolean hasNext, int nextEpisode, boolean hidden,
                              SharedPreferences.Editor edit) {
        String id = key(progress, show);
        // A site's fallback player carries no episode number. Keep the numbered bookmark instead.
        if (episode.standalone() && played(id) > order(episode.season, episode.number)) return;
        try {
            long position = completed ? 0 : PlayerRules.resume(positionMs, durationMs);
            JSONObject value = entry(show).put("season", episode.season).put("number", episode.number)
                    .put("position", position).put("duration", durationMs).put("completed", completed)
                    .put("hasNext", hasNext);
            if (nextEpisode > 0) value.put("nextEpisode", nextEpisode);
            if (hidden) value.put("hidden", true);
            long highest = played(id);
            if (started(positionMs, completed) && episode.confirmed())
                highest = Math.max(highest, order(episode.season, episode.number));
            if (durationMs > 0) edit.putLong(episodeKey(LENGTH, id, episode), durationMs);
            edit.putString(id, value.toString()).putLong(PLAYED + id, highest)
                    .putLong(episodeKey(id, episode), completed ? WATCHED : position).apply();
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    long position(Show show, Episode episode) {
        return Math.max(0, progress.getLong(episodeKey(key(progress, show), episode), 0));
    }

    /** Earlier versions and backups know only the length of the last episode. */
    long length(Show show, Episode episode, Record last) {
        long saved = progress.getLong(episodeKey(LENGTH, key(progress, show), episode), 0);
        return saved > 0 || last == null || last.season != episode.season || last.number != episode.number
                ? saved : last.duration;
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
        // Only playback returns a hidden show to the Continue shelf.
        saveCompleted(details, lastMarked, 0, last != null && last.hidden, edit);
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
    List<Show> favorites() { return stars.list(); }

    static List<Show> ordered(SharedPreferences store, boolean unfinishedOnly) {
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
