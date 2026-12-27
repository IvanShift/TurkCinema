package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import org.json.JSONObject;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class DetailPlaylistTest {
    private static Episode episode(int season, int number) {
        return new Episode(season, number, "", "", List.of());
    }

    private final Episode first = episode(1, 1);
    private final Episode last = episode(1, 2);
    private final Episode nextSeason = episode(2, 1);
    private final Details details = new Details(ModelTest.show("sample.test", "show"),
            List.of(first, last, nextSeason));
    private final DetailPlaylist list = new DetailPlaylist();

    private Library.Record bookmark(int season, int number, boolean completed) throws Exception {
        return Library.Record.read(new JSONObject().put("show", details.show.toJson())
                .put("season", season).put("number", number).put("completed", completed).toString());
    }

    @Test public void cachedRowsDoNotSupplyPlayerOrMarkWatchedActions() throws Exception {
        list.preview(details, bookmark(2, 1, false));
        assertEquals(2, list.rows().season);
        assertNull(list.selection());
        assertTrue(list.confirmed().isEmpty());
        assertTrue(list.clearPreview());
        assertFalse(list.clearPreview());
        assertNull(list.rows());
    }

    @Test public void completionOffersSuccessorAndOnlyReplaysAtTheSeasonBoundary() throws Exception {
        list.select(details, bookmark(1, 1, true), 0, null);
        assertEquals(1, list.primary(false));
        assertTrue(list.resuming(1));
        assertFalse(list.replaying(1));
        list.select(details, bookmark(1, 2, true), 0, null);
        assertEquals(1, list.primary(false));
        assertFalse(list.resuming(1));
        assertTrue(list.replaying(1));
        list.select(details, bookmark(1, 2, true), 2, null);
        assertEquals(2, list.primary(false));
        assertFalse(list.replaying(2));
    }

    @Test public void touchOverrideFollowsTheExactEpisodeWhileRemoteUsesTheBookmark() throws Exception {
        list.remember(last);
        list.select(details, bookmark(1, 1, false), 1, first);
        assertEquals(1, list.primary(true));
        assertEquals(0, list.primary(false));
        assertTrue(list.marked(episode(1, 2)));
        assertFalse(list.marked(episode(2, 2)));
        list.select(details, null, 2, nextSeason);
        assertEquals(2, list.primary(true));
        list.select(details, null, 1, first);
        list.remember(null);
        assertEquals(0, list.primary(true));
    }

    @Test public void placeholderCannotInheritTouchOrMarkWatchedFromAnEarlierPlaylist() {
        Episode pending = new Episode(1, 2, Episode.PROVISIONAL, "", List.of());
        list.remember(last);
        list.select(new Details(details.show, List.of(first, pending, nextSeason)), null, 1, first);
        assertEquals(0, list.primary(true));
        assertEquals(List.of(first), list.confirmed());
        list.select(details, null, 2, nextSeason);
        assertEquals(List.of(nextSeason), list.confirmed());
    }

    @Test public void aPendingTransferCannotLaunchAgainstAReplacedPlaylist() {
        assertFalse(list.start(details, 0));
        list.select(details, null, 1, first);
        assertFalse(list.start(details, -1));
        assertFalse(list.start(details, 3));
        assertTrue(list.start(details, 1));
        assertTrue(list.marked(last));
        Details updated = new Details(details.show, List.of(last, nextSeason));
        list.select(updated, null, 1, last);
        assertFalse(list.start(details, 0));
        assertTrue(list.marked(last));
    }
}
