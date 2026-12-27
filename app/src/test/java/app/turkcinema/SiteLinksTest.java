package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class SiteLinksTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();
    private long now = 1_000_000_000L;
    private final Show a = new Show("turoktv.com", "https://turoktv.com/13-show.html", "Далекий город", "", "", "", "");
    private final Show b = new Show("turkishtv.cc", "https://turkishtv.cc/serialy/21-tv.html?x=1",
            "Далёкий город", "https://turkishtv.cc/a.jpg", "private", "2024", "Drama");
    private final Map<String, String> hosts = Map.of(a.source, a.source, b.source, b.source);
    private CatalogCache cache() { return new CatalogCache(folder.getRoot(), () -> now); }

    @Test public void userSearchKeepsOnlyAnAssociationBetweenPagesAcrossRestarts() {
        SiteLinks.record(cache(), hosts, List.of(a,b));
        SiteLinks links = SiteLinks.load(cache(), hosts);
        List<Show> peers = links.alternatives(List.of(a));
        assertEquals(1, peers.size());
        Show peer = peers.get(0);
        assertEquals(b.id(), peer.id());
        assertEquals("https://turkishtv.cc/serialy/21-tv.html", peer.url);
        assertEquals("", peer.description + peer.genres + peer.year + peer.poster);
        assertEquals(1, links.alternatives(List.of(b)).size());
        assertTrue(links.alternatives(List.of(a,b)).isEmpty());
        assertTrue(SiteLinks.load(cache(), Map.of(a.source, a.source)).alternatives(List.of(a)).isEmpty());
        assertTrue(SiteLinks.load(cache(), Map.of(a.source, a.source, b.source, "changed.example")).alternatives(List.of(a)).isEmpty());
        now += TimeUnit.DAYS.toMillis(7);
        assertTrue(SiteLinks.load(cache(), hosts).alternatives(List.of(a)).isEmpty());
    }

    @Test public void unrelatedOrAmbiguousPagesCannotCreateOrReviveMatches() {
        Show other = new Show(b.source, "https://turkishtv.cc/serialy/20-show.html", b.title, "", "", "1997", "");
        SiteLinks.record(cache(), hosts, List.of(a,b,other));
        assertTrue(SiteLinks.load(cache(), hosts).alternatives(List.of(a)).isEmpty());
        CatalogCache old = cache();
        cache().clear();
        SiteLinks.record(old, hosts, List.of(a,b));
        assertTrue(SiteLinks.load(cache(), hosts).alternatives(List.of(a)).isEmpty());
    }
}
