package app.turkcinema;

import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.Predicate;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;

/** Check one favorite at a time, leaving the shared executor free for interactive requests. */
final class FavoriteChecks {
    private final CinemaApp app;
    private final Library library;
    private final Runnable changed;
    private final Predicate<Show> include;
    private final Consumer<Show> visited, onRelease;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Show> queue = new ArrayDeque<>();
    private Future<?> job;
    private int generation;
    private boolean resumed;

    FavoriteChecks(TvActivity host, Runnable changed) {
        this(host.app, host.library, changed, show -> true, show -> {}, show -> {});
    }

    FavoriteChecks(CinemaApp app, Library library, Runnable changed,
                   Predicate<Show> include, Consumer<Show> visited, Consumer<Show> onRelease) {
        this.app = app;
        this.library = library;
        this.changed = changed;
        this.include = include;
        this.visited = visited;
        this.onRelease = onRelease;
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
        enqueue(library.favorites());
    }

    void enqueue(List<Show> shows) {
        // A long absence can span a deadline halfway through the queue. Include
        // already checked shows in the new round without duplicating pending work.
        Set<String> queued = new HashSet<>();
        for (Show show : queue) queued.add(show.id());
        Set<String> enabled = library.enabledSources().keySet();
        for (Show show : shows) {
            if (enabled.contains(show.source) && include.test(show) && queued.add(show.id())) queue.add(show);
        }
        next();
        changed.run();
    }

    private boolean eligible(Show show) {
        return library.favorite(show) && library.enabledSources().containsKey(show.source) && include.test(show);
    }

    private void next() {
        if (!resumed || job != null) return;
        while (!queue.isEmpty() && !eligible(queue.peek())) queue.remove();
        if (queue.isEmpty()) return;
        Show show = queue.peek();
        visited.accept(show);
        int request = generation;
        Sources route = app.sources;
        job = app.io.submit(() -> {
            Details result;
            try { result = route.details(show); }
            catch (IOException | RuntimeException unavailable) { result = null; }
            Details loaded = result;
            main.post(() -> {
                if (!resumed || request != generation) return;
                job = null;
                queue.remove();
                // The user can change proxies, domains or the alert opt-in while a request is in flight.
                boolean redraw = loaded != null && route == app.sources && eligible(show)
                        && show.id().equals(loaded.show.id()) && library.observe(loaded);
                if (redraw) onRelease.accept(show);
                next();
                if (redraw || !busy()) changed.run();
            });
        });
    }
}
