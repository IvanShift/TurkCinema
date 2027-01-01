package app.turkcinema;

import app.turkcinema.Models.Show;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A view of all starred titles. Filtering never changes the set checked for new episodes. */
final class FavoriteLists {
    enum Group { ALL, DEFAULT, WATCHING, PLAN, DONE, PAUSED, DROPPED }
    enum Sort { ADDED, WATCHED, NEW, TITLE, YEAR }
    private static final Pattern YEAR = Pattern.compile("\\b(?:19|20)[0-9]{2}\\b");

    static List<Show> visible(Library library) {
        List<Show> items = new ArrayList<>(library.favorites());
        Group group = library.favoriteFilter();
        if (group != Group.ALL) items.removeIf(show -> library.category(show) != group);
        Sort sort = library.favoriteOrder();
        if (sort == Sort.ADDED) return items;
        if (sort == Sort.TITLE) {
            Collator titles = Collator.getInstance(Locale.forLanguageTag(library.language()));
            titles.setStrength(Collator.PRIMARY);
            items.sort((a, b) -> titles.compare(a.title, b.title));
            return items;
        }
        // Compute each key once. Stable ties keep most recently added favorites first.
        Map<Show, Long> keys = new HashMap<>();
        ShowGroups arrivals = sort == Sort.NEW ? ShowGroups.arrivals(library) : null;
        for (Show show : items) keys.put(show, arrivals == null ? rank(library, sort, show)
                : library.newest(arrivals.variants(show)) == null ? 0L : 1L);
        items.sort(Comparator.comparingLong((Show show) -> keys.get(show)).reversed());
        return items;
    }

    private static long rank(Library library, Sort sort, Show show) {
        if (sort == Sort.WATCHED) {
            Library.Record record = library.last(show);
            return record == null ? 0 : record.time;
        }
        Matcher matcher = YEAR.matcher(show.year);
        return matcher.find() ? Long.parseLong(matcher.group()) : 0;
    }

    private FavoriteLists() {}
}
