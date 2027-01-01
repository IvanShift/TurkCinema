package app.turkcinema;

import static android.view.KeyEvent.ACTION_DOWN;
import static android.view.KeyEvent.ACTION_UP;
import static app.turkcinema.PlayerRemote.*;

/** Route the entire key press to the active surface, including transitions during a long press. */
final class PlayerInput {
    enum Mode { LOADING, NATIVE, EMBEDDED, NESTED, VIDEO, OFFLINE, FAILED }

    private boolean consumedOk;

    void started(boolean consumed) { consumedOk = consumed; }

    PlayerRemote route(Mode mode, int code, int action, int repeat, boolean menu, boolean options) {
        boolean web = mode == Mode.EMBEDDED || mode == Mode.NESTED;
        PlayerRemote key = resolve(code, mode != Mode.OFFLINE && menu, web, mode != Mode.FAILED && options);
        if (key == SYSTEM) return SYSTEM;
        boolean down = action == ACTION_DOWN;
        if (key == STOP) return down && repeat == 0 ? STOP : IGNORE;
        if (mode == Mode.OFFLINE) {
            if (!down || repeat > 0) return IGNORE;
            return switch (key) {
                case PAUSE -> PAUSE_OFFLINE;
                case TOGGLE_PLAY, PLAY -> RETRY;
                default -> IGNORE;
            };
        }
        boolean ok = resolve(code, false, false, false) == TOGGLE_PLAY;
        if (ok && action == ACTION_UP && consumedOk) {
            consumedOk = false;
            return IGNORE;
        }
        if (mode == Mode.NESTED && !menu && (ok || key == PLAY || key == PAUSE))
            return ok && down && repeat > 0 ? IGNORE : EMBED;
        if (mode == Mode.NATIVE && key == PAUSE) return down ? PAUSE : IGNORE;
        // Holding OK before the first confirmed frame means start, never restart or pause.
        if (mode != Mode.VIDEO && mode != Mode.FAILED && !menu && (ok || key == PLAY) && down)
            return repeat == 0 ? START : IGNORE;
        if (key == EMBED) return EMBED;
        if (!down || repeat > 0 && (mode == Mode.FAILED || key != REWIND && key != FORWARD)) return IGNORE;
        if (mode == Mode.FAILED) return switch (key) {
            case MENU -> EXTERNAL;
            case REWIND -> OTHER_STREAM;
            case FORWARD, NEXT_EPISODE -> NEXT_EPISODE;
            case PREVIOUS_EPISODE -> PREVIOUS_EPISODE;
            case TOGGLE_PLAY, PLAY -> RETRY;
            default -> IGNORE;
        };
        return mode == Mode.VIDEO || web ? key : IGNORE;
    }
}
