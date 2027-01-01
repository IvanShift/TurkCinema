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

    private PlayNext.Plan plan() { return new PlayNext.Plan(library, alerts, published); }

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
