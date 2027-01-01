package app.turkcinema;

import android.content.SharedPreferences;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.junit.Before;
import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class PlayNextTest {
    private final SharedPreferences settings = LibraryTest.preferences(), watch = LibraryTest.preferences();
    private final SharedPreferences stars = LibraryTest.preferences();
    private final Library library = new Library(settings, watch, stars);
    private final EpisodeAlerts alerts = new EpisodeAlerts(LibraryTest.preferences());
    private final Map<String, PlayNext.Row> published = new HashMap<>();
    private final Show a = show("turserial.ru", "Distant city"), b = show("turoktv.com", "Distant city");
    private final Show other = show("turserial.ru", "Another story");

    private static Show show(String source, String title) {
        return new Show(source, "https://" + source + "/" + title.length() + "-show.html", title, "", "", "2022", "");
    }

    private static Episode episode(int number) {
        return new Episode(1, number, "", "https://one.test/watch", Collections.emptyList());
    }

    private void released(Show show, int number) {
        library.observe(new Details(show, List.of(episode(number))));
    }

    @Before public void follow() {
        alerts.interval(60);
        for (Show show : List.of(a, b, other)) {
            library.toggle(show);
            released(show, 10);
        }
    }

    private final Map<String, ResumeCards.Card> started = new HashMap<>();

    private PlayNext.Plan plan() { return new PlayNext.Plan(library, alerts, published, started); }

    private static List<String> ids(List<Show> shows) {
        return shows.stream().map(Show::id).collect(java.util.stream.Collectors.toList());
    }

    private void publish(Show show, int number) {
        published.put(show.id(), new PlayNext.Row(7,
                NewEpisodes.between(Library.order(1, 10), Library.order(1, number))));
    }

    @Test public void matchingSitesShareOneCardForTheFurthestEpisode() {
        assertTrue(plan().publish.isEmpty());
        released(a, 11);
        released(b, 12);
        assertEquals(List.of(b.id()), ids(plan().publish));
        publish(b, 12);
        released(a, 12);
        PlayNext.Plan settled = plan();
        assertTrue(settled.publish.isEmpty());
        assertTrue(settled.remove.isEmpty());
    }

    @Test public void aNewerReleaseReplacesTheCardAndWatchingRemovesIt() {
        released(a, 11);
        publish(a, 11);
        released(a, 12);
        assertEquals(List.of(a.id()), ids(plan().publish));
        assertEquals(Collections.singleton(a.id()), plan().remove.keySet());
        publish(a, 12);
        library.saveProgress(a, episode(12), 1000, 60000, false, false);
        assertTrue(plan().publish.isEmpty());
        assertEquals(Collections.singleton(a.id()), plan().remove.keySet());
    }

    @Test public void watchingAPartOfTheReleaseShortensTheSameCard() {
        released(a, 13);
        publish(a, 13);
        assertTrue(plan().shorten.isEmpty());
        library.saveProgress(a, episode(11), 1000, 60000, true, true);
        PlayNext.Plan plan = plan();
        assertEquals(Collections.singletonList(a.id()), ids(List.copyOf(plan.shorten.keySet())));
        assertTrue(plan.publish.isEmpty());
        assertTrue(plan.remove.isEmpty());
    }

    @Test public void onlyOptedInSavedShowsReachTheHomeScreen() {
        released(other, 11);
        publish(other, 11);
        assertTrue(plan().remove.isEmpty());
        alerts.mute(List.of(other), true);
        assertEquals(Collections.singleton(other.id()), plan().remove.keySet());
        alerts.mute(List.of(other), false);
        alerts.interval(0);
        assertEquals(Collections.singleton(other.id()), plan().remove.keySet());
        alerts.interval(60);
        library.toggle(other);
        assertEquals(Collections.singleton(other.id()), plan().remove.keySet());
        assertTrue(plan().publish.isEmpty());
    }

    @Test public void unstarringTheSiteOfACardPublishesTheOtherSite() {
        released(a, 11);
        released(b, 11);
        library.saveProgress(a, episode(5), 1000, 60000, false, false);
        publish(a, 11);
        assertTrue(plan().publish.isEmpty());
        library.toggle(a);
        assertEquals(List.of(b.id()), ids(plan().publish));
        assertEquals(Collections.singleton(a.id()), plan().remove.keySet());
    }

    @Test public void theLimitCoversCardsThatAreAlreadyPublished() {
        for (int i = 0; i < 14; i++) {
            Show show = new Show("turserial.ru", "https://turserial.ru/" + (500 + i) + "-show.html",
                    "Separate story " + (char) ('A' + i), "", "", "2022", "");
            library.toggle(show);
            released(show, 10);
            released(show, 11);
        }
        List<Show> cards = plan().publish;
        assertEquals(10, cards.size());
        for (Show show : cards) publish(show, 11);
        assertTrue(plan().publish.isEmpty());
        assertTrue(plan().remove.isEmpty());
    }

    @Test public void aStartedStoryKeepsOneCardAndMentionsItsReleases() {
        library.saveProgress(a, episode(9), 600_000, 3_600_000, false, true);
        released(b, 12);
        PlayNext.Plan plan = plan();
        assertEquals(List.of(a.id()), ids(plan.resume.publish));
        assertTrue(plan.publish.isEmpty());
        assertEquals(Library.order(1, 12), plan.resume.fresh(a).order());
        resumed(a);
        assertTrue(plan().resume.publish.isEmpty());
        assertTrue(plan().resume.remove.isEmpty());
        assertTrue(plan().resume.refresh.isEmpty());
        // A release or a muted show only changes the card, so a removed one does not come back.
        released(b, 13);
        assertRefreshed(a);
        resumed(a);
        alerts.mute(List.of(a, b), true);
        assertRefreshed(a);
    }

    private void resumed(Show show) {
        started.put(show.id(), new ResumeCards.Card(8, library.last(show), plan().resume.fresh(show)));
    }

    private void assertRefreshed(Show show) {
        ResumeCards resume = plan().resume;
        assertEquals(List.of(show.id()), ids(List.copyOf(resume.refresh.keySet())));
        assertTrue(resume.publish.isEmpty());
        assertTrue(resume.remove.isEmpty());
    }

    @Test public void aStartOfTheNextEpisodeKeepsTheCard() throws Exception {
        library.saveProgress(a, episode(9), 600_000, 3_600_000, false, true);
        resumed(a);
        Thread.sleep(2);
        library.saveProgress(a, episode(10), 30_000, 3_600_000, false, true);
        assertEquals(List.of(a.id()), ids(plan().resume.publish));
        // A look at another site leaves the card of the first one as it is.
        resumed(a);
        Thread.sleep(2);
        library.saveProgress(b, episode(10), 30_000, 3_600_000, false, true);
        assertTrue(plan().resume.publish.isEmpty());
        assertTrue(plan().resume.remove.isEmpty());
        // Real viewing there moves the card to that site.
        library.saveProgress(b, episode(10), 600_000, 3_600_000, false, true);
        assertEquals(List.of(b.id()), ids(plan().resume.publish));
        assertEquals(Collections.singleton(a.id()), plan().resume.remove.keySet());
    }

    @Test public void aCardThatLeavesTheRowRemembersWhetherAnythingChanged() throws Exception {
        library.saveProgress(a, episode(9), 600_000, 3_600_000, false, true);
        released(a, 12);
        publish(a, 12);
        resumed(a);
        PlayNext.Plan plan = plan();
        // The started story covers its release. A release card that was removed must not return afterwards.
        assertEquals(Collections.singleton(a.id()), plan.remove.keySet());
        assertEquals(Collections.singleton(a.id()), plan.settled);
        assertEquals(Collections.singleton(a.id()), plan.resume.settled);
        library.toggleTvContinue();
        assertEquals(Collections.singleton(a.id()), plan().resume.settled);
        Thread.sleep(2);
        library.saveProgress(a, episode(9), 900_000, 3_600_000, false, true);
        released(a, 13);
        assertTrue(plan().settled.isEmpty());
        assertTrue(plan().resume.settled.isEmpty());
    }

    @Test public void aFavoriteThatJoinsTwoPagesLeavesOneCard() {
        Show undated = new Show("turserial.ru", "https://turserial.ru/1-show.html", "Ветер", "", "", "", "");
        Show dated = new Show("turoktv.com", "https://turoktv.com/2-show.html", "Ветер", "", "", "2024", "");
        for (Show show : List.of(undated, dated))
            library.saveProgress(show, episode(3), 600_000, 3_600_000, false, true);
        assertEquals(2, plan().resume.publish.size());
        library.toggle(new Show("turkishtv.cc", "https://turkishtv.cc/3-show.html", "Ветер", "", "", "2024", ""));
        assertEquals(1, plan().resume.publish.size());
    }

    @Test public void startedEpisodesDoNotDependOnNotificationsOrFavorites() {
        alerts.interval(0);
        Show unsaved = show("turserial.ru", "Only in history");
        library.saveProgress(unsaved, episode(3), 600_000, 3_600_000, false, true);
        assertEquals(List.of(unsaved.id()), ids(plan().resume.publish));
        assertNotNull(OpenEpisode.find(library, EpisodeNotifications.tag(unsaved)));
        resumed(unsaved);
        library.hideContinuing(List.of(unsaved));
        assertEquals(Collections.singleton(unsaved.id()), plan().resume.remove.keySet());
        library.saveProgress(unsaved, episode(3), 900_000, 3_600_000, false, true);
        assertEquals(List.of(unsaved.id()), ids(plan().resume.publish));
        library.toggleTvContinue();
        assertTrue(plan().resume.publish.isEmpty());
        assertEquals(Collections.singleton(unsaved.id()), plan().resume.remove.keySet());
    }

    @Test public void aGlanceAtAnEpisodeAndAnUnknownSuccessorStayOffTheHomeScreen() {
        library.saveProgress(a, episode(9), 60_000, 3_600_000, false, true);
        assertTrue(plan().resume.publish.isEmpty());
        // A short video reaches the same share of its length sooner.
        library.saveProgress(a, episode(9), 60_000, 600_000, false, true);
        assertEquals(List.of(a.id()), ids(plan().resume.publish));
        library.saveProgress(a, episode(9), 0, 3_600_000, true, true);
        assertTrue(plan().resume.publish.isEmpty());
    }

    @Test public void aFinishedEpisodeNamesTheNextOneUntilItIsAnnouncedAsNew() {
        Details page = new Details(a, List.of(episode(8), episode(9), episode(10)));
        library.saveProgress(page, 1, 3_600_000, 3_600_000, true);
        assertEquals(List.of(a.id()), ids(plan().resume.publish));
        library.saveProgress(new Details(a, List.of(episode(10), episode(11))), 0, 3_600_000, 3_600_000, true);
        released(a, 11);
        assertTrue(plan().resume.publish.isEmpty());
        assertEquals(List.of(a.id()), ids(plan().publish));
        alerts.interval(0);
        assertEquals(List.of(a.id()), ids(plan().resume.publish));
    }

    @Test public void theNewestStartedStoriesFillALimitedRow() throws Exception {
        for (int i = 0; i < 8; i++) {
            library.saveProgress(show("turserial.ru", "Started " + "x".repeat(i + 1)), episode(1),
                    600_000, 3_600_000, false, true);
            Thread.sleep(2);
        }
        List<String> cards = ids(plan().resume.publish);
        assertEquals(ResumeCards.LIMIT, cards.size());
        assertEquals(show("turserial.ru", "Started xxxxxxxx").id(), cards.get(0));
    }

    @Test public void startedCardsRejectDamagedValues() {
        ResumeCards.Card card = ResumeCards.Card.read("15:1700000000000:4294967301");
        assertEquals(15, card.program);
        assertEquals(1700000000000L, card.time);
        assertEquals(Library.order(1, 5), card.order);
        assertEquals(card.toString(), ResumeCards.Card.read(card.toString()).toString());
        for (Object broken : new Object[]{null, 5L, "", "15", "15:3", "-1:3:1", "a:b:c", "1:2:3:4"})
            assertNull(ResumeCards.Card.read(broken));
    }

    @Test public void savedRowsRejectDamagedValues() {
        PlayNext.Row row = PlayNext.Row.read("15:" + Library.order(2, 7) + ":5");
        assertEquals(5, row.first);
        assertEquals(15, row.program);
        assertEquals(Library.order(2, 7), row.order);
        assertEquals(row.toString(), PlayNext.Row.read(row.toString()).toString());
        for (Object broken : new Object[]{null, 5L, "", "15", "15:", "15:3", "-1:3:1", "a:b:c", "1:2:3:4"})
            assertNull(PlayNext.Row.read(broken));
    }

    @Test public void homeScreenLinksOpenOnlySavedShows() {
        List<Show> favorites = library.favorites();
        assertEquals(b.id(), OpenEpisode.find(favorites, EpisodeNotifications.tag(b)).id());
        library.toggle(b);
        assertNull(OpenEpisode.find(library.favorites(), EpisodeNotifications.tag(b)));
        assertNull(OpenEpisode.find(favorites, null));
        assertNull(OpenEpisode.find(favorites, b.id()));
    }
}
