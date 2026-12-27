package app.turkcinema;

import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import app.turkcinema.Models.Show;
import static app.turkcinema.TvUi.*;

/** The grid owns D-pad focus and supplies the artwork geometry before loading begins. */
final class PosterCard extends LinearLayout {
    private final TvActivity host;
    private final GradientDrawable border;
    private final FrameLayout cover;
    private final LinearLayout caption;
    private final ImageView image;
    private final TextView fallback, fresh, title, year, subtitle, star;
    private final ProgressBar progress;

    PosterCard(TvActivity host) {
        super(host);
        this.host = host;
        TvUi ui = host.ui;
        setFocusable(false);
        setOrientation(VERTICAL);
        setBackground(ui.box(PANEL, 10, 0));
        setClipToOutline(true);
        border = ui.box(0, 10, MINT);
        setForeground(border);
        highlight(false);

        cover = new FrameLayout(host);
        cover.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), 0);
        fallback = ui.text("", 20, MINT, true);
        fallback.setGravity(Gravity.CENTER);
        fallback.setMaxLines(3);
        image = ui.poster(BG, 7, fallback);
        cover.addView(image, FILL, FILL);
        cover.addView(fallback, FILL, FILL);
        addView(cover, new LayoutParams(FILL, 0, 1f));

        caption = ui.column();
        caption.setPadding(ui.dp(9), ui.dp(6), ui.dp(8), 0);
        fresh = ui.line(host.getString(R.string.episode_badge), 12, BG, true);
        fresh.setBackground(ui.box(MINT, 5, 0));
        fresh.setGravity(Gravity.CENTER);
        fresh.setPadding(ui.dp(5), 0, ui.dp(5), 0);
        caption.addView(fresh, WRAP, ui.dp(20));
        title = ui.line("", 14, TEXT, true);
        year = ui.line("", 14, MUTED, false);
        caption.addView(title);
        caption.addView(year);
        addView(caption, FILL, WRAP);

        LinearLayout info = ui.row();
        info.setPadding(ui.dp(9), 0, ui.dp(8), ui.dp(3));
        subtitle = ui.line("", 12, MUTED, false);
        star = ui.line("♥", 16, MINT, true);
        info.addView(subtitle, ui.weight());
        info.addView(star);
        addView(info, FILL, WRAP);
        progress = new ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        addView(progress, FILL, ui.dp(5));
    }

    void bind(Show item, boolean history, boolean wideInfo, int artHeightPx, ShowGroups groups) {
        highlight(false);
        // Fill the spare height with artwork, or with the caption under a fixed-width landscape.
        cover.setLayoutParams(wideInfo ? new LayoutParams(FILL, artHeightPx + cover.getPaddingTop())
                : new LayoutParams(FILL, 0, 1f));
        caption.setLayoutParams(wideInfo ? new LayoutParams(FILL, 0, 1f) : new LayoutParams(FILL, WRAP));
        fallback.setText(item.title);
        host.app.posters.bind(image, item);
        title.setTextSize(host.ui.font(wideInfo ? 17 : 14));
        // Reserve the same two lines across the row so short titles keep matching artwork heights.
        title.setMaxLines(wideInfo || host.ui.simple ? 2 : 1);
        title.setMinLines(host.ui.simple ? 2 : 1);
        title.setText(item.title);
        boolean showYear = wideInfo && !TextUtils.isEmpty(item.year);
        year.setText(showYear ? item.year : "");
        year.setVisibility(showYear ? VISIBLE : GONE);
        java.util.List<Show> variants = groups == null ? java.util.Collections.singletonList(item) : groups.variants(item);
        boolean marked = variants.stream().anyMatch(host.library::favorite);
        star.setVisibility(marked ? VISIBLE : GONE);
        boolean pending = variants.stream().anyMatch(show -> host.library.newEpisode(show) != null);
        fresh.setVisibility(pending ? VISIBLE : GONE);

        Show latest = groups == null ? null : groups.latest(item);
        Library.Record last = host.library.last(latest == null ? item : latest);
        subtitle.setTextColor(wideInfo ? MINT : host.ui.contrast(MUTED));
        String source = variants.size() > 1 ? host.getString(R.string.variant_count, variants.size())
                : ShowText.source(item);
        subtitle.setText(history && last != null ? ShowText.cardProgress(host, last) : source);
        if (last != null && last.duration > 0) {
            progress.setProgress(last.completed ? 1000 : (int) (1000d * last.position / last.duration));
            progress.setVisibility(VISIBLE);
        } else {
            progress.setProgress(0);
            progress.setVisibility(INVISIBLE);
        }
        setContentDescription(item.title + (showYear ? ", " + item.year : "") + ", " + subtitle.getText()
                + (pending ? ", " + fresh.getText() : ""));
    }

    void highlight(boolean focused) {
        int opacity = focused ? 255 : 0;
        if (border.getAlpha() != opacity) border.setAlpha(opacity);
    }
}
