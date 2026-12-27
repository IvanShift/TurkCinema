package app.turkcinema;

import app.turkcinema.Models.Stream;
import org.junit.Test;
import java.util.Arrays;
import java.util.TreeSet;
import static app.turkcinema.PlaybackPolicy.*;
import static org.junit.Assert.*;

public class PlaybackPolicyTest {
    private final Stream frame = new Stream("https://site.test/embed", "", true, "");
    private final Stream master = fixed("");
    private final Stream hd = fixed("720p"), high = fixed("1080p"), low = fixed("480p"), small = fixed("360p");

    private Stream fixed(String label) {
        return new Stream("https://media.test/video" + label + ".m3u8", frame.url, false, label);
    }

    private PlayerPlan queue(PlaybackPolicy policy) {
        return new PlayerPlan(Arrays.asList(frame, small, hd, low, high, master), false, policy);
    }

    @Test public void directCandidatesUseThePolicyAndManualChoiceTakesPrecedence() {
        assertSame(hd, queue(STANDARD).stream());
        assertSame(master, queue(AUTO).stream());
        assertSame(high, queue(MAXIMUM).stream());
        assertSame(high, queue(UP_TO_1080).stream());
        assertSame(hd, queue(UP_TO_720).stream());
        assertSame(low, queue(UP_TO_480).stream());
        assertSame(small, queue(SAVER).stream());
        PlayerPlan plan = queue(UP_TO_480);
        plan.select(plan.qualities().get("1080p"));
        assertSame(high, plan.stream());
        assertTrue(plan.advanceTo(true));
        assertSame(frame, plan.stream());
    }

    @Test public void chooseTheHighestAvailableUnderThePreferenceOrTheLowestWhenNoneFit() {
        Stream mid = fixed("540p");
        assertSame(mid, new PlayerPlan(Arrays.asList(high, small, mid), false, UP_TO_720).stream());
        assertSame(hd, new PlayerPlan(Arrays.asList(high, hd), false, UP_TO_480).stream());
        assertSame(frame, new PlayerPlan(Arrays.asList(hd, frame), true, MAXIMUM).stream());
    }

    @Test public void adaptiveAndFixedRenditionsRespectExplicitOverrides() {
        TreeSet<Integer> available = new TreeSet<>(Arrays.asList(360, 540, 1080));
        int[] expected = {0, 0, 1080, 1080, 540, 360, 360};
        for (PlaybackPolicy policy : values()) {
            PlayerQuality adaptive = new PlayerQuality("", policy);
            adaptive.tracks(available);
            assertEquals(expected[policy.ordinal()], adaptive.height());
            adaptive.select(0);
            adaptive.tracks(available);
            assertEquals(0, adaptive.height());
            PlayerQuality pinned = new PlayerQuality("540p", policy);
            pinned.tracks(available);
            assertEquals(540, pinned.height());
        }
    }

    @Test public void unrecognizedPreferencesReturnToSafeDefaults() {
        assertEquals(STANDARD, read("old"));
        assertEquals(STANDARD, read(false));
        for (PlaybackPolicy policy : values()) assertEquals(policy, read(policy.name()));
        for (int s : new int[]{5, 10, 15, 30, 60}) assertEquals(s, seconds(s));
        assertEquals(30, seconds(-1));
        assertEquals(30, seconds("5"));
    }
}
