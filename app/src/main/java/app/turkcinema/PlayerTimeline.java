package app.turkcinema;

/** Per-episode bookmark and play intent survive decoder changes and network recovery. */
final class PlayerTimeline {
    enum Change { IGNORE, REJECT, FIRST, REVEAL, STEADY }
    private static final long AD_BREAK_MS = 120_000;
    private long position, duration, savedAt, adUntil;
    private boolean playing, completed, confirmed;

    long position() { return position; }
    long duration() { return duration; }
    boolean playing() { return playing; }
    boolean completed() { return completed; }
    boolean confirmed() { return confirmed; }
    boolean inAd() { return adUntil != 0; }

    void open(long bookmark, boolean play) {
        position = PlayerRules.resume(bookmark, 0);
        playing = play;
        duration = savedAt = 0;
        completed = false;
        unbind();
    }

    void unbind() { confirmed = false; adUntil = 0; }

    /** Repeated ad/wait events in a single break must not push its deadline into the future. */
    long adDeadline(long now) {
        if (!inAd()) adUntil = now + AD_BREAK_MS;
        return adUntil;
    }

    // Interactive WebViews can change playback independently. A hosted frame reports no clock.
    long pollDelay(boolean nativePlayer, boolean passiveFrame) {
        if (completed || passiveFrame) return 0;
        return nativePlayer && confirmed && !playing ? 2_000 : 500;
    }

    /** During a mid-roll the clock belongs to the episode, but the picture belongs to the ad. */
    boolean seekable() { return confirmed && !completed && !inAd(); }

    void play(boolean active) { playing = active; }
    void seek(long target) { position = target; }
    void saved(long now) { savedAt = now; }
    boolean saveDue(long now) { return confirmed && playing && now - savedAt >= 5_000; }

    Change sample(long time, long length, boolean active, boolean ended) {
        if (completed) return Change.IGNORE;
        // A shorter alternate cut must never overwrite a valid bookmark with its end.
        if (!confirmed && PlayerRules.failedStart(position, length, ended)) return Change.REJECT;
        boolean reveal = playing != active || ended || inAd();
        Change change = !confirmed ? Change.FIRST : reveal ? Change.REVEAL : Change.STEADY;
        confirmed = true;
        adUntil = 0;
        position = time;
        duration = length;
        playing = active && !ended;
        completed = ended;
        return change;
    }
}
