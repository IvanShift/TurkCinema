package app.turkcinema;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import app.turkcinema.Models.Stream;
import static org.junit.Assert.*;

public class PlayerPlanTest {
    private final Stream video = new Stream("https://media.example/one.m3u8", "", false, "1080p");
    private final Stream other = new Stream("https://media.example/two.mp4", "", false, "720p");
    private final Stream low = new Stream("https://media.example/low.m3u8", "", false, "480p");
    private final Stream web = new Stream("https://player.example/embed", "", true, "");

    @Test public void updatedLinksRetainTheChosenEngineAndQualityEvenIfTheOrderChanges() {
        PlayerPlan original = new PlayerPlan(Arrays.asList(other, low, web), false);
        original.select(1);
        Stream renewed = new Stream("https://media.example/low.m3u8?new", "", false, "480p");
        PlayerPlan fresh = new PlayerPlan(Arrays.asList(renewed, web), false);
        fresh.restore(original);
        assertSame(renewed, fresh.stream());
        assertFalse(fresh.web());
        original.advanceTo(true);
        fresh.restore(original);
        assertTrue(fresh.web());
    }

    @Test public void aLateVideoCanBePromotedOnlyOnceAndNeverOverridesWebPreference() {
        assertFalse(new PlayerPlan(Arrays.asList(web), true).acceptsDiscovery());
        PlayerPlan plan = new PlayerPlan(Arrays.asList(web), false);
        assertTrue(plan.acceptsDiscovery());
        plan = plan.withDirect(video);
        assertFalse(plan.acceptsDiscovery());
        assertSame(video, plan.stream());
        assertTrue(plan.advance());
        assertSame(web, plan.stream());
        assertFalse(plan.acceptsDiscovery());
        assertFalse(plan.advance());
    }

    @Test public void fixedQualitiesBelongToOnePlayerAndPreserveTheOtherEngine() {
        PlayerPlan plan = new PlayerPlan(Arrays.asList(video, other, web), false);
        assertEquals(Arrays.asList("720p", "1080p"), new java.util.ArrayList<>(plan.qualities().keySet()));
        assertEquals(0, (int) plan.qualities().get("720p"));
        plan.select(1);
        assertEquals(2, plan.nextPlayer());
        assertEquals(2, plan.playerCount());
        assertEquals(1, plan.playerNumber());
        plan.select(2);
        assertTrue(plan.qualities().isEmpty());
        assertEquals(0, plan.nextPlayer());
        assertEquals(2, plan.playerNumber());
    }

    @Test public void nativeTimeoutAndErrorsUseOneRoundWithALowerQualityBeforeWeb() {
        PlayerPlan plan = new PlayerPlan(Arrays.asList(video, low, web, other), false);
        assertSame(other, plan.stream());
        assertEquals("480p", plan.lowerLabel());
        assertTrue(plan.advance());
        assertSame(low, plan.stream());
        assertNull(plan.lowerLabel());
        assertTrue(plan.advance());
        assertTrue(plan.web());
        assertFalse(plan.advance());
    }

    @Test public void manualWebActionConsumesRemainingNativeAttempts() {
        PlayerPlan plan = new PlayerPlan(Arrays.asList(low, web, other), false);
        assertTrue(plan.canOpenWeb());
        assertTrue(plan.advanceTo(true));
        assertTrue(plan.web());
        assertFalse(plan.canOpenWeb());
        assertFalse(plan.advance());
    }

    @Test public void blockedWebViewSkipsAllEmbedsButKeepsNativeRetries() {
        Stream second = new Stream("https://player.example/second", "", true, "");
        PlayerPlan plan = new PlayerPlan(Arrays.asList(web, second, low, other), true);
        assertTrue(plan.web());
        assertTrue(plan.advanceTo(false));
        assertSame(other, plan.stream());
        assertEquals("480p", plan.lowerLabel());
        assertTrue(plan.advance());
        assertSame(low, plan.stream());
        assertFalse(plan.advance());
        assertFalse(new PlayerPlan(Arrays.asList(web, second), false).advanceTo(false));
        assertFalse(new PlayerPlan(Collections.emptyList(), false).advanceTo(false));
    }

