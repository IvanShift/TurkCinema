package app.turkcinema;

import android.graphics.Color;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import app.turkcinema.Models.Episode;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Owns the layer order, input-mode hints and transient touch controls over the video. */
final class PlayerScreen {
    static final long BAR_TIMEOUT_MS = 3_800;
    private final PlayerActivity host;
    private final TvUi ui;
    private final Handler main;
    private final View videoTap;
    private final LinearLayout touchBar;
    private final TextView touchOptions, touchRetry;
    private final Runnable showWebBar, hideWebBar;
    final FrameLayout root, surface;
    final TextView status;
    final PlayerControls controls;
    final PlayerOptions options;
    final PlayerIntro intro;
    final PlayerStartup startup;
    final PlayerUpNext upNext;

    PlayerScreen(PlayerActivity host, Handler main, PlayerPreferences preferences, PlaybackTiming sleep) {
        this.host = host;
        this.main = main;
        ui = host.ui;
        root = new FrameLayout(host);
        root.setBackgroundColor(Color.BLACK);
        surface = new FrameLayout(host);
        root.addView(surface);
        videoTap = new View(host);
        videoTap.setOnClickListener(ignored -> host.tapVideo());
        videoTap.setFocusable(false);
        root.addView(videoTap);
        status = ui.text("", 20, TvUi.TEXT, false);
        status.setGravity(Gravity.CENTER);
        status.setText(R.string.player_loading);
        status.setMaxWidth((int) (host.getResources().getDisplayMetrics().widthPixels * 0.8));
        root.addView(status, new FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER));
        controls = new PlayerControls(host);
        options = new PlayerOptions(host, controls, preferences, sleep, host::refreshOptions);
        intro = new PlayerIntro(host, options, host::refreshOptions);
        root.addView(controls, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM));
        startup = new PlayerStartup(host, host::manualLower, host::manualWeb);
        root.addView(startup);
        touchBar = ui.row();
        touchBar.setPadding(ui.dp(24), ui.dp(16), ui.dp(24), 0);
        touchBar.addView(touchButton(R.string.touch_player_back, host::finish));
        // A wrap-content spacer can consume the full height of the player.
        touchBar.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
        touchRetry = touchButton(R.string.retry, host::retry);
        touchBar.addView(touchRetry);
        ui.gap(touchBar, 12);
        touchOptions = touchButton(R.string.touch_player_options, controls::chooseOption);
        touchBar.addView(touchOptions);
        upNext = new PlayerUpNext(host, host::advanceNow, host::cancelNext);
        root.addView(upNext.panel);
        root.addView(intro.prompt.panel);
        root.addView(touchBar, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP));
        root.addView(options.picker.layer);
        showWebBar = () -> touchBar.setVisibility(View.VISIBLE);
        hideWebBar = () -> touchBar.setVisibility(View.GONE);
    }

    private TextView touchButton(int label, Runnable action) {
        TextView button = ui.button(host.getString(label), action);
        button.setMinHeight(ui.dp(48));
        button.setFocusable(false);
        return button;
    }

    void showPlayPrompt() {
        status.setText(host.touchMode() ? host.getString(R.string.touch_play_prompt)
                : host.getString(R.string.player_play_action, host.getString(R.string.player_play)));
    }

    void failure(int failureMessage, PlayerPlan plan, boolean hasNext) {
        status.setVisibility(View.VISIBLE);
        if (host.touchMode()) {
            status.setText(failureMessage);
            return;
        }
        List<String> hints = new ArrayList<>();
        hints.add(host.getString(R.string.player_retry));
        if (plan.playerCount() > 1) hints.add(host.getString(R.string.player_retry_stream));
        if (hasNext) hints.add(host.getString(R.string.player_retry_next));
        if (plan.externalUrl() != null) hints.add(host.getString(R.string.player_external_hint));
        status.setText(host.getString(R.string.player_error, host.getString(failureMessage), String.join("\n", hints)));
    }

    void offline(String title, Episode episode, long position) {
        String message = host.getString(R.string.player_offline, title,
                host.getString(R.string.player_season, episode.season, episode.number), PlayerRules.time(position));
        status.setText(host.touchMode() ? message : host.getString(R.string.player_error, message, host.getString(R.string.player_retry)));
        status.setVisibility(View.VISIBLE);
    }

    static boolean webGestures(boolean webReady, boolean timeline, boolean poster, boolean adPlaying) {
        // The app handles the first poster tap. Cross-origin players own the gestures that follow.
        return webReady && (adPlaying || !timeline && !poster);
    }

    void touch(boolean timeline, boolean web, boolean webReady, boolean failed, boolean waiting) {
        boolean touch = host.touchMode();
        // Updating the UI on release, errors and mode switches invalidates both pending callbacks.
        main.removeCallbacks(showWebBar);
        main.removeCallbacks(hideWebBar);
        if (touch && web) {
            // Let WebView receive this down event before revealing buttons underneath the finger.
            if (touchBar.getVisibility() != View.VISIBLE) main.post(showWebBar);
            main.postDelayed(hideWebBar, BAR_TIMEOUT_MS);
        } else {
            boolean show = touch && (!timeline || controls.getVisibility() == View.VISIBLE);
            touchBar.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        touchRetry.setVisibility(failed || waiting ? View.VISIBLE : View.GONE);
        boolean hasOptions = (timeline || webReady || failed) && controls.selected() != null;
        touchOptions.setVisibility(hasOptions ? View.VISIBLE : View.GONE);
        // Keep the tap surface measured. Auto can switch modes during the first down event.
        videoTap.setVisibility(touch && !web ? View.VISIBLE : View.INVISIBLE);
        videoTap.setContentDescription(host.getString(timeline ? R.string.controls : R.string.touch_play_prompt));
    }
}
