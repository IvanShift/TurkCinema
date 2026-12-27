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
import android.widget.LinearLayout;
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
    private static final long WEB_BAR_TIMEOUT_MS = 3_800;
    private static final int[] SIZES = {R.string.player_fit, R.string.player_zoom, R.string.player_stretch};
    private final Handler main = new Handler(Looper.getMainLooper());
    private Future<?> lookup;
    private int generation;
    private Details details;
    private PlayerPlan plan = new PlayerPlan(Collections.emptyList(), false);
    private PlayerPreferences preferences;
    private PlayerAlternatives alternatives;
    private PlayerConnection connection;
    private PlayerRecovery recovery = new PlayerRecovery();
    private PlayerPlan originalWeb;
    private int index, restoreVariant, size, failureMessage;
    private long position, duration, savedAt;
    private boolean started, timeline, completed, failed, playing, consumedOk;
    private PlayerNative nativeVideo;
    private PlayerWeb embed;
    private FrameLayout surface;
    private TextView status;
    private PlayerControls controls;
    private PlayerStartup startup;
    private PlayerUpNext upNext;
    private final PlaybackTiming sleep = new PlaybackTiming();
    private int speed, step, cancelledFor = -1;
    private final Runnable sleepNow = () -> {
        if (!isFinishing() && started) {
            Toast.makeText(this, R.string.playback_sleep_done, Toast.LENGTH_SHORT).show();
            finish();
        }
    };
    private View videoTap;
    private LinearLayout touchBar;
    private TextView touchOptions, touchRetry;
    private boolean webReady, adPlaying;
    private final Runnable showWebBar = () -> touchBar.setVisibility(View.VISIBLE);
    private final Runnable hideWebBar = () -> touchBar.setVisibility(View.GONE);

    public static void open(Activity host, Details details, int episodeIndex, long positionMs) {
        host.startActivity(ShowVariants.forward(host.getIntent(), new Intent(host, PlayerActivity.class))
                .putExtra("session", PlayerSession.save(host, details))
                .putExtra("episode", episodeIndex)
                .putExtra("position", positionMs)
                .putExtra("play", true));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = new PlayerPreferences(this);
        connection = new PlayerConnection(this, this::connectionChanged);
        Bundle initial = state == null ? getIntent().getExtras() : state;
        index = initial.getInt("episode");
        speed = preferences.speed();
        step = preferences.step();
        sleep.deadline = initial.getLong("sleep");
        cancelledFor = initial.getInt("cancelledFor", -1);
        position = PlayerRules.resume(initial.getLong("position"), 0);
        playing = initial.getBoolean("play", true);
        size = initial.getInt("size");
        restoreVariant = initial.getInt("variant");

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        surface = new FrameLayout(this);
        root.addView(surface);
        videoTap = new View(this);
        videoTap.setOnClickListener(ignored -> tapVideo());
        videoTap.setFocusable(false);
        root.addView(videoTap);
        status = ui.text("", 20, TvUi.TEXT, false);
        status.setGravity(Gravity.CENTER);
        status.setText(R.string.player_loading);
        status.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.8));
        root.addView(status, new FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER));
        controls = new PlayerControls(this);
        root.addView(controls, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM));
        startup = new PlayerStartup(this, () -> {
            alternatives.manualLower();
            fallback();
        }, this::manualWeb);
        root.addView(startup);
        touchBar = ui.row();
        touchBar.setPadding(ui.dp(24), ui.dp(16), ui.dp(24), 0);
        touchBar.addView(touchButton(R.string.touch_player_back, this::finish));
        // A wrap-content spacer can consume the full height of the player.
        touchBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        touchRetry = touchButton(R.string.retry, this::retry);
        touchBar.addView(touchRetry);
        ui.gap(touchBar, 12);
        touchOptions = touchButton(R.string.touch_player_options, controls::chooseOption);
        touchBar.addView(touchOptions);
        upNext = new PlayerUpNext(this, () -> advance(true), () -> {
            cancelledFor = index;
            upNext.show(0);
        });
        root.addView(upNext.panel);
        root.addView(touchBar, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP));
        updateTouch();
        setContentView(root);
        PlayerSession.load(this, getIntent().getStringExtra("session"), result -> runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            if (result == null || index < 0 || index >= result.episodes.size()) {
                Toast.makeText(this, R.string.player_lost, Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            details = result;
            if (started && !isFinishing()) openEpisode();
        }));
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        if (completed || sleep.expired(SystemClock.elapsedRealtime(), false)) finish();
        else {
            connection.start();
            armSleep();
            if (details != null) openEpisode();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("episode", index);
        out.putLong("sleep", sleep.deadline);
        out.putInt("cancelledFor", cancelledFor);
        out.putLong("position", completed ? 0 : position);
        out.putBoolean("play", playing);
        out.putInt("size", size);
        out.putInt("variant", alternate() ? 0 : plan.size() == 0 ? restoreVariant : plan.index());
    }

    @Override protected void onStop() {
        started = false;
        connection.stop();
        main.removeCallbacks(sleepNow);
        cancelLookup();
        if (plan.size() > 0) restoreVariant = alternate() ? 0 : plan.index();
        if (alternatives != null) alternatives.cancel();
        save();
        release();
        super.onStop();
    }

    private Episode episode() { return details.episodes.get(index); }

    private void cancelLookup() {
        generation++;
        if (lookup != null) lookup.cancel(true);
        lookup = null;
    }

    private void openEpisode() {
        boolean refresh = failed || recovery.waiting();
        recovery = new PlayerRecovery();
        if (alternatives != null) alternatives.cancel();
        alternatives = new PlayerAlternatives(this, details, episode(),
                PlayerPreferences.MEDIA3.equals(preferences.preferred()) && restoreVariant == 0);
        originalWeb = null;
        release();
        plan = new PlayerPlan(Collections.emptyList(), false);
        completed = failed = false;
        status.setVisibility(View.VISIBLE);
        status.setText(R.string.player_loading);
        updateTouch();
        if (!waitForNetwork(false)) resolve(null, refresh);
    }

    private void resolve(Stream frame, boolean refresh) {
        Episode episode = alternatives.selectedEpisode();
        Models.Show show = alternatives.selectedShow();
        int request = ++generation;
        lookup = app.io.submit(() -> {
            try {
                List<Stream> result = frame != null ? app.sources.resolveEmbed(frame)
                        : refresh ? PlayerRecovery.refresh(app.sources, show, episode) : app.sources.resolve(episode);
                runOnUiThread(() -> {
                    if (request != generation) return;
                    if (!alternate() && frame == null && result.size() == 1
                            && !app.sources.embedSelector(result.get(0)).isEmpty()) {
                        // This page only locates an iframe. Never offer it as a playable variant.
                        startPlayer(result.get(0), true);
                        return;
                    }
                    String choice = preferences.preferred();
                    PlayerPlan previous = plan;
                    plan = new PlayerPlan(result, PlayerPreferences.WEB.equals(choice), preferences.quality());
                    if (plan.size() == 0) {
                        tryAlternative(R.string.player_not_found);
                        return;
                    }
                    if (refresh && previous.size() > 0) plan.restore(previous);
                    else plan.select(restoreVariant);
                    restoreVariant = 0;
                    startPreferred();
                });
            } catch (IOException | RuntimeException failure) {
                runOnUiThread(() -> {
                    if (request != generation || waitForNetwork(PlayerRecovery.transportFailure(failure))) return;
                    tryAlternative(Sources.accessDenied(failure) ? R.string.player_access_denied : R.string.player_failed);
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
        if (plan.web() && (alternate() || alternatives.available())) {
            tryAlternative(R.string.player_failed);
            return;
        }
        startPlayer(plan.stream(), plan.web());
    }

    private boolean alternate() { return alternatives != null && alternatives.active(); }

    private void manualWeb() {
        alternatives.manualWeb();
        if (alternate() && originalWeb != null) {
            plan = originalWeb;
            originalWeb = null;
            alternatives.cancel();
            startPlayer(plan.stream(), true);
        } else if (plan.canOpenWeb() && plan.advanceTo(true)) startPlayer(plan.stream(), true);
    }

    private void tryAlternative(int reason) {
        if (waitForNetwork(false)) return;
        if (!alternate() && plan.size() > 0 && plan.web()) originalWeb = plan;
        release();
        alternatives.next(name -> {
            status.setVisibility(View.VISIBLE);
            status.setText(getString(R.string.route_loading, name));
            updateTouch();
        }, streams -> {
            plan = new PlayerPlan(streams, false, preferences.quality());
            startPlayer(plan.stream(), false);
        }, () -> {
            if (originalWeb == null) {
                error(reason);
                return;
            }
            plan = originalWeb;
            originalWeb = null;
            startPlayer(plan.stream(), true);
        });
    }

    private String episodeSubtitle(String engine) {
        if (alternate()) engine = alternatives.name() + "  ·  " + engine;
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
        // Wait for WebKit before creating the WebView, including hidden discovery pages.
        if (web && !app.webProxy.ready()) {
            int request = generation;
            if (!app.webProxy.whenReady(ok -> {
                if (request != generation || !started || isFinishing() || isDestroyed()) return;
                if (ok && app.webProxy.ready()) startPlayer(stream, true);
                else webUnavailable();
            })) webUnavailable();
            return;
        }
        status.setVisibility(web ? View.VISIBLE : View.GONE);
        boolean resolving = !app.sources.embedSelector(stream).isEmpty();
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
                        webReady = true;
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
                        adPlaying = true;
                        upNext.show(0);
                        controls.dismiss();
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
                alternatives.attempt(stream);
                nativeVideo = new PlayerNative(this, surface, stream, position, playing, preferences, this::tracksChanged);
                nativeVideo.speed(speed);
                nativeVideo.resize(size);
            }
        } catch (RuntimeException unavailable) {
            fallback();
            return;
        }
        if (web) {
            armTimeout(resolving ? 20_000 : 35_000);
            updateTouch();
        } else showStartup();
        main.post(tick);
    }

    private void webUnavailable() {
        recover(R.string.proxy_web_unavailable, true);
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
        controls.dismiss();
        if (!playing) {
            main.removeCallbacks(timeout);
            startup.hide();
            showPlayPrompt();
            status.setVisibility(View.VISIBLE);
            updateTouch();
            return;
        }
        String episode = getString(R.string.player_season, episode().season, episode().number);
        if (alternate()) episode += "  ·  " + alternatives.name();
        startup.otherSource(alternatives.available());
        long timeoutMs = preferences.timeout() * 1000L;
        startup.show(details.show.title + "  ·  " + episode, startingQuality(), lowerQuality(),
                plan, timeoutMs);
        updateTouch();
        armTimeout(timeoutMs);
    }

    private void tracksChanged() {
        if (nativeVideo == null) return;
        if (!timeline && playing) startup.choices(startingQuality(), lowerQuality(), plan);
        // Provider labels describe requests. The decoder reports what is actually playing.
        String size = nativeVideo.dimensions();
        if (!size.isEmpty()) controls.subtitle(episodeSubtitle(getString(R.string.pref_media3) + "  ·  " + size));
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
            if (nativeVideo.failed()) {
                boolean transport = nativeVideo.transportFailed();
                if (waitForNetwork(transport)) return;
                if ((nativeVideo.staleLink() || transport && timeline) && recovery.renew()) refreshEpisode();
                else fallback();
            } else if (nativeVideo.ready() || nativeVideo.ended() || timeline) {
                sample(nativeVideo.position(), nativeVideo.duration(), nativeVideo.playing(), nativeVideo.ended());
            }
        }
    };

    private void release() {
        upNext.show(0);
        startup.hide();
        main.removeCallbacks(tick);
        main.removeCallbacks(timeout);
        surface.setKeepScreenOn(false);
        if (nativeVideo != null) nativeVideo.release();
        if (embed != null) embed.release();
        nativeVideo = null;
        embed = null;
        timeline = webReady = adPlaying = false;
        controls.dismiss();
    }

    private void fallback() {
        fallback(R.string.player_failed);
    }

    private void fallback(int failureMessage) {
        if (waitForNetwork(false)) return;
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
        alternatives.result(false, 0);
        recover(failureMessage, false);
    }

    private void recover(int reason, boolean webBlocked) {
        switch (plan.recover(webBlocked, alternate() || alternatives.available())) {
            case STREAM -> startVariant();
            case SOURCE -> tryAlternative(reason);
            case STOP -> error(reason);
        }
    }

    private void error(int message) {
        if (waitForNetwork(false)) return;
        Diagnostics.session.record(message == R.string.player_access_denied ? Diagnostics.Failure.DENIED
                : message == R.string.proxy_web_unavailable ? Diagnostics.Failure.WEB_PROXY
                : message == R.string.player_not_found ? Diagnostics.Failure.NO_STREAM
                : Diagnostics.playback(nativeVideo != null, embed != null));
        release();
        failed = true;
        failureMessage = message;
        refreshOptions();
        showFailure();
    }

    private void showFailure() {
        status.setVisibility(View.VISIBLE);
        if (touchMode()) {
            status.setText(failureMessage);
            return;
        }
        List<String> hints = new ArrayList<>();
        hints.add(getString(R.string.player_retry));
        if (plan.playerCount() > 1) hints.add(getString(R.string.player_retry_stream));
        if (hasNext()) hints.add(getString(R.string.player_retry_next));
        if (externalUrl() != null) hints.add(getString(R.string.player_external_hint));
        status.setText(getString(R.string.player_error, getString(failureMessage), String.join("\n", hints)));
    }

    /** Never spend a provider retry, switch engines or penalize a source during a local outage. */
    private boolean waitForNetwork(boolean transportFailed) {
        if (recovery.waiting()) return true;
        if (recovery.signal(connection.link(), transportFailed) != PlayerRecovery.Action.WAIT) return false;
        save();
        cancelLookup();
        alternatives.interrupt();
        release();
        showOffline();
        updateTouch();
        return true;
    }

    private void showOffline() {
        String message = getString(R.string.player_offline, details.show.title,
                getString(R.string.player_season, episode().season, episode().number), PlayerRules.time(position));
        status.setText(touchMode() ? message : getString(R.string.player_error, message, getString(R.string.player_retry)));
        status.setVisibility(View.VISIBLE);
    }

    private void connectionChanged() {
        if (!started || isFinishing() || alternatives == null || failed || completed) return;
        if (!recovery.waiting()) waitForNetwork(false);
        else if (recovery.signal(connection.link(), false) == PlayerRecovery.Action.REOPEN) refreshEpisode();
    }

    private void refreshEpisode() {
        // Keep the last confirmed position and play intent, including a manual pause.
        save();
        release();
        status.setVisibility(View.VISIBLE);
        status.setText(R.string.player_reconnecting);
        updateTouch();
        resolve(null, true);
    }

    private void sample(long time, long length, boolean active, boolean ended) {
        if (completed) return;
        // Keep the original bookmark and try the remaining variants before recording progress.
        if (!timeline && PlayerRules.failedStart(position, length, ended)) {
            fallback();
            return;
        }
        boolean reveal = !timeline || playing != active || ended || adPlaying;
        adPlaying = false;
        if (!timeline) {
            timeline = true;
            if (nativeVideo != null) alternatives.result(true, nativeVideo.renderedHeight());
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
        recovery.sample(SystemClock.elapsedRealtime(), position, playing);
        surface.setKeepScreenOn(playing);
        if (reveal || SystemClock.elapsedRealtime() - savedAt >= 5000 && playing) save();
        if (sleep.expired(SystemClock.elapsedRealtime(), ended)) {
            sleepNow.run();
            return;
        }
        if (ended && advance(autoplayEnabled())) return;
        updateCountdown();
        if (reveal || controls.getVisibility() == View.VISIBLE) {
            controls.update(position, duration, playing, completed);
            if (reveal) controls.reveal();
        }
    }

    private boolean autoplayEnabled() {
        return cancelledFor != index && library.autoplay();
    }

    private void updateCountdown() {
        long left = PlaybackTiming.remaining(position, duration, playbackSpeed());
        int seconds = PlaybackTiming.countdown(left);
        boolean visible = seconds > 0 && timeline && !adPlaying && playing && !controls.inMenu()
                && sleep.beforeDeadline(SystemClock.elapsedRealtime(), left) && autoplayEnabled() && hasNext();
        upNext.show(visible ? seconds : 0);
    }

    private void armSleep() {
        main.removeCallbacks(sleepNow);
        if (sleep.deadline > 0)
            main.postDelayed(sleepNow, Math.max(0, sleep.deadline - SystemClock.elapsedRealtime()));
    }

    private void chooseSleep() {
        List<String> options = new ArrayList<>();
        for (int minutes : PlaybackTiming.SLEEP)
            options.add(minutes == 0 ? getString(R.string.off_label) : minutes == PlaybackTiming.END
                    ? getString(R.string.playback_end) : getString(R.string.refresh_minutes, minutes));
        int remaining = sleep.minutes(SystemClock.elapsedRealtime());
        String title = getString(R.string.playback_sleep);
        if (remaining > 0) title += " · " + getString(R.string.refresh_minutes, remaining);
        ui.choose(title, options, PlaybackTiming.SLEEP.indexOf(remaining), selected -> {
            sleep.sleep(PlaybackTiming.SLEEP.get(selected), SystemClock.elapsedRealtime());
            armSleep();
            refreshOptions();
            updateCountdown();
        });
    }

    int playbackSpeed() { return nativeVideo == null ? 100 : speed; }
    int seekStep() { return step; }

    private void chooseSpeed() {
        PlayerNative video = nativeVideo;
        if (video == null) return;
        List<String> options = new ArrayList<>();
        for (int rate : PlaybackTiming.SPEEDS) options.add(PlaybackMenu.rate(rate));
        ui.choose(getString(R.string.playback_speed), options, PlaybackTiming.SPEEDS.indexOf(speed), selected -> {
            if (video != nativeVideo || completed) return;
            speed = PlaybackTiming.SPEEDS.get(selected);
            video.speed(speed);
            preferences.speed(speed);
            refreshOptions();
        });
    }

    private void chooseTrack(boolean captions) {
        PlayerNative video = nativeVideo;
        PlayerTracks tracks = video == null ? null : video.tracks(captions);
        if (tracks == null) return;
        int title = captions ? R.string.playback_subtitles : R.string.playback_audio;
        ui.choose(getString(title), tracks.labels, tracks.selected, selected -> {
            if (video == nativeVideo && !completed) video.selectTrack(tracks, selected);
        });
    }

    private void save() {
        if (!timeline) return;
        library.saveProgress(details.show, episode(), position, duration, completed, hasNext());
        savedAt = SystemClock.elapsedRealtime();
    }

    private boolean advance(boolean enabled) {
        if (isFinishing()) return true;
        int next = details.nextIndex(index);
        if (next < 0) {
            // A manual press must keep the current time, not mark the episode complete.
            if (!completed) save();
            Toast.makeText(this, R.string.last_available, Toast.LENGTH_LONG).show();
            finish();
            return true;
        }
        if (!PlayerRules.advance(enabled, next)) return false;
        if (!completed) save();
        index = next;
        position = library.position(details.show, episode());
        duration = restoreVariant = 0;
        playing = true;
        openEpisode();
        return true;
    }

    private String externalUrl() { return plan.externalUrl(); }
    private boolean hasNext() { return details.nextIndex(index) >= 0; }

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
        if (plan.web()) {
            alternatives.manualWeb();
            if (alternate() && originalWeb != null) manualWeb();
            else startPlayer(plan.stream(), true);
        } else startVariant();
    }

    private void refreshOptions() {
        String quality = currentQuality();
        controls.option(Action.QUALITY, quality == null ? null :
                getString(R.string.pref_value, getString(R.string.player_quality), quality));
        controls.option(Action.SIZE, timeline ? getString(SIZES[size]) : null);
        controls.option(Action.STREAM, plan.playerCount() > 1
                ? getString(R.string.player_stream, plan.playerNumber(), plan.playerCount()) : null);
        controls.option(Action.NEXT, getString(R.string.player_next));
        controls.option(Action.EXTERNAL, externalUrl() == null ? null : getString(R.string.player_external));
        boolean media = timeline && nativeVideo != null;
        controls.option(Action.SPEED, media ? getString(R.string.pref_value,
                getString(R.string.playback_speed), PlaybackMenu.rate(speed)) : null);
        controls.option(Action.AUDIO, media && nativeVideo.tracks(false) != null
                ? getString(R.string.playback_audio) : null);
        controls.option(Action.CAPTIONS, media && nativeVideo.tracks(true) != null
                ? getString(R.string.playback_subtitles) : null);
        controls.option(Action.SLEEP, timeline ? getString(R.string.playback_sleep)
                + (sleep.deadline == 0 ? "" : " ✓") : null);
        controls.ready(timeline);
        updateTouch();
    }

    private void activate(Action action) {
        switch (action) {
            case QUALITY -> { chooseQuality(); return; }
            case SPEED -> { chooseSpeed(); return; }
            case AUDIO, CAPTIONS -> { chooseTrack(action == Action.CAPTIONS); return; }
            case SLEEP -> { chooseSleep(); return; }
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

    private TextView touchButton(int label, Runnable action) {
        TextView button = ui.button(getString(label), action);
        button.setMinHeight(ui.dp(48));
        button.setFocusable(false);
        return button;
    }

    private void showPlayPrompt() {
        status.setText(touchMode() ? getString(R.string.touch_play_prompt)
                : getString(R.string.player_play_action, getString(R.string.player_play)));
    }

    @Override protected void onInputModeChanged() {
        if (controls == null) return;
        controls.inputMode();
        startup.inputMode();
        if (recovery.waiting()) showOffline();
        if (failed) showFailure();
        if (nativeVideo != null && !playing && !timeline) showPlayPrompt();
        if (timeline) controls.update(position, duration, playing, completed);
        if (controls.getVisibility() == View.VISIBLE) controls.reveal();
        else updateTouch();
    }

    private boolean webPoster() {
        return webReady && embed != null && embed.needsPlayButton() && !embed.nestedControls();
    }

    static boolean webGestures(boolean webReady, boolean timeline, boolean poster, boolean adPlaying) {
        // The app handles the first poster tap. Cross-origin players own the gestures that follow.
        return webReady && (adPlaying || !timeline && !poster);
    }

    private boolean webGestures() {
        return webGestures(webReady, timeline, webPoster(), adPlaying);
    }

    @Override protected void onPointerDown() {
        if (touchMode() && webGestures()) updateTouch();
    }

    void updateTouch() {
        boolean touch = touchMode();
        boolean web = webGestures();
        // Updating the UI on release, errors and mode switches invalidates both pending callbacks.
        main.removeCallbacks(showWebBar);
        main.removeCallbacks(hideWebBar);
        if (touch && web) {
            // Let WebView receive this down event before revealing buttons underneath the finger.
            if (touchBar.getVisibility() != View.VISIBLE) main.post(showWebBar);
            main.postDelayed(hideWebBar, WEB_BAR_TIMEOUT_MS);
        } else {
            boolean show = touch && (!timeline || controls.getVisibility() == View.VISIBLE);
            touchBar.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        touchRetry.setVisibility(failed || recovery.waiting() ? View.VISIBLE : View.GONE);
        boolean hasOptions = (timeline || webReady || failed) && controls.selected() != null;
        touchOptions.setVisibility(hasOptions ? View.VISIBLE : View.GONE);
        // Keep the tap surface measured. Auto can switch modes during the first down event.
        videoTap.setVisibility(touch && !web ? View.VISIBLE : View.INVISIBLE);
        videoTap.setContentDescription(getString(timeline ? R.string.controls : R.string.touch_play_prompt));
    }

    private void tapVideo() {
        if (!touchMode() || adPlaying) return;
        if (timeline) {
            if (controls.getVisibility() == View.VISIBLE) controls.dismiss();
            else {
                controls.update(position, duration, playing, completed);
                controls.reveal();
            }
        } else if (webPoster()) {
            embed.requestPlay();
            updateTouch();
        } else if (!playing && nativeVideo != null) setPlaying(true);
    }

    void chooseOption(List<String> labels, List<Action> actions) {
        int request = generation;
        int variant = plan.index();
        ui.choose(getString(R.string.touch_player_options), labels, -1, selected -> {
            if (request != generation || variant != plan.index()) return;
            activate(actions.get(selected));
        });
    }

    private void retry() {
        if (recovery.waiting()) {
            if (recovery.retry(connection.link()) == PlayerRecovery.Action.REOPEN) refreshEpisode();
            return;
        }
        if (!failed) return;
        restoreVariant = 0;
        playing = true;
        openEpisode();
    }

    void togglePlayback() {
        if (timeline) {
            setPlaying(!playing);
            showControls();
        }
    }

    void seek(long target) {
        if (!timeline || completed || target < 0) return;
        position = target;
        if (nativeVideo != null) nativeVideo.seek(position);
        if (embed != null) embed.seek(position);
        showControls();
    }

    void jump(int direction, int repeat) {
        seek(PlayerRules.seek(position, duration, direction, repeat, step));
    }

    private void showControls() {
        if (timeline) controls.update(position, duration, playing, completed);
        controls.reveal();
    }

    @Override protected boolean handleKeyEvent(KeyEvent event) {
        if (startup != null && startup.handle(event)) return true;
        if (upNext != null && upNext.handle(event)) return true;
        boolean raw = embed != null && !embed.resolving() && !timeline;
        PlayerRemote key = PlayerRemote.resolve(event.getKeyCode(), !recovery.waiting() && controls.inMenu(), raw,
                !failed && controls.selected() != null);
        if (key == PlayerRemote.SYSTEM) return super.handleKeyEvent(event);
        if (recovery.waiting()) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (key == PlayerRemote.PAUSE) playing = false;
                if (key == PlayerRemote.TOGGLE_PLAY || key == PlayerRemote.PLAY) retry();
            }
            return true;
        }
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
            updateTouch();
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
            if (key == PlayerRemote.TOGGLE_PLAY || key == PlayerRemote.PLAY) retry();
            return true;
        }
        if (!timeline && !raw) return true;
        switch (key) {
            case MENU -> {
                controls.toggleMenu();
                updateCountdown();
            }
            case PREVIOUS_ACTION -> controls.move(-1);
            case NEXT_ACTION -> controls.move(1);
            case ACTIVATE -> { activate(controls.selected()); return true; }
            case NEXT_EPISODE -> { advance(true); return true; }
            case TOGGLE_PLAY, PLAY, PAUSE -> setPlaying(key == PlayerRemote.PLAY
                    || key == PlayerRemote.TOGGLE_PLAY && !playing);
            case REWIND, FORWARD -> {
                jump(key == PlayerRemote.REWIND ? -1 : 1, repeat);
                return true;
            }
        }
        showControls();
        return true;
    }

    @Override public void onBackPressed() {
        if (controls.inMenu() && !failed && !recovery.waiting()) controls.toggleMenu();
        else finish();
    }
}
