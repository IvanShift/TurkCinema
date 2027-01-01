package app.turkcinema;

import app.turkcinema.Models.Show;

import java.util.*;

/** Presentation-only grouping. Filter first, retain every site's own identity and season numbering. */
final class ShowGroups {
    private final List<Show> cards = new ArrayList<>();
    private final Map<String, Group> byId = new HashMap<>();

    private static final class Group {
        final List<Show> variants;
        Show preferred, latest, favorite;

        Group(List<Show> variants) {
            this.variants = Collections.unmodifiableList(variants);
        }
    }

    static ShowGroups catalogue(List<Show> page, List<Show> known, List<Show> history, List<Show> favorites,
                                Show focused, Set<String> enabled, String site, String genre, String year) {
        List<Show> visible = Catalog.filter(page, site, genre, year);
        visible.removeIf(item -> !enabled.contains(item.source));
        // An off-page match can supply an action but never a new tile or a position on this page.
        List<Show> extras = visible.isEmpty() || !site.isEmpty() ? Collections.emptyList()
                : Catalog.filter(SearchIndex.combine(enabled, known, history, favorites), site, genre, year);
        return build(visible, history, favorites, focused, extras);
    }

    private boolean scoped;
    private final Set<String> page = new HashSet<>();

    boolean catalogueCard(Show show) {
        Group group = byId.get(show.id());
        return scoped && group != null && group.preferred != null;
    }

    static ShowGroups of(List<Show> visible, List<Show> history, List<Show> favorites, Show focused) {
        return build(visible, history, favorites, focused, null);
    }

    /** Stories with new episodes. Each card opens the site that is furthest ahead, as counted on its badge. */
    static ShowGroups arrivals(Library library) {
        List<Show> favorites = library.favorites(), history = library.history(), saved = new ArrayList<>(favorites);
        saved.addAll(history);
        ShowGroups index = of(saved, history, favorites, null);
        List<Show> stories = new ArrayList<>(index.cards);
        index.cards.clear();
        for (Show story : stories) {
            Show lead = library.newest(index.variants(story));
            index.byId.get(story.id()).preferred = lead;
            if (lead != null) index.cards.add(lead);
        }
        return index;
    }

    /** The card that represents this show, or null for a story without new episodes in an arrivals index. */
    Show lead(Show show) {
        Group group = byId.get(show.id());
        return group == null ? null : group.preferred;
    }

    private static ShowGroups build(List<Show> visible, List<Show> history, List<Show> favorites,
                                    Show focused, List<Show> extras) {
        ShowGroups index = new ShowGroups();
        index.scoped = extras != null;
        Map<String, Show> unique = new LinkedHashMap<>();
        for (Show show : visible) unique.putIfAbsent(show.id(), show);
        index.page.addAll(unique.keySet());
        if (extras != null) for (Show show : extras) unique.putIfAbsent(show.id(), show);
        Map<String, List<ShowIdentity>> titles = new LinkedHashMap<>();
        Map<String, String> originals = new HashMap<>();
        Map<String, String> translations = new HashMap<>();
        List<ShowIdentity> labels = new ArrayList<>();
        for (Show show : unique.values()) {
            ShowIdentity item = new ShowIdentity(show);
            labels.add(item);
            // Use the original only with a matching year and the same sequel number.
            if (item.year > 0 && item.original.length() >= 5) {
                String original = item.year + ":" + item.original + ":" + item.numbers;
                originals.merge(original, item.name, (a, b) -> a.compareTo(b) <= 0 ? a : b);
                translations.merge(item.year + ":" + item.name, original, (a, b) -> a.equals(b) ? a : "");
            }
        }
        for (ShowIdentity item : labels) {
            // A provider may omit the original title. Use a translation only if its identity is unique.
            String title = item.name;
            if (!translations.isEmpty()) {
                String original = translations.get(item.year + ":" + item.name);
                title = originals.getOrDefault(original, item.name);
            }
            titles.computeIfAbsent(title, key -> new ArrayList<>()).add(item);
        }
        for (List<ShowIdentity> bucket : titles.values()) index.match(bucket);
        // The first visible occurrence defines the card slot. An incoming source must not steal focus.
        Map<String, Integer> watched = ranks(history), starred = ranks(favorites);
        String keep = focused == null ? "" : focused.id();
        for (Show item : visible) {
            Group group = index.byId.get(item.id());
            if (group.preferred != null) continue;
            group.latest = first(group.variants, watched);
            group.favorite = first(group.variants, starred);
            group.preferred = index.scoped ? item : group.latest != null ? group.latest
                    : group.favorite != null ? group.favorite : item;
            for (Show variant : group.variants) if (variant.id().equals(keep)) group.preferred = variant;
            index.cards.add(group.preferred);
        }
        return index;
    }

