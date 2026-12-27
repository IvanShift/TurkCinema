package app.turkcinema;

import java.util.function.Consumer;

/** UI-thread only. Merge bursts of callbacks without postponing an earlier scheduled paint. */
final class FeedRefresh implements Runnable {
    private final Consumer<Runnable> schedule, remove;
    private final Runnable render;
    private boolean pending;

    FeedRefresh(Consumer<Runnable> schedule, Consumer<Runnable> remove, Runnable render) {
        this.schedule = schedule;
        this.remove = remove;
        this.render = render;
    }

    void request() {
        if (pending) return;
        pending = true;
        schedule.accept(this);
    }

    void cancel() {
        if (pending) remove.accept(this);
        pending = false;
    }

    void now() {
        cancel();
        render.run();
    }

    @Override public void run() {
        if (!pending) return;
        pending = false;
        render.run();
    }
}
