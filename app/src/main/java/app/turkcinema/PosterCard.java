package app.turkcinema;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.turkcinema.Models.Show;
import static app.turkcinema.TvUi.*;

/** The grid owns D-pad focus and supplies the artwork geometry before loading begins. */
@SuppressLint("ViewConstructor") // PosterGrid constructs cards with their activity and library, outside XML.
final class PosterCard extends LinearLayout {
    private final TvActivity host;
    private final GradientDrawable border;
    private final FrameLayout cover;
    private final LinearLayout caption;
    private final ImageView image;
    private final TextView fallback, fresh, title, year, subtitle, star;
    private final Paint line = new Paint();
    private final int inset;
    private Show bound, artwork;
    private PosterStatus status;
    private int coverHeight = -1;
    private boolean lightweight;

    PosterCard(TvActivity host) {
        super(host);
        this.host = host;
        TvUi ui = host.ui;
        setFocusable(false);
        setOrientation(VERTICAL);
        // Only the inset image needs a rounded clip. The status line fits inside the bottom corners.
        inset = ui.dp(9);
        setPadding(0, 0, 0, ui.dp(5));
        border = ui.box(0, 0, MINT);
        border.setAlpha(0);
        setForeground(border);

        cover = new FrameLayout(host);
        cover.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), 0);
        fallback = ui.text("", 20, MINT, true);
        fallback.setGravity(Gravity.CENTER);
        fallback.setMaxLines(3);
        image = ui.poster(fallback);
        applyFrame(host.app.lightweight());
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
    }

    /** Recycled cards may predate the last automatic switch. Keep the border and its focus alpha. */
    void refreshPerformance() {
        boolean next = host.app.lightweight();
        if (lightweight != next) applyFrame(next);
    }

    private void applyFrame(boolean reduced) {
        lightweight = reduced;
        if (reduced) setBackgroundColor(PANEL);
        else setBackground(host.ui.box(PANEL, 10, 0));
        border.setCornerRadius(reduced ? 0 : host.ui.dp(10));
        host.ui.framePoster(image, BG, reduced ? 0 : 7);
    }

    void bind(Show item, boolean history, boolean wideInfo, int artHeightPx, ShowGroups groups, ShowGroups arrivals) {
        refreshPerformance();
        int height = wideInfo ? artHeightPx + cover.getPaddingTop() : 0;
        boolean resize = coverHeight != height;
        if (resize) layoutCover(height, wideInfo);
        boolean changed = bound == null || !item.id().equals(bound.id());
        Show coverSource = groups.artwork(item);
        boolean reload = changed || !ShowGroups.sameArtwork(artwork, coverSource);
        if (reload) highlight(false);
        if (reload || host.app.posters.missing(image)) host.app.posters.bind(image, coverSource);
        artwork = coverSource;
        PosterStatus next = new PosterStatus(item, history, groups, arrivals, host.library);
        boolean sameLabels = !changed && !resize && item.title.equals(bound.title) && item.year.equals(bound.year);
        bound = item;
        if (sameLabels && next.sameAs(status)) return;
        if (status == null || status.progress != next.progress) invalidate();
        status = next;
        label(fallback, item.title);
        label(title, item.title);
        boolean showYear = wideInfo && !TextUtils.isEmpty(item.year);
        label(year, showYear ? item.year : "");
        year.setVisibility(showYear ? VISIBLE : GONE);
        star.setVisibility(status.marked ? VISIBLE : GONE);
        fresh.setVisibility(status.pending ? VISIBLE : GONE);
        // Large text leaves room for the number only with a shorter label.
        if (status.pending) label(fresh, host.ui.simple && status.arrivals > 1
                ? host.getString(R.string.episode_badge_short, status.arrivals)
                : ShowText.badge(host, status.arrivals));
        label(subtitle, status.episode == null ? ShowText.providers(host, item, groups)
                : ShowText.cardProgress(host, status.episode));
        setContentDescription(item.title + (showYear ? ", " + item.year : "") + ", " + subtitle.getText()
                + (status.pending ? ", " + fresh.getText() : ""));
    }

    private void layoutCover(int height, boolean wideInfo) {
        // Fill the spare height with artwork, or with the caption under a fixed-width landscape.
        coverHeight = height;
        cover.setLayoutParams(wideInfo ? new LayoutParams(FILL, height) : new LayoutParams(FILL, 0, 1f));
        caption.setLayoutParams(wideInfo ? new LayoutParams(FILL, 0, 1f) : new LayoutParams(FILL, WRAP));
        title.setTextSize(host.ui.font(wideInfo ? 17 : 14));
        // Reserve the same two lines across the row so short titles keep matching artwork heights.
        title.setMaxLines(wideInfo || host.ui.simple ? 2 : 1);
        title.setMinLines(host.ui.simple ? 2 : 1);
        subtitle.setTextColor(wideInfo ? MINT : host.ui.contrast(MUTED));
    }

    // The bottom padding reserves a stable track without adding a ProgressBar to every card.
    @Override public void onDrawForeground(Canvas canvas) {
        if (status != null && status.progress >= 0) {
            int top = getHeight() - getPaddingBottom(), right = getWidth() - inset;
            line.setColor(0x55FFFFFF);
            canvas.drawRect(inset, top, right, getHeight(), line);
            line.setColor(MINT);
            canvas.drawRect(inset, top, inset + (right - inset) * status.progress / 1000f, getHeight(), line);
        }
        super.onDrawForeground(canvas);
    }

    void highlight(boolean focused) {
        int opacity = focused ? 255 : 0;
        if (border.getAlpha() == opacity) return;
        border.setAlpha(opacity);
        if (focused) host.app.posters.prioritize(image);
    }

    /** A shorter recycled row still owns its spare views. Drop stale artwork and pending requests. */
    void hide() {
        if (getVisibility() == GONE) return;
        setVisibility(GONE);
        setTag(null);
        bound = artwork = null;
        status = null;
        host.app.posters.bind(image, null);
    }
}
