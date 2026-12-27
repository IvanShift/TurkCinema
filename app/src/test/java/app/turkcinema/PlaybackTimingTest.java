package app.turkcinema;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackTimingTest {
    private final PlaybackTiming clock = new PlaybackTiming();

    @Test public void choicesAreBoundedAndSeekStillAcceleratesOnLongHolds() {
        assertEquals(100, PlaybackTiming.speed(-100));
        assertEquals(100, PlaybackTiming.speed("150"));
        assertEquals(50, PlaybackTiming.speed(50));
        assertEquals(200, PlaybackTiming.speed(200));
        assertEquals(10, PlaybackTiming.step(61));
        assertEquals(5, PlaybackTiming.step(5));
        assertEquals(5_000, PlayerRules.seek(0, 0, 1, 0, 5));
        assertEquals(30_000, PlayerRules.seek(0, 0, 1, 0, 30));
        assertEquals(60_000, PlayerRules.seek(0, 0, 1, 20, 5));
        assertEquals(60_000, PlayerRules.seek(0, 0, 1, 20, 30));
        assertEquals(0, PlayerRules.seek(10_000, 0, -1, 0, 15));
    }

    @Test public void remainingTimeAndBannerUsePlaybackSpeedAndRoundUp() {
        assertEquals(15_000, PlaybackTiming.remaining(75_000, 105_000, 200));
        assertEquals(60_000, PlaybackTiming.remaining(75_000, 105_000, 50));
        assertEquals(0, PlaybackTiming.remaining(10_000, 0, 100));
        assertEquals(0, PlaybackTiming.remaining(50_000, 50_000, 100));
        assertEquals(0, PlaybackTiming.countdown(10_001));
        assertEquals(10, PlaybackTiming.countdown(10_000));
        assertEquals(2, PlaybackTiming.countdown(1_010));
        assertEquals(1, PlaybackTiming.countdown(1));
        assertEquals(0, PlaybackTiming.countdown(0));
    }

    @Test public void sleepUsesElapsedRealtimeAndSurvivesEpisodeBoundaries() {
        clock.sleep(30, 5000);
        assertEquals(30, clock.minutes(5001));
        assertFalse(clock.expired(6000, true));
        assertTrue(clock.beforeDeadline(6000, 1000));
        assertFalse(clock.beforeDeadline(1_800_000, 10_000));
        assertFalse(clock.expired(1_804_999, false));
        assertTrue(clock.expired(1_805_000, false));
        clock.sleep(0, 99);
        assertEquals(0, clock.minutes(100));
        assertFalse(clock.expired(1_805_000, true));
    }

    @Test public void episodeSleepWaitsForConfirmedEndAndSuppressesAutoplayCountdown() {
        clock.sleep(PlaybackTiming.END, 1000);
        assertFalse(clock.expired(1_000_000, false));
        assertFalse(clock.beforeDeadline(1_000_000, 1));
        assertEquals(PlaybackTiming.END, clock.minutes(1_000_000));
        assertTrue(clock.expired(1_000_000, true));
    }
}
