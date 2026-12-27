package app.turkcinema;

import org.junit.Test;
import static app.turkcinema.IntroMarker.Mode.*;
import static app.turkcinema.IntroSession.Action.*;
import static org.junit.Assert.*;

public class IntroSessionTest {
    private static final long LENGTH = 7_200_000;
    private final IntroMarker marker = new IntroMarker(155_000, 3, "frame");

    private IntroSession open(IntroMarker point) {
        return new IntroSession(point, 4, true, "frame");
    }

    @Test public void askOnlyOnLaterEpisodesAndOnlyForAFreshStart() {
        assertEquals(OFFER, open(marker).sample(0, LENGTH, 0, true));
        assertEquals(NONE, open(null).sample(0, LENGTH, 0, true));
        assertEquals(NONE, open(marker.with(OFF)).sample(0, LENGTH, 0, true));
        for (int number : new int[]{1, 3}) {
            IntroSession earlier = new IntroSession(marker, number, true, "frame");
            assertEquals(NONE, earlier.sample(0, LENGTH, 0, true));
        }
        IntroSession resumed = new IntroSession(marker.with(AUTO), 4, false, "frame");
        assertEquals(NONE, resumed.sample(500, LENGTH, 0, true));
        assertEquals(NONE, resumed.sample(0, LENGTH, 10_000, true));
    }

    @Test public void automaticSkippingHasACancellableCountdownAndConsumesOneSeek() {
        IntroSession automatic = open(marker.with(AUTO));
        assertEquals(COUNTDOWN, automatic.sample(0, LENGTH, 20_000, true));
        assertEquals(4, automatic.remaining(20_000));
        assertEquals(COUNTDOWN, automatic.sample(3999, LENGTH, 23_999, true));
        assertEquals(SEEK, automatic.sample(4000, LENGTH, 24_000, true));
        assertEquals(NONE, automatic.sample(0, LENGTH, 30_000, true));
        assertEquals(0, automatic.skip(0, LENGTH));
    }

    @Test public void pauseSeekMenuStopAndStaleButtonsCannotTriggerAuto() {
        IntroSession session = open(marker.with(AUTO));
        assertEquals(COUNTDOWN, session.sample(0, LENGTH, 2000, true));
        assertEquals(NONE, session.sample(3000, LENGTH, 5000, false));
        assertEquals(NONE, session.sample(4000, LENGTH, 6000, true));
        assertEquals(0, session.skip(0, LENGTH));
        IntroSession cancelled = open(marker);
        cancelled.cancel();
        assertEquals(NONE, cancelled.sample(0, LENGTH, 0, true));
        assertEquals(0, cancelled.skip(0, LENGTH));
    }

    @Test public void aDifferentOrUnknownEditionAlwaysRequiresAChoice() {
        assertEquals(OFFER, new IntroSession(marker.with(AUTO), 4, true, "other").sample(0, LENGTH, 0, true));
        IntroMarker uncertain = new IntroMarker(155_000, 3, "").with(AUTO);
        assertEquals(OFFER, new IntroSession(uncertain, 4, true, "").sample(0, LENGTH, 0, true));
    }

    @Test public void anOfferExpiresAndCannotReappearAfterRewinding() {
        IntroSession session = open(marker);
        assertEquals(OFFER, session.sample(0, LENGTH, 0, true));
        assertEquals(NONE, session.sample(13000, LENGTH, 13000, true));
        assertEquals(NONE, session.sample(0, LENGTH, 14000, true));
        assertEquals(0, session.skip(0, LENGTH));
    }

    @Test public void aSelectionIsForwardOnlyAndUsesCurrentDuration() {
        IntroSession session = open(marker);
        assertEquals(0, session.skip(0, LENGTH));
        assertEquals(OFFER, session.sample(0, LENGTH, 0, true));
        assertEquals(marker.end, session.skip(500, LENGTH));
        assertEquals(0, session.skip(500, LENGTH));
        for (long position : new long[]{154_999, 155_000, 190_000}) {
            IntroSession stale = open(marker);
            stale.sample(0, LENGTH, 0, true);
            assertEquals(0, stale.skip(position, LENGTH));
        }
        IntroSession shortened = open(marker);
        shortened.sample(0, LENGTH, 0, true);
        assertEquals(0, shortened.skip(3000, 100_000));
        assertEquals(NONE, open(marker).sample(0, 0, 0, true));
    }
}
