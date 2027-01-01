package app.turkcinema;

import android.app.Application;
import android.app.ActivityManager;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import app.turkcinema.sources.Sources;
import app.turkcinema.updates.ApkInstaller;
import app.turkcinema.updates.ReleaseClient;
import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import okhttp3.Cache;
import okhttp3.OkHttpClient;
import org.json.JSONException;

/** Rebuild network clients from the original configuration when the route changes. */
public final class CinemaApp extends Application {
    private static final String LISTS = "json";
    // Catalogue matching must not wait behind slow provider sockets.
    final ExecutorService catalogue = Executors.newSingleThreadExecutor();
    final ExecutorService io = Executors.newFixedThreadPool(6);
    private OkHttpClient base, client;
    private final Handler main = new Handler(Looper.getMainLooper());
    final WebProxy webProxy = new WebProxy();
    OkHttpClient mediaProxy;
    volatile Sources sources;
    volatile SiteLists lists = SiteLists.NONE;
    /** Set while Home is on screen. */
    Runnable listsUpdated;
    private Map<String, String> routes;
    boolean pointerInput;
    final UpdateSchedule updateSchedule = new UpdateSchedule();
    Posters posters;
    private boolean lowRam, pressure;
    private int heapMb;
    private volatile boolean lightweight;

    boolean lightweight() { return lightweight; }

    void applyPerformance(PerformanceMode mode) {
        lightweight = mode.lightweight(lowRam, heapMb, pressure);
        if (posters != null) posters.applyPerformance();
    }

    @Override public void onCreate() {
        super.onCreate();
        base = new OkHttpClient.Builder()
                .cache(new Cache(new File(getCacheDir(), "http"), 64L * 1024 * 1024))
                .callTimeout(20, TimeUnit.SECONDS)
                .connectTimeout(8, TimeUnit.SECONDS)
                .followSslRedirects(false).build();
        PackageManager pm = getPackageManager();
        pointerInput = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
                && !pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK);
        ActivityManager memory = getSystemService(ActivityManager.class);
        if (memory != null) {
            lowRam = memory.isLowRamDevice();
            heapMb = memory.getMemoryClass();
        }
        Library library = new Library(this);
        try {
            lists = SiteLists.parse(savedLists().getString(LISTS, ""));
        } catch (JSONException missing) { /* Nothing was published yet, or a newer format is stored. */ }
        applyPerformance(library.performance());
        configureNetwork(library.proxy());
        io.execute(() -> ApkInstaller.cleanUp(ApkInstaller.directory(this), System.currentTimeMillis()));
    }

    private void configureNetwork(ProxySettings settings) {
        client = ProxyClient.apply(base, settings);
        // A streamed episode can last much longer than the catalogue call timeout.
        mediaProxy = settings.enabled() ? client.newBuilder().cache(null)
                .callTimeout(0, TimeUnit.SECONDS).build() : null;
        configureSources(new Library(this));
        if (posters == null) posters = new Posters(client, this);
        else posters.route(client);
        webProxy.apply(settings);
    }

    void useProxy(ProxySettings selected) {
        OkHttpClient previous = client;
        new Library(this).proxy(selected);
        configureNetwork(selected);
        // Closing an idle TLS socket can write to the network on Android 9.
        io.execute(() -> {
            previous.dispatcher().cancelAll();
            previous.connectionPool().evictAll();
        });
    }

    /** Test the draft without changing the active route or fetching an APK. */
    Future<?> checkProxy(ProxySettings selected, Consumer<Boolean> result) {
        return io.submit(() -> {
            boolean success = new ReleaseClient(ProxyClient.apply(base, selected)).reachable();
            if (!Thread.currentThread().isInterrupted()) main.post(() -> result.accept(success));
        });
    }

    void configureSources(Library library) {
        // The last sample is no longer representative after changing a proxy or mirror.
        if (sources != null) new SourceReports(this).forgetRoute();
        routes = lists.routes(library.addresses());
        sources = new Sources(client, routes);
    }

    SourceProbe newProbe(Library library, String site) {
        return new SourceProbe(client, lists.routes(library.addresses()), site);
    }

    private SharedPreferences savedLists() { return getSharedPreferences("siteLists", MODE_PRIVATE); }

    /** Fetch the published lists. Without an answer the last good copy stays in use. */
    void refreshLists() {
        io.execute(() -> {
            try {
                String json = newReleaseClient().lists();
                SiteLists next = SiteLists.parse(json);
                main.post(() -> {
                    lists = next;
                    savedLists().edit().putString(LISTS, json).apply();
                    if (listsUpdated != null) listsUpdated.run();
                });
            } catch (IOException | JSONException | RuntimeException unavailable) {
                // The next opening tries again.
            }
        });
    }

    /**
     * Switch to published addresses. Only Home asks for it: links of an open show or episode belong to the
     * address they came from and would stop working.
     */
    boolean followMoves() {
        Library library = new Library(this);
        if (lists.routes(library.addresses()).equals(routes)) return false;
        configureSources(library);
        return true;
    }

    ReleaseClient newReleaseClient() { return new ReleaseClient(client); }

    /** Only the catalogue uses the shared HTTP store. Older installations may also have artwork here. */
    long httpBytes() throws IOException { return base.cache().size(); }
    void clearHttp() throws IOException { base.cache().evictAll(); }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (!pressure && PerformanceMode.pressure(level)) {
            // Stay conservative until process restart. Activity recreation must not undo a warning.
            pressure = true;
            applyPerformance(new Library(this).performance());
        }
        if (posters != null && level >= TRIM_MEMORY_RUNNING_LOW) posters.trim();
    }
}
