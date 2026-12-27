package app.turkcinema;

import org.junit.Test;
import static org.junit.Assert.*;

public class InputModeTest {
    @Test public void autoFollowsInputAndExplicitModesRemainStable() {
        assertTrue(InputMode.AUTO.touch(true));
        assertFalse(InputMode.AUTO.touch(false));
        assertTrue(InputMode.TOUCH.touch(false));
        assertFalse(InputMode.REMOTE.touch(true));
        assertEquals(InputMode.AUTO, InputMode.read("future"));
        for (InputMode mode : InputMode.values()) assertEquals(mode, InputMode.read(mode.name()));
    }

    @Test public void scaleKeepsTheFullLandscapeLayoutVisible() {
        assertEquals(160, InputMode.density(1280, 800, 160));
        assertEquals(213, InputMode.density(1280, 720, 213));
        assertEquals(320, InputMode.density(1920, 1080, 480));
        assertEquals(160, InputMode.density(600, 960, 240));
        assertEquals(240, InputMode.density(1920, 1200, 240));
    }
}
