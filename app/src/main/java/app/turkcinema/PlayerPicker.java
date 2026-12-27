package app.turkcinema;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.function.IntConsumer;

import static android.view.KeyEvent.*;
import static app.turkcinema.TvUi.*;

/** In-window choices keep D-pad focus on Android 9 TVs while the video surface is paused. */
final class PlayerPicker {
    enum Command { PASS, IGNORE, CHOOSE, CANCEL, UP, DOWN }
    final FrameLayout layer;
    private final PlayerActivity host;
    private final LinearLayout items;
    private final TextView heading;
    private final ScrollView scroll;
    private IntConsumer select;
    private int cursor;

    PlayerPicker(PlayerActivity host) {
        this.host = host;
        TvUi ui = host.ui;
        layer = new FrameLayout(host);
        layer.setBackgroundColor(0x95000000);
        layer.setOnClickListener(v -> close());
        layer.setVisibility(View.GONE);
        LinearLayout card = ui.column();
        card.setClickable(true);
        card.setBackground(ui.box(PANEL, 16, 0));
        int inset = ui.dp(16);
        card.setPadding(inset, inset, inset, inset);
        heading = ui.text("", 19, MINT, true);
        heading.setPadding(ui.dp(12), 0, ui.dp(12), inset);
        card.addView(heading, FILL, WRAP);
        scroll = new ScrollView(host);
        scroll.setFocusable(false);
        items = ui.column();
        scroll.addView(items, FILL, WRAP);
        card.addView(scroll, FILL, WRAP);
        int width = Math.min(ui.dp(510), host.getResources().getDisplayMetrics().widthPixels - 4 * inset);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, WRAP, Gravity.CENTER);
        params.topMargin = params.bottomMargin = inset * 2;
        layer.addView(card, params);
    }

    void show(String title, List<String> labels, int current, IntConsumer action) {
        close();
        if (labels.isEmpty()) return;
        heading.setText(title);
        select = action;
        for (int i = 0; i < labels.size(); i++) {
            int index = i;
            TextView button = host.ui.button((i == current ? "✓  " : "") + labels.get(i), () -> choose(index));
            button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            button.setMinHeight(host.ui.dp(46));
            button.setMaxLines(2);
            items.addView(button, FILL, WRAP);
        }
        layer.setVisibility(View.VISIBLE);
        cursor = clamp(current, labels.size());
        scroll.scrollTo(0, 0);
        if (!host.touchMode()) focus(cursor);
    }

    private void focus(int index) {
        cursor = clamp(index, items.getChildCount());
        items.getChildAt(cursor).requestFocus();
    }

    boolean visible() { return select != null; }

    void close() {
        select = null;
        layer.setVisibility(View.GONE);
        items.removeAllViews();
    }

    private void choose(int index) {
        IntConsumer action = select;
        close();
        if (action != null && !host.isFinishing() && !host.isDestroyed()) action.accept(index);
    }

    static int clamp(int index, int count) { return Math.max(0, Math.min(index, count - 1)); }

    static Command key(int key, boolean down, boolean repeat) {
        if (key == KEYCODE_VOLUME_UP || key == KEYCODE_VOLUME_DOWN || key == KEYCODE_VOLUME_MUTE
                || key == KEYCODE_POWER || key == KEYCODE_HOME) return Command.PASS;
        if (!down) return Command.IGNORE;
        if (key == KEYCODE_DPAD_DOWN) return Command.DOWN;
        if (key == KEYCODE_DPAD_UP) return Command.UP;
        if (!repeat && RemoteKeys.isConfirm(key)) return Command.CHOOSE;
        return key == KEYCODE_BACK || key == KEYCODE_ESCAPE ? Command.CANCEL : Command.IGNORE;
    }

    boolean handle(KeyEvent event) {
        switch (key(event.getKeyCode(), event.getAction() == ACTION_DOWN, event.getRepeatCount() > 0)) {
            case UP -> focus(cursor - 1);
            case DOWN -> focus(cursor + 1);
            case CHOOSE -> choose(cursor);
            case CANCEL -> close();
            case IGNORE -> { }
            case PASS -> { return false; }
        }
        return true;
    }
}
