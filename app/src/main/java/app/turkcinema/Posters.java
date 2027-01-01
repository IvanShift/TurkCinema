package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;

import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Visible cards and prefetch share one request per URL. Recycled cards only accept their current URL. */
final class Posters {
    private static final class Image {
        final Bitmap bitmap;
        final long expires;
        final int edge;

        Image(Bitmap bitmap, long expires, int edge) {
            this.bitmap = bitmap;
            this.expires = expires;
            this.edge = edge;
        }
    }

    // The target lives on the ImageView. Neither the cache nor the queue keeps an Activity alive.
    private final class Target implements View.OnLayoutChangeListener, View.OnAttachStateChangeListener {
        String url = "", source;
        int displayed;
        boolean paused;

        Target(ImageView view) {
            view.setTag(this);
            view.addOnLayoutChangeListener(this);
            view.addOnAttachStateChangeListener(this);
        }

        @Override public void onViewDetachedFromWindow(View v) {
            queue.detach(url, (ImageView) v);
        }

        @Override public void onViewAttachedToWindow(View v) {
            load((ImageView) v, this);
        }

        @Override public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                             int oldLeft, int oldTop, int oldRight, int oldBottom) {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)
                load((ImageView) v, this);
        }

        void show(ImageView view, Image image) {
            displayed = image.edge;
            view.setImageBitmap(image.bitmap);
        }
    }

    private final PosterQueue<ImageView> queue = new PosterQueue<>();
    private WeakReference<ImageView> selected = new WeakReference<>(null);
    private final ExecutorService io = Executors.newFixedThreadPool(PosterQueue.WORKERS);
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
    private static final int ICON_EDGE = 256;
    private static final long HEAP = Runtime.getRuntime().maxMemory();
    private final LruCache<String, Image> images = new LruCache<String, Image>(PosterDecode.cacheBytes(HEAP, false)) {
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
        applyPerformance();
        io.execute(() -> {
            synchronized (disk) { disk.resize(options.megabytes * 1024L * 1024); }
        });
    }

    /** Apply the current runtime mode on the main thread without changing preferences or disk files. */
    void applyPerformance() {
        boolean lightweight = app.lightweight();
        int limit = PosterDecode.cacheBytes(HEAP, lightweight);
        if (images.maxSize() != limit) images.resize(limit);
        queue.performance(lightweight, options.allowPrefetch());
        drain();
    }

    void trim() {
        queue.trim();
        images.evictAll();
    }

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
            images.evictAll();
            disk.clear();
        }
    }

    boolean wide(Show show) { return sizes.wide(app.sources, show); }

    /** Worker-only encoded image for a system screen, which cannot use the app's proxy or cache. */
    byte[] original(Show show) {
        String url = app.sources.posterUrl(show);
        if (!PlayerRules.https(url)) return null;
        PosterDisk.Entry saved = options.images ? disk.get(url, System.currentTimeMillis()) : null;
        if (saved != null) return saved.bytes;
        try {
            PosterDisk.Entry loaded = fetch(url, app.sources.address(show.source), call -> {});
            if (loaded == null) return null;
            synchronized (disk) {
                if (options.images) disk.put(url, loaded.bytes, loaded.expires, System.currentTimeMillis());
            }
            return loaded.bytes;
        } catch (IOException | IllegalArgumentException unavailable) { return null; }
    }

    /** A notification must not wait for the network. Saved shows keep their posters on disk the longest. */
    Bitmap icon(Show show) {
        PosterDisk.Entry saved = disk.get(app.sources.posterUrl(show), System.currentTimeMillis());
        if (saved == null) return null;
        BitmapFactory.Options size = new BitmapFactory.Options();
        size.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(saved.bytes, 0, saved.bytes.length, size);
        size.inSampleSize = PosterDecode.sample(Math.max(size.outWidth, size.outHeight), ICON_EDGE);
        size.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(saved.bytes, 0, saved.bytes.length, size);
    }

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

    void bind(ImageView view, Show show) {
        Target target = view.getTag() instanceof Target t ? t : new Target(view);
        Sources sources = app.sources;
        String key = show == null ? "" : sources.posterUrl(show);
        if (!key.equals(target.url)) {
            queue.detach(target.url, view);
            target.url = key;
            target.source = show == null ? "" : sources.address(show.source);
            if (selected.get() == view) selected.clear();
            target.displayed = 0;
            view.setImageBitmap(null);
        }
        target.paused = false;
        load(view, target);
    }

    /** A failed download leaves the view empty. Binding the same show again retries it. */
    boolean missing(ImageView view) {
        return view.getTag() instanceof Target target && target.displayed == 0 && !target.url.isEmpty();
    }

    /** Keep the last artwork on screen until the next preview settles. */
    void detach(ImageView view) {
        if (view.getTag() instanceof Target target) {
            target.paused = true;
            queue.detach(target.url, view);
        }
    }

    void prioritize(ImageView view) {
        if (view.getTag() instanceof Target target) {
            if (selected.get() != view) selected = new WeakReference<>(view);
            queue.prioritize(target.url, view);
        }
    }

    void cancelPrefetch() { queue.cancelPrefetch(); }

    void prefetch(Show show, int width, int height) {
        if (!queue.allowsPrefetch()) return;
        String key = app.sources.posterUrl(show);
        int edge = PosterDecode.edge(width, height, false);
        if (!PlayerRules.https(key) || cached(key, edge) != null) return;
        queue.request(key, app.sources.address(show.source), generation, edge, null, false);
        drain();
    }

    private void load(ImageView view, Target target) {
        if (target.paused || target.url.isEmpty() || !view.isAttachedToWindow()) return;
        boolean backdrop = view.getScaleType() == ImageView.ScaleType.MATRIX;
        int edge = PosterDecode.edge(view.getWidth(), view.getHeight(), backdrop);
        if (edge <= target.displayed || !PlayerRules.https(target.url)) return;
        Image image = cached(target.url, edge);
        if (image != null) {
            target.show(view, image);
            return;
        }
        queue.request(target.url, target.source, generation, edge, view, backdrop || selected.get() == view);
        drain();
    }

    private Image cached(String url, int edge) {
        Image image = options.images ? images.get(url) : null;
        if (image == null) return null;
        if (image.expires > System.currentTimeMillis()) return image.edge >= edge ? image : null;
        images.remove(url);
        return null;
    }

    private void drain() {
        for (PosterQueue.Job<ImageView> job; (job = queue.take()) != null;) start(job, null);
    }

    private void start(PosterQueue.Job<ImageView> job, PosterDisk.Entry original) {
        io.execute(() -> {
            PosterDisk.Entry bytes = original;
            Image image = null;
            try {
                if (!job.cancelled && bytes == null && options.images) {
                    bytes = disk.get(job.url, System.currentTimeMillis());
                    if (bytes != null) {
                        image = decode(job, bytes);
                        if (image == null && !job.cancelled) disk.discard(job.url);
                    }
                }
                if (image == null && !job.cancelled) {
                    boolean download = original == null;
                    if (download) bytes = fetch(job.url, job.source, call -> job.onCancel(() -> Calls.cancel(call)));
                    if (bytes != null && !job.cancelled) image = decode(job, bytes);
                    if (download && image != null) {
                        synchronized (disk) {
                            if (!job.cancelled && options.images && job.generation == generation)
                                disk.put(job.url, bytes.bytes, bytes.expires, System.currentTimeMillis());
                        }
                    }
                }
            } catch (IOException | IllegalArgumentException unavailable) {
                // A failed poster must not block the remaining queue.
            } finally {
                Image result = image;
                PosterDisk.Entry encoded = bytes;
                main.post(() -> complete(job, result, encoded));
            }
        });
    }

    private void complete(PosterQueue.Job<ImageView> job, Image image, PosterDisk.Entry encoded) {
        // A larger view joined after decode started. Reuse the same response even for no-store images.
        if (!job.cancelled && image != null && image.edge < job.edge) {
            start(job, encoded);
            return;
        }
        if (queue.finish(job) && image != null) {
            synchronized (images) {
                if (job.retain && job.generation == generation && options.images && image.expires > System.currentTimeMillis())
                    images.put(job.url, image);
            }
            for (ImageView view : job.views) {
                if (view.getTag() instanceof Target target && job.url.equals(target.url) && !target.paused)
                    target.show(view, image);
            }
        }
        drain();
    }

    private PosterDisk.Entry fetch(String url, String source, Consumer<Call> started) throws IOException {
        Request request = new Request.Builder().url(url).header("Accept", "image/*")
                .header("Referer", "https://" + source + "/").build();
        Call call = client.newCall(request);
        started.accept(call);
        try (Response response = call.execute()) {
            if (response.code() != 200) return null;
            byte[] bytes = response.peekBody(PosterDisk.MAX_IMAGE + 1).bytes();
            if (bytes.length > PosterDisk.MAX_IMAGE) return null;
            long expires = PosterDisk.expires(response.headers(), response.receivedResponseAtMillis());
            return new PosterDisk.Entry(bytes, expires);
        }
    }

    private Image decode(PosterQueue.Job<ImageView> job, PosterDisk.Entry original) {
        byte[] bytes = original.bytes;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        if (o.outWidth < 1 || o.outHeight < 1 || job.cancelled) return null;
        int width = o.outWidth, height = o.outHeight;
        int edge = job.edge;
        int longest = Math.max(width, height);
        o.inSampleSize = PosterDecode.sample(longest, edge);
        o.inJustDecodeBounds = false;
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        if (bitmap == null || job.cancelled) return null;
        measured(job.source, job.url, width, height, job.generation);
        // Power-of-two decoding bounds peak memory. Scale the remaining excess before GPU upload.
        int big = Math.max(bitmap.getWidth(), bitmap.getHeight());
        if (big > edge) {
            bitmap = Bitmap.createScaledBitmap(bitmap, PosterDecode.scaled(bitmap.getWidth(), big, edge),
                    PosterDecode.scaled(bitmap.getHeight(), big, edge), true);
        }
        return new Image(bitmap, original.expires, longest <= edge ? Integer.MAX_VALUE : edge);
    }
}
