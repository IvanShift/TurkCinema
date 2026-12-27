package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import java.util.List;

/** Device-only opt-in. Foreground badges and watch progress are independent from system alerts. */
final class EpisodeAlerts {
    static final List<Integer> OPTIONS = RefreshSchedule.intervals(12 * 60, 24 * 60);
    private static final String INTERVAL = "minutes", MUTED = "mute:", SENT = "sent:";
    private final SharedPreferences store;

    EpisodeAlerts(Context context) {
        this(context.getSharedPreferences("episodeAlerts", Context.MODE_PRIVATE));
    }

    EpisodeAlerts(SharedPreferences store) { this.store = store; }

    static boolean valid(int minutes) {
        return minutes > 0 && OPTIONS.contains(minutes);
    }

    int minutes() {
        long minutes = store.getLong(INTERVAL, 0);
        return minutes == (int) minutes && valid((int) minutes) ? (int) minutes : 0;
    }

    void interval(int minutes) {
        store.edit().putLong(INTERVAL, valid(minutes) ? minutes : 0).apply();
    }

    boolean muted(Show show) { return store.contains(MUTED + show.id()); }

    boolean allMuted(List<Show> saved) {
        for (Show show : saved) if (!muted(show)) return false;
        return !saved.isEmpty();
    }

    /** Apply a single choice to all saved matches, including previously mixed selections. */
    void mute(List<Show> saved, boolean muted) {
        SharedPreferences.Editor edit = store.edit();
        for (Show show : saved) {
            String key = MUTED + show.id();
            if (muted) edit.putLong(key, 1);
            else edit.remove(key);
        }
        edit.apply();
    }

    boolean include(Show show) { return minutes() > 0 && !muted(show); }

    void inherit(List<Show> saved, List<Show> added) {
        if (!saved.isEmpty() && !added.isEmpty()) mute(added, allMuted(saved));
    }

    boolean shouldNotify(Show show, Episode release, ShowGroups groups) {
        if (!include(show) || release == null || !release.confirmed()) return false;
        long order = Library.order(release.season, release.number);
        // Grouping is only for matching alerts. Never copy watch positions across providers.
        for (Show item : groups.variants(show)) {
            long sent = store.getLong(SENT + item.id(), 0);
            if (sent == order || item.id().equals(show.id()) && sent > order) return false;
        }
        return true;
    }

    void sent(Show show, Episode release) {
        store.edit().putLong(SENT + show.id(), Library.order(release.season, release.number)).apply();
    }
}
