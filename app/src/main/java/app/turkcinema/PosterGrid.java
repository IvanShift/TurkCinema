package app.turkcinema;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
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

    private final class Card extends FrameLayout {
        private final ImageView image = new ImageView(host);
        private final TextView title = ui.line("", 14, TEXT, true);
        private final TextView subtitle = ui.line("", 12, MUTED, false);
        private final TextView fallback = ui.text("", 20, MINT, true);
        private final TextView star = ui.line("♥", 16, MINT, true);
        private final TextView fresh = ui.line(host.getString(R.string.episode_badge), 12, BG, true);
        private final ProgressBar progress = new ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);

        Card() {
            super(host);
            setLayoutParams(new AbsListView.LayoutParams(FILL, ui.dp(207)));
            setBackground(ui.box(PANEL, 10, 0));
            setClipToOutline(true);
            fallback.setGravity(Gravity.CENTER);
            fallback.setMaxLines(3);
            addView(fallback, new LayoutParams(FILL, ui.dp(148)));
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(image, new LayoutParams(FILL, ui.dp(170)));
            LinearLayout label = ui.column();
            label.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{Color.TRANSPARENT,0xFF161E2A,0xFF161E2A}));
            label.setPadding(ui.dp(10),ui.dp(25),ui.dp(8),ui.dp(9));
            label.addView(title);
            ui.gap(label, 3);
            label.addView(subtitle);
            addView(label, new LayoutParams(FILL, WRAP, Gravity.BOTTOM));
            star.setBackground(ui.box(0xFF161E2A, 14, 0));
            star.setGravity(Gravity.CENTER);
            LayoutParams badge = new LayoutParams(ui.dp(25),ui.dp(25),Gravity.TOP | Gravity.END);
            badge.setMargins(0,ui.dp(8),ui.dp(8),0);
            addView(star, badge);
            fresh.setBackground(ui.box(MINT, 7, 0));
            fresh.setGravity(Gravity.CENTER);
            fresh.setPadding(ui.dp(6), 0, ui.dp(6), 0);
            LayoutParams tag = new LayoutParams(WRAP, ui.dp(23), Gravity.TOP | Gravity.START);
            tag.setMargins(ui.dp(7), ui.dp(9), ui.dp(35), 0);
            addView(fresh, tag);
            progress.setMax(1000);
            addView(progress, new LayoutParams(FILL, ui.dp(5),Gravity.BOTTOM));
        }

        void bind(Show item) {
            fallback.setText(item.title);
            host.app.posters.bind(image, item);
            title.setText(item.title);
            star.setVisibility(host.library.favorite(item) ? VISIBLE : GONE);
            boolean pending = host.library.newEpisode(item) != null;
            fresh.setVisibility(pending ? VISIBLE : GONE);
            Library.Record last = host.library.last(item);
            subtitle.setText(history && last != null ? ShowText.shortProgress(host, last) : ShowText.source(item));
            progress.setVisibility(last != null && last.duration > 0 ? VISIBLE : GONE);
            if (last != null && last.duration > 0)
                progress.setProgress(last.completed ? 1000 : (int)(1000d * last.position / last.duration));
            setContentDescription(item.title + ", " + subtitle.getText() + (pending ? ", " + fresh.getText() : ""));
        }
    }
}
