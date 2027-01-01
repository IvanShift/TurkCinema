package app.turkcinema;

/** Unwatched releases on one saved page, in that provider's own numbering. */
final class NewEpisodes {
    final int season, first, last;

    private NewEpisodes(int season, int first, int last) {
        this.season = season;
        this.first = first;
        this.last = last;
    }

    /** Both arguments use Library.order. A new season can continue the old numbering, so name only its latest. */
    static NewEpisodes between(long seen, long latest) {
        if (latest <= 0 || latest <= seen) return null;
        int season = (int) (latest >>> 32), last = (int) latest;
        int previous = (int) (seen >>> 32) == season ? (int) seen : last - 1;
        return new NewEpisodes(season, previous + 1, last);
    }

    int count() { return last - first + 1; }
    long order() { return Library.order(season, last); }

    boolean contains(Models.Episode episode) {
        return episode.confirmed() && episode.season == season && episode.number >= first && episode.number <= last;
    }
}
