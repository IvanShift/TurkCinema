package app.turkcinema;

/** A failed constructor has no owner to release it. Close the allocated engine before fallback. */
abstract class PlayerEngine {
    private volatile boolean closed;

    final boolean closed() { return closed; }

    final void configure(Runnable setup) {
        try {
            setup.run();
        } catch (RuntimeException | Error failure) {
            try { release(); }
            catch (RuntimeException cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    // All ownership changes happen on the main thread. Invalidate callbacks before detaching.
    final void release() {
        if (closed) return;
        closed = true;
        dispose();
    }

    abstract void dispose();
}
