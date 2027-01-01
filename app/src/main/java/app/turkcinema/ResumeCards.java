package app.turkcinema;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.turkcinema.Models.Show;

/** Started and following episodes for the TV home screen. A story never gets a second card for its releases. */
final class ResumeCards {
    static final int LIMIT = 5;
    private static final long WATCHED_MS = 120_000;

    /** The launcher's row ID and the state it shows. A card the viewer removed keeps its record. */
    static final class Card {
        final long program;
        final String state;

        Card(long program, String state) {
            this.program = program;
            this.state = state;
        }

        static Card read(Object saved) {
            if (!(saved instanceof String text) || !text.matches("[0-9]{1,18}:[0-9]{1,18}:[0-9]{1,18}")) return null;
            int end = text.indexOf(':');
            return new Card(Long.parseLong(text.substring(0, end)), text.substring(end + 1));
        }

        @Override public String toString() { return program + ":" + state; }
    }

    final List<Show> publish = new ArrayList<>();
    final Map<String, Card> remove;
    private final Library library;
    private final EpisodeAlerts alerts;
    private final ShowGroups arrivals;
    private final Set<String> covered = new HashSet<>();

    ResumeCards(Library library, EpisodeAlerts alerts, ShowGroups arrivals, Map<String, Card> published) {
        this.library = library;
        this.alerts = alerts;
        this.arrivals = arrivals;
        remove = new HashMap<>(published);
        if (!library.tvContinue()) return;
        Set<String> enabled = library.enabledSources().keySet();
        List<Show> watching = library.continuing();
        watching.removeIf(show -> !enabled.contains(show.source));
        int cards = 0;
        for (Show show : ShowGroups.of(watching, watching, library.favorites(), null).posters()) {
            if (cards == LIMIT) break;
            Library.Record last = library.last(show);
            // After a finished episode, a release is better announced as new.
            if (!playable(last) || last.completed && fresh(show) != null) continue;
            cards++;
            covered.add(show.id());
            for (Show variant : arrivals.variants(show)) covered.add(variant.id());
            Card card = published.get(show.id());
            if (card != null && card.state.equals(state(show))) remove.remove(show.id());
            else publish.add(show);
        }
    }

    /** A few seconds of an episode are not a reason to stay on the home screen. */
    private static boolean playable(Library.Record last) {
        if (last == null) return false;
        return last.completed ? last.nextEpisode > 0
                : last.position >= WATCHED_MS || last.duration > 0 && last.position >= last.duration * 3 / 100;
    }

    boolean covers(Show show) { return covered.contains(show.id()); }

    /** New episodes that the viewer wants to hear about, counted on the site that is furthest ahead. */
    NewEpisodes fresh(Show show) {
        Show lead = arrivals.lead(show);
        return lead == null || !alerts.include(lead) ? null : library.newEpisodes(lead, arrivals.variants(lead));
    }

    /** Further viewing or another release publishes the card again, even if it was removed before. */
    String state(Show show) {
        Library.Record last = library.last(show);
        NewEpisodes fresh = fresh(show);
        return (last == null ? 0 : last.time) + ":" + (fresh == null ? 0 : fresh.order());
    }
}
