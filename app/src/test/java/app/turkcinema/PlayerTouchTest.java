package app.turkcinema;

import org.junit.Test;

import static org.junit.Assert.*;

public class PlayerTouchTest {
    @Test public void opaquePlayerGetsTapsAndIdleOverlayAfterItsStartButton() {
        assertFalse(PlayerScreen.webGestures(false, false, false, false));
        assertFalse(PlayerScreen.webGestures(true, false, true, false));
        assertTrue(PlayerScreen.webGestures(true, false, false, false));
    }

    @Test public void nativeTimelineRetainsGesturesAcrossModeChangesAndAfterAds() {
        assertFalse(PlayerScreen.webGestures(false, true, false, false));
        assertFalse(PlayerScreen.webGestures(true, true, false, false));
        assertTrue(PlayerScreen.webGestures(true, true, false, true));
        assertFalse(PlayerScreen.webGestures(false, false, false, true));
    }
}
