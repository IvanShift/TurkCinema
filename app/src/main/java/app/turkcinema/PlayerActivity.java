package app.turkcinema;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Stream;
import app.turkcinema.PlayerControls.Action;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

public final class PlayerActivity extends TvActivity {
    private static final int[] SIZES = {R.string.player_fit, R.string.player_zoom, R.string.player_stretch};
    private final Handler main = new Handler(Looper.getMainLooper());
    private Future<?> lookup;
    private int generation;
    private Details details;
    private List<Stream> streams = Collections.emptyList();
    private int index, variant, size;
    private long position, duration, savedAt;
    private boolean started, timeline, completed, failed, playing;
    private PlayerNative nativeVideo;
    private PlayerWeb embed;
    private FrameLayout surface;
    private TextView status;
    private PlayerControls controls;

    public static void open(Activity host, Details details, int episodeIndex, long positionMs) {
        host.startActivity(new Intent(host, PlayerActivity.class)
                .putExtra("session", PlayerSession.save(host, details))
                .putExtra("episode", episodeIndex)
                .putExtra("position", positionMs)
                .putExtra("play", true));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Bundle initial = state == null ? getIntent().getExtras() : state;
        index = initial.getInt("episode");
        position = PlayerRules.resume(initial.getLong("position"), 0);
        playing = initial.getBoolean("play", true);
        size = initial.getInt("size");
        variant = initial.getInt("variant");

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        surface = new FrameLayout(this);
        root.addView(surface);
        status = ui.text("", 20, TvUi.TEXT, false);
        status.setGravity(Gravity.CENTER);
        status.setText(R.string.player_loading);
        status.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.8));
        root.addView(status, new FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER));
        controls = new PlayerControls(this);
        root.addView(controls, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM));
        setContentView(root);
        PlayerSession.load(this, getIntent().getStringExtra("session"), result -> runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            if (result == null || index < 0 || index >= result.episodes.size()) {
                Toast.makeText(this, R.string.player_lost, Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            details = result;
            if (started) openEpisode();
        }));
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        if (completed) finish();
        else if (details != null) openEpisode();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("episode", index);
        out.putLong("position", completed ? 0 : position);
        out.putBoolean("play", playing);
        out.putInt("size", size);
        out.putInt("variant", variant);
    }

    @Override protected void onStop() {
        started = false;
        generation++;
        if (lookup != null) lookup.cancel(true);
        save();
        release();
        super.onStop();
    }

    private Episode episode() { return details.episodes.get(index); }

    private void openEpisode() {
        release();
        streams = Collections.emptyList();
        completed = failed = false;
        status.setVisibility(View.VISIBLE);
        status.setText(R.string.player_loading);
        Episode episode = episode();
        controls.episode(details.show.title, getString(R.string.player_season, episode.season, episode.number));
        int request = ++generation;
        lookup = app.io.submit(() -> {
            try {
                List<Stream> result = app.sources.resolve(episode);
                runOnUiThread(() -> {
                    if (request != generation) return;
                    streams = result;
                    if (streams.isEmpty()) error(R.string.player_not_found);
                    else loadStream(variant < streams.size() ? variant : 0);
                });
            } catch (IOException | RuntimeException ignored) {
                runOnUiThread(() -> {
                    if (request == generation) error(R.string.player_failed);
                });
            }
        });
    }

    private void loadStream(int chosen) {
        variant = chosen;
        startPlayer(streams.get(variant));
    }

    private void startPlayer(Stream stream) {
        release();
        if (!PlayerRules.https(stream.url)) {
            fallback();
            return;
        }
        status.setVisibility(View.VISIBLE);
        status.setText(R.string.player_loading);
        controls.setVisibility(View.GONE);
        refreshOptions();
        try {
            if (stream.web) {
                embed = new PlayerWeb(this, surface, stream, position, playing, new PlayerWeb.Listener() {
                    @Override public void found(Stream frame) { startPlayer(frame); }
                    @Override public void loaded() {
                        main.removeCallbacks(timeout);
                        status.setVisibility(View.GONE);
                        if (!timeline) {
                            refreshOptions();
                            controls.reveal();
                        }
                    }
                    @Override public void failed() { fallback(); }
                    @Override public void video(long t, long d, boolean active, boolean ended) {
                        sample(t, d, active, ended);
                    }
                });
            } else {
                nativeVideo = new PlayerNative(this, surface, stream, position, playing, this::refreshOptions);
                nativeVideo.resize(size);
            }
        } catch (RuntimeException unavailable) {
            fallback();
            return;
        }
        main.postDelayed(timeout, embed != null && embed.resolving() ? 20_000 : 35_000);
        main.post(tick);
    }

    private final Runnable timeout = this::fallback;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            main.postDelayed(this, 500);
            if (embed != null) embed.poll();
            if (nativeVideo == null) return;
            if (nativeVideo.failed()) fallback();
            else if (nativeVideo.ready() || nativeVideo.ended() || timeline) {
                sample(nativeVideo.position(), nativeVideo.duration(), nativeVideo.playing(), nativeVideo.ended());
            }
        }
    };

    private void release() {
        main.removeCallbacks(tick);
        main.removeCallbacks(timeout);
        surface.setKeepScreenOn(false);
        if (nativeVideo != null) nativeVideo.release();
        if (embed != null) embed.release();
        nativeVideo = null;
        embed = null;
        timeline = false;
    }

    private void fallback() {
        save();
        if (variant + 1 < streams.size()) loadStream(variant + 1);
        else error(R.string.player_failed);
    }

    private void error(int message) {
        release();
        failed = true;
        controls.setVisibility(View.GONE);
        status.setVisibility(View.VISIBLE);
        List<String> hints = new ArrayList<>();
        hints.add(getString(R.string.player_retry));
        if (streams.size() > 1) hints.add(getString(R.string.player_retry_stream));
        if (hasNext()) hints.add(getString(R.string.player_retry_next));
        if (externalUrl() != null) hints.add(getString(R.string.player_external_hint));
        status.setText(getString(R.string.player_error, getString(message), String.join("\n", hints)));
    }

    private void sample(long time, long length, boolean active, boolean ended) {
        if (completed) return;
        boolean reveal = !timeline || playing != active || ended;
        if (!timeline) {
            timeline = true;
            main.removeCallbacks(timeout);
            status.setVisibility(View.GONE);
            if (embed != null) embed.resize(size);
            refreshOptions();
        }
        position = time;
        duration = length;
        completed = ended;
        playing = active && !ended;
        surface.setKeepScreenOn(playing);
        if (reveal || SystemClock.elapsedRealtime() - savedAt >= 5000 && playing) save();
        if (ended && advance(library.autoplay())) return;
        if (reveal || controls.getVisibility() == View.VISIBLE) {
            controls.update(position, duration, playing, completed);
            if (reveal) controls.reveal();
        }
    }

    private void save() {
        if (!timeline) return;
        library.saveProgress(details.show, episode(), position, duration, completed, hasNext());
        savedAt = SystemClock.elapsedRealtime();
    }

    private boolean advance(boolean enabled) {
        int next = PlayerRules.nextEpisode(index, details.episodes.size(), enabled);
        if (next < 0) return false;
        if (!completed) save();
        index = next;
        position = library.position(details.show, episode());
        duration = variant = 0;
        playing = true;
        openEpisode();
        return true;
    }

    private String externalUrl() { return PlayerRules.externalUrl(streams, variant); }
    private boolean hasNext() { return index + 1 < details.episodes.size(); }

    private void refreshOptions() {
        controls.option(Action.QUALITY, nativeVideo == null ? null : nativeVideo.qualityLabel());
        controls.option(Action.SIZE, timeline ? getString(SIZES[size]) : null);
        controls.option(Action.STREAM, streams.size() > 1 ? getString(R.string.player_stream, variant + 1, streams.size()) : null);
        controls.option(Action.NEXT, hasNext() ? getString(R.string.player_next) : null);
        controls.option(Action.EXTERNAL, externalUrl() == null ? null : getString(R.string.player_external));
        controls.ready(timeline);
    }

    private void activate(Action action) {
        switch (action) {
            case QUALITY -> nativeVideo.cycleQuality();
            case SIZE -> {
                size = (size + 1) % SIZES.length;
                if (nativeVideo != null) nativeVideo.resize(size);
                if (embed != null) embed.resize(size);
            }
            case STREAM -> {
                save();
                if (completed) {
                    completed = false;
                    position = 0;
                }
                if (controls.inMenu()) controls.toggleMenu();
                failed = false;
                loadStream((variant + 1) % streams.size());
                return;
            }
            case NEXT -> { advance(true); return; }
            case EXTERNAL -> { openExternal(); return; }
        }
        refreshOptions();
    }

    private void openExternal() {
        String url = externalUrl();
        if (url == null) return;
        Intent video = new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*");
        try {
            if (video.resolveActivity(getPackageManager()) == null) throw new ActivityNotFoundException();
            if (controls.inMenu()) controls.toggleMenu();
            setPlaying(false);
            save();
            startActivity(Intent.createChooser(video, getString(R.string.player_external)));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.player_missing, Toast.LENGTH_LONG).show();
        }
    }

    private void setPlaying(boolean play) {
        if (completed && play) {
            completed = false;
            position = 0;
            openEpisode();
        }
        playing = play;
        surface.setKeepScreenOn(play);
        if (nativeVideo != null) nativeVideo.setPlaying(play);
        if (embed != null) embed.setPlaying(play);
        if (!play) save();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        boolean raw = embed != null && !embed.resolving() && !timeline;
        PlayerRemote key = PlayerRemote.resolve(event.getKeyCode(), controls.inMenu(), raw,
                !failed && controls.selected() != null);
        if (key == PlayerRemote.SYSTEM) return super.dispatchKeyEvent(event);
        if (key == PlayerRemote.EMBED) {
            embed.key(event);
            return true;
        }
        if (event.getAction() != KeyEvent.ACTION_DOWN || details == null) return true;
        int repeat = event.getRepeatCount();
        if (repeat > 0 && key != PlayerRemote.REWIND && key != PlayerRemote.FORWARD) return true;
        if (failed) {
            if (repeat > 0) return true;
            if (key == PlayerRemote.MENU) openExternal();
            if (key == PlayerRemote.REWIND && streams.size() > 1) activate(Action.STREAM);
            if (key == PlayerRemote.FORWARD || key == PlayerRemote.NEXT_EPISODE) advance(true);
            if (key == PlayerRemote.TOGGLE_PLAY || key == PlayerRemote.PLAY) {
                variant = 0;
                playing = true;
                openEpisode();
            }
            return true;
        }
        if (!timeline && !raw) return true;
        switch (key) {
            case MENU -> controls.toggleMenu();
            case PREVIOUS_ACTION -> controls.move(-1);
            case NEXT_ACTION -> controls.move(1);
            case ACTIVATE -> { activate(controls.selected()); return true; }
            case NEXT_EPISODE -> { advance(true); return true; }
            case TOGGLE_PLAY, PLAY, PAUSE -> setPlaying(key == PlayerRemote.PLAY
                    || key == PlayerRemote.TOGGLE_PLAY && !playing);
            case REWIND, FORWARD -> {
                if (!timeline || completed) return true;
                position = PlayerRules.seek(position, duration, key == PlayerRemote.REWIND ? -1 : 1, repeat);
                if (nativeVideo != null) nativeVideo.seek(position);
                if (embed != null) embed.seek(position);
            }
        }
        if (timeline) controls.update(position, duration, playing, completed);
        controls.reveal();
        return true;
    }

    @Override public void onBackPressed() {
        if (controls.inMenu() && !failed) controls.toggleMenu();
        else finish();
    }
}
