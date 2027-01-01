package app.turkcinema;

import android.content.SharedPreferences;
import app.turkcinema.FavoriteLists.Group;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.*;
import java.util.function.LongSupplier;
import static app.turkcinema.Library.BASELINE;
import static app.turkcinema.Library.EXCLUDED;
import static app.turkcinema.Library.LATEST;

/** Manages stars, site choices, category and episode markers in the favorites file. */
final class FavoriteStore {
    private static final String CATEGORY = "category";
    private final SharedPreferences stars;

    FavoriteStore(SharedPreferences stars) { this.stars = stars; }

    boolean contains(Show show) { return stars.contains(Library.key(stars, show)); }

    List<Show> list() { return Library.ordered(stars, false); }

    /** Read a selected row once. A damaged record must not be replaced by a fresh favorite. */
    private final class Row {
        final Show show;
        final String key, original;
        final JSONObject data;

        Row(Show show) {
            this.show = show;
            key = Library.key(stars, show);
            original = stars.getString(key, null);
            JSONObject parsed = null;
            if (original != null) {
                try { parsed = new JSONObject(original); }
                catch (JSONException ignored) { /* Preserve the original text. */ }
            }
            data = parsed;
        }

        Group category() {
            if (data != null) {
                try {
                    Group group = Group.valueOf(data.optString(CATEGORY, Group.DEFAULT.name()));
                    if (group != Group.ALL) return group;
                } catch (IllegalArgumentException ignored) { /* A future or legacy category. */ }
            }
            return Group.DEFAULT;
        }

        void include(SharedPreferences.Editor edit, Group inherited, Set<String> excluded) {
            if (original != null && data == null) return;
            try {
                JSONObject value = data != null ? data : Library.entry(show).put(CATEGORY, inherited.name());
                if (excluded.isEmpty()) value.remove(EXCLUDED);
                else value.put(EXCLUDED, new JSONArray(excluded));
                String updated = value.toString();
                if (!updated.equals(original)) edit.putString(key, updated);
            } catch (JSONException ignored) { /* Keep the saved row intact. */ }
        }
    }

    Group category(Show show) { return new Row(show).category(); }

    void classify(Show show, Group group) {
        if (group == Group.ALL) return;
        Row row = new Row(show);
        if (row.data == null) return;
        try {
            stars.edit().putString(row.key, row.data.put(CATEGORY, group.name()).toString()).apply();
        } catch (JSONException ignored) { /* Preserve unreadable local records. */ }
    }

    private List<Row> rows(List<Show> variants) {
        List<Row> result = new ArrayList<>(variants.size());
        for (Show item : variants) result.add(new Row(item));
        return result;
    }

    Set<String> exclusions(List<Show> variants) { return excludedSites(rows(variants)); }

    /** A saved choice takes precedence over stale exclusions from a different site. */
    private Set<String> excludedSites(List<Row> rows) {
        Set<String> excluded = new TreeSet<>();
        for (Row row : rows) {
            if (row.data == null) continue;
            JSONArray sites = row.data.optJSONArray(EXCLUDED);
            if (sites == null) continue;
            for (int i = 0; i < sites.length(); i++) {
                if (sites.opt(i) instanceof String source) excluded.add(source);
            }
        }
        for (Row row : rows) if (row.original != null) excluded.remove(row.show.source);
        return excluded;
    }

    /** Apply every site choice in one edit while preserving existing categories and baselines. */
    void select(List<Show> variants, Set<String> selected) {
        List<Row> rows = rows(variants);
        Set<String> excluded = excludedSites(rows);
        Set<Group> groups = EnumSet.noneOf(Group.class);
        for (Row row : rows) {
            String source = row.show.source;
            if (selected.contains(source)) excluded.remove(source);
            else excluded.add(source);
            if (row.original != null) groups.add(row.category());
        }
        Group inherited = groups.size() == 1 ? groups.iterator().next() : Group.DEFAULT;
        SharedPreferences.Editor edit = stars.edit();
        for (Row row : rows) {
            if (selected.contains(row.show.source)) row.include(edit, inherited, excluded);
            else edit.remove(row.key).remove(BASELINE + row.key).remove(LATEST + row.key);
        }
        edit.apply();
    }

    long latest(Show show) { return stars.getLong(LATEST + Library.key(stars, show), 0); }
    long baseline(Show show) { return stars.getLong(BASELINE + Library.key(stars, show), 0); }

    /** Consult pre-0.6 watch records only when creating the first baseline. */
    boolean observe(Details details, long seen, LongSupplier legacyPlayed) {
        String id = Library.key(stars, details.show);
        if (!stars.contains(id)) return false;
        long highest = 0;
        for (Episode episode : details.episodes) {
            if (episode.confirmed()) highest = Math.max(highest, Library.order(episode.season, episode.number));
        }
        if (highest == 0) return false;
        long baseline = stars.getLong(BASELINE + id, 0);
        if (baseline == 0) {
            stars.edit().putLong(BASELINE + id, Math.max(highest, legacyPlayed.getAsLong())).apply();
            return false;
        }
        if (highest <= baseline || highest <= stars.getLong(LATEST + id, 0) || highest <= seen) return false;
        stars.edit().putLong(LATEST + id, highest).apply();
        return true;
    }

    /** Keep acknowledged releases from reappearing when watch data is erased. */
    void acknowledge(Show show, long seen) {
        String id = Library.key(stars, show);
        long baseline = stars.getLong(BASELINE + id, 0);
        if (baseline <= 0 || seen <= baseline) return;
        SharedPreferences.Editor edit = stars.edit().putLong(BASELINE + id, seen);
        if (stars.getLong(LATEST + id, 0) <= seen) edit.remove(LATEST + id);
        edit.apply();
    }
}
