package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogTest {
    private final Show a = new Show("one","https://one/1-a.html","Чёрный сад","","","2023","Мелодрама, Комедия");
    private final Show b = new Show("two","https://two/1-b.html","Время","","","2024","Драма / Боевик");
    private final Show c = new Show("one","https://one/3-c.html","Ветер","","","2023","драма");
    private final List<Show> all = Arrays.asList(a,b,c);

    @Test public void refreshMergesNewFrontPageWithoutAdvancingPaginationOrDroppingLaterPages() {
        Catalog.Session session = new Catalog.Session();
        int token = session.start("");
        session.accept(token, "one", List.of(a));
        session.accept(token, "one", List.of(c));
        Show updated = new Show("one", c.url, "Updated", "", "", "", "");
        Show added = new Show("one", "https://one/4-new.html", "New", "", "", "", "");
        session.refresh(token, "one", List.of(added, updated, updated));
        assertEquals(List.of(added, updated, a), session.results());
        assertEquals(3, session.nextPage("one"));
        session.accept(token, "one", List.of(updated));
        assertEquals(0, session.nextPage("one"));
    }

    @Test public void refreshAfterFailureReplacesCacheButRejectsLateResponses() {
        Catalog.Session session = new Catalog.Session();
        int token = session.start("");
        session.seed("one", List.of(a));
        session.refresh(token, "one", List.of(c));
        assertFalse(session.cached("one"));
        assertEquals(List.of(c), session.results());
        assertEquals(2, session.nextPage("one"));
        session.refresh(token, "one", List.of(a));
        assertEquals(List.of(a), session.results());
        session.start("new");
        session.refresh(token, "one", List.of(c));
        assertTrue(session.results().isEmpty());
    }

    @Test public void interleavesResultsRemovingRepeatPagesWithinSameSource() {
        assertEquals(all, Catalog.mix(Arrays.asList(Arrays.asList(a, a, c),Collections.singletonList(b))));
    }

    @Test public void filtersExactGenreNotSubstringAndRequiresEveryCriterion() {
        assertEquals(Arrays.asList(b,c), Catalog.filter(all,"","Драма",""));
        assertEquals(Collections.singletonList(c), Catalog.filter(all,"one","Драма","2023"));
        assertTrue(Catalog.filter(all,"one","Драма","2024").isEmpty());
        assertEquals(Arrays.asList("2024","2023"), Catalog.years(all));
        assertEquals(4, Catalog.genres(all).size());
    }

    @Test public void normalizesRussianSearchAndPunctuation() {
        assertEquals(Collections.singletonList(a), Catalog.match(all," Черный-сад "));
        assertEquals(Collections.singletonList(c), Catalog.match(all,"ВЕТ"));
    }

    @Test public void englishGenreLabelsKeepTheOriginalSearchValueAndUnknownCategories() {
        assertEquals("Drama, Comedy", Catalog.genreLabel("драма / Комедия","en"));
        assertEquals("Комедия", Catalog.genreLabel("Комедия","ru"));
        assertEquals("Other tag", Catalog.genreLabel("Other tag","en"));
        assertEquals(Arrays.asList(b,c), Catalog.filter(all,"","драма",""));
    }

    @Test public void lateSearchResponseCannotOverwriteNextSearch() {
        Catalog.Session session = new Catalog.Session();
        int old = session.start("ве");
        int active = session.start("сад");
        assertTrue(session.accept(active, "one", Collections.singletonList(a)));
        assertFalse(session.accept(old, "one", Collections.singletonList(c)));
        assertEquals(Collections.singletonList(a), session.results());
    }

    @Test public void freshResultsOnlyReplaceTheMatchingSourceCache() {
        Catalog.Session session = new Catalog.Session();
        int token = session.start("");
        session.seed("one", Collections.singletonList(c));
        session.seed("two", Collections.singletonList(b));
        session.accept(token, "one", Collections.singletonList(a));
        assertEquals(Arrays.asList(a, b), session.results());
        assertTrue(session.cached("two"));
        assertFalse(session.cached("one"));
        session.accept(token, "two", Collections.emptyList());
        assertEquals(Collections.singletonList(a), session.results());
        assertFalse(session.cached("two"));
    }

    @Test public void filtersCanUseMetadataFromOpenedShowsWithoutLosingTheCurrentUrl() {
        Show old = new Show("one", "https://one/old/1-a.html", "A", "", "Plot", "2020", "Драма");
        Show fresh = new Show("one", "https://one/1-a.html", "A", "", "", "", "");
        Show merged = Catalog.enrich(fresh, old);
        assertEquals("2020",merged.year);
        assertEquals("Драма",merged.genres);
        assertEquals("Plot",merged.description);
        assertEquals("https://one/1-a.html",merged.url);
        assertEquals("2023",Catalog.enrich(a,old).year);
    }

    @Test public void pagingOnlyAdvancesTheSiteThatSuccessfullyReturnedResults() {
        Catalog.Session session = new Catalog.Session();
        int token = session.start("");
        session.accept(token, "one", Collections.singletonList(a));
        assertEquals(2, session.nextPage("one"));
        assertEquals(1, session.nextPage("two"));
        session.accept(token, "one", Collections.singletonList(a));
        assertEquals(0, session.nextPage("one"));
        session.start("ве");
        assertFalse(session.accept(token, "two", Collections.singletonList(b)));
        assertEquals(1, session.nextPage("two"));
        assertEquals(1, session.nextPage("one"));
    }
}
