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
    private final Show first = show("turserial.ru", "2022");
    private final Show other = show("turoktv.com", "2022");
    private final Show remake = show("turkishtv.cc", "2025");
    private final List<Show> favorites = Arrays.asList(first, other, remake);
    private final ShowGroups groups = ShowGroups.of(favorites, Collections.emptyList(), favorites, null);

    private static Show show(String source, String year) {
        return new Show(source, "https://" + source + "/123-show.html", "Distant city", "", "", year, "");
    }

    private static Episode episode(int season, int number) {
        return new Episode(season, number, "", "https://one.test/watch", Collections.emptyList());
    }

    private static NewEpisodes release(int season, int number) {
        return NewEpisodes.between(Library.order(season, number) - 1, Library.order(season, number));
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

    @Test public void theFeatureIsOfferedOnceAndNeverAfterADecision() {
        assertTrue(prefs.undecided());
        prefs.offered();
        assertFalse(new EpisodeAlerts(store).undecided());
        assertEquals(0, prefs.minutes());
        EpisodeAlerts declined = new EpisodeAlerts(LibraryTest.preferences());
        declined.interval(0);
        assertFalse(declined.undecided());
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

    @Test public void settingsListAMutedShowOnceAndUnmuteAllItsSites() {
        prefs.interval(60);
        prefs.mute(List.of(first, other), true);
        List<List<Show>> silent = prefs.silent(List.of(first, remake, other));
        assertEquals(1, silent.size());
        assertEquals(Set.of(first, other), Set.copyOf(silent.get(0)));
        prefs.mute(silent.get(0), false);
        assertTrue(prefs.include(first));
        assertTrue(prefs.include(other));
        assertTrue(prefs.silent(List.of(first, remake, other)).isEmpty());
        // A site saved later can differ from the others. Its show must still be reachable here.
        prefs.mute(List.of(other), true);
        assertEquals(Set.of(first, other), Set.copyOf(prefs.silent(List.of(first, remake, other)).get(0)));
    }

    @Test public void mutingSurvivesReopenAndDoesNotAffectOtherFavoritesOrManualChecks() {
        prefs.interval(15);
        prefs.mute(List.of(first), true);
        assertFalse(new EpisodeAlerts(store).include(first));
        assertTrue(prefs.include(other));
        library.toggle(first);
        assertFalse(library.observe(details(first, episode(1, 1))));
        assertTrue(library.observe(details(first, episode(1, 2))));
        assertFalse(prefs.shouldNotify(first, library.newEpisodes(first), groups));
        prefs.mute(List.of(first), false);
        assertTrue(prefs.include(first));
        prefs.interval(0);
        assertFalse(prefs.shouldNotify(first, release(1, 3), groups));
    }

    @Test public void alertOnceAcrossMatchingSourcesAndKeepRemakesSeparate() {
        NewEpisodes release = release(2, 1);
        prefs.interval(60);
        assertFalse(prefs.shouldNotify(first, null, groups));
        assertTrue(prefs.shouldNotify(first, release, groups));
        prefs.sent(first, release);
        assertFalse(new EpisodeAlerts(store).shouldNotify(first, release, groups));
        assertFalse(prefs.shouldNotify(other, release, groups));
        assertTrue(prefs.shouldNotify(remake, release, groups));
        assertTrue(prefs.shouldNotify(other, release(2, 2), groups));
        assertTrue(prefs.shouldNotify(first, release(3, 1), groups));
    }

    @Test public void aSlowerSiteDoesNotRepeatAnOlderEpisodeOfTheSameSeason() {
        prefs.interval(60);
        prefs.sent(first, release(2, 7));
        assertFalse(prefs.shouldNotify(other, release(2, 6), groups));
        assertTrue(prefs.shouldNotify(other, release(2, 8), groups));
        // The other site may count the same story as the end of season one.
        assertTrue(prefs.shouldNotify(other, release(1, 40), groups));
        assertTrue(prefs.shouldNotify(remake, release(2, 6), groups));
    }

    @Test public void anInterruptedScanContinuesAfterTheLastVisitedShow() {
        assertEquals(favorites, prefs.rotate(favorites));
        prefs.visited(first);
        assertEquals(List.of(other, remake, first), new EpisodeAlerts(store).rotate(favorites));
        prefs.visited(remake);
        assertEquals(favorites, prefs.rotate(favorites));
        assertEquals(List.of(first, other), prefs.rotate(List.of(first, other)));
        assertTrue(prefs.rotate(Collections.emptyList()).isEmpty());
    }

    @Test public void rangeCoversOnlyUnwatchedEpisodesAfterTheStartingPoint() {
        library.toggle(first);
        library.observe(details(first, episode(2, 28)));
        assertNull(library.newEpisodes(first));
        library.observe(details(first, episode(2, 31)));
        NewEpisodes fresh = library.newEpisodes(first);
        assertEquals(29, fresh.first);
        assertEquals(31, fresh.last);
        assertEquals(3, fresh.count());
        assertTrue(fresh.contains(episode(2, 29)));
        assertFalse(fresh.contains(episode(2, 28)));
        assertFalse(fresh.contains(episode(1, 30)));
        library.saveProgress(first, episode(2, 30), 1, 0, true, true);
        assertEquals(1, library.newEpisodes(first).count());
        assertEquals(31, library.newEpisodes(first).last);
        library.saveProgress(first, episode(2, 31), 1, 0, true, false);
        assertNull(library.newEpisodes(first));
    }

    @Test public void aNewSeasonNamesOnlyItsLatestEpisode() {
        NewEpisodes fresh = NewEpisodes.between(Library.order(1, 40), Library.order(2, 44));
        assertEquals(44, fresh.first);
        assertEquals(1, fresh.count());
        assertNull(NewEpisodes.between(Library.order(2, 1), Library.order(1, 40)));
        assertNull(NewEpisodes.between(0, 0));
    }

    @Test public void countOnlyUnwatchedConfirmedReleasesOnEnabledSourcesOncePerShow() {
        library.selectSources(new HashSet<>(Arrays.asList(first.source, other.source)));
        Episode release = episode(1, 2);
        for (Show show : favorites) {
            library.toggle(show);
            library.observe(details(show, episode(1, 1)));
        }
        assertTrue(ShowGroups.arrivals(library).posters().isEmpty());
        for (Show show : favorites) library.observe(details(show, release));
        assertEquals(1, ShowGroups.arrivals(library).posters().size());
        // The same story on another site is not news after the episode has been watched here.
        library.saveProgress(first, release, 1, 0, false, false);
        assertTrue(ShowGroups.arrivals(library).posters().isEmpty());
        library.observe(details(other, episode(1, 3)));
        assertEquals(other.id(), ShowGroups.arrivals(library).posters().get(0).id());
        assertEquals(1, library.newEpisodes(other, favorites).count());
        // A site with its own season numbering cannot be compared.
        library.observe(details(other, episode(2, 1)));
        library.saveProgress(first, episode(1, 9), 1, 0, false, false);
        assertEquals(2, library.newEpisodes(other, favorites).season);
    }

    @Test public void aFilteredPageStillKnowsWhatWasWatchedOnAHiddenSite() {
        for (Show show : Arrays.asList(first, other)) {
            library.toggle(show);
            library.observe(details(show, episode(1, 10)));
            library.observe(details(show, episode(1, 11)));
        }
        List<Show> page = Collections.singletonList(first);
        ShowGroups filtered = ShowGroups.of(page, Collections.emptyList(), page, null);
        assertEquals(1, new PosterStatus(first, false, filtered, ShowGroups.arrivals(library), library).arrivals);
        library.saveProgress(other, episode(1, 11), 1, 0, false, false);
        assertFalse(new PosterStatus(first, false, filtered, ShowGroups.arrivals(library), library).pending);
        // The mark must survive both without the favorite and without the history record.
        library.toggle(other);
        assertTrue(ShowGroups.arrivals(library).posters().isEmpty());
        library.removeHistory(other);
        assertTrue(ShowGroups.arrivals(library).posters().isEmpty());
        library.observe(details(first, episode(1, 12)));
        assertEquals(12, library.newEpisodes(first).first);
    }

    @Test public void badgeShelfAndHomeCardNameTheSameSite() {
        library.toggle(other);
        library.observe(details(other, episode(1, 18)));
        library.observe(details(other, episode(1, 27)));
        library.toggle(first);
        library.observe(details(first, episode(1, 21)));
        library.observe(details(first, episode(1, 27)));
        ShowGroups arrivals = ShowGroups.arrivals(library);
        Show card = arrivals.posters().get(0);
        int count = library.newEpisodes(card, arrivals.variants(card)).count();
        assertEquals(9, count);
        for (Show show : Arrays.asList(first, other)) {
            assertEquals(count, new PosterStatus(show, false, arrivals, arrivals, library).arrivals);
            // An alert describes the site that was checked, which need not be the one on the card.
            assertEquals(count, library.newEpisodes(show, arrivals.variants(card)).count());
        }
        // The site used last wins while it is equally complete.
        library.saveProgress(first, episode(1, 24), 1, 0, false, false);
        assertEquals(first.id(), library.newest(arrivals.variants(card)).id());
        library.observe(details(other, episode(1, 28)));
        assertEquals(other.id(), library.newest(arrivals.variants(card)).id());
    }
}
