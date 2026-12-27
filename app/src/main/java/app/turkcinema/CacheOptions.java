package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Keep the budget bounded even after restoring settings from a different release. */
final class CacheOptions {
    static final List<Integer> LIMITS = Collections.unmodifiableList(Arrays.asList(50, 100, 200, 500));
    private static final String LIMIT = "posterLimit", IMAGES = "posterCache", PREFETCH = "preload";
    final int megabytes;
    final boolean images, prefetch;

    CacheOptions(int megabytes, boolean images, boolean prefetch) {
        this.megabytes = LIMITS.contains(megabytes) ? megabytes : 100;
        this.images = images;
        this.prefetch = prefetch;
    }

    private static SharedPreferences settings(Context context) {
        return context.getSharedPreferences(Library.SETTINGS, Context.MODE_PRIVATE);
    }

    static CacheOptions read(Context context) { return from(settings(context).getAll()); }

    static CacheOptions from(Map<String, ?> prefs) {
        return new CacheOptions(prefs.get(LIMIT) instanceof Integer n ? n : 100,
                !Boolean.FALSE.equals(prefs.get(IMAGES)), !Boolean.FALSE.equals(prefs.get(PREFETCH)));
    }

    void save(Context context) {
        settings(context).edit().putInt(LIMIT, megabytes).putBoolean(IMAGES, images)
                .putBoolean(PREFETCH, prefetch).apply();
    }

    boolean allowPrefetch() { return images && prefetch; }
    CacheOptions toggleImages() { return new CacheOptions(megabytes, !images, prefetch); }
    CacheOptions togglePrefetch() { return new CacheOptions(megabytes, images, !prefetch); }
}
