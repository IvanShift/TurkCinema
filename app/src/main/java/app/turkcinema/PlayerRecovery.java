package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;
import app.turkcinema.sources.Sources;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

/** Episode-scoped policy. Repeated network callbacks must never restart a working player. */
final class PlayerRecovery {
    enum Link { OFFLINE, UNVERIFIED, ONLINE }
    enum Action { NONE, WAIT, REOPEN }

    private static final long STABLE_MS = 30_000;
    private Link blocked;
    private boolean renewed, retried;
    private long startTime = -1, startPosition;

    boolean waiting() { return blocked != null; }

    static boolean transportFailure(Throwable error) {
        return error instanceof java.net.SocketException || error instanceof java.net.UnknownHostException
                || error instanceof java.net.SocketTimeoutException;
    }

    Action signal(Link link, boolean transportFailed) {
        if (link != Link.UNVERIFIED) retried = false;
        // Some TVs cannot reach Android's validation service even while video works. After one
        // manual retry on such a route, a further failure belongs to the provider, not to the link.
        if (link == Link.OFFLINE || link == Link.UNVERIFIED && transportFailed && !retried) {
            boolean first = !waiting();
            blocked = link;
            return first ? Action.WAIT : Action.NONE;
        }
        return link == blocked ? Action.NONE : reopen(link);
    }

    Action retry(Link link) {
        Action action = reopen(link);
        retried = action == Action.REOPEN && link == Link.UNVERIFIED;
        return action;
    }

    private Action reopen(Link link) {
        if (!waiting() || link == Link.OFFLINE) return Action.NONE;
        blocked = null;
        renewed = true;
        startTime = -1;
        return Action.REOPEN;
    }

    /** One fresh link per failure. Further failures consume the normal finite fallback plan. */
    boolean renew() {
        if (waiting() || renewed) return false;
        renewed = true;
        startTime = -1;
        return true;
    }

    void sample(long now, long position, boolean playing) {
        if (!renewed) return;
        if (!playing) startTime = -1;
        else if (startTime < 0 || position < startPosition) {
            startTime = now;
            startPosition = position;
        } else if (now - startTime >= STABLE_MS && position - startPosition >= STABLE_MS / 2) {
            // The slowest supported speed is 0.5x. Buffering alone never earns a retry.
            renewed = retried = false;
        }
    }

    static Episode match(Show show, Episode selected, Details fresh) {
        if (!show.id().equals(fresh.show.id())) return null;
        if (!selected.confirmed() && !Episode.PROVISIONAL.equals(selected.label)) {
            if (fresh.episodes.size() != 1) return null;
            Episode only = fresh.episodes.get(0);
            return !only.confirmed() && !Episode.PROVISIONAL.equals(only.label)
                    && only.season == selected.season && only.number == selected.number ? only : null;
        }
        // A provisional page is safe here only because the live resolver verifies the episode number.
        int index = DetailSelection.shortcut(fresh, show.id(), selected.season, selected.number, false, 1);
        return index < 0 ? null : fresh.episodes.get(index);
    }

    /** Episode pages are resolved live. Inline series playlists must be read again by exact ID. */
    static List<Stream> refresh(Sources sources, Show show, Episode episode) throws IOException {
        if (!episode.streams.isEmpty() || Episode.PROVISIONAL.equals(episode.label)) {
            episode = match(show, episode, sources.details(show));
            if (episode == null) return Collections.emptyList();
        }
        return sources.resolve(episode);
    }
}
