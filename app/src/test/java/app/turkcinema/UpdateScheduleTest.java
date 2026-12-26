package app.turkcinema;

import org.junit.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

public class UpdateScheduleTest {
    private static final long HOUR = TimeUnit.HOURS.toMillis(1);
    private static final long NOW = HOUR * 100;

    @Test public void firstVisitChecksUnlessDisabled() {
        assertTrue(UpdateSchedule.due(true, NOW, 0, 0));
        assertFalse(UpdateSchedule.due(false, NOW, 0, 0));
    }

    @Test public void successfulCheckOrDismissedOfferWaitsOneDay() {
        assertFalse(UpdateSchedule.due(true, NOW, NOW - 23 * HOUR, NOW - 23 * HOUR));
        assertTrue(UpdateSchedule.due(true, NOW, NOW - 24 * HOUR, NOW - 24 * HOUR));
    }

    @Test public void failedCheckCanRetryEarlierWithoutPollingOnEveryResume() {
        assertFalse(UpdateSchedule.due(true, NOW, 0, NOW - HOUR + 1));
        assertTrue(UpdateSchedule.due(true, NOW, 0, NOW - HOUR));
    }

    @Test public void correctingTheTvClockCannotBlockUpdatesIndefinitely() {
        assertTrue(UpdateSchedule.due(true, NOW, NOW + HOUR, NOW + HOUR));
    }
}
