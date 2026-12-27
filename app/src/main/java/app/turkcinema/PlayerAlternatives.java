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
    private final PlayerLookup lookup;
    private AlertDialog dialog;
    private String current;
    private Show acceptedShow;
    private Episode acceptedEpisode;
    private boolean primaryEdition;
    private long start;

    PlayerAlternatives(PlayerActivity host, Details original, Episode target, boolean automatic) {
        this.host = host;
        lookup = new PlayerLookup(host.app.io, main::post, host::canDeliver);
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
        lookup.cancel();
        main.removeCallbacksAndMessages(null);
        if (dialog != null) dialog.dismiss();
        dialog = null;
        current = selectedShow().source;
        start = 0;
    }

    void next(Consumer<String> loading, Consumer<List<Stream>> ready, Runnable exhausted) {
        if (!host.canDeliver()) return;
        cancel();
        Show show = route.poll();
        if (show == null) { exhausted.run(); return; }
        current = show.source;
        loading.accept(name());
        Runnable skip = () -> next(loading, ready, exhausted);
        // Limit discovery separately from the viewer's decoder startup timeout.
        main.postDelayed(skip, 12_000);
        lookup.submit(() -> probe(show), candidate -> {
            if (!host.canDeliver()) return;
            main.removeCallbacks(skip);
            if (candidate == null) { skip.run(); return; }
            List<Stream> direct = route.direct(candidate.streams);
            if (direct.isEmpty()) { skip.run(); return; }
            Runnable accept = () -> {
                acceptedShow = show;
                acceptedEpisode = candidate.match.episode;
                ready.accept(direct);
            };
            if (!candidate.match.ask && !primaryEdition && !EpisodeRoute.namedEdition(target.streams)
                    && !EpisodeRoute.namedEdition(direct)) accept.run();
            else confirm(accept, skip);
        }, failure -> skip.run());
    }

    private static final class Candidate {
        final EpisodeRoute.Match match;
        final List<Stream> streams;

        Candidate(EpisodeRoute.Match match, List<Stream> streams) {
            this.match = match;
            this.streams = streams;
        }
    }

    private Candidate probe(Show show) throws IOException {
        Details fresh = sources.details(show);
        EpisodeRoute.Match match = EpisodeRoute.match(original, target, fresh);
        if (match == null || !fresh.show.id().equals(show.id()) || Thread.currentThread().isInterrupted())
            return null;
        return new Candidate(match, sources.resolve(match.episode));
    }

    private void confirm(Runnable accept, Runnable skip) {
        int token = lookup.generation();
        Runnable decline = () -> {
            if (token == lookup.generation()) skip.run();
        };
        dialog = new AlertDialog.Builder(host)
                .setTitle(host.getString(R.string.route_check, name()))
                .setMessage(host.getString(R.string.route_confirm, target.season, target.number))
                .setPositiveButton(R.string.player_play, (d, which) -> {
                    if (token == lookup.generation() && host.canDeliver()) accept.run();
                })
                .setNegativeButton(R.string.route_skip, (d, which) -> decline.run())
                .setOnCancelListener(d -> decline.run())
                .show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
}
