package app.turkcinema;

/** Process-local foreground tracking, called on the UI thread by every app activity. */
final class UpdateSchedule {
    private static final long REMINDER_DELAY = 24 * 60 * 60 * 1000L;

    /** A postponed release affects the prompt only. Always perform the opening check. */
    static boolean offer(String version, boolean manual, String deferred, long savedAt, long now) {
        return manual || !version.equals(deferred) || savedAt <= 0 || now < savedAt
                || now - savedAt >= REMINDER_DELAY;
    }

    private int visible;
    private boolean opening = true, external;

    boolean foreground() { return visible > 0; }

    void started() {
        visible++;
        external = false;
    }

    void stopped(boolean changingConfiguration) {
        // During navigation the incoming screen starts before the outgoing one stops.
        visible--;
        if (visible == 0 && !changingConfiguration && !external) opening = true;
    }

    /** An installer, permission screen or external player belongs to the existing visit. */
    void expectExternalReturn() { external = true; }

    /** A destroyed catalogue can no longer deliver the result to Home. */
    void retryInterrupted() { opening = true; }

    boolean takeOpening(boolean enabled) {
        // Some system dialogs pause the catalogue without stopping it.
        external = false;
        boolean check = enabled && opening;
        opening = false;
        return check;
    }
}
