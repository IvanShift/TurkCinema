package app.turkcinema;

import org.junit.Test;
import static org.junit.Assert.*;

public class PosterDecodeTest {
    @Test public void bitmapCacheScalesWithHeapAndRespectsTheModeCap() {
        assertEquals(4 << 20, PosterDecode.cacheBytes(64L << 20, true));
        assertEquals(8 << 20, PosterDecode.cacheBytes(64L << 20, false));
        assertEquals(12 << 20, PosterDecode.cacheBytes(512L << 20, true));
        assertEquals(32 << 20, PosterDecode.cacheBytes(512L << 20, false));
    }

    @Test public void cardsFitTheirMeasuredBoundsAndBackdropHasRoomToCrop() {
        assertEquals(64, PosterDecode.edge(45, 63, false));
        assertEquals(256, PosterDecode.edge(162, 241, false));
        assertEquals(960, PosterDecode.edge(625, 170, true));
        assertEquals(960, PosterDecode.edge(3840, 2160, false));
        assertEquals(0, PosterDecode.edge(0, 0, false));
    }

    @Test public void samplesOnlyByPowersOfTwoWithoutUndershooting() {
        assertEquals(1, PosterDecode.sample(128, 256));
        assertEquals(1, PosterDecode.sample(510, 256));
        assertEquals(2, PosterDecode.sample(512, 256));
        assertEquals(8, PosterDecode.sample(2500, 256));
        assertEquals(4, PosterDecode.sample(3840, 960));
    }

    @Test public void preservesAspectWithoutUpscalingSmallOrVeryThinImages() {
        assertEquals(160, PosterDecode.scaled(320, 512, 256));
        assertEquals(129, PosterDecode.scaled(129, 165, 256));
        assertEquals(1, PosterDecode.scaled(1, 2048, 64));
        assertEquals(256, PosterDecode.scaled(256, 256, 256));
    }
}
