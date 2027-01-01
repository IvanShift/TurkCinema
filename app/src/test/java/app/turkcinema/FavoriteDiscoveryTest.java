package app.turkcinema;

import android.content.SharedPreferences;
import app.turkcinema.Models.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class FavoriteDiscoveryTest {
    private final SharedPreferences stars = LibraryTest.preferences();
    private final Library library = new Library(LibraryTest.preferences(), LibraryTest.preferences(), stars);
    private final EpisodeAlerts alerts = new EpisodeAlerts(LibraryTest.preferences());
    private final Show a = ModelTest.show("turserial.ru", "11-a.html");
    private final Show b = ModelTest.show("turoktv.com", "22-b.html");
    private final Show c = ModelTest.show("turkishtv.cc", "33-c.html");
    private final List<Show> all = List.of(a, b, c);
    private final Set<String> sites = Set.of(a.source,b.source,c.source);

    private List<Show> discover(Library target, List<Show> page, Set<String> enabled) {
        return FavoriteDiscovery.match(target.favorites(), page, enabled).apply(target, alerts);
    }

    @Test public void existingFavoriteFollowsNewProvidersOnceWithIndependentFirstChecks() {
        library.toggle(a);
        library.classify(a, FavoriteLists.Group.WATCHING);
        Episode episode = new Episode(1, 3, "", "", List.of());
        library.saveProgress(a, episode, 40000, 80000, false, false);
        alerts.mute(List.of(a), true);
        assertEquals(2, discover(library, List.of(b,c), sites).size());
        assertTrue(discover(library, all, sites).isEmpty());
        assertEquals(3, library.favorites().size());
        assertTrue(alerts.allMuted(all));
        assertEquals(FavoriteLists.Group.WATCHING, library.category(b));
        assertEquals(40000, library.position(a, episode));
        assertNull(library.last(b));
        assertFalse(library.observe(new Details(b, List.of(episode))));
        assertNull(library.newEpisodes(b));
    }

    @Test public void selectionSurvivesReopenLaterDiscoveryBackupAndExplicitOptIn() throws Exception {
        library.selectFavorites(List.of(a,b), Set.of(a.source));
        Library reopened = new Library(LibraryTest.preferences(), LibraryTest.preferences(), stars);
        assertEquals(List.of(c), discover(reopened, all, sites));
        assertFalse(reopened.favorite(b));
        String data = BackupData.export(Map.of(), stars.getAll(), Map.of()).text;
        BackupData copy = BackupData.parse(data);
        SharedPreferences restored = LibraryTest.preferences();
        copy.missing(copy.stars, Map.of()).forEach((key, value) -> restored.edit().putString(key,(String)value).apply());
        Library fresh = new Library(LibraryTest.preferences(), LibraryTest.preferences(), restored);
        assertTrue(discover(fresh, all, sites).isEmpty());
        assertFalse(fresh.favorite(b));
        fresh.followSources(all);
        assertTrue(fresh.favorite(b));
        fresh.selectFavorites(all, Set.of());
        assertTrue(discover(fresh, all, sites).isEmpty());
        assertTrue(fresh.favorites().isEmpty());
    }

    @Test public void disabledSourcesAmbiguitiesAndRemakesCannotJoin() {
        library.toggle(a);
        assertTrue(discover(library, all, Set.of(a.source)).isEmpty());
        assertTrue(discover(library, all, Set.of(b.source,c.source)).isEmpty());
        Show remake = new Show(b.source,b.url,a.title,"","","1976","");
        assertTrue(discover(library, List.of(remake), sites).isEmpty());
        Show duplicate = ModelTest.show(b.source,"43-conflict.html");
        assertTrue(discover(library, List.of(b,duplicate), sites).isEmpty());
        assertEquals(1, library.favorites().size());
    }

    @Test public void lateResultsRespectManualEditsAndDoNotResurrectRemovedFavorites() {
        library.toggle(a);
        FavoriteDiscovery batch = FavoriteDiscovery.match(library.favorites(), all, sites);
        library.selectFavorites(all, Set.of(a.source));
        assertTrue(batch.apply(library,alerts).isEmpty());
        library.toggle(a);
        assertTrue(batch.apply(library,alerts).isEmpty());
        assertTrue(library.favorites().isEmpty());
    }
}
