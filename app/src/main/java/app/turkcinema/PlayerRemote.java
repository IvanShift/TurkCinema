package app.turkcinema;

import static android.view.KeyEvent.*;
import java.util.function.IntPredicate;

enum PlayerRemote {
    SYSTEM, MENU, EMBED, REWIND, FORWARD, PREVIOUS_ACTION, NEXT_ACTION, ACTIVATE,
    TOGGLE_PLAY, PLAY, PAUSE, STOP, NEXT_EPISODE, PREVIOUS_EPISODE,
    IGNORE, RETRY, PAUSE_OFFLINE, OTHER_STREAM, EXTERNAL, START;

    static int focus(int selected, boolean open, int count, IntPredicate visible) {
        if (open && selected >= 0 && selected < count && visible.test(selected)) return selected;
        for (int i = 0; i < count; i++) if (visible.test(i)) return i;
        return -1;
    }

    static PlayerRemote resolve(int key, boolean menu, boolean embed, boolean hasOptions) {
        menu &= hasOptions;
        if (RemoteKeys.isConfirm(key)) return menu ? ACTIVATE : embed ? EMBED : TOGGLE_PLAY;
        return switch (key) {
            case KEYCODE_DPAD_UP -> embed && !hasOptions ? EMBED : MENU;
            case KEYCODE_MENU -> MENU;
            case KEYCODE_DPAD_DOWN -> !menu && embed ? EMBED : MENU;
            case KEYCODE_DPAD_LEFT -> menu ? PREVIOUS_ACTION : embed ? EMBED : REWIND;
            case KEYCODE_DPAD_RIGHT -> menu ? NEXT_ACTION : embed ? EMBED : FORWARD;
            case KEYCODE_MEDIA_PLAY_PAUSE, KEYCODE_SPACE -> TOGGLE_PLAY;
            case KEYCODE_MEDIA_PLAY -> PLAY;
            case KEYCODE_MEDIA_PAUSE -> PAUSE;
            case KEYCODE_MEDIA_STOP -> STOP;
            case KEYCODE_MEDIA_REWIND, KEYCODE_MEDIA_SKIP_BACKWARD, KEYCODE_MEDIA_STEP_BACKWARD -> REWIND;
            case KEYCODE_MEDIA_FAST_FORWARD, KEYCODE_MEDIA_SKIP_FORWARD, KEYCODE_MEDIA_STEP_FORWARD -> FORWARD;
            case KEYCODE_MEDIA_NEXT -> NEXT_EPISODE;
            case KEYCODE_MEDIA_PREVIOUS -> PREVIOUS_EPISODE;
            default -> SYSTEM;
        };
    }
}
