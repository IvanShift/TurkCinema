package app.turkcinema;

import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import static android.view.KeyEvent.*;
import static app.turkcinema.TvUi.*;

/** Displays one Media3 attempt. PlayerOutput owns the attempt timeout. */
@android.annotation.SuppressLint("ViewConstructor") // Programmatic view bound to a live player session.
final class PlayerStartup extends FrameLayout {
    private final TextView episode, quality, next, clock, lower, web, hint;
    private final LinearLayout actions;
    private final View progress, gap;
    private final Runnable tick = this::updateClock;
    private long duration, deadline, seconds;
    private boolean otherSource;
    private int heldKey = KEYCODE_UNKNOWN;

    PlayerStartup(PlayerActivity host, Runnable lowerAction, Runnable webAction) {
        super(host);
        TvUi ui = host.ui;
        setVisibility(GONE);
        setBackgroundColor(BG);
        setFocusableInTouchMode(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        LinearLayout card = ui.column();
        card.setBackground(ui.box(PANEL, 18, 0));
        card.setPadding(ui.dp(30), ui.dp(26), ui.dp(30), ui.dp(23));
        int width = Math.min(ui.dp(520), Math.round(getResources().getDisplayMetrics().widthPixels * 0.84f));
        addView(card, new LayoutParams(width, WRAP, Gravity.CENTER));

        LinearLayout header = ui.row();
        String media = host.getString(R.string.pref_media3);
        TextView title = ui.line(host.getString(R.string.player_starting, media), 24, TEXT, true);
        title.setAccessibilityHeading(true);
        card.setAccessibilityPaneTitle(title.getText());
        header.addView(title, ui.weight());
        quality = ui.line("", 17, MINT, true);
        quality.setPadding(ui.dp(12), ui.dp(5), ui.dp(12), ui.dp(5));
        quality.setBackground(ui.box(0xFF213B39, 8, 0));
        header.addView(quality);
        card.addView(header);
        episode = ui.text("", 17, MUTED, false);
        episode.setPadding(0, ui.dp(7), 0, ui.dp(20));
        episode.setMaxLines(2);
        episode.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(episode);

        LinearLayout countdown = ui.row();
        countdown.setScreenReaderFocusable(true);
        next = ui.line("", 17, TEXT, false);
        clock = ui.line("", 24, MINT, true);
        countdown.addView(next, ui.weight());
        countdown.addView(clock);
        card.addView(countdown);
        ui.gap(card, 9);
        FrameLayout bar = new FrameLayout(host);
        bar.setBackground(ui.box(0xFF364255, 3, 0));
        progress = new View(host);
        progress.setBackground(ui.box(MINT, 3, 0));
        progress.setPivotX(0);
        bar.addView(progress);
        card.addView(bar, FILL, ui.dp(6));

        actions = ui.row();
        actions.setPadding(0, ui.dp(24), 0, 0);
        lower = button(ui, lowerAction);
        web = button(ui, webAction);
        web.setText(host.getString(R.string.startup_switch, host.getString(R.string.pref_web)));
        actions.addView(lower, ui.weight());
        gap = new View(host);
        actions.addView(gap, ui.dp(12), 0);
        actions.addView(web, ui.weight());
        card.addView(actions);
        hint = ui.line(host.getString(R.string.startup_hint), 14, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, ui.dp(13), 0, 0);
        card.addView(hint);
    }

    private static TextView button(TvUi ui, Runnable action) {
        TextView button = ui.button("", action);
        ui.buttonColors(button, 0xFF303C50);
        button.setFocusableInTouchMode(true);
        button.setMinHeight(ui.dp(48));
        button.setTextSize(ui.font(16));
        return button;
    }

    void show(String episode, PlayerNative media, PlayerPlan plan, long timeoutMs) {
        removeCallbacks(tick);
        duration = Math.max(1, timeoutMs);
        deadline = SystemClock.uptimeMillis() + duration;
        seconds = -1;
        this.episode.setText(episode);
        setVisibility(VISIBLE);
        resetFocus();
        choices(media, plan);
        updateClock();
    }

    void otherSource(boolean available) { otherSource = available; }

    void choices(PlayerNative media, PlayerPlan plan) {
        String quality = media.qualityLabel();
        if (quality == null && PlayerQuality.fixed(plan.stream().label)) quality = plan.stream().label;
        String lowerLabel = media.lowerLabel();
        if (lowerLabel == null) lowerLabel = plan.lowerLabel();
        boolean canLower = !TextUtils.isEmpty(lowerLabel);
        boolean canWeb = plan.canOpenWeb();
        this.quality.setVisibility(TextUtils.isEmpty(quality) ? GONE : VISIBLE);
        this.quality.setText(quality);
        String label = canLower ? getContext().getString(R.string.startup_switch, lowerLabel) : null;
        if ((lower.hasFocus() && !TextUtils.equals(lower.getText(), label)) || (web.hasFocus() && !canWeb)) {
            resetFocus();
        }
        lower.setText(label);
        lower.setVisibility(canLower ? VISIBLE : GONE);
        gap.setVisibility(canLower && canWeb ? VISIBLE : GONE);
        web.setVisibility(canWeb ? VISIBLE : GONE);
        actions.setVisibility(canLower || canWeb ? VISIBLE : GONE);
        inputMode();
        String target = canLower ? lowerLabel : plan.webNext()
                ? getContext().getString(otherSource ? R.string.route_other : R.string.pref_web) : null;
        if (target == null) next.setText(R.string.startup_wait);
        else next.setText(getContext().getString(R.string.startup_next, target));
    }

    void inputMode() {
        boolean touch = ((PlayerActivity) getContext()).touchMode();
        hint.setVisibility(touch ? GONE : actions.getVisibility());
        // Activate on the first tap without making the user tap again to confirm.
        lower.setFocusableInTouchMode(!touch);
        web.setFocusableInTouchMode(!touch);
    }

    private void updateClock() {
        long left = Math.max(0, deadline - SystemClock.uptimeMillis());
        long remaining = (left + 999) / 1000;
        if (seconds != remaining) {
            seconds = remaining;
            clock.setText(getContext().getString(R.string.startup_seconds, seconds));
        }
        progress.setScaleX((float) left / duration);
        if (left > 0) postDelayed(tick, Math.min(100, left));
    }

    void hide() {
        removeCallbacks(tick);
        setVisibility(GONE);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    private void resetFocus() {
        // Repeated OK from the episode screen must never activate a newly displayed button.
        actions.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        requestFocus();
    }

    boolean handle(KeyEvent event) {
        int key = event.getKeyCode();
        boolean pressed = event.getAction() == ACTION_DOWN && event.getRepeatCount() == 0;
        // The click can hide this overlay before the remote sends its key-up event.
        if (!pressed && heldKey == key && key != KEYCODE_UNKNOWN) {
            if (event.getAction() == ACTION_UP) heldKey = KEYCODE_UNKNOWN;
            return true;
        }
        if (getVisibility() != VISIBLE) return false;
        boolean ok = PlayerRemote.resolve(key, true, false, true) == PlayerRemote.ACTIVATE;
        if (!ok && key != KEYCODE_DPAD_LEFT && key != KEYCODE_DPAD_RIGHT
                && key != KEYCODE_DPAD_UP && key != KEYCODE_DPAD_DOWN) return false;
        if (!pressed) return true;
        heldKey = key;
        if (actions.getVisibility() != VISIBLE) return true;
        if (ok) {
            View focused = actions.findFocus();
            if (focused == lower || focused == web) focused.performClick();
        } else {
            boolean right = key == KEYCODE_DPAD_RIGHT || (key == KEYCODE_DPAD_DOWN && actions.hasFocus());
            actions.setDescendantFocusability(FOCUS_BEFORE_DESCENDANTS);
            boolean preferWeb = lower.getVisibility() != VISIBLE || (right && web.getVisibility() == VISIBLE);
            (preferWeb ? web : lower).requestFocus();
        }
        return true;
    }
}
