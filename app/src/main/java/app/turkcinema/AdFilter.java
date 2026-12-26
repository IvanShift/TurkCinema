package app.turkcinema;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

/** Identify the expected response format for an observed video ad request. */
final class AdFilter {
    enum Type { VAST, VMAP, META }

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

    private AdFilter() {}

    static boolean block(String url) {
        return match(url) != null;
    }

    static Type match(String url) {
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
        return isVast(host, path, query) ? Type.VAST : null;
    }

    private static boolean isVast(String host, String path, String query) {
        // Hosts also serve SDK scripts and player assets. Never match URLs inside query values.
        if (host.equals("pubads.g.doubleclick.net") || host.equals("securepubads.g.doubleclick.net"))
            return path.equals("/gampad/ads") && VAST_OUTPUT.matcher(query).find();
        if (host.equals("v.adfox.ru")) return path.matches("/[0-9]+/getCode");
        // Only the video placements observed in ArmDB, IntrDB and Kodik.
        if (host.equals("yandex.ru")) return path.equals("/ads/adfox/309667/getCode")
                || path.equals("/ads/adfox/12359998/getCode");
        if ((host.equals("a.snsv.ru") || host.equals("ssp.adseedtech.com"))
                && path.matches("/vast/[a-zA-Z0-9_-]{18,}")) return true;
        if (host.equals("pet.umwiba.com")) return path.equals("/vast/second/manifest.xml");
        if (host.equals("vast.ufouxbwn.com")) return path.equals("/vast.php");
        if (host.equals("ssp.surfy.space")) return path.equals("/ssp/vast");
        if (host.equals("ad.mail.ru")) return path.equals("/vast/2089273") || path.equals("/vast/2027902");
        if (host.equals("ad.moe.video")) return path.equals("/vast");
        if (host.equals("an.yandex.ru")) return path.equals("/meta") && VAST_OUTPUT.matcher(query).find();

        // Exact endpoints only. A directory called "vast" may also contain real media.
        if (!VAST_PATH.matcher(path).matches()) return false;
        for (String network : NETWORKS)
            if (host.equals(network) || host.endsWith("." + network)) return true;
        return false;
    }
}
