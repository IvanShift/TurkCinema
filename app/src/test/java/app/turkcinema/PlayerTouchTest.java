package app.turkcinema;

import org.junit.Test;

import static org.junit.Assert.*;

public class PlayerTouchTest {
    @Test public void opaquePlayerGetsTapsAndIdleOverlayAfterItsStartButton() {
        assertFalse(PlayerActivity.webGestures(false, false, false, false));
        assertFalse(PlayerActivity.webGestures(true, false, true, false));
        assertTrue(PlayerActivity.webGestures(true, false, false, false));
    }

    @Test public void nativeTimelineRetainsGesturesAcrossModeChangesAndAfterAds() {
        assertFalse(PlayerActivity.webGestures(false, true, false, false));
        assertFalse(PlayerActivity.webGestures(true, true, false, false));
        assertTrue(PlayerActivity.webGestures(true, true, false, true));
        assertFalse(PlayerActivity.webGestures(false, false, false, true));
    }
}
