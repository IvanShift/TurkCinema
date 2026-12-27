package app.turkcinema;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PlayerLookupTest {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final BlockingQueue<Runnable> main = new LinkedBlockingQueue<>();
    private boolean active = true;
    private final PlayerLookup lookup = new PlayerLookup(io, main::add, () -> active);
    private final List<String> outcomes = new ArrayList<>();

    @After public void stop() { io.shutdownNow(); }

    @Test public void leavingBeforeStopDropsBothPlaybackAndFallback() throws Exception {
        lookup.submit(() -> "video", outcomes::add, e -> fail());
        Runnable video = result();
        active = false;
        video.run();
        active = true;
        lookup.submit(() -> { throw new IOException(); }, value -> fail(), e -> outcomes.add("fallback"));
        Runnable error = result();
        active = false;
        error.run();
        assertTrue(outcomes.isEmpty());
    }

    private Runnable result() throws Exception {
        Runnable callback = main.poll(5, TimeUnit.SECONDS);
        assertNotNull(callback);
        return callback;
    }

    @Test public void aQueuedVideoFromAReplacedEpisodeCannotOpenOverTheNextEpisode() throws Exception {
        lookup.submit(() -> "one", outcomes::add, e -> fail());
        Runnable first = result();
        lookup.submit(() -> "two", outcomes::add, e -> fail());
        result().run();
        first.run();
        assertEquals(List.of("two"), outcomes);
    }

    @Test public void aQueuedFailureAfterStopCannotTriggerFallback() throws Exception {
        lookup.submit(() -> { throw new IOException(); }, value -> fail(), e -> outcomes.add("error"));
        Runnable failure = result();
        lookup.cancel();
        failure.run();
        assertTrue(outcomes.isEmpty());
    }

    @Test public void deliveryMayStartAnotherLookupEvenAfterAParserFailure() throws Exception {
        lookup.submit(() -> { throw new IllegalArgumentException("bad input"); }, value -> fail(), e -> {
            outcomes.add(e.getMessage());
            lookup.submit(() -> "retry", outcomes::add, error -> fail());
        });
        result().run();
        result().run();
        assertEquals(List.of("bad input", "retry"), outcomes);
    }
}
