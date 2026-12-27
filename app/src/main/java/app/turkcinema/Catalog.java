package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Pure catalogue operations. Session belongs to the main thread. */
public final class Catalog {
    private Catalog() {}
    static Show enrich(Show fresh, Show opened) {
        if (opened == null || !opened.id().equals(fresh.id())) return fresh;
        return new Show(fresh.source, fresh.url, fresh.title,
                fresh.poster.isEmpty() ? opened.poster : fresh.poster,
                fresh.description.isEmpty() ? opened.description : fresh.description,
                fresh.year.isEmpty() ? opened.year : fresh.year,
                fresh.genres.isEmpty() ? opened.genres : fresh.genres);
    }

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
            if (!hasTag(item.year, year) || !hasTag(item.genres, genre)) continue;
            matches.add(item);
        }
        return matches;
    }

    private static final Pattern SEPARATOR = Pattern.compile("[,/|;]");

    private static boolean hasTag(String tags, String selected) {
        if (selected.isEmpty()) return true;
        for (String part : SEPARATOR.split(tags)) if (part.trim().equalsIgnoreCase(selected)) return true;
        return false;
    }

    private static List<String> facets(List<Show> items, Function<Show,String> extract,
                                       Comparator<String> order) {
        Set<String> values = new TreeSet<>(order);
        for (Show item : items)
            for (String part : SEPARATOR.split(extract.apply(item)))
                if (!part.trim().isEmpty()) values.add(part.trim());
        return new ArrayList<>(values);
    }

    static List<String> years(List<Show> items) {
        return facets(items, s -> s.year, Comparator.reverseOrder());
    }

    static List<String> genres(List<Show> items) {
        return facets(items, s -> s.genres, String.CASE_INSENSITIVE_ORDER);
    }

    /** Translate only known source tags. Filters always compare the original values. */
    static String genreLabel(String raw, String language) {
        if (!"en".equals(language) || raw.isEmpty()) return raw;
        StringJoiner labels = new StringJoiner(", ");
        for (String part : SEPARATOR.split(raw)) {
            String tag = part.trim();
            if (tag.isEmpty()) continue;
            labels.add(switch (tag.toLowerCase(Locale.ROOT)) {
                case "драма", "драмы" -> "Drama";
                case "мелодрама", "мелодрамы" -> "Romance";
                case "комедия", "комедии" -> "Comedy";
                case "боевик", "боевики" -> "Action";
                case "криминал" -> "Crime";
                case "военный", "военные" -> "War";
                case "детектив", "детективы" -> "Mystery";
                case "история", "исторический", "исторические" -> "Historical";
                case "приключения" -> "Adventure";
                case "триллер", "триллеры" -> "Thriller";
                case "семейный", "семейные" -> "Family";
                case "фантастика" -> "Sci-fi";
                case "фэнтези" -> "Fantasy";
                case "ужасы" -> "Horror";
                case "биография" -> "Biography";
                case "спорт" -> "Sports";
                default -> tag;
            });
        }
        return labels.toString();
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
        private final Set<String> cached = new HashSet<>();
        private final Map<String,Integer> next = new HashMap<>();
        private final Map<String,List<Show>> pages = new LinkedHashMap<>();
        private int revision;
        private String query = "";

        void seed(String site, List<Show> cache) {
            pages.put(site, new ArrayList<>(cache));
            if (!cache.isEmpty()) cached.add(site);
        }

        boolean cached(String site) { return cached.contains(site); }
        int nextPage(String source) { return next.getOrDefault(source, 1); }

        int start(String query) {
            this.query = query;
            pages.clear();
            cached.clear();
            next.clear();
            return ++revision;
        }

        String query() { return query; }
        boolean current(int token) { return revision == token; }

        void refresh(int token, String source, List<Show> first) {
            if (!current(token)) return;
            if (nextPage(source) == 1) {
                accept(token, source, first);
                return;
            }
            // After Load more, a new title can push the previous last card onto page two.
            // Keep the expanded list and its cursor, with updated metadata taking precedence.
            Map<String, Show> merged = new LinkedHashMap<>();
            for (Show show : first) merged.putIfAbsent(show.id(), show);
            if (nextPage(source) != 2)
                for (Show show : pages.get(source)) merged.putIfAbsent(show.id(), show);
            pages.put(source, new ArrayList<>(merged.values()));
        }

        boolean accept(int token, String source, List<Show> items) {
            if (!current(token)) return false;
            if (cached.remove(source)) pages.get(source).clear();
            List<Show> row = pages.computeIfAbsent(source, key -> new ArrayList<>());
            Set<String> known = new HashSet<>();
            for (Show show : row) known.add(show.id());
            int before = row.size();
            for (Show show : items) if (known.add(show.id())) row.add(show);
            // A failed call never enters accept(). Empty local searches can have hits on later pages.
            boolean end = before == row.size() && (query.isEmpty() || !items.isEmpty());
            next.put(source, end ? 0 : nextPage(source) + 1);
            return true;
        }

        List<Show> results() { return mix(pages.values()); }
    }
}
