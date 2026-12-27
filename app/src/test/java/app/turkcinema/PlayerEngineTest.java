package app.turkcinema;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PlayerEngineTest {
    private static final class Surface extends PlayerEngine {
        int releases;
        boolean closedDuringRelease;
        @Override void dispose() {
            releases++;
            closedDuringRelease = closed();
        }
    }

    @Test public void startupFailureDisposesTheUnpublishedEngineExactlyOnce() {
        Surface surface = new Surface();
        IllegalStateException failure = new IllegalStateException("prepare failed");
        try {
            surface.configure(() -> { throw failure; });
            fail("The owner needs the setup error to choose its fallback");
        } catch (IllegalStateException expected) {
            assertSame(failure, expected);
        }
        assertEquals(1, surface.releases);
        assertTrue(surface.closedDuringRelease);
        surface.release();
        assertEquals(1, surface.releases);
    }

    @Test public void releasingTheSameEngineTwiceCannotReenterAnActiveCallback() {
        Surface surface = new Surface();
        surface.configure(() -> assertFalse(surface.closed()));
        assertFalse(surface.closed());
        surface.release();
        surface.release();
        assertTrue(surface.closedDuringRelease);
        assertEquals(1, surface.releases);
    }
}
