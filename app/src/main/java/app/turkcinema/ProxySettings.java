package app.turkcinema;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;

/** Immutable app setting. A malformed address is distinct from an explicit opt-out. */
final class ProxySettings {
    enum Type { OFF, HTTP, HTTPS, SOCKS }

    private static final Pattern ADDRESS = Pattern.compile(
            "(?:(https?|socks5?)://)?(\\[[0-9a-f:.]+]|[a-z0-9.-]{1,253}):([0-9]{1,5})/?");
    private static final Pattern LABEL = Pattern.compile("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?");
    private static final Pattern NUMERIC = Pattern.compile("(?:[0-9]+|0x[0-9a-f]+)");

    final Type type;
    final String host;
    final int port;

    private ProxySettings(Type type, String host, int port) {
        this.type = type;
        this.host = host;
        this.port = port;
    }

    static ProxySettings disabled() { return new ProxySettings(Type.OFF, "", 0); }
    static ProxySettings parse(String input) {
        if (input == null || input.length() > 300) return null;
        Matcher fields = ADDRESS.matcher(input.trim().toLowerCase(Locale.ROOT));
        if (!fields.matches()) return null;
        String scheme = fields.group(1);
        Type type = scheme == null || scheme.equals("http") ? Type.HTTP
                : scheme.equals("https") ? Type.HTTPS : Type.SOCKS;
        int port = Integer.parseInt(fields.group(3));
        if (port < 1 || port > 65535) return null;
        String host = fields.group(2);
        if (host.startsWith("[")) {
            // Use the same IPv6 parser as the client without resolving a name on the UI thread.
            HttpUrl url = HttpUrl.parse("https://" + host);
            if (url == null) return null;
            host = url.host();
        } else if (!validHost(host)) return null;
        return new ProxySettings(type, host, port);
    }

    private static boolean validHost(String host) {
        String[] parts = host.split("\\.", -1);
        for (String part : parts) if (!LABEL.matcher(part).matches()) return false;
        if (!NUMERIC.matcher(parts[parts.length - 1]).matches()) return true;
        // Reject abbreviated, octal and hexadecimal IP addresses with ambiguous interpretations.
        if (parts.length != 4) return false;
        for (String part : parts)
            if (!part.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(part) > 255) return false;
        return true;
    }

    boolean enabled() { return type != Type.OFF; }
    boolean numeric() { return host.indexOf(':') >= 0 || host.matches("[0-9.]+"); }

    String protocol() { return type == Type.SOCKS ? "SOCKS5" : type.name(); }
    String url() { return format(protocol().toLowerCase(Locale.ROOT)); }
    String webRule() { return type == Type.SOCKS ? format("socks") : url(); }

    private String format(String scheme) {
        if (!enabled()) return "";
        String address = host.indexOf(':') >= 0 ? "[" + host + "]" : host;
        return scheme + "://" + address + ":" + port;
    }
}
