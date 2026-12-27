package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** One home page, two search results and one consistent action set after navigation. */
public class CatalogueSourcesTest {
    private final Show city = show("turoktv.com", 1, "Далекий город", "");
    private final Show second = show("turkishtv.cc", 2, "Далёкий город", "2024");
    private final Show unrelated = show("turkishtv.cc", 3, "Невеста", "2023");
    private final List<Show> page = List.of(city);
    private final List<Show> none = List.of();
    private final Set<String> sites = Set.of(city.source, second.source);

    private Show show(String site, int id, String title, String year) {
        return new Show(site, "https://" + site + "/" + id + "-show.html", title, "", "", year, "Драма");
    }

    private ShowGroups groups(List<Show> cached, List<Show> history, List<Show> stars,
                              Set<String> enabled, String site, String genre, String year) {
        return ShowGroups.catalogue(page, cached, history, stars, city, enabled, site, genre, year);
    }

    @Test public void searchMatchesSurviveReturnWithoutInsertingUnrelatedPosters() {
        ShowGroups grid = groups(List.of(second, unrelated), page, none, sites, "", "", "");
        assertEquals(page, grid.posters());
        assertEquals(2, grid.siteCount(city));
        assertEquals(List.of(city, second), grid.variants(city));
        List<Show> actions = LinkedFavorites.of(null, city, grid.variants(city), sites).items;
        assertEquals(2, actions.size());
        assertEquals(city.id(), actions.get(0).id());
        assertEquals(second.id(), actions.get(1).id());
        assertTrue(grid.catalogueCard(city));
        assertFalse(grid.catalogueCard(unrelated));
    }

    @Test public void watchedAndStarredProvidersDoNotChangeTheVisibleSlotOrStealFocus() {
        ShowGroups grid = groups(none, List.of(second), List.of(second), sites, "", "", "");
        assertEquals(2, grid.siteCount(city));
        assertEquals(city.id(), grid.posters().get(0).id());
        assertEquals(second.id(), grid.latest(city).id());
        assertEquals(second.id(), grid.favorite(city).id());
    }

    @Test public void twoHomePagesAndThreeSavedSitesForTheBrideGiveThreeChoices() {
        Show ru = show("ruturkserial.net", 76, "Невеста", "2024");
        Show tv = show("turkishtv.cc", 95, "Невеста", "2024");
        Show serial = show("turserial.ru", 52, "Невеста", "2024");
        List<Show> saved = List.of(ru,tv,serial);
        List<Show> loaded = List.of(ru,tv);
        Set<String> enabled = Set.of(ru.source,tv.source,serial.source,"turoktv.com");
        ShowGroups home = ShowGroups.catalogue(loaded, none, none, saved, ru, enabled,"","","");
        ShowGroups shelf = ShowGroups.of(saved, none, saved, null);
        assertEquals(3, home.siteCount(ru));
        assertEquals(shelf.variants(ru), home.variants(ru));
        assertEquals(1, home.posters().size());
        assertEquals(1, ShowGroups.catalogue(loaded, none, none, saved, ru, enabled,
                ru.source, "", "").siteCount(ru));
    }

    @Test public void scopeIsAppliedToEveryMatch() {
        assertEquals(1, groups(List.of(second), none, none, Set.of(city.source), "", "", "").siteCount(city));
        assertEquals(1, groups(List.of(second), none, none, sites, city.source, "", "").siteCount(city));
        assertEquals(2, groups(List.of(second), none, none, sites, "", "Драма", "").siteCount(city));
        assertTrue(groups(List.of(second), none, none, sites, "", "", "2024").posters().isEmpty());
        assertTrue(groups(List.of(second), none, none, sites, "", "Спорт", "").posters().isEmpty());
    }

    @Test public void ambiguousRemakeOrDuplicateStaysSeparate() {
        Show other = show("turkishtv.cc", 4, city.title, "2020");
        assertEquals(1, groups(List.of(second, other), none, none, sites, "", "", "").siteCount(city));
        Show duplicate = show("turkishtv.cc", 5, city.title, second.year);
        assertEquals(1, groups(List.of(second, duplicate), none, none, sites, "", "", "").siteCount(city));
    }
}
