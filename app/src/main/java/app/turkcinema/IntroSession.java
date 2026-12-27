package app.turkcinema;

import app.turkcinema.IntroMarker.Mode;

/** Driven exclusively by confirmed video samples. No delayed seek can survive a player switch. */
final class IntroSession {
    enum Action { NONE, OFFER, COUNTDOWN, SEEK }
    private final long end;
    private Mode mode = Mode.OFF;
    private long deadline = -1;

    IntroSession(IntroMarker marker, int number, boolean fresh, String edition) {
        end = marker == null ? 0 : marker.end;
        if (marker == null || number <= marker.episode || !fresh) return;
        mode = marker.mode;
        if (mode == Mode.AUTO && (edition.isEmpty() || !edition.equals(marker.edition))) mode = Mode.ASK;
    }

    private boolean ahead(long position, long duration) {
        return position >= 0 && IntroMarker.valid(end, duration) && end - position >= 1_000;
    }

    Action sample(long position, long duration, long now, boolean eligible) {
        if (mode == Mode.OFF) return Action.NONE;
        if (!eligible || !ahead(position, duration)) {
            cancel();
            return Action.NONE;
        }
        boolean auto = mode == Mode.AUTO;
        if (deadline < 0) deadline = now + (auto ? 4_000 : 12_000);
        if (now < deadline) return auto ? Action.COUNTDOWN : Action.OFFER;
        cancel();
        return auto ? Action.SEEK : Action.NONE;
    }

    int remaining(long now) { return (int) Math.max(0, (deadline - now + 999) / 1000); }

    long skip(long position, long duration) {
        if (mode == Mode.OFF || deadline < 0) return 0;
        cancel();
        return ahead(position, duration) ? end : 0;
    }

    void cancel() { mode = Mode.OFF; }
}
