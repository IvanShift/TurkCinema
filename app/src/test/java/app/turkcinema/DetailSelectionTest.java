package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class DetailSelectionTest {
    private static Episode episode(int season, int number) {
        return new Episode(season, number, "", "", Collections.emptyList());
    }

    private final Details details = new Details(ModelTest.show("example.test", "series"),
            Arrays.asList(episode(1, 1), episode(1, 2), episode(2, 1), episode(2, 3)));

    @Test public void refreshKeepsConfirmedEpisodesOnFailureOrAnUnconfirmedResponse() {
        DetailSelection loaded = new DetailSelection(details, -1, 0, null);
        Episode provisional = new Episode(1, 1, Episode.PROVISIONAL, "", Collections.emptyList());
        assertFalse(loaded.accepts(null));
        assertFalse(loaded.accepts(new Details(details.show, Collections.emptyList())));
        assertFalse(loaded.accepts(new Details(details.show, Collections.singletonList(provisional))));
        assertTrue(loaded.accepts(new Details(details.show, Arrays.asList(provisional, episode(1, 2)))));
    }

    @Test public void aRedirectToAnotherShowCannotChangeTheActivePlaylist() {
        Details other = new Details(ModelTest.show("example.test", "other"), details.episodes);
        assertFalse(new DetailSelection(details, -1, 0, null).accepts(other));
    }

    @Test public void standalonePlayerRefreshesButCannotReplaceANumberedPlaylist() {
        Episode player = Episode.standalone("https://example.test/player", Collections.emptyList());
        Details standalone = new Details(details.show, Collections.singletonList(player));
        assertFalse(new DetailSelection(details, -1, 0, null).accepts(standalone));
        DetailSelection single = new DetailSelection(standalone, -1, 0, null);
        assertTrue(single.accepts(standalone));
        assertTrue(single.accepts(details));
    }

    @Test public void latestDoesNotJumpToAnUnconfirmedEntryWithTheSameNumber() {
        Episode provisional = new Episode(2, 3, Episode.PROVISIONAL, "", Collections.emptyList());
        Details changed = new Details(details.show, Arrays.asList(episode(1, 2), provisional));
        DetailSelection latest = new DetailSelection(changed, 0, 0, episode(2, 3));
        assertEquals(1, latest.season);
        assertEquals(0, latest.primary);
        assertFalse(latest.targetFound);
    }

    @Test public void vanishedPendingEpisodeDoesNotHandFocusToAnUnrelatedEpisode() {
        DetailSelection latest = new DetailSelection(details, 1, 0, episode(2, 4));
        assertEquals(1, latest.primary);
        assertFalse(latest.targetFound);
    }

    @Test public void refreshTracksEpisodeIdentityWhenMissingEpisodesAreInserted() {
        DetailSelection before = new DetailSelection(details, 0, 2, episode(2, 3));
        Details expanded = new Details(details.show, Arrays.asList(episode(1, 3), episode(2, 1),
                episode(2, 2), episode(2, 3), episode(2, 4), episode(3, 1)));
        DetailSelection after = new DetailSelection(expanded, 5, before.season, before.episodeAt(1));
        assertEquals(Arrays.asList(1, 2, 3), after.seasons);
        assertEquals(2, after.season);
        assertEquals(2, after.position);
        assertEquals(3, after.episodeAt(after.position).number);
        assertEquals(1, after.primary);
    }

    @Test public void latestOpensThePendingEpisodeButLeavesThePlayButtonOnResume() {
        DetailSelection latest = new DetailSelection(details, 2, 0, episode(2, 3));
        assertTrue(latest.targetFound);
        assertEquals(2, latest.season);
        assertEquals(1, latest.position);
        assertEquals(2, latest.primary);
    }

    @Test public void pendingEpisodeCanBeInADifferentSeasonFromHistory() {
        DetailSelection latest = new DetailSelection(details, 1, 0, episode(2, 3));
        assertEquals(2, latest.season);
        assertEquals(1, latest.position);
        assertEquals(2, latest.primary);
    }

    @Test public void unavailableTargetFallsBackToTheSelectedSeasonsResumePoint() {
        DetailSelection changed = new DetailSelection(details, 1, 1, episode(1, 3));
        assertEquals(1, changed.season);
        assertEquals(1, changed.position);
        assertEquals(1, changed.primary);
    }

    @Test public void vanishedSeasonFallsBackToHistoryOrFirstAvailableEpisode() {
        DetailSelection changed = new DetailSelection(details, 3, 3, episode(3, 1));
        assertEquals(2, changed.season);
        assertEquals(1, changed.position);
        assertEquals(3, changed.primary);
        DetailSelection first = new DetailSelection(details, -1, 3, episode(3, 1));
        assertEquals(1, first.season);
        assertEquals(0, first.position);
        assertEquals(0, first.primary);
    }

    @Test public void ordinaryEntryResumesAndExplicitSeasonChangesStayInThatSeason() {
        DetailSelection normal = new DetailSelection(details, 3, 0, null);
        assertEquals(2, normal.season);
        assertEquals(1, normal.position);
        assertEquals(3, normal.primary);
        DetailSelection chosen = new DetailSelection(details, 3, 1, null);
        assertEquals(1, chosen.season);
        assertEquals(0, chosen.position);
        assertEquals(0, chosen.primary);
        assertNull(chosen.episodeAt(-1));
        assertNull(chosen.episodeAt(2));
    }
}
