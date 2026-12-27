package app.turkcinema;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProxySettingsTest {
    @Test public void disabledHasNoProxyRuleOrAddress() {
        ProxySettings off = ProxySettings.disabled();
        assertFalse(off.enabled());
        assertEquals(ProxySettings.Type.OFF, off.type);
        assertEquals("", off.url());
        assertEquals("", off.webRule());
    }

    @Test public void bareHostMeansHttpAndHttpsRetainsItsOwnScheme() {
        ProxySettings http = ProxySettings.parse(" proxy:3128 ");
        assertEquals(ProxySettings.Type.HTTP, http.type);
        assertEquals("http://proxy:3128", http.url());
        assertEquals("http://192.168.1.20:8000", ProxySettings.parse("http://192.168.1.20:8000").webRule());
        ProxySettings tls = ProxySettings.parse(" HTTPS://Proxy.Example.COM:8443/ ");
        assertTrue(tls.enabled());
        assertEquals(ProxySettings.Type.HTTPS, tls.type);
        assertEquals("proxy.example.com", tls.host);
        assertEquals(8443, tls.port);
        assertEquals("https://proxy.example.com:8443", tls.url());
        assertEquals(tls.url(), tls.webRule());
    }

    @Test public void socksAliasesAndBracketedIpv6RoundTrip() {
        for (String scheme : new String[]{"SOCKS", "socks5"}) {
            ProxySettings socks = ProxySettings.parse(scheme + "://[2001:db8::2]:1080");
            assertEquals(ProxySettings.Type.SOCKS, socks.type);
            assertEquals("2001:db8::2", socks.host);
            assertEquals("socks5://[2001:db8::2]:1080", socks.url());
            assertEquals("socks://[2001:db8::2]:1080", socks.webRule());
            assertEquals(socks.url(), ProxySettings.parse(socks.url()).url());
        }
        assertEquals(1, ProxySettings.parse("proxy.local:1").port);
        assertEquals(65535, ProxySettings.parse("localhost:65535").port);
    }

    @Test public void neverInterpretCredentialsPathsOrMalformedAddressesAsAProxy() {
        for (String bad : new String[]{null, "", " ", "https://", "ftp://example.com:80", "http:/a:1",
                "socks4://host:9", "socks5h://host:9", "direct://host:3", "http://@host:80",
                "user:pass@host:3128", "https://user@host:8443", "host:80?secret", "host:81#foo",
                "host:443/login", "host:80//", "host:80/../", "host:443\\", "ho\nst:80", "a b:80",
                "example.com", "example.com:", "host:80:81", "host:0", "host:-1", "host:65536",
                "host:123456789012345", "host:0x50", "host:+1", "host:8O", ".com:80", "-x:80",
                "x-:80", "x..com:80", "[foo]:80", "2001:db8::1:8080", "[::gg]:80", "127.1:80",
                "010.0.0.1:80", "10.999.0.1:80", "127.0.0.0.1:80", "1234:80", "0x7f000001:80"})
            assertNull(bad, ProxySettings.parse(bad));
    }
}