    @Test public void blockedDynamicDiscoveryKeepsOtherSourcesWhenThereIsNoPlayerYet() {
        PlayerPlan discovering = new PlayerPlan(Collections.emptyList(), false);
        assertEquals(PlayerPlan.Recovery.SOURCE, discovering.recover(true, true));
        assertEquals(PlayerPlan.Recovery.STOP, discovering.recover(true, false));
        PlayerPlan webFirst = new PlayerPlan(Arrays.asList(web, other), true);
        assertEquals(PlayerPlan.Recovery.STREAM, webFirst.recover(true, true));
        assertSame(other, webFirst.stream());
        assertEquals(PlayerPlan.Recovery.SOURCE, webFirst.recover(false, true));
    }

    @Test public void nonCanonicalHeightDoesNotCrashOrScheduleAnInvalidChoice() {
        Stream unusual = new Stream("https://media.example/f.m3u8", "", false, "0480p");
        PlayerPlan plan = new PlayerPlan(Arrays.asList(unusual, web, other), false);
        assertSame(other, plan.stream());
        assertNull(plan.lowerLabel());
    }

    @Test public void noImaginary480AndNoLoopBackToFailedWebPlayer() {
        Stream sd = new Stream("https://media.example/sd.mp4", "", false, "360p");
        PlayerPlan plan = new PlayerPlan(Arrays.asList(other, sd, web), true);
        assertTrue(plan.web());
        assertTrue(plan.advance());
        assertSame(other, plan.stream());
        assertEquals("360p", plan.lowerLabel());
        assertFalse(plan.canOpenWeb());
        assertTrue(plan.advance());
        assertSame(sd, plan.stream());
        assertFalse(plan.advance());
    }

    @Test public void onePlayerRetainsPriorityEvenWithInterleavedAlternatives() {
        Stream alternate = new Stream("https://media.example/two.m3u8", "https://player.example/b", false, "720p");
        PlayerPlan plan = new PlayerPlan(Arrays.asList(other, alternate, low, web), false);
        assertTrue(plan.advance());
        assertSame(low, plan.stream());
        assertTrue(plan.canOpenWeb());
        assertFalse(plan.webNext());
        assertTrue(plan.advance());
        assertSame(alternate, plan.stream());
        assertTrue(plan.webNext());
        assertTrue(plan.advance());
        assertTrue(plan.web());
        assertFalse(plan.advance());
    }

    @Test public void aMasterAndOtherHeightsCannotDelayExplicit720And480() {
        Stream master = new Stream("https://media.example/master.m3u8", "", false, "");
        PlayerPlan plan = new PlayerPlan(Arrays.asList(master, low, video, other, web), false);
        assertSame(other, plan.stream());
        assertTrue(plan.advance());
        assertSame(low, plan.stream());
        assertTrue(plan.advance());
        assertSame(web, plan.stream());
        assertFalse(plan.advance());
    }

    @Test public void nativeFirstKeepsTheOriginalEmbedAsTheFinalFallback() {
        PlayerPlan plan = new PlayerPlan(Arrays.asList(web, video, other, video), false);
        assertEquals(3, plan.size());
        assertSame(other, plan.stream());
        assertFalse(plan.web());
        assertTrue(plan.advance());
        assertSame(web, plan.stream());
        assertTrue(plan.web());
        assertEquals(other.url, plan.externalUrl());
        assertFalse(plan.advance());
    }

    @Test public void manualChoiceRestartsOneBoundedRoundOfFallbacks() {
        PlayerPlan plan = new PlayerPlan(Arrays.asList(video, web), true);
        assertTrue(plan.web());
        plan.select(1);
        assertFalse(plan.web());
        assertTrue(plan.advance());
        assertTrue(plan.web());
        assertFalse(plan.advance());
        plan.select(8);
        assertEquals(0, plan.index());
    }

    @Test public void webOnlyNeverPassesAnEmbedToAnInstalledApp() {
        Stream invalid = new Stream("http://media.example/movie.mp4", "", false, "");
        PlayerPlan plan = new PlayerPlan(Arrays.asList(invalid, web), false);
        assertEquals(1, plan.size());
        assertTrue(plan.web());
        assertNull(plan.externalUrl());
        assertFalse(plan.advance());
        assertEquals(0, new PlayerPlan(Collections.singletonList(invalid), false).size());
    }

    @Test public void directOnlyHasAnHtmlVideoFallbackEvenWithNoIframe() {
        for (boolean webFirst : new boolean[]{false, true}) {
            PlayerPlan plan = new PlayerPlan(Collections.singletonList(video), webFirst);
            assertEquals(webFirst, plan.web());
            assertTrue(plan.advance());
            assertEquals(!webFirst, plan.web());
            assertSame(video, plan.stream());
            assertFalse(plan.advance());
        }
    }
}
