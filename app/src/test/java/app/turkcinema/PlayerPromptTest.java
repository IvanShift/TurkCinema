package app.turkcinema;

import org.junit.Test;

import static android.view.KeyEvent.*;
import static app.turkcinema.PlayerPrompt.Keys.Result.*;
import static app.turkcinema.PlayerPrompt.Kind.*;
import static org.junit.Assert.*;

public class PlayerPromptTest {
    private final PlayerPrompt.Keys keys = new PlayerPrompt.Keys();

    @Test public void hiddenPromptsLeaveSettingsAndPlaybackUntouched() {
        assertEquals(PASS, keys.event(KEYCODE_DPAD_DOWN, true, false));
        assertEquals(PASS, keys.event(KEYCODE_DPAD_CENTER, true, false));
        assertEquals(PASS, keys.event(KEYCODE_BACK, true, false));
    }

    @Test public void selectFirstThenOkAndConsumeTheReleaseEvenIfAlreadyHidden() {
        keys.show(INTRO);
        assertEquals(PASS, keys.event(KEYCODE_DPAD_CENTER, true, false));
        assertEquals(PASS, keys.event(KEYCODE_DPAD_UP, true, false));
        assertEquals(PASS, keys.event(KEYCODE_DPAD_LEFT, true, false));
        assertEquals(PASS, keys.event(KEYCODE_DPAD_RIGHT, true, false));
        assertEquals(DRAW, keys.event(KEYCODE_DPAD_DOWN, true, false));
        assertEquals(PASS, keys.event(KEYCODE_MEDIA_PLAY_PAUSE, true, false));
        assertEquals(ACCEPT, keys.event(KEYCODE_DPAD_CENTER, true, false));
        keys.show(null);
        assertEquals(CONSUME, keys.event(KEYCODE_DPAD_CENTER, true, true));
        assertEquals(CONSUME, keys.event(KEYCODE_DPAD_CENTER, false, false));
        assertEquals(PASS, keys.event(KEYCODE_DPAD_DOWN, true, false));
    }

    @Test public void suppressSelectionWhenHiddenOrChanged() {
        keys.show(INTRO);
        keys.event(KEYCODE_DPAD_DOWN, true, false);
        keys.show(null);
        keys.show(INTRO);
        assertEquals(PASS, keys.event(KEYCODE_ENTER, true, false));
        keys.event(KEYCODE_DPAD_DOWN, true, false);
        assertEquals(CANCEL, keys.event(KEYCODE_BACK, true, false));
    }

    @Test public void theNextEpisodePromptStillDefaultsToCancel() {
        keys.show(NEXT);
        keys.event(KEYCODE_DPAD_DOWN, true, false);
        assertEquals(CANCEL, keys.event(KEYCODE_ENTER, true, false));
        keys.event(KEYCODE_DPAD_LEFT, true, false);
        assertEquals(ACCEPT, keys.event(KEYCODE_ENTER, true, false));
    }

    @Test public void autoCanBeCancelledDirectlyWithoutTakingOverPause() {
        keys.show(AUTO);
        assertEquals(PASS, keys.event(KEYCODE_DPAD_CENTER, true, false));
        assertEquals(CANCEL, keys.event(KEYCODE_DPAD_DOWN, true, false));
        assertEquals(CANCEL, keys.event(KEYCODE_BACK, true, false));
    }
}
