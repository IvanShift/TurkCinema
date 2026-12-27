package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Coalesces identical image requests. Recycled views only receive their current poster. */
final class Posters {
    private final ExecutorService io = Executors.newFixedThreadPool(4);
    private final ScheduledExecutorService measurements = Executors.newSingleThreadScheduledExecutor();
    private volatile PosterSizes sizes = new PosterSizes();
    private SharedPreferences storedSizes;
    private boolean savePending;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile OkHttpClient client;
    private final CinemaApp app;
    private final Map<String,List<WeakReference<ImageView>>> loading = new HashMap<>();
    private final LruCache<String, Bitmap> images = new LruCache<String, Bitmap>(
            (int)Math.min(Runtime.getRuntime().maxMemory()/8, 32L << 20)) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };

    Posters(OkHttpClient client, CinemaApp app) {
        route(client);
        this.app = app;
        // Restore before processing any fresh measurements. A cold grid can use adapter hints immediately.
        measurements.execute(() -> {
            storedSizes = app.getSharedPreferences("poster_sizes", Context.MODE_PRIVATE);
            Object saved = storedSizes.getAll().get("v1");
            if (saved instanceof String) sizes = PosterSizes.restore((String) saved);
        });
    }

    void route(OkHttpClient client) {
        this.client = client.newBuilder().followRedirects(false).build();
    }
    void trim() { images.evictAll(); }

    boolean wide(Show show) { return sizes.wide(app.sources, show); }

    private void measured(String host, String url, int width, int height) {
        measurements.execute(() -> {
            if (!sizes.record(host, url, width, height) || savePending) return;
            savePending = true;
            // Batch writes during scrolling. Only future layouts use the new measurements.
            measurements.schedule(() -> {
                savePending = false;
                storedSizes.edit().putString("v1", sizes.encode()).apply();
            }, 500, TimeUnit.MILLISECONDS);
        });
    }

    void bind(ImageView view, Show show) {
        Sources sources = app.sources;
        String key = show == null ? "" : sources.posterUrl(show);
        if (key.equals(view.getTag()) && view.getDrawable() != null) return;
        view.setTag(key);
        Bitmap cached = images.get(key);
        view.setImageBitmap(cached);
        if (cached != null || !PlayerRules.https(key)) return;
        List<WeakReference<ImageView>> targets = loading.computeIfAbsent(key, k -> new ArrayList<>());
        targets.add(new WeakReference<>(view));
        if (targets.size() > 1) return;
        io.execute(() -> {
            Bitmap bitmap = download(key, sources.address(show.source));
            main.post(() -> {
                loading.remove(key);
                if (bitmap == null) return;
                images.put(key, bitmap);
                for (WeakReference<ImageView> ref : targets) {
                    ImageView target = ref.get();
                    if (target != null && key.equals(target.getTag())) target.setImageBitmap(bitmap);
                }
            });
        });
    }

    private Bitmap download(String url, String source) {
        try {
            Request request = new Request.Builder().url(url).header("Referer", "https://" + source + "/").build();
            try (Response response = client.newCall(request).execute()) {
                if (!response.isSuccessful()) return null;
                final int limit = 4 * 1024 * 1024;
                byte[] bytes = response.peekBody(limit + 1).bytes();
                if (bytes.length > limit) return null;
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
                if (o.outWidth < 1 || o.outHeight < 1) return null;
                int width = o.outWidth, height = o.outHeight;
                o.inSampleSize = 1;
                while (Math.max(width, height) / o.inSampleSize > 920) o.inSampleSize *= 2;
                o.inJustDecodeBounds = false;
                o.inPreferredConfig = Bitmap.Config.RGB_565;
                Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
                if (bitmap != null) measured(source, url, width, height);
                return bitmap;
            }
        } catch (IOException | IllegalArgumentException unavailable) { return null; }
    }
}
