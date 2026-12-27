package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static app.turkcinema.HomeLayout.Row.*;
import static org.junit.Assert.*;

public class HomeLayoutTest {
    @Test public void defaultStartsOnTheFirstAvailableRow() {
        HomeLayout layout = HomeLayout.read("");
        assertFalse(layout.classic);
        assertEquals(HomeLayout.Start.FIRST, layout.start);
        assertEquals(Arrays.asList(CONTINUE, NEW, FAVORITES), layout.visible());
        assertEquals(layout.visible(), HomeLayout.read("invalid").visible());
    }

    @Test public void layoutPreservesChangesWhenSwitchingBackFromClassic() {
        HomeLayout layout = HomeLayout.read("");
        layout.move(FAVORITES, -1);
        layout.toggle(NEW);
        assertEquals(Arrays.asList(CONTINUE, FAVORITES), layout.visible());
        layout.start = HomeLayout.Start.HISTORY;
        layout.classic = true;
        HomeLayout loaded = HomeLayout.read(layout.encode());
        assertEquals(Collections.singletonList(NEW), loaded.visible());
        assertEquals(HomeLayout.Start.HISTORY, loaded.start);
        loaded.classic = false;
        loaded.toggle(NEW);
        loaded.move(CONTINUE, -1);
        assertEquals(Arrays.asList(CONTINUE, FAVORITES, NEW), loaded.visible());
        assertEquals(Arrays.asList(CONTINUE, NEW, FAVORITES), HomeLayout.read("").visible());
    }

    private final Show show = ModelTest.show("some.test", "42-series.html");
    private Episode episode(int season, int number) {
        return new Episode(season, number, "", "", Collections.emptyList());
    }

    private int shortcut(boolean completed, Episode... episodes) {
        return DetailSelection.shortcut(new Details(show, Arrays.asList(episodes)), show.id(), 1, 3, completed, 0);
    }

    @Test public void resumeRequiresAnExactUniqueAndConfirmedEpisode() {
        Episode third = episode(1, 3);
        assertEquals(1, shortcut(false, episode(1, 4), third));
        assertEquals(-1, shortcut(false, third, third));
        assertEquals(-1, shortcut(false, episode(2, 3)));
        assertEquals(-1, shortcut(false, new Episode(1, 3, Episode.PROVISIONAL, "", Collections.emptyList())));
        assertEquals(-1, DetailSelection.shortcut(new Details(show, Collections.singletonList(third)),
                "another.show", 1, 3, false, 0));
    }

    @Test public void aCompletedRecordOnlyContinuesToTheConfirmedAdjacentEpisode() {
        Episode third = episode(1, 3), fourth = episode(1, 4);
        assertEquals(0, shortcut(true, fourth, third));
        assertEquals(-1, shortcut(true, third));
        assertEquals(-1, shortcut(true, third, episode(2, 1)));
        assertEquals(-1, shortcut(true, third, episode(1, 5)));
        assertEquals(-1, shortcut(true, third, fourth, fourth));
        assertEquals(-1, shortcut(true, third, new Episode(1, 4, Episode.PROVISIONAL, "", Collections.emptyList())));
    }

    @Test public void unfinishedOlderEpisodeCanUseTheNormalProviderVerificationPath() {
        Episode prior = new Episode(1, 3, Episode.PROVISIONAL, "https://some.test/page/3/", Collections.emptyList());
        Details page = new Details(show, Collections.singletonList(prior));
        assertEquals(0, DetailSelection.shortcut(page, show.id(), 1, 3, false, 17_000));
        assertEquals(-1, DetailSelection.shortcut(page, show.id(), 1, 3, false, 0));
        assertEquals(-1, DetailSelection.shortcut(page, show.id(), 1, 3, true, 0));
        assertEquals(-1, DetailSelection.shortcut(page, "other", 1, 3, false, 17_000));
    }
}
