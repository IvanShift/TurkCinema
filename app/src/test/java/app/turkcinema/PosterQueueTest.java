package app.turkcinema;

import org.junit.Test;
import static org.junit.Assert.*;

public class PosterQueueTest {
    private final PosterQueue<Object> queue = new PosterQueue<>();
    private final Object card = new Object(), hero = new Object();

    private void request(String key, Object view) {
        queue.request(key, "source", 0, 256, view, false);
    }

    @Test public void selectedThenVisibleBeforeNextRow() {
        request("next", null);
        request("first", card);
        request("selected", hero);
        queue.prioritize("selected", hero);
        assertEquals("selected", queue.take().url);
        assertEquals("first", queue.take().url);
        assertEquals("next", queue.take().url);
    }

    @Test public void sharesOneFetchAndUpgradesSizeForAnIncomingPreview() {
        request("shared", null);
        PosterQueue.Job<Object> job = queue.take();
        request("shared", card);
        request("shared", card);
        queue.request("shared", "source", 0, 896, hero, true);
        assertNull(queue.take());
        assertEquals(896, job.edge);
        assertEquals(2, job.views.size());
        queue.detach("shared", card);
        assertFalse(job.cancelled);
        assertTrue(queue.finish(job));
        assertEquals(1, job.views.size());
        assertTrue(job.views.contains(hero));
    }

    @Test public void clearingTheCacheKeepsEveryCardWaitingForTheSameArtwork() {
        queue.request("shared", "source", 0, 896, hero, false);
        PosterQueue.Job<Object> stale = queue.take();
        queue.request("shared", "source", 1, 256, card, false);
        assertTrue(stale.cancelled);
        assertFalse(queue.finish(stale));
        PosterQueue.Job<Object> fresh = queue.take();
        assertEquals(1, fresh.generation);
        assertEquals(2, fresh.views.size());
        assertEquals(896, fresh.edge);
        queue.cancelPrefetch();
        assertFalse(fresh.cancelled);
    }

    @Test public void aFullQueueDoesNotDropCardsWhenAPrefetchReplacesTheirArtwork() {
        queue.request("shared", "source", 0, 256, hero, false);
        for (int i = 0; i < 14; i++) queue.request("url" + i, "source", 1, 256, new Object(), false);
        queue.request("shared", "source", 1, 256, null, false);
        boolean kept = false;
        for (PosterQueue.Job<Object> job; (job = queue.take()) != null; queue.finish(job))
            kept |= job.url.equals("shared") && job.generation == 1 && job.views.contains(hero);
        assertTrue(kept);
    }

    @Test public void releasedViewsStopQueuedAndActiveWorkWithoutCancellingAnotherConsumer() {
        request("a", card);
        request("a", hero);
        var active = queue.take();
        int[] stopped = {0};
        active.onCancel(() -> stopped[0]++);
        queue.detach("a", hero);
        assertEquals(0, stopped[0]);
        request("waiting", hero);
        queue.detach("waiting", hero);
        assertNull(queue.take());
        queue.detach("a", card);
        assertEquals(1, stopped[0]);
        request("a", hero);
        assertFalse(queue.finish(active));
        assertEquals("a", queue.take().url);
    }

    @Test public void cancellingBeforeConnectAlsoStopsTheLateCallAndFreesTheSlot() {
        request("a", card);
        var active = queue.take();
        queue.detach("a", card);
        int[] stops = {0};
        active.onCancel(() -> stops[0]++);
        assertEquals(1, stops[0]);
        assertFalse(queue.finish(active));
    }

    @Test public void aCachedSelectionRestoresFifoForOtherViews() {
        request("first", hero);
        request("later", card);
        queue.prioritize("later", card);
        queue.prioritize("already cached", new Object());
        assertEquals("first", queue.take().url);
    }

    @Test public void stoppingPrefetchPreservesAVisibleUpgrade() {
        request("a", null);
        var active = queue.take();
        request("a", hero);
        queue.cancelPrefetch();
        assertFalse(active.cancelled);
        assertTrue(queue.finish(active));
    }

    @Test public void cacheClearCannotLetAnOlderResultReplaceNewerWork() {
        request("a", card);
        var old = queue.take();
        queue.request("a", "source", 1, 320, hero, false);
        assertFalse(queue.finish(old));
        assertEquals(1, queue.take().generation);
    }

    @Test public void speculativeWorkCannotOccupyAllWorkersOrOutliveDisabledPrefetch() {
        for (int i = 0; i < 100; i++) request("next" + i, null);
        assertTrue(queue.size() <= 12);
        var prefetch = queue.take();
        assertNotNull(prefetch);
        assertNull(queue.take());
        request("visible", card);
        var first = queue.take();
        assertEquals("visible", first.url);
        queue.cancelPrefetch();
        assertTrue(prefetch.cancelled);
        assertFalse(first.cancelled);
        assertEquals(1, queue.size());
    }

    @Test public void boundsTheNumberOfOutstandingTasks() {
        for (int i = 0; i < 1000; i++) request("queued" + i, card);
        assertTrue(queue.size() <= 128);
        for (int i = 0; i < 4; i++) assertNotNull(queue.take());
        assertNull(queue.take());
    }

    @Test public void lightweightModeCancelsSpeculationAndTemporarilyLimitsDecoding() {
        request("next", null);
        var speculative = queue.take();
        request("waiting", null);
        queue.performance(true, true);
        assertTrue(speculative.cancelled);
        assertFalse(queue.finish(speculative));
        request("ignored", null);
        assertEquals(0, queue.size());
        for (int i = 0; i < 4; i++) request("visible" + i, card);
        assertNotNull(queue.take());
        assertNotNull(queue.take());
        assertNull(queue.take());
        queue.performance(false, true);
        assertNotNull(queue.take());
        assertNotNull(queue.take());
    }

    @Test public void performanceChangesRespectTheManualPrefetchPreference() {
        queue.performance(true, true);
        request("ignored", null);
        assertNull(queue.take());
        queue.performance(false, false);
        request("disabled", null);
        assertNull(queue.take());
        queue.performance(false, true);
        request("enabled", null);
        assertEquals("enabled", queue.take().url);
    }

    @Test public void memoryPressureDoesNotRefillFromOldResultsOrAbandonVisibleViews() {
        request("old", card);
        var active = queue.take();
        request("queued", hero);
        request("next", null);
        queue.trim();
        assertEquals(2, queue.size());
        assertFalse(active.retain);
        assertTrue(queue.finish(active));
        var queued = queue.take();
        assertFalse(queued.retain);
        assertTrue(queue.finish(queued));
        request("new", hero);
        assertTrue(queue.take().retain);
    }
}
