package app.turkcinema;

import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.SystemClock;
import android.view.KeyEvent;

/** Tells Android what is playing, so that Assistant, HDMI-CEC remotes and headsets can control both players. */
final class MediaControls extends MediaSession.Callback {
    private static final long DRIFT_MS = 2_000;
    private final PlayerActivity host;
    private final MediaSession session;
    private String title = "", episode = "";
    private long length = -1, actions, position, updatedAt;
    private int state = PlaybackState.STATE_NONE;
    private float speed = 1;

    MediaControls(PlayerActivity host, Handler main) {
        this.host = host;
        session = new MediaSession(host, "TurkCinema");
        session.setCallback(this, main);
    }

    /** In the background the player is released. Do not leave a running clock behind. */
    void active(boolean active) {
        session.setActive(active);
        state = PlaybackState.STATE_NONE;
        if (!active) session.setPlaybackState(new PlaybackState.Builder()
                .setState(PlaybackState.STATE_STOPPED, position, 0).build());
    }

    void release() { session.release(); }

    void episode(String title, String episode) {
        this.title = title;
        this.episode = episode;
        length = -1;
    }

    /** Android extrapolates the position, so publish only a change that it cannot predict. */
    void update(PlayerTimeline progress, boolean stopped, boolean next, int percent) {
        if (length != progress.duration()) {
            length = progress.duration();
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, episode)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, length > 0 ? length : -1).build());
        }
        int current = state(progress, stopped);
        long allowed = actions(progress, next), now = SystemClock.elapsedRealtime();
        float rate = current == PlaybackState.STATE_PLAYING ? percent / 100f : 0;
        if (current == state && allowed == actions && rate == speed
                && !drifted(position + (long) ((now - updatedAt) * speed), progress.position())) return;
        state = current;
        actions = allowed;
        speed = rate;
        position = progress.position();
        updatedAt = now;
        session.setPlaybackState(new PlaybackState.Builder().setActions(actions)
                .setState(state, position, speed, updatedAt).build());
    }

    static boolean drifted(long expected, long actual) { return Math.abs(expected - actual) >= DRIFT_MS; }

    static int state(PlayerTimeline progress, boolean stopped) {
        if (stopped) return PlaybackState.STATE_ERROR;
        if (!progress.playing()) return PlaybackState.STATE_PAUSED;
        return progress.confirmed() && !progress.inAd() ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_BUFFERING;
    }

    static long actions(PlayerTimeline progress, boolean next) {
        long allowed = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_STOP;
        if (progress.seekable()) allowed |= PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_FAST_FORWARD
                | PlaybackState.ACTION_REWIND | PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        return next ? allowed | PlaybackState.ACTION_SKIP_TO_NEXT : allowed;
    }

    // The same rules apply to a voice command and to the button on the remote.
    @Override public void onPlay() { host.press(KeyEvent.KEYCODE_MEDIA_PLAY); }
    @Override public void onPause() { host.press(KeyEvent.KEYCODE_MEDIA_PAUSE); }
    @Override public void onStop() { host.press(KeyEvent.KEYCODE_MEDIA_STOP); }
    @Override public void onFastForward() { host.press(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD); }
    @Override public void onRewind() { host.press(KeyEvent.KEYCODE_MEDIA_REWIND); }
    @Override public void onSkipToNext() { host.press(KeyEvent.KEYCODE_MEDIA_NEXT); }
    @Override public void onSkipToPrevious() { host.press(KeyEvent.KEYCODE_MEDIA_PREVIOUS); }
    @Override public void onSeekTo(long target) { host.seekTo(target); }
}
