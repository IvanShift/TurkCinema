package app.turkcinema;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.regex.Pattern;

/** Confirm an initial seek before the first web sample can replace a library bookmark. */
final class PlayerWebState {
    enum Result { WAIT, SEEK, SAMPLE, ERROR }

    private static final Pattern MISSING = Pattern.compile(
            "(?imu)^\\s*(?:404\\s*[-:]?\\s*(?:page\\s+)?not\\s+found\\b"
                    + "|(?:извините,?\\s*(?:но\\s+)?)?(?:данной\\s+)?страницы\\s+не\\s+существует"
                    + "|страница\\s+не\\s+найдена)");
    private static final int MAX_RESUME_POLLS = 40;
    private int resumePolls;
    private boolean restoring, seekSent;
    long position, duration;
    boolean playing, ended;

    PlayerWebState(long position) {
        this.position = position;
        restoring = position > 0;
    }

    Result read(String result) {
        if (result == null || !result.startsWith("[") || result.length() > 2048) return Result.WAIT;
        try {
            JSONArray data = new JSONArray(result);
            if ("page".equals(data.opt(0))) {
                boolean missing = MISSING.matcher(data.optString(1)).find()
                        || MISSING.matcher(data.optString(2)).find();
                return missing ? Result.ERROR : Result.WAIT;
            }
            if ("error".equals(data.opt(0))) return Result.ERROR;
            double t = data.getDouble(0), d = data.optDouble(1, 0);
            if (!Double.isFinite(t) || !Double.isFinite(d) || t < 0 || t > 86400 || d < 0 || d > 86400) {
                return Result.WAIT;
            }
            long time = Math.round(t * 1000), length = Math.round(d * 1000);
            boolean active = data.getBoolean(2), finished = data.getBoolean(3), seeking = data.getBoolean(4);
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
            position = time;
            duration = length;
            playing = active;
            ended = finished;
            return Result.SAMPLE;
        } catch (JSONException invalid) {
            return Result.WAIT;
        }
    }
}
