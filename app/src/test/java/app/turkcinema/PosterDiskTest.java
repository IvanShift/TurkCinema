package app.turkcinema;

import okhttp3.Headers;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

public class PosterDiskTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    private static final long NOW = 1704067200000L;
    private static final String URL = "https://img.test/cover.jpg?hidden";
    private static final byte[] BYTES = new byte[80];

    private PosterDisk open(long limit) {
        return new PosterDisk(temp.getRoot(), limit, () -> Collections.singleton(PosterDisk.name("favorite")));
    }

    @Test public void survivesRestartWithoutExposingTheUrlAndExpiresOnTime() {
        PosterDisk disk = open(120);
        disk.put(URL, BYTES, NOW + 100, NOW);
        assertEquals(1, temp.getRoot().list().length);
        assertFalse(temp.getRoot().list()[0].contains("hidden"));
        assertTrue(disk.bytes() >= BYTES.length);
        disk = open(120);
        assertArrayEquals(BYTES, disk.get(URL, NOW + 99).bytes);
        assertNull(disk.get(URL + "2", NOW));
        assertNull(disk.get(URL, NOW + 100));
        assertEquals(0, disk.bytes());
    }

    @Test public void evictsLeastRecentlyUsedButGivesFavoritesPriority() {
        PosterDisk disk = open(305);
        disk.put("favorite", BYTES, NOW + 60000, NOW);
        disk.put("old", BYTES, NOW + 60000, NOW + 1000);
        disk.put("later", BYTES, NOW + 60000, NOW + 2000);
        assertNotNull(disk.get("old", NOW + 3000));
        disk.put("new", BYTES, NOW + 60000, NOW + 4000);
        assertNull(disk.get("later", NOW + 5000));
        assertNotNull(disk.get("favorite", NOW + 5000));
        assertNotNull(disk.get("old", NOW + 5000));
        assertNotNull(disk.get("new", NOW + 5000));
        disk.resize(110);
        assertNotNull(disk.get("favorite", NOW + 5001));
        assertTrue(disk.bytes() <= 110);
        disk.clear();
        assertEquals(0, disk.bytes());
    }

    @Test public void skipsBrokenOversizedAndExpiredEntries() throws Exception {
        PosterDisk disk = open(120);
        disk.put(URL, new byte[130], NOW + 1000, NOW);
        disk.put(URL, BYTES, NOW, NOW);
        assertEquals(0, disk.bytes());
        disk.put(URL, BYTES, NOW + 1000, NOW);
        File file = temp.getRoot().listFiles()[0];
        Files.write(file.toPath(), new byte[]{1, 2});
        assertNull(disk.get(URL, NOW + 10));
        assertEquals(0, disk.bytes());
    }

    @Test public void aClockThatStartsInThePastDoesNotEraseSavedPosters() {
        PosterDisk disk = open(120);
        disk.put(URL, BYTES, NOW + 60000, NOW);
        assertNull(disk.get(URL, NOW - TimeUnit.DAYS.toMillis(365)));
        assertArrayEquals(BYTES, disk.get(URL, NOW).bytes);
    }

    @Test public void unavailableSpaceIsACacheMiss() throws Exception {
        PosterDisk disk = new PosterDisk(temp.newFile(), 1024, Collections::emptySet);
        disk.put(URL, BYTES, NOW + 1000, NOW);
        assertNull(disk.get(URL, NOW));
        assertEquals(0, disk.bytes());
    }

    @Test public void obeysNoStoreNoCacheAndOtherRevalidationConstraints() {
        for (String policy : new String[]{"no-store", "max-age=3600, no-cache", "max-age=0", "must-revalidate"})
            assertEquals(0L, expires("Cache-Control", policy));
        assertEquals(0L, expires("Pragma", "no-cache"));
        assertEquals(0L, expires("Vary", "*"));
        assertEquals(0L, expires("Vary", "Cookie"));
        assertEquals(0L, expires("Expires", "0"));
        assertEquals(0L, expires("Cache-Control", "max-age=10", "Age", "11"));
    }

    @Test public void constantRequestFormatsAllowTurokTvArtworkButUnknownVariantsStayUncached() {
        long month = TimeUnit.DAYS.toMillis(30);
        assertEquals(NOW + month, expires("Cache-Control", "max-age=31536000",
                "Age", "988186", "Vary", "accept, accept-encoding"));
        assertEquals(NOW + month, expires("Cache-Control", "max-age=31536000", "Age", "4000000"));
        assertEquals(0, expires("Vary", "Accept, Origin"));
    }

    @Test public void obeysOriginAgeAndNeverExceedsThirtyDays() {
        assertEquals(NOW + 60000, expires("Cache-Control", "max-age=60, must-revalidate"));
        assertEquals(NOW + 40000, expires("Cache-Control", "max-age=60", "Age", "20"));
        assertEquals(NOW + 10000, expires("Expires", "Mon, 01 Jan 2024 00:00:10 GMT"));
        assertEquals(NOW + 50000, expires("Cache-Control", "max-age=60", "Date", "Sun, 31 Dec 2023 23:59:50 GMT"));
        assertEquals(NOW + TimeUnit.DAYS.toMillis(30), expires("Cache-Control", "max-age=31536000"));
        assertEquals(NOW + TimeUnit.DAYS.toMillis(30), expires("Vary", "Accept-Encoding"));
    }

    private static long expires(String... headers) {
        return PosterDisk.expires(Headers.of(headers), NOW);
    }
}
