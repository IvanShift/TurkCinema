package app.turkcinema;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdFilterTest {
    @Test public void armDbAndIntrDbShareOneSpecificAdFoxVideoPlacement() {
        String slot = "https://yandex.ru/ads/adfox/309667/getCode";
        assertTrue(AdFilter.block(slot + "?pp=test&dl=https%3A%2F%2Farmdb.org%2F"));
        assertTrue(AdFilter.block(slot));
        assertFalse(AdFilter.block(slot + "?sig=example"));
        assertFalse(AdFilter.block(slot + "/movie.m3u8"));
        assertFalse(AdFilter.block(slot.replace("309667", "309668")));
        assertFalse(AdFilter.block(slot.replace("yandex.ru", "yandex.ru.example.com")));
    }

    @Test public void recognizesVideoAdRequestsOnKnownHosts() {
        assertTrue(AdFilter.block("https://pubads.g.doubleclick.net/gampad/ads?iu=/test&output=vast"));
        assertTrue(AdFilter.block("https://SECUREPUBADS.g.doubleclick.net:443/gampad/ads?output=xml_vast4"));
        assertTrue(AdFilter.block("https://an.yandex.ru/meta?format=vast&placement=123"));
        assertTrue(AdFilter.block("https://v.adfox.ru/123/getCode?pp=test"));
        assertTrue(AdFilter.block("https://video.buzzoola.com/vast.xml?placement=123"));
        assertTrue(AdFilter.block("https://ads.adtec.ru/vast-ad/example/manifest.xml"));
        assertTrue(AdFilter.block("https://ad.targetads.io/rtb/kodik_instream?placement=123"));
    }

    @Test public void keepsSharedSdksPlayerApiAndUnrelatedRequests() {
        for (String url : new String[] {
                "https://an.yandex.ru/system/video-ads-sdk/adsdk.js",
                "https://yandex.ru/ads/system/adsdk.js",
                "https://imasdk.googleapis.com/js/sdkloader/ima3.js",
                "https://video.buzzoola.com/vast.js",
                "https://an.yandex.ru/meta?placement=123",
                "https://v.adfox.ru/123/getCode.js",
                "https://pubads.g.doubleclick.net/gampad/ads?output=json",
                "https://pubads.g.doubleclick.net/gampad/ads?url=https://cdn.test/?output=vast",
                "https://pubads.g.doubleclick.net/gampad/ads?output=vast&X-Goog-Signature=example",
                "https://kodikplayer.com/ftor?mode=vast",
                "https://armdb.org/player/1?url=https://video.buzzoola.com/vast.xml",
                "https://intrdb.com/player/7", "https://militorys.net/tag/12?season=2&ser=3",
                "https://video.buzzoola.com/episode?url=/vast.xml",
                "https://video.buzzoola.com/episode#vast.xml"
        }) assertFalse(url, AdFilter.block(url));
    }

    @Test public void keepsSignedRequestsAndMediaEvenOnAdHosts() {
        for (String path : new String[] {
                "/vast/playlist.m3u8", "/vast/segment.ts", "/vast/stream.mpd", "/vast/audio.m4s",
                "/vast-ad/test/movie.mp4", "/vast/episode.webm", "/vast/subtitle.vtt", "/vast/key",
                "/vast.xml?Expires=100&Signature=example", "/vast.xml?X-Amz-Signature=example",
                "/vast.xml?placement=42&token=example", "/vast.xml?sig=example"
        }) assertFalse(path, AdFilter.block("https://video.buzzoola.com" + path));
    }

    @Test public void rejectsHostLookalikesAndMalformedUrls() {
        for (String url : new String[] {
                null, "", "not a URL", "https://buzzoola.com", "//buzzoola.com/vast.xml", "file:///vast.xml",
                "https://buzzoola.com.example.com/vast.xml", "https://notbuzzoola.com/vast.xml",
                "https://example.com@buzzoola.com/vast.xml", "https://buzzoola.com@other.test/vast.xml",
                "https://buzzoola.com:444/vast.xml", "https://example.com/vast.xml",
                "https://buzzoola.com/vast.xml%2fmovie.mp4", "https://buzzoola.com/vast.xml%ZZ"
        }) assertFalse(url, AdFilter.block(url));
    }
}
