package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;

/** Aggregate native start statistics by active domain. Never persist media URLs or watched titles. */
final class RouteHistory {
    private final SharedPreferences data;

    RouteHistory(Context context) {
        data = context.getSharedPreferences("source_reliability", Context.MODE_PRIVATE);
    }

    int score(String host) {
        return score(data.getInt(host + ".ok", 0), data.getInt(host + ".failed", 0),
                data.getInt(host + ".startup", 0), data.getInt(host + ".height", 0));
    }

    static int score(int ok, int failed, int startup, int height) {
        // A previously untried source starts neutral. Reliability outweighs speed and resolution.
        return (ok + 1) * 10000 / (ok + failed + 2)
                - Math.min(300, startup / 50) + Math.min(50, height / 30);
    }

    void record(String host, boolean success, long elapsed, int height) {
        int ok = data.getInt(host + ".ok", 0), failed = data.getInt(host + ".failed", 0);
        if (ok + failed >= 32) { ok /= 2; failed /= 2; }
        SharedPreferences.Editor edit = data.edit();
        if (success) {
            int start = (int) Math.max(0, Math.min(120000, elapsed));
            int previous = data.getInt(host + ".startup", start);
            edit.putInt(host + ".startup", (previous * 3 + start) / 4);
            if (height > 0) edit.putInt(host + ".height", height);
            ok++;
        } else failed++;
        edit.putInt(host + ".ok", ok).putInt(host + ".failed", failed).apply();
    }
}
