package app.turkcinema;

import java.util.NavigableSet;

final class PlayerQuality {
    static final int START_HEIGHT = 720;
    private final int preferred;
    private final PlaybackPolicy policy;
    private int height;
    private boolean initial = true, retried;

    PlayerQuality(String label) { this(label, PlaybackPolicy.STANDARD); }

    PlayerQuality(String label, PlaybackPolicy policy) {
        // An explicit fallback or manual rendition overrides the global start preference.
        this.policy = fixed(label) ? PlaybackPolicy.STANDARD : policy;
        preferred = this.policy == PlaybackPolicy.STANDARD ? preferredHeight(label) : this.policy.limit;
    }

    static int preferredHeight(String label) {
        return fixed(label) ? Integer.parseInt(label.substring(0, label.length() - 1)) : START_HEIGHT;
    }

    static boolean fixed(String label) {
        return label != null && label.matches("[1-9][0-9]{1,3}p");
    }

    int height() { return height; }
    int preferred() { return preferred; }

    void tracks(NavigableSet<Integer> available) {
        if (available.size() < 2) return;
        if (initial) height = policy.choose(available, preferred);
        else if (!available.contains(height)) height = 0;
        initial = false;
    }

    void select(int value) {
        height = value;
        initial = retried = false;
    }

    boolean retryLower(NavigableSet<Integer> available, int renderedHeight) {
        int lower = nextHeight(available, renderedHeight);
        if (lower == 0) return false;
        height = lower;
        retried = true;
        return true;
    }

    int nextHeight(NavigableSet<Integer> available, int renderedHeight) {
        return retried ? 0 : lower(available, height == 0 ? renderedHeight : height);
    }

    static int lower(NavigableSet<Integer> available, int current) {
        if (available.size() < 2) return 0;
        if (current > 480 && available.contains(480)) return 480;
        Integer lower = available.lower(current);
        return lower == null ? 0 : lower;
    }
}
