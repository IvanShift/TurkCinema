package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Cached rows are read-only. Only a live selection can drive playback or a library action. */
final class DetailPlaylist {
    private DetailSelection selection, preview;
    private Episode touched;
    private int next = -1, replay = -1;

    DetailSelection selection() { return selection; }
    DetailSelection rows() { return selection == null ? preview : selection; }

    private static int resume(Details details, Library.Record last) {
        return last == null ? -1 : details.resumeIndex(last.season, last.number, last.completed);
    }

    void preview(Details saved, Library.Record last) {
        preview = new DetailSelection(saved, resume(saved, last), 0, null);
    }

    boolean clearPreview() {
        if (preview == null) return false;
        preview = null;
        return true;
    }

    DetailSelection select(Details details, Library.Record last, int season, Episode focus) {
        next = resume(details, last);
        replay = next < 0 && last != null && last.completed
                ? details.resumeIndex(last.season, last.number, false) : -1;
        selection = new DetailSelection(details, next >= 0 ? next : replay, season, focus);
        return selection;
    }

    boolean resuming(int index) { return next == index; }
    boolean replaying(int index) { return replay == index; }
    void remember(Episode episode) { touched = episode; }

    /** A transfer dialog can stay open while the exact episode list is replaced. */
    boolean start(Details details, int index) {
        if (selection == null || selection.details != details) return false;
        if (index < 0 || index >= details.episodes.size()) return false;
        remember(details.episodes.get(index));
        return true;
    }

    boolean marked(Episode episode) {
        return touched != null && touched.season == episode.season && touched.number == episode.number;
    }

    int primary(boolean touch) {
        // Re-resolve after refresh. A new placeholder must not inherit a previous touch target.
        if (touch && touched != null && selection.season == touched.season) {
            int match = selection.details.resumeIndex(touched.season, touched.number, false);
            if (match >= 0 && selection.details.episodes.get(match).confirmed()) return match;
        }
        return selection.primary;
    }

    List<Episode> confirmed() {
        if (selection == null) return Collections.emptyList();
        List<Episode> confirmed = new ArrayList<>();
        for (int index : selection.visible) {
            Episode episode = selection.details.episodes.get(index);
            if (episode.confirmed()) confirmed.add(episode);
        }
        return confirmed;
    }
}
