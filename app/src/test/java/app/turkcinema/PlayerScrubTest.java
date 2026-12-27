package app.turkcinema;

import org.junit.Test;

import static org.junit.Assert.*;

public class PlayerScrubTest {
    @Test public void sliderPositionIsBoundedAndScalesForMultiHourEpisodes() {
        assertEquals(0, PlayerScrub.tick(-20, 1000));
        assertEquals(0, PlayerScrub.tick(1234, 0));
        assertEquals(PlayerScrub.MAX / 4, PlayerScrub.tick(2_700_000, 10_800_000));
        assertEquals(PlayerScrub.MAX, PlayerScrub.tick(1200, 1000));
    }

    @Test public void movingTheThumbOnlyPreviewsUntilReleaseAndCommitsOnce() {
        PlayerScrub scrub = new PlayerScrub();
        scrub.begin(10_800_000);
        assertTrue(scrub.active());
        assertEquals(2_700_000, scrub.preview(PlayerScrub.MAX / 4));
        assertEquals(5_400_000, scrub.finish(PlayerScrub.MAX / 2));
        assertFalse(scrub.active());
        assertEquals(-1, scrub.finish(PlayerScrub.MAX));
    }

    @Test public void cancelledGestureAndUnknownDurationCannotSeekIntoAnotherEpisode() {
        PlayerScrub scrub = new PlayerScrub();
        scrub.begin(10_000);
        scrub.cancel();
        assertEquals(-1, scrub.finish(100));
        scrub.begin(-1);
        assertFalse(scrub.active());
        assertEquals(-1, scrub.finish(200));
        scrub.begin(1_000);
        assertEquals(1_000, scrub.finish(PlayerScrub.MAX + 1));
    }
}
