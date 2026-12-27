package app.turkcinema;

import android.app.Application;
import android.content.pm.PackageManager;
import app.turkcinema.sources.Sources;
import app.turkcinema.updates.ReleaseClient;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import okhttp3.Cache;
import okhttp3.OkHttpClient;

/** One HTTP cache and connection pool for the entire application. */
public final class CinemaApp extends Application {
    final ExecutorService io = Executors.newFixedThreadPool(6);
    private OkHttpClient client;
    volatile Sources sources;
    boolean pointerInput;
    final UpdateSchedule updateSchedule = new UpdateSchedule();
    Posters posters;

    @Override public void onCreate() {
        super.onCreate();
        client = new OkHttpClient.Builder()
                .cache(new Cache(new File(getCacheDir(), "http"), 64L * 1024 * 1024))
                .callTimeout(20, TimeUnit.SECONDS)
                .connectTimeout(8, TimeUnit.SECONDS)
                .followSslRedirects(false).build();
        PackageManager pm = getPackageManager();
        pointerInput = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
                && !pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK);
        configureSources(new Library(this));
        posters = new Posters(client, this);
    }

    void configureSources(Library library) { sources = new Sources(client, library.addresses()); }

    ReleaseClient newReleaseClient() { return new ReleaseClient(client); }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) posters.trim();
    }
}
