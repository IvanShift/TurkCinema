package app.turkcinema;

import android.os.Handler;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import app.turkcinema.Models.Stream;

/** Owns exactly one video surface and both timers for the current playback attempt. */
final class PlayerOutput implements PlayerWeb.Listener {
    private static final long DISCOVERY_MS = 20_000;
    private static final long EMBED_LOAD_MS = 35_000;
    private static final long FIRST_VIDEO_MS = 90_000;

    private final PlayerActivity host;
    private final PlayerScreen screen;
    private final PlayerTimeline progress;
    private final PlayerPreferences preferences;
    private final Handler main;
    private final Runnable tick = this::poll;
    private final Runnable timeout = this::timedOut;

    private PlayerNative nativeVideo;
    private PlayerWeb embed;
    private boolean webReady;

    PlayerOutput(PlayerActivity host, PlayerScreen screen, PlayerTimeline progress,
                 PlayerPreferences preferences, Handler main) {
        this.host = host;
        this.screen = screen;
        this.progress = progress;
        this.preferences = preferences;
        this.main = main;
    }

    PlayerNative media() { return nativeVideo; }
    boolean web() { return embed != null; }
    boolean webReady() { return webReady; }
    boolean needsPlayButton() { return web() && embed.needsPlayButton(); }
    boolean webPoster() { return webReady && needsPlayButton() && !embed.nestedControls(); }

    // Back marks the host as finishing before onStop releases the current surface.
    private boolean active() {
        return host.canDeliver() && !progress.completed() && (nativeVideo != null || embed != null);
    }

    PlayerInput.Mode mode() {
        if (progress.confirmed()) return PlayerInput.Mode.VIDEO;
        if (nativeVideo != null) return PlayerInput.Mode.NATIVE;
        if (!web() || embed.resolving()) return PlayerInput.Mode.LOADING;
        return embed.nestedControls() ? PlayerInput.Mode.NESTED : PlayerInput.Mode.EMBEDDED;
    }

    void open(Stream stream, boolean web, int size) {
        screen.surface.setKeepScreenOn(progress.playing());
        if (web) {
            embed = new PlayerWeb(host, screen.surface, stream, progress.position(),
                    progress.playing(), preferences.skipAds(), this);
            armTimeout(embed.resolving() ? DISCOVERY_MS : EMBED_LOAD_MS);
        } else {
            nativeVideo = new PlayerNative(host, screen.surface, stream, progress.position(),
                    progress.playing(), preferences, host::tracksChanged);
            nativeVideo.speed(screen.options.speed());
            nativeVideo.resize(size);
        }
        wake();
    }

    void release() {
        main.removeCallbacks(tick);
        clearTimeout();
        screen.surface.setKeepScreenOn(false);
        PlayerEngine previous = nativeVideo != null ? nativeVideo : embed;
        nativeVideo = null;
        embed = null;
        progress.unbind();
        webReady = false;
        if (previous == null) return;
        try {
            previous.release();
        } catch (RuntimeException failure) {
            // Both engines attempt every teardown step even on a faulty device.
            Diagnostics.session.record(previous instanceof PlayerNative
                    ? Diagnostics.Failure.MEDIA3 : Diagnostics.Failure.WEBVIEW);
        }
    }

    boolean retryLower() {
        if (nativeVideo == null) return false;
        try {
            if (!nativeVideo.retryLower()) return false;
            wake();
            return true;
        } catch (RuntimeException unavailable) {
            // A failed decoder may require a fresh player for the next URL.
            return false;
        }
    }

    void firstFrame(int size) {
        clearTimeout();
        if (embed != null) embed.resize(size);
    }

    void resize(int size) {
        if (nativeVideo != null) nativeVideo.resize(size);
        if (embed != null) embed.resize(size);
    }

    void seek(long target) {
        if (nativeVideo != null) {
            nativeVideo.seek(target);
            wake();
        }
        if (embed != null) embed.seek(target);
    }

    /** Return whether native startup controls should replace the timeline. */
    boolean play(boolean active) {
        progress.play(active);
        screen.surface.setKeepScreenOn(active);
        if (embed != null) {
            embed.setPlaying(active);
            if (active) awaitWebVideo();
        }
        if (nativeVideo == null) return false;
        nativeVideo.setPlaying(active);
        wake();
        return !progress.confirmed() || active && nativeVideo.waitingForFrame();
    }

    boolean requestPlay() {
        awaitWebVideo();
        return embed == null || embed.resolving() || embed.requestPlay();
    }

    /** Count the wait for a first frame from the viewer's decision to play, not from page load. */
    private void awaitWebVideo() {
        if (webReady && embed != null && !embed.nestedControls() && !progress.confirmed() && !progress.inAd())
            armTimeout(FIRST_VIDEO_MS);
    }

    void key(KeyEvent event) { if (embed != null) embed.key(event); }

    void clearTimeout() { main.removeCallbacks(timeout); }

    void armTimeout(long delay) {
        clearTimeout();
        main.postDelayed(timeout, delay);
    }

    private void timedOut() {
        if (!active()) return;
        // A frame can arrive between the last poll and the deadline.
        if (nativeVideo != null && (!progress.playing() || nativeVideo.ready() || nativeVideo.ended())) return;
        // A loaded page that the viewer paused is waiting for them, not failing.
        if (webReady && !progress.playing() && !progress.inAd()) return;
        host.fallback(R.string.player_failed);
    }

    private void wake() {
        main.removeCallbacks(tick);
        if (active()) main.post(tick);
    }

    private void poll() {
        if (!active()) return;
        long delay = progress.pollDelay(nativeVideo != null, webReady && needsPlayButton());
        if (delay == 0) return;
        // Releasing or replacing the player during this sample cancels this specific next tick.
        main.postDelayed(tick, delay);
        if (embed != null) {
            embed.poll();
            return;
        }
        if (nativeVideo.failed()) {
            host.nativeFailure(nativeVideo.transportFailed(), nativeVideo.staleLink());
        } else if (nativeVideo.ready() || nativeVideo.ended() || progress.confirmed()) {
            video(nativeVideo.position(), nativeVideo.duration(), nativeVideo.playing(), nativeVideo.ended());
        }
    }

    @Override public void found(Stream frame) { if (active()) host.resolveFrame(frame); }
    @Override public boolean direct(Stream media) { return active() && host.useDirect(media); }

    @Override public void loaded() {
        if (!active()) return;
        webReady = true;
        screen.status.setVisibility(View.GONE);
        if (progress.confirmed()) return;
        armTimeout(FIRST_VIDEO_MS);
        host.webLoaded();
    }

    @Override public void ad() {
        if (!active()) return;
        // A transient nested frame cancels the timeout. Restore only the remaining time.
        boolean first = !progress.inAd();
        long now = SystemClock.uptimeMillis();
        armTimeout(Math.max(0, progress.adDeadline(now) - now));
        if (!first) return;
        host.announce();
        screen.options.close();
        screen.intro.dismiss();
        screen.upNext.show(0);
        screen.controls.dismiss();
    }

    @Override public void nested() { if (active()) clearTimeout(); }

    @Override public void failed(boolean denied) {
        if (active()) host.fallback(denied ? R.string.player_access_denied : R.string.player_failed);
    }

    @Override public void video(long time, long duration, boolean playing, boolean ended) {
        if (!active()) return;
        if (progress.inAd()) clearTimeout();
        host.sample(time, duration, playing, ended);
    }
}
