package app.turkcinema;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

import static app.turkcinema.TvUi.*;

/** Shared playback controls for Media3 and compatible HTML5 videos. */
@android.annotation.SuppressLint("ViewConstructor") // Programmatic view bound to a live player session.
final class PlayerControls extends LinearLayout {
    enum Action { QUALITY, SIZE, STREAM, NEXT, EXTERNAL, SPEED, AUDIO, CAPTIONS, SLEEP, INTRO }

    private static final Action[] ACTIONS = Action.values();
    private final PlayerActivity host;
    private final TvUi ui;
    private final TextView title, subtitle, hint, elapsed, total, play;
    private final LinearLayout timeline, options, transport, bar;
    private final TextView rewind, forward;
    private final HorizontalScrollView rail;
    private final DateFormat clock;
    private final int step;
    private final View progress;
    private final SeekBar slider;
    private final PlayerScrub scrub = new PlayerScrub();
    private final Map<Action, TextView> buttons = new LinkedHashMap<>();
    private final Runnable hide = this::dismiss;
    private boolean menu, playing, touch;
    private long duration;
    private int selection;

    PlayerControls(PlayerActivity context) {
        super(context);
        host = context;
        ui = context.ui;
        step = context.seekStep();
        clock = DateFormat.getTimeInstance(DateFormat.SHORT, getResources().getConfiguration().getLocales().get(0));
        setOrientation(VERTICAL);
        setPadding(ui.dp(46), ui.dp(48), ui.dp(46), ui.dp(27));
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x000d1017, 0xc90d1017, 0xfa0d1017}));
        subtitle = ui.line("", 15, MINT, true);
        addView(subtitle);
        title = ui.line("", 24, TEXT, true);
        addView(title);

        timeline = ui.row();
        elapsed = ui.line("", 15, TEXT, false);
        total = ui.line("", 15, TEXT, false);
        timeline.addView(elapsed);
        bar = new LinearLayout(context);
        bar.setBackgroundColor(0x62ffffff);
        LayoutParams barParams = new LayoutParams(0, ui.dp(4), 1);
        barParams.setMargins(ui.dp(14), 0, ui.dp(14), 0);
        timeline.addView(bar, barParams);
        progress = new View(context);
        progress.setBackgroundColor(MINT);
        bar.setWeightSum(1f);
        bar.addView(progress, new LayoutParams(0, FILL, 0));
        slider = createSlider();
        timeline.addView(slider, new LayoutParams(0, FILL, 1));
        timeline.addView(total);
        addView(timeline, new LayoutParams(FILL, ui.dp(42)));

        transport = ui.row();
        rewind = jumpButton(-1, R.string.touch_rewind);
        forward = jumpButton(1, R.string.touch_forward);
        play = actionLabel();
        play.setOnClickListener(ignored -> host.togglePlayback());
        play.setFocusable(false);
        transport.addView(rewind, WRAP, FILL);
        transport.addView(play, WRAP, FILL);
        transport.addView(forward, WRAP, FILL);
        addView(transport, new LayoutParams(FILL, ui.dp(36)));
        options = ui.row();
        for (Action action : ACTIONS) {
            TextView button = actionLabel();
            button.setVisibility(GONE);
            buttons.put(action, button);
            LayoutParams params = new LayoutParams(WRAP, ui.dp(36));
            params.leftMargin = ui.dp(8);
            options.addView(button, params);
        }
        rail = new HorizontalScrollView(context);
        rail.setHorizontalScrollBarEnabled(false);
        rail.setFocusable(false);
        rail.addView(options, WRAP, WRAP);
        addView(rail, FILL, WRAP);
        hint = ui.line("", 14, MUTED, false);
        hint.setPadding(0, ui.dp(10), 0, 0);
        addView(hint);
        setVisibility(GONE);
        inputMode();
    }

    private TextView jumpButton(int direction, int label) {
        TextView button = ui.button(getContext().getString(label, step), () -> host.jump(direction, 0));
        button.setFocusable(false);
        button.setMinWidth(ui.dp(88));
        return button;
    }

    private SeekBar createSlider() {
        SeekBar seek = new SeekBar(host);
        seek.setFocusable(false);
        seek.setMax(PlayerScrub.MAX);
        seek.setThumbTintList(ColorStateList.valueOf(MINT));
        seek.setProgressTintList(ColorStateList.valueOf(MINT));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0x80ffffff));
        seek.setContentDescription(host.getString(R.string.touch_seek));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar view) {
                removeCallbacks(hide);
                scrub.begin(duration);
            }

            @Override public void onProgressChanged(SeekBar view, int value, boolean fromUser) {
                if (!fromUser || !touch || !isShown() || !view.isEnabled()) return;
                if (scrub.active()) elapsed.setText(PlayerRules.time(scrub.preview(value)));
                else {
                    // Accessibility adjustments can arrive without a dragging gesture.
                    scrub.begin(duration);
                    host.seek(scrub.finish(value));
                }
            }

            @Override public void onStopTrackingTouch(SeekBar view) {
                if (scrub.active()) host.seek(scrub.finish(view.getProgress()));
            }
        });
        return seek;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        // AbsSeekBar also reports onStopTrackingTouch for ACTION_CANCEL.
        if (event.getActionMasked() == MotionEvent.ACTION_CANCEL && scrub.active()) {
            scrub.cancel();
            if (isShown()) reveal();
        }
        return super.dispatchTouchEvent(event);
    }

    void inputMode() {
        scrub.cancel();
        touch = host.touchMode();
        menu = false;
        bar.setVisibility(touch ? GONE : VISIBLE);
        slider.setVisibility(touch ? VISIBLE : GONE);
        timeline.getLayoutParams().height = ui.dp(touch ? 52 : 42);
        transport.getLayoutParams().height = ui.dp(touch ? 52 : 36);
        transport.setGravity((touch ? Gravity.CENTER_HORIZONTAL : Gravity.START) | Gravity.CENTER_VERTICAL);
        rewind.setVisibility(touch ? VISIBLE : GONE);
        forward.setVisibility(touch ? VISIBLE : GONE);
        LayoutParams params = (LayoutParams) play.getLayoutParams();
        params.leftMargin = params.rightMargin = ui.dp(touch ? 14 : 0);
        play.setGravity(touch ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
        play.setMinWidth(ui.dp(touch ? 124 : 0));
        play.setClickable(touch);
        // Consume taps in the control strip, including the spaces between buttons.
        setClickable(touch);
        render();
    }

    void chooseOption() {
        ArrayList<Action> actions = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        for (Action action : ACTIONS) {
            TextView button = buttons.get(action);
            if (button.getVisibility() != VISIBLE) continue;
            actions.add(action);
            labels.add(button.getText().toString());
        }
        if (!actions.isEmpty()) host.chooseOption(labels, actions);
    }

    private TextView actionLabel() {
        TextView text = ui.line("", 15, TEXT, true);
        text.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        text.setGravity(Gravity.CENTER_VERTICAL);
        return text;
    }

    void episode(String name, String detail) {
        scrub.cancel();
        title.setText(name);
        subtitle(detail);
        selection = 0;
        menu = false;
        setVisibility(GONE);
    }

    void subtitle(String detail) { subtitle.setText(detail); }

    void option(Action type, String text) {
        TextView button = buttons.get(type);
        button.setVisibility(text == null ? GONE : VISIBLE);
        button.setText(text);
    }

    void ready(boolean hasTimeline) {
        timeline.setVisibility(hasTimeline ? VISIBLE : GONE);
        selection = PlayerRemote.focus(selection, menu, ACTIONS.length,
                i -> buttons.get(ACTIONS[i]).getVisibility() == VISIBLE);
        if (selection < 0) menu = false;
        render();
    }

    void update(PlayerTimeline state) {
        if (!state.confirmed()) return;
        long position = state.position();
        duration = state.duration();
        playing = state.playing();
        boolean completed = state.completed();
        int label = completed ? R.string.player_replay : playing ? R.string.player_pause : R.string.player_play;
        String text = getContext().getString(label);
        play.setText(touch ? text : getContext().getString(R.string.player_play_action, text));
        if (completed || duration <= 0) scrub.cancel();
        if (touch) {
            slider.setEnabled(duration > 0 && !completed);
            rewind.setEnabled(!completed);
            forward.setEnabled(!completed);
            rewind.setAlpha(completed ? 0.45f : 1);
            forward.setAlpha(completed ? 0.45f : 1);
            if (scrub.active()) return;
            slider.setProgress(PlayerScrub.tick(position, duration));
        }
        elapsed.setText(PlayerRules.time(position));
        String length = duration > 0 ? PlayerRules.time(duration) : "–:–";
        long left = PlaybackTiming.remaining(position, duration, host.playbackSpeed());
        if (playing && left > 0) {
            String end = clock.format(new Date(System.currentTimeMillis() + left));
            length += "  ·  " + host.getString(R.string.playback_eta, end);
        }
        total.setText(length);
        if (touch) return;
        LayoutParams p = (LayoutParams) progress.getLayoutParams();
        p.weight = duration > 0 ? Math.min(1f, (float) position / duration) : 0;
        progress.setLayoutParams(p);
    }

    boolean inMenu() { return menu; }
    boolean scrubbing() { return scrub.active(); }

    Action selected() {
        if (selection < 0) return null;
        Action action = ACTIONS[selection];
        return buttons.get(action).getVisibility() == VISIBLE ? action : null;
    }

    void toggleMenu() {
        menu = !menu && selected() != null;
        render();
        reveal();
    }

    void move(int by) {
        for (int i = 0; i < buttons.size(); i++) {
            selection = Math.floorMod(selection + by, buttons.size());
            if (selected() != null) break;
        }
        render();
    }

    private void render() {
        boolean hasTimeline = timeline.getVisibility() == VISIBLE;
        transport.setVisibility(!menu && hasTimeline ? VISIBLE : GONE);
        rail.setVisibility(menu ? VISIBLE : GONE);
        if (menu) rail.post(() -> {
            TextView selected = buttons.get(selected());
            if (selected != null) rail.scrollTo((selected.getLeft() + selected.getRight() - rail.getWidth()) / 2, 0);
        });
        hint.setVisibility(touch && !menu ? GONE : VISIBLE);
        highlight(play, !menu);
        for (Map.Entry<Action, TextView> entry : buttons.entrySet()) {
            highlight(entry.getValue(), menu && entry.getKey() == selected());
        }
        if (menu) hint.setText(R.string.player_menu_hint);
        else if (hasTimeline) hint.setText(host.getString(R.string.player_hint, step));
        else if (selected() == null) hint.setText(R.string.player_embed);
        else hint.setText(getContext().getString(R.string.player_embed_options,
                    getContext().getString(R.string.player_embed)));
    }

    private void highlight(TextView button, boolean focused) {
        button.setBackground(ui.box(focused ? MINT : 0x32ffffff, 9, 0));
        button.setTextColor(focused ? BG : TEXT);
    }

    void reveal() {
        removeCallbacks(hide);
        if (touch && !menu && timeline.getVisibility() == GONE) {
            dismiss();
            return;
        }
        setVisibility(VISIBLE);
        host.updateTouch();
        if (!menu && !scrub.active() && (playing || timeline.getVisibility() == GONE)) postDelayed(hide, PlayerScreen.BAR_TIMEOUT_MS);
    }

    void dismiss() {
        removeCallbacks(hide);
        scrub.cancel();
        if (menu) {
            // A hidden menu would still swallow the first Back and the arrow keys.
            menu = false;
            render();
        }
        setVisibility(GONE);
        host.updateTouch();
    }
}
