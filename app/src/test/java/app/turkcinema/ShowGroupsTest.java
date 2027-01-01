package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;
import org.junit.Test;

public class ShowGroupsTest {
    private static final List<Show> NONE = Collections.emptyList();
    private final Show a = item("a.test", 1, "Далёкий город", "2024");
    private final Show b = item("b.test", 2, " Далекий—ГОРОД ", "2024");
    private final Show c = item("c.test", 3, "Далёкий город", "");
    private final Show other = item("a.test", 2, "Далёкий город 2", "2024");

    private Show item(String site, int id, String title, String year) {
        return new Show(site, "https://" + site + "/" + id + "-show.html", title, "", "", year, "");
    }

    private ShowGroups groups(Show... input) {
        return ShowGroups.of(Arrays.asList(input), NONE, NONE, null);
    }

    @Test public void acceptsTurkishDiacriticsButKeepsCyrillicSubtitles() {
        Show original = item("c.test", 3, a.title + " (Uzak Şehir)", "2024");
        Show extra = item("b.test", 4, a.title + " (Продолжение)", "2024");
        assertEquals(Arrays.asList(a, extra), groups(a, original, extra).posters());
    }

    @Test public void preservesFirstSlotAndEveryProviderIdentityIncludingMissingYears() {
        ShowGroups result = groups(a, other, b, c, a);
        assertEquals(Arrays.asList(a, other), result.posters());
        assertEquals(Arrays.asList(a, b, c), result.variants(b));
        assertEquals(Collections.singletonList(other), result.variants(other));
    }

    @Test public void knownRemakesDoNotMergeUnknownYearOrEachOther() {
        Show newer = item("a.test", 4, a.title, "2025");
        Show newerOther = item("b.test", 5, a.title, "2025");
        ShowGroups result = groups(a, c, newer, b, newerOther);
        assertEquals(Arrays.asList(a, c, newer), result.posters());
        assertEquals(Arrays.asList(newer, newerOther), result.variants(newer));
    }

    @Test public void conflictingEntriesFromOneSiteNeverDisappear() {
        Show duplicate = item("a.test", 55, a.title, a.year);
        assertEquals(3, groups(a, b, duplicate).posters().size());
        Show unconfirmed = item("a.test", 56, a.title, "");
        assertEquals(3, groups(a, b, unconfirmed).posters().size());
    }

    @Test public void originalSpellingCanConfirmOrVetoButSuffixesAreNotDiscarded() {
        Show original = item("a.test", 1, "Далёкий город (Uzak Şehir)", "2024");
        Show same = item("b.test", 2, "Далекий город / Uzak Şehir", "2024");
        Show different = item("b.test", 2, "Далекий город / Yalan", "2024");
        assertEquals(1, groups(original, same).posters().size());
        assertEquals(1, groups(original, b).posters().size());
        assertEquals(2, groups(original, different).posters().size());
        assertEquals(2, groups(a, item("b.test", 22, "Далёкий город (финал)", a.year)).posters().size());
    }

    @Test public void missingYearsForShortGenericTitlesAreAmbiguous() {
        Show wife = item("a.test", 8, "Мама", "");
        Show another = item("b.test", 9, "Мама", "");
        assertEquals(2, groups(wife, another).posters().size());
        assertEquals(1, groups(item("a.test", 8, "Мама", "2020"),
                item("b.test", 9, "Мама", "2020")).posters().size());
    }

    @Test public void previousFocusSurvivesPartialResultsWhileLibraryMetadataStaysIndependent() {
        Show previous = item("b.test", 2, b.title, "");
        List<Show> all = Arrays.asList(a, b, c);
        List<Show> history = Arrays.asList(c, b);
        List<Show> favorites = Collections.singletonList(a);
        ShowGroups result = ShowGroups.of(all, history, favorites, previous);
        assertSame(b, result.posters().get(0));
        assertSame(a, result.favorite(b));
        assertSame(c, result.latest(b));
        assertSame(c, ShowGroups.of(all, history, favorites, null).posters().get(0));
        assertSame(a, ShowGroups.of(Arrays.asList(b, a), NONE, favorites, null).posters().get(0));
    }

    @Test public void aBookmarkCanBorrowArtWithoutChangingTheSelectedSourceOrItsHistory() {
        Show illustrated = new Show(b.source, b.url, b.title, "https://b.test/cover.jpg", "", b.year, "");
        List<Show> favorites = Arrays.asList(a, illustrated);
        ShowGroups group = ShowGroups.of(favorites, Collections.singletonList(a), favorites, null);
        assertSame(illustrated, group.artwork(a));
        assertSame(illustrated, group.artwork(illustrated));
        assertSame(a, group.posters().get(0));
        assertSame(a, group.latest(a));
        assertSame(a, group.favorite(a));
        assertEquals("", a.poster);
        assertEquals(favorites, group.variants(a));
    }

    @Test public void missingArtworkDoesNotBorrowFromRemakesOrHiddenResults() {
        Show remake = new Show(b.source, b.url, b.title, "https://b.test/remake.jpg", "", "2006", "");
        assertSame(a, groups(a, remake).artwork(a));
        assertSame(a, groups(a, b).artwork(a));
        Show known = new Show(b.source, b.url, b.title, "https://b.test/cover.jpg", "", b.year, "");
        ShowGroups filtered = ShowGroups.catalogue(Collections.singletonList(a), Collections.singletonList(known),
                NONE, NONE, null, Collections.singleton(a.source), "", "", "");
        assertSame(a, filtered.artwork(a));
    }

    @Test public void aSecondOffPageListingDoesNotSplitCardsAlreadyOnThePage() {
        Show duplicate = item("b.test", 9, a.title, "2024");
        Show first = item("c.test", 7, a.title, "2024"), second = item("c.test", 8, a.title, "2024");
        java.util.Set<String> enabled = java.util.Set.of("a.test", "b.test", "c.test");
        ShowGroups result = ShowGroups.catalogue(Arrays.asList(a, b), Arrays.asList(duplicate, first, second),
                NONE, NONE, null, enabled, "", "", "");
        assertEquals(Collections.singletonList(a), result.posters());
        assertEquals(Arrays.asList(a, b), result.variants(a));
        assertEquals(Collections.singletonList(duplicate), result.variants(duplicate));
        // Two listings on the page itself stay separate, because neither can be preferred.
        assertEquals(Arrays.asList(a, b, duplicate), ShowGroups.catalogue(Arrays.asList(a, b, duplicate), NONE,
                NONE, NONE, null, enabled, "", "", "").posters());
    }

    @Test public void hiddenSitesNeverReappearFromHistoryOrFavorites() {
        ShowGroups result = ShowGroups.of(Arrays.asList(a, b), Collections.singletonList(c),
                Collections.singletonList(c), c);
        assertEquals(Arrays.asList(a, b), result.variants(a));
        assertNull(result.favorite(a));
        assertNull(result.latest(a));
    }
}
