package app.turkcinema;

import org.junit.Test;
import static android.media.session.PlaybackState.*;
import static org.junit.Assert.*;

public final class MediaControlsTest {
    private final PlayerTimeline timeline = new PlayerTimeline();

    @Test public void theSystemSeesWaitingInsteadOfAFalseClock() {
        timeline.open(0, true);
        assertEquals(STATE_BUFFERING, MediaControls.state(timeline, false));
        timeline.sample(1_000, 45_000, true, false);
        assertEquals(STATE_PLAYING, MediaControls.state(timeline, false));
        timeline.adDeadline(2_000);
        assertEquals(STATE_BUFFERING, MediaControls.state(timeline, false));
        timeline.play(false);
        assertEquals(STATE_PAUSED, MediaControls.state(timeline, false));
        assertEquals(STATE_ERROR, MediaControls.state(timeline, true));
    }

    @Test public void onlyAvailableCommandsAreOffered() {
        timeline.open(0, true);
        long waiting = MediaControls.actions(timeline, false);
        assertEquals(0, waiting & (ACTION_SEEK_TO | ACTION_REWIND | ACTION_FAST_FORWARD | ACTION_SKIP_TO_NEXT));
        assertNotEquals(0, waiting & ACTION_PAUSE);
        timeline.sample(1_000, 45_000, true, false);
        long playing = MediaControls.actions(timeline, true);
        for (long action : new long[]{ACTION_SEEK_TO, ACTION_REWIND, ACTION_FAST_FORWARD, ACTION_SKIP_TO_NEXT})
            assertNotEquals(0, playing & action);
    }

    @Test public void ordinaryPlaybackDoesNotRepublishThePosition() {
        assertFalse(MediaControls.drifted(10_000, 10_500));
        assertFalse(MediaControls.drifted(10_500, 10_000));
        assertTrue(MediaControls.drifted(10_000, 25_000));
        assertTrue(MediaControls.drifted(25_000, 10_000));
    }
}
