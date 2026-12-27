package app.turkcinema;

/** Convert touch seek-bar ticks to playback time without moving a decoder during a drag. */
final class PlayerScrub {
    static final int MAX = 10_000;
    private long length;

    static int tick(long position, long duration) {
        if (duration <= 0) return 0;
        return (int) Math.round((double) MAX * Math.max(0, Math.min(position, duration)) / duration);
    }

    void begin(long duration) { length = duration; }
    boolean active() { return length > 0; }
    void cancel() { length = 0; }

    long preview(int tick) {
        if (!active()) return -1;
        return Math.round((double) length * Math.max(0, Math.min(tick, MAX)) / MAX);
    }

    long finish(int tick) {
        long target = preview(tick);
        cancel();
        return target;
    }
}
