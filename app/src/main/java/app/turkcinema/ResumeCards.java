package app.turkcinema;

import java.util.ArrayList;
import java.util.Comparator;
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

    /** The launcher's row ID, the time of the last viewing and the latest release that the card mentions. */
    static final class Card {
        final long program, time, order;

        Card(long program, Library.Record last, NewEpisodes fresh) {
            this(program, last.time, fresh == null ? 0 : fresh.order());
        }

        private Card(long program, long time, long order) {
            this.program = program;
            this.time = time;
            this.order = order;
        }

        static Card read(Object saved) {
            if (!(saved instanceof String text) || !text.matches("[0-9]{1,18}:[0-9]{1,18}:[0-9]{1,18}")) return null;
            String[] parts = text.split(":");
            return new Card(Long.parseLong(parts[0]), Long.parseLong(parts[1]), Long.parseLong(parts[2]));
        }

        @Override public String toString() { return program + ":" + time + ":" + order; }
    }

    final List<Show> publish = new ArrayList<>();
    /** The same card with a different number of releases. */
    final Map<Show, Card> refresh = new HashMap<>();
    final Map<String, Card> remove;
    /** Nothing was watched since these cards appeared. If the viewer removed one, it has to stay away. */
    final Set<String> settled = new HashSet<>();
    private final Library library;
    private final EpisodeAlerts alerts;
    private final ShowGroups arrivals;
    private final Set<String> covered = new HashSet<>();

    ResumeCards(Library library, EpisodeAlerts alerts, ShowGroups arrivals, Map<String, Card> published) {
        this.library = library;
        this.alerts = alerts;
        this.arrivals = arrivals;
        remove = new HashMap<>(published);
        for (Show show : library.history()) {
            Card card = published.get(show.id());
            if (card != null && card.time == library.last(show).time) settled.add(show.id());
        }
        if (!library.tvContinue()) return;
        Set<String> enabled = library.enabledSources().keySet();
        List<Show> watching = library.continuing();
        watching.removeIf(show -> !enabled.contains(show.source));
        int cards = 0;
        ShowGroups stories = ShowGroups.of(watching, watching, library.favorites(), null);
        for (Show latest : stories.posters()) {
            if (cards == LIMIT) break;
            Show show = started(latest, stories.variants(latest), published.keySet());
            // A favorite can join two pages that do not match on their own.
            if (show == null || covers(show)) continue;
            Library.Record last = library.last(show);
            NewEpisodes fresh = fresh(show);
            // After a finished episode, a release is better announced as new.
            if (last.completed && (last.nextEpisode == 0 || fresh != null)) continue;
            cards++;
            covered.add(show.id());
            for (Show variant : arrivals.variants(show)) covered.add(variant.id());
            Card card = published.get(show.id());
            if (card == null || card.time != last.time) {
                publish.add(show);
                continue;
            }
            remove.remove(show.id());
            if (card.order != (fresh == null ? 0 : fresh.order())) refresh.put(show, card);
        }
    }

    /** A short look at the next episode or at another site does not take a started story off the screen. */
    private Show started(Show latest, List<Show> variants, Set<String> published) {
        if (library.last(latest).completed) return latest;
        return variants.stream().filter(show -> published.contains(show.id()) || playable(library.last(show)))
                .max(Comparator.comparingLong(show -> library.last(show).time)).orElse(null);
    }

    /** A few seconds of an episode are not a reason to appear on the home screen. */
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
}
