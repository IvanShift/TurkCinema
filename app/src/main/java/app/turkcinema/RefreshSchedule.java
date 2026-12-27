package app.turkcinema;

import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A monotonic deadline shared by catalogue and episode refreshes. */
final class RefreshSchedule {
    static final int DEFAULT_MINUTES = 60;
    static final long DISABLED = -1L;
    static final List<Integer> OPTIONS = intervals();

    /** Keep the manual/off action last. Only background alerts offer longer intervals. */
    static List<Integer> intervals(Integer... longer) {
        List<Integer> choices = new ArrayList<>();
        Collections.addAll(choices, 15, 30, 60, 120, 240, 360);
        Collections.addAll(choices, longer);
        choices.add(0);
        return Collections.unmodifiableList(choices);
    }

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
