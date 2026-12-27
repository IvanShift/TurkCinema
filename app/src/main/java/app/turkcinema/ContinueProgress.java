package app.turkcinema;

/** A completed episode never lends its duration to the next one. */
final class ContinueProgress {
    final int percent;
    final long minutes;
    private final boolean started;

    private ContinueProgress(long position, long duration) {
        started = position > 0;
        percent = Math.min(99, (int) (100.0 * position / duration));
        minutes = 1 + (duration - position - 1) / 60000;
    }

    String percentLabel() {
        return started && percent == 0 ? "<1" : Integer.toString(percent);
    }

    int barWeight() {
        return started ? Math.max(1, percent) : 0;
    }

    static ContinueProgress of(Library.Record last) {
        if (last == null || last.completed || last.position < 0 || last.duration <= last.position) return null;
        return new ContinueProgress(last.position, last.duration);
    }
}