    private static Map<String, Integer> ranks(List<Show> newestFirst) {
        Map<String, Integer> order = new HashMap<>();
        for (Show item : newestFirst) order.putIfAbsent(item.id(), order.size());
        return order;
    }

    private static Show first(List<Show> items, Map<String, Integer> order) {
        Show result = null;
        int best = Integer.MAX_VALUE;
        for (Show item : items) {
            int rank = order.getOrDefault(item.id(), Integer.MAX_VALUE);
            if (rank < best) { best = rank; result = item; }
        }
        return result;
    }

    private void match(List<ShowIdentity> bucket) {
        if (bucket.size() == 1) { single(bucket.get(0).show); return; }
        Set<Integer> premieres = new HashSet<>();
        for (ShowIdentity title : bucket)
            if (title.year != 0 && !title.categoryYear) premieres.add(title.year);
        int premiere = premieres.size() == 1 ? premieres.iterator().next() : 0;
        Map<Integer, List<ShowIdentity>> years = new LinkedHashMap<>();
        for (ShowIdentity title : bucket) {
            int year = title.year;
            // A recent activity tag can lag the premiere by several seasons. It cannot bridge remakes.
            if (title.categoryYear && premiere != 0 && title.distinctive()
                    && year >= premiere - 1 && year <= premiere + 3) year = premiere;
            years.computeIfAbsent(year, key -> new ArrayList<>()).add(title);
        }
        List<ShowIdentity> undated = years.remove(0);
        if (undated != null) {
            ShowIdentity first = bucket.get(0);
            boolean supported = years.size() == 1 && (first.name.length() >= 7
                    || first.name.length() >= 4 && bucket.size() - undated.size() >= 2);
            if (years.size() <= 1 && (first.distinctive() || supported)) {
                combine(bucket);
                return;
            }
            for (ShowIdentity title : undated) single(title.show);
        }
        for (List<ShowIdentity> row : years.values()) combine(row);
    }

    /** A second off-page listing of a site is ambiguous. It must not split cards already on this page. */
    private List<ShowIdentity> withoutDuplicates(List<ShowIdentity> candidates) {
        Map<String, Integer> counts = new HashMap<>();
        for (ShowIdentity title : candidates) counts.merge(title.show.source, 1, Integer::sum);
        List<ShowIdentity> kept = new ArrayList<>();
        for (ShowIdentity title : candidates) {
            if (page.contains(title.show.id()) || counts.get(title.show.source) == 1) kept.add(title);
            else single(title.show);
        }
        return kept;
    }

    private void combine(List<ShowIdentity> candidates) {
        if (scoped) candidates = withoutDuplicates(candidates);
        if (candidates.isEmpty()) return;
        Set<String> sites = new HashSet<>(), originals = new HashSet<>();
        List<Show> variants = new ArrayList<>();
        for (ShowIdentity title : candidates) {
            sites.add(title.show.source);
            if (!title.original.isEmpty()) originals.add(title.original);
            variants.add(title.show);
        }
        if (candidates.get(0).name.isEmpty() || sites.size() != variants.size() || originals.size() > 1) {
            for (Show show : variants) single(show);
            return;
        }
        Group group = new Group(variants);
        for (Show show : variants) byId.put(show.id(), group);
    }

    private void single(Show item) {
        byId.put(item.id(), new Group(Collections.singletonList(item)));
    }

    List<Show> posters() { return Collections.unmodifiableList(cards); }

    /** combine() only accepts a single unambiguous page for each distinct source. */
    int siteCount(Show show) { return variants(show).size(); }

    /** Saved groups can still include sources that have since been disabled. */
    boolean covers(Show show, Set<String> enabled) {
        int matches = 0;
        for (Show item : variants(show)) if (enabled.contains(item.source)) matches++;
        return matches == enabled.size();
    }

    List<Show> variants(Show show) {
        Group group = byId.get(show.id());
        return group == null ? Collections.singletonList(show) : group.variants;
    }

    /** Borrow only the image from a confirmed alternative. Navigation keeps the selected page. */
    Show artwork(Show show) {
        if (show == null || hasPoster(show)) return show;
        for (Show variant : variants(show)) {
            if (hasPoster(variant)) return variant;
        }
        return show;
    }

    private static boolean hasPoster(Show show) {
        return show.poster != null && !show.poster.isEmpty();
    }

    static boolean sameArtwork(Show a, Show b) {
        return a == b || a != null && b != null && a.source.equals(b.source)
                && Objects.equals(a.poster, b.poster);
    }

    Show latest(Show show) {
        Group group = byId.get(show.id());
        return group == null ? null : group.latest;
    }

    Show favorite(Show show) {
        Group group = byId.get(show.id());
        return group == null ? null : group.favorite;
    }
}
