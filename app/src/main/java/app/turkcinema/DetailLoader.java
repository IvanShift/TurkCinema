package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.SnapshotPolicy;
import app.turkcinema.sources.Sources;

import java.io.IOException;
import java.util.concurrent.Future;

/** One request per screen. Both cached and fresh results are checked on the UI thread. */
final class DetailLoader {
    private final DetailActivity host;
    private Future<?> job;
    private int generation;

    DetailLoader(DetailActivity host) { this.host = host; }

    boolean busy() { return job != null; }

    boolean cancel() {
        if (!busy()) return false;
        generation++;
        job.cancel(true);
        job = null;
        return true;
    }

    private boolean active(int request) {
        return request == generation && busy() && !host.isFinishing() && !host.isDestroyed();
    }

    private void deliver(int request, Details result) {
        host.runOnUiThread(() -> {
            if (!active(request)) return;
            job = null;
            host.display(result);
        });
    }

    void load(Show requested, boolean first) {
        int request = ++generation;
        int interval = host.library.refreshMinutes();
        CinemaApp app = host.app;
        Sources sources = app.sources;
        CatalogCache cache = new CatalogCache(app);
        job = app.io.submit(() -> {
            KnownShows index = new KnownShows(cache);
            String domain = sources.address(requested.source);
            if (first) {
                Details saved = cache.details(domain, requested, interval);
                if (saved != null) host.runOnUiThread(() -> {
                    if (active(request)) host.preview(saved);
                });
            }
            try (SnapshotPolicy policy = new SnapshotPolicy(() -> {
                cache.discardDetails(domain, requested);
                index.discard(domain, requested);
            })) {
                Details loaded = sources.details(requested);
                deliver(request, loaded);
                if (policy.allowed() && loaded.show.id().equals(requested.id()) && !Thread.currentThread().isInterrupted()) {
                    cache.storeDetails(domain, loaded);
                    index.remember(domain, loaded.show);
                }
            } catch (IOException | RuntimeException unavailable) {
                deliver(request, null);
            }
        });
    }
}
