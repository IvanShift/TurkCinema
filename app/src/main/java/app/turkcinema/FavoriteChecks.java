package app.turkcinema;

import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Future;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Show;

/** Check one favorite at a time, leaving the shared executor free for interactive requests. */
final class FavoriteChecks {
    private final TvActivity host;
    private final Runnable changed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Show> queue = new ArrayDeque<>();
    private Future<?> job;
    private int generation;
    private boolean resumed;

    FavoriteChecks(TvActivity host, Runnable changed) {
        this.host = host;
        this.changed = changed;
    }

    void resume() {
        resumed = true;
        next();
    }

    void pause() {
        resumed = false;
        interrupt();
    }

    private void interrupt() {
        generation++;
        if (job != null) job.cancel(true);
        job = null;
    }

    void clear() {
        interrupt();
        queue.clear();
    }

    boolean busy() { return !queue.isEmpty(); }

    void refresh() {
        // A long absence can span a deadline halfway through the queue. Include
        // already checked shows in the new round without duplicating pending work.
        Set<String> queued = new HashSet<>();
        for (Show show : queue) queued.add(show.id());
        Set<String> enabled = host.library.enabledSources().keySet();
        for (Show show : host.library.favorites()) {
            if (enabled.contains(show.source) && queued.add(show.id())) queue.add(show);
        }
        next();
        changed.run();
    }

    private void next() {
        if (!resumed || job != null) return;
        while (!queue.isEmpty() && !host.library.favorite(queue.peek())) queue.remove();
        if (queue.isEmpty()) return;
        Show show = queue.peek();
        int request = generation;
        job = host.app.io.submit(() -> {
            Details result;
            try { result = host.app.sources.details(show); }
            catch (IOException | RuntimeException unavailable) { result = null; }
            Details loaded = result;
            main.post(() -> {
                if (!resumed || request != generation) return;
                job = null;
                queue.remove();
                boolean redraw = loaded != null && show.id().equals(loaded.show.id())
                        && host.library.observe(loaded);
                next();
                if (redraw || !busy()) changed.run();
            });
        });
    }
}
