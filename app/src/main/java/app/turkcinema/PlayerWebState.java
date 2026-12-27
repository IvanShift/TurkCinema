package app.turkcinema;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.regex.Pattern;

/** Confirm an initial seek before the first web sample can replace a library bookmark. */
final class PlayerWebState {
    enum Result { WAIT, AD, POSTER, NESTED, SEEK, SAMPLE, ERROR }

    private static final Pattern MISSING = Pattern.compile(
            "(?imu)^\\s*(?:404\\s*[-:]?\\s*(?:page\\s+)?not\\s+found\\b"
                    + "|(?:извините,?\\s*(?:но\\s+)?)?(?:данной\\s+)?страницы\\s+не\\s+существует"
                    + "|страница\\s+не\\s+найдена)");
    private static final int MAX_RESUME_POLLS = 40;
    private int resumePolls, errorPolls;
    private boolean restoring, seekSent, afterAd;
    private int readyState;
    private long previous = -1;
    String media;
    long position, duration;
    boolean playing, ended;

    PlayerWebState(long position) {
        this.position = position;
        restoring = position > 0;
    }

    boolean started(boolean wantPlay) {
        return wantPlay ? playing && readyState >= 2 && previous >= 0 && position > previous : !playing;
    }

    Result read(String result) {
        if (result == null || !result.startsWith("[") || result.length() > 2048) return Result.WAIT;
        try {
            JSONArray data = new JSONArray(result);
            // A player can briefly expose the expired ad's error or ended state while
            // replacing its video element. Neither event belongs to the episode.
            if ("error".equals(data.opt(0))) return ++errorPolls >= 6 ? Result.ERROR : Result.WAIT;
            errorPolls = 0;
            if ("ad".equals(data.opt(0))) {
                afterAd = true;
                previous = -1;
                seekSent = false;
                resumePolls = 0;
                return Result.AD;
            }
            if ("nested".equals(data.opt(0))) return Result.NESTED;
            if ("poster".equals(data.opt(0))) return Result.POSTER;
            if ("waiting".equals(data.opt(0))) return Result.WAIT;
            if ("page".equals(data.opt(0))) {
                boolean missing = MISSING.matcher(data.optString(1)).find()
                        || MISSING.matcher(data.optString(2)).find();
                return missing ? Result.ERROR : Result.WAIT;
            }
            double t = data.getDouble(0), d = data.optDouble(1, 0);
            if (!Double.isFinite(t) || !Double.isFinite(d) || t < 0 || t > 86400 || d < 0 || d > 86400) {
                return Result.WAIT;
            }
            long time = Math.round(t * 1000), length = Math.round(d * 1000);
            boolean active = data.getBoolean(2), finished = data.getBoolean(3), seeking = data.getBoolean(4);
            // A terminal frame cannot establish a new timeline, including one after a midroll.
            if (previous < 0 && finished) return Result.WAIT;
            if (afterAd && !restoring && position > 0) {
                if (seeking || length <= position)
                    return ++resumePolls > MAX_RESUME_POLLS ? Result.ERROR : Result.WAIT;
                // Some embeds replace the video and reset it. Others continue under the ad.
                restoring = time == 0 || time < position - 1500;
            }
            afterAd = false;
            if (restoring) {
                if (++resumePolls > MAX_RESUME_POLLS) return Result.ERROR;
                if (seeking || length <= position) return Result.WAIT;
                if (time == 0 || Math.abs(time - position) > 1500) {
                    if (seekSent) return Result.WAIT;
                    seekSent = true;
                    return Result.SEEK;
                }
                restoring = false;
            }
            if (seeking) return Result.WAIT;
            previous = position;
            position = time;
            readyState = data.optInt(5, 0);
            media = data.optString(6, "");
            duration = length;
            playing = active;
            ended = finished;
            return Result.SAMPLE;
        } catch (JSONException invalid) {
            return Result.WAIT;
        }
    }
}
