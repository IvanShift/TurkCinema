package app.turkcinema;

import android.view.Gravity;
import android.view.KeyEvent;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import static app.turkcinema.TvUi.*;

/** Shared opt-in remote navigation and touch actions for time-limited playback prompts. */
class PlayerPrompt {
    enum Kind { INTRO, AUTO, NEXT }
    final LinearLayout panel;
    final TvActivity host;
    private final TextView title, now, cancel;
    private final Keys keys = new Keys();
    private String message, remote;

    PlayerPrompt(TvActivity host, int label, Runnable next, Runnable stop) {
        this.host = host;
        TvUi ui = host.ui;
        panel = ui.column();
        panel.setGravity(Gravity.CENTER);
        panel.setBackground(ui.box(0xF21B2230, 12, 0));
        panel.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(10));
        FrameLayout.LayoutParams bounds = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.END);
        bounds.rightMargin = ui.dp(34);
        bounds.topMargin = ui.dp(78);
        panel.setLayoutParams(bounds);
        title = ui.line("", 16, TEXT, true);
        // Explicit widths keep a wrap-content column from collapsing to its padding on API 28.
        panel.addView(title, WRAP, WRAP);
        ui.gap(panel, 8);
        LinearLayout buttons = ui.row();
        now = ui.button(host.getString(label), next);
        cancel = ui.button(host.getString(R.string.input_cancel), stop);
        now.setFocusable(false);
        cancel.setFocusable(false);
        now.setMinHeight(ui.dp(46));
        cancel.setMinHeight(ui.dp(46));
        buttons.addView(now);
        LinearLayout.LayoutParams boundsCancel = new LinearLayout.LayoutParams(WRAP, WRAP);
        boundsCancel.leftMargin = ui.dp(8);
        buttons.addView(cancel, boundsCancel);
        panel.addView(buttons, WRAP, WRAP);
        panel.setVisibility(GONE);
    }

    void hide() {
        keys.show(null);
        panel.setVisibility(GONE);
    }

    void present(Kind kind, String message, String remote) {
        keys.show(kind);
        this.message = message;
        this.remote = remote;
        panel.setVisibility(VISIBLE);
        now.setVisibility(kind == Kind.AUTO ? GONE : VISIBLE);
        drawChoices();
    }

    void drawChoices() {
        if (panel.getVisibility() != VISIBLE) return;
        title.setText(keys.choosing || host.touchMode() ? message : remote);
        mark(now, keys.choosing && keys.accept);
        mark(cancel, keys.choosing && !keys.accept);
    }

    private void mark(TextView button, boolean active) {
        button.setTextColor(active ? BG : TEXT);
        button.setBackground(host.ui.box(active ? MINT : 0xFF333D50, 8, 0));
    }

    boolean handle(KeyEvent event) {
        switch (keys.event(event.getKeyCode(), event.getAction() == KeyEvent.ACTION_DOWN, event.getRepeatCount() > 0)) {
            case PASS -> { return false; }
            case ACCEPT -> now.performClick();
            case CANCEL -> cancel.performClick();
            case DRAW -> drawChoices();
            case CONSUME -> { }
        }
        return true;
    }

    /** Keep normal play/pause and seek semantics until the viewer deliberately selects a prompt. */
    static final class Keys {
        enum Result { PASS, CONSUME, ACCEPT, CANCEL, DRAW }
        private Kind kind;
        private boolean choosing, accept;
        private int held = KeyEvent.KEYCODE_UNKNOWN;

        void show(Kind value) {
            if (kind != value) choosing = false;
            kind = value;
        }

        Result event(int code, boolean down, boolean repeat) {
            if (down && !repeat) held = KeyEvent.KEYCODE_UNKNOWN;
            if (code == held && held != KeyEvent.KEYCODE_UNKNOWN) {
                if (!down) held = KeyEvent.KEYCODE_UNKNOWN;
                return Result.CONSUME;
            }
            if (kind == null || !down || repeat) return Result.PASS;
            Result result = press(code);
            if (result != Result.PASS) held = code;
            return result;
        }

        private Result press(int code) {
            if (kind == Kind.AUTO) return code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_BACK
                    ? Result.CANCEL : Result.PASS;
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                choosing = !choosing;
                accept = kind == Kind.INTRO;
            } else if (!choosing) return Result.PASS;
            else if (code == KeyEvent.KEYCODE_DPAD_UP) choosing = false;
            else if (code == KeyEvent.KEYCODE_DPAD_LEFT) accept = true;
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) accept = false;
            else if (code == KeyEvent.KEYCODE_BACK) return Result.CANCEL;
            else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A)
                return accept ? Result.ACCEPT : Result.CANCEL;
            else return Result.PASS;
            return Result.DRAW;
        }
    }
}
