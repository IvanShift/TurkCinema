package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import static app.turkcinema.PosterStyle.*;

/** A snapshot of the layout. Image callbacks can never move an item under the remote. */
final class PosterRows {
    static final class Cell {
        final Show show;
        final int row, left, width;
        final boolean expanded;

        Cell(Show show, int row, int left, int width, boolean expanded) {
            this.show = show;
            this.row = row;
            this.left = left;
            this.width = width;
            this.expanded = expanded;
        }

        int center() { return left + width / 2; }
    }

    static final class Row {
        final List<Cell> cells = new ArrayList<>();
        final int artHeight;

        Row(int artHeight) { this.artHeight = artHeight; }
    }

    private static final class Item {
        final Show show;
        final boolean wide;

        Item(Show show, boolean wide) {
            this.show = show;
            this.wide = wide;
        }
    }

    final List<Row> rows = new ArrayList<>();
    final List<Show> entries;
    final int width, gap;
    private final float density;
    private final PosterStyle mode;

    PosterRows(List<Show> shows, Predicate<Show> wide, PosterStyle style, int width, float density) {
        this.width = width;
        this.density = density;
        gap = dp(9);
        mode = style;
        entries = new ArrayList<>(shows);
        // Reference viewport: a 960 dp TV with 33 dp margins. Scale columns for tablets.
        int columns = Math.max(2, Math.round(width * mode.slots / (894f * density)));
        List<Item> items = new ArrayList<>(), landscape = new ArrayList<>();
        for (Show show : shows) {
            Item item = new Item(show, wide.test(show));
            (mode == SEPARATE && item.wide ? landscape : items).add(item);
        }
        if (mode == SEPARATE) {
            int perRow = columns / 2;
            for (int p = 0, w = 0; p < items.size() || w < landscape.size(); p += columns, w += perRow) {
                group(landscape, w, perRow);
                group(items, p, columns);
            }
        } else {
            int start = 0, used = 0;
            for (int i = 0; i < items.size(); i++) {
                int span = span(items.get(i));
                if (used + span > columns) {
                    // Share the spare slot if a wide card would straddle two rows.
                    add(items.subList(start, i), used);
                    start = i;
                    used = 0;
                }
                used += span;
            }
            if (used > 0) add(items.subList(start, items.size()), columns);
        }
    }

    /** Badge and progress refreshes reuse the snapshot until the feed or layout changes. */
    boolean matches(List<Show> shows, PosterStyle style, int availableWidth) {
        return width == availableWidth && mode == style && entries.equals(shows);
    }

    /** Metadata can be newer while the order and dimensions of every attached row stay valid. */
    boolean canPatch(PosterRows previous) {
        if (this == previous) return true;
        if (previous == null || width != previous.width || mode != previous.mode
                || gap != previous.gap || rows.size() != previous.rows.size()) return false;
        for (int i = 0; i < rows.size(); i++) {
            Row before = previous.rows.get(i), after = rows.get(i);
            if (before.artHeight != after.artHeight || before.cells.size() != after.cells.size()) return false;
            for (int j = 0; j < after.cells.size(); j++) {
                Cell a = before.cells.get(j), b = after.cells.get(j);
                if (a.width != b.width || a.expanded != b.expanded || !a.show.id().equals(b.show.id()))
                    return false;
            }
        }
        return true;
    }

    private void group(List<Item> items, int start, int count) {
        if (start < items.size()) add(items.subList(start, Math.min(items.size(), start + count)), count);
    }

    private int dp(int value) { return Math.round(value * density); }

    private int span(Item item) {
        return item.wide && (mode == MIXED || mode == DENSE) ? 2 : 1;
    }

    int imageHeight(float cardWidth, boolean landscape) {
        return Math.round((cardWidth - dp(8)) * (landscape ? 0.69f : 1.47f));
    }

    private void add(List<Item> items, int slots) {
        float pitch = (width + gap) / (float) slots;
        boolean wideRow = mode == SEPARATE && items.get(0).wide;
        int height = imageHeight(pitch - gap, wideRow);
        Row row = new Row(Math.min(dp(mode == UNIFORM ? 166 : 194), height));
        int slot = 0;
        for (Item item : items) {
            int left = Math.round(slot * pitch);
            slot += span(item);
            int cellWidth = Math.round(slot * pitch) - left - gap;
            row.cells.add(new Cell(item.show, rows.size(), left, cellWidth, mode == UNIFORM && item.wide));
        }
        rows.add(row);
    }

    /** Preserve the horizontal anchor across wide or incomplete rows. */
    Cell at(int row, int x) {
        if (row < 0 || row >= rows.size()) return null;
        List<Cell> cells = rows.get(row).cells;
        for (Cell cell : cells) if (x < cell.left + cell.width + gap / 2) return cell;
        return cells.get(cells.size() - 1);
    }

    Cell find(String id) {
        for (Row row : rows)
            for (Cell cell : row.cells)
                if (cell.show.id().equals(id)) return cell;
        return null;
    }
}
