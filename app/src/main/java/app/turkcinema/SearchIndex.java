package app.turkcinema;

import app.turkcinema.Models.Show;

import java.util.*;
import java.util.function.Function;

/** A read-only snapshot. Typing never calls a provider or reparses saved library entries. */
final class SearchIndex {
    private static final int MISS = 4;
    private final List<Entry> entries = new ArrayList<>();

    SearchIndex(List<Show> cards) {
        for (Show card : cards) entries.add(new Entry(card));
    }

    // Keep search folding separate from strict cross-provider identity checks.
    static String key(String text) {
        return Catalog.normalized(text.replace('İ','i')).replace('ı','i')
                .replace('ş','s').replace('ğ','g').replace('ç','c')
                .replace('ö','o').replace('ü','u').replace('â','a').replace('î','i').replace('û','u');
    }

    private static final class Entry {
        final Show card;
        final String title, original, cast;

        Entry(Show card) {
            this.card = card;
            title = key(card.title);
            original = key(card.originalTitle);
            cast = key(card.cast);
        }

        int rank(String query) {
            int best = Math.min(score(title, query), score(original, query));
            return query.length() >= 3 && cast.contains(query) ? Math.min(best, 2) : best;
        }
    }

    List<Show> matches(String text) {
        String query = key(text);
        Map<Integer, List<Show>> ranked = new TreeMap<>();
        rankCards(query, ranked, entry -> entry.card);
        List<Show> result = new ArrayList<>();
        for (List<Show> bucket : ranked.values()) result.addAll(bucket);
        return result;
    }

    List<String> suggest(String text, List<String> recent, int limit) {
        String query = key(text);
        Map<Integer, List<String>> ranked = new TreeMap<>();
        for (String item : recent) {
            int rank = query.isEmpty() ? 0 : score(key(item), query);
            if (rank != MISS) ranked.computeIfAbsent(rank, ignored -> new ArrayList<>()).add(item);
        }
        rankCards(query, ranked, entry -> entry.card.title);
        Map<String,String> unique = new LinkedHashMap<>();
        for (List<String> bucket : ranked.values()) for (String item : bucket) {
            if (unique.size() == limit) return new ArrayList<>(unique.values());
            unique.putIfAbsent(key(item), item);
        }
        return new ArrayList<>(unique.values());
    }

    /** Within each rank recent searches come first, then cards in their original order. */
    private <T> void rankCards(String query, Map<Integer, List<T>> ranked, Function<Entry, T> display) {
        if (query.isEmpty()) return;
        for (Entry entry : entries) {
            int rank = entry.rank(query);
            if (rank != MISS) ranked.computeIfAbsent(rank, ignored -> new ArrayList<>()).add(display.apply(entry));
        }
    }

    @SafeVarargs static List<Show> combine(Set<String> enabled, List<Show>... rows) {
        Map<String, Show> byId = new LinkedHashMap<>();
        for (List<Show> row : rows) for (Show show : row)
            if (enabled.contains(show.source)) byId.merge(show.id(), show, Catalog::enrich);
        return new ArrayList<>(byId.values());
    }

    private static int score(String title, String query) {
        if (title.equals(query)) return 0;
        if (title.startsWith(query)) return 1;
        if (title.contains(query)) return 2;
        // At most one edit in a complete word or phrase. Avoid fuzzy two-letter TV input.
        if (query.length() < 4 || query.length() > 80 || title.length() < query.length() - 1) return MISS;
        for (int start = 0; start <= title.length() - query.length() + 1; start++) {
            if (start > 0 && title.charAt(start - 1) != ' ') continue;
            int last = Math.min(title.length(), start + query.length() + 1);
            for (int end = start + query.length() - 1; end <= last; end++) {
                if (end < title.length() && title.charAt(end) != ' ') continue;
                if (oneEdit(title.substring(start, end), query)) return 3;
            }
        }
        return MISS;
    }

    /** Linear comparison for insertion, deletion, replacement and adjacent transposition. */
    private static boolean oneEdit(String a, String b) {
        if (a.length() < b.length()) return oneEdit(b, a);
        int i = 0;
        while (i < b.length() && a.charAt(i) == b.charAt(i)) i++;
        if (i == b.length()) return true;
        if (a.length() > b.length()) return a.regionMatches(i + 1, b, i, b.length() - i);
        if (a.regionMatches(i + 1, b, i + 1, b.length() - i - 1)) return true;
        return i + 1 < b.length() && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i)
                && a.regionMatches(i + 2, b, i + 2, b.length() - i - 2);
    }
}
