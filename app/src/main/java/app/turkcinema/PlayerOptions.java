package app.turkcinema;

import android.os.SystemClock;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import app.turkcinema.PlayerControls.Action;

/** Playback choices belong to the player that displayed them. Closing releases the selection callback. */
final class PlayerOptions {
    static final int[] SIZES = {R.string.player_fit, R.string.player_zoom, R.string.player_stretch};
    private final PlayerActivity host;
    private final PlayerControls controls;
    private final PlayerPreferences preferences;
    private final PlaybackTiming sleep;
    private final Runnable changed;
    final PlayerPicker picker;
    private int speed;

    PlayerOptions(PlayerActivity host, PlayerControls controls, PlayerPreferences preferences,
                  PlaybackTiming sleep, Runnable changed) {
        this.host = host;
        picker = new PlayerPicker(host);
        this.controls = controls;
        this.preferences = preferences;
        this.sleep = sleep;
        this.changed = changed;
        speed = preferences.speed();
    }

    void close() {
        picker.close();
    }

    void choose(String title, List<String> labels, int current, IntConsumer selection) {
        picker.show(title, labels, current, selection);
    }

    private String quality(PlayerNative video, PlayerPlan plan) {
        if (video == null) return null;
        if (video.qualityLabel() != null) return video.qualityLabel();
        return plan.qualities().size() > 1 ? plan.stream().label : null;
    }

    private String value(int name, String detail) {
        return detail == null ? null : host.getString(R.string.pref_value, host.getString(name), detail);
    }

    void render(PlayerNative video, PlayerPlan plan, int size, boolean timeline, String intro) {
        boolean media = timeline && video != null;
        controls.option(Action.QUALITY, media ? value(R.string.player_quality, quality(video, plan)) : null);
        controls.option(Action.SIZE, timeline ? host.getString(SIZES[size]) : null);
        controls.option(Action.STREAM, plan.playerCount() > 1
                ? host.getString(R.string.player_stream, plan.playerNumber(), plan.playerCount()) : null);
        controls.option(Action.NEXT, host.getString(R.string.player_next));
        controls.option(Action.EXTERNAL, plan.externalUrl() == null ? null : host.getString(R.string.player_external));
        controls.option(Action.SPEED, media ? value(R.string.playback_speed, PlaybackMenu.rate(speed)) : null);
        controls.option(Action.AUDIO, media && video.tracks(false) != null
                ? host.getString(R.string.playback_audio) : null);
        controls.option(Action.CAPTIONS, media && video.tracks(true) != null
                ? host.getString(R.string.playback_subtitles) : null);
        controls.option(Action.SLEEP, timeline ? host.getString(R.string.playback_sleep)
                + (sleep.deadline == 0 ? "" : " ✓") : null);
        controls.option(Action.INTRO, media ? intro : null);
        controls.ready(timeline);
    }

    int speed() { return speed; }

    void chooseSpeed(PlayerNative video) {
        if (video == null) return;
        List<String> labels = new ArrayList<>();
        for (int rate : PlaybackTiming.SPEEDS) labels.add(PlaybackMenu.rate(rate));
        choose(host.getString(R.string.playback_speed), labels, PlaybackTiming.SPEEDS.indexOf(speed), index -> {
            speed = PlaybackTiming.SPEEDS.get(index);
            video.speed(speed);
            preferences.speed(speed);
            changed.run();
        });
    }

    void chooseTrack(PlayerNative video, boolean captions) {
        PlayerTracks tracks = video == null ? null : video.tracks(captions);
        if (tracks == null) return;
        int title = captions ? R.string.playback_subtitles : R.string.playback_audio;
        choose(host.getString(title), tracks.labels, tracks.selected, index -> video.selectTrack(tracks, index));
    }

    void chooseSleep(Runnable arm) {
        List<String> labels = new ArrayList<>();
        for (int minutes : PlaybackTiming.SLEEP)
            labels.add(minutes == 0 ? host.getString(R.string.off_label) : minutes == PlaybackTiming.END
                    ? host.getString(R.string.playback_end) : host.getString(R.string.refresh_minutes, minutes));
        int remaining = sleep.minutes(SystemClock.elapsedRealtime());
        String title = host.getString(R.string.playback_sleep);
        if (remaining > 0) title += " · " + host.getString(R.string.refresh_minutes, remaining);
        choose(title, labels, PlaybackTiming.SLEEP.indexOf(remaining), index -> {
            sleep.sleep(PlaybackTiming.SLEEP.get(index), SystemClock.elapsedRealtime());
            arm.run();
            changed.run();
        });
    }

    void chooseQuality(PlayerNative player, PlayerPlan plan, IntConsumer switchTo) {
        String current = quality(player, plan);
        if (current == null) return;
        boolean adaptive = player.qualityLabel() != null;
        Map<String, Integer> choices = adaptive ? player.qualities() : plan.qualities();
        List<String> labels = new ArrayList<>(choices.keySet());
        choose(host.getString(R.string.player_quality), labels, labels.indexOf(current), index -> {
            int value = choices.get(labels.get(index));
            if (adaptive) {
                player.selectQuality(value);
                changed.run();
            } else if (value != plan.index()) switchTo.accept(value);
        });
    }

    void external(String url, Runnable launched) {
        if (url == null) return;
        Map<String, String> apps = preferences.installed(url);
        if (apps.isEmpty()) {
            Toast.makeText(host, R.string.player_missing, Toast.LENGTH_LONG).show();
            return;
        }
        List<String> ids = new ArrayList<>(apps.keySet());
        choose(host.getString(R.string.player_external), new ArrayList<>(apps.values()), 0, index -> {
            if (preferences.launch(host, ids.get(index), url)) launched.run();
            else Toast.makeText(host, R.string.player_missing, Toast.LENGTH_LONG).show();
        });
    }
}
