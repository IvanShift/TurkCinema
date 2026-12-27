package app.turkcinema;

import org.junit.Test;

import static android.view.KeyEvent.*;
import static org.junit.Assert.*;

public class RemoteKeysTest {
    @Test public void everyConfirmationKeyRestoresRemoteNavigation() {
        for (int key : new int[]{KEYCODE_DPAD_CENTER, KEYCODE_ENTER, KEYCODE_NUMPAD_ENTER, KEYCODE_BUTTON_A}) {
            assertTrue(RemoteKeys.isConfirm(key));
            assertTrue(RemoteKeys.isNavigation(key));
            assertEquals(PlayerRemote.ACTIVATE, PlayerRemote.resolve(key, true, false, true));
            assertEquals(PlayerRemote.TOGGLE_PLAY, PlayerRemote.resolve(key, false, false, true));
            assertEquals(PlayerRemote.EMBED, PlayerRemote.resolve(key, false, true, true));
        }
    }

    @Test public void directionalKeysNavigateWithoutConfirming() {
        for (int key : new int[]{KEYCODE_DPAD_UP, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_RIGHT}) {
            assertFalse(RemoteKeys.isConfirm(key));
            assertTrue(RemoteKeys.isNavigation(key));
        }
    }

    @Test public void mediaShortcutsAndBackKeepTheirOwnActions() {
        for (int key : new int[]{KEYCODE_MEDIA_PLAY_PAUSE, KEYCODE_SPACE, KEYCODE_BACK, KEYCODE_MENU}) {
            assertFalse(RemoteKeys.isConfirm(key));
            assertFalse(RemoteKeys.isNavigation(key));
        }
        assertEquals(PlayerRemote.SYSTEM, PlayerRemote.resolve(KEYCODE_BACK, true, false, true));
        assertEquals(PlayerRemote.TOGGLE_PLAY, PlayerRemote.resolve(KEYCODE_SPACE, true, false, true));
    }
}
