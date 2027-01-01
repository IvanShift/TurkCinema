package app.turkcinema;

import org.junit.Test;

import static app.turkcinema.PlayerTimeline.Change.*;
import static org.junit.Assert.*;

public final class PlayerTimelineTest {
    private final PlayerTimeline timeline = new PlayerTimeline();

    @Test public void onlyConfirmedNativePauseUsesSlowChecksAndPlayRestoresNormalPolling() {
        timeline.open(0, false);
        assertEquals(500, timeline.pollDelay(true, false));
        timeline.sample(15_000, 45_000, false, false);
        assertEquals(2_000, timeline.pollDelay(true, false));
        assertEquals(500, timeline.pollDelay(false, false));
        timeline.play(true);
        assertEquals(500, timeline.pollDelay(true, false));
        timeline.unbind();
        assertEquals(500, timeline.pollDelay(true, false));
    }

    @Test public void finishedOrPassiveVideoStopsPollingUntilTheNextAttempt() {
        timeline.open(0, true);
        assertEquals(0, timeline.pollDelay(false, true));
        timeline.sample(1_000, 45_000, true, false);
        timeline.sample(45_000, 45_000, false, true);
        assertEquals(0, timeline.pollDelay(true, false));
        assertEquals(0, timeline.pollDelay(false, false));
        timeline.open(0, true);
        assertEquals(500, timeline.pollDelay(false, false));
    }

    @Test public void aMidrollGetsOneDeadlineUntilPlaybackResumesOrTheAttemptIsReleased() {
        timeline.open(0, true);
        timeline.sample(1_000, 45_000, true, false);
        assertEquals(122_000, timeline.adDeadline(2_000));
        // A nested frame cancels the handler. A later ad must rearm the original deadline.
        assertEquals(122_000, timeline.adDeadline(62_000));
        assertEquals(122_000, timeline.adDeadline(123_000));
        assertEquals(1_000, timeline.position());
        assertEquals(REVEAL, timeline.sample(1_500, 45_000, true, false));
        assertEquals(244_000, timeline.adDeadline(124_000));
        timeline.unbind();
        assertFalse(timeline.inAd());
        assertEquals(245_000, timeline.adDeadline(125_000));
    }

    @Test public void arrowKeysDuringAMidrollCannotMoveTheEpisodeBookmark() {
        timeline.open(0, true);
        assertFalse(timeline.seekable());
        timeline.sample(600_000, 2_700_000, true, false);
        assertTrue(timeline.seekable());
        timeline.adDeadline(5_000);
        assertFalse(timeline.seekable());
        assertEquals(600_000, timeline.position());
        timeline.sample(600_500, 2_700_000, true, false);
        assertTrue(timeline.seekable());
        timeline.sample(2_700_000, 2_700_000, false, true);
        assertFalse(timeline.seekable());
    }

    @Test public void shortCutOrImmediateEndDoesNotReplaceTheOriginalBookmark() {
        timeline.open(45_000, true);
        assertEquals(REJECT, timeline.sample(0, 30_000, true, false));
        assertEquals(REJECT, timeline.sample(0, 0, false, true));
        assertFalse(timeline.confirmed());
        assertEquals(45_000, timeline.position());
        assertFalse(timeline.completed());
    }

    @Test public void switchingEngineKeepsTheLastConfirmedPositionAndPauseIntent() {
        timeline.open(5_000, true);
        assertEquals(FIRST, timeline.sample(7_000, 90_000, true, false));
        assertEquals(REVEAL, timeline.sample(9_000, 90_000, false, false));
        timeline.unbind();
        assertFalse(timeline.confirmed());
        assertFalse(timeline.playing());
        assertEquals(9_000, timeline.position());
        assertEquals(FIRST, timeline.sample(9_000, 0, false, false));
        assertEquals(STEADY, timeline.sample(9_000, 90_000, false, false));
    }

    @Test public void adExitRevealsControlsAndAnEndedEpisodeCannotReopenFromALateSample() {
        timeline.open(0, true);
        assertEquals(FIRST, timeline.sample(0, 45_000, true, false));
        timeline.adDeadline(200);
        assertTrue(timeline.inAd());
        assertEquals(REVEAL, timeline.sample(9_000, 45_000, true, false));
        assertFalse(timeline.inAd());
        assertEquals(REVEAL, timeline.sample(45_000, 45_000, true, true));
        assertFalse(timeline.playing());
        assertEquals(IGNORE, timeline.sample(0, 45_000, true, false));
        assertEquals(45_000, timeline.position());
        timeline.open(2_000, true);
        assertFalse(timeline.completed());
        assertEquals(0, timeline.duration());
        assertEquals(FIRST, timeline.sample(2_000, 0, true, false));
    }

    @Test public void periodicWritesStopWhilePausedAndBeforeTheFirstFrame() {
        timeline.open(0, true);
        assertFalse(timeline.saveDue(90_000));
        timeline.sample(500, 12_000, true, false);
        timeline.saved(90_000);
        assertFalse(timeline.saveDue(94_999));
        assertTrue(timeline.saveDue(95_000));
        timeline.play(false);
        assertFalse(timeline.saveDue(100_000));
        timeline.seek(2_000);
        assertEquals(2_000, timeline.position());
        timeline.play(true);
        timeline.unbind();
        assertFalse(timeline.saveDue(110_000));
    }
}
