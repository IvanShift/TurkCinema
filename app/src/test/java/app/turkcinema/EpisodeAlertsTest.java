package app.turkcinema;

import android.content.SharedPreferences;
import app.turkcinema.Models.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public final class EpisodeAlertsTest {
    private final SharedPreferences store = LibraryTest.preferences();
    private final EpisodeAlerts prefs = new EpisodeAlerts(store);
    private final Library library = new Library(LibraryTest.preferences(), LibraryTest.preferences(),
            LibraryTest.preferences());
    private final Show first = show("one.test", "2022");
    private final Show other = show("two.test", "2022");
    private final Show remake = show("three.test", "2025");
    private final List<Show> favorites = Arrays.asList(first, other, remake);
    private final ShowGroups groups = ShowGroups.of(favorites, Collections.emptyList(), favorites, null);

    private static Show show(String source, String year) {
        return new Show(source, "https://" + source + "/123-show.html", "Distant city", "", "", year, "");
    }

    private static Episode episode(int season, int number) {
        return new Episode(season, number, "", "https://one.test/watch", Collections.emptyList());
    }

    private static Details details(Show show, Episode episode) {
        return new Details(show, Collections.singletonList(episode));
    }

    @Test public void halfDayAndFullDayAreNotificationIntervalsOnly() {
        assertEquals(Arrays.asList(15, 30, 60, 120, 240, 360, 720, 1440, 0), EpisodeAlerts.OPTIONS);
        assertEquals(Arrays.asList(15, 30, 60, 120, 240, 360, 0), RefreshSchedule.OPTIONS);
        for (int minutes : new int[]{720, 1440}) {
            assertTrue(EpisodeAlerts.valid(minutes));
            prefs.interval(minutes);
            assertEquals(minutes, new EpisodeAlerts(store).minutes());
            assertFalse(RefreshSchedule.OPTIONS.contains(minutes));
            assertEquals(60, RefreshSchedule.minutes(minutes));
        }
        assertFalse(EpisodeAlerts.valid(1441));
    }

    @Test public void optInIsExplicitAndInvalidIntervalsAreOff() {
        assertEquals(0, prefs.minutes());
        assertFalse(prefs.include(first));
        for (int invalid : new int[]{-1, 1, 14, 24, 0, 900}) {
            prefs.interval(invalid);
            assertEquals(0, prefs.minutes());
        }
        for (int allowed : EpisodeAlerts.OPTIONS) {
            prefs.interval(allowed);
            assertEquals(allowed, new EpisodeAlerts(store).minutes());
            assertEquals(allowed > 0, prefs.include(first));
        }
    }

    @Test public void oneActionMutesTheEntireSelectionEvenWhenPreviouslyMixed() {
        prefs.interval(720);
        List<Show> linked = List.of(first, other);
        prefs.mute(List.of(first), true);
        assertFalse(prefs.allMuted(linked));
        prefs.mute(linked, true);
        assertTrue(new EpisodeAlerts(store).allMuted(linked));
        assertFalse(prefs.include(other));
        assertTrue(prefs.include(remake));
        prefs.mute(linked, false);
        assertTrue(prefs.include(first));
        assertTrue(prefs.include(other));
    }

    @Test public void mutingSurvivesReopenAndDoesNotAffectOtherFavoritesOrManualChecks() {
        prefs.interval(15);
        prefs.mute(List.of(first), true);
        assertFalse(new EpisodeAlerts(store).include(first));
        assertTrue(prefs.include(other));
        library.toggle(first);
        assertFalse(library.observe(details(first, episode(1, 1))));
        assertTrue(library.observe(details(first, episode(1, 2))));
        assertFalse(prefs.shouldNotify(first, library.newEpisode(first), groups));
        prefs.mute(List.of(first), false);
        assertTrue(prefs.include(first));
        prefs.interval(0);
        assertFalse(prefs.shouldNotify(first, episode(1, 3), groups));
    }

    @Test public void alertOnceAcrossMatchingSourcesAndKeepRemakesSeparate() {
        Episode release = episode(2, 1);
        prefs.interval(60);
        assertFalse(prefs.shouldNotify(first, null, groups));
        assertTrue(prefs.shouldNotify(first, release, groups));
        prefs.sent(first, release);
        assertFalse(new EpisodeAlerts(store).shouldNotify(first, release, groups));
        assertFalse(prefs.shouldNotify(other, release, groups));
        assertTrue(prefs.shouldNotify(remake, release, groups));
        assertTrue(prefs.shouldNotify(other, episode(2, 2), groups));
        assertTrue(prefs.shouldNotify(first, episode(3, 1), groups));
    }

    @Test public void countOnlyUnwatchedConfirmedReleasesOnEnabledSourcesOncePerShow() {
        Set<String> enabled = new HashSet<>(Arrays.asList(first.source, other.source));
        Episode release = episode(1, 2);
        for (Show show : favorites) {
            library.toggle(show);
            library.observe(details(show, episode(1, 1)));
        }
        assertTrue(FavoriteLists.arrivals(library, favorites, enabled).isEmpty());
        for (Show show : favorites) library.observe(details(show, release));
        List<Show> arrivals = FavoriteLists.arrivals(library, favorites, enabled);
        assertEquals(Arrays.asList(first, other), arrivals);
        assertEquals(1, ShowGroups.of(arrivals, Collections.emptyList(), favorites, null).posters().size());
        library.saveProgress(first, release, 1, 0, false, false);
        assertEquals(Collections.singletonList(other), FavoriteLists.arrivals(library, favorites, enabled));
    }
}
