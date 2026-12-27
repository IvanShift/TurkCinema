package app.turkcinema;

import android.view.KeyEvent;
import android.view.ViewConfiguration;

/** Resolve OK on release so holding the button cannot also confirm the first dialog action. */
final class CardPress {
    enum Action { NONE, OPEN, MENU }

    private long pressedAt = -1;
    private String target;
    private boolean held;

    static boolean accepts(int key) {
        return key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_BUTTON_A
                || key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    Action handle(KeyEvent event, String item) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            down(event.getDownTime(), item, event.isLongPress());
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            return up(event.getDownTime(), item, event.isCanceled(),
                    event.getEventTime(), ViewConfiguration.getLongPressTimeout());
        }
        return Action.NONE;
    }

    void down(long start, String item, boolean longPress) {
        if (start != pressedAt) {
            pressedAt = start;
            target = item;
            held = false;
        }
        held |= longPress;
    }

    Action up(long start, String item, boolean cancelled, long end, int timeout) {
        boolean matches = start == pressedAt && item.equals(target);
        pressedAt = -1;
        if (!matches || cancelled) return Action.NONE;
        return held || end - start >= timeout ? Action.MENU : Action.OPEN;
    }
}
