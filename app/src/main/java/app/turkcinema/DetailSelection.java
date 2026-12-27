package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Maps the season grid to a nonempty player playlist. */
final class DetailSelection {
    final Details details;
    final List<Integer> seasons;
    final List<Integer> visible = new ArrayList<>();
    final int season, primary, position;
    final boolean targetFound;

    DetailSelection(Details details, int resume, int selected, Episode focus) {
        this.details = details;
        Set<Integer> unique = new LinkedHashSet<>();
        for (Episode episode : details.episodes) unique.add(episode.season);
        seasons = new ArrayList<>(unique);

        // An explicit season wins over playback history. An initial shortcut can
        // point to a different season and should not replace the resume point.
        int target = focus == null ? -1 : details.resumeIndex(focus.season, focus.number, false);
        if (selected == 0 && target >= 0 && !details.episodes.get(target).confirmed()) target = -1;
        int fallback = target >= 0 ? target : Math.max(0, resume);
        season = unique.contains(selected) ? selected : details.episodes.get(fallback).season;
        primary = details.startInSeason(season, resume);
        for (int i = 0; i < details.episodes.size(); i++)
            if (details.episodes.get(i).season == season) visible.add(i);
        targetFound = target >= 0 && focus.season == season;
        position = visible.indexOf(targetFound ? target : primary);
    }

    /** A deliberate replay targets the watched episode even when Continue points to its successor. */
    static int shortcut(Details details, String showId, Library.Record last, boolean replay) {
        if (last == null || !showId.equals(last.show.id())) return -1;
        return shortcut(details, showId, last.season, last.number, last.completed && !replay, last.position);
    }

    /** One-tap continuation must never open a substitute, a replay or an ambiguous episode. */
    static int shortcut(Details details, String showId, int season, int number, boolean completed, long position) {
        if (!showId.equals(details.show.id())) return -1;
        int previous = unique(details, season, number, !completed && position > 0);
        if (previous < 0 || !completed) return previous;
        return unique(details, season, number + 1, false);
    }

    private static int unique(Details details, int season, int number, boolean resume) {
        int found = -1;
        for (int i = 0; i < details.episodes.size(); i++) {
            Episode episode = details.episodes.get(i);
            if (episode.season != season || episode.number != number) continue;
            // For a previously watched page, the normal resolver still checks the exact
            // episode number on the live site before returning any streams.
            boolean verifyPage = resume && Episode.PROVISIONAL.equals(episode.label)
                    && !episode.url.isEmpty() && episode.streams.isEmpty();
            if (found >= 0 || !(episode.confirmed() || verifyPage)) return -1;
            found = i;
        }
        return found;
    }

    Episode episodeAt(int pos) {
        return pos < 0 || pos >= visible.size() ? null : details.episodes.get(visible.get(pos));
    }

    boolean accepts(Details result) {
        return result != null && details.show.id().equals(result.show.id()) && !result.episodes.isEmpty()
                && (result.episodes.stream().anyMatch(Episode::confirmed)
                || details.episodes.stream().noneMatch(Episode::confirmed));
    }
}
