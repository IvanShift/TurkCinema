package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Pure catalogue operations. Session belongs to the main thread. */
public final class Catalog {
    private Catalog() {}

    static List<Show> mix(Collection<List<Show>> rows) {
        List<List<Show>> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int count = 0;
        for (List<Show> row : rows) {
            List<Show> distinct = new ArrayList<>();
            for (Show item : row) if (seen.add(item.id())) distinct.add(item);
            count = Math.max(count, distinct.size());
            unique.add(distinct);
        }
        List<Show> items = new ArrayList<>(seen.size());
        for (int i = 0; i < count; i++)
            for (List<Show> row : unique) if (i < row.size()) items.add(row.get(i));
        return items;
    }

    static List<Show> filter(List<Show> items, String source, String genre, String year) {
        List<Show> matches = new ArrayList<>();
        for (Show item : items) {
            if (!source.isEmpty() && !source.equals(item.source)) continue;
            if (!year.isEmpty() && !year.equals(item.year)) continue;
            if (!genre.isEmpty() && !genres(Collections.singletonList(item)).stream()
                    .anyMatch(genre::equalsIgnoreCase)) continue;
            matches.add(item);
        }
        return matches;
    }

    private static List<String> facets(List<Show> items, Function<Show,String> extract,
                                       Comparator<String> order) {
        Set<String> values = new TreeSet<>(order);
        for (Show item : items)
            for (String part : extract.apply(item).split("[,/|;]"))
                if (!part.trim().isEmpty()) values.add(part.trim());
        return new ArrayList<>(values);
    }

    static List<String> years(List<Show> items) {
        return facets(items, s -> s.year, Comparator.reverseOrder());
    }

    static List<String> genres(List<Show> items) {
        return facets(items, s -> s.genres, String.CASE_INSENSITIVE_ORDER);
    }

    private static final Pattern SPACES = Pattern.compile("[^\\p{L}\\p{N}]+");

    private static String normalized(String value) {
        return SPACES.matcher(value.toLowerCase(Locale.ROOT).replace('ё','е')).replaceAll(" ").trim();
    }

    public static List<Show> match(List<Show> items, String query) {
        String needle = normalized(query);
        List<Show> found = new ArrayList<>();
        for (Show item : items) if (normalized(item.title).contains(needle)) found.add(item);
        return found;
    }

    static final class Session {
        private final Map<String,List<Show>> pages = new LinkedHashMap<>();
        private int revision;
        private String query = "";

        int start(String query) {
            this.query = query;
            pages.clear();
            return ++revision;
        }

        String query() { return query; }
        boolean current(int token) { return revision == token; }

        boolean accept(int token, String source, List<Show> items) {
            if (!current(token)) return false;
            pages.computeIfAbsent(source, key -> new ArrayList<>()).addAll(items);
            return true;
        }

        List<Show> results() { return mix(pages.values()); }
    }
}
