package app.turkcinema;

import app.turkcinema.Models.Show;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import static app.turkcinema.PosterStyle.*;
import static org.junit.Assert.*;

public class PosterRowsTest {
    private List<Show> feed(String shapes) {
        List<Show> result = new ArrayList<>();
        for (int i = 0; i < shapes.length(); i++)
            result.add(ModelTest.show(shapes.charAt(i) == 'W' ? "wide.test" : "tall.test", i + "-title.html"));
        return result;
    }

    private PosterRows rows(List<Show> items, PosterStyle mode) {
        return new PosterRows(items, s -> s.source.equals("wide.test"), mode, 894, 1f);
    }

    @Test public void mixedFillsTheRowBeforeAWidePosterAndLeavesTheLastRowShort() {
        PosterRows plan = rows(feed("PWPPPW"), MIXED);
        assertEquals(2, plan.rows.size());
        List<PosterRows.Cell> first = plan.rows.get(0).cells;
        assertEquals(5, first.size());
        assertEquals(first.get(0).width * 2 + 9, first.get(1).width, 2);
        assertEquals(894, first.get(4).left + first.get(4).width);
        assertTrue(plan.rows.get(1).cells.get(0).width < 270);
        assertEquals(6, rows(feed("PWPPPW"), DENSE).rows.get(0).cells.size());
    }

    @Test public void separateAlternatesRowsAndKeepsRelativeOrderWithinEachShape() {
        List<Show> items = feed("PWPPPWPPPWPPW");
        PosterRows plan = rows(items, SEPARATE);
        assertEquals(4, plan.rows.size());
        assertSame(items.get(1), plan.at(0, 0).show);
        assertSame(items.get(0), plan.at(1, 0).show);
        assertSame(items.get(12), plan.at(2, 0).show);
        assertSame(items.get(10), plan.at(3, 0).show);
        assertEquals(3, plan.rows.get(0).cells.size());
        assertEquals(7, plan.rows.get(1).cells.size());
    }

    @Test public void uniformWidthEnlargesOnlyTheLandscapeCaption() {
        PosterRows plan = rows(feed("WPPPPPP"), UNIFORM);
        assertTrue(plan.at(0, 0).expanded);
        assertFalse(plan.at(0, 893).expanded);
        assertEquals(plan.at(0, 0).width, plan.at(0, 893).width, 1);
        assertEquals(6, plan.rows.get(0).cells.size());
    }

    @Test public void verticalMovementKeepsAnAnchorAcrossSpansAndRefreshFindsTheSameShow() {
        List<Show> items = feed("PPPPPPPWPPPPP");
        PosterRows plan = rows(items, MIXED);
        int anchor = plan.rows.get(0).cells.get(1).center();
        assertSame(items.get(7), plan.at(1, anchor).show);
        assertSame(items.get(1), plan.at(0, anchor).show);
        PosterRows reordered = rows(items, SEPARATE);
        PosterRows.Cell restored = reordered.find(items.get(1).id());
        assertEquals(1, restored.row);
        assertSame(items.get(1), reordered.at(restored.row, restored.center()).show);
        assertNull(plan.find("removed"));
        assertNull(plan.at(-1, 0));
        assertNull(plan.at(2, 0));
    }

    @Test public void everyStyleFitsItsBoundsAndUsesTheOriginalLargeCardWidths() {
        for (PosterStyle mode : PosterStyle.values()) {
            int columns = mode == DENSE ? 8 : mode == UNIFORM ? 6 : 7;
            assertEquals(columns, rows(feed("PPPPPPPPPP"), mode).rows.get(0).cells.size());
            for (String shapes : new String[]{"", "P", "W", "WWWWWWWWWWW", "PPPPPPPPPPPPP", "PWPPPWPPWPWPPPW"}) {
                List<Show> items = feed(shapes);
                PosterRows plan = rows(items, mode);
                List<Show> result = plan.rows.stream().flatMap(r -> r.cells.stream())
                        .map(c -> c.show).collect(Collectors.toList());
                if (mode == SEPARATE) {
                    assertEquals(items.size(), result.size());
                    assertTrue(result.containsAll(items));
                } else assertEquals(items, result);
                for (PosterRows.Row row : plan.rows) {
                    int end = -9;
                    for (PosterRows.Cell cell : row.cells) {
                        assertEquals(end + 9, cell.left);
                        assertTrue(cell.width > 0);
                        end = cell.left + cell.width;
                    }
                    assertTrue(end <= 894);
                }
            }
        }
    }

    @Test public void captionOnlyUpdatesKeepTheOriginalGeometryUntilTheNextLayout() {
        List<Show> items = feed("WPP");
        PosterRows layout = rows(items, MIXED);
        assertTrue(layout.matches(new ArrayList<>(items), MIXED, 894));
        assertFalse(layout.matches(items, DENSE, 894));
        assertFalse(layout.matches(items, MIXED, 1214));
        assertFalse(layout.matches(feed("WPP"), MIXED, 894));
    }

    @Test public void incomingMetadataCanRefreshAttachedCardsWithoutMovingFocus() {
        List<Show> items = feed("PWPPP");
        PosterRows layout = rows(items, MIXED);
        List<Show> updated = feed("PWPPP");
        Show first = updated.get(0);
        updated.set(0, new Show(first.source, first.url, "Revised", "new.jpg", "", "2024", ""));
        assertTrue(rows(updated, MIXED).canPatch(layout));
        assertFalse(rows(updated, UNIFORM).canPatch(layout));
        assertFalse(new PosterRows(updated, ignored -> false, MIXED, 894, 1f).canPatch(layout));
        java.util.Collections.swap(updated, 0, 2);
        assertFalse(rows(updated, MIXED).canPatch(layout));
        assertFalse(rows(feed("PWPP"), MIXED).canPatch(layout));
    }

    @Test public void eachShapeIsReadOnceAndLateImageResultsOnlyAffectANewPlan() {
        List<Show> items = feed("PPPPPPPPPP");
        AtomicInteger count = new AtomicInteger();
        PosterStyle style = MIXED;
        PosterRows first = new PosterRows(items, s -> count.incrementAndGet() > items.size(), style, 1788, 2f);
        assertEquals(items.size(), count.get());
        PosterRows next = new PosterRows(items, s -> true, style, 1788, 2f);
        assertEquals(7, first.rows.get(0).cells.size());
        assertEquals(3, next.rows.get(0).cells.size());
    }
}
