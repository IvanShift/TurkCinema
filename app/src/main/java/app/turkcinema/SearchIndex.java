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
            int best = score(title, query);
            if (best == 0) return 0;
            if (!original.isEmpty()) best = Math.min(best, score(original, query));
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
        int length = query.length();
        if (length < 4 || length > 80 || title.length() < length - 1) return MISS;
        for (int start = 0; start <= title.length() - length + 1; start++) {
            if (start > 0 && title.charAt(start - 1) != ' ') continue;
            int last = Math.min(title.length(), start + length + 1);
            for (int end = start + length - 1; end <= last; end++) {
                if (end < title.length() && title.charAt(end) != ' ') continue;
                if (oneEdit(title, start, end, query)) return 3;
            }
        }
        return MISS;
    }

    /** Compare a complete word or phrase in place. Typing should not allocate candidate substrings. */
    static boolean oneEdit(String title, int start, int end, String query) {
        int length = end - start;
        if (Math.abs(length - query.length()) > 1) return false;
        int common = Math.min(length, query.length());
        int i = 0;
        while (i < common && title.charAt(start + i) == query.charAt(i)) i++;
        if (i == common) return true;
        int pos = start + i;
        // Skip the extra character in the longer string, or a single substitution in both.
        if (length > query.length()) return title.regionMatches(pos + 1, query, i, common - i);
        if (length < query.length()) return title.regionMatches(pos, query, i + 1, common - i);
        if (title.regionMatches(pos + 1, query, i + 1, common - i - 1)) return true;
        // An adjacent transposition must stay inside this candidate's bounds.
        return i + 1 < common && title.charAt(pos) == query.charAt(i + 1)
                && title.charAt(pos + 1) == query.charAt(i)
                && title.regionMatches(pos + 2, query, i + 2, common - i - 2);
    }
}
