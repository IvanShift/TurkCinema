package app.turkcinema;

import android.annotation.SuppressLint;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.turkcinema.Models.Show;
import static app.turkcinema.TvUi.*;

/** Selection preview above the grid. Kept at a fixed height to prevent focus jumps. */
@SuppressLint("ViewConstructor") // Activity-owned preview with a live library, created exclusively in Java.
final class Spotlight extends FrameLayout {
    private static final int PREVIEW_DELAY_MS = 280;
    private final TvActivity host;
    private final LinearLayout copy;
    private ImageView art;
    private final TextView meta, title, summary;
    private final FeedRefresh preview;
    private Show selection;

    Spotlight(TvActivity host) {
        super(host);
        this.host = host;
        TvUi ui = host.ui;
        preview = new FeedRefresh(task -> postDelayed(task, PREVIEW_DELAY_MS), this::removeCallbacks,
                () -> {
                    if (art != null && !host.app.lightweight()) host.app.posters.bind(art, selection);
                });
        copy = ui.column();
        copy.setPadding(ui.dp(39), 0, ui.dp(39), 0);
        meta = ui.line("", 14, MINT, true);
        title = ui.line("", 32, TEXT, true);
        summary = ui.text("", 15.5f, MUTED, false);
        summary.setMaxLines(2);
        summary.setLineSpacing(0, 1.1f);
        summary.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(meta);
        ui.gap(copy, 4);
        copy.addView(title);
        ui.gap(copy, 7);
        copy.addView(summary);
        addView(copy, new LayoutParams(FILL, WRAP, Gravity.CENTER_VERTICAL));
        refreshPerformance();
    }

    /** Release the entire backdrop on memory pressure. The selected text and focus stay in place. */
    void refreshPerformance() {
        boolean lightweight = host.app.lightweight();
        if (lightweight) {
            if (art == null) return;
            preview.cancel();
            host.app.posters.bind(art, null);
            removeView(art);
            art = null;
        } else {
            if (art != null) return;
            art = backdrop();
            addView(art, 0, new LayoutParams(host.ui.dp(470), FILL, Gravity.END));
            if (selection != null) preview.now();
        }
        copy.setPadding(host.ui.dp(39), 0, lightweight ? host.ui.dp(39) : 0, 0);
        copy.getLayoutParams().width = lightweight ? FILL : host.ui.dp(560);
        copy.requestLayout();
    }

    private ImageView backdrop() {
        // Most posters put the cast above the centre. Keep that region visible in a wide TV crop.
        ImageView image = new ImageView(host) {
            private final Matrix crop = new Matrix();

            @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed,left,top,right,bottom);
                Drawable image = getDrawable();
                if (image == null || image.getIntrinsicHeight() < 1 || image.getIntrinsicWidth() < 1) return;
                float width = image.getIntrinsicWidth(), height = image.getIntrinsicHeight();
                float scale = Math.max(getWidth()/width, getHeight()/height);
                crop.setScale(scale, scale);
                crop.postTranslate((getWidth()-width*scale)*0.5f, (getHeight()-height*scale)*0.30f);
                setImageMatrix(crop);
            }
        };
        image.setScaleType(ImageView.ScaleType.MATRIX);
        image.setForeground(new LayerDrawable(new Drawable[]{
                new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[]{BG,0xDD0D1017,0x440D1017,0x130D1017,0x220D1017}),
                new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{BG,0x220D1017,0x000D1017,0x330D1017,BG})
        }));
        return image;
    }

    void shelves(int count) {
        int height = host.ui.dp(count > 1 ? 82 : count == 1 ? 122 : 142);
        if (getLayoutParams().height == height) return;
        getLayoutParams().height = height;
        title.setTextSize(count > 1 ? 26 : 32);
        summary.setMaxLines(count > 1 ? 1 : 2);
        requestLayout();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (art != null && selection != null) preview.now();
    }

    @Override protected void onDetachedFromWindow() {
        preview.cancel();
        super.onDetachedFromWindow();
    }

    void show(Show item, String message, ShowGroups groups) {
        show(item, message, false, groups);
    }

    void shelf(HomeLayout.Row row, Show item, ShowGroups groups) {
        show(item, "", row == HomeLayout.Row.CONTINUE, groups);
    }

    private void updateArtwork(Show previous, Show item) {
        if (art == null) return;
        if (item == null || previous == null) preview.now();
        else if (!ShowGroups.sameArtwork(previous, item)) {
            host.app.posters.detach(art);
            preview.afterIdle();
        } else if (art.getDrawable() == null) {
            // A repeated metadata refresh must not keep pushing an outstanding preview into the future.
            preview.request();
        }
    }

    private void show(Show item, String message, boolean continuing, ShowGroups groups) {
        // Text follows every key. Avoid uploading a large preview for each card passed on a held key.
        Show previous = selection;
        selection = groups == null ? item : groups.artwork(item);
        updateArtwork(previous, selection);
        label(meta, item == null ? "" : ShowText.metadata(item, host.library.language()));
        label(title, item == null ? host.getString(R.string.app_name) : item.title);
        Library.Record record = item == null ? null : host.library.last(item);
        String description = item == null ? message : item.description;
        if (description.isEmpty())
            description = host.getString(host.touchMode() ? R.string.touch_details_hint : R.string.details_hint);
        if (record == null) label(summary, description);
        else label(summary, continuing ? ShowText.continuation(host, record, ContinueProgress.of(record), false)
                : ShowText.progress(host, record));
    }
}
