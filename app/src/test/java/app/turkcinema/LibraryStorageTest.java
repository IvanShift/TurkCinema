package app.turkcinema;

import android.content.SharedPreferences;
import app.turkcinema.Models.Show;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

/** Exercise the live preference schema used by older APKs and portable backups. */
public class LibraryStorageTest {
    private final SharedPreferences settings = LibraryTest.preferences();
    private final SharedPreferences watch = LibraryTest.preferences();
    private final SharedPreferences stars = LibraryTest.preferences();
    private final Library library = new Library(settings, watch, stars);
    private final FavoriteStore store = new FavoriteStore(stars);
    private final Show a = ModelTest.show("one.test", "42-a.html");
    private final Show b = ModelTest.show("two.test", "54-b.html");
    private final Show c = ModelTest.show("three.test", "72-c.html");

    private JSONObject row(Show show, String category) throws Exception {
        return new JSONObject().put("show", show.toJson()).put("category", category).put("time", 71L);
    }

    @Test public void preexistingSettingsRemainReadableAndDoNotLeakIntoEitherCollection() {
        settings.edit().putBoolean("checkUpdates", false).putBoolean("autoplay", false)
                .putString("language", "en").putString("posterMode", "DENSE")
                .putString("favoriteFilter", "PLAN").putString("favoriteSort", "YEAR").apply();
        assertEquals("en", library.language());
        assertEquals(PosterStyle.DENSE, library.posterStyle());
        assertEquals(FavoriteLists.Group.PLAN, library.favoriteFilter());
        assertEquals(FavoriteLists.Sort.YEAR, library.favoriteOrder());
        assertFalse(library.automaticChecks());
        assertFalse(library.autoplay());
        library.toggleAutoplay();
        library.toggleChecks();
        library.orderFavorites(FavoriteLists.Sort.NEW);
        Library reopened = new Library(settings, watch, stars);
        assertTrue(reopened.autoplay());
        assertTrue(reopened.automaticChecks());
        assertEquals(FavoriteLists.Sort.NEW, reopened.favoriteOrder());
        assertTrue(stars.getAll().isEmpty());
        assertTrue(watch.getAll().isEmpty());
    }

    @Test public void editingAGroupPreservesUnknownMetadataAndUnseenExclusions() throws Exception {
        JSONObject value = row(a, "WATCHING").put("extension", true)
                .put("excludedSources", new JSONArray(List.of("unloaded.test", c.source)));
        stars.edit().putString(a.id(), value.toString()).putLong("baseline:" + a.id(), 41)
                .putLong("latest:" + a.id(), 44).apply();
        store.select(List.of(a, b, c), Set.of(a.source, c.source));
        assertTrue(library.favorite(c));
        assertEquals(FavoriteLists.Group.WATCHING, library.category(c));
        assertEquals(Set.of("unloaded.test", b.source), library.exclusions(List.of(c)));
        JSONObject kept = new JSONObject(stars.getString(a.id(), ""));
        assertTrue(kept.getBoolean("extension"));
        assertEquals(71L, kept.getLong("time"));
        assertEquals(41L, stars.getLong("baseline:" + a.id(), 0));
        assertEquals(44L, stars.getLong("latest:" + a.id(), 0));
    }

    @Test public void aNewSiteCannotInheritAnArbitraryListWhenExistingCategoriesDiffer() throws Exception {
        stars.edit().putString(a.id(), row(a, "WATCHING").toString())
                .putString(b.id(), row(b, "PAUSED").toString()).apply();
        store.select(List.of(a, b, c), Set.of(a.source, b.source, c.source));
        assertTrue(library.favorite(c));
        assertEquals(FavoriteLists.Group.DEFAULT, library.category(c));
        assertEquals(FavoriteLists.Group.WATCHING, library.category(a));
        assertEquals(FavoriteLists.Group.PAUSED, library.category(b));
    }

    @Test public void unreadableRowsSurviveEditsAndOtherSitesCanStillBeSaved() {
        stars.edit().putString(a.id(), "broken").apply();
        store.select(List.of(a, b), Set.of(a.source, b.source));
        assertTrue(library.favorite(b));
        assertEquals("broken", stars.getString(a.id(), ""));
        assertEquals(FavoriteLists.Group.DEFAULT, library.category(b));
    }
}
