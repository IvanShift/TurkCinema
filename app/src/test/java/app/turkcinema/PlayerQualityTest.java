package app.turkcinema;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.NavigableSet;
import java.util.TreeSet;

import static org.junit.Assert.*;

public class PlayerQualityTest {
    private final PlayerQuality quality = new PlayerQuality("");
    private final NavigableSet<Integer> tracks = new TreeSet<>(Arrays.asList(360, 480, 540, 720, 1080));

    @Test public void aLowerPlaylistWithMultipleTracksDoesNotResetTo720() {
        PlayerQuality lower = new PlayerQuality("480p");
        lower.tracks(tracks);
        assertEquals(480, lower.height());
        assertEquals(480, PlayerQuality.preferredHeight("480p"));
        assertEquals(720, PlayerQuality.preferredHeight("adaptive"));
    }

    @Test public void pins720ThenRetries480OnceEvenAfterTracksReload() {
        quality.tracks(tracks);
        assertEquals(720, quality.height());
        assertTrue(quality.retryLower(tracks, 0));
        quality.tracks(Collections.emptyNavigableSet());
        quality.tracks(tracks);
        assertEquals(480, quality.height());
        assertFalse(quality.retryLower(tracks, 720));
    }

    @Test public void missing480UsesTheNearestLowerTrack() {
        tracks.remove(480);
        tracks.remove(540);
        quality.tracks(tracks);
        assertTrue(quality.retryLower(tracks, 0));
        assertEquals(360, quality.height());
    }

    @Test public void missing720LeavesAutoAndNeverUpscalesForRecovery() {
        tracks.remove(720);
        quality.tracks(tracks);
        assertEquals(0, quality.height());
        assertFalse(quality.retryLower(tracks, 360));
        assertFalse(quality.retryLower(tracks, 0));
    }

    @Test public void aSingleTrackIsNotAnAlternativeOrTheFinalAdaptiveList() {
        NavigableSet<Integer> single = new TreeSet<>(Collections.singleton(480));
        quality.tracks(single);
        assertFalse(quality.retryLower(single, 720));
        quality.tracks(tracks);
        assertEquals(720, quality.height());
    }

    @Test public void manualAutoAndFixedChoicesSurviveRefreshAndStartANewRetryRound() {
        quality.tracks(tracks);
        quality.select(0);
        quality.tracks(tracks);
        assertEquals(0, quality.height());
        assertTrue(quality.retryLower(tracks, 720));
        quality.select(480);
        quality.tracks(tracks);
        assertEquals(480, quality.height());
        assertTrue(quality.retryLower(tracks, 720));
        assertEquals(360, quality.height());
    }
}
