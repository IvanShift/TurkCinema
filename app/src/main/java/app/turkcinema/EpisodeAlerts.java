package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import app.turkcinema.Models.Show;
import java.util.ArrayList;
import java.util.List;

/** Device-only opt-in. Foreground badges and watch progress are independent from system alerts. */
final class EpisodeAlerts {
    static final List<Integer> OPTIONS = RefreshSchedule.intervals(12 * 60, 24 * 60);
    private static final String INTERVAL = "minutes", MUTED = "mute:", SENT = "sent:", CHECKED = "checked";
    private static final String OFFERED = "offered";
    final SharedPreferences store;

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

    /** A stored interval is a decision too, even if the viewer chose to turn the checks off. */
    boolean undecided() { return !store.contains(INTERVAL) && !store.contains(OFFERED); }

    void offered() { store.edit().putLong(OFFERED, 1).apply(); }

    boolean muted(Show show) { return store.contains(MUTED + show.id()); }

    boolean allMuted(List<Show> saved) {
        for (Show show : saved) if (!muted(show)) return false;
        return !saved.isEmpty();
    }

    /** One entry per show with all its saved sites, so that a single choice covers them again. */
    List<List<Show>> silent(List<Show> saved) {
        ShowGroups groups = ShowGroups.of(saved, List.of(), saved, null);
        List<List<Show>> silent = new ArrayList<>();
        for (Show card : groups.posters()) {
            List<Show> sites = groups.variants(card);
            if (sites.stream().anyMatch(this::muted)) silent.add(sites);
        }
        return silent;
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

    boolean shouldNotify(Show show, NewEpisodes release, ShowGroups groups) {
        if (!include(show) || release == null) return false;
        long order = release.order();
        // Grouping is only for matching alerts. Never copy watch positions across providers.
        for (Show item : groups.variants(show)) {
            long sent = store.getLong(SENT + item.id(), 0);
            // A slower site reaches the same season later. Another season can be numbered differently there.
            if (sent >= order && (item.id().equals(show.id()) || (int) (sent >>> 32) == release.season)) return false;
        }
        return true;
    }

    void sent(Show show, NewEpisodes release) {
        store.edit().putLong(SENT + show.id(), release.order()).apply();
    }

    /** Android can stop a long scan. Continue after the last visited show instead of restarting the list. */
    List<Show> rotate(List<Show> favorites) {
        String last = store.getString(CHECKED, "");
        for (int i = 0; i < favorites.size(); i++) {
            if (!favorites.get(i).id().equals(last)) continue;
            List<Show> order = new ArrayList<>(favorites.subList(i + 1, favorites.size()));
            order.addAll(favorites.subList(0, i + 1));
            return order;
        }
        return favorites;
    }

    void visited(Show show) { store.edit().putString(CHECKED, show.id()).apply(); }
}
