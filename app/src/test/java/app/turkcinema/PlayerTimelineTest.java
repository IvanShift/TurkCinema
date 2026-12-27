package app.turkcinema;

import org.junit.Test;

import static app.turkcinema.PlayerTimeline.Change.*;
import static org.junit.Assert.*;

public final class PlayerTimelineTest {
    private final PlayerTimeline timeline = new PlayerTimeline();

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
        timeline.ad();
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
