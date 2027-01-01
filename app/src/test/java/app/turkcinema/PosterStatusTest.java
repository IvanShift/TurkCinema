package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class PosterStatusTest {
    private final Library library = new Library(LibraryTest.preferences(), LibraryTest.preferences(),
            LibraryTest.preferences());
    private final Show card = ModelTest.show("turserial.ru", "1-show.html");
    private final Show other = ModelTest.show("turoktv.com", "2-show.html");
    private final Episode one = new Episode(1, 1, "", "", Collections.emptyList());
    private final Episode two = new Episode(1, 2, "", "", Collections.emptyList());

    private PosterStatus status(boolean history, Show... sites) {
        ShowGroups groups = ShowGroups.of(Arrays.asList(sites), library.history(), library.favorites(), card);
        return new PosterStatus(card, history, groups, ShowGroups.arrivals(library), library);
    }

    @Test public void siteCountAndBadgesCanChangeWithoutReplacingTheSelectedPoster() {
        PosterStatus initial = status(false, card);
        PosterStatus pair = status(false, card, other);
        assertFalse(initial.sameAs(pair));
        assertTrue(pair.sameAs(status(false, card, other)));
        library.toggle(other);
        PosterStatus favorite = status(false, card, other);
        assertTrue(favorite.marked);
        assertFalse(pair.sameAs(favorite));
        assertFalse(library.observe(new Details(other, Collections.singletonList(one))));
        assertTrue(library.observe(new Details(other, Arrays.asList(one, two))));
        PosterStatus fresh = status(false, card, other);
        assertTrue(fresh.pending);
        assertFalse(favorite.sameAs(fresh));
    }

    @Test public void historyNoticesEpisodeChangesEvenWithTheSameProgress() {
        library.saveProgress(other, one, 30000, 120000, false, true);
        PosterStatus before = status(true, card, other);
        assertEquals(250, before.progress);
        assertTrue(before.sameAs(status(true, card, other)));
        library.saveProgress(other, two, 30000, 120000, false, false);
        PosterStatus next = status(true, card, other);
        assertFalse(before.sameAs(next));
        library.saveProgress(other, two, 0, 120000, true, false);
        PosterStatus done = status(true, card, other);
        assertEquals(1000, done.progress);
        assertFalse(next.sameAs(done));
        library.removeHistory(other);
        assertEquals(-1, status(true, card, other).progress);
    }
}
