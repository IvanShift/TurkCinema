package app.turkcinema;

import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.turkcinema.Models.Show;
import static app.turkcinema.TvUi.*;

/** Selection preview above the grid. Kept at a fixed height to prevent focus jumps. */
final class Spotlight extends FrameLayout {
    private final TvActivity host;
    private final ImageView art;
    private final TextView meta, title, summary;
    private final FeedRefresh preview;
    private Show selection;

    Spotlight(TvActivity host) {
        super(host);
        this.host = host;
        TvUi ui = host.ui;
        // Most posters put the cast above the centre. Keep that region visible in a wide TV crop.
        art = new ImageView(host) {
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
        art.setScaleType(ImageView.ScaleType.MATRIX);
        preview = new FeedRefresh(task -> postDelayed(task, 115), this::removeCallbacks,
                () -> host.app.posters.bind(art, selection));
        addView(art, new LayoutParams(ui.dp(470), FILL, Gravity.END));
        FrameLayout shade = new FrameLayout(host);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{BG,0xDD0D1017,0x440D1017,0x130D1017,0x220D1017}));
        shade.setForeground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BG,0x220D1017,0x000D1017,0x330D1017,BG}));
        addView(shade, new LayoutParams(ui.dp(471), FILL, Gravity.END));

        LinearLayout copy = ui.column();
        copy.setPadding(ui.dp(39), 0, 0, 0);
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
        addView(copy, new LayoutParams(ui.dp(560), WRAP, Gravity.CENTER_VERTICAL));
    }

    void shelves(int count) {
        int height = host.ui.dp(count > 1 ? 82 : count == 1 ? 122 : 142);
        if (getLayoutParams().height == height) return;
        getLayoutParams().height = height;
        title.setTextSize(count > 1 ? 26 : 32);
        summary.setMaxLines(count > 1 ? 1 : 2);
        requestLayout();
    }

    private static void label(TextView view, String value) {
        if (!TextUtils.equals(view.getText(), value)) view.setText(value);
    }

    @Override protected void onDetachedFromWindow() {
        preview.cancel();
        super.onDetachedFromWindow();
    }

    void show(Show item, String message) {
        show(item, message, false);
    }

    void shelf(HomeLayout.Row row, Show item) {
        show(item, "", row == HomeLayout.Row.CONTINUE);
    }

    private void show(Show item, String message, boolean continuing) {
        // Text follows every key. Avoid uploading a large preview for each card passed on a held key.
        boolean immediate = item == null || selection == null;
        selection = item;
        if (immediate) preview.now();
        else preview.afterIdle();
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
