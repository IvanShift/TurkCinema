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

    @Test public void lateSearchResponseCannotOverwriteNextSearch() {
        Catalog.Session session = new Catalog.Session();
        int old = session.start("ве");
        int active = session.start("сад");
        assertTrue(session.accept(active, "one", Collections.singletonList(a)));
        assertFalse(session.accept(old, "one", Collections.singletonList(c)));
        assertEquals(Collections.singletonList(a), session.results());
    }
}
