package app.turkcinema;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import app.turkcinema.Models.Stream;

final class PlayerRules {
    private PlayerRules() {}

    static String externalUrl(List<Stream> streams, int current) {
        String fallback = null;
        for (int i = 0; i < streams.size(); i++) {
            Stream stream = streams.get(i);
            if (!external(stream.url, stream.web)) continue;
            if (current == i) return stream.url;
            if (fallback == null) fallback = stream.url;
        }
        return fallback;
    }

    static int nextEpisode(int current, int count, boolean autoplay) {
        return autoplay && current >= 0 && current < count - 1 ? current + 1 : -1;
    }

    static long resume(long position, long duration) {
        return duration > 0 && position >= duration ? 0 : Math.max(0, position);
    }

    static boolean external(String url, boolean embedded) {
        return !embedded && https(url);
    }

    static String time(long ms) {
        long s = Math.max(0, ms) / 1000;
        return s < 3600
                ? String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60)
                : String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
    }

    static long seek(long position, long duration, int direction, int repeatCount) {
        long step = repeatCount >= 16 ? 60_000 : repeatCount >= 5 ? 30_000 : 10_000;
        long target = Math.max(0, position + step * direction);
        return duration > 0 ? Math.min(target, duration) : target;
    }

    static boolean https(String url) {
        if (url == null) return false;
        try {
            URI uri = URI.create(url);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getRawUserInfo() == null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    static boolean allowsNavigation(String player, String url) {
        if (!https(player) || !https(url)) return false;
        URI base = URI.create(player), target = URI.create(url);
        return base.getHost().equalsIgnoreCase(target.getHost()) && port(base) == port(target);
    }

    private static int port(URI uri) {
        return uri.getPort() == -1 ? 443 : uri.getPort();
    }
}
