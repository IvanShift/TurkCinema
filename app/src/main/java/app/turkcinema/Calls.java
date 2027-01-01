package app.turkcinema;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Call;

/** Closing TLS to a proxy writes to the network. Android forbids that on the main thread. */
public final class Calls {
    private static final ExecutorService CLOSER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "call-cancel");
        thread.setDaemon(true);
        return thread;
    });

    private Calls() {}

    public static void cancel(Call call) { CLOSER.execute(call::cancel); }
}
