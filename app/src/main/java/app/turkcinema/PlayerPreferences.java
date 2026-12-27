package app.turkcinema;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Built-ins use fixed IDs. Installed players are stored by component, never by translated label. */
final class PlayerPreferences {
    static final String MEDIA3 = "media3", WEB = "web";
    private static final String PLAYER = "defaultPlayer", SKIP_ADS = "skipAds";
    private static final String QUALITY = "startQuality", TIMEOUT = "startTimeout";
    private static final String SPEED = "playbackSpeed", STEP = "seekStep";
    private final SharedPreferences prefs;
    private final Context context;
    private final PackageManager packages;

    PlayerPreferences(Context host) {
        context = host;
        packages = host.getPackageManager();
        prefs = host.getSharedPreferences(Library.SETTINGS, Context.MODE_PRIVATE);
    }

    String audioKey() { return prefs.getString("audioChoice", ""); }
    void audioKey(String key) { prefs.edit().putString("audioChoice", key).apply(); }

    String preferred() { return prefs.getString(PLAYER, MEDIA3); }
    void select(String id) { prefs.edit().putString(PLAYER, id).apply(); }
    boolean skipAds() { return prefs.getBoolean(SKIP_ADS, true); }
    void toggleSkipAds() { prefs.edit().putBoolean(SKIP_ADS, !skipAds()).apply(); }

    PlaybackPolicy quality() { return PlaybackPolicy.read(prefs.getAll().get(QUALITY)); }
    void quality(PlaybackPolicy policy) { prefs.edit().putString(QUALITY, policy.name()).apply(); }
    int timeout() { return PlaybackPolicy.seconds(prefs.getAll().get(TIMEOUT)); }
    void timeout(int seconds) { prefs.edit().putInt(TIMEOUT, PlaybackPolicy.seconds(seconds)).apply(); }

    int speed() { return PlaybackTiming.speed(prefs.getAll().get(SPEED)); }
    void speed(int percent) { prefs.edit().putInt(SPEED, PlaybackTiming.speed(percent)).apply(); }
    int step() { return PlaybackTiming.step(prefs.getAll().get(STEP)); }
    void step(int seconds) { prefs.edit().putInt(STEP, PlaybackTiming.step(seconds)).apply(); }

    Map<String, String> options() {
        Map<String, String> choices = new LinkedHashMap<>();
        choices.put(MEDIA3, context.getString(R.string.pref_media3));
        choices.put(WEB, context.getString(R.string.pref_web));
        Set<String> apps = new HashSet<>();
        // Local intent matching only. A player may register path filters for specific formats.
        for (String extension : new String[]{"m3u8", "mp4", "mpd", "webm"}) {
            Intent sample = video("https://media.invalid/sample." + extension);
            for (Map.Entry<String, String> entry : handlers(sample).entrySet()) {
                String packageName = ComponentName.unflattenFromString(entry.getKey()).getPackageName();
                if (apps.add(packageName)) choices.put(entry.getKey(), entry.getValue());
            }
        }
        return choices;
    }

    private static Intent video(String url) {
        return new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*");
    }

    private static boolean acceptsVideo(IntentFilter filter) {
        if (filter == null || !filter.hasCategory(Intent.CATEGORY_DEFAULT)) return false;
        // Android can represent the video/* wildcard by just its major type.
        for (int i = 0; i < filter.countDataTypes(); i++) {
            String mime = filter.getDataType(i);
            if ("video".equals(mime) || mime.startsWith("video/")) return true;
        }
        return false;
    }

    Map<String, String> installed(String url) {
        return handlers(video(url));
    }

    private Map<String, String> handlers(Intent request) {
        Map<String, String> players = new LinkedHashMap<>();
        List<ResolveInfo> matches;
        try {
            // MATCH_DEFAULT_ONLY can return just the TV placeholder. Inspect the declared filter.
            matches = packages.queryIntentActivities(request, PackageManager.GET_RESOLVED_FILTER | PackageManager.MATCH_ALL);
        } catch (SecurityException restricted) {
            return players;
        }
        for (ResolveInfo result : matches) {
            ActivityInfo info = result.activityInfo;
            if (info == null) continue;
            ComponentName id = new ComponentName(info.packageName, info.name);
            // Android TV's placeholder matches video intents even when no player is installed.
            if (!info.exported || !info.enabled || info.applicationInfo == null || !info.applicationInfo.enabled
                    || "com.android.tv.frameworkpackagestubs".equals(info.packageName)
                    || (info.applicationInfo.flags & ApplicationInfo.FLAG_SUSPENDED) != 0
                    || context.getPackageName().equals(info.packageName)
                    || (info.permission != null
                        && context.checkSelfPermission(info.permission) != PackageManager.PERMISSION_GRANTED)
                    || !acceptsVideo(result.filter)) continue;
            String label = info.applicationInfo.loadLabel(packages)
                    .toString().replaceAll("[\\p{Cf}\\s]+", " ").trim();
            players.put(id.flattenToString(), label.isEmpty() ? id.getPackageName() : label);
        }
        return players;
    }

    /** Callers supply only direct streams. Recheck eligibility against the actual URL before launch. */
    boolean launch(Activity host, String choice, String url) {
        if (choice == null || MEDIA3.equals(choice) || WEB.equals(choice)) return false;
        if (!PlayerRules.external(url, false) || host.isFinishing() || host.isDestroyed()) return false;
        try {
            if (!installed(url).containsKey(choice)) return false;
            host.startActivity(video(url).setComponent(ComponentName.unflattenFromString(choice)));
            ((CinemaApp) host.getApplication()).updateSchedule.expectExternalReturn();
            return true;
        } catch (RuntimeException unavailable) {
            // Installation, component or user profile may have changed since the preferences dialog.
            return false;
        }
    }
}
