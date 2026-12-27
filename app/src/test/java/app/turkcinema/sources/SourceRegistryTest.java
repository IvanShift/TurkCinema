package app.turkcinema.sources;

import app.turkcinema.Models.Show;
import app.turkcinema.sources.SourceRegistry.Site;

import org.junit.Test;
import java.util.Map;
import java.util.List;
import okhttp3.OkHttpClient;
import static app.turkcinema.sources.SourceRegistry.Option.*;
import static org.junit.Assert.*;

/** Exercise the same registration path a fifth provider would use, without a live network. */
public class SourceRegistryTest {
    private final Site one = new Site("one.example.org", "One", DleSite::new, SINGLE_PAGE, LOCAL_SEARCH);
    private final Site two = new Site("two.example.org", "Two", DleSite::new);
    private final Site old = new Site("old.example.org", "Old", DleSite::new, RETIRED);

    @Test public void newDleSiteUsesItsPermanentKeyEvenThroughAMirror() throws Exception {
        SourceRegistry registry = new SourceRegistry(one, two, old);
        Map<String, SourceAdapter> sites = registry.bind(Map.of("one.example.org", "mirror.example.org"));
        SourceAdapter adapter = sites.get("one.example.org");
        assertEquals(Map.of("one.example.org", "One", "two.example.org", "Two"), registry.active);
        assertEquals("https://mirror.example.org/", adapter.searchUrl("Demo", 1));
        List<Show> shows = adapter.catalog(Pages.parse(adapter.domain(), "https://mirror.example.org/",
                "<article><h3><a href='/10-demo.html'>Demo</a></h3></article>"));
        assertEquals("one.example.org", shows.get(0).source);
        assertEquals("https://one.example.org/10-demo.html", shows.get(0).url);
        Pages offline = new Pages(new OkHttpClient.Builder().addInterceptor(chain -> {
            throw new AssertionError("Unexpected request " + chain.request().url());
        }).build());
        assertTrue(adapter.loadCatalog(offline, 2).isEmpty());
        assertTrue(adapter.search(offline, "Demo", 2).isEmpty());
        assertEquals("https://two.example.org/index.php?do=search&subaction=search&story=Demo",
                sites.get("two.example.org").searchUrl("Demo", 1));
    }

    @Test public void orderResolvesConflictingMirrorsAndRetiredHostsStayReserved() {
        SourceRegistry registry = new SourceRegistry(one, two, old);
        Map<String, SourceAdapter> shared = registry.bind(Map.of("two.example.org", "alias.example.org",
                "one.example.org", "WWW.ALIAS.EXAMPLE.ORG", "old.example.org", "other.example.org"));
        assertEquals("alias.example.org", shared.get("one.example.org").domain());
        assertEquals("two.example.org", shared.get("two.example.org").domain());
        assertEquals("old.example.org", shared.get("old.example.org").domain());
        assertFalse(registry.acceptsAddress(shared, "one.example.org", "old.example.org"));
        assertFalse(registry.acceptsAddress(shared, "two.example.org", "one.example.org"));
        assertFalse(registry.acceptsAddress(shared, "old.example.org", "other.example.org"));
        assertThrows(UnsupportedOperationException.class, shared::clear);
    }

    @Test public void malformedKeysAndDuplicateRegistrationsFailAtStartup() {
        assertThrows(IllegalArgumentException.class, () -> new SourceRegistry(one, one));
        assertThrows(IllegalArgumentException.class, () ->
                new Site("https://one.example.org/", "One", DleSite::new));
        assertThrows(IllegalArgumentException.class, () ->
                new Site("www.one.example.org", "One", DleSite::new));
    }

    @Test public void aFactoryCannotReuseAnAdapterBoundToAnotherProvider() {
        SourceAdapter wrong = new SourceRegistry(two).bind(Map.of()).get("two.example.org");
        Site broken = new Site("one.example.org", "One", ignored -> wrong);
        assertThrows(IllegalArgumentException.class, () -> new SourceRegistry(broken));
    }

    @Test public void savedRecordsUseRegistryKeysIncludingRetiredSitesAndExcludeMirrorNames() {
        Sources api = new Sources(new OkHttpClient(), Map.of("ruturkserial.net", "alias.example.org"));
        assertTrue(Sources.known("hd.turkserial.pro"));
        assertFalse(Sources.known("alias.example.org"));
        assertFalse(Sources.known("unknown.example.org"));
        assertTrue(Sources.known("ruturkserial.net"));
        assertTrue(Sources.categoryYear("ruturkserial.net"));
        assertTrue(api.widePosters("ruturkserial.net"));
        assertFalse(api.widePosters("alias.example.org"));
        assertFalse(Sources.categoryYear("turserial.ru"));
        assertFalse(Sources.paged("turoktv.com"));
        assertTrue(Sources.paged("turserial.ru"));
    }
}
