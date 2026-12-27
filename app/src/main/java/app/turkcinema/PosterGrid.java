package app.turkcinema;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import app.turkcinema.Models.Show;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import static app.turkcinema.TvUi.*;

/** A single focus target per poster. GridView handles scrolling and D-pad movement. */
final class PosterGrid extends GridView {
    private final TvActivity host;
    private final TvUi ui;
    private final Cards cards = new Cards();
    private final Consumer<Show> highlight;
    private List<Show> entries = Collections.emptyList();
    private boolean history;

    PosterGrid(TvActivity host, Consumer<Show> highlight, Consumer<Show> open) {
        super(host);
        this.host = host;
        this.ui = host.ui;
        this.highlight = highlight;
        int width = host.getResources().getDisplayMetrics().widthPixels;
        setNumColumns(host.touchMode() ? Math.max(5, Math.min(9, (width - ui.dp(60)) / ui.dp(165))) : 6);
        setHorizontalSpacing(ui.dp(9));
        setVerticalSpacing(ui.dp(10));
        setPadding(ui.dp(33), ui.dp(5), ui.dp(33), ui.dp(20));
        setClipToPadding(false);
        setGravity(Gravity.CENTER);
        setVerticalScrollBarEnabled(false);
        setDrawSelectorOnTop(true);
        setSelector(ui.border());
        setAdapter(cards);
        setOnItemClickListener((p,v,position,id) -> open.accept(entries.get(position)));
        setOnItemSelectedListener(new OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                if (pos >= 0 && pos < entries.size()) highlight.accept(entries.get(pos));
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    void update(List<Show> shows, boolean history, boolean reset) {
        int pos = reset ? 0 : TvUi.cursor(this);
        int offset = reset ? 0 : TvUi.offset(this);
        String keep = pos < 0 || pos >= entries.size() || reset ? "" : entries.get(pos).id();
        entries = shows;
        this.history = history;
        cards.notifyDataSetChanged();
        if (shows.isEmpty()) return;
        for (int i = 0; i < shows.size(); i++) if (shows.get(i).id().equals(keep)) { pos = i; break; }
        pos = Math.max(0, Math.min(shows.size() - 1, pos));
        TvUi.restore(this, pos, offset);
        highlight.accept(shows.get(pos));
    }

    private final class Cards extends BaseAdapter {
        @Override public int getCount() { return entries.size(); }
        @Override public Show getItem(int pos) { return entries.get(pos); }
        @Override public long getItemId(int pos) { return pos; }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            Card view = recycled == null ? new Card() : (Card) recycled;
            view.bind(getItem(position));
            return view;
        }
    }

    private final class Card extends LinearLayout {
        private final TextView title = ui.line("", 14, TEXT, true);
        private final TextView subtitle = ui.line("", 12, MUTED, false);
        private final TextView fallback = ui.text("", 20, MINT, true);
        private final ImageView image = ui.poster(BG, 7, fallback);
        private final TextView star = ui.line("♥", 16, MINT, true);
        private final TextView fresh = ui.line(host.getString(R.string.episode_badge), 12, BG, true);
        private final ProgressBar progress = new ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);

        Card() {
            super(host);
            setLayoutParams(new AbsListView.LayoutParams(FILL, ui.dp(220)));
            setOrientation(VERTICAL);
            setBackground(ui.box(PANEL, 10, 0));
            setClipToOutline(true);
            // Let the artwork use the space left by the caption without overlapping it.
            FrameLayout cover = new FrameLayout(host);
            cover.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), 0);
            cover.addView(image, FILL, FILL);
            fallback.setGravity(Gravity.CENTER);
            fallback.setMaxLines(3);
            cover.addView(fallback, FILL, FILL);
            addView(cover, new LayoutParams(FILL, 0, 1f));
            LinearLayout label = ui.column();
            label.setPadding(ui.dp(9),ui.dp(6),ui.dp(8),ui.dp(3));
            fresh.setBackground(ui.box(MINT, 5, 0));
            fresh.setGravity(Gravity.CENTER);
            fresh.setPadding(ui.dp(5), 0, ui.dp(5), 0);
            label.addView(fresh, WRAP, ui.dp(20));
            label.addView(title);
            LinearLayout info = ui.row();
            info.addView(subtitle, ui.weight());
            info.addView(star);
            label.addView(info);
            addView(label, FILL, WRAP);
            progress.setMax(1000);
            addView(progress, FILL, ui.dp(5));
        }

        void bind(Show item) {
            fallback.setText(item.title);
            host.app.posters.bind(image, item);
            title.setText(item.title);
            star.setVisibility(host.library.favorite(item) ? VISIBLE : INVISIBLE);
            boolean pending = host.library.newEpisode(item) != null;
            fresh.setVisibility(pending ? VISIBLE : GONE);
            Library.Record last = host.library.last(item);
            subtitle.setText(history && last != null ? ShowText.shortProgress(host, last) : ShowText.source(item));
            progress.setVisibility(last != null && last.duration > 0 ? VISIBLE : INVISIBLE);
            if (last != null && last.duration > 0)
                progress.setProgress(last.completed ? 1000 : (int)(1000d * last.position / last.duration));
            setContentDescription(item.title + ", " + subtitle.getText() + (pending ? ", " + fresh.getText() : ""));
        }
    }
}
