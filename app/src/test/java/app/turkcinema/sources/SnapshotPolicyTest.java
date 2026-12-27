package app.turkcinema.sources;

import org.junit.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class SnapshotPolicyTest {
    @Test public void noStoreInvalidatesOnlyOnceAndOnlyInsideTheCurrentOperation() throws InterruptedException {
        AtomicInteger invalidations = new AtomicInteger();
        try (SnapshotPolicy current = new SnapshotPolicy(invalidations::incrementAndGet)) {
            Thread unrelated = new Thread(SnapshotPolicy::noStore);
            unrelated.start();
            unrelated.join();
            assertTrue(current.allowed());
            SnapshotPolicy.noStore();
            SnapshotPolicy.noStore();
            assertFalse(current.allowed());
        }
        SnapshotPolicy.noStore();
        assertEquals(1, invalidations.get());
        try (SnapshotPolicy next = new SnapshotPolicy(invalidations::incrementAndGet)) {
            assertTrue(next.allowed());
        }
    }
}
