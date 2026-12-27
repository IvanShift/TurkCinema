package app.turkcinema;

import org.junit.Test;

import static app.turkcinema.PerformanceMode.*;
import static org.junit.Assert.*;

public class PerformanceModeTest {
    @Test public void autoHandlesSmallHeapsAndMemoryWarningsSeparately() {
        assertTrue(AUTO.lightweight(true, 256, false));
        assertTrue(AUTO.lightweight(false, 128, false));
        assertTrue(AUTO.lightweight(false, 256, true));
        assertFalse(AUTO.lightweight(false, 256, false));
        assertFalse(AUTO.lightweight(false, 0, false));
    }

    @Test public void manualChoicesRemainInControlEvenUnderPressure() {
        assertFalse(STANDARD.lightweight(true, 64, true));
        assertTrue(LIGHTWEIGHT.lightweight(false, 512, false));
    }

    @Test public void switchingAppsAloneIsNotALowMemoryEvent() {
        assertFalse(pressure(5));
        assertTrue(pressure(10));
        assertTrue(pressure(15));
        assertFalse(pressure(20));
        assertFalse(pressure(40));
    }
}
