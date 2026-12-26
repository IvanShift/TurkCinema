package app.turkcinema;

import static android.view.KeyEvent.*;

enum PlayerRemote {
    SYSTEM, MENU, EMBED, REWIND, FORWARD, PREVIOUS_ACTION, NEXT_ACTION, ACTIVATE,
    TOGGLE_PLAY, PLAY, PAUSE, NEXT_EPISODE;

    static PlayerRemote resolve(int key, boolean menu, boolean embed, boolean hasOptions) {
        menu &= hasOptions;
        return switch (key) {
            case KEYCODE_DPAD_UP -> embed && !hasOptions ? EMBED : MENU;
            case KEYCODE_MENU -> MENU;
            case KEYCODE_DPAD_DOWN -> !menu && embed ? EMBED : MENU;
            case KEYCODE_DPAD_LEFT -> menu ? PREVIOUS_ACTION : embed ? EMBED : REWIND;
            case KEYCODE_DPAD_RIGHT -> menu ? NEXT_ACTION : embed ? EMBED : FORWARD;
            case KEYCODE_DPAD_CENTER, KEYCODE_ENTER, KEYCODE_NUMPAD_ENTER, KEYCODE_BUTTON_A ->
                    menu ? ACTIVATE : embed ? EMBED : TOGGLE_PLAY;
            case KEYCODE_MEDIA_PLAY_PAUSE, KEYCODE_SPACE -> TOGGLE_PLAY;
            case KEYCODE_MEDIA_PLAY -> PLAY;
            case KEYCODE_MEDIA_PAUSE -> PAUSE;
            case KEYCODE_MEDIA_REWIND -> REWIND;
            case KEYCODE_MEDIA_FAST_FORWARD -> FORWARD;
            case KEYCODE_MEDIA_NEXT -> NEXT_EPISODE;
            default -> SYSTEM;
        };
    }
}
