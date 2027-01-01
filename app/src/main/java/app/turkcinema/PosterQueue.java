package app.turkcinema;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Main-thread scheduling. A recycled view releases its claim, not other views of the same URL. */
final class PosterQueue<T> {
    static final int WORKERS = 4;
    private static final int LIMIT = 128, PREFETCH_LIMIT = 12;

    static final class Job<T> {
        final String url, source;
        final int generation;
        final Set<T> views = Collections.newSetFromMap(new WeakHashMap<>());
        private boolean running, prefetch;
        private Runnable cancel;
        volatile boolean cancelled;
        volatile int edge;
        boolean retain = true;

        private Job(String url, String source, int generation, boolean prefetch) {
            this.url = url;
            this.source = source;
            this.generation = generation;
            this.prefetch = prefetch;
        }

        // Cancellation can race the worker opening a connection after a disk miss.
        synchronized void onCancel(Runnable action) {
            if (cancelled) action.run();
            else cancel = action;
        }

        private synchronized void stop() {
            cancelled = true;
            if (cancel != null) cancel.run();
        }
    }

    private final Map<String, Job<T>> jobs = new LinkedHashMap<>();
    private Job<T> selected;
    private int running;
    private int workers = WORKERS;
    private boolean prefetchEnabled = true;

    int size() { return jobs.size(); }

    void performance(boolean lightweight, boolean allowPrefetch) {
        // Let visible work finish. Only new dispatches use the adjusted concurrency limit.
        workers = lightweight ? 2 : WORKERS;
        prefetchEnabled = !lightweight && allowPrefetch;
        if (!prefetchEnabled) cancelPrefetch();
    }

    boolean allowsPrefetch() { return prefetchEnabled; }

    void trim() {
        cancelPrefetch();
        // Existing work may finish painting the screen without immediately refilling the RAM cache.
        for (Job<T> job : jobs.values()) job.retain = false;
    }

    void request(String url, String source, int generation, int edge, T view, boolean focused) {
        if (edge <= 0 || view == null && !prefetchEnabled) return;
        Job<T> job = jobs.get(url);
        Job<T> previous = null;
        if (job != null && job.generation != generation) {
            previous = job;
            cancel(job);
            job = null;
        }
        if (job == null) {
            boolean waiting = previous != null && !previous.views.isEmpty();
            if (size() >= (view == null && !waiting ? PREFETCH_LIMIT : LIMIT)) return;
            job = new Job<>(url, source, generation, view == null);
            if (waiting) {
                // Other cards still wait for the same artwork after the cache has been cleared.
                job.views.addAll(previous.views);
                job.edge = previous.edge;
                job.prefetch = false;
            }
            jobs.put(url, job);
        }
        job.edge = Math.max(job.edge, edge);
        if (view != null) {
            job.prefetch = false;
            job.views.add(view);
            if (focused) selected = job;
        }
    }

    void prioritize(String url, T view) {
        Job<T> job = jobs.get(url);
        selected = job != null && job.views.contains(view) ? job : null;
    }

    void detach(String url, T view) {
        Job<T> job = jobs.get(url);
        if (job != null && job.views.remove(view) && job.views.isEmpty()) cancel(job);
    }

    void cancelPrefetch() {
        jobs.values().removeIf(job -> {
            if (!job.prefetch) return false;
            job.stop();
            return true;
        });
    }

    private void cancel(Job<T> job) {
        jobs.remove(job.url);
        if (selected == job) selected = null;
        job.stop();
    }

    /** One speculative worker at most. Preserve FIFO ordering for visible, unselected posters. */
    Job<T> take() {
        if (running >= workers) return null;
        Job<T> next = null;
        if (selected != null && !selected.running) next = selected;
        else {
            boolean prefetchRunning = false;
            for (Job<T> job : jobs.values()) {
                if (job.running) {
                    prefetchRunning |= job.prefetch;
                } else if (!job.prefetch) {
                    next = job;
                    break;
                } else if (next == null) next = job;
            }
            if (next == null || next.prefetch && prefetchRunning) return null;
        }
        next.running = true;
        running++;
        return next;
    }

    boolean finish(Job<T> job) {
        running--;
        if (selected == job) selected = null;
        return jobs.remove(job.url, job);
    }
}
