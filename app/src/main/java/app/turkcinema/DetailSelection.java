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

    Episode episodeAt(int pos) {
        return pos < 0 || pos >= visible.size() ? null : details.episodes.get(visible.get(pos));
    }

    boolean accepts(Details result) {
        return result != null && details.show.id().equals(result.show.id()) && !result.episodes.isEmpty()
                && (result.episodes.stream().anyMatch(Episode::confirmed)
                || details.episodes.stream().noneMatch(Episode::confirmed));
    }
}
