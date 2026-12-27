package app.turkcinema;

import org.junit.Test;
import static android.view.KeyEvent.*;
import static org.junit.Assert.*;
import static app.turkcinema.PlayerPicker.Command.*;

/** The key opening a sheet must not confirm its first choice on release. */
public class PlayerPickerTest {
    @Test public void handlesOnlyDeliberateConfirmations() {
        assertEquals(IGNORE, PlayerPicker.key(KEYCODE_DPAD_CENTER, false, false));
        assertEquals(IGNORE, PlayerPicker.key(KEYCODE_ENTER, true, true));
        assertEquals(CHOOSE, PlayerPicker.key(KEYCODE_DPAD_CENTER, true, false));
        assertEquals(CANCEL, PlayerPicker.key(KEYCODE_BACK, true, false));
        assertEquals(PASS, PlayerPicker.key(KEYCODE_VOLUME_UP, true, false));
    }

    @Test public void repeatNavigationCannotEscapeTheList() {
        assertEquals(UP, PlayerPicker.key(KEYCODE_DPAD_UP, true, true));
        assertEquals(DOWN, PlayerPicker.key(KEYCODE_DPAD_DOWN, true, true));
        assertEquals(0, PlayerPicker.clamp(-1, 3));
        assertEquals(2, PlayerPicker.clamp(3, 3));
        assertEquals(1, PlayerPicker.clamp(1, 3));
    }
}
