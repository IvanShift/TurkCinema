package app.turkcinema.sources;

import app.turkcinema.Models.Stream;
import okhttp3.HttpUrl;
import org.junit.Test;

import static org.junit.Assert.*;

public class VkVideoTest {
    private static final String ORIGIN = "https://series.example/episode";
    private static final String PLAYER = "https://vkvideo.ru/video_ext.php?";

    @Test public void publicEmbedRetainsPlayerOptionsAndReferrer() {
        String link = PLAYER + "oid=-123&id=456&hash=abcd1234&hd=3&t=45s&autoplay=1";
        Stream stream = MediaLinks.frame(ORIGIN, link);
        assertNotNull(stream);
        assertTrue(stream.web);
        assertEquals(link, stream.url);
        assertEquals(ORIGIN, stream.referer);
        assertTrue(VkVideo.supports(HttpUrl.get("https://vk.com/video_ext.php?id=5&oid=4")));
        assertTrue(VkVideo.supports(HttpUrl.get("https://vk.ru/video_ext.php?oid=-8&id=12")));
    }

    @Test public void bothIdentifiersMustBeUnambiguousAndNonzero() {
        for (String query : new String[]{"oid=1", "id=1", "oid&id=2", "oid=0&id=1", "oid=-1&id=0",
                "oid=1&id=-2", "oid=abc&id=1", "oid=-1&id=2&id=3", "oid=1&oid=2&id=3"}) {
            assertNull(query, MediaLinks.frame(ORIGIN, PLAYER + query));
        }
    }

    @Test public void onlyExactSecureEmbedEndpointsAreAllowed() {
        assertFalse(VkVideo.supports(null));
        assertNull(MediaLinks.frame(ORIGIN, null));
        for (String endpoint : new String[]{"http://vk.com/video_ext.php", "https://vk.com:8443/video_ext.php",
                "https://user@vk.ru/video_ext.php", "https://vkvideo.ru.example/video_ext.php",
                "https://other.vk.com/video_ext.php", "https://vk.com/video123_456",
                "https://vk.ru/video_ext.php/other"}) {
            assertFalse(endpoint, VkVideo.supports(HttpUrl.get(endpoint + "?oid=123&id=456")));
        }
    }
}
