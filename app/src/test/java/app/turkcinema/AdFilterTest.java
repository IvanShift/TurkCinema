package app.turkcinema;

import org.junit.Test;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AdFilterTest {
    @Test public void selectsResponseFormatForEachVideoAdEndpoint() {
        assertEquals(AdFilter.Type.VMAP, AdFilter.match("https://yandex.ru/ads/vmap/1711598?test=1"));
        assertEquals(AdFilter.Type.META, AdFilter.match("https://yandex.ru/ads/meta/1711598?test=1"));
        assertEquals(AdFilter.Type.VAST, AdFilter.match("https://yandex.ru/ads/adfox/309667/getCode"));
        assertEquals(AdFilter.Type.VAST, AdFilter.match("https://an.yandex.ru/meta?format=vast"));
        assertNull(AdFilter.match("https://yandex.ru/ads/system/adsdk.js"));
    }

    @Test public void turokTvPlacementExcludesOtherSlotsSignedUrlsAndMedia() {
        for (String path : new String[] {"/ads/vmap/1711598", "/ads/meta/1711598"}) {
            String url = "https://yandex.ru" + path;
            assertTrue(url, AdFilter.block(url));
            assertFalse(url, AdFilter.block(url.replace("1711598", "1711599")));
            assertFalse(url, AdFilter.block(url + "?placement=test&sig=signed"));
            assertFalse(url, AdFilter.block(url + "/episode.m3u8"));
            assertFalse(url, AdFilter.block("https://an.yandex.ru" + path));
            assertFalse(url, AdFilter.block("https://yandex.ru/ads/system/adsdk.js?path=" + path));
        }
    }

    @Test public void kodikVideoPlacementsMatchOnlyTheirObservedHostAndPath() {
        for (String url : new String[] {
                "https://yandex.ru/ads/adfox/12359998/getCode",
                "https://a.snsv.ru/vast/0123456789abcdefAbCdEf12",
                "https://a.snsv.ru/vast/0123456789ABCDEF-_",
                "https://ssp.surfy.space/ssp/vast",
                "https://pet.umwiba.com/vast/second/manifest.xml",
                "https://ssp.adseedtech.com/vast/0123456789abcdefAbCdEf12",
                "https://vast.ufouxbwn.com/vast.php",
                "https://ad.mail.ru/vast/2089273",
                "https://ad.mail.ru/vast/2027902",
                "https://ad.moe.video/vast",
                "https://code.moviead55.ru/ovpaid.php",
                "https://snsv.ru/vast/62cab46cf0d37ec31e58a108",
                "https://xcec.ru/vpaids/vpaid50B.php",
                "https://wrapper.bracdn.online/wrapper2.php",
                "https://exchange.buzzoola.com/ad/1267453"
        }) {
            assertTrue(url, AdFilter.block(url + "?placement=example"));
            assertFalse(url, AdFilter.block(url + "?placement=example&Signature=signed"));
            assertFalse(url, AdFilter.block(url + "/episode.m3u8"));
            assertFalse(url, AdFilter.block(url.replace("https://", "https://cdn.")));
        }
        for (String url : new String[] {
                "https://yandex.ru/ads/adfox/12359999/getCode",
                "https://a.snsv.ru/vast/key", "https://a.snsv.ru/vast/0123456789abcdefAbCdEf12.mp4",
                "https://a.snsv.ru/vast/0123456789ABCDEFG",
                "https://a.snsv.ru/vast/0123456789abcdef%2F0123456789",
                "https://ssp.surfy.space/vast", "https://ad.mail.ru/vast/2089274",
                "https://ad.moe.video/vast.js", "https://ad.moe.video/player?path=/vast",
                "https://player.moviead55.ru/mp_dist/vpaid2.js", "https://exchange.buzzoola.com/ad/sdk.js",
                "https://buzzoola.com/ad/1267453"
        }) assertFalse(url, AdFilter.block(url));
    }

    @Test public void theEmptyAnswerNamesTheAskingPlayer() {
        assertEquals("https://kodikplayer.com", AdFilter.origin(Map.of("Origin", "https://kodikplayer.com")));
        assertEquals("https://kodikplayer.com", AdFilter.origin(Map.of("Referer", "https://kodikplayer.com/serial/1")));
        // A sandboxed frame has an opaque origin and accepts only its literal name.
        assertEquals("null", AdFilter.origin(Map.of("Origin", "null", "Referer", "https://kodikplayer.com/")));
        assertNull(AdFilter.origin(Map.of()));
    }

    @Test public void bannersAreDroppedOnlyForTheHiddenHostingPage() {
        String page = "https://turoktv.com/8544-show.html", player = "https://armdb.org/player/1";
        for (String url : new String[] {
                "https://yandex.ru/ads/system/context.js", "https://yandex.ru/ads/meta/1711147?target-id=1",
                "https://an.yandex.ru/auto_placement/?page-id=1", "https://mc.yandex.ru/metrika/tag.js",
                "https://vak345.com/s.js?v=1", "https://cdn.adfinity.pro/code/turoktv.com/adfinity.js"
        }) {
            assertEquals(url, AdFilter.Type.SCRIPT, AdFilter.hosting(url, "https://turoktv.com/", page));
            assertNull(url, AdFilter.hosting(url, player, page));
            assertNull(url, AdFilter.hosting(url, null, page));
        }
        for (String url : new String[] {
                player, "https://yandex.ru/video/embed?path=/ads/", "https://mc.yandex.ru.example.com/tag.js",
                "https://turoktv.com/templates/player.js", "https://kodik-add.com/add-players.min.js",
                "https://cdn.jsdelivr.net/npm/hls.js", "http://mc.yandex.ru/metrika/tag.js", "not a URL", null
        }) assertNull(url, AdFilter.hosting(url, page, page));
    }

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
