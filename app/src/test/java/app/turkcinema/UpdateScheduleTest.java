package app.turkcinema;

import org.junit.Test;

import static org.junit.Assert.*;

public class UpdateScheduleTest {
    @Test public void laterOnlyDefersTheSameAutomaticOfferForOneDay() {
        long then = 100_000_000L;
        assertFalse(UpdateSchedule.offer("1.2", false, "1.2", then, then + 86_399_999));
        assertTrue(UpdateSchedule.offer("1.2", false, "1.2", then, then + 86_400_000));
        assertTrue(UpdateSchedule.offer("1.3", false, "1.2", then, then + 1));
        assertTrue(UpdateSchedule.offer("1.2", true, "1.2", then, then + 1));
        assertTrue(UpdateSchedule.offer("1.2", false, "1.2", then, then - 1));
    }

    private final UpdateSchedule schedule = new UpdateSchedule();

    @Test public void everyLauncherReturnChecksEvenImmediatelyAfterThePreviousCheck() {
        schedule.started();
        assertTrue(schedule.takeOpening(true));
        assertFalse(schedule.takeOpening(true));
        schedule.stopped(false);
        schedule.started();
        assertTrue(schedule.takeOpening(true));
    }

    @Test public void changingFocusOrRecreatingAnActivityDoesNotCheckAgain() {
        schedule.started();
        assertTrue(schedule.takeOpening(true));
        schedule.stopped(true);
        schedule.started();
        assertFalse(schedule.takeOpening(true));
        assertFalse(schedule.takeOpening(true));
    }

    @Test public void interruptedCheckCanRetryOnceAfterItsOwnerIsDestroyed() {
        schedule.started();
        assertTrue(schedule.takeOpening(true));
        schedule.stopped(true);
        schedule.retryInterrupted();
        schedule.started();
        assertTrue(schedule.takeOpening(true));
        assertFalse(schedule.takeOpening(true));
    }

    @Test public void interruptedChecksStayDisabledInDebugBuilds() {
        schedule.started();
        assertTrue(schedule.takeOpening(true));
        schedule.retryInterrupted();
        assertFalse(schedule.takeOpening(false));
        assertFalse(schedule.takeOpening(true));
    }

    @Test public void detailAndPlayerRoundTripsStayInOneOpening() {
        schedule.started();
        assertTrue(schedule.takeOpening(true));
        for (int i = 0; i < 4; i++) {
            schedule.started();
            schedule.stopped(false);
        }
        assertFalse(schedule.takeOpening(true));
    }

    @Test public void backgroundingFromDetailsChecksOnceWhenTheCatalogueReturns() {
        schedule.started();
        assertTrue(schedule.takeOpening(true));
        schedule.started();
        schedule.stopped(false);
        schedule.stopped(false);
        schedule.started();
        schedule.started();
        schedule.stopped(false);
        assertTrue(schedule.takeOpening(true));
        assertFalse(schedule.takeOpening(true));
    }

    @Test public void skippingChecksInDebugBuildsConsumesTheOpening() {
        schedule.started();
        assertFalse(schedule.takeOpening(false));
        assertFalse(schedule.takeOpening(true));
        schedule.stopped(false);
        schedule.started();
        assertTrue(schedule.takeOpening(true));
    }

    @Test public void permissionInstallerAndExternalPlaybackReturnsDoNotTriggerChecks() {
        schedule.started();
        assertTrue(schedule.takeOpening(true));
        schedule.expectExternalReturn();
        schedule.stopped(false);
        schedule.started();
        assertFalse(schedule.takeOpening(true));
        schedule.stopped(false);
        schedule.started();
        assertTrue(schedule.takeOpening(true));
    }

    @Test public void transparentSystemDialogCannotSuppressTheNextLauncherReturn() {
        schedule.started();
        assertTrue(schedule.takeOpening(true));
        schedule.expectExternalReturn();
        assertFalse(schedule.takeOpening(true));
        schedule.stopped(false);
        schedule.started();
        assertTrue(schedule.takeOpening(true));
    }
}
