package app.turkcinema;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static app.turkcinema.Diagnostics.Failure.*;
import static app.turkcinema.Diagnostics.Status.*;
import static org.junit.Assert.*;

public class DiagnosticsTest {
    @Test public void historyIsOffByDefaultAndStoresOnlyBoundedCodesForThisSession() {
        Diagnostics log = new Diagnostics();
        assertFalse(log.enabled());
        log.record(PLAYBACK);
        assertTrue(log.recent().isEmpty());
        log.toggle();
        log.record(DENIED);
        for (int i = 0; i < 20; i++) log.record(CATALOGUE);
        log.record(NO_STREAM);
        assertEquals(12, log.recent().size());
        assertEquals(NO_STREAM, log.recent().get(0));
        assertFalse(log.recent().contains(DENIED));
        assertFalse(new Diagnostics().enabled());
    }

    @Test public void disablingClearsAllEventsAndSnapshotsCannotMutateTheJournal() {
        Diagnostics log = new Diagnostics();
        log.toggle();
        log.record(NO_STREAM);
        log.record(WEB_PROXY);
        List<Diagnostics.Failure> entries = log.recent();
        assertEquals(Arrays.asList(WEB_PROXY, NO_STREAM), entries);
        entries.clear();
        assertEquals(2, log.recent().size());
        log.clear();
        assertTrue(log.enabled());
        assertEquals(Collections.emptyList(), log.recent());
        log.record(PLAYBACK);
        log.toggle();
        assertTrue(log.recent().isEmpty());
        log.record(CATALOGUE);
        assertTrue(log.recent().isEmpty());
    }

    @Test public void metricsSeparateErrorsFromSlowButUsableCatalogues() {
        assertEquals(READY, Diagnostics.status(true, false, 2499));
        assertEquals(SLOW, Diagnostics.status(true, false, 2500));
        assertEquals(UNAVAILABLE, Diagnostics.status(false, false, 28000));
        assertEquals(BLOCKED, Diagnostics.status(false, true, 300));
        assertEquals(BLOCKED, Diagnostics.status(false, true, 9000));
    }

    @Test public void playbackFailuresRetainOnlyTheActiveStage() {
        assertEquals(MEDIA3, Diagnostics.playback(true, false));
        assertEquals(WEBVIEW, Diagnostics.playback(false, true));
        assertEquals(PLAYBACK, Diagnostics.playback(false, false));
    }

    @Test public void webViewVersionExcludesVendorTextAndArbitraryInput() {
        assertEquals("123.4.56.78", Diagnostics.version("123.4.56.78 (special build)"));
        assertEquals("", Diagnostics.version("https://mirror.test/private"));
        assertEquals("", Diagnostics.version("1.0\nhttps://mirror.test"));
        assertEquals("", Diagnostics.version(null));
    }
}
