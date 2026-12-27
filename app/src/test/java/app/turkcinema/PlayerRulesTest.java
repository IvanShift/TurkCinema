package app.turkcinema;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import app.turkcinema.Models.Stream;

import static org.junit.Assert.*;

public class PlayerRulesTest {
    @Test public void anInstantEndOrTruncatedFallbackCannotCompleteAnUnstartedEpisode() {
        assertTrue(PlayerRules.failedStart(0, 0, true));
        assertTrue(PlayerRules.failedStart(1_800_000, 2_200_000, true));
        assertTrue(PlayerRules.failedStart(1_800_000, 1_600_000, false));
        assertTrue(PlayerRules.failedStart(1_800_000, 1_800_000, false));
        assertFalse(PlayerRules.failedStart(1_800_000, 0, false));
        assertFalse(PlayerRules.failedStart(1_800_000, 1_900_000, false));
        assertFalse(PlayerRules.failedStart(0, 0, false));
    }

    @Test public void otherPlayerUsesSelectedStreamOrDirectFallbackAndNeverTheIframe() {
        Stream first = new Stream("https://cdn.example/video1.m3u8", "", false, "");
        Stream second = new Stream("https://cdn.example/video2.mp4", "", false, "");
        Stream embed = new Stream("https://player.example/episode", "", true, "");
        List<Stream> streams = Arrays.asList(first, second, embed);
        assertEquals(second.url, PlayerRules.externalUrl(streams, 1));
        assertEquals(first.url, PlayerRules.externalUrl(streams, 2));
        assertNull(PlayerRules.externalUrl(Arrays.asList(embed), 0));
        assertNull(PlayerRules.externalUrl(Arrays.asList(), 0));
    }

    @Test public void autoplayRequiresAnEnabledSettingAndAnAvailableSuccessor() {
        assertTrue(PlayerRules.advance(true, 1));
        assertTrue(PlayerRules.advance(true, 0));
        assertFalse(PlayerRules.advance(false, 1));
        assertFalse(PlayerRules.advance(true, -1));
    }

    @Test public void expiredPositionRestartsButUnknownDurationKeepsProgress() {
        assertEquals(0, PlayerRules.resume(120_000, 120_000));
        assertEquals(0, PlayerRules.resume(130_000, 120_000));
        assertEquals(90_000, PlayerRules.resume(90_000, 0));
        assertEquals(90_000, PlayerRules.resume(90_000, 120_000));
        assertEquals(0, PlayerRules.resume(-1, 90_000));
    }

    @Test public void externalPlayerReceivesOnlyDirectHttpsUrls() {
        assertTrue(PlayerRules.external("https://cdn.example/video.m3u8", false));
        assertFalse(PlayerRules.external("https://player.example/embed", true));
        assertFalse(PlayerRules.external("http://cdn.example/video.mp4", false));
        assertFalse(PlayerRules.external("content://files/video.mp4", false));
    }

    @Test public void clockHandlesLongEpisodesAndUnknownDuration() {
        assertEquals("00:00", PlayerRules.time(-1));
        assertEquals("59:59", PlayerRules.time(3_599_999));
        assertEquals("2:00:01", PlayerRules.time(7_201_000));
    }

    @Test public void seekAcceleratesAndStopsAtTimelineEdges() {
        assertEquals(0, PlayerRules.seek(3_000, 90_000, -1, 0));
        assertEquals(10_000, PlayerRules.seek(0, 90_000, 1, 0));
        assertEquals(30_000, PlayerRules.seek(0, 90_000, 1, 6));
        assertEquals(60_000, PlayerRules.seek(0, 90_000, 1, 17));
        assertEquals(90_000, PlayerRules.seek(89_900, 90_000, 1, 17));
        assertEquals(15_000, PlayerRules.seek(5_000, 0, 1, 0));
    }

    @Test public void webNavigationStaysWithSecurePlayerOrigin() {
        String player = "https://player.example/s1";
        assertFalse(PlayerRules.allowsNavigation(player, null));
        assertTrue(PlayerRules.allowsNavigation(player, "https://PLAYER.example:443/s2"));
        assertFalse(PlayerRules.allowsNavigation(player, "http://player.example/s2"));
        assertFalse(PlayerRules.allowsNavigation(player, "https://player.example:8080/s2"));
        assertFalse(PlayerRules.allowsNavigation(player, "https://player.example.other.org/"));
        assertFalse(PlayerRules.allowsNavigation(player, "https://other.org@player.example/"));
        assertFalse(PlayerRules.allowsNavigation(player, "intent://open/"));
        assertFalse(PlayerRules.https("https:///relative"));
        assertFalse(PlayerRules.https("file:///assets/index.html"));
        assertFalse(PlayerRules.https("javascript:alert(1)"));
        assertFalse(PlayerRules.https("https://a b"));
    }
}
