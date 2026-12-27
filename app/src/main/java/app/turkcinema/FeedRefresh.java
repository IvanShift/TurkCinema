package app.turkcinema;

import java.util.function.Consumer;

/** UI-thread only. Merge feed updates or wait for the last selection in a burst. */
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

    void afterIdle() {
        cancel();
        request();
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
