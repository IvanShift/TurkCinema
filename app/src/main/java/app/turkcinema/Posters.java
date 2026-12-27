package app.turkcinema;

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
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Coalesces identical image requests. Recycled views only receive their current poster. */
final class Posters {
    private final ExecutorService io = Executors.newFixedThreadPool(4);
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
    }

    void route(OkHttpClient client) {
        this.client = client.newBuilder().followRedirects(false).build();
    }
    void trim() { images.evictAll(); }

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
                o.inSampleSize = 1;
                while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 920) o.inSampleSize *= 2;
                o.inJustDecodeBounds = false;
                o.inPreferredConfig = Bitmap.Config.RGB_565;
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
            }
        } catch (IOException | IllegalArgumentException unavailable) { return null; }
    }
}
