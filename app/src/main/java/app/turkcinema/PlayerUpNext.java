package app.turkcinema;

/** Advisory countdown. Only a click or confirmed player completion can advance an episode. */
final class PlayerUpNext extends PlayerPrompt {
    private int seconds;

    PlayerUpNext(TvActivity host, Runnable next, Runnable stop) {
        super(host, R.string.playback_now, next, stop);
    }

    void show(int value) {
        if (seconds == value) return;
        seconds = value;
        if (value <= 0) hide();
        else present(Kind.NEXT, host.getString(R.string.playback_up_next, value),
                host.getString(R.string.playback_up_next_remote, value));
    }
}
