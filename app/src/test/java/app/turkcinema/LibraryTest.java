package app.turkcinema;

import android.content.SharedPreferences;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.json.JSONObject;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class LibraryTest {
    private final SharedPreferences settings = preferences(), progress = preferences(), stars = preferences();
    private final Library library = new Library(settings, progress, stars);
    private final Show show = ModelTest.show("one.test", "42-show.html");
    private final Episode first = episode(1, 1), second = episode(1, 2), third = episode(1, 3);
    private final Episode tentative = new Episode(2, 99, Episode.PROVISIONAL, "", Collections.emptyList());

    @Test public void linkedSourcesStayDistinctAndTransferRequiresAnExactUnfinishedMatch() {
        Show other = ModelTest.show("two.test", "46-other.html");
        library.toggle(show);
        library.classify(show, FavoriteLists.Group.WATCHING);
        library.followSources(Arrays.asList(show, other));
        library.followSources(Arrays.asList(show, other));
        assertEquals(2, library.favorites().size());
        assertEquals(FavoriteLists.Group.WATCHING, library.category(show));
        library.saveProgress(other, second, 45000, 100000, false, true);
        Details target = new Details(show, Arrays.asList(first, second));
        Library.Record saved = library.last(other);
        assertEquals(1, library.transferIndex(target, saved));
        assertEquals(-1, library.transferIndex(new Details(show, Arrays.asList(first, third)), saved));
        assertEquals(-1, library.transferIndex(new Details(show, Arrays.asList(second, second)), saved));
        library.saveProgress(show, second, 17000, 100000, false, true);
        assertEquals(-1, library.transferIndex(target, saved));
    }

    private static Episode episode(int season, int number) {
        return new Episode(season, number, "", "https://one.test/watch", Collections.emptyList());
    }

    private boolean observe(Episode... episodes) {
        return library.observe(new Details(show, Arrays.asList(episodes)));
    }

    private void assertPending(int season, int number) {
        NewEpisodes pending = library.newEpisodes(show);
        assertNotNull(pending);
        assertEquals(season, pending.season);
        assertEquals(number, pending.last);
    }

    @Test public void anUnnumberedFallbackPlayerCannotReplaceTheSavedEpisode() {
        Episode fallback = Episode.standalone(show.url, Collections.emptyList());
        library.saveProgress(show, fallback, 10000, 100000, false, false);
        library.saveProgress(show, fallback, 20000, 100000, false, false);
        assertEquals(20000, library.last(show).position);
        library.saveProgress(show, third, 45000, 100000, false, true);
        library.saveProgress(show, fallback, 30000, 100000, false, false);
        assertEquals(3, library.last(show).number);
        assertEquals(45000, library.last(show).position);
        assertEquals(20000, library.position(show, first));
    }

    @Test public void markingEpisodesDoesNotBringAHiddenShowBack() {
        library.saveProgress(show, first, 45000, 100000, false, true);
        library.hideContinuing(Collections.singletonList(show));
        library.markWatched(new Details(show, Arrays.asList(first, second)), first, false);
        assertTrue(library.watched(show, first));
        assertTrue(library.continuing().isEmpty());
        library.saveProgress(show, second, 5000, 100000, false, false);
        assertEquals(1, library.continuing().size());
    }

    @Test public void legacyWwwFavoritesAndProgressMatchFreshCatalogueLinks() throws Exception {
        Show old = new Show("turoktv.com", "https://www.turoktv.com/series/", "Name", "", "", "", "");
        Show fresh = new Show(old.source, "https://turoktv.com/series/", old.title, "", "", "", "");
        String id = old.source + ":" + old.url;
        JSONObject data = new JSONObject().put("show", old.toJson()).put("time", 200);
        stars.edit().putString(id, data.toString()).apply();
        progress.edit().putString(id, data.put("season", 1).put("number", 1)
                .put("position", 5000).toString()).putLong("pos:" + id + ":1:1", 5000L).apply();
        assertEquals(old.id(), fresh.id());
        assertTrue(library.favorite(fresh));
        assertEquals(5000, library.position(fresh, first));
        library.saveProgress(fresh, first, 15000, 80000, false, true);
        assertEquals(1, library.history().size());
        assertEquals(15000, library.last(old).position);
        assertFalse(library.observe(new Details(fresh, Arrays.asList(first))));
        assertTrue(library.observe(new Details(fresh, Arrays.asList(first, second))));
        assertEquals(2, library.newEpisodes(old).last);
        library.removeHistory(fresh);
        assertTrue(progress.getAll().isEmpty());
        assertEquals(2, library.newEpisodes(old).last);
        library.toggle(fresh);
        assertTrue(library.favorites().isEmpty());
    }

    @Test public void removingOneShowClearsAllItsPositionsAndKeepsOtherSourcesAndFavorites() {
        Show other = ModelTest.show("two.test", "42-show.html");
        Show neighbor = ModelTest.show("one.test", "420-show.html");
        library.toggle(show);
        observe(first);
        assertTrue(observe(second));
        library.saveProgress(show, first, 8000, 90000, false, true);
        library.saveProgress(show, second, 15000, 90000, false, false);
        library.saveProgress(other, first, 5000, 90000, false, false);
        library.saveProgress(neighbor, first, 6000, 90000, false, false);
        library.removeHistory(show);
        library.removeHistory(show);
        Library reopened = new Library(settings, progress, stars);
        assertEquals(2, reopened.history().size());
        assertEquals(2, reopened.continuing().size());
        assertEquals(5000, reopened.position(other, first));
        assertEquals(6000, reopened.position(neighbor, first));
        assertNull(reopened.last(show));
        assertEquals(0, reopened.position(show, first));
        assertEquals(0, reopened.position(show, second));
        assertTrue(reopened.favorite(show));
        assertNull(reopened.newEpisodes(show));
        assertFalse(observe(second));
        assertTrue(observe(third));
        assertPending(1, 3);
    }

    @Test public void removingTheOnlyCompletedShowClearsHistoryButKeepsAnUnseenAlert() {
        library.toggle(show);
        observe(first);
        library.saveProgress(show, first, 90000, 90000, true, false);
        assertTrue(observe(second));
        library.removeHistory(show);
        assertTrue(library.history().isEmpty());
        assertTrue(library.continuing().isEmpty());
        assertTrue(progress.getAll().isEmpty());
        assertPending(1, 2);
        library.saveProgress(show, first, 7000, 90000, false, true);
        assertEquals(1, library.history().size());
        assertEquals(7000, library.last(show).position);
    }

    @Test public void openingCheckDefaultsOnAndKeepsAnExplicitOptOutAcrossRelaunch() {
        assertTrue(library.automaticChecks());
        library.toggleChecks();
        Library reopened = new Library(settings, progress, stars);
        assertFalse(reopened.automaticChecks());
        UpdateSchedule schedule = new UpdateSchedule();
        schedule.started();
        assertFalse(schedule.takeOpening(reopened.automaticChecks()));
        assertTrue(UpdateSchedule.offer("1.4", true, "1.4", 1000, 1001));
        reopened.toggleChecks();
        assertTrue(library.automaticChecks());
        assertFalse(schedule.takeOpening(library.automaticChecks()));
        schedule.stopped(false);
        schedule.started();
        assertTrue(schedule.takeOpening(library.automaticChecks()));
        settings.edit().putBoolean("checkUpdates", false).apply();
        assertFalse(library.automaticChecks());
    }

    @Test public void legacyCompactPreferenceUsesTheLargeSevenSlotMixedLayout() {
        settings.edit().putString("posterSize", "COMPACT").apply();
        PosterRows rows = new PosterRows(Collections.nCopies(10, show), ignored -> false,
                library.posterStyle(), 894, 1f);
        assertEquals(7, rows.rows.get(0).cells.size());
    }

    @Test public void existingInstallDefaultsToMixedRowsWithLargeCards() {
        library.inputMode(InputMode.REMOTE);
        assertEquals(PosterStyle.MIXED, library.posterStyle());
        assertEquals(InputMode.REMOTE, library.inputMode());
    }

    @Test public void allFourLayoutsPersistWithoutSavingASize() {
        library.inputMode(InputMode.TOUCH);
        assertEquals(4, PosterStyle.values().length);
        for (PosterStyle style : PosterStyle.values()) {
            library.posterStyle(style);
            assertEquals(style.name(), settings.getString("posterMode", null));
            assertEquals(style, new Library(settings, progress, stars).posterStyle());
        }
        assertFalse(settings.contains("posterSize"));
        assertEquals(InputMode.TOUCH, library.inputMode());
    }

    @Test public void unknownLayoutFallsBackToMixedRows() {
        settings.edit().putString("posterMode", "UNKNOWN").putString("posterSize", "COMPACT").apply();
        assertEquals(PosterStyle.MIXED, library.posterStyle());
    }

    @Test public void malformedSizeKeepsUniformLayout() {
        settings.edit().putString("posterMode", "UNIFORM").putLong("posterSize", 1L).apply();
        assertEquals(PosterStyle.UNIFORM, library.posterStyle());
    }

    @Test public void proxyIsOptInAndCanBeRemovedWithoutLosingOtherSettings() {
        assertFalse(library.proxy().enabled());
        library.inputMode(InputMode.TOUCH);
        library.proxy(ProxySettings.parse("socks5://proxy.example:1080"));
        Library next = new Library(settings, progress, stars);
        assertEquals("socks5://proxy.example:1080", next.proxy().url());
        next.proxy(ProxySettings.disabled());
        assertFalse(library.proxy().enabled());
        assertEquals(InputMode.TOUCH, library.inputMode());
    }

    @Test public void switchingHostsAndInputModesKeepsSavedShows() {
        assertEquals(InputMode.AUTO, library.inputMode());
        library.inputMode(InputMode.TOUCH);
        library.toggle(show);
        library.saveProgress(show, first, 12000, 80000, false, true);
        library.sourceAddress("turoktv.com", "alternate.example", "turoktv.com");
        Library next = new Library(settings, progress, stars);
        assertEquals(InputMode.TOUCH, next.inputMode());
        assertEquals("alternate.example", next.addresses().get("turoktv.com"));
        next.sourceAddress("turoktv.com", "turoktv.com", "turoktv.com");
        assertTrue(library.addresses().isEmpty());
        // After a published move the original domain is a choice of its own. The published one is not.
        next.sourceAddress("turoktv.com", "turoktv.com", "moved.example");
        assertEquals("turoktv.com", library.addresses().get("turoktv.com"));
        next.sourceAddress("turoktv.com", "moved.example", "moved.example");
        assertTrue(library.addresses().isEmpty());
        assertTrue(next.favorite(show));
        assertEquals(12000, next.position(show, first));
    }

    @Test public void onlyTheFirstConfirmedListSetsTheBaseline() {
        assertFalse(observe(first));
        library.toggle(show);
        assertFalse(library.observe(null));
        assertFalse(observe());
        assertFalse(observe(Episode.standalone(show.url, Collections.emptyList())));
        assertFalse(observe(tentative, episode(0, 5), episode(1, 0)));
        assertFalse(observe(second, first, tentative));
        assertNull(library.newEpisodes(show));
        assertTrue(observe(third, first, tentative, third));
        assertPending(1, 3);
    }

    @Test public void seasonTakesPriorityAndPartialOrLateListsCannotResetAnAlert() {
        library.toggle(show);
        assertFalse(observe(episode(1, 95)));
        assertTrue(observe(episode(2, 1), episode(1, 96)));
        assertPending(2, 1);
        assertFalse(observe(episode(1, 97)));
        assertFalse(observe(episode(2, 1)));
        assertFalse(observe(tentative));
        assertFalse(observe());
        assertFalse(library.observe(null));
        assertPending(2, 1);
        assertTrue(observe(episode(2, 3), episode(2, 2)));
        assertPending(2, 3);
    }

    @Test public void readingDetailsOrSavingAnOlderEpisodeDoesNotAcknowledgeTheNewest() {
        library.toggle(show);
        observe(first);
        assertTrue(observe(second, third));
        assertFalse(observe(third));
        library.saveProgress(show, second, 1000, 60000, false, true);
        library.saveProgress(show, tentative, 1000, 60000, false, false);
        library.saveProgress(show, third, 0, 60000, false, false);
        assertPending(1, 3);
        library.saveProgress(show, third, 1, 60000, false, false);
        assertNull(library.newEpisodes(show));
        assertFalse(observe(third));
        assertNull(library.newEpisodes(show));
    }

    @Test public void playbackAheadOfRefreshSurvivesARewatchAndRestart() {
        library.toggle(show);
        observe(first);
        assertTrue(observe(second));
        library.saveProgress(show, episode(2, 1), 0, 60000, true, false);
        assertNull(library.newEpisodes(show));
        library.saveProgress(show, first, 700, 60000, false, true);
        assertFalse(observe(third));
        assertFalse(observe(episode(2, 1)));
        assertTrue(observe(episode(2, 2)));
        Library reopened = new Library(settings, progress, stars);
        assertEquals(2, reopened.newEpisodes(show).season);
        assertEquals(2, reopened.newEpisodes(show).last);
        assertEquals(1, reopened.last(show).season);
        assertEquals(700, reopened.position(show, first));
        assertEquals(1, reopened.favorites().size());
        assertEquals(1, reopened.history().size());
    }

    @Test public void unstarDropsTrackingAndReaddingStartsSilently() {
        library.toggle(show);
        observe(first);
        assertTrue(observe(second));
        library.toggle(show);
        assertNull(library.newEpisodes(show));
        assertFalse(observe(third));
        assertTrue(library.favorites().isEmpty());
        library.toggle(show);
        assertNull(library.newEpisodes(show));
        assertFalse(observe(third));
        assertNull(library.newEpisodes(show));
        assertTrue(observe(episode(1, 4)));
    }

    @Test public void movedArticleKeepsTrackingWithoutMixingProviders() {
        library.toggle(show);
        observe(first);
        Show moved = ModelTest.show("one.test", "series/42-renamed.html");
        Show other = ModelTest.show("two.test", "42-show.html");
        library.toggle(other);
        assertTrue(library.observe(new Details(moved, Collections.singletonList(second))));
        assertPending(1, 2);
        library.saveProgress(other, second, 5000, 60000, false, false);
        assertNull(library.newEpisodes(other));
        assertPending(1, 2);
    }

    @Test public void legacyHistoryProtectsAgainstAPartialFirstList() throws Exception {
        JSONObject old = new JSONObject().put("show", show.toJson()).put("time", 200);
        stars.edit().putString(show.id(), old.toString()).apply();
        old.put("season", 1).put("number", 3).put("position", 2500);
        progress.edit().putString(show.id(), old.toString()).apply();
        assertFalse(observe(first));
        assertFalse(observe(second, third));
        assertNull(library.newEpisodes(show));
        assertEquals(2500, library.last(show).position);
        assertTrue(observe(episode(1, 4)));
    }

    @Test public void legacyPausedStartupDoesNotHideALaterRelease() throws Exception {
        library.toggle(show);
        JSONObject paused = new JSONObject().put("show", show.toJson()).put("season", 1)
                .put("number", 2).put("position", 0).put("completed", false);
        progress.edit().putString(show.id(), paused.toString()).apply();
        assertFalse(observe(first));
        assertTrue(observe(second));
        assertPending(1, 2);
    }

    @Test public void favoritesKeepTheirCategoryAndSortWithoutLosingReleaseTracking() {
        library.toggle(show);
        observe(first);
        library.classify(show, FavoriteLists.Group.WATCHING);
        library.filterFavorites(FavoriteLists.Group.WATCHING);
        library.orderFavorites(FavoriteLists.Sort.NEW);
        Library reopened = new Library(settings, progress, stars);
        assertEquals(FavoriteLists.Sort.NEW, reopened.favoriteOrder());
        assertEquals(FavoriteLists.Group.WATCHING, reopened.favoriteFilter());
        assertEquals(FavoriteLists.Group.WATCHING, reopened.category(show));
        assertTrue(observe(second));
        library.classify(show, FavoriteLists.Group.DONE);
        assertPending(1, 2);
        assertTrue(FavoriteLists.visible(library).isEmpty());
        assertEquals(1, library.favorites().size());
        library.toggle(show);
        library.classify(show, FavoriteLists.Group.PAUSED);
        assertFalse(library.favorite(show));
        library.toggle(show);
        assertEquals(FavoriteLists.Group.DEFAULT, library.category(show));
    }

    @Test public void favoritesAreOrderedWithoutChangingTheUnderlyingLibrary() throws Exception {
        Show a = new Show("turserial.ru", "https://turserial.ru/42-a.html", "A", "", "", "2001", "");
        Show b = new Show("turserial.ru", "https://turserial.ru/43-b.html", "B", "", "", "2023–2024", "");
        stars.edit().putString(a.id(), new JSONObject().put("show", a.toJson()).put("time", 2).toString())
                .putString(b.id(), new JSONObject().put("show", b.toJson()).put("time", 1).toString()).apply();
        library.saveProgress(b, first, 40000, 50000, false, false);
        library.observe(new Details(b, Collections.singletonList(first)));
        library.observe(new Details(b, Arrays.asList(first, second)));
        for (FavoriteLists.Sort sort : FavoriteLists.Sort.values()) {
            library.orderFavorites(sort);
            String expected = sort == FavoriteLists.Sort.ADDED || sort == FavoriteLists.Sort.TITLE ? "A" : "B";
            assertEquals(expected, FavoriteLists.visible(library).get(0).title);
            assertEquals("A", library.favorites().get(0).title);
        }
    }

    @Test public void markingASeasonPreservesOtherPositionsAndOnlyAcknowledgesConfirmedNumbers() {
        Episode nextSeason = episode(2, 1);
        library.toggle(show);
        observe(first);
        observe(first, second, nextSeason);
        library.saveProgress(show, first, 12345, 70000, false, true);
        Details data = new Details(show, Arrays.asList(second, first, tentative, nextSeason));
        library.markWatched(data, first, true);
        assertEquals(0, library.position(show, first));
        assertTrue(library.watched(show, first));
        assertTrue(library.watched(show, second));
        assertFalse(library.watched(show, nextSeason));
        assertEquals(2, library.last(show).number);
        assertFalse(library.last(show).hasNext);
        assertPending(2, 1);
        library.markWatched(data, tentative, false);
        assertPending(2, 1);
        library.markWatched(data, nextSeason, false);
        assertNull(library.newEpisodes(show));
        library.removeHistory(show);
        assertFalse(library.watched(show, first));
    }

    @Test public void manuallyMarkingAnEarlierEpisodeKeepsALaterResumePoint() {
        Details details = new Details(show, Arrays.asList(first, second, third));
        library.saveProgress(show, third, 25000, 70000, false, false);
        library.markWatched(details, first, false);
        assertTrue(library.watched(show, first));
        assertFalse(library.watched(show, second));
        assertEquals(3, library.last(show).number);
        assertEquals(25000, library.position(show, third));
    }

    // Exercise the actual Library and its JSON format on the JVM, replacing only Android storage.
    static SharedPreferences preferences() {
        Map<String, Object> values = new HashMap<>(), edits = new HashMap<>();
        return (SharedPreferences) Proxy.newProxyInstance(LibraryTest.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class, SharedPreferences.Editor.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "contains": return values.containsKey(args[0]);
                        case "getAll": return new HashMap<>(values);
                        case "getLong": case "getString": case "getBoolean": case "getStringSet":
                            return values.getOrDefault(args[0], args[1]);
                        case "edit": return proxy;
                        case "remove": edits.put((String) args[0], null); return proxy;
                        case "putLong": case "putString": case "putBoolean": case "putStringSet":
                            edits.put((String) args[0], args[1]); return proxy;
                        case "apply":
                            edits.forEach((key, value) -> {
                                if (value == null) values.remove(key);
                                else values.put(key, value);
                            });
                            edits.clear();
                            return null;
                        default: throw new AssertionError(method);
                    }
                });
    }
}
