package app.turkcinema;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Stream;
import app.turkcinema.PlayerControls.Action;
import app.turkcinema.sources.Sources;

/** Coordinates the episode lifecycle, stream choices and view callbacks on the main thread. */
public final class PlayerActivity extends TvActivity {
    private static final long RESTART_MS = 10_000;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PlayerInput input = new PlayerInput();
    private final PlayerTimeline progress = new PlayerTimeline();
    private PlayerLookup lookup;
    private PlayerScreen screen;
    private Details details;
    private PlayerPlan plan = new PlayerPlan(Collections.emptyList(), false);
    private PlayerPreferences preferences;
    private PlayerAlternatives alternatives;
    private PlayerConnection connection;
    private MediaControls media;
    private PlayerRecovery recovery = new PlayerRecovery();
    private PlayerPlan original = plan, originalWeb;
    private int index, restoreVariant, size, failureMessage;
    private boolean started, failed, refreshing;
    private PlayerOutput output;
    private final PlaybackTiming sleep = new PlaybackTiming();
    private int step, cancelledFor = -1;
    private final Runnable sleepNow = () -> {
        if (!isFinishing() && started) {
            Toast.makeText(this, R.string.playback_sleep_done, Toast.LENGTH_SHORT).show();
            finish();
        }
    };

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
        media = new MediaControls(this, main);
        Bundle initial = state == null ? getIntent().getExtras() : state;
        index = initial.getInt("episode");
        step = preferences.step();
        sleep.deadline = initial.getLong("sleep");
        cancelledFor = initial.getInt("cancelledFor", -1);
        progress.open(initial.getLong("position"), initial.getBoolean("play", true));
        size = initial.getInt("size");
        restoreVariant = initial.getInt("variant");

