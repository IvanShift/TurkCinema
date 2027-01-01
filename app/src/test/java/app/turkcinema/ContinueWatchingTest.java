package app.turkcinema;

import android.content.SharedPreferences;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class ContinueWatchingTest {
    private final SharedPreferences watch = LibraryTest.preferences();
    private final SharedPreferences stars = LibraryTest.preferences();
    private final Library library = new Library(LibraryTest.preferences(), watch, stars);
    private final Show show = ModelTest.show("turoktv.com", "27-test.html");
    private final Show other = ModelTest.show("turserial.ru", "10-test.html");
    private final Episode one = episode(1, 1), two = episode(1, 2), three = episode(1, 3);
    private final Details details = playlist(one, two, three);

    private static Episode episode(int season, int number) {
        return new Episode(season, number, "", "", Collections.emptyList());
    }

    private Details playlist(Episode... episodes) {
        return new Details(show, Arrays.asList(episodes));
    }

    @Test public void earlyBookmarkShowsLessThanOnePercentRatherThanAnEmptyStart() {
        library.saveProgress(details, 0, 38000, 6759000, false);
        assertEquals("<1", ContinueProgress.of(library.last(show)).percentLabel());
        library.saveProgress(details, 0, 60000, 120000, false);
        assertEquals("50", ContinueProgress.of(library.last(show)).percentLabel());
    }

    @Test public void everyStartedEpisodeKeepsItsOwnLengthUntilTheHistoryIsRemoved() {
        library.saveProgress(details, 0, 12000, 60000, false);
        library.saveProgress(details, 1, 21000, 90000, false);
        library.saveProgress(other, one, 36000, 70000, false, false);
        Library.Record last = library.last(show);
        assertEquals(60000, library.length(show, one, last));
        assertEquals(90000, library.length(show, two, last));
        assertEquals(0, library.length(show, three, last));
        assertEquals(1, ContinueProgress.of(library.position(show, one), library.length(show, one, last)).minutes);

        // A player that has not learned the length yet must not erase the known one.
        library.saveProgress(details, 0, 15000, 0, false);
        assertEquals(60000, library.length(show, one, library.last(show)));

        library.removeHistory(show);
        assertEquals(0, library.length(show, one, null));
        assertEquals(0, library.length(show, two, null));
        assertEquals(70000, library.length(other, one, null));
    }

    @Test public void lengthFromAnOlderVersionComesFromTheLastEpisodeOnly() {
        library.saveProgress(details, 1, 21000, 90000, false);
        Library.Record last = library.last(show);
        watch.edit().remove(Library.LENGTH + show.id() + ":1:2").apply();
        assertEquals(90000, library.length(show, two, last));
        assertEquals(0, library.length(show, one, last));
        assertNull(ContinueProgress.of(5000, library.length(show, one, last)));
    }

    @Test public void hideIsLocalToContinueKeepsEveryBookmarkAndReturnsAfterPlayback() {
        library.toggle(show);
        library.observe(playlist(one));
        library.observe(details);
        library.saveProgress(details, 0, 12000, 60000, false);
        library.saveProgress(details, 1, 21000, 60000, false);
        library.saveProgress(other, one, 36000, 60000, false, false);
        long before = library.last(show).time;

        library.hideContinuing(Collections.singletonList(show));
        Library after = new Library(LibraryTest.preferences(), watch, stars);
        assertEquals(2, after.history().size());
        assertEquals(before, after.last(show).time);
        assertEquals(12000, after.position(show, one));
        assertEquals(21000, after.position(show, two));
        assertTrue(after.favorite(show));
        assertEquals(3, after.newEpisodes(show).last);
        assertEquals(1, after.continuing().size());
        assertEquals(other.id(), after.continuing().get(0).id());

        after.saveProgress(details, 1, 24000, 60000, false);
        assertEquals(2, after.continuing().size());
        assertEquals(24000, after.position(show, two));
    }

    @Test public void hidingAGroupedCardCannotLeaveItsSecondSourceBehind() {
        library.saveProgress(details, 0, 12000, 60000, false);
        library.saveProgress(other, one, 36000, 60000, false, false);
        ShowGroups groups = ShowGroups.of(library.continuing(), library.history(), library.favorites(), null);
        assertEquals(1, groups.posters().size());
        library.hideContinuing(groups.variants(show));
        assertTrue(library.continuing().isEmpty());
        assertEquals(36000, library.position(other, one));
        library.removeHistory(show);
        library.removeHistory(other);
        assertTrue(watch.getAll().isEmpty());
    }

    @Test public void historyRemainsOnWatchedEpisodeAndContinueUsesExactLiveSuccessor() {
        Details reversed = playlist(three, two, one);
        library.saveProgress(reversed, 2, 60000, 60000, true);
        Library.Record last = library.last(show);
        assertEquals(1, last.number);
        assertEquals(2, last.nextEpisode);
        assertEquals(1, DetailSelection.shortcut(reversed, show.id(), last, false));
        assertEquals(2, DetailSelection.shortcut(reversed, show.id(), last, true));
        assertEquals(-1, DetailSelection.shortcut(reversed, other.id(), last, true));
        assertEquals(-1, DetailSelection.shortcut(playlist(one, three), show.id(), last, false));
        assertEquals(-1, DetailSelection.shortcut(playlist(one, one, two), show.id(), last, true));
        assertEquals(-1, DetailSelection.shortcut(details, show.id(), null, true));
        library.markWatched(details, two, false);
        assertEquals(3, library.last(show).nextEpisode);
        library.markWatched(details, three, false);
        assertTrue(library.continuing().isEmpty());
    }

    @Test public void neverInventNextFromGapDuplicateProvisionalDifferentSeasonOrOldBoolean() {
        Episode maybe = new Episode(1, 2, Episode.PROVISIONAL, "", Collections.emptyList());
        for (Details source : Arrays.asList(playlist(one, three), playlist(one, two, two),
                playlist(one, maybe), playlist(one, episode(2, 1)))) {
            library.saveProgress(source, 0, 60000, 60000, true);
            assertEquals(0, library.last(show).nextEpisode);
        }
        library.saveProgress(show, one, 60000, 60000, true, true);
        assertEquals(0, library.last(show).nextEpisode);
    }

    @Test public void sourceChoicesMergeKnownPagesKeepRemakesApartAndHonorDisabledSources() {
        Show remake = new Show("turkishtv.cc", "https://turkishtv.cc/24-film.html",
                show.title, "", "", "1984", "");
        Show disabled = ModelTest.show("ruturkserial.net", "13-unwanted.html");
        library.saveProgress(details, 0, 6000, 60000, false);
        library.toggle(other);
        library.toggle(disabled);
        ShowGroups options = ShowNavigation.sources(show, Arrays.asList(show, remake), library.history(),
                library.favorites(), new java.util.HashSet<>(Arrays.asList(show.source, other.source, remake.source)));
        assertEquals(2, options.variants(show).size());
        assertEquals(other.id(), options.favorite(show).id());
        assertEquals(show.id(), options.latest(show).id());
        assertEquals(1, options.variants(remake).size());
    }

    @Test public void progressIsBoundedAndRemainingMinutesRoundUpWithoutOverflow() {
        library.saveProgress(details, 0, 120000, 360001, false);
        ContinueProgress progress = ContinueProgress.of(library.last(show));
        assertEquals(33, progress.percent);
        assertEquals(5, progress.minutes);
        library.saveProgress(details, 0, 99999, 100000, false);
        progress = ContinueProgress.of(library.last(show));
        assertEquals(99, progress.percent);
        assertEquals(1, progress.minutes);
        library.saveProgress(details, 0, Long.MAX_VALUE - 1, Long.MAX_VALUE, false);
        assertEquals(99, ContinueProgress.of(library.last(show)).percent);
    }

    @Test public void completedOrUnknownDurationDoesNotDisplayAFakeProgressBar() {
        assertNull(ContinueProgress.of(null));
        library.saveProgress(details, 0, 5000, 0, false);
        assertNull(ContinueProgress.of(library.last(show)));
        library.saveProgress(details, 0, 120000, 120000, true);
        assertNull(ContinueProgress.of(library.last(show)));
    }

    @Test public void portableCopyKeepsHiddenStateAndNextHintButRejectsInventedNumbers() throws Exception {
        library.saveProgress(details, 0, 60000, 60000, true);
        library.hideContinuing(Collections.singletonList(show));
        String backup = BackupData.export(Collections.emptyMap(), stars.getAll(), watch.getAll()).text;
        BackupData data = BackupData.parse(backup);
        Library.Record imported = Library.Record.read((String) data.history.get(show.id()).get(show.id()));
        assertTrue(imported.hidden);
        assertEquals(2, imported.nextEpisode);
        org.json.JSONObject malformed = new org.json.JSONObject(backup);
        malformed.getJSONArray("history").getJSONObject(0).put("nextEpisode", 42);
        assertThrows(IllegalArgumentException.class, () -> BackupData.parse(malformed.toString()));
    }
}
