package app.turkcinema;

/** Size a decode from the laid-out view. Small layout variations share the same size bucket. */
final class PosterDecode {
    private static final int STEP = 64, MAX = 960;

    private PosterDecode() {}

    static int edge(int width, int height, boolean backdrop) {
        if (width <= 0 || height <= 0) return 0;
        // The wide backdrop often crops a portrait cover by width.
        int edge = Math.min(MAX, Math.max(width, height));
        if (backdrop) edge = Math.min(MAX, edge + edge / 2);
        return (edge + STEP - 1) / STEP * STEP;
    }

    /** Android decoders round inSampleSize down to a power of two. */
    static int sample(int longest, int edge) {
        if (edge <= 0) return 1;
        int factor = 1;
        while (longest / factor / 2 >= edge) factor *= 2;
        return factor;
    }

    static int scaled(int side, int longest, int edge) {
        return longest <= edge ? side : Math.max(1, Math.round(side * (float) edge / longest));
    }
}
