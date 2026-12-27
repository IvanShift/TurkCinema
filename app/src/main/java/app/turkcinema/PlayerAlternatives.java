package app.turkcinema;

import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import app.turkcinema.Models.*;
import app.turkcinema.sources.Sources;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/** Resolve at most one fresh source at a time. The original WebView plan stays in PlayerActivity. */
final class PlayerAlternatives {
    private final PlayerActivity host;
    private final Sources sources;
    private final RouteHistory history;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Details original;
    private final Episode target;
    private final EpisodeRoute route;
    private final String primary;
    private int generation;
    private Future<?> lookup;
    private AlertDialog dialog;
    private String current;
    private Show acceptedShow;
    private Episode acceptedEpisode;
    private boolean primaryEdition;
    private long start;

    PlayerAlternatives(PlayerActivity host, Details original, Episode target, boolean automatic) {
        this.host = host;
        this.original = original;
        this.target = target;
        primary = current = original.show.source;
        sources = host.app.sources;
        history = new RouteHistory(host);
        List<Show> candidates = automatic && target.confirmed()
                ? ShowVariants.read(host.getIntent(), original.show, sources, host.library.enabledSources().keySet())
                : Collections.emptyList();
        route = new EpisodeRoute(original.show, candidates, show -> history.score(sources.address(show.source)));
    }

    boolean available() { return route.available(); }
    boolean active() { return !primary.equals(current); }
    String name() { return Sources.name(current); }
    Show selectedShow() { return acceptedShow == null ? original.show : acceptedShow; }
    Episode selectedEpisode() { return acceptedEpisode == null ? target : acceptedEpisode; }

    void attempt(Stream stream) {
        route.attempted(stream);
        if (!active()) primaryEdition |= EpisodeRoute.namedEdition(Collections.singletonList(stream));
        start = SystemClock.elapsedRealtime();
    }

    void manualWeb() {
        route.skipRemaining();
        start = 0;
    }

    void manualLower() { start = 0; }

    void result(boolean success, int height) {
        if (start == 0) return;
        history.record(sources.address(current), success, SystemClock.elapsedRealtime() - start, height);
        start = 0;
    }

    void cancel() {
        acceptedShow = null;
        acceptedEpisode = null;
        interrupt();
    }

    /** Keep a confirmed alternate on reconnect. A pending choice is never accepted implicitly. */
    void interrupt() {
        generation++;
        main.removeCallbacksAndMessages(null);
        if (lookup != null) lookup.cancel(true);
        lookup = null;
        if (dialog != null) dialog.dismiss();
        dialog = null;
        current = selectedShow().source;
        start = 0;
    }

    void next(Consumer<String> loading, Consumer<List<Stream>> ready, Runnable exhausted) {
        cancel();
        Show show = route.poll();
        if (show == null) { exhausted.run(); return; }
        current = show.source;
        loading.accept(name());
        int token = generation;
        Runnable skip = () -> {
            if (token == generation) next(loading, ready, exhausted);
        };
        // Limit discovery separately from the viewer's decoder startup timeout.
        main.postDelayed(skip, 12000);
        lookup = host.app.io.submit(() -> {
            try {
                Details fresh = sources.details(show);
                EpisodeRoute.Match match = EpisodeRoute.match(original, target, fresh);
                if (!fresh.show.id().equals(show.id()) || match == null || Thread.currentThread().isInterrupted()) {
                    main.post(skip);
                    return;
                }
                List<Stream> streams = sources.resolve(match.episode);
                main.post(() -> {
                    if (token != generation || host.isFinishing() || host.isDestroyed()) return;
                    main.removeCallbacks(skip);
                    List<Stream> direct = route.direct(streams);
                    if (direct.isEmpty()) { skip.run(); return; }
                    Runnable accept = () -> {
                        acceptedShow = show;
                        acceptedEpisode = match.episode;
                        ready.accept(direct);
                    };
                    if (!match.ask && !primaryEdition && !EpisodeRoute.namedEdition(target.streams)
                            && !EpisodeRoute.namedEdition(direct)) accept.run();
                    else confirm(token, accept, skip);
                });
            } catch (IOException | RuntimeException unavailable) {
                main.post(skip);
            }
        });
    }

    private void confirm(int token, Runnable accept, Runnable skip) {
        dialog = new AlertDialog.Builder(host)
                .setTitle(host.getString(R.string.route_check, name()))
                .setMessage(host.getString(R.string.route_confirm, target.season, target.number))
                .setPositiveButton(R.string.player_play, (d, which) -> {
                    if (token == generation) accept.run();
                })
                .setNegativeButton(R.string.route_skip, (d, which) -> skip.run())
                .setOnCancelListener(d -> skip.run())
                .show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
}