        lookup = new PlayerLookup(app.io, main::post, this::canDeliver);
        screen = new PlayerScreen(this, main, preferences, sleep);
        output = new PlayerOutput(this, screen, progress, preferences, main);
        updateTouch();
        setContentView(screen.root);
        PlayerSession.load(this, getIntent().getStringExtra("session"), result -> runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            if (result == null || index < 0 || index >= result.episodes.size()) {
                Toast.makeText(this, R.string.player_lost, Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            details = result;
            screen.intro.enter(details.show, episode(), state == null && progress.position() == 0);
            if (started && !isFinishing()) openEpisode();
        }));
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        if (progress.completed() || sleep.expired(SystemClock.elapsedRealtime(), false)) finish();
        else {
            connection.start();
            media.active(true);
            armSleep();
            if (details != null) openEpisode();
        }
    }

    boolean canDeliver() { return started && !isFinishing() && !isDestroyed(); }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("episode", index);
        out.putLong("sleep", sleep.deadline);
        out.putInt("cancelledFor", cancelledFor);
        out.putLong("position", progress.completed() ? 0 : progress.position());
        out.putBoolean("play", progress.playing());
        out.putInt("size", size);
        // Android calls this after onStop, when the alternative site has already been released.
        out.putInt("variant", !started || plan.size() == 0 ? restoreVariant : alternate() ? 0 : plan.index());
    }

    @Override protected void onStop() {
        started = false;
        connection.stop();
        media.active(false);
        screen.intro.dismiss();
        main.removeCallbacks(sleepNow);
        lookup.cancel();
        if (plan.size() > 0) restoreVariant = alternate() ? 0 : plan.index();
        if (alternatives != null) alternatives.cancel();
        save();
        release();
        super.onStop();
    }

    @Override protected void onDestroy() {
        media.release();
        super.onDestroy();
    }

    private Episode episode() { return details.episodes.get(index); }

    /** Keep the system's view of playback in step with the screen. */
    void announce() {
        media.update(progress, failed || recovery.waiting(), hasNext(), playbackSpeed());
    }

    private void openEpisode() {
        boolean refresh = failed || recovery.waiting();
        recovery = new PlayerRecovery();
        if (alternatives != null) alternatives.cancel();
        alternatives = new PlayerAlternatives(this, details, episode(),
                PlayerPreferences.MEDIA3.equals(preferences.preferred()) && restoreVariant == 0);
        originalWeb = null;
        release();
        plan = original = new PlayerPlan(Collections.emptyList(), false);
        failed = false;
        screen.status.setVisibility(View.VISIBLE);
        screen.status.setText(R.string.player_loading);
        updateTouch();
        media.episode(details.show.title, getString(R.string.player_season, episode().season, episode().number));
        if (!waitForNetwork(false)) resolve(null, refresh);
    }

    private void resolve(Stream frame, boolean refresh) {
        refreshing = refresh;
        announce();
        Episode episode = alternatives.selectedEpisode();
        Models.Show show = alternatives.selectedShow();
        Sources sources = app.sources;
        lookup.submit(() -> {
            if (frame != null) return sources.resolveEmbed(frame);
            return refresh ? PlayerRecovery.refresh(sources, show, episode) : sources.resolve(episode);
        }, streams -> resolved(streams, frame == null, refresh), failure -> {
            if (waitForNetwork(PlayerRecovery.transportFailure(failure))) return;
            tryAlternative(Sources.accessDenied(failure) ? R.string.player_access_denied : R.string.player_failed);
        });
    }

    private void resolved(List<Stream> streams, boolean initial, boolean refresh) {
        if (!alternate() && initial && streams.size() == 1 && !app.sources.embedSelector(streams.get(0)).isEmpty()) {
            // This page only locates an iframe. Never offer it as a playable variant.
            startPlayer(streams.get(0), true);
            return;
        }
        PlayerPlan previous = plan;
        plan = new PlayerPlan(streams, PlayerPreferences.WEB.equals(preferences.preferred()), preferences.quality());
        if (plan.size() == 0) {
            tryAlternative(R.string.player_not_found);
            return;
        }
        if (refresh && previous.size() > 0) plan.restore(previous);
        else plan.select(restoreVariant);
        restoreVariant = 0;
        startPreferred();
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

    void manualLower() {
        screen.intro.dismiss();
        alternatives.manualLower();
        fallback();
    }

    void manualWeb() {
        screen.intro.dismiss();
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
        if (!alternate()) {
            original = plan;
            if (plan.size() > 0 && plan.web()) originalWeb = plan;
        }
        release();
        announce();
        alternatives.next(name -> {
            screen.status.setVisibility(View.VISIBLE);
            screen.status.setText(getString(R.string.route_loading, name));
            updateTouch();
        }, streams -> {
            plan = new PlayerPlan(streams, false, preferences.quality());
            startPlayer(plan.stream(), false);
        }, () -> {
            if (originalWeb == null) {
                // The failure screen must offer this site's streams, not those of the last alternative.
                plan = original;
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
        return output.needsPlayButton() && plan.acceptsDiscovery()
                && PlayerPreferences.MEDIA3.equals(preferences.preferred());
    }

    private void startPlayer(Stream stream, boolean web) {
        if (!canDeliver()) return;
        release();
        announce();
        if (!PlayerRules.https(stream.url)) {
            fallback();
            return;
        }
        // Wait for WebKit before creating the WebView, including hidden discovery pages.
        if (web && !app.webProxy.ready()) {
            int request = lookup.generation();
            if (!app.webProxy.whenReady(ok -> {
                if (request != lookup.generation() || !canDeliver()) return;
                if (ok && app.webProxy.ready()) startPlayer(stream, true);
                else webUnavailable();
            })) webUnavailable();
            return;
        }
        screen.status.setVisibility(web ? View.VISIBLE : View.GONE);
        boolean resolving = !app.sources.embedSelector(stream).isEmpty();
        String engine = getString(web ? R.string.pref_web : R.string.pref_media3);
        screen.status.setText(resolving ? getString(R.string.player_loading) : getString(R.string.player_starting, engine));
        screen.controls.episode(details.show.title, episodeSubtitle(engine));
        refreshOptions();
        try {
            if (!web) alternatives.attempt(stream);
            output.open(stream, web, size);
        } catch (RuntimeException unavailable) {
            fallback();
            return;
        }
        if (web) {
            if (promptForMedia3()) screen.status.setText(R.string.player_loading);
            updateTouch();
        } else showStartup();
    }

    void resolveFrame(Stream frame) {
        release();
        screen.status.setText(R.string.player_resolving);
        // A page that only locates the player is still part of the same reconnect.
        resolve(frame, refreshing);
    }

    boolean useDirect(Stream media) {
        if (progress.confirmed() || !plan.acceptsDiscovery()) return false;
        release();
        plan = plan.withDirect(media);
        startPreferred();
        return true;
    }

    void webLoaded() {
        if (promptForMedia3()) screen.controls.subtitle(episodeSubtitle(getString(R.string.startup_discovery)));
        refreshOptions();
        screen.controls.reveal();
    }

    void nativeFailure(boolean transport, boolean stale) {
        if (waitForNetwork(transport)) return;
        if ((stale || transport && progress.confirmed()) && recovery.renew()) refreshEpisode();
        else fallback();
    }

    private void webUnavailable() {
        recover(R.string.proxy_web_unavailable, true);
    }

    private void showStartup() {
        progress.unbind();
        announce();
        screen.status.setVisibility(View.GONE);
        screen.controls.dismiss();
        if (!progress.playing()) {
            output.clearTimeout();
            screen.startup.hide();
            screen.showPlayPrompt();
            screen.status.setVisibility(View.VISIBLE);
            updateTouch();
            return;
        }
        String episode = getString(R.string.player_season, episode().season, episode().number);
        if (alternate()) episode += "  ·  " + alternatives.name();
        screen.startup.otherSource(alternatives.available());
        long timeoutMs = preferences.timeout() * 1000L;
        screen.startup.show(details.show.title + "  ·  " + episode, output.media(), plan, timeoutMs);
        updateTouch();
        output.armTimeout(timeoutMs);
    }

    void tracksChanged() {
        if (!canDeliver() || output.media() == null) return;
        if (!progress.confirmed() && progress.playing()) screen.startup.choices(output.media(), plan);
        // Provider labels describe requests. The decoder reports what is actually playing.
        String size = output.media().dimensions();
        if (!size.isEmpty()) screen.controls.subtitle(episodeSubtitle(getString(R.string.pref_media3) + "  ·  " + size));
        refreshOptions();
    }

    private void release() {
        screen.options.close();
        screen.intro.release();
        screen.upNext.show(0);
        screen.startup.hide();
        output.release();
        screen.controls.dismiss();
    }

    private void fallback() {
        fallback(R.string.player_failed);
    }

    void fallback(int failureMessage) {
        if (!canDeliver() || waitForNetwork(false)) return;
        save();
        if (output.retryLower()) {
            showStartup();
            return;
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
                : Diagnostics.playback(output.media() != null, output.web()));
        release();
        failed = true;
        failureMessage = message;
        refreshOptions();
        announce();
        screen.failure(failureMessage, plan, hasNext());
    }

    /** Never spend a provider retry, switch engines or penalize a source during a local outage. */
    private boolean waitForNetwork(boolean transportFailed) {
        if (recovery.waiting()) return true;
        if (recovery.signal(connection.link(), transportFailed) != PlayerRecovery.Action.WAIT) return false;
        save();
        lookup.cancel();
        alternatives.interrupt();
        release();
        screen.offline(details.show.title, episode(), progress.position());
        announce();
        updateTouch();
        return true;
    }

    private void connectionChanged() {
        if (!started || isFinishing() || alternatives == null || failed || progress.completed()) return;
        if (!recovery.waiting()) waitForNetwork(false);
        else if (recovery.signal(connection.link(), false) == PlayerRecovery.Action.REOPEN) refreshEpisode();
    }

    private void refreshEpisode() {
        screen.intro.dismiss();
        // Keep the last confirmed position and play intent, including a manual pause.
        save();
        release();
        screen.status.setVisibility(View.VISIBLE);
        screen.status.setText(R.string.player_reconnecting);
        updateTouch();
        resolve(null, true);
    }

    void sample(long time, long length, boolean active, boolean ended) {
        PlayerTimeline.Change change = progress.sample(time, length, active, ended);
        if (change == PlayerTimeline.Change.IGNORE) return;
        if (change == PlayerTimeline.Change.REJECT) {
            fallback();
            return;
        }
        boolean reveal = change != PlayerTimeline.Change.STEADY;
        if (change == PlayerTimeline.Change.FIRST) {
            screen.intro.bind(output.media(), plan.size() == 0 ? null : plan.stream(), alternate());
            if (output.media() != null) alternatives.result(true, output.media().renderedHeight());
            screen.startup.hide();
            output.firstFrame(size);
            screen.status.setVisibility(View.GONE);
            refreshOptions();
        }
        long now = SystemClock.elapsedRealtime();
        recovery.sample(now, progress.position(), progress.playing());
        announce();
        screen.surface.setKeepScreenOn(progress.playing());
        if (reveal || progress.saveDue(now)) save();
        if (sleep.expired(now, ended)) {
            sleepNow.run();
            return;
        }
        if (ended) {
            screen.options.close();
            if (advance(autoplayEnabled())) return;
        }
        screen.intro.update(progress.playing() && !screen.controls.inMenu() && !screen.controls.scrubbing());
        updateCountdown();
        if (reveal || screen.controls.getVisibility() == View.VISIBLE) {
            screen.controls.update(progress);
            if (reveal) screen.controls.reveal();
        }
    }

    private boolean autoplayEnabled() {
        return cancelledFor != index && library.autoplay();
    }

    private void updateCountdown() {
        long left = PlaybackTiming.remaining(progress.position(), progress.duration(), playbackSpeed());
        int seconds = PlaybackTiming.countdown(left);
        boolean visible = seconds > 0 && progress.confirmed() && !progress.inAd() && progress.playing() && !screen.controls.inMenu()
                && sleep.beforeDeadline(SystemClock.elapsedRealtime(), left) && autoplayEnabled() && hasNext();
        screen.upNext.show(visible ? seconds : 0);
    }

    private void armSleep() {
        main.removeCallbacks(sleepNow);
        if (sleep.deadline > 0)
            main.postDelayed(sleepNow, Math.max(0, sleep.deadline - SystemClock.elapsedRealtime()));
    }

    int playbackSpeed() { return output.media() == null ? 100 : screen.options.speed(); }
    int seekStep() { return step; }

    private void save() {
        if (!progress.confirmed()) return;
        library.saveProgress(details, index, progress.position(), progress.duration(), progress.completed());
        progress.saved(SystemClock.elapsedRealtime());
    }

    void advanceNow() { advance(true); }

    void cancelNext() {
        cancelledFor = index;
        screen.upNext.show(0);
    }

    private boolean advance(boolean enabled) {
        if (isFinishing()) return true;
        int next = details.nextIndex(index);
        if (next < 0) {
            // A manual press must keep the current time, not mark the episode complete.
            if (!progress.completed()) save();
            Toast.makeText(this, R.string.last_available, Toast.LENGTH_LONG).show();
            finish();
            return true;
        }
        if (!PlayerRules.advance(enabled, next)) return false;
        change(next);
        return true;
    }

    private void change(int episode) {
        if (!progress.completed()) save();
        index = episode;
        progress.open(library.position(details.show, episode()), true);
        screen.intro.enter(details.show, episode(), progress.position() == 0);
        restoreVariant = 0;
        openEpisode();
    }

    /** The first press returns to the beginning of the episode. At the beginning it opens the previous one. */
    private void back() {
        if (progress.inAd()) return;
        int previous = details.previousIndex(index);
        if (progress.completed()) change(index);
        else if (progress.seekable() && (previous < 0 || progress.position() > RESTART_MS)) seek(0);
        else if (previous >= 0) change(previous);
    }

    private boolean hasNext() { return details.nextIndex(index) >= 0; }

    private void switchVariant(int chosen) {
        screen.intro.dismiss();
        save();
        if (progress.completed()) progress.open(0, false);
        failed = false;
        plan.select(chosen);
        if (plan.web()) {
            alternatives.manualWeb();
            if (alternate() && originalWeb != null) manualWeb();
            else startPlayer(plan.stream(), true);
        } else startVariant();
    }

    void refreshOptions() {
        screen.options.render(output.media(), plan, size, progress.confirmed(), screen.intro.label());
        updateTouch();
    }

    private void activate(Action action) {
        if (action == null) return;
        switch (action) {
            case QUALITY -> screen.options.chooseQuality(output.media(), plan, value -> {
                progress.seek(output.media().position());
                switchVariant(value);
            });
            case SPEED -> screen.options.chooseSpeed(output.media());
            case AUDIO, CAPTIONS -> screen.options.chooseTrack(output.media(), action == Action.CAPTIONS);
            case SLEEP -> screen.options.chooseSleep(() -> {
                armSleep();
                updateCountdown();
            });
            case INTRO -> screen.intro.choose();
            case SIZE -> {
                size = (size + 1) % PlayerOptions.SIZES.length;
                output.resize(size);
                refreshOptions();
            }
            case STREAM -> switchVariant(plan.nextPlayer());
            case NEXT -> advanceNow();
            case EXTERNAL -> openExternal();
        }
    }

    private void openExternal() {
        screen.options.external(plan.externalUrl(), () -> {
            if (screen.controls.inMenu()) screen.controls.toggleMenu();
            setPlaying(false);
        });
    }

    private void setPlaying(boolean play) {
        if (!play) screen.intro.dismiss();
        if (progress.completed() && play) {
            progress.open(0, true);
            openEpisode();
        }
        if (output.play(play)) showStartup();
        if (!play) save();
        announce();
    }

    @Override protected void onInputModeChanged() {
        if (screen == null) return;
        screen.controls.inputMode();
        screen.startup.inputMode();
        screen.intro.prompt.drawChoices();
        screen.upNext.drawChoices();
        if (recovery.waiting()) screen.offline(details.show.title, episode(), progress.position());
        if (failed) screen.failure(failureMessage, plan, hasNext());
        if (output.media() != null && !progress.playing() && !progress.confirmed()) screen.showPlayPrompt();
        screen.controls.update(progress);
        if (screen.controls.getVisibility() == View.VISIBLE) screen.controls.reveal();
        else updateTouch();
    }

    private boolean webGestures() {
        return PlayerScreen.webGestures(output.webReady(), progress.confirmed(), output.webPoster(), progress.inAd());
    }

    @Override protected void onPointerDown() {
        if (touchMode() && webGestures()) updateTouch();
    }

    void updateTouch() {
        screen.touch(progress.confirmed(), webGestures(), output.webReady(), failed, recovery.waiting());
    }

    void tapVideo() {
        if (!touchMode() || progress.inAd()) return;
        if (progress.confirmed()) {
            if (screen.controls.getVisibility() == View.VISIBLE) screen.controls.dismiss();
            else showControls();
        } else if (output.webPoster()) {
            progress.play(true);
            output.requestPlay();
            updateTouch();
        } else if (!progress.playing() && output.media() != null) setPlaying(true);
    }

    void chooseOption(List<String> labels, List<Action> actions) {
        screen.intro.dismiss();
        int request = lookup.generation();
        int variant = plan.index();
        screen.options.choose(getString(R.string.touch_player_options), labels, -1, selected -> {
            if (request != lookup.generation() || variant != plan.index()) return;
            activate(actions.get(selected));
        });
    }

    void retry() {
        if (recovery.waiting()) {
            if (recovery.retry(connection.link()) == PlayerRecovery.Action.REOPEN) refreshEpisode();
            return;
        }
        if (!failed) return;
        screen.intro.dismiss();
        restoreVariant = 0;
        progress.play(true);
        openEpisode();
    }

    void togglePlayback() {
        if (progress.confirmed()) {
            setPlaying(!progress.playing());
            showControls();
        }
    }

    void seek(long target) {
        if (!progress.seekable() || target < 0) return;
        screen.intro.dismiss();
        progress.seek(target);
        output.seek(target);
        announce();
        showControls();
    }

    void seekTo(long target) {
        if (!canDeliver() || details == null) return;
        long end = progress.duration();
        seek(Math.max(0, end > 0 ? Math.min(target, end) : target));
    }

    /** A command from outside the window. Open menus and prompts must not swallow it. */
    void press(int code) {
        if (!canDeliver() || details == null) return;
        route(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        route(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    void jump(int direction, int repeat) {
        seek(PlayerRules.seek(progress.position(), progress.duration(), direction, repeat, step));
    }

    private void showControls() {
        screen.controls.update(progress);
        screen.controls.reveal();
    }

    private PlayerInput.Mode inputMode() {
        if (recovery.waiting()) return PlayerInput.Mode.OFFLINE;
        if (failed) return PlayerInput.Mode.FAILED;
        return output.mode();
    }

    private void requestStart(KeyEvent event) {
        if (!progress.playing() && output.media() != null) setPlaying(true);
        else progress.play(true);
        boolean accepted = output.requestPlay();
        input.started(accepted);
        updateTouch();
        if (!accepted) output.key(event);
        else if (screen.status.getVisibility() == View.VISIBLE) screen.status.setText(R.string.player_requested);
    }

    @Override protected boolean handleKeyEvent(KeyEvent event) {
        if (screen == null) return super.handleKeyEvent(event);
        if (screen.options.picker.visible()) return screen.options.picker.handle(event) || super.handleKeyEvent(event);
        if (screen.startup.handle(event) || screen.upNext.handle(event) || screen.intro.prompt.handle(event)) return true;
        return route(event);
    }

    private boolean route(KeyEvent event) {
        int repeat = event.getRepeatCount();
        PlayerRemote key = input.route(inputMode(), event.getKeyCode(), event.getAction(), repeat,
                screen.controls.inMenu(), screen.controls.selected() != null);
        switch (key) {
            case SYSTEM -> { return super.handleKeyEvent(event); }
            case IGNORE -> {}
            case START -> requestStart(event);
            case EMBED -> output.key(event);
            case RETRY -> retry();
            case PAUSE_OFFLINE -> progress.play(false);
            case EXTERNAL -> openExternal();
            case OTHER_STREAM -> { if (plan.playerCount() > 1) activate(Action.STREAM); }
            case MENU -> {
                screen.intro.dismiss();
                screen.controls.toggleMenu();
                updateCountdown();
                showControls();
            }
            case PREVIOUS_ACTION, NEXT_ACTION -> {
                screen.controls.move(key == PlayerRemote.PREVIOUS_ACTION ? -1 : 1);
                showControls();
            }
            case ACTIVATE -> activate(screen.controls.selected());
            case NEXT_EPISODE -> advanceNow();
            case PREVIOUS_EPISODE -> back();
            case STOP -> finish();
            case TOGGLE_PLAY, PLAY, PAUSE -> {
                setPlaying(key == PlayerRemote.PLAY || key == PlayerRemote.TOGGLE_PLAY && !progress.playing());
                if (progress.confirmed()) showControls();
            }
            case REWIND, FORWARD -> jump(key == PlayerRemote.REWIND ? -1 : 1, repeat);
        }
        return true;
    }

    @Override public void onBackPressed() {
        if (screen.controls.inMenu() && !failed && !recovery.waiting()) screen.controls.toggleMenu();
        else finish();
    }
}
