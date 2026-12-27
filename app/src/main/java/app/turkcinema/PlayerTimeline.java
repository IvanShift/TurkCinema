package app.turkcinema;

/** Per-episode bookmark and play intent survive decoder changes and network recovery. */
final class PlayerTimeline {
    enum Change { IGNORE, REJECT, FIRST, REVEAL, STEADY }
    private long position, duration, savedAt;
    private boolean playing, completed, confirmed, ad;

    long position() { return position; }
    long duration() { return duration; }
    boolean playing() { return playing; }
    boolean completed() { return completed; }
    boolean confirmed() { return confirmed; }
    boolean inAd() { return ad; }

    void open(long bookmark, boolean play) {
        position = PlayerRules.resume(bookmark, 0);
        playing = play;
        duration = savedAt = 0;
        completed = false;
        unbind();
    }

    void unbind() { confirmed = ad = false; }
    void ad() { ad = true; }
    void play(boolean active) { playing = active; }
    void seek(long target) { position = target; }
    void saved(long now) { savedAt = now; }
    boolean saveDue(long now) { return confirmed && playing && now - savedAt >= 5_000; }

    Change sample(long time, long length, boolean active, boolean ended) {
        if (completed) return Change.IGNORE;
        // A shorter alternate cut must never overwrite a valid bookmark with its end.
        if (!confirmed && PlayerRules.failedStart(position, length, ended)) return Change.REJECT;
        boolean reveal = playing != active || ended || ad;
        Change change = !confirmed ? Change.FIRST : reveal ? Change.REVEAL : Change.STEADY;
        confirmed = true;
        ad = false;
        position = time;
        duration = length;
        playing = active && !ended;
        completed = ended;
        return change;
    }
}
