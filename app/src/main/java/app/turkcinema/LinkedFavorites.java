package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.*;

/** A detail card controls one snapshot of enabled, verified provider matches. */
final class LinkedFavorites {
    private final Library library;
    final List<Show> items;

    private LinkedFavorites(Library library, List<Show> items) {
        this.library = library;
        this.items = items;
    }

    static LinkedFavorites of(Library library, Show current, List<Show> candidates, Set<String> enabled) {
        // A saved page can outlive its provider or the user's selection. Keep it editable locally.
        List<Show> own = Collections.singletonList(current);
        if (!enabled.contains(current.source)) return new LinkedFavorites(library, own);
        List<Show> known = SearchIndex.combine(enabled, own, candidates);
        List<Show> none = Collections.emptyList();
        return new LinkedFavorites(library, ShowGroups.of(known, none, none, current).variants(current));
    }

    List<Show> saved() {
        List<Show> saved = new ArrayList<>();
        for (Show item : items) if (library.favorite(item)) saved.add(item);
        return saved;
    }

    Set<String> selected() {
        Set<String> result = new LinkedHashSet<>();
        for (Show item : saved()) result.add(item.source);
        return result;
    }

    boolean all() {
        for (Show item : items) if (!library.favorite(item)) return false;
        return true;
    }

    void toggle() {
        if (all()) apply(Collections.emptySet());
        else library.followSources(items);
    }

    void apply(Set<String> selected) {
        // A filtered grid may show only one of several starred sites. Keep the other stars
        // and record exclusions on them, so automatic discovery cannot undo this removal.
        List<Show> saved = library.favorites();
        List<Show> scope = new ArrayList<>(items);
        scope.addAll(saved);
        ShowGroups groups = ShowGroups.of(scope, Collections.emptyList(), saved, null);
        List<Show> affected = new ArrayList<>(items);
        Set<String> kept = new HashSet<>(selected);
        for (Show other : groups.variants(items.get(0))) {
            if (items.stream().noneMatch(item -> item.id().equals(other.id())) && library.favorite(other)) {
                affected.add(other);
                kept.add(other.source);
            }
        }
        library.selectFavorites(affected, kept);
    }
}
