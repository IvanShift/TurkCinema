package app.turkcinema;

import static android.view.KeyEvent.*;

/** TV navigation keys shared by the catalogue and the player. Media shortcuts are separate. */
final class RemoteKeys {
    private RemoteKeys() {}

    static boolean isConfirm(int key) {
        return key == KEYCODE_DPAD_CENTER || key == KEYCODE_BUTTON_A
                || key == KEYCODE_ENTER || key == KEYCODE_NUMPAD_ENTER;
    }

    static boolean isNavigation(int key) {
        return isConfirm(key) || key == KEYCODE_DPAD_UP || key == KEYCODE_DPAD_DOWN
                || key == KEYCODE_DPAD_LEFT || key == KEYCODE_DPAD_RIGHT;
    }
}
