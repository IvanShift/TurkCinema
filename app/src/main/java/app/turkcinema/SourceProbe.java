package app.turkcinema;

import app.turkcinema.HealthReport.Stage;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.OkHttpClient;

/** A single cancellable sample, using the app's route and parsers. Never resolves or plays media. */
final class SourceProbe {
    static final long LIMIT_MS = 15_000;
    private static final int MAX_SHOWS = 2;
    private final OkHttpClient client;
    private final Map<String, String> addresses;
    final String site;
    private volatile Call active;
    private volatile boolean cancelled;
    private volatile Stage stage = Stage.CATALOGUE;
    private long started;
    private int remaining = 6;

    SourceProbe(OkHttpClient client, Map<String, String> addresses, String site) {
        this.client = client;
        this.addresses = addresses;
        this.site = site;
    }

    synchronized void cancel() {
        cancelled = true;
        Call call = active;
        if (call != null) Calls.cancel(call);
    }

    synchronized HealthReport timeout() {
        if (cancelled) return null;
        cancel();
        return new HealthReport(stage, Diagnostics.Status.UNAVAILABLE, LIMIT_MS, System.currentTimeMillis());
    }

    private Sources route() {
        OkHttpClient.Builder builder = client.newBuilder().cache(null);
        // Count redirects and embedded episode selectors too. Limit only this probe's calls.
        builder.interceptors().add(0, chain -> {
            active = chain.call();
            if (cancelled || remaining-- <= 0) throw new InterruptedIOException("Probe stopped");
            return chain.proceed(chain.request());
        });
        return new Sources(builder.build(), addresses);
    }

    HealthReport check(Runnable armDeadline) {
        // Queueing behind a poster download must consume none of the provider's time budget.
        synchronized (this) {
            if (cancelled) return null;
            started = System.nanoTime();
            armDeadline.run();
        }
        Sources sources = route();
        List<Show> items;
        try {
            items = sources.catalog(site, 1);
        } catch (IOException | RuntimeException error) {
            return result(Stage.CATALOGUE, false, Sources.accessDenied(error));
        }
        if (items.isEmpty()) return result(Stage.CATALOGUE, false, false);

        // A trailer or an unreleased show can legitimately have no episodes. Try one other card.
        Stage reached = Stage.DETAILS;
        for (int i = 0; i < Math.min(MAX_SHOWS, items.size()) && !cancelled && remaining > 0; i++) {
            stage = Stage.DETAILS;
            Show card = items.get(i);
            try {
                Details details = sources.details(card);
                if (!card.id().equals(details.show.id())) continue;
                stage = reached = Stage.EPISODES;
                for (Episode episode : details.episodes) {
                    if (episode.confirmed() && (!episode.url.isEmpty() || !episode.streams.isEmpty()))
                        return result(reached, true, false);
                }
            } catch (IOException | RuntimeException error) {
                if (Sources.accessDenied(error)) return result(Stage.DETAILS, false, true);
            }
        }
        return result(reached, false, false);
    }

    private HealthReport result(Stage stage, boolean ready, boolean denied) {
        if (cancelled) return null;
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        return new HealthReport(stage, Diagnostics.status(ready, denied, elapsed), elapsed,
                System.currentTimeMillis());
    }
}
