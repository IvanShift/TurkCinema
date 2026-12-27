package app.turkcinema;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.NavigableSet;

/** One preference orders fixed streams and chooses a supported adaptive rendition. */
enum PlaybackPolicy {
    STANDARD(0), AUTO(0), MAXIMUM(0), UP_TO_1080(1080), UP_TO_720(720), UP_TO_480(480), SAVER(0);

    static final List<Integer> TIMEOUTS = Collections.unmodifiableList(Arrays.asList(5, 10, 15, 30, 60));
    final int limit;

    PlaybackPolicy(int limit) { this.limit = limit; }

    static PlaybackPolicy read(Object stored) {
        for (PlaybackPolicy mode : values()) if (mode.name().equals(stored)) return mode;
        return STANDARD;
    }

    static int seconds(Object stored) {
        return TIMEOUTS.contains(stored) ? (int) stored : 30;
    }

    int priority(String label) {
        boolean fixed = PlayerQuality.fixed(label);
        if (this == AUTO && !fixed) return -1;
        int height = fixed ? PlayerQuality.preferredHeight(label) : 0;
        if (this == STANDARD || this == AUTO)
            return height == PlayerQuality.START_HEIGHT ? 0 : height == 480 ? 1 : 2;
        if (this == SAVER) return fixed ? height : Integer.MAX_VALUE;
        // A master of unknown height can still adapt to a cap before we try higher fixed links.
        if (this == MAXIMUM || height <= limit) return -height;
        return height;
    }

    int choose(NavigableSet<Integer> tracks, int requested) {
        if (tracks.isEmpty() || this == AUTO) return 0;
        if (this == STANDARD) return tracks.contains(requested) ? requested : 0;
        if (this == MAXIMUM) return tracks.last();
        Integer match = tracks.floor(limit);
        return match == null ? tracks.first() : match;
    }
}
