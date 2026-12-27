package app.turkcinema;

import app.turkcinema.Models.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class EpisodeRouteTest {
    @Test public void explicitEditionMarkersAreRecognizedInLinksAsWellAsLabels() {
        for (String url : List.of("https://b.test/2?part=2", "https://b.test/2?episode=2&dub=1",
                "https://b.test/2-%D1%87%D0%B0%D1%81%D1%82%D1%8C-1.html")) {
            assertTrue(url, match(first, new Episode(1, 2, "", url, Collections.emptyList()), third).ask);
        }
        assertTrue(EpisodeRoute.namedEdition(List.of(
                new Stream("https://b.test/2.m3u8?translation=2", "", false, "720p"))));
        assertFalse(EpisodeRoute.namedEdition(List.of(
                new Stream("https://b.test/2.m3u8?season=1&episode=2", "", false, "720p"))));
    }

    private final Show a = ModelTest.show("a.test", "1-a.html"), b = ModelTest.show("b.test", "2-b.html");
    private final Show c = ModelTest.show("c.test", "3-c.html");
    private final Episode first = number(1), second = number(2), third = number(3);
    private final Details original = new Details(a, Arrays.asList(first, second, third));

    private Episode number(int i) { return new Episode(1, i, "", "", Collections.emptyList()); }

    private EpisodeRoute.Match match(Episode... episodes) {
        return EpisodeRoute.match(original, second, new Details(b, Arrays.asList(episodes)));
    }

    @Test public void automaticRequiresCompatibleFreshNumbering() {
        assertFalse(match(first, second, third).ask);
        assertTrue(match(first, second).ask);
        assertTrue(match(first, second, third, number(4)).ask);
        assertNull(match(first, third));
        assertNull(match(first, second, second));
        assertNull(match(first, new Episode(1, 2, "?", "", Collections.emptyList())));
        assertNull(match(first, new Episode(2, 2, "", "", Collections.emptyList())));
        assertNull(EpisodeRoute.match(original, Episode.standalone("", Collections.emptyList()), original));
    }

    @Test public void incompatibleShowsAreRejectedAndDifferentPartsOrDubsNeedConsent() {
        assertTrue(match(first, new Episode(1, 2, "Dub B", "", Collections.emptyList()), third).ask);
        assertTrue(match(first, new Episode(1, 2, "", "https://b.test/2-part-1.html", Collections.emptyList()), third).ask);
        Show remake = new Show(b.source, b.url, b.title, "", "", "2025", "");
        assertNull(EpisodeRoute.match(original, second, new Details(remake, original.episodes)));
        assertNull(EpisodeRoute.match(original, second, original));
    }

    @Test public void alternativeQueueIsFiniteStableAndUsesOnlyEnabledDistinctSources() {
        EpisodeRoute route = new EpisodeRoute(a, Arrays.asList(a, b, b, c), s -> s == c ? 10 : 0);
        assertSame(c, route.poll());
        assertSame(b, route.poll());
        assertNull(route.poll());
        assertNull(route.poll());
    }

    @Test public void onlyDirectUniqueUntriedStreamsAreEligible() {
        Stream web = new Stream("https://b.test/web", "", true, "Web");
        Stream direct = new Stream("https://b.test/media.m3u8", "", false, "720p");
        EpisodeRoute route = new EpisodeRoute(a, Arrays.asList(b, c), s -> 0);
        assertEquals(Collections.singletonList(direct), route.direct(Arrays.asList(web, direct, direct)));
        assertTrue(route.direct(Arrays.asList(direct, web)).isEmpty());
    }

    @Test public void reliabilityBeatsResolutionAndStartupBreaksTies() {
        assertTrue(RouteHistory.score(10, 2, 2700, 480) > RouteHistory.score(1, 15, 1, 1080));
        assertTrue(RouteHistory.score(5, 1, 1000, 720) > RouteHistory.score(5, 1, 5000, 720));
        assertTrue(RouteHistory.score(1, 0, 2700, 480) > RouteHistory.score(0, 0, 0, 0));
    }

    @Test public void onlyQualityLabelsAllowUnattendedEditionSwitches() {
        assertTrue(EpisodeRoute.namedEdition(Arrays.asList(
                new Stream("https://test.example/1", "", false, "Dub A"))));
        assertFalse(EpisodeRoute.namedEdition(Arrays.asList(
                new Stream("https://test.example/1", "", false, "1080p"),
                new Stream("https://test.example/2", "", false, "HLS"))));
    }

    @Test public void explicitWebChoiceDiscardsAllQueuedAutomaticSources() {
        EpisodeRoute route = new EpisodeRoute(a, Arrays.asList(b, c), s -> 0);
        assertTrue(route.available());
        route.skipRemaining();
        assertFalse(route.available());
        assertNull(route.poll());
    }
}
