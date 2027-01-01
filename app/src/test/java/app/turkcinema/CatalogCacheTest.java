package app.turkcinema;

import app.turkcinema.Models.*;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.*;

public class CatalogCacheTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private long now = 2000000000000L;
    private final String source = "sample.test";
    private final Show show = ModelTest.show(source, "42-show.html");
    private final Show enriched = new Show(source, show.url, show.title, "", "Plot", "2022", "Drama");

    private CatalogCache cache() {
        return new CatalogCache(temporary.getRoot(), () -> now);
    }

    @Test public void searchAndHomeHaveIndependentScopesAndSearchExpiresAtOneHour() {
        CatalogCache cache = cache();
        cache.storePage(source, source, "", Collections.singletonList(show));
        cache.storePage(source, source, " Entire ", Collections.singletonList(enriched));
        assertEquals("Plot", cache().page(source, source, "entire").get(0).description);
        assertTrue(cache.page(source, "mirror.test", "entire").isEmpty());
        assertTrue(cache.page(source, "mirror.test", "").isEmpty());
        assertEquals("", cache.page(source, source, "").get(0).description);
        now += TimeUnit.HOURS.toMillis(1);
        assertTrue(cache.page(source, source, "entire").isEmpty());
        assertEquals(1, cache.page(source, source, "").size());
    }

    private Details details() {
        Stream stream = new Stream("https://secret.test/token", "referer", false, "token");
        Episode one = new Episode(1, 2, "token", stream.url, Collections.singletonList(stream));
        Episode guess = new Episode(1, 3, Episode.PROVISIONAL, stream.url, Collections.emptyList());
        return new Details(enriched, Arrays.asList(one, guess, Episode.standalone(stream.url, one.streams)));
    }

    @Test public void anOutageThatLeavesOnlyAPlayerKeepsTheSavedEpisodeList() {
        CatalogCache cache = cache();
        Details outage = new Details(enriched, Collections.singletonList(
                Episode.standalone("https://secret.test/player", Collections.emptyList())));
        cache.storeDetails(source, outage);
        assertTrue(cache.details(source, show, 15).episodes.isEmpty());
        cache.storeDetails(source, details());
        cache.storeDetails(source, outage);
        assertEquals(2, cache.details(source, show, 15).episodes.get(0).number);
        // A page without any player is a real answer, for example after a show has been withdrawn.
        cache.storeDetails(source, new Details(enriched, Collections.emptyList()));
        assertTrue(cache.details(source, show, 15).episodes.isEmpty());
    }

    @Test public void previewContainsOnlyConfirmedCoordinatesAndNeverSavesMedia() throws IOException {
        CatalogCache cache = cache();
        cache.storeDetails(source, details());
        assertNull(cache.details("mirror.test", show, 15));
        Details saved = cache().details(source, show, 15);
        assertEquals("Plot", saved.show.description);
        assertEquals(1, saved.episodes.size());
        assertEquals(2, saved.episodes.get(0).number);
        assertTrue(saved.episodes.get(0).streams.isEmpty());
        assertEquals("", saved.episodes.get(0).url);
        for (File file : temporary.getRoot().listFiles()) {
            String data = new String(Files.readAllBytes(file.toPath()), UTF_8);
            assertFalse(data.contains("token"));
            assertFalse(data.contains("secret.test"));
        }
    }

    @Test public void previewEpisodeAgeUsesTheRefreshIntervalButPlotLivesSevenDays() {
        CatalogCache cache = cache();
        cache.storeDetails(source, details());
        now += TimeUnit.MINUTES.toMillis(15);
        assertTrue(cache.details(source, show, 15).episodes.isEmpty());
        assertEquals(1, cache.details(source, show, 60).episodes.size());
        assertEquals("Plot", cache.details(source, show, 15).show.description);
        assertEquals(1, cache.details(source, show, 0).episodes.size());
        now += TimeUnit.DAYS.toMillis(7);
        assertNull(cache.details(source, show, 60));
    }

    @Test public void corruptionAndClockRollbackAreCacheMisses() throws IOException {
        CatalogCache cache = cache();
        cache.storeDetails(source, details());
        now--;
        assertNull(cache.details(source, show, 15));
        now++;
        for (File file : temporary.getRoot().listFiles()) Files.write(file.toPath(), "{".getBytes(UTF_8));
        assertNull(cache.details(source, show, 15));
    }

    @Test public void evictionAndClearInvalidateEvenAPendingWriter() {
        CatalogCache pending = cache();
        for (int i = 0; i < 40; i++) {
            pending.storePage(source, source, "test" + i, Collections.singletonList(show));
            now++;
        }
        assertTrue(pending.page(source, source, "test0").isEmpty());
        assertEquals(1, pending.page(source, source, "test39").size());
        assertTrue(pending.bytes() > 0);
        cache().clear();
        pending.storeDetails(source, details());
        assertEquals(0L, cache().bytes());
        cache().storeDetails(source, details());
        assertTrue(cache().bytes() > 0);
    }

    @Test public void emptyResponsesInvalidatePreviousListings() {
        CatalogCache cache = cache();
        cache.storePage(source, source, "test", Collections.singletonList(show));
        cache.storePage(source, source, "test", Collections.emptyList());
        assertTrue(cache.page(source, source, "test").isEmpty());
    }
}
