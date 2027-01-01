package app.turkcinema;

import org.junit.Test;
import static android.view.KeyEvent.*;
import static app.turkcinema.PlayerInput.Mode.*;
import static app.turkcinema.PlayerRemote.*;
import static org.junit.Assert.assertEquals;

/** The key-down and key-up of a single press can straddle a player transition. */
public final class PlayerInputTest {
    private final PlayerInput input = new PlayerInput();

    private PlayerRemote down(PlayerInput.Mode phase, int code) {
        return input.route(phase, code, ACTION_DOWN, 0, false, true);
    }

    @Test public void heldOkCannotPauseTheFirstFrameOrLeakIntoAnEmbed() {
        assertEquals(START, down(NATIVE, KEYCODE_DPAD_CENTER));
        input.started(true);
        assertEquals(IGNORE, input.route(VIDEO, KEYCODE_DPAD_CENTER, ACTION_DOWN, 1, false, true));
        assertEquals(IGNORE, input.route(EMBEDDED, KEYCODE_DPAD_CENTER, ACTION_UP, 0, false, true));
        assertEquals(TOGGLE_PLAY, down(VIDEO, KEYCODE_DPAD_CENTER));
    }

    @Test public void iframeGetsBothHalvesOfAnUnhandledKeyAndTheFirstPlayIsSpecial() {
        assertEquals(START, down(EMBEDDED, KEYCODE_DPAD_CENTER));
        input.started(false);
        assertEquals(EMBED, input.route(EMBEDDED, KEYCODE_DPAD_CENTER, ACTION_UP, 0, false, true));
        assertEquals(EMBED, down(NESTED, KEYCODE_DPAD_CENTER));
        assertEquals(EMBED, down(NESTED, KEYCODE_MEDIA_PAUSE));
        assertEquals(ACTIVATE, input.route(NESTED, KEYCODE_DPAD_CENTER, ACTION_DOWN, 0, true, true));
    }

    @Test public void offlinePlayRetriesOnlyOnceAndKeepsSystemKeysAvailable() {
        assertEquals(RETRY, down(OFFLINE, KEYCODE_DPAD_CENTER));
        assertEquals(IGNORE, input.route(OFFLINE, KEYCODE_DPAD_CENTER, ACTION_DOWN, 2, false, true));
        assertEquals(PAUSE_OFFLINE, down(OFFLINE, KEYCODE_MEDIA_PAUSE));
        assertEquals(SYSTEM, down(OFFLINE, KEYCODE_BACK));
        assertEquals(IGNORE, down(OFFLINE, KEYCODE_DPAD_RIGHT));
    }

    @Test public void failedStateUsesItsOwnShortcutsWithoutSeekingOrAutoRepeating() {
        assertEquals(RETRY, down(FAILED, KEYCODE_ENTER));
        assertEquals(EXTERNAL, down(FAILED, KEYCODE_DPAD_UP));
        assertEquals(OTHER_STREAM, down(FAILED, KEYCODE_DPAD_LEFT));
        assertEquals(NEXT_EPISODE, down(FAILED, KEYCODE_DPAD_RIGHT));
        assertEquals(IGNORE, input.route(FAILED, KEYCODE_DPAD_RIGHT, ACTION_DOWN, 5, false, true));
        assertEquals(FORWARD, input.route(VIDEO, KEYCODE_DPAD_RIGHT, ACTION_DOWN, 5, false, true));
    }

    @Test public void stopWorksOnceInEveryStateAndPreviousNeedsAPlayerOrAFailure() {
        for (PlayerInput.Mode mode : PlayerInput.Mode.values()) {
            assertEquals(STOP, down(mode, KEYCODE_MEDIA_STOP));
            assertEquals(IGNORE, input.route(mode, KEYCODE_MEDIA_STOP, ACTION_DOWN, 1, false, true));
            assertEquals(IGNORE, input.route(mode, KEYCODE_MEDIA_STOP, ACTION_UP, 0, false, true));
        }
        for (PlayerInput.Mode mode : new PlayerInput.Mode[]{VIDEO, EMBEDDED, NESTED, FAILED})
            assertEquals(PREVIOUS_EPISODE, down(mode, KEYCODE_MEDIA_PREVIOUS));
        assertEquals(IGNORE, down(LOADING, KEYCODE_MEDIA_PREVIOUS));
        assertEquals(IGNORE, down(OFFLINE, KEYCODE_MEDIA_PREVIOUS));
    }

    @Test public void remotesWithSkipAndStepKeysSeekLikeTheArrows() {
        for (int key : new int[]{KEYCODE_MEDIA_SKIP_BACKWARD, KEYCODE_MEDIA_STEP_BACKWARD})
            assertEquals(REWIND, down(VIDEO, key));
        for (int key : new int[]{KEYCODE_MEDIA_SKIP_FORWARD, KEYCODE_MEDIA_STEP_FORWARD})
            assertEquals(FORWARD, down(VIDEO, key));
    }

    @Test public void pausedDecoderCanBeStartedButLoadingCannotSeek() {
        assertEquals(PAUSE, down(NATIVE, KEYCODE_MEDIA_PAUSE));
        assertEquals(START, down(NATIVE, KEYCODE_MEDIA_PLAY));
        assertEquals(IGNORE, down(LOADING, KEYCODE_DPAD_LEFT));
        assertEquals(IGNORE, down(NATIVE, KEYCODE_DPAD_RIGHT));
        assertEquals(SYSTEM, down(LOADING, KEYCODE_VOLUME_UP));
    }
}
