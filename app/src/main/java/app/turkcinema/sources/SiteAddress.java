package app.turkcinema.sources;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/** Keep the original provider domain in storage. Only network requests use the configured host. */
final class SiteAddress {
    private static final Pattern ROOT = Pattern.compile(
            "(?:https://)?([a-z0-9.-]{1,253})(?::443)?/?");
    private static final Pattern DOMAIN = Pattern.compile(
            "(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+(?:[a-z]{2,63}|xn--[a-z0-9-]{1,58}[a-z0-9])");
    private static final Pattern PRIVATE = Pattern.compile(
            ".*\\.(?:localhost|local|localdomain|internal|lan|home|corp|onion|arpa|invalid|test|example)");

    final SourceRegistry.Site site;
    final String source;
    final String host;

    SiteAddress(SourceRegistry.Site site, String host) {
        this.site = site;
        this.source = site.key;
        this.host = host;
    }

    static String normalize(String input) {
        if (input == null) return null;
        Matcher root = ROOT.matcher(input.trim().toLowerCase(Locale.ROOT));
        if (!root.matches()) return null;
        String host = root.group(1).replaceFirst("^www\\.", "");
        if (host.startsWith("www.") || !DOMAIN.matcher(host).matches() || PRIVATE.matcher(host).matches()) return null;
        HttpUrl parsed = Pages.https("https://" + host);
        return parsed != null && parsed.host().equals(host) ? host : null;
    }

    String page(String stored) { return move(Pages.https(stored), source, host, false); }
    String poster(String stored) { return move(Pages.https(stored), source, host, true); }
    String storePage(HttpUrl page) { return move(page, host, source, false); }
    String storePoster(HttpUrl poster) { return move(poster, host, source, true); }

    // Older favorites without an article number use the original full URL as their key.
    String storeDetails(String location, String original) {
        HttpUrl previous = Pages.https(original);
        String target = previous != null && previous.host().equals("www." + source) ? previous.host() : source;
        return move(Pages.https(location), host, target, false);
    }

    // Change only the origin. Preserve image subdomains and encoded paths and queries.
    private static String move(HttpUrl url, String from, String to, boolean image) {
        if (url == null || !(url.host().equals(from) || url.host().equals("www." + from)
                || image && url.host().endsWith("." + from))) return "";
        if (from.equals(to)) return url.toString();
        String prefix = image ? url.host().substring(0, url.host().length() - from.length()) : "";
        return url.newBuilder().host(prefix + to).build().toString();
    }
}
