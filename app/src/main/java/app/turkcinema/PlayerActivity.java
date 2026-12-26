package app.turkcinema;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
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
import java.util.Map;
import java.util.concurrent.Future;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Stream;
import app.turkcinema.PlayerControls.Action;
import app.turkcinema.sources.Sources;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

public final class PlayerActivity extends TvActivity {
    private static final long NATIVE_TIMEOUT_MS = 30_000;
    private static final int[] SIZES = {R.string.player_fit, R.string.player_zoom, R.string.player_stretch};
    private final Handler main = new Handler(Looper.getMainLooper());
    private Future<?> lookup;
    private int generation;
    private Details details;
    private PlayerPlan plan = new PlayerPlan(Collections.emptyList(), false);
    private PlayerPreferences preferences;
    private int index, restoreVariant, size;
    private long position, duration, savedAt;
    private boolean started, timeline, completed, failed, playing, consumedOk;
    private PlayerNative nativeVideo;
    private PlayerWeb embed;
    private FrameLayout surface;
    private TextView status;
    private PlayerControls controls;
    private PlayerStartup startup;

    public static void open(Activity host, Details details, int episodeIndex, long positionMs) {
        host.startActivity(new Intent(host, PlayerActivity.class)
                .putExtra("session", PlayerSession.save(host, details))
                .putExtra("episode", episodeIndex)
                .putExtra("position", positionMs)
                .putExtra("play", true));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = new PlayerPreferences(this);
        Bundle initial = state == null ? getIntent().getExtras() : state;
        index = initial.getInt("episode");
        position = PlayerRules.resume(initial.getLong("position"), 0);
        playing = initial.getBoolean("play", true);
        size = initial.getInt("size");
        restoreVariant = initial.getInt("variant");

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
        startup = new PlayerStartup(this, this::fallback, () -> {
            if (plan.canOpenWeb() && plan.openWeb()) startVariant();
        });
        root.addView(startup);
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
        out.putInt("variant", plan.size() == 0 ? restoreVariant : plan.index());
    }

    @Override protected void onStop() {
        started = false;
        generation++;
        if (lookup != null) lookup.cancel(true);
        if (plan.size() > 0) restoreVariant = plan.index();
        save();
        release();
        super.onStop();
    }

    private Episode episode() { return details.episodes.get(index); }

    private void openEpisode() {
        boolean refresh = failed;
        release();
        plan = new PlayerPlan(Collections.emptyList(), false);
        completed = failed = false;
        status.setVisibility(View.VISIBLE);
        status.setText(R.string.player_loading);
        controls.setVisibility(View.GONE);
        resolve(null, refresh);
    }

    private void resolve(Stream frame, boolean refresh) {
        Episode episode = episode();
        int request = ++generation;
        lookup = app.io.submit(() -> {
            try {
                List<Stream> result = frame == null ? app.sources.resolve(episode, refresh) : app.sources.resolveEmbed(frame);
                runOnUiThread(() -> {
                    if (request != generation) return;
                    if (frame == null && result.size() == 1 && !Sources.embedSelector(result.get(0)).isEmpty()) {
                        // This page only locates an iframe. Never offer it as a playable variant.
                        startPlayer(result.get(0), true);
                        return;
                    }
                    String choice = preferences.preferred();
                    plan = new PlayerPlan(result, PlayerPreferences.WEB.equals(choice));
                    if (plan.size() == 0) {
                        error(R.string.player_not_found);
                        return;
                    }
                    plan.select(restoreVariant);
                    restoreVariant = 0;
                    startPreferred();
                });
            } catch (IOException | RuntimeException failure) {
                runOnUiThread(() -> {
                    if (request == generation) error(Sources.accessDenied(failure)
                            ? R.string.player_access_denied : R.string.player_failed);
                });
            }
        });
    }

    private void startPreferred() {
        // Returning from the other app must not launch it a second time.
        if (preferences.launch(this, preferences.preferred(), plan.externalUrl())) finish();
        else startVariant();
    }

    private void startVariant() {
        startPlayer(plan.stream(), plan.web());
    }

    private String episodeSubtitle(String engine) {
        return getString(R.string.pref_value, getString(R.string.player_season, episode().season, episode().number), engine);
    }

    private boolean promptForMedia3() {
        return embed != null && embed.needsPlayButton() && plan.acceptsDiscovery()
                && PlayerPreferences.MEDIA3.equals(preferences.preferred());
    }

