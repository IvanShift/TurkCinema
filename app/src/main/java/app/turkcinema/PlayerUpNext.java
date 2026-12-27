package app.turkcinema;

import android.view.Gravity;
import android.view.KeyEvent;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import static app.turkcinema.TvUi.*;

/** Advisory countdown. Only a click or confirmed player completion can advance an episode. */
final class PlayerUpNext {
    final LinearLayout panel;
    private final TvActivity host;
    private final TextView title, now, cancel;
    private boolean choosing, immediate;
    private int seconds;
    private int held = KeyEvent.KEYCODE_UNKNOWN;

    PlayerUpNext(TvActivity host, Runnable next, Runnable stop) {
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
        panel.addView(title);
        ui.gap(panel, 8);
        LinearLayout buttons = ui.row();
        now = ui.button(host.getString(R.string.playback_now), next);
        cancel = ui.button(host.getString(R.string.input_cancel), stop);
        now.setFocusable(false);
        cancel.setFocusable(false);
        buttons.addView(now);
        ui.gap(buttons, 8);
        buttons.addView(cancel);
        panel.addView(buttons);
        panel.setVisibility(GONE);
    }

    void show(int value) {
        if (value <= 0) {
            choosing = false;
            panel.setVisibility(GONE);
            return;
        }
        if (seconds == value && panel.getVisibility() == VISIBLE) return;
        seconds = value;
        panel.setVisibility(VISIBLE);
        drawChoices();
    }

    private void drawChoices() {
        title.setText(host.getString(choosing || host.touchMode()
                ? R.string.playback_up_next : R.string.playback_up_next_remote, seconds));
        mark(now, choosing && immediate);
        mark(cancel, choosing && !immediate);
    }

    private void mark(TextView button, boolean active) {
        button.setTextColor(active ? BG : TEXT);
        button.setBackground(host.ui.box(active ? MINT : 0xFF333D50, 8, 0));
    }

    boolean handle(KeyEvent event) {
        int key = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) held = KeyEvent.KEYCODE_UNKNOWN;
        if (key == held && held != KeyEvent.KEYCODE_UNKNOWN) {
            if (event.getAction() == KeyEvent.ACTION_UP) held = KeyEvent.KEYCODE_UNKNOWN;
            return true;
        }
        if (panel.getVisibility() != VISIBLE || event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() > 0)
            return false;
        if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
            choosing = !choosing;
            immediate = false;
        } else if (!choosing) return false;
        else if (key == KeyEvent.KEYCODE_DPAD_UP) choosing = false;
        else if (key == KeyEvent.KEYCODE_DPAD_LEFT) immediate = true;
        else if (key == KeyEvent.KEYCODE_DPAD_RIGHT) immediate = false;
        else if (PlayerRemote.resolve(key, true, false, true) == PlayerRemote.ACTIVATE
                || key == KeyEvent.KEYCODE_BACK) {
            held = key;
            (key != KeyEvent.KEYCODE_BACK && immediate ? now : cancel).performClick();
            return true;
        } else return false;
        held = key;
        drawChoices();
        return true;
    }
}
