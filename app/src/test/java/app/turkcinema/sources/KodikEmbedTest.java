package app.turkcinema.sources;

import app.turkcinema.Models.Stream;
import org.junit.Test;
import static org.junit.Assert.*;

public class KodikEmbedTest {
    private static final String PAGE = "https://turkishtv.cc/serialy/27-example.html";
    private static final String FRAME = "https://kodikplayer.com/serial/10/abc/720p?season=2&episode=3";
    private static final String MEDIA = "https://cloud2.solodcdn.com/videos/episode/sample:part/360.mp4:hls:manifest.m3u8";

    private KodikEmbed embed(String frame, String page) {
        return KodikEmbed.forStream(new Stream(frame, page, true, "Kodik"));
    }

    @Test public void onlyAnExactEpisodeOnTheOriginalSiteCanStartThePlayer() {
        assertNull(embed(FRAME, PAGE.replace(".cc", ".cc.example")));
        assertNull(embed(FRAME.replace("kodikplayer.com", "wrong.example"), PAGE));
        assertNull(embed(FRAME.replace("episode=3", "episode=0"), PAGE));
        assertNull(embed(FRAME.replace("season=2&", ""), PAGE));
        assertNull(embed(FRAME + "&episode=4", PAGE));
        assertNull(embed(FRAME, "http://turkishtv.cc/serialy/27-example.html"));
        assertNotNull(embed(FRAME, PAGE));
    }

    @Test public void onlyPromoteAnUnmodifiedEpisodeManifestRequestedByKodik() {
        KodikEmbed player = embed(FRAME, PAGE);
        Stream stream = player.media(MEDIA, "https://kodikplayer.com/");
        assertEquals(MEDIA, stream.url);
        assertEquals("360p", stream.label);
        assertFalse(stream.web);
        assertNull(player.media(MEDIA, "https://kodikplayer.com.example/"));
        assertNull(player.media(MEDIA, null));
        for (String url : new String[] { MEDIA + "?token=abc", MEDIA + "#fragment",
                MEDIA.replace("solodcdn.com", "solodcdn.com.example"), MEDIA.replace("https:", "http:"),
                MEDIA.replace("videos", "preroll"), MEDIA.replace("360.mp4:hls:manifest.m3u8", "segment.ts"),
                MEDIA.replace("360.mp4", "ad.mp4"), MEDIA.replace("cloud2", "user:pass@cloud2") })
            assertNull(url, player.media(url, FRAME));
    }
}