    private void startPlayer(Stream stream, boolean web) {
        release();
        if (!PlayerRules.https(stream.url)) {
            fallback();
            return;
        }
        status.setVisibility(web ? View.VISIBLE : View.GONE);
        boolean resolving = !Sources.embedSelector(stream).isEmpty();
        String engine = getString(web ? R.string.pref_web : R.string.pref_media3);
        status.setText(resolving ? getString(R.string.player_loading) : getString(R.string.player_starting, engine));
        controls.episode(details.show.title, episodeSubtitle(engine));
        refreshOptions();
        surface.setKeepScreenOn(playing);
        try {
            if (web) {
                embed = new PlayerWeb(this, surface, stream, position, playing, preferences.skipAds(), new PlayerWeb.Listener() {
                    @Override public void found(Stream frame) {
                        release();
                        status.setText(R.string.player_resolving);
                        resolve(frame, false);
                    }
                    @Override public void loaded() {
                        status.setVisibility(View.GONE);
                        if (!timeline) {
                            if (promptForMedia3()) {
                                controls.subtitle(episodeSubtitle(getString(R.string.startup_discovery)));
                            }
                            // Some ad pods span two spots before the first episode frame.
                            armTimeout(90_000);
                            refreshOptions();
                            controls.reveal();
                        }
                    }
                    @Override public void ad() {
                        if (!timeline) armTimeout(120_000);
                    }
                    @Override public void nested() { main.removeCallbacks(timeout); }
                    @Override public boolean direct(Stream media) {
                        if (timeline || !plan.acceptsDiscovery()) return false;
                        release();
                        plan = plan.withDirect(media);
                        startPreferred();
                        return true;
                    }
                    @Override public void failed(boolean denied) {
                        fallback(denied ? R.string.player_access_denied : R.string.player_failed);
                    }
                    @Override public void video(long t, long d, boolean active, boolean ended) {
                        sample(t, d, active, ended);
                    }
                });
                if (promptForMedia3()) status.setText(R.string.player_loading);
            } else {
                nativeVideo = new PlayerNative(this, surface, stream, position, playing, this::tracksChanged);
                nativeVideo.resize(size);
            }
        } catch (RuntimeException unavailable) {
            fallback();
            return;
        }
        if (web) armTimeout(resolving ? 20_000 : 35_000);
        else showStartup();
        main.post(tick);
    }

    private String startingQuality() {
        String track = nativeVideo.qualityLabel();
        if (track != null) return track;
        String label = plan.stream().label;
        return PlayerQuality.fixed(label) ? label : null;
    }

    private String lowerQuality() {
        String track = nativeVideo.lowerLabel();
        return track != null ? track : plan.lowerLabel();
    }

    private void showStartup() {
        timeline = false;
        status.setVisibility(View.GONE);
        controls.setVisibility(View.GONE);
        if (!playing) {
            main.removeCallbacks(timeout);
            startup.hide();
            status.setText(getString(R.string.player_play_action, getString(R.string.player_play)));
            status.setVisibility(View.VISIBLE);
            return;
        }
        String episode = getString(R.string.player_season, episode().season, episode().number);
        startup.show(details.show.title + "  ·  " + episode, startingQuality(), lowerQuality(),
                plan, NATIVE_TIMEOUT_MS);
        armTimeout(NATIVE_TIMEOUT_MS);
    }

    private void tracksChanged() {
        if (nativeVideo == null) return;
        if (!timeline && playing) startup.choices(startingQuality(), lowerQuality(), plan);
        // Provider labels describe requests. The decoder reports what is actually playing.
        int height = nativeVideo.renderedHeight();
        if (height > 0) controls.subtitle(episodeSubtitle(getString(R.string.pref_media3) + "  ·  " + height + "p"));
        refreshOptions();
    }

    private void armTimeout(long delay) {
        main.removeCallbacks(timeout);
        main.postDelayed(timeout, delay);
    }

