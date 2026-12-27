package app.turkcinema;

import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;

import static app.turkcinema.TvUi.*;

/** Compact home shelf. Preserve focus when asynchronous checks add or remove entries. */
final class EpisodeRow {
    final LinearLayout view;
    private final TvActivity host;
    private final TvUi ui;
    private final LinearLayout cards;
    private final Consumer<Show> open, highlight;
    private final List<String> signature = new ArrayList<>();
    private int cursor;

    EpisodeRow(TvActivity host, Consumer<Show> open, Consumer<Show> highlight) {
        this.host = host;
        this.ui = host.ui;
        this.open = open;
        this.highlight = highlight;
        view = ui.row();
        view.setVisibility(View.GONE);
        view.setPadding(ui.dp(38), 0, ui.dp(34), 0);
        TextView title = ui.text(host.getString(R.string.episode_updates), 17, MINT, true);
        title.setAccessibilityHeading(true);
        view.addView(title, ui.dp(166), WRAP);
        HorizontalScrollView scroll = new HorizontalScrollView(host);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFocusable(false);
        cards = ui.row();
        scroll.addView(cards, WRAP, WRAP);
        view.addView(scroll, ui.weight());
    }

    void update(boolean home) {
        if (!home) {
            view.setVisibility(View.GONE);
            return;
        }
        Set<String> enabled = host.library.enabledSources().keySet();
        List<Show> shows = new ArrayList<>();
        List<Episode> episodes = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (Show item : host.library.favorites()) {
            if (!enabled.contains(item.source)) continue;
            Episode episode = host.library.newEpisode(item);
            if (episode == null) continue;
            shows.add(item);
            episodes.add(episode);
            keys.add(item.id() + "|" + episode.season + "|" + episode.number);
        }
        boolean restore = view.hasFocus();
        view.setVisibility(shows.isEmpty() ? View.GONE : View.VISIBLE);
        if (signature.equals(keys)) return;
        Object previous = cursor < cards.getChildCount() ? cards.getChildAt(cursor).getTag() : null;
        signature.clear();
        signature.addAll(keys);
        cards.removeAllViews();
        cursor = 0;
        for (int i = 0; i < shows.size(); i++) {
            Show show = shows.get(i);
            if (show.id().equals(previous)) cursor = i;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ui.dp(236), ui.dp(58));
            params.rightMargin = ui.dp(9);
            cards.addView(card(show, episodes.get(i), i), params);
        }
        if (restore) focus();
    }

    boolean focus() {
        return view.getVisibility() == View.VISIBLE && cards.getChildAt(cursor).requestFocus();
    }

    private View card(Show show, Episode episode, int index) {
        LinearLayout row = ui.row();
        row.setFocusable(true);
        row.setTag(show.id());
        row.setPadding(ui.dp(5), 0, ui.dp(9), 0);
        ImageView poster = new ImageView(host);
        poster.setBackground(ui.box(BG, 5, 0));
        poster.setClipToOutline(true);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        host.app.posters.bind(poster, show);
        row.addView(poster, ui.dp(34), ui.dp(48));
        ui.gap(row, 10);
        LinearLayout copy = ui.column();
        TextView name = ui.line(show.title, 15, TEXT, true);
        copy.addView(name);
        ui.gap(copy, 3);
        String number = host.getString(R.string.short_episode, episode.season, episode.number);
        TextView detail = ui.line(number + "  ·  " + ShowText.source(show), 12, MINT, false);
        copy.addView(detail);
        row.addView(copy, ui.weight());
        row.setContentDescription(show.title + ", " + detail.getText());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(ui.box(PANEL, 9, 0));
        row.setOnClickListener(v -> open.accept(show));
        row.setOnFocusChangeListener((v, focused) -> {
            row.setBackground(ui.box(focused ? MINT : PANEL, 9, 0));
            name.setTextColor(focused ? BG : TEXT);
            detail.setTextColor(focused ? BG : MINT);
            if (focused) {
                cursor = index;
                highlight.accept(show);
            }
        });
        return row;
    }
}
