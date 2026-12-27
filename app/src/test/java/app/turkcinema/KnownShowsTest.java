package app.turkcinema;

import app.turkcinema.Models.Show;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.*;

/** Exercise the same worker cache on separate requests and after recreating the process. */
public class KnownShowsTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();
    private static final String SITE = "sample.test", HOST = "mirror.test";
    private long now = 2_000_000_000_000L;

    private CatalogCache cache() { return new CatalogCache(folder.getRoot(), () -> now); }
    private KnownShows store() { return new KnownShows(cache()); }
    private List<Show> read() { return store().list(SITE, HOST); }

    private Show show(int number) {
        return new Show(SITE, "https://sample.test/" + number + "-show.html", "Show " + number,
                "https://cdn.sample.test/p.jpg", "", "2024", "Drama", "Original", "");
    }

    @Test public void changingCatalogueAndSearchDoNotLoseEarlierMatchesAfterRestart() {
        store().remember(SITE, HOST, "city", 1, Collections.singletonList(show(11)));
        store().remember(SITE, HOST, "", 1, Collections.singletonList(show(12)));
        store().remember(SITE, HOST, "", 1, Collections.singletonList(show(13)));
        assertEquals(3, read().size());
        assertTrue(read().stream().anyMatch(s -> s.title.equals("Show 11")));
        assertTrue(store().list(SITE, "replacement.test").isEmpty());
        assertTrue(store().list("other.test", HOST).isEmpty());
    }

    @Test public void slugChangesRetainOneStableIdAndTheBestMatchingMetadata() {
        store().remember(HOST, show(42));
        Show changed = new Show(SITE, "https://sample.test/42-new.html", "New title", "", "", "", "");
        store().remember(SITE, HOST, "", 2, Collections.singletonList(changed));
        List<Show> rows = read();
        assertEquals(1, rows.size());
        Show page = rows.get(0);
        assertEquals("https://sample.test/42-new.html", page.url);
        assertEquals("New title", page.title);
        assertEquals("Original", page.originalTitle);
        assertEquals("Drama", page.genres);
        assertEquals("2024", page.year);
        assertEquals("https://cdn.sample.test/p.jpg", page.poster);
    }

    @Test public void storeExcludesQueriesMediaAndUnrelatedHosts() throws IOException {
        Show privatePage = new Show(SITE, "https://sample.test/4-show.html?private-token", "Title",
                "https://sample.test/p.jpg#private-suffix", "private-plot", "2024", "", "", "private-cast");
        store().remember(SITE, HOST, "private-keyword", 1, Arrays.asList(
                privatePage, ModelTest.show(SITE, "private-stream.m3u8"), ModelTest.show("other.test", "7-show.html"),
                new Show(SITE, "https://other.test/private-path", "Other", "", "", "", "")));
        assertEquals(1, read().size());
        assertEquals("https://sample.test/4-show.html", read().get(0).url);
        assertEquals("https://sample.test/p.jpg", read().get(0).poster);
        for (File file : folder.getRoot().listFiles()) {
            assertFalse(file.getName().contains("private-"));
            assertFalse(new String(Files.readAllBytes(file.toPath()), UTF_8).contains("private-"));
        }
    }

    @Test public void discardingOneResponseDoesNotEraseOtherOrigins() {
        store().remember(SITE, HOST, "City", 1, Collections.singletonList(show(1)));
        store().remember(SITE, HOST, "City", 2, Collections.singletonList(show(2)));
        store().remember(HOST, show(3));
        store().discard(SITE, HOST, " city ", 1);
        assertEquals(2, read().size());
        store().discard(HOST, show(3));
        assertEquals(1, read().size());
        assertEquals("Show 2", read().get(0).title);
    }

    @Test public void earlierQueryInvalidationDoesNotUndoLaterDetailDiscovery() {
        store().remember(SITE, HOST, "city", 1, Collections.singletonList(show(1)));
        store().remember(HOST, show(1));
        store().discard(SITE, HOST, "city", 1);
        assertEquals(1, read().size());
        store().discard(HOST, show(1));
        assertTrue(read().isEmpty());
    }

    @Test public void malformedOversizedMetadataCannotReplaceAUsableFavoriteCandidate() {
        store().remember(HOST, show(1));
        Show bad = new Show(SITE, show(1).url, "x".repeat(900), "", "", "2024", "Drama");
        store().remember(HOST, bad);
        assertEquals("Show 1", read().get(0).title);
    }

    @Test public void newRequestsNeverExtendOtherShowsLifetime() {
        store().remember(HOST, show(1));
        now += TimeUnit.DAYS.toMillis(6);
        store().remember(HOST, show(2));
        now += TimeUnit.DAYS.toMillis(1);
        assertEquals(1, read().size());
        assertEquals("Show 2", read().get(0).title);
        now -= TimeUnit.DAYS.toMillis(2);
        assertTrue(read().isEmpty());
    }

    @Test public void clearingCatalogueBlocksAStaleWorkerAndCountsBytes() {
        CatalogCache old = cache();
        KnownShows previous = new KnownShows(old);
        previous.remember(HOST, show(1));
        assertTrue(cache().bytes() > 0);
        cache().clear();
        assertFalse(old.current());
        previous.remember(HOST, show(2));
        assertEquals(0L, cache().bytes());
        store().remember(HOST, show(3));
        previous.discard(HOST, show(3));
        assertEquals("Show 3", read().get(0).title);
    }

    @Test public void corruptedSnapshotDoesNotBlockAFuturePage() throws IOException {
        store().remember(HOST, show(1));
        for (File file : folder.getRoot().listFiles()) Files.write(file.toPath(), "{".getBytes(UTF_8));
        assertTrue(read().isEmpty());
        store().remember(HOST, show(2));
        assertEquals("Show 2", read().get(0).title);
    }

    @Test public void historyIsBoundedAndNewestPagesSurviveOversizedResponses() {
        store().remember(HOST, show(1));
        List<Show> many = new ArrayList<>();
        for (int i = 2; i <= 1100; i++) many.add(show(i));
        store().remember(SITE, HOST, "all", 1, many);
        store().remember(HOST, show(1200));
        List<Show> rows = read();
        assertTrue(rows.size() > 1);
        assertTrue(rows.size() < 1100);
        assertFalse(rows.stream().anyMatch(s -> s.title.equals("Show 1")));
        assertTrue(rows.stream().anyMatch(s -> s.title.equals("Show 1200")));
    }

    @Test public void overlappingDetailAndPageWritesKeepEveryId() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<FutureTask<Void>> tasks = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            int n = i;
            FutureTask<Void> task = new FutureTask<>(() -> {
                start.await();
                if (n % 2 == 0) store().remember(HOST, show(n));
                else store().remember(SITE, HOST, "", n, Collections.singletonList(show(n)));
                return null;
            });
            tasks.add(task);
            new Thread(task).start();
        }
        start.countDown();
        for (FutureTask<Void> task : tasks) task.get(10, TimeUnit.SECONDS);
        assertEquals(6, read().size());
    }
}
