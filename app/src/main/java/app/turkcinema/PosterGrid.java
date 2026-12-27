package app.turkcinema;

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
final class PosterGrid extends GridView {
    private final TvActivity host;
    private final TvUi ui;
    private final Cards cards = new Cards();
    private final Consumer<Show> highlight, open, remove;
    private PosterRows plan;
    private ShowGroups groups;
    private int anchor;
    private boolean history;
    private boolean scrolling;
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
                scrolling = state != SCROLL_STATE_IDLE;
                schedulePrefetch();
            }

            @Override public void onScroll(AbsListView view, int first, int visible, int total) {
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
        if (!scrolling && isShown() && hasWindowFocus()) postDelayed(prefetch, 450);
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        schedulePrefetch();
    }

    private void loadNextRow() {
        int next = getLastVisiblePosition() + 1;
        if (!isShown() || !hasWindowFocus() || plan == null || next <= 0 || next >= plan.rows.size()) return;
        for (Cell cell : plan.rows.get(next).cells) host.app.posters.prefetch(cell.show);
    }

    Show selectedShow() {
        Cell cell = plan == null ? null : plan.at(getSelectedItemPosition(), anchor);
        return cell == null ? null : cell.show;
    }

    private void refreshFocus() {
        if (plan == null) return;
        Cell selected = hasFocus() ? plan.at(getSelectedItemPosition(), anchor) : null;
        for (int i = 0; i < getChildCount(); i++) {
            LinearLayout row = (LinearLayout) getChildAt(i);
            for (int j = 0; j < row.getChildCount(); j++) {
                PosterCard card = (PosterCard) row.getChildAt(j);
                card.highlight(selected != null && card.getTag() == selected);
            }
        }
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

    void updateGroups(ShowGroups groups, boolean history, boolean reset) {
        this.groups = groups;
        update(groups.posters(), history, reset);
    }

    void update(List<Show> shows, boolean history, boolean reset) {
        int pos = reset ? 0 : TvUi.cursor(this);
        int offset = reset ? 0 : TvUi.offset(this);
        Cell old = reset || plan == null ? null : plan.at(pos, anchor);
        this.history = history;
        PosterStyle style = host.library.posterStyle();
        int width = contentWidth();
        boolean reuse = !reset && plan != null && plan.matches(shows, style, width);
        if (!reuse) plan = new PosterRows(shows, host.app.posters::wide, style,
                width, getResources().getDisplayMetrics().density);
        Cell kept = old == null || reuse ? old : plan.find(old.show.id());
        if (reset) anchor = 0;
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

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            LinearLayout line = recycled == null ? ui.row() : (LinearLayout) recycled;
            Row row = getItem(position);
            // Keep a full focused card on screen even when new episodes take up a toolbar row.
            int caption = ui.dp(ui.simple ? 80 : 54);
            int available = getHeight() - getPaddingTop() - getPaddingBottom() - caption;
            int art = Math.min(row.artHeight, available > 0 ? available : row.artHeight);
            // GridView marks the first measured row for attachment in its layout params.
            // Replacing them on reuse leaves that row drawn but detached on Android 9.
            int height = art + caption;
            if (recycled == null) line.setLayoutParams(new AbsListView.LayoutParams(FILL, height));
            else line.getLayoutParams().height = height;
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
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(cell.width, FILL);
                if (i > 0) params.leftMargin = plan.gap;
                card.setLayoutParams(params);
                int imageHeight = Math.min(art - ui.dp(4), plan.imageHeight(cell.width, true));
                card.bind(cell.show, history, cell.expanded, imageHeight, groups);
                card.highlight(cell == focus);
            }
            for (int i = row.cells.size(); i < line.getChildCount(); i++)
                line.getChildAt(i).setVisibility(GONE);
            return line;
        }
    }
}
