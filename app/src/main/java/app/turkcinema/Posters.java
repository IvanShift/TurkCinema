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

import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Visible cards and prefetch share one request per URL. Recycled cards only accept their current URL. */
final class Posters {
    private static final class Image {
        final Bitmap bitmap;
        final long expires;

        Image(Bitmap bitmap, long expires) {
            this.bitmap = bitmap;
            this.expires = expires;
        }
    }

    private static final class Pending {
        final List<WeakReference<ImageView>> views = new ArrayList<>();
        final int generation;

        Pending(int generation) { this.generation = generation; }
    }

    private final ExecutorService io = Executors.newFixedThreadPool(4);
    private final ScheduledExecutorService measurements = Executors.newSingleThreadScheduledExecutor();
    private volatile PosterSizes sizes = new PosterSizes();
    private final SharedPreferences storedSizes;
    private boolean savePending;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile OkHttpClient client;
    private final CinemaApp app;
    private final PosterDisk disk;
    private volatile CacheOptions options;
    private volatile int generation;
    private final Map<String, Pending> loading = new HashMap<>();
    private final LruCache<String, Image> images = new LruCache<String, Image>(
            (int)Math.min(Runtime.getRuntime().maxMemory()/8, 32L << 20)) {
        @Override protected int sizeOf(String key, Image value) { return value.bitmap.getByteCount(); }
    };

    Posters(OkHttpClient client, CinemaApp app) {
        route(client);
        this.app = app;
        options = CacheOptions.read(app);
        disk = new PosterDisk(new File(app.getCacheDir(), "posters"), options.megabytes * 1024L * 1024,
                this::favoriteFiles);
        storedSizes = app.getSharedPreferences("poster_sizes", Context.MODE_PRIVATE);
        // A cold grid can use adapter hints before the size snapshot is restored.
        measurements.execute(() -> {
            synchronized (measurements) {
                Object saved = storedSizes.getAll().get("v1");
                if (saved instanceof String) sizes = PosterSizes.restore((String) saved);
            }
        });
        configure(options);
    }

    // Consult the latest stars only when eviction is necessary, never during scrolling.
    private Set<String> favoriteFiles() {
        Set<String> names = new HashSet<>();
        for (Show item : new Library(app).favorites())
            names.add(PosterDisk.name(app.sources.posterUrl(item)));
        return names;
    }

    void route(OkHttpClient client) {
        // PosterDisk owns the encoded bytes. Avoid storing the same body in the shared HTTP cache.
        this.client = client.newBuilder().cache(null).followRedirects(false).build();
    }

    void configure(CacheOptions selected) {
        options = selected;
        if (!selected.images) trim();
        io.execute(() -> {
            synchronized (disk) { disk.resize(options.megabytes * 1024L * 1024); }
        });
    }

    void trim() { images.evictAll(); }

    long diskBytes() { return disk.bytes(); }

    /** Called on a worker. An older request can finish painting its view but cannot refill a cleared cache. */
    void clear() {
        synchronized (disk) {
            synchronized (measurements) {
                generation++;
                savePending = false;
                sizes = new PosterSizes();
                storedSizes.edit().remove("v1").apply();
            }
            trim();
            disk.clear();
        }
    }

    boolean wide(Show show) { return sizes.wide(app.sources, show); }

    private void measured(String host, String url, int width, int height, int request) {
        measurements.execute(() -> {
            synchronized (measurements) {
                if (request != generation || !sizes.record(host, url, width, height) || savePending) return;
                savePending = true;
            }
            // Batch writes during scrolling. Only future layouts use the new measurements.
            measurements.schedule(() -> {
                synchronized (measurements) {
                    if (request != generation) return;
                    savePending = false;
                    storedSizes.edit().putString("v1", sizes.encode()).apply();
                }
            }, 500, TimeUnit.MILLISECONDS);
        });
    }

    void bind(ImageView view, Show show) { load(view, show); }

    void prefetch(Show show) {
        if (options.allowPrefetch() && loading.size() < 12) load(null, show);
    }

    private void load(ImageView view, Show show) {
        Sources sources = app.sources;
        String key = show == null ? "" : sources.posterUrl(show);
        Image cached = options.images ? images.get(key) : null;
        if (cached != null && cached.expires <= System.currentTimeMillis()) {
            images.remove(key);
            cached = null;
        }
        if (view != null) {
            if (key.equals(view.getTag()) && view.getDrawable() != null) return;
            view.setTag(key);
            view.setImageBitmap(cached == null ? null : cached.bitmap);
        }
        if (cached != null || !PlayerRules.https(key)) return;
        Pending active = loading.get(key);
        if (active != null && active.generation == generation) {
            if (view != null) active.views.add(new WeakReference<>(view));
            return;
        }
        Pending request = new Pending(generation);
        loading.put(key, request);
        if (view != null) request.views.add(new WeakReference<>(view));
        io.execute(() -> {
            Image image = fetch(key, sources.address(show.source), request.generation);
            main.post(() -> {
                if (!loading.remove(key, request) || image == null) return;
                synchronized (images) {
                    if (request.generation == generation && options.images && image.expires > System.currentTimeMillis())
                        images.put(key, image);
                }
                for (WeakReference<ImageView> ref : request.views) {
                    ImageView target = ref.get();
                    if (target != null && key.equals(target.getTag())) target.setImageBitmap(image.bitmap);
                }
            });
        });
    }

    private Image fetch(String url, String source, int generation) {
        try {
            if (options.images) {
                PosterDisk.Entry cached = disk.get(url, System.currentTimeMillis());
                if (cached != null) {
                    Image image = decode(url, source, cached.bytes, cached.expires, generation);
                    if (image != null) return image;
                    disk.discard(url);
                }
            }
            Request request = new Request.Builder().url(url).header("Accept", "image/*")
                    .header("Referer", "https://" + source + "/").build();
            try (Response response = client.newCall(request).execute()) {
                if (response.code() != 200) return null;
                byte[] bytes = response.peekBody(PosterDisk.MAX_IMAGE + 1).bytes();
                if (bytes.length > PosterDisk.MAX_IMAGE) return null;
                long expires = PosterDisk.expires(response.headers(), response.receivedResponseAtMillis());
                Image image = decode(url, source, bytes, expires, generation);
                synchronized (disk) {
                    if (image != null && options.images && generation == this.generation)
                        disk.put(url, bytes, expires, System.currentTimeMillis());
                }
                return image;
            }
        } catch (IOException | IllegalArgumentException unavailable) { return null; }
    }

    private Image decode(String url, String source, byte[] bytes, long expires, int request) {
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
        if (bitmap == null) return null;
        measured(source, url, width, height, request);
        return new Image(bitmap, expires);
    }
}
