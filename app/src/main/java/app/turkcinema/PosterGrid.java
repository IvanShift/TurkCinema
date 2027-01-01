package app.turkcinema;

import android.annotation.SuppressLint;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.LinearLayout;

import app.turkcinema.Models.Show;
import app.turkcinema.PosterRows.Cell;
import app.turkcinema.PosterRows.Row;
import java.util.List;
import java.util.function.Consumer;
import static app.turkcinema.TvUi.FILL;

/** GridView recycles and scrolls whole rows. The horizontal anchor selects one card per row. */
@SuppressLint("ViewConstructor") // MainActivity injects the navigation callbacks, no XML inflation.
final class PosterGrid extends GridView {
    private final TvActivity host;
    private final TvUi ui;
    private final Cards cards = new Cards();
    private final Consumer<Show> highlight, open, remove;
    private PosterRows plan;
    private ShowGroups groups, arrivals;
    private int anchor;
    private boolean history;
    private boolean scrolling, backwards;
    private int priorFirst, priorTop;
    private final Runnable prefetch = this::loadNextRow;

    PosterGrid(TvActivity host, Consumer<Show> highlight, Consumer<Show> open, Consumer<Show> remove) {
        super(host);
        this.host = host;
        this.ui = host.ui;
        this.highlight = highlight;
        this.open = open;
        this.remove = remove;
        setNumColumns(1);
        setVerticalSpacing(ui.dp(10));
        setPadding(ui.dp(33), ui.dp(5), ui.dp(33), ui.dp(20));
        setClipToPadding(false);
        setGravity(Gravity.START);
        setVerticalScrollBarEnabled(false);
        setSelector(android.R.color.transparent);
        setAdapter(cards);
        setOnScrollListener(new OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {
                if (!scrolling && state != SCROLL_STATE_IDLE) host.app.posters.cancelPrefetch();
                scrolling = state != SCROLL_STATE_IDLE;
                schedulePrefetch();
            }

            @Override public void onScroll(AbsListView view, int first, int visible, int total) {
                int top = TvUi.offset(PosterGrid.this);
                if (first != priorFirst || top != priorTop) {
                    backwards = first < priorFirst || first == priorFirst && top > priorTop;
                    priorFirst = first;
                    priorTop = top;
                }
                schedulePrefetch();
            }
        });
        setOnFocusChangeListener((v, focused) -> refreshFocus());
        setOnItemSelectedListener(new OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) { refreshFocus(); }
            @Override public void onNothingSelected(AdapterView<?> parent) { refreshFocus(); }
        });
    }

    // Wait for the feed and focus to settle. Visible posters get first use of the queue.
    void schedulePrefetch() {
        removeCallbacks(prefetch);
        if (!host.app.lightweight() && !scrolling && isShown() && hasWindowFocus()) postDelayed(prefetch, 450);
    }

    /** A trim event can arrive while the user is still navigating this list. */
    void refreshPerformance() {
        schedulePrefetch();
        if (host.app.lightweight()) host.app.posters.cancelPrefetch();
        forEachCard(PosterCard::refreshPerformance);
    }

    private void forEachCard(Consumer<PosterCard> action) {
        for (int i = 0; i < getChildCount(); i++) {
            LinearLayout row = (LinearLayout) getChildAt(i);
            for (int j = 0; j < row.getChildCount(); j++)
                action.accept((PosterCard) row.getChildAt(j));
        }
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        schedulePrefetch();
    }

    private void loadNextRow() {
        if (host.app.lightweight() || !isShown() || !hasWindowFocus() || plan == null || getChildCount() == 0) return;
        int next = backwards ? getFirstVisiblePosition() - 1 : getLastVisiblePosition() + 1;
        if (next < 0 || next >= plan.rows.size()) return;
        Row row = plan.rows.get(next);
        for (Cell cell : row.cells) host.app.posters.prefetch(groups.artwork(cell.show), cell.width, row.artHeight);
    }

    Show selectedShow() {
        Cell cell = plan == null ? null : plan.at(getSelectedItemPosition(), anchor);
        return cell == null ? null : cell.show;
    }

    private void refreshFocus() {
        if (plan == null) return;
        Cell selected = hasFocus() ? plan.at(getSelectedItemPosition(), anchor) : null;
        forEachCard(card -> card.highlight(selected != null && card.getTag() == selected));
        if (selected != null) highlight.accept(selected.show);
    }

    @Override public boolean onKeyDown(int key, KeyEvent event) {
        if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT) {
            Cell cell = plan == null ? null : plan.at(getSelectedItemPosition(), anchor);
            if (cell == null) return super.onKeyDown(key, event);
            List<Cell> cells = plan.rows.get(cell.row).cells;
            int next = cells.indexOf(cell) + (key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            if (next >= 0 && next < cells.size()) {
                anchor = cells.get(next).center();
                refreshFocus();
            }
            return true;
        }
        return super.onKeyDown(key, event);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w > 0 && plan != null && plan.width != contentWidth() && !plan.entries.isEmpty())
            post(() -> update(plan.entries, history, false));
    }

    private int contentWidth() {
        int width = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        return width - getPaddingLeft() - getPaddingRight();
    }

    void updateGroups(ShowGroups groups, ShowGroups arrivals, boolean history, boolean reset) {
        this.groups = groups;
        this.arrivals = arrivals;
        update(groups.posters(), history, reset);
    }

    void update(List<Show> shows, boolean history, boolean reset) {
        int pos = reset ? 0 : TvUi.cursor(this);
        int offset = reset ? 0 : TvUi.offset(this);
        Cell old = reset || plan == null ? null : plan.at(pos, anchor);
        PosterRows previous = plan;
        this.history = history;
        PosterStyle style = host.library.posterStyle();
        int width = contentWidth();
        boolean reuse = !reset && plan != null && plan.matches(shows, style, width);
        if (!reuse) plan = new PosterRows(shows, item -> host.app.posters.wide(groups.artwork(item)), style,
                width, getResources().getDisplayMetrics().density);
        if (old != null && plan.canPatch(previous) && cards.refreshVisible(previous)) {
            highlight.accept(plan.at(pos, anchor).show);
            return;
        }
        Cell kept = old == null || reuse ? old : plan.find(old.show.id());
        if (reset) {
            anchor = 0;
            backwards = false;
        }
        if (kept != null) {
            pos = kept.row;
            if (plan.at(pos, anchor) != kept) anchor = kept.center();
        }
        cards.notifyDataSetChanged();
        if (shows.isEmpty()) return;
        pos = Math.max(0, Math.min(cards.getCount() - 1, pos));
        TvUi.restore(this, pos, offset);
        highlight.accept(plan.at(pos, anchor).show);
    }

    private final class Cards extends BaseAdapter {
        @Override public int getCount() { return plan == null ? 0 : plan.rows.size(); }
        @Override public Row getItem(int pos) { return plan.rows.get(pos); }
        @Override public long getItemId(int pos) { return pos; }

        /** Preserve the current scroll offset. Recycled rows bind against the new plan on demand. */
        boolean refreshVisible(PosterRows previous) {
            int first = getFirstVisiblePosition(), count = getChildCount();
            if (count == 0 || first < 0 || first + count > getCount()) return false;
            // A second result may arrive before Android has laid out an earlier dataset change.
            for (int i = 0; i < count; i++)
                if (getChildAt(i).getTag() != previous.rows.get(first + i)) return false;
            for (int i = 0; i < count; i++)
                bind((LinearLayout) getChildAt(i), getItem(first + i), false);
            return true;
        }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            LinearLayout line = recycled == null ? ui.row() : (LinearLayout) recycled;
            bind(line, getItem(position), true);
            return line;
        }

        private void bind(LinearLayout line, Row row, boolean layout) {
            line.setTag(row);
            // Keep a full focused card on screen even when new episodes take up a toolbar row.
            int caption = ui.dp(ui.simple ? 80 : 54);
            int available = getHeight() - getPaddingTop() - getPaddingBottom() - caption;
            int art = Math.min(row.artHeight, available > 0 ? available : row.artHeight);
            // GridView marks the first measured row for attachment in its layout params.
            // Replacing them on reuse leaves that row drawn but detached on Android 9.
            int height = art + caption;
            if (line.getLayoutParams() == null) line.setLayoutParams(new AbsListView.LayoutParams(FILL, height));
            else if (layout) line.getLayoutParams().height = height;
            Cell focus = hasFocus() ? plan.at(getSelectedItemPosition(), anchor) : null;
            for (int i = 0; i < row.cells.size(); i++) {
                Cell cell = row.cells.get(i);
                PosterCard card = (PosterCard) line.getChildAt(i);
                if (card == null) {
                    card = new PosterCard(host);
                    card.setOnClickListener(v -> open.accept(((Cell) v.getTag()).show));
                    card.setOnLongClickListener(v -> {
                        if (!history) return false;
                        remove.accept(((Cell) v.getTag()).show);
                        return true;
                    });
                    line.addView(card);
                }
                card.setTag(cell);
                card.setLongClickable(history);
                card.setVisibility(VISIBLE);
                if (layout) {
                    LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) card.getLayoutParams();
                    int gap = i > 0 ? plan.gap : 0;
                    if (params.width != cell.width || params.height != FILL || params.leftMargin != gap) {
                        params.width = cell.width;
                        params.height = FILL;
                        params.leftMargin = gap;
                        card.setLayoutParams(params);
                    }
                }
                int imageHeight = Math.min(art - ui.dp(4), plan.imageHeight(cell.width, true));
                card.bind(cell.show, history, cell.expanded, imageHeight, groups, arrivals);
                card.highlight(cell == focus);
            }
            for (int i = row.cells.size(); i < line.getChildCount(); i++)
                ((PosterCard) line.getChildAt(i)).hide();
        }
    }
}
