package app.turkcinema;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;
import org.junit.Test;
import java.util.List;

import static app.turkcinema.IntroMarker.Mode.*;
import static org.junit.Assert.*;

public class IntroMarkerTest {
    private final Show first = new Show("a", "https://a/1-a.html", "Show", "", "", "", "");
    private final Show other = new Show("b", "https://b/1-a.html", "Show", "", "", "", "");
    private final Episode episode = new Episode(1, 3, "", "https://a/watch", List.of());

    @Test public void sourceShowAndSeasonAreIndependentWhileEpisodesShareOneMarker() {
        String key = IntroMarker.key(first, episode);
        assertNotNull(key);
        assertNotEquals(key, IntroMarker.key(other, episode));
        assertNotEquals(key, IntroMarker.key(new Show("a", "https://a/2.html", "Show", "", "", "", ""), episode));
        assertNotEquals(key, IntroMarker.key(first, new Episode(2, 3, "", episode.url, List.of())));
        assertEquals(key, IntroMarker.key(first, new Episode(1, 4, "", episode.url, List.of())));
        assertNull(IntroMarker.key(first, Episode.standalone(episode.url, List.of())));
        assertNull(IntroMarker.key(first, new Episode(0, 3, "", episode.url, List.of())));
    }

    @Test public void verifiedPageMayUseTheMarkerAfterTheNativePlayerHasStarted() {
        Episode page = new Episode(1, 12, Episode.PROVISIONAL, "https://a/list/3/", List.of());
        assertEquals(IntroMarker.key(first, episode), IntroMarker.key(first, page));
        assertNull(IntroMarker.key(first, new Episode(1, 12, Episode.PROVISIONAL, "", List.of())));
    }

    @Test public void rejectUnknownDurationAccidentalEarlyClickAndEndOfEpisode() {
        assertFalse(IntroMarker.valid(20_000, 0));
        assertFalse(IntroMarker.valid(4_999, 7_200_000));
        assertTrue(IntroMarker.valid(5_000, 7_200_000));
        assertTrue(IntroMarker.valid(155_000, 7_200_000));
        assertFalse(IntroMarker.valid(155_000, 220_000));
        assertFalse(IntroMarker.valid(1_200_001, 7_200_000));
        assertFalse(IntroMarker.valid(60_000, 60_000));
    }

    @Test public void rememberOnlyTheProviderNotAnExpiringUrlOrToken() {
        Stream normal = new Stream("https://cdn/v.m3u8?token=x", "https://frame/player?secret=y", false, "720p");
        String edition = IntroMarker.edition(normal);
        assertEquals("frame", edition);
        assertTrue(IntroMarker.edition(new Stream(normal.url, normal.referer, false, "Dub #2")).isEmpty());
        IntroMarker marker = new IntroMarker(155_000, 3, edition);
        assertEquals(ASK, marker.mode);
        String raw = marker.with(AUTO).encoded();
        assertFalse(raw.contains("token"));
        assertFalse(raw.contains("secret"));
        IntroMarker copy = IntroMarker.read(raw);
        assertNotNull(copy);
        assertEquals(155_000, copy.end);
        assertEquals(3, copy.episode);
        assertEquals(edition, copy.edition);
        assertEquals(AUTO, copy.mode);
        assertEquals(OFF, IntroMarker.read(copy.with(OFF).encoded()).mode);
    }

    @Test public void missingOrMalformedSettingsCannotStartASeek() {
        assertNull(IntroMarker.read(null));
        assertNull(IntroMarker.read("garbage"));
        assertNull(IntroMarker.read("{}"));
        assertNull(IntroMarker.read(new IntroMarker(5, 3, "a").encoded()));
        assertNull(IntroMarker.read(new IntroMarker(5000, -1, "a").encoded()));
    }
}
