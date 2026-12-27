package app.turkcinema.sources;

/** Scope storage permission to one synchronous source operation, including its redirects and subpages. */
public final class SnapshotPolicy implements AutoCloseable {
    private static final ThreadLocal<SnapshotPolicy> ACTIVE = new ThreadLocal<>();
    private final SnapshotPolicy previous = ACTIVE.get();
    private final Runnable invalidate;
    private boolean allowed = true;

    public SnapshotPolicy(Runnable invalidate) {
        this.invalidate = invalidate;
        ACTIVE.set(this);
    }

    static void noStore() {
        SnapshotPolicy policy = ACTIVE.get();
        if (policy != null && policy.allowed) {
            policy.allowed = false;
            policy.invalidate.run();
        }
    }

    public boolean allowed() { return allowed; }

    @Override public void close() {
        if (previous == null) ACTIVE.remove();
        else ACTIVE.set(previous);
    }
}
