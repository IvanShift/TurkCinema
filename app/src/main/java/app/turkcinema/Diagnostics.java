package app.turkcinema;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Process-local opt-in journal. Only predefined codes cross this boundary, never URLs or exceptions. */
final class Diagnostics {
    enum Failure { CATALOGUE, DENIED, NO_STREAM, WEB_PROXY, PLAYBACK, MEDIA3, WEBVIEW }
    enum Status { READY, SLOW, BLOCKED, UNAVAILABLE }

    static final Diagnostics session = new Diagnostics();
    private static final int LIMIT = 12;
    private static final Pattern VERSION = Pattern.compile("([0-9]{1,4}(?:\\.[0-9]{1,10}){0,4})(?: .*)?");
    private final ArrayDeque<Failure> events = new ArrayDeque<>();
    private boolean enabled;

    synchronized boolean enabled() { return enabled; }

    synchronized void toggle() {
        enabled = !enabled;
        if (!enabled) clear();
    }

    synchronized void record(Failure error) {
        if (!enabled) return;
        if (events.size() >= LIMIT) events.removeLast();
        events.addFirst(error);
    }

    synchronized void clear() { events.clear(); }
    synchronized List<Failure> recent() { return new ArrayList<>(events); }

    static Failure playback(boolean nativeVideo, boolean embedded) {
        return nativeVideo ? Failure.MEDIA3 : embedded ? Failure.WEBVIEW : Failure.PLAYBACK;
    }

    static Status status(boolean ready, boolean denied, long millis) {
        if (!ready) return denied ? Status.BLOCKED : Status.UNAVAILABLE;
        return millis >= 2500 ? Status.SLOW : Status.READY;
    }

    static String version(String value) {
        if (value == null) return "";
        Matcher matcher = VERSION.matcher(value);
        return matcher.matches() ? matcher.group(1) : "";
    }
}
