package app.turkcinema;

import app.turkcinema.Models.Show;
import java.net.URI;
import java.util.regex.Pattern;

/** Shared allow-list for portable backups and the local index of catalogue pages. */
final class StoredShow {
    static final int MAX_URL = 2048, MAX_TITLE = 512, MAX_YEAR = 48;
    private static final Pattern MEDIA = Pattern.compile("\\.(m3u8|mpd|mp4|ts|mkv)$", Pattern.CASE_INSENSITIVE);

    private StoredShow() {}

    static String poster(Show item) {
        String url = clean(item.poster);
        return !url.isEmpty() && url.length() <= MAX_URL && allowed(url, item.source, true) ? url : "";
    }

    static String clean(String url) {
        if (url == null) return "";
        int end = url.length(), query = url.indexOf('?'), fragment = url.indexOf('#');
        if (query >= 0) end = query;
        if (fragment >= 0) end = Math.min(end, fragment);
        return url.substring(0, end);
    }

    static boolean allowed(String url, String source, boolean image) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getRawUserInfo() == null
                    && uri.getPort() == -1 && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && (source.equals(host) || ("www." + source).equals(host) || image && host.endsWith("." + source))
                    && !MEDIA.matcher(uri.getPath()).find();
        } catch (IllegalArgumentException invalid) { return false; }
    }
}
