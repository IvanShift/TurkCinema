package app.turkcinema;

import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Identify the expected response format for an observed ad request. */
final class AdFilter {
    enum Type { VAST, VMAP, META, SCRIPT }

    private static final Pattern SIGNED = Pattern.compile(
            "(?i)(?:^|&)(?:sig|sign|signature|(?:x-amz|x-goog)-signature|expires|policy|key-pair-id|"
                    + "(?:access_|auth_)?token|auth|hdnea|hmac|hash)=");
    private static final Pattern VAST_OUTPUT = Pattern.compile(
            "(?i)(?:^|&)(?:output|format)=(?:xml_)?vast[234]?(?:&|$)");
    private static final Pattern VAST_PATH = Pattern.compile(
            "/(?:vast(?:\\.xml|\\.php|/)?|rtb/kodik_instream|vast-ad/[a-zA-Z0-9_-]+/manifest\\.xml)");
    private static final String[] NETWORKS = {
            "buzzoola.com", "adtec.ru", "targetads.io", "serving-sys.ru", "iabvast.ru",
            "adseedtech.com", "getads.ru", "adriver.ru", "kodik-add.com"
    };

    // Banners and counters seen on the pages that host a player.
    private static final String[] PAGE_HOSTS = {
            "an.yandex.ru", "mc.yandex.ru", "mc.yandex.com", "static.cloudflareinsights.com",
            "www.googletagmanager.com", "www.google-analytics.com", "cdn.adfinity.pro", "ru.viadata.store",
            "graphicslab.io", "vak345.com"
    };

    private AdFilter() {}

    /**
     * The page around a player is never shown, so its banners only delay the start. Requests of the player itself
     * carry its own address and keep the exact rules, because some players wait for their ad scripts.
     */
    static Type hosting(String url, String referer, String page, SiteLists lists) {
        String host = host(url), owner = host(page);
        if (host == null || owner == null || !owner.equals(host(referer))) return null;
        if (host.equals("yandex.ru")) return url.startsWith("/ads/", url.indexOf("yandex.ru") + 9) ? Type.SCRIPT : null;
        for (String known : PAGE_HOSTS) if (host.equals(known)) return Type.SCRIPT;
        // A published mistake must not cut the page off from its own files.
        return lists.banners.contains(host) && !host.equals(owner) ? Type.SCRIPT : null;
    }

    /** Older WebViews leave out Origin. The page that made the request is then known from its Referer. */
    static String origin(Map<String, String> headers) {
        String origin = headers.get("Origin");
        if (origin != null) return origin;
        String page = host(headers.get("Referer"));
        return page == null ? null : "https://" + page;
    }

    private static String host(String url) {
        try {
            URI uri = url == null ? null : URI.create(url);
            return uri == null || !"https".equals(uri.getScheme()) ? null : uri.getHost();
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    static Type match(String url, SiteLists lists) {
        if (url == null) return null;
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) return null;
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getRawPath();
        String query = uri.getRawQuery();
        if (query == null) query = "";
        if (SIGNED.matcher(query).find()) return null;
        // TurokTV requests an ad schedule and metadata for this placement.
        if (host.equals("yandex.ru")) {
            if (path.equals("/ads/vmap/1711598")) return Type.VMAP;
            if (path.equals("/ads/meta/1711598")) return Type.META;
        }
        return lists.endpoints.contains(host + path) || isVast(host, path, query, lists) ? Type.VAST : null;
    }

    private static boolean isVast(String host, String path, String query, SiteLists lists) {
        // Hosts also serve SDK scripts and player assets. Never match URLs inside query values.
        if (host.equals("pubads.g.doubleclick.net") || host.equals("securepubads.g.doubleclick.net"))
            return path.equals("/gampad/ads") && VAST_OUTPUT.matcher(query).find();
        if (host.equals("v.adfox.ru")) return path.matches("/[0-9]+/getCode");
        // Only the video placements observed in ArmDB, IntrDB and Kodik.
        if (host.equals("yandex.ru")) return path.equals("/ads/adfox/309667/getCode")
                || path.equals("/ads/adfox/12359998/getCode");
        if ((host.equals("a.snsv.ru") || host.equals("snsv.ru") || host.equals("ssp.adseedtech.com"))
                && path.matches("/vast/[a-zA-Z0-9_-]{18,}")) return true;
        if (host.equals("pet.umwiba.com")) return path.equals("/vast/second/manifest.xml");
        if (host.equals("vast.ufouxbwn.com")) return path.equals("/vast.php");
        if (host.equals("ssp.surfy.space")) return path.equals("/ssp/vast");
        if (host.equals("ad.mail.ru")) return path.equals("/vast/2089273") || path.equals("/vast/2027902");
        if (host.equals("ad.moe.video")) return path.equals("/vast");
        if (host.equals("code.moviead55.ru")) return path.equals("/ovpaid.php");
        if (host.equals("xcec.ru")) return path.matches("/vpaids/vpaid[0-9]+[A-Z]?\\.php");
        if (host.equals("wrapper.bracdn.online")) return path.equals("/wrapper2.php");
        if (host.equals("exchange.buzzoola.com") && path.matches("/ad/[0-9]+")) return true;
        if (host.equals("an.yandex.ru")) return path.equals("/meta") && VAST_OUTPUT.matcher(query).find();

        // Exact endpoints only. A directory called "vast" may also contain real media.
        if (!VAST_PATH.matcher(path).matches()) return false;
        for (String network : NETWORKS) if (within(host, network)) return true;
        for (String network : lists.networks) if (within(host, network)) return true;
        return false;
    }

    private static boolean within(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }
}
