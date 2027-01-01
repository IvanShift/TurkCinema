package app.turkcinema;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import static app.turkcinema.TvUi.BG;
import static app.turkcinema.TvUi.MINT;

/** How much of an episode has been watched. The text next to it carries the same facts for accessibility. */
final class ProgressLine extends View {
    private final Paint paint = new Paint();
    private int percent;
    private boolean highlighted;

    ProgressLine(Context context) { super(context); }

    void show(ContinueProgress progress) {
        setVisibility(progress == null ? GONE : VISIBLE);
        percent = progress == null ? 0 : progress.barWeight();
        invalidate();
    }

    /** The card behind the line is MINT while it has the focus. */
    void highlight(boolean focused) {
        highlighted = focused;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        paint.setColor(highlighted ? 0x40000000 : 0x55ffffff);
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        paint.setColor(highlighted ? BG : MINT);
        canvas.drawRect(0, 0, getWidth() * percent / 100f, getHeight(), paint);
    }
}
