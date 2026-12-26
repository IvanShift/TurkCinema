package app.turkcinema;

import java.util.concurrent.TimeUnit;

/** Limit automatic prompts and network retries. A manual check always bypasses this policy. */
final class UpdateSchedule {
    private UpdateSchedule() {}

    static boolean due(boolean enabled, long now, long lastSuccess, long lastAttempt) {
        return enabled && elapsed(now, lastSuccess, TimeUnit.DAYS.toMillis(1))
                && elapsed(now, lastAttempt, TimeUnit.HOURS.toMillis(1));
    }

    private static boolean elapsed(long now, long previous, long interval) {
        // Some TV boxes briefly start with the wrong wall clock before network time sync.
        return previous <= 0 || now < previous || now - previous >= interval;
    }
}
