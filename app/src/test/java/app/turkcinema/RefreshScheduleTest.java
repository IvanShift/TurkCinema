package app.turkcinema;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class RefreshScheduleTest {
    @Test public void elapsedTimeIncludesTimeAwayAndDoesNotAccumulateMissedTicks() {
        RefreshSchedule schedule = new RefreshSchedule(15);
        schedule.reset(10_000);
        assertEquals(900_000, schedule.remaining(10_000));
        assertEquals(1, schedule.remaining(909_999));
        assertEquals(0, schedule.remaining(910_000));
        assertEquals(0, schedule.remaining(4_000_000));
        schedule.reset(4_000_000);
        assertEquals(900_000, schedule.remaining(4_000_000));
    }

    @Test public void oneHourIsTheDefaultAndManualModeHasNoDeadline() {
        assertEquals(60, RefreshSchedule.DEFAULT_MINUTES);
        RefreshSchedule invalid = new RefreshSchedule(-1);
        invalid.reset(12);
        assertEquals(3_600_000, invalid.remaining(12));
        RefreshSchedule manual = new RefreshSchedule(0);
        manual.reset(0);
        assertEquals(RefreshSchedule.DISABLED, manual.remaining(86_400_000L));
    }

    @Test public void switchingIntervalsStartsANewCountdown() {
        RefreshSchedule schedule = new RefreshSchedule(60);
        schedule.reset(0);
        schedule.configure(360, 42_000);
        assertEquals(21_600_000, schedule.remaining(42_000));
        schedule.configure(360, 43_000);
        assertEquals(21_599_000, schedule.remaining(43_000));
        schedule.configure(0, 50_000);
        assertEquals(RefreshSchedule.DISABLED, schedule.remaining(50_000));
    }
}
