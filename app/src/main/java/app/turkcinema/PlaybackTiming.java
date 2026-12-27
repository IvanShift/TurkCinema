package app.turkcinema;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Sleep uses elapsed time. The end estimate and optional prompt use actual media progress. */
final class PlaybackTiming {
    static final int END = -1;
    static final List<Integer> SPEEDS = options(50, 75, 100, 125, 150, 175, 200);
    static final List<Integer> STEPS = options(5, 10, 15, 30, 60);
    static final List<Integer> SLEEP = options(0, END, 15, 30, 45, 60, 90, 120);
    long deadline;

    private static List<Integer> options(Integer... values) {
        return Collections.unmodifiableList(Arrays.asList(values));
    }

    static int step(Object value) { return STEPS.contains(value) ? (int) value : 10; }
    static int speed(Object value) { return SPEEDS.contains(value) ? (int) value : 100; }

    static long remaining(long position, long duration, int speed) {
        if (duration <= position || position < 0 || speed <= 0) return 0;
        return (long) Math.ceil((duration - position) * 100.0 / speed);
    }

    static int countdown(long remaining) {
        return remaining > 0 && remaining <= 10_000 ? (int) ((remaining + 999) / 1000) : 0;
    }

    void sleep(int minutes, long now) {
        deadline = minutes > 0 ? now + minutes * 60_000L : minutes;
    }

    int minutes(long now) {
        return deadline <= 0 ? (int) deadline : (int) Math.max(0, (deadline - now + 59_999) / 60_000);
    }

    boolean beforeDeadline(long now, long remaining) {
        return deadline == 0 || (deadline > 0 && deadline - now > remaining);
    }

    boolean expired(long now, boolean ended) {
        return deadline == END ? ended : deadline > 0 && now >= deadline;
    }
}
