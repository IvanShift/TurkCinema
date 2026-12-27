package app.turkcinema;

import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;

import static app.turkcinema.TvUi.*;

/** Shared home shelf. Only the visible cards and one neighbor on either side retain bitmaps. */
final class EpisodeRow {
    final LinearLayout view;
    final HomeLayout.Row kind;
    private final TvActivity host;
    private final TvUi ui;
    private final LinearLayout cards;
    private final HorizontalScrollView scroll;
    private final Consumer<Show> open, highlight;
    private final List<String> signature = new ArrayList<>();
    private final List<ImageView> posters = new ArrayList<>();
    private int cursor, first, end;

    EpisodeRow(TvActivity host, HomeLayout.Row kind, Consumer<Show> open, Consumer<Show> highlight) {
        this.host = host;
        this.ui = host.ui;
        this.kind = kind;
        this.open = open;
        this.highlight = highlight;
        view = ui.row();
        view.setVisibility(View.GONE);
        view.setPadding(ui.dp(38), 0, ui.dp(34), 0);
        TextView title = ui.text(host.getString(HomeSettings.label(kind)), 17, MINT, true);
        title.setAccessibilityHeading(true);
        view.addView(title, ui.dp(166), WRAP);
        scroll = new HorizontalScrollView(host);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFocusable(false);
        cards = ui.row();
        scroll.addView(cards, WRAP, WRAP);
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> bindVisible());
        view.addView(scroll, ui.weight());
    }

    void update(List<Show> shows) {
        List<String> keys = new ArrayList<>();
        List<String> captions = new ArrayList<>();
        for (Show show : shows) {
            String caption = caption(show);
            captions.add(caption);
            keys.add(show.id() + "|" + show.title + "|" + host.app.sources.posterUrl(show) + "|" + caption);
        }
        boolean restore = view.hasFocus();
        view.setVisibility(shows.isEmpty() ? View.GONE : View.VISIBLE);
        if (signature.equals(keys)) {
            if (!shows.isEmpty()) view.post(this::bindVisible);
            return;
        }
        Show previous = selected();
        signature.clear();
        signature.addAll(keys);
        cards.removeAllViews();
        posters.clear();
        first = end = 0;
        cursor = Math.max(0, Math.min(cursor, shows.size() - 1));
        for (int i = 0; i < shows.size(); i++) {
            Show show = shows.get(i);
            if (previous != null && show.id().equals(previous.id())) cursor = i;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ui.dp(236), ui.dp(54));
            params.rightMargin = ui.dp(9);
            cards.addView(card(show, captions.get(i), i), params);
        }
        if (restore) focus();
        view.post(this::bindVisible);
    }

    private String caption(Show show) {
        String source = ShowText.source(show);
        if (kind == HomeLayout.Row.NEW) {
            Episode episode = host.library.newEpisode(show);
            if (episode != null)
                return host.getString(R.string.short_episode, episode.season, episode.number) + "  ·  " + source;
        }
        Library.Record last = host.library.last(show);
        if (last == null) return source;
        String detail = kind == HomeLayout.Row.CONTINUE && !last.completed && last.position > 0
                ? PlayerRules.time(last.position) : source;
        return ShowText.shortProgress(host, last) + "  ·  " + detail;
    }

    private void bindVisible() {
        int stride = ui.dp(236) + ui.dp(9);
        int left = Math.max(0, scroll.getScrollX() / stride - 1);
        int right = isVisible() ? Math.min(posters.size(),
                (scroll.getScrollX() + scroll.getWidth()) / stride + 2) : 0;
        for (int i = first; i < end; i++)
            if (i < left || i >= right) host.app.posters.bind(posters.get(i), null);
        for (int i = left; i < right; i++)
            if (i < first || i >= end) host.app.posters.bind(posters.get(i), (Show) cards.getChildAt(i).getTag());
        first = left;
        end = right;
    }

    boolean isVisible() { return view.getVisibility() == View.VISIBLE && cards.getChildCount() > 0; }

    Show selected() {
        View card = cards.getChildAt(cursor);
        return card == null ? null : (Show) card.getTag();
    }

    boolean focus() {
        return isVisible() && cards.getChildAt(cursor).requestFocus();
    }

    private View card(Show show, String caption, int index) {
        LinearLayout row = ui.row();
        row.setFocusable(true);
        row.setTag(show);
        row.setPadding(ui.dp(5), 0, ui.dp(9), 0);
        ImageView poster = ui.poster(BG, 5, null);
        posters.add(poster);
        row.addView(poster, ui.dp(34), ui.dp(48));
        ui.gap(row, 10);
        LinearLayout copy = ui.column();
        TextView name = ui.line(show.title, 15, TEXT, true);
        copy.addView(name);
        ui.gap(copy, 3);
        TextView detail = ui.line(caption, 12, MINT, false);
        copy.addView(detail);
        row.addView(copy, ui.weight());
        row.setContentDescription(show.title + ", " + caption);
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
