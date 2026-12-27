package app.turkcinema;

import org.junit.Test;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import okhttp3.OkHttpClient;
import static org.junit.Assert.*;

/** Inspect routing and TLS policy without opening any connection. */
public class ProxyClientTest {
    private final OkHttpClient base = new OkHttpClient.Builder().followSslRedirects(false).build();

    @Test public void disabledPreservesTheSystemProxySelector() {
        OkHttpClient off = ProxyClient.apply(base, ProxySettings.disabled());
        assertNull(off.proxy());
        assertSame(base.proxySelector(), off.proxySelector());
        assertSame(base.socketFactory(), off.socketFactory());
        assertThrows(IllegalArgumentException.class, () -> ProxyClient.apply(base, null));
    }

    @Test public void explicitProxyIsUnresolvedAndIndependentOfTheSystemSelector() {
        for (String scheme : new String[]{"http", "https", "socks5"}) {
            ProxySettings settings = ProxySettings.parse(scheme + "://proxy.example.com:8080");
            OkHttpClient client = ProxyClient.apply(base, settings);
            assertEquals(scheme.equals("socks5") ? Proxy.Type.SOCKS : Proxy.Type.HTTP, client.proxy().type());
            InetSocketAddress address = (InetSocketAddress) client.proxy().address();
            assertTrue(address.isUnresolved());
            assertEquals("proxy.example.com", address.getHostString());
            assertEquals(8080, address.getPort());
            assertSame(base.hostnameVerifier(), client.hostnameVerifier());
            assertSame(base.x509TrustManager(), client.x509TrustManager());
            if (scheme.equals("https")) assertNotSame(base.sslSocketFactory(), client.sslSocketFactory());
            else assertSame(base.sslSocketFactory(), client.sslSocketFactory());
            assertNotSame(base.dispatcher(), client.dispatcher());
            assertFalse(client.followSslRedirects());
            if (!scheme.equals("https")) assertSame(base.socketFactory(), client.socketFactory());
        }
        assertNull(base.proxy());
    }

    @Test public void sameAddressDifferentTransportCannotReuseAPlainTunnel() throws IOException {
        OkHttpClient http = ProxyClient.apply(base, ProxySettings.parse("http://proxy.example.com:443"));
        OkHttpClient tls = ProxyClient.apply(base, ProxySettings.parse("https://proxy.example.com:443"));
        assertNotSame(http.connectionPool(), tls.connectionPool());
        try (Socket socket = tls.socketFactory().createSocket()) {
            assertTrue(socket instanceof SSLSocket);
            assertFalse(socket.isConnected());
            SSLParameters parameters = ((SSLSocket) socket).getSSLParameters();
            assertEquals("HTTPS", parameters.getEndpointIdentificationAlgorithm());
            assertEquals("proxy.example.com", ((SNIHostName) parameters.getServerNames().get(0)).getAsciiName());
        }
    }

    @Test public void ipLiteralRequiresCertificateValidationWithoutDnsSni() throws IOException {
        for (String host : new String[]{"10.0.1.3", "[2001:db8::2]"}) {
            OkHttpClient client = ProxyClient.apply(base, ProxySettings.parse("https://" + host + ":443"));
            try (Socket socket = client.socketFactory().createSocket()) {
                assertTrue(socket instanceof SSLSocket);
                SSLParameters parameters = ((SSLSocket) socket).getSSLParameters();
                assertEquals("HTTPS", parameters.getEndpointIdentificationAlgorithm());
                assertTrue(parameters.getServerNames() == null || parameters.getServerNames().isEmpty());
            }
        }
    }
}
