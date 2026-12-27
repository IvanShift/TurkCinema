package app.turkcinema;

import app.turkcinema.Models.Show;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Presentation-only grouping. Filter first, retain every site's own identity and season numbering. */
final class ShowGroups {
    // Some providers put the original Turkish title in brackets or after a slash.
    // Explicit Latin ranges keep Turkish letters compatible with the Android 9 regex engine.
    private static final Pattern ORIGINAL = Pattern.compile(
            "^(.+?)(?:\\s*\\(([A-Za-zÀ-ÖØ-öø-ÿĀ-ɏ][A-Za-zÀ-ÖØ-öø-ÿĀ-ɏ .’'\\-]*)\\)|\\s+/\\s+([A-Za-zÀ-ÖØ-öø-ÿĀ-ɏ][A-Za-zÀ-ÖØ-öø-ÿĀ-ɏ .’'\\-]*))\\s*$");
    private static final Pattern YEAR = Pattern.compile("(?:19|20)[0-9]{2}");

    private final List<Show> cards = new ArrayList<>();
    private final Map<String, Group> byId = new HashMap<>();

    private static final class Group {
        final List<Show> variants;
        Show preferred, latest, favorite;

        Group(List<Show> variants) {
            this.variants = Collections.unmodifiableList(variants);
        }
    }

    private static final class Title {
        final Show show;
        final String name, original;

        Title(Show show) {
            this.show = show;
            Matcher match = ORIGINAL.matcher(show.title);
            if (match.matches() && match.group(1).codePoints().anyMatch(c -> c >= 'А' && c <= 'я')) {
                name = Catalog.normalized(match.group(1));
                original = Catalog.normalized(match.group(2) == null ? match.group(3) : match.group(2));
            } else {
                name = Catalog.normalized(show.title);
                original = "";
            }
        }
    }

    static ShowGroups of(List<Show> visible, List<Show> history, List<Show> favorites, Show focused) {
        ShowGroups index = new ShowGroups();
        Map<String, Show> unique = new LinkedHashMap<>();
        for (Show show : visible) unique.putIfAbsent(show.id(), show);
        Map<String, List<Title>> titles = new HashMap<>();
        for (Show show : unique.values()) {
            Title item = new Title(show);
            titles.computeIfAbsent(item.name, key -> new ArrayList<>()).add(item);
        }
        for (List<Title> bucket : titles.values()) index.match(bucket);
        // The first visible occurrence defines the card slot. An incoming source must not steal focus.
        Map<String, Integer> watched = ranks(history), starred = ranks(favorites);
        String keep = focused == null ? "" : focused.id();
        for (Show item : unique.values()) {
            Group group = index.byId.get(item.id());
            if (group.preferred != null) continue;
            group.latest = first(group.variants, watched);
            group.favorite = first(group.variants, starred);
            group.preferred = group.latest != null ? group.latest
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

    private void match(List<Title> bucket) {
        Map<String, List<Title>> years = new HashMap<>();
        for (Title title : bucket)
            years.computeIfAbsent(title.show.year.trim(), key -> new ArrayList<>()).add(title);
        // A missing year must never form a bridge between distinct remakes.
        List<Title> unknown = years.get("");
        if (unknown != null && years.size() > 2) {
            for (Title title : unknown) single(title.show);
            years.remove("");
        } else if (unknown != null) {
            String name = bucket.get(0).name;
            boolean distinctive = name.length() >= 8 && name.contains(" ");
            if (distinctive || (years.size() == 2 && name.length() >= 7)) {
                combine(bucket);
                return;
            }
            for (Title title : unknown) single(title.show);
            years.remove("");
        }
        for (Map.Entry<String, List<Title>> row : years.entrySet()) {
            if (YEAR.matcher(row.getKey()).matches()) combine(row.getValue());
            else for (Title title : row.getValue()) single(title.show);
        }
    }

    private void combine(List<Title> candidates) {
        Set<String> sites = new HashSet<>(), originals = new HashSet<>();
        List<Show> variants = new ArrayList<>();
        for (Title title : candidates) {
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

    List<Show> variants(Show show) {
        Group group = byId.get(show.id());
        return group == null ? Collections.singletonList(show) : group.variants;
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
