package app.turkcinema;

import android.graphics.Rect;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import app.turkcinema.HomeLayout.Row;
import app.turkcinema.Models.Show;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import static app.turkcinema.TvUi.FILL;
import static app.turkcinema.TvUi.WRAP;

/** A bounded home panel. A short TV screen can scroll the shelves separately from the grid. */
final class HomeShelves {
    final ScrollView view;
    private final LinearLayout stack;
    private final TvActivity host;
    private final BiConsumer<Row, Show> open;
    private final BiConsumer<Row, Show> highlight;
    private final Consumer<Show> menu;
    private final List<EpisodeRow> rows = new ArrayList<>();
    private boolean dirty = true;
    private int count;
    private boolean continuing;
    private final EnumMap<Row, ShowGroups> groups = new EnumMap<>(Row.class);

    ShowGroups groups(Row row) { return groups.get(row); }

    HomeShelves(TvActivity host, BiConsumer<Row, Show> open, BiConsumer<Row, Show> highlight, Consumer<Show> menu) {
        this.host = host;
        this.open = open;
        this.highlight = highlight;
        this.menu = menu;
        stack = host.ui.column();
        // Shelves differ in height, so the top one can be cut. ScrollView also keeps the focus clear of
        // a bottom fade, which would cut a shelf that fits.
        view = new ScrollView(host) {
            @Override protected float getBottomFadingEdgeStrength() { return 0; }

            @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect card) {
                int below = card.bottom - getScrollY() - getHeight();
                return below > 0 ? below : Math.max(-getScrollY(),
                        Math.min(0, card.top - getVerticalFadingEdgeLength() - getScrollY()));
            }
        };
        view.setVerticalFadingEdgeEnabled(true);
        view.setFadingEdgeLength(host.ui.dp(26));
        view.setVerticalScrollBarEnabled(false);
        view.setFocusable(false);
        view.setVisibility(View.GONE);
        view.addView(stack, FILL, WRAP);
    }

    void invalidate() { dirty = true; }

    void configure(HomeLayout layout) {
        rows.clear();
        groups.clear();
        stack.removeAllViews();
        for (Row kind : layout.visible()) {
            EpisodeRow row = new EpisodeRow(host, kind, show -> open.accept(kind, show),
                    show -> highlight.accept(kind, show), menu);
            rows.add(row);
            stack.addView(row.view, FILL, row.height());
        }
        view.scrollTo(0, 0);
        invalidate();
    }

    int update(boolean home, ShowGroups arrivals) {
        if (!home) {
            view.setVisibility(View.GONE);
            return 0;
        }
        if (dirty) {
            dirty = false;
            List<Show> watching = host.library.continuing();
            List<Show> favorites = host.library.favorites();
            count = 0;
            continuing = !watching.isEmpty();
            // Fit whole shelves on short TVs. The focused row scrolls into this viewport.
            int available = host.getResources().getDisplayMetrics().heightPixels - host.ui.dp(394);
            int height = 0;
            boolean full = false;
            for (EpisodeRow row : rows) {
                List<Show> visible = row.kind == Row.CONTINUE ? watching : favorites;
                // Simple mode can reopen a finished show's last site from either Favorites entry point.
                List<Show> ranked = row.kind == Row.FAVORITES && host.ui.simple && !visible.isEmpty()
                        ? host.library.history() : watching;
                ShowGroups grouped = row.kind == Row.NEW ? arrivals
                        : ShowGroups.of(visible, ranked, favorites, null);
                groups.put(row.kind, grouped);
                row.update(grouped);
                if (row.isVisible()) {
                    full |= count > 0 && height + row.height() > available;
                    if (!full) height += row.height();
                    count++;
                    if (row.kind == Row.CONTINUE) continuing = false;
                }
            }
            view.getLayoutParams().height = height;
        }
        view.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        return count;
    }

    boolean showContinueButton() { return continuing; }

    void inputChanged() {
        for (EpisodeRow row : rows) row.inputChanged();
    }

    Show focusedContinuation() {
        for (EpisodeRow row : rows)
            if (row.kind == Row.CONTINUE && row.view.hasFocus()) return row.selected();
        return null;
    }

    /** Right on the last card must stay on the shelf instead of jumping to a control below it. */
    boolean atEnd() {
        for (EpisodeRow row : rows) if (row.atEnd()) return true;
        return false;
    }

    /** Use each row's own cursor when crossing shelves with the remote. */
    boolean move(int step) {
        if (view.getVisibility() != View.VISIBLE) return false;
        int start = step > 0 ? -1 : rows.size();
        for (int i = 0; i < rows.size(); i++)
            if (rows.get(i).view.hasFocus()) start = i;
        for (int i = start + step; i >= 0 && i < rows.size(); i += step)
            if (rows.get(i).focus()) return true;
        return false;
    }

    boolean focusContinue() {
        for (EpisodeRow row : rows)
            if (row.kind == Row.CONTINUE) return row.focus();
        return false;
    }
}
