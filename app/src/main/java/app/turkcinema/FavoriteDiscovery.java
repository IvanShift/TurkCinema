package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.*;

/** Match whole batches so a late provider can disambiguate remakes before any favorites change. */
final class FavoriteDiscovery {
    private final List<List<Show>> candidates = new ArrayList<>();

    static FavoriteDiscovery match(List<Show> saved, List<Show> page, Set<String> enabled) {
        FavoriteDiscovery result = new FavoriteDiscovery();
        if (saved.isEmpty() || page.isEmpty() || enabled.size() < 2) return result;
        List<Show> known = SearchIndex.combine(enabled, saved, page);
        ShowGroups groups = ShowGroups.of(known, Collections.emptyList(), saved, null);
        Set<String> existing = new HashSet<>();
        for (Show item : saved) existing.add(item.id());
        for (Show card : groups.posters()) {
            if (groups.favorite(card) == null) continue;
            List<Show> items = groups.variants(card);
            for (Show item : items) {
                if (existing.contains(item.id())) continue;
                result.candidates.add(items);
                break;
            }
        }
        return result;
    }

    /** Reread picks and mute state on the UI thread. Never recreate a group removed during matching. */
    List<Show> apply(Library library, EpisodeAlerts alerts) {
        List<Show> added = new ArrayList<>();
        for (List<Show> items : candidates) {
            Set<String> excluded = library.exclusions(items);
            List<Show> before = new ArrayList<>(), included = new ArrayList<>();
            for (Show item : items) {
                if (library.favorite(item)) before.add(item);
                if (!excluded.contains(item.source)) included.add(item);
            }
            if (before.isEmpty() || included.size() <= before.size()) continue;
            library.followSources(included);
            included.removeAll(before);
            alerts.inherit(before, included);
            added.addAll(included);
        }
        return added;
    }
}
