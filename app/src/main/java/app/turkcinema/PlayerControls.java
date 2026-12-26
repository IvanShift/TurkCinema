package app.turkcinema;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;

import static app.turkcinema.TvUi.*;

/** A single TV focus model shared by ExoPlayer and compatible HTML5 videos. */
final class PlayerControls extends LinearLayout {
    enum Action { QUALITY, SIZE, STREAM, NEXT, EXTERNAL }

    private static final Action[] ACTIONS = Action.values();
    private final TvUi ui;
    private final TextView title, subtitle, hint, elapsed, total, play;
    private final LinearLayout timeline, options;
    private final View progress;
    private final Map<Action, TextView> buttons = new LinkedHashMap<>();
    private final Runnable hide = () -> setVisibility(GONE);
    private boolean menu, playing;
    private int selection;

    PlayerControls(TvActivity context) {
        super(context);
        ui = context.ui;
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
        LinearLayout bar = new LinearLayout(context);
        bar.setBackgroundColor(0x62ffffff);
        LayoutParams barParams = new LayoutParams(0, ui.dp(4), 1);
        barParams.setMargins(ui.dp(14), 0, ui.dp(14), 0);
        timeline.addView(bar, barParams);
        progress = new View(context);
        progress.setBackgroundColor(MINT);
        bar.setWeightSum(1f);
        bar.addView(progress, new LayoutParams(0, FILL, 0));
        timeline.addView(total);
        addView(timeline, new LayoutParams(FILL, ui.dp(42)));

        play = actionLabel();
        addView(play, new LayoutParams(WRAP, ui.dp(36)));
        options = ui.row();
        for (Action action : ACTIONS) {
            TextView button = actionLabel();
            button.setVisibility(GONE);
            buttons.put(action, button);
            LayoutParams params = new LayoutParams(WRAP, ui.dp(36));
            params.leftMargin = ui.dp(8);
            options.addView(button, params);
        }
        addView(options);
        hint = ui.line("", 14, MUTED, false);
        hint.setPadding(0, ui.dp(10), 0, 0);
        addView(hint);
        setVisibility(GONE);
    }

    private TextView actionLabel() {
        TextView text = ui.line("", 15, TEXT, true);
        text.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        text.setGravity(Gravity.CENTER_VERTICAL);
        return text;
    }

    void episode(String name, String detail) {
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

    void update(long position, long duration, boolean isPlaying, boolean completed) {
        playing = isPlaying;
        int label = completed ? R.string.player_replay : isPlaying ? R.string.player_pause : R.string.player_play;
        play.setText(getContext().getString(R.string.player_play_action, getContext().getString(label)));
        elapsed.setText(PlayerRules.time(position));
        total.setText(duration > 0 ? PlayerRules.time(duration) : "–:–");
        LayoutParams p = (LayoutParams) progress.getLayoutParams();
        p.weight = duration > 0 ? Math.min(1f, (float) position / duration) : 0;
        progress.setLayoutParams(p);
    }

    boolean inMenu() { return menu; }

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
        play.setVisibility(!menu && hasTimeline ? VISIBLE : GONE);
        options.setVisibility(menu ? VISIBLE : GONE);
        highlight(play, !menu);
        for (Map.Entry<Action, TextView> entry : buttons.entrySet()) {
            highlight(entry.getValue(), menu && entry.getKey() == selected());
        }
        if (menu) hint.setText(R.string.player_menu_hint);
        else if (hasTimeline) hint.setText(R.string.player_hint);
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
        setVisibility(VISIBLE);
        if (!menu && (playing || timeline.getVisibility() == GONE)) postDelayed(hide, 3800);
    }
}
