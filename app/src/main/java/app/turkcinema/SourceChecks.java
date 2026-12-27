package app.turkcinema;

import android.net.ConnectivityManager;
import android.os.Handler;
import android.os.Looper;

import app.turkcinema.PlayerRecovery.Link;
import app.turkcinema.sources.Sources;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Future;

/** Own the foreground Home schedule and any explicit diagnostic refresh on the main thread. */
final class SourceChecks {
    private static final long START_DELAY = 6_000;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::next;
    private final MainActivity host;
    private final ConnectivityManager network;
    private final Map<String, Request> requests = new HashMap<>();
    private boolean resumed, offline;
    private Runnable diagnostics;
    final SourceReports reports;

    SourceChecks(MainActivity host) {
        this.host = host;
        network = host.getSystemService(ConnectivityManager.class);
        reports = new SourceReports(host);
    }

    void resume() {
        resumed = true;
        visibilityChanged();
    }

    void pause() {
        resumed = false;
        stop();
        if (diagnostics != null) diagnostics.run();
    }

    private boolean foreground() {
        return diagnostics == null && SourceReports.automatic(resumed, host.hasWindowFocus(),
                host.onHomeScreen(), host.library.refreshMinutes()) && reports.enabled();
    }

    void visibilityChanged() {
        if (diagnostics != null) return;
        if (!foreground()) stop();
        else if (!busy()) {
            // Let the catalogue and the first row of posters load before sampling one site at a time.
            main.removeCallbacks(tick);
            main.postDelayed(tick, START_DELAY);
        }
    }

    private void next() {
        if (!foreground() || busy()) return;
        SourceReports.Next next = reports.next(host.library.enabledSources().keySet(), System.currentTimeMillis(), link());
        if (next == null) return;
        if (next.site == null) main.postDelayed(tick, next.delay);
        else start(next.site);
    }

    void attach(Runnable changed) {
        stop();
        offline = false;
        diagnostics = changed;
    }

    void detach() {
        diagnostics = null;
        stop();
        visibilityChanged();
    }

    boolean busy() { return !requests.isEmpty(); }
    Link link() { return PlayerConnection.read(network, Link.UNVERIFIED); }
    boolean offline() { return offline; }
    boolean checking(String site) { return requests.containsKey(site); }

    void refresh() {
        if (!resumed || diagnostics == null || busy()) return;
        offline = link() == Link.OFFLINE;
        if (!offline) {
            for (String site : host.library.enabledSources().keySet()) start(site);
        }
        diagnostics.run();
    }

    private void stop() {
        main.removeCallbacks(tick);
        for (Request request : requests.values()) request.cancel();
        requests.clear();
    }

    private void start(String site) {
        Request request = new Request(site);
        requests.put(site, request);
        request.start();
    }

    private final class Request {
        private final Sources route = host.app.sources;
        private final SourceProbe probe;
        private final Runnable timeout;
        private Future<?> job;

        Request(String site) {
            probe = host.app.newProbe(host.library, site);
            timeout = () -> {
                if (requests.get(probe.site) != this) return;
                job.cancel(true);
                finish(probe.timeout(), link());
            };
        }

        void start() {
            job = host.app.io.submit(() -> {
                // The network may have gone away while all shared workers were busy.
                if (link() == Link.OFFLINE) {
                    main.post(() -> finish(null, Link.OFFLINE));
                    return;
                }
                HealthReport report = probe.check(() -> main.postDelayed(timeout, SourceProbe.LIMIT_MS));
                Link completed = link();
                main.post(() -> finish(report, completed));
            });
        }

        void cancel() {
            probe.cancel();
            main.removeCallbacks(timeout);
            job.cancel(true);
        }

        private void finish(HealthReport report, Link completed) {
            if (requests.get(probe.site) != this) return;
            requests.remove(probe.site);
            main.removeCallbacks(timeout);
            boolean current = route == host.app.sources && host.library.enabledSources().containsKey(probe.site);
            // A disconnect observed by either thread invalidates the sample, including a timeout.
            Link connection = completed == Link.OFFLINE ? completed : link();
            if (current && !reports.save(probe.site, report, connection)) {
                offline = true;
                stop();
                if (diagnostics != null) diagnostics.run();
                else if (foreground()) main.postDelayed(tick, SourceReports.OFFLINE_RETRY_MS);
                return;
            }
            if (diagnostics != null) diagnostics.run();
            else next();
        }
    }
}
