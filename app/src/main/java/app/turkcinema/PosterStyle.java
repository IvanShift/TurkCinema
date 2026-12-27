package app.turkcinema;

/** Each layout keeps its original large-card geometry at the TV reference width. */
enum PosterStyle {
    MIXED(R.string.poster_mixed, 7),
    SEPARATE(R.string.poster_separate, 7),
    UNIFORM(R.string.poster_uniform, 6),
    DENSE(R.string.poster_dense, 8);

    final int label, slots;

    PosterStyle(int label, int slots) {
        this.label = label;
        this.slots = slots;
    }
}
