package app.turkcinema;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import app.turkcinema.Models.Stream;
import static org.junit.Assert.*;

public class PlayerPlanTest {
    private final Stream video = new Stream("https://media.example/one.m3u8", "", false, "1080p");
    private final Stream other = new Stream("https://media.example/two.mp4", "", false, "720p");
    private final Stream web = new Stream("https://player.example/embed", "", true, "");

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
        assertEquals(Arrays.asList("1080p", "720p"), new java.util.ArrayList<>(plan.qualities().keySet()));
        assertEquals(1, (int) plan.qualities().get("720p"));
        plan.select(1);
        assertEquals(2, plan.nextPlayer());
        assertEquals(2, plan.playerCount());
        assertEquals(1, plan.playerNumber());
        plan.select(2);
        assertTrue(plan.qualities().isEmpty());
        assertEquals(0, plan.nextPlayer());
        assertEquals(2, plan.playerNumber());
    }

    @Test public void timeoutSkipsOtherRenditionsAndNeverLoopsToTheFailedPlayer() {
        PlayerPlan plan = new PlayerPlan(Arrays.asList(video, other, web), false);
        assertTrue(plan.advanceAfterTimeout());
        assertTrue(plan.web());
        assertFalse(plan.advance());
    }

    @Test public void nativeFirstKeepsTheOriginalEmbedAsTheFinalFallback() {
        PlayerPlan plan = new PlayerPlan(Arrays.asList(web, video, other, video), false);
        assertEquals(3, plan.size());
        assertSame(video, plan.stream());
        assertFalse(plan.web());
        assertTrue(plan.advance());
        assertSame(other, plan.stream());
        assertTrue(plan.advance());
        assertSame(web, plan.stream());
        assertTrue(plan.web());
        assertEquals(video.url, plan.externalUrl());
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
