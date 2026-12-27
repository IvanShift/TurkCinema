package app.turkcinema;

import java.util.concurrent.TimeUnit;

/** Persist only a provider's most recent outcome. No addresses, exceptions or show metadata. */
final class HealthReport {
    enum Stage { CATALOGUE, DETAILS, EPISODES }
    private static final long DAY = TimeUnit.DAYS.toMillis(1);

    final Stage stage;
    final Diagnostics.Status status;
    final long elapsed, checkedAt;

    HealthReport(Stage stage, Diagnostics.Status status, long elapsed, long checkedAt) {
        this.stage = stage;
        this.status = status;
        this.elapsed = elapsed;
        this.checkedAt = checkedAt;
    }

    /** Use wall time across reboots. A clock adjustment must never silence checks indefinitely. */
    long delay(long now) {
        return checkedAt > now ? 0 : Math.max(0, DAY - (now - checkedAt));
    }

    String encode() {
        return stage.name() + "," + status.name() + "," + elapsed + "," + checkedAt;
    }

    static HealthReport decode(String raw) {
        if (raw == null) return null;
        String[] fields = raw.split(",", -1);
        if (fields.length != 4) return null;
        try {
            long elapsed = Long.parseLong(fields[2]), checkedAt = Long.parseLong(fields[3]);
            if (elapsed < 0 || checkedAt <= 0) return null;
            return new HealthReport(Stage.valueOf(fields[0]), Diagnostics.Status.valueOf(fields[1]),
                    elapsed, checkedAt);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
