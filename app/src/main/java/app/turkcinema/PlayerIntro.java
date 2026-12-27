package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.widget.Toast;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Season markers are local to this device. Only a seekable native episode owns an intro action. */
final class PlayerIntro {
    final PlayerPrompt prompt;
    private final PlayerActivity host;
    private final SharedPreferences storage;
    private final PlayerOptions options;
    private final Runnable changed;
    private final List<String> modes;
    private String key, edition;
    private Episode episode;
    private boolean fresh;
    private IntroMarker marker;
    private PlayerNative player;
    private IntroSession session;
    private int seconds = -1;

    PlayerIntro(PlayerActivity host, PlayerOptions options, Runnable changed) {
        this.host = host;
        this.options = options;
        this.changed = changed;
        prompt = new PlayerPrompt(host, R.string.intro_skip, this::skip, this::dismiss);
        storage = host.getSharedPreferences("seasonIntros", Context.MODE_PRIVATE);
        modes = Arrays.asList(host.getResources().getStringArray(R.array.intro_modes));
    }

    void enter(Show show, Episode episode, boolean fresh) {
        release();
        this.episode = episode;
        this.fresh = fresh;
        key = IntroMarker.key(show, episode);
        marker = key == null ? null : IntroMarker.read(storage.getString(key, null));
    }

    /** Called once on the first confirmed sample, including after an engine switch. */
    void bind(PlayerNative video, Stream stream, boolean alternate) {
        if (key != null && !alternate && video != null && stream != null) {
            player = video;
            edition = IntroMarker.edition(stream);
            session = new IntroSession(marker, episode.number, fresh, edition);
        }
        fresh = false;
    }

    void release() {
        if (session != null) dismiss();
        player = null;
    }

    void dismiss() {
        fresh = false;
        session = null;
        seconds = -1;
        prompt.hide();
    }

    String label() {
        if (player == null || !player.canSkipIntro()) return null;
        String label = host.getString(R.string.intro);
        return marker == null ? label : host.getString(R.string.pref_value, label, PlayerRules.time(marker.end));
    }

    void choose() {
        dismiss();
        if (label() == null) return;
        // Freeze the displayed position when opening the menu, even if video keeps playing.
        long end = player.position();
        List<String> entries = new ArrayList<>();
        entries.add(host.getString(R.string.intro_remember, PlayerRules.time(end)));
        if (marker != null) {
            entries.add(host.getString(R.string.intro_mode, modes.get(marker.mode.ordinal())));
            entries.add(host.getString(R.string.intro_reset, PlayerRules.time(marker.end)));
        }
        options.choose(host.getString(R.string.intro_season, episode.season), entries, -1, selected -> {
            if (label() == null) return;
            if (selected == 0) remember(end);
            else if (selected == 1) {
                options.choose(host.getString(R.string.intro_behavior), modes, marker.mode.ordinal(), index -> {
                    if (label() != null) store(marker.with(IntroMarker.Mode.values()[index]));
                });
            } else store(null);
        });
    }

    private void remember(long end) {
        long length = player.duration();
        if (!IntroMarker.valid(end, length)) {
            String range = host.getString(R.string.intro_range, PlayerRules.time(IntroMarker.MIN_MS),
                    PlayerRules.time(IntroMarker.limit(length)));
            Toast.makeText(host, range, Toast.LENGTH_LONG).show();
            return;
        }
        IntroMarker point = new IntroMarker(end, episode.number, edition);
        store(marker == null ? point : point.with(marker.mode));
        Toast.makeText(host, host.getString(R.string.intro_saved, PlayerRules.time(end),
                modes.get(marker.mode.ordinal())), Toast.LENGTH_LONG).show();
    }

    private void store(IntroMarker point) {
        marker = point;
        if (point == null) storage.edit().remove(key).apply();
        else storage.edit().putString(key, point.encoded()).apply();
        changed.run();
    }

    private boolean playable() {
        return player != null && host.hasWindowFocus() && !host.isFinishing()
                && player.playing() && player.canSkipIntro();
    }

    void update(boolean active) {
        if (session == null) return;
        long now = SystemClock.elapsedRealtime();
        switch (session.sample(player.position(), player.duration(), now, active && playable())) {
            case NONE -> dismiss();
            case SEEK -> {
                dismiss();
                host.seek(marker.end);
            }
            case COUNTDOWN -> {
                int left = session.remaining(now);
                if (seconds == left) return;
                seconds = left;
                String label = host.getString(R.string.intro_countdown, PlayerRules.time(marker.end), left);
                prompt.present(PlayerPrompt.Kind.AUTO, label, host.getString(R.string.intro_cancel_hint, label));
            }
            case OFFER -> {
                if (seconds == 0) return;
                seconds = 0;
                String label = host.getString(R.string.intro_until, PlayerRules.time(marker.end));
                prompt.present(PlayerPrompt.Kind.INTRO, label, host.getString(R.string.intro_choose_hint, label));
            }
        }
    }

    private void skip() {
        if (session == null || !playable()) return;
        long target = session.skip(player.position(), player.duration());
        dismiss();
        if (target > 0) host.seek(target);
    }
}
