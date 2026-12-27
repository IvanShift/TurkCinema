package app.turkcinema;

import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Only the newest screen request may update the catalogue. Submit and cancel on the UI thread. */
final class CatalogueTasks {
    private volatile int revision;
    private final Executor worker, main;

    CatalogueTasks(Executor worker, Executor main) {
        this.worker = worker;
        this.main = main;
    }

    void cancel() { revision++; }

    <T> void submit(Supplier<T> compute, Consumer<T> display) {
        int request = ++revision;
        worker.execute(() -> {
            if (request != revision) return;
            T value = compute.get();
            if (request == revision) main.execute(() -> {
                if (request == revision) display.accept(value);
            });
        });
    }
}
