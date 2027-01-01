package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.Collections;
import java.util.List;

/** The mutable part of a visible poster. A different episode can have the same progress. */
final class PosterStatus {
    final boolean marked, pending;
    final Library.Record episode;
    final int progress, arrivals;
    private final int sites;

    PosterStatus(Show item, boolean history, ShowGroups groups, ShowGroups releases, Library library) {
        List<Show> variants = groups == null ? Collections.singletonList(item) : groups.variants(item);
        sites = variants.size();
        marked = variants.stream().anyMatch(library::favorite);
        // A filter can hide the site where an episode was watched. Count over every saved site instead.
        Show newest = null;
        for (Show variant : variants) if (newest == null) newest = releases.lead(variant);
        NewEpisodes fresh = newest == null ? null : library.newEpisodes(newest, releases.variants(newest));
        arrivals = fresh == null ? 0 : fresh.count();
        pending = fresh != null;
        Show latest = groups == null ? null : groups.latest(item);
        Library.Record last = library.last(latest == null ? item : latest);
        episode = history ? last : null;
        progress = last == null || last.duration <= 0 ? -1 : last.completed ? 1000
                : Math.min(1000, (int) (1000d * last.position / last.duration));
    }

    boolean sameAs(PosterStatus previous) {
        if (previous == null || sites != previous.sites || marked != previous.marked
                || arrivals != previous.arrivals || progress != previous.progress) return false;
        if (episode == null || previous.episode == null) return episode == previous.episode;
        return episode.season == previous.episode.season && episode.number == previous.episode.number
                && episode.completed == previous.episode.completed;
    }
}
