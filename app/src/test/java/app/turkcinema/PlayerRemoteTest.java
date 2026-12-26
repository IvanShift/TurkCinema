package app.turkcinema;

import org.junit.Test;

import static android.view.KeyEvent.*;
import static app.turkcinema.PlayerRemote.*;
import static org.junit.Assert.assertEquals;

public class PlayerRemoteTest {
    @Test public void loadingTracksBeforeFirstMenuOpenSelectsFirstAvailableOption() {
        int stream = focus(0, false, 5, i -> i == 2);
        assertEquals(2, stream);
        assertEquals(0, focus(stream, false, 5, i -> true));
        assertEquals(2, focus(stream, true, 5, i -> true));
        assertEquals(1, focus(stream, true, 5, i -> i == 1 || i == 3));
        assertEquals(-1, focus(stream, false, 5, i -> false));
    }

    @Test public void lastEmbedWithoutOptionsRetainsAllFourDirections() {
        assertEquals(EMBED, resolve(KEYCODE_DPAD_UP, false, true, false));
        assertEquals(EMBED, resolve(KEYCODE_DPAD_DOWN, false, true, false));
        assertEquals(EMBED, resolve(KEYCODE_DPAD_LEFT, false, true, false));
        assertEquals(EMBED, resolve(KEYCODE_DPAD_RIGHT, false, true, false));
    }

    @Test public void previousMenuCannotStealOkWhileNewPlayerLoads() {
        assertEquals(TOGGLE_PLAY, resolve(KEYCODE_DPAD_CENTER, true, false, false));
        assertEquals(EMBED, resolve(KEYCODE_DPAD_CENTER, true, true, false));
    }

    @Test public void arrowsSeekOnlyWhileTheTimelineHasFocus() {
        assertEquals(REWIND, resolve(KEYCODE_DPAD_LEFT, false, false, true));
        assertEquals(FORWARD, resolve(KEYCODE_DPAD_RIGHT, false, false, true));
        assertEquals(PREVIOUS_ACTION, resolve(KEYCODE_DPAD_LEFT, true, false, true));
        assertEquals(NEXT_ACTION, resolve(KEYCODE_DPAD_RIGHT, true, false, true));
        assertEquals(MENU, resolve(KEYCODE_DPAD_DOWN, false, false, true));
        assertEquals(MENU, resolve(KEYCODE_DPAD_UP, true, false, true));
    }

    @Test public void okActivatesFocusedOptionWithoutPausingVideo() {
        assertEquals(TOGGLE_PLAY, resolve(KEYCODE_DPAD_CENTER, false, false, true));
        assertEquals(ACTIVATE, resolve(KEYCODE_DPAD_CENTER, true, false, true));
        assertEquals(ACTIVATE, resolve(KEYCODE_ENTER, true, false, true));
        assertEquals(TOGGLE_PLAY, resolve(KEYCODE_MEDIA_PLAY_PAUSE, true, false, true));
        assertEquals(SYSTEM, resolve(KEYCODE_VOLUME_UP, false, false, true));
    }

    @Test public void embedGetsKeysOnlyOutsideMenuAndNeverTakesBack() {
        assertEquals(EMBED, resolve(KEYCODE_DPAD_CENTER, false, true, true));
        assertEquals(EMBED, resolve(KEYCODE_DPAD_LEFT, false, true, true));
        assertEquals(MENU, resolve(KEYCODE_DPAD_UP, false, true, true));
        assertEquals(ACTIVATE, resolve(KEYCODE_DPAD_CENTER, true, true, true));
        assertEquals(SYSTEM, resolve(KEYCODE_BACK, false, true, true));
    }
}
