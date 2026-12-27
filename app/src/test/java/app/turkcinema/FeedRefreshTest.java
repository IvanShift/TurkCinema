package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.ArrayDeque;
import java.util.Queue;
import org.junit.Test;
import static org.junit.Assert.*;

public class FeedRefreshTest {
    @Test public void repeatedPreviewRequestsWaitForTheRemoteToSettle() {
        Queue<Runnable> ui = new ArrayDeque<>();
        int[] state = {0, 0};
        FeedRefresh art = new FeedRefresh(ui::add, ui::remove, () -> state[1] = state[0]);
        art.afterIdle();
        ui.add(() -> state[0] = 3);
        art.afterIdle();
        assertEquals(2, ui.size());
        ui.remove().run();
        assertEquals(0, state[1]);
        ui.remove().run();
        assertEquals(3, state[1]);
    }

    @Test public void rendersCurrentStateOncePerBurstWithoutWaitingForSlowSites() {
        Queue<Runnable> ui = new ArrayDeque<>();
        int[] state = {0, 0};
        FeedRefresh refresh = new FeedRefresh(ui::add, ui::remove, () -> state[1] = state[0]);
        for (int i = 1; i <= 7; i++) {
            state[0] = i;
            refresh.request();
        }
        assertEquals(1, ui.size());
        ui.remove().run();
        assertEquals(7, state[1]);
        state[0] = 8;
        refresh.request();
        ui.remove().run();
        assertEquals(8, state[1]);
    }

    @Test public void cancelAndImmediateRenderDoNotLeavePendingWorkAcrossSearches() {
        Queue<Runnable> ui = new ArrayDeque<>();
        int[] calls = {0};
        FeedRefresh refresh = new FeedRefresh(ui::add, ui::remove, () -> calls[0]++);
        refresh.request();
        refresh.cancel();
        assertTrue(ui.isEmpty());
        assertEquals(0, calls[0]);
        refresh.request();
        refresh.now();
        assertTrue(ui.isEmpty());
        assertEquals(1, calls[0]);
        refresh.request();
        assertEquals(1, ui.size());
    }

    @Test public void stableKeysSurviveSlugAndMirrorChangesWithoutReusingStaleCards() {
        Show first = show("https://www.example.test/41-old-name.html?x=1#info");
        Show newer = show("https://example.test/41-new-title.html");
        assertEquals("example.test:41", first.id());
        assertSame(first.id(), first.id());
        assertEquals(first.id(), newer.id());
        assertNotEquals(first, newer);
        assertEquals("example.test:https://example.test/some-path", show(
                "https://www.example.test/some-path#header?x=2").id());
    }

    private Show show(String url) {
        return new Show("example.test", url, "Title", "", "", "", "");
    }
}
