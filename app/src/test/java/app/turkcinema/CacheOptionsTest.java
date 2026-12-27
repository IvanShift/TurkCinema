package app.turkcinema;

import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class CacheOptionsTest {
    @Test public void defaultsAndResilienceToOldPreferences() {
        Map<String, Object> values = new HashMap<>();
        CacheOptions options = CacheOptions.from(values);
        assertEquals(100, options.megabytes);
        assertTrue(options.images);
        assertTrue(options.prefetch);
        values.put("posterLimit", -5);
        values.put("posterCache", "true");
        values.put("preload", false);
        CacheOptions bad = CacheOptions.from(values);
        assertEquals(100, bad.megabytes);
        assertTrue(bad.images);
        assertFalse(bad.prefetch);
    }

    @Test public void limitsAndSwitchesAreIndependent() {
        for (int size : new int[]{50, 100, 200, 500}) {
            CacheOptions options = new CacheOptions(size, false, true);
            assertEquals(size, options.megabytes);
            assertFalse(options.allowPrefetch());
            assertTrue(options.toggleImages().allowPrefetch());
            assertFalse(options.toggleImages().togglePrefetch().allowPrefetch());
            assertEquals(size, options.toggleImages().togglePrefetch().megabytes);
        }
        assertEquals(100, new CacheOptions(2000000, true, true).megabytes);
    }
}
