package app.turkcinema;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.Collections;
import java.util.Locale;

/** One local marker per source, show and season. Episode numbers prevent skipping earlier parts. */
final class IntroMarker {
    enum Mode { OFF, ASK, AUTO }
    static final long MIN_MS = 5_000;
    private static final long MAX_MS = 20 * 60_000;
    final long end;
    final int episode;
    final String edition;
    final Mode mode;

    IntroMarker(long end, int episode, String edition) { this(end, episode, edition, Mode.ASK); }

    private IntroMarker(long end, int episode, String edition, Mode mode) {
        this.end = end;
        this.episode = episode;
        this.edition = edition;
        this.mode = mode;
    }

    IntroMarker with(Mode mode) { return new IntroMarker(end, episode, edition, mode); }

    static long limit(long duration) { return Math.min(MAX_MS, duration / 3); }
    static boolean valid(long end, long duration) { return end >= MIN_MS && end <= limit(duration); }

    static String key(Show show, Episode item) {
        // A provisional page reaches the native player only after exact live episode verification.
        boolean verifiedPage = Episode.PROVISIONAL.equals(item.label)
                && !item.url.isEmpty() && item.streams.isEmpty();
        if (!(item.confirmed() || verifiedPage) || item.season <= 0 || item.number <= 0) return null;
        return item.season + ":" + show.id();
    }

    /** An uncertain edit always asks, even if automatic skipping was selected. */
    static String edition(Stream stream) {
        if (EpisodeRoute.namedEdition(Collections.singletonList(stream))) return "";
        String origin = PlayerRules.https(stream.referer) ? stream.referer : stream.url;
        return PlayerRules.https(origin) ? URI.create(origin).getHost().toLowerCase(Locale.ROOT) : "";
    }

    String encoded() {
        try {
            return new JSONObject().put("end", end).put("episode", episode)
                    .put("edition", edition).put("mode", mode.name()).toString();
        } catch (JSONException invalid) { throw new IllegalStateException(invalid); }
    }

    static IntroMarker read(String raw) {
        if (raw == null) return null;
        try {
            JSONObject data = new JSONObject(raw);
            long end = data.getLong("end");
            int number = data.getInt("episode");
            if (number <= 0 || end < MIN_MS || end > MAX_MS) return null;
            return new IntroMarker(end, number, data.getString("edition"), Mode.valueOf(data.getString("mode")));
        } catch (JSONException | IllegalArgumentException invalid) { return null; }
    }
}
