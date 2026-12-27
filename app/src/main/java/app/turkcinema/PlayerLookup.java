package app.turkcinema;

import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One pending player request. Only its IO work leaves the UI thread. */
final class PlayerLookup {
    interface Load<T> { T run() throws IOException; }

    private final ExecutorService workers;
    private final Executor main;
    private final BooleanSupplier active;
    private Future<?> pending;
    private int generation;

    PlayerLookup(ExecutorService workers, Executor main, BooleanSupplier active) {
        this.workers = workers;
        this.main = main;
        this.active = active;
    }

    int generation() { return generation; }

    void cancel() {
        generation++;
        if (pending != null) pending.cancel(true);
        pending = null;
    }

    <T> void submit(Load<T> load, Consumer<T> success, Consumer<Exception> failure) {
        cancel();
        int request = generation;
        pending = workers.submit(() -> {
            try {
                T value = load.run();
                deliver(request, () -> success.accept(value));
            } catch (IOException | RuntimeException error) {
                deliver(request, () -> failure.accept(error));
            }
        });
    }

    private void deliver(int request, Runnable result) {
        // Future cancellation cannot recall a result already posted to the main thread.
        main.execute(() -> {
            if (request != generation) return;
            pending = null;
            // Back can mark the Activity as finishing before onStop cancels this generation.
            if (active.getAsBoolean()) result.run();
        });
    }
}
