package app.turkcinema;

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

    Spotlight(TvActivity host) {
        super(host);
        this.host = host;
        TvUi ui = host.ui;
        art = new ImageView(host);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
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

    void show(Show item, String message) {
        host.app.posters.bind(art, item);
        meta.setText(item == null ? "" : ShowText.metadata(item));
        title.setText(item == null ? host.getString(R.string.app_name) : item.title);
        Library.Record record = item == null ? null : host.library.last(item);
        summary.setText(item == null ? message : record != null ? ShowText.progress(host, record) : item.description);
    }
}
