package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class LinkedFavoritesTest {
    private final Library library = new Library(LibraryTest.preferences(), LibraryTest.preferences(), LibraryTest.preferences());
    private final Show a = ModelTest.show("turoktv.com", "22-card.html");
    private final Show b = ModelTest.show("turserial.ru", "21-card.html");
    private final Show c = ModelTest.show("turkishtv.cc", "23-card.html");
    private final List<Show> all = Arrays.asList(a,b,c);
    private final Set<String> enabled = new HashSet<>(Arrays.asList(a.source,b.source,c.source));

    @Test public void directHeartAddsEnabledMatchesAndRemovesOnlyThoseOnSecondTap() {
        library.toggle(c);
        LinkedFavorites linked = LinkedFavorites.of(library, a, all, new HashSet<>(Arrays.asList(a.source,b.source)));
        assertEquals(2, linked.items.size());
        assertEquals(0, linked.selected().size());
        linked.toggle();
        assertTrue(linked.all());
        assertTrue(library.favorite(b));
        assertEquals(3, library.favorites().size());
        linked.toggle();
        assertFalse(library.favorite(a));
        assertFalse(library.favorite(b));
        assertTrue(library.favorite(c));
    }

    @Test public void completingAPartialFavoriteRetainsPendingReleaseCategoryAndBookmarks() {
        Episode first = new Episode(1, 1, "", "", Collections.emptyList());
        Episode next = new Episode(1, 2, "", "", Collections.emptyList());
        library.toggle(a);
        library.classify(a, FavoriteLists.Group.WATCHING);
        library.observe(new Details(a, Collections.singletonList(first)));
        library.observe(new Details(a, Arrays.asList(first, next)));
        library.saveProgress(a, first, 27000, 90000, false, true);
        LinkedFavorites linked = LinkedFavorites.of(library, b, all, enabled);
        assertFalse(linked.all());
        linked.toggle();
        assertTrue(linked.all());
        assertEquals(2, library.newEpisode(a).number);
        assertEquals(FavoriteLists.Group.WATCHING, library.category(a));
        assertEquals(FavoriteLists.Group.WATCHING, library.category(b));
        linked.apply(Collections.singleton(a.source));
        assertEquals(Collections.singleton(a.source), linked.selected());
        assertEquals(27000, library.position(a, first));
        assertEquals(2, library.newEpisode(a).number);
        linked.apply(Collections.emptySet());
        assertEquals(27000, library.position(a, first));
        assertNull(library.newEpisode(a));
    }

    @Test public void aDifferentYearOrUnrelatedTitleCannotBeAddedAndDisabledSoloStaysEditable() {
        Show remake = new Show(b.source,b.url,b.title,"","","1993","");
        Show unrelated = new Show(c.source,c.url,"Другое название","","",a.year,"");
        LinkedFavorites linked = LinkedFavorites.of(library, a, Arrays.asList(remake, unrelated), enabled);
        assertEquals(1, linked.items.size());
        linked.toggle();
        assertEquals(1, library.favorites().size());
        LinkedFavorites disabled = LinkedFavorites.of(library, a, all, Collections.singleton(c.source));
        assertEquals(1, disabled.items.size());
        disabled.toggle();
        assertTrue(library.favorites().isEmpty());
    }

    @Test public void removingTheFilteredSiteLeavesAnExclusionOnItsHiddenSibling() {
        library.followSources(Arrays.asList(a,b));
        LinkedFavorites.of(library, a, Collections.emptyList(), enabled).toggle();
        assertFalse(library.favorite(a));
        assertTrue(library.favorite(b));
        assertEquals(Collections.singleton(a.source), library.exclusions(Collections.singletonList(b)));
    }

    @Test public void linkedFavoritesAreCountedOnceAcrossSources() {
        LinkedFavorites.of(library, a, all, enabled).toggle();
        List<Show> starred = library.favorites();
        ShowGroups groups = ShowGroups.of(starred, library.history(), starred, null);
        assertEquals(1, groups.posters().size());
        assertEquals(3, groups.siteCount(a));
    }
}
