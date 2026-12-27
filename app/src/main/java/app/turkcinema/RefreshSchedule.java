package app.turkcinema;

import java.util.concurrent.TimeUnit;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** A monotonic deadline shared by catalogue and episode refreshes. */
final class RefreshSchedule {
    static final int DEFAULT_MINUTES = 60;
    static final long DISABLED = -1L;
    static final List<Integer> OPTIONS = Collections.unmodifiableList(Arrays.asList(15, 30, 60, 120, 240, 360, 0));
    private long deadline, interval;

    RefreshSchedule(int minutes) { configure(minutes, 0); }

    static int minutes(int value) { return OPTIONS.contains(value) ? value : DEFAULT_MINUTES; }

    void configure(int minutes, long now) {
        long duration = TimeUnit.MINUTES.toMillis(minutes(minutes));
        if (duration == interval) return;
        interval = duration;
        reset(now);
    }

    void reset(long now) { deadline = now + interval; }
    long remaining(long now) { return interval == 0 ? DISABLED : Math.max(0, deadline - now); }
}