    private final Runnable timeout = () -> {
        // A frame can arrive between the last half-second poll and the deadline.
        if (nativeVideo != null && (!playing || nativeVideo.ready() || nativeVideo.ended())) return;
        fallback();
    };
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
        startup.hide();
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
        fallback(R.string.player_failed);
    }

    private void fallback(int failureMessage) {
        save();
        if (nativeVideo != null) {
            try {
                if (nativeVideo.retryLower()) {
                    showStartup();
                    return;
                }
            } catch (RuntimeException unavailable) {
                // A failed decoder may require a fresh player for the next URL.
            }
        }
        if (plan.advance()) startVariant();
        else error(failureMessage);
    }

    private void error(int message) {
        release();
        failed = true;
        controls.setVisibility(View.GONE);
        status.setVisibility(View.VISIBLE);
        List<String> hints = new ArrayList<>();
        hints.add(getString(R.string.player_retry));
        if (plan.playerCount() > 1) hints.add(getString(R.string.player_retry_stream));
        if (hasNext()) hints.add(getString(R.string.player_retry_next));
        if (externalUrl() != null) hints.add(getString(R.string.player_external_hint));
        status.setText(getString(R.string.player_error, getString(message), String.join("\n", hints)));
    }

    private void sample(long time, long length, boolean active, boolean ended) {
        if (completed) return;
        boolean reveal = !timeline || playing != active || ended;
        if (!timeline) {
            timeline = true;
            startup.hide();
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
        duration = restoreVariant = 0;
        playing = true;
        openEpisode();
        return true;
    }

    private String externalUrl() { return plan.externalUrl(); }
    private boolean hasNext() { return index + 1 < details.episodes.size(); }

    private String currentQuality() {
        if (nativeVideo == null || !timeline) return null;
        if (nativeVideo.qualityLabel() != null) return nativeVideo.qualityLabel();
        return plan.qualities().size() > 1 ? plan.stream().label : null;
    }

    private void chooseQuality() {
        PlayerNative player = nativeVideo;
        String current = currentQuality();
        if (current == null) return;
        boolean adaptive = player.qualityLabel() != null;
        Map<String, Integer> choices = adaptive ? player.qualities() : plan.qualities();
        List<String> labels = new ArrayList<>(choices.keySet());
        ui.choose(getString(R.string.player_quality), labels, labels.indexOf(current), selected -> {
            if (player != nativeVideo || completed) return;
            int value = choices.get(labels.get(selected));
            if (adaptive) {
                player.selectQuality(value);
                refreshOptions();
            } else if (value != plan.index()) {
                position = player.position();
                switchVariant(value);
            }
        });
    }

    private void switchVariant(int chosen) {
        save();
        if (completed) {
            completed = false;
            position = 0;
        }
        failed = false;
        plan.select(chosen);
        startVariant();
    }

    private void refreshOptions() {
        String quality = currentQuality();
        controls.option(Action.QUALITY, quality == null ? null :
                getString(R.string.pref_value, getString(R.string.player_quality), quality));
        controls.option(Action.SIZE, timeline ? getString(SIZES[size]) : null);
        controls.option(Action.STREAM, plan.playerCount() > 1
                ? getString(R.string.player_stream, plan.playerNumber(), plan.playerCount()) : null);
        controls.option(Action.NEXT, hasNext() ? getString(R.string.player_next) : null);
        controls.option(Action.EXTERNAL, externalUrl() == null ? null : getString(R.string.player_external));
        controls.ready(timeline);
    }

    private void activate(Action action) {
        switch (action) {
            case QUALITY -> { chooseQuality(); return; }
            case SIZE -> {
                size = (size + 1) % SIZES.length;
                if (nativeVideo != null) nativeVideo.resize(size);
                if (embed != null) embed.resize(size);
            }
            case STREAM -> { switchVariant(plan.nextPlayer()); return; }
            case NEXT -> { advance(true); return; }
            case EXTERNAL -> { openExternal(); return; }
        }
        refreshOptions();
    }

    private void openExternal() {
        String url = externalUrl();
        if (url == null) return;
        Map<String, String> apps = preferences.installed(url);
        if (apps.isEmpty()) {
            Toast.makeText(this, R.string.player_missing, Toast.LENGTH_LONG).show();
            return;
        }
        List<String> ids = new ArrayList<>(apps.keySet());
        ui.choose(getString(R.string.player_external), new ArrayList<>(apps.values()), 0, selected -> {
            if (!url.equals(externalUrl())) return;
            if (!preferences.launch(this, ids.get(selected), url)) {
                Toast.makeText(this, R.string.player_missing, Toast.LENGTH_LONG).show();
                return;
            }
            if (controls.inMenu()) controls.toggleMenu();
            setPlaying(false);
        });
    }

    private void setPlaying(boolean play) {
        if (completed && play) {
            completed = false;
            position = 0;
            openEpisode();
        }
        playing = play;
        surface.setKeepScreenOn(play);
        if (nativeVideo != null) {
            nativeVideo.setPlaying(play);
            if (!timeline || play && nativeVideo.waitingForFrame()) showStartup();
        }
        if (embed != null) embed.setPlaying(play);
        if (!play) save();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (startup != null && startup.handle(event)) return true;
        boolean raw = embed != null && !embed.resolving() && !timeline;
        PlayerRemote key = PlayerRemote.resolve(event.getKeyCode(), controls.inMenu(), raw,
                !failed && controls.selected() != null);
        if (key == PlayerRemote.SYSTEM) return super.dispatchKeyEvent(event);
        // Repeated OK before the timeline exists means "start", never "toggle" or "reload".
        boolean ok = PlayerRemote.resolve(event.getKeyCode(), false, false, false) == PlayerRemote.TOGGLE_PLAY;
        if (ok && event.getAction() == KeyEvent.ACTION_UP && consumedOk) {
            consumedOk = false;
            return true;
        }
        if (raw && embed.nestedControls() && !controls.inMenu()
                && (key == PlayerRemote.PLAY || key == PlayerRemote.PAUSE || key == PlayerRemote.TOGGLE_PLAY)) {
            embed.key(event);
            return true;
        }
        if (!timeline && nativeVideo != null && key == PlayerRemote.PAUSE) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) setPlaying(false);
            return true;
        }
        if (!timeline && !failed && !controls.inMenu() && (ok || key == PlayerRemote.PLAY)
                && event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() > 0) return true;
            if (!playing && nativeVideo != null) setPlaying(true);
            else playing = true;
            consumedOk = !raw || embed.requestPlay();
            if (consumedOk) {
                if (status.getVisibility() == View.VISIBLE) status.setText(R.string.player_requested);
                return true;
            }
        }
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
            if (key == PlayerRemote.REWIND && plan.playerCount() > 1) activate(Action.STREAM);
            if (key == PlayerRemote.FORWARD || key == PlayerRemote.NEXT_EPISODE) advance(true);
            if (key == PlayerRemote.TOGGLE_PLAY || key == PlayerRemote.PLAY) {
                restoreVariant = 0;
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
