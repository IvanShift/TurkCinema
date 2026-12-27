package app.turkcinema;

import android.content.SharedPreferences;
import org.junit.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;
import static app.turkcinema.PlayerRecovery.Link.*;

public class SourceReportsTest {
    private static final String FIRST = "turserial.ru";
    private static final String SECOND = "turkishtv.cc";
    private static final Set<String> BOTH = new LinkedHashSet<>(List.of(FIRST, SECOND));
    private static final HealthReport OK = new HealthReport(HealthReport.Stage.EPISODES,
            Diagnostics.Status.READY, 800, 10_000);
    private static final HealthReport FAILED = new HealthReport(HealthReport.Stage.CATALOGUE,
            Diagnostics.Status.UNAVAILABLE, 150, 20_000);
    private final SharedPreferences store = LibraryTest.preferences();
    private final SourceReports reports = new SourceReports(store);

    @Test public void eachEnabledProviderGetsOneCheckDailyIncludingFailedSamples() {
        assertTrue(reports.enabled());
        assertEquals(FIRST, reports.next(BOTH, 10_000, ONLINE).site);
        reports.save(FIRST, OK, ONLINE);
        assertEquals(SECOND, reports.next(BOTH, 10_002, ONLINE).site);
        assertNull(reports.next(Set.of(FIRST), 11_000, ONLINE).site);
        reports.save(SECOND, FAILED, ONLINE);
        SourceReports.Next next = new SourceReports(store).next(BOTH, 30_000, ONLINE);
        assertNull(next.site);
        assertEquals(86_380_000, next.delay);
        assertEquals(FIRST, reports.next(BOTH, 86_410_000, ONLINE).site);
        assertEquals(SECOND, reports.next(Set.of(SECOND), 86_420_000, ONLINE).site);
    }

    @Test public void optOutSurvivesRelaunchManualChecksAndRouteChanges() {
        reports.toggle();
        reports.save(FIRST, OK, ONLINE);
        SourceReports restored = new SourceReports(store);
        assertFalse(restored.enabled());
        assertEquals(800, restored.latest(FIRST).elapsed);
        assertNull(restored.next(BOTH, 90_000_000, ONLINE));
        restored.forgetRoute();
        assertNull(restored.latest(FIRST));
        assertFalse(restored.enabled());
        restored.toggle();
        assertEquals(FIRST, restored.next(BOTH, 40_000, ONLINE).site);
    }

    @Test public void offlineProbesKeepTheLastResultAndWaitOneMinuteWhenDue() {
        reports.save(FIRST, OK, ONLINE);
        assertFalse(reports.save(FIRST, FAILED, OFFLINE));
        assertEquals(OK.encode(), reports.latest(FIRST).encode());
        assertNull(reports.latest(SECOND));
        SourceReports.Next deferred = reports.next(BOTH, 90_000_000, OFFLINE);
        assertNull(deferred.site);
        assertEquals(60_000, deferred.delay);
        assertEquals(FIRST, reports.next(BOTH, 90_000_000, UNVERIFIED).site);
        assertTrue(reports.save(SECOND, OK, UNVERIFIED));
        assertEquals(OK.encode(), reports.latest(SECOND).encode());
        assertEquals(86_390_000, reports.next(BOTH, 20_000, OFFLINE).delay);
        reports.toggle();
        assertNull(reports.next(BOTH, 90_000_000, OFFLINE));
    }

    @Test public void noChecksOutsideHomeOrWhenManualRefreshOnly() {
        assertTrue(SourceReports.automatic(true, true, true, 60));
        assertFalse(SourceReports.automatic(true, true, true, 0));
        assertFalse(SourceReports.automatic(false, true, true, 60));
        assertFalse(SourceReports.automatic(true, false, true, 60));
        assertFalse(SourceReports.automatic(true, true, false, 60));
    }
}
