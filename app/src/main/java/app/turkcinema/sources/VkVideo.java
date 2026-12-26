package app.turkcinema.sources;

import java.util.List;

import okhttp3.HttpUrl;

/** Keep the public embed intact. The provider's own player handles playback. */
final class VkVideo {
    private VkVideo() {}

    static boolean supports(HttpUrl url) {
        if (url == null || !url.isHttps() || url.port() != 443
                || !url.username().isEmpty() || !url.password().isEmpty()) return false;
        String host = url.host();
        return (host.equals("vkvideo.ru") || host.equals("vk.com") || host.equals("vk.ru"))
                && url.encodedPath().equals("/video_ext.php")
                && identifier(url, "oid", "-?[1-9][0-9]{0,17}")
                && identifier(url, "id", "[1-9][0-9]{0,17}");
    }

    private static boolean identifier(HttpUrl player, String name, String pattern) {
        List<String> values = player.queryParameterValues(name);
        return values.size() == 1 && values.get(0) != null && values.get(0).matches(pattern);
    }
}
