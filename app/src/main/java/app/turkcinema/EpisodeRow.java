package app.turkcinema;

import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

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
    private final Consumer<Show> open, highlight, menu;
    private final int cardWidth, stride;
    private TextView holdHint;
    private final List<String> signature = new ArrayList<>();
    private final List<ImageView> posters = new ArrayList<>();
    private ShowGroups groups;
    private int cursor, first, end;

    EpisodeRow(TvActivity host, HomeLayout.Row kind, Consumer<Show> open, Consumer<Show> highlight,
               Consumer<Show> menu) {
        this.host = host;
        this.ui = host.ui;
        this.kind = kind;
        this.open = open;
        this.highlight = highlight;
        this.menu = menu;
        cardWidth = ui.dp(kind == HomeLayout.Row.CONTINUE ? (ui.simple ? 346 : 302) : 236);
        stride = cardWidth + ui.dp(9);
        view = ui.row();
        view.setVisibility(View.GONE);
        view.setPadding(ui.dp(38), 0, ui.dp(34), 0);
        LinearLayout section = ui.column();
        TextView title = ui.text(host.getString(HomeSettings.label(kind)), 16, MINT, true);
        title.setAccessibilityHeading(true);
        section.addView(title);
        if (kind == HomeLayout.Row.CONTINUE) {
            holdHint = ui.line("", 11, MUTED, false);
            inputChanged();
            section.addView(holdHint);
        }
        view.addView(section, ui.dp(166), WRAP);
        scroll = new HorizontalScrollView(host);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFocusable(false);
        cards = ui.row();
        scroll.addView(cards, WRAP, WRAP);
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> bindVisible());
        view.addView(scroll, ui.weight());
    }

    void inputChanged() {
        if (holdHint != null) holdHint.setText(host.touchMode() ? R.string.continue_touch : R.string.continue_hold);
    }

    private static final class Caption {
        final String text;
        final ContinueProgress progress;

        Caption(String text, ContinueProgress progress) {
            this.text = text;
            this.progress = progress;
        }
    }

    void update(ShowGroups groups) {
        this.groups = groups;
        List<Show> shows = groups.posters();
        List<String> keys = new ArrayList<>();
        List<Caption> captions = new ArrayList<>();
        for (Show show : shows) {
            Caption caption = caption(show, groups);
            captions.add(caption);
            keys.add(show.id() + "|" + show.title + "|" + host.app.sources.posterUrl(groups.artwork(show))
                    + "|" + caption.text);
        }
        boolean restore = view.hasFocus();
        view.setVisibility(shows.isEmpty() ? View.GONE : View.VISIBLE);
        if (signature.equals(keys)) {
            // The compact percentage may not have changed since leaving the player.
            if (restore && kind == HomeLayout.Row.CONTINUE && !shows.isEmpty()) highlight.accept(shows.get(cursor));
            if (!shows.isEmpty()) view.post(() -> {
                bindVisible();
                for (int i = first; i < end; i++)
                    if (host.app.posters.missing(posters.get(i))) bindPoster(i);
            });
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
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(cardWidth, ui.dp(54));
            params.rightMargin = ui.dp(9);
            cards.addView(card(show, captions.get(i), i), params);
        }
        if (restore) focus();
        view.post(this::bindVisible);
    }

    private Caption caption(Show show, ShowGroups groups) {
        String source = kind == HomeLayout.Row.FAVORITES
                ? ShowText.providers(host, show, groups) : ShowText.source(show);
        if (kind == HomeLayout.Row.NEW) {
            NewEpisodes fresh = host.library.newEpisodes(show, groups.variants(show));
            if (fresh != null) return new Caption(ShowText.shortArrivals(host, fresh) + "  ·  " + source, null);
        }
        Library.Record last = host.library.last(show);
        if (last == null) return new Caption(source, null);
        if (kind == HomeLayout.Row.CONTINUE) {
            ContinueProgress progress = ContinueProgress.of(last);
            return new Caption(ShowText.continuation(host, last, progress, true), progress);
        }
        return new Caption(ShowText.shortProgress(host, last) + "  ·  " + source, null);
    }

    private void bindVisible() {
        int left = Math.max(0, scroll.getScrollX() / stride - 1);
        int right = isVisible() ? Math.min(posters.size(),
                (scroll.getScrollX() + scroll.getWidth()) / stride + 2) : 0;
        for (int i = first; i < end; i++)
            if (i < left || i >= right) host.app.posters.bind(posters.get(i), null);
        for (int i = left; i < right; i++)
            if (i < first || i >= end) bindPoster(i);
        first = left;
        end = right;
    }

    private void bindPoster(int index) {
        host.app.posters.bind(posters.get(index), groups.artwork((Show) cards.getChildAt(index).getTag()));
    }

    boolean atEnd() { return view.hasFocus() && cursor == cards.getChildCount() - 1; }

    boolean isVisible() { return view.getVisibility() == View.VISIBLE && cards.getChildCount() > 0; }

    Show selected() {
        View card = cards.getChildAt(cursor);
        return card == null ? null : (Show) card.getTag();
    }

    boolean focus() {
        return isVisible() && cards.getChildAt(cursor).requestFocus();
    }

    private View card(Show show, Caption caption, int index) {
        LinearLayout row = ui.row();
        row.setFocusable(true);
        row.setTag(show);
        row.setPadding(ui.dp(5), 0, ui.dp(9), 0);
        ImageView poster = ui.poster(BG, 5, null);
        // A wide poster would shrink to a strip in this small frame.
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        posters.add(poster);
        row.addView(poster, ui.dp(34), ui.dp(48));
        ui.gap(row, 10);
        LinearLayout copy = ui.column();
        TextView name = ui.line(show.title, 15, TEXT, true);
        copy.addView(name);
        ui.gap(copy, 2);
        TextView detail = ui.line(caption.text, 12, MINT, false);
        copy.addView(detail);
        LinearLayout track = caption.progress == null ? null : ui.row();
        View fill = track == null ? null : new View(host);
        if (track != null) {
            track.setWeightSum(100);
            track.setBackgroundColor(0x55ffffff);
            fill.setBackgroundColor(MINT);
            track.addView(fill, new LinearLayout.LayoutParams(0, FILL, caption.progress.barWeight()));
            ui.gap(copy, 3);
            copy.addView(track, FILL, ui.dp(3));
        }
        row.addView(copy, ui.weight());
        row.setContentDescription(show.title + ", " + caption.text);
        row.setBackground(ui.box(PANEL, 9, 0));
        row.setOnClickListener(v -> open.accept(show));
        if (kind == HomeLayout.Row.CONTINUE) row.setOnLongClickListener(v -> {
            menu.accept(show);
            return true;
        });
        row.setOnFocusChangeListener((v, focused) -> {
            row.setBackground(ui.box(focused ? MINT : PANEL, 9, 0));
            name.setTextColor(focused ? BG : TEXT);
            detail.setTextColor(focused ? BG : MINT);
            if (track != null) {
                track.setBackgroundColor(focused ? 0x40000000 : 0x55ffffff);
                fill.setBackgroundColor(focused ? BG : MINT);
            }
            if (focused) {
                cursor = index;
                highlight.accept(show);
            }
        });
        return row;
    }
}
