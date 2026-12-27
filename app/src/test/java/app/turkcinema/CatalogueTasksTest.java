package app.turkcinema;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogueTasksTest {
    private final ArrayDeque<Runnable> background = new ArrayDeque<>(), main = new ArrayDeque<>();
    private final List<String> displayed = new ArrayList<>();
    private final CatalogueTasks tasks = new CatalogueTasks(background::add, main::add);

    @Test public void aFilterChangeSupersedesAnAlreadyQueuedResult() {
        tasks.submit(() -> "drama", displayed::add);
        background.remove().run();
        tasks.submit(() -> "comedy", displayed::add);
        background.remove().run();
        main.forEach(Runnable::run);
        assertEquals(List.of("comedy"), displayed);
    }

    @Test public void leavingTheScreenDropsBothQueuedAndCompletedWork() {
        tasks.submit(() -> "sent", displayed::add);
        background.remove().run();
        tasks.submit(() -> { throw new AssertionError("obsolete"); }, ignored -> fail());
        tasks.cancel();
        background.forEach(Runnable::run);
        main.forEach(Runnable::run);
        assertTrue(displayed.isEmpty());
    }
}
