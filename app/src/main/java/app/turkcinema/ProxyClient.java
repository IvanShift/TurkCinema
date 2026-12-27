package app.turkcinema;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.SocketException;
import java.security.GeneralSecurityException;
import java.util.Collections;
import javax.net.SocketFactory;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import okhttp3.OkHttpClient;
import org.conscrypt.Conscrypt;

/** Always derive from the original app client, never from the previous proxy selection. */
final class ProxyClient {
    private ProxyClient() {}

    static OkHttpClient apply(OkHttpClient base, ProxySettings settings) {
        if (settings == null) throw new IllegalArgumentException("Invalid proxy settings");
        OkHttpClient.Builder client = base.newBuilder().dispatcher(new Dispatcher());
        if (!settings.enabled()) return client.build();
        Proxy.Type kind = settings.type == ProxySettings.Type.SOCKS ? Proxy.Type.SOCKS : Proxy.Type.HTTP;
        InetSocketAddress endpoint = InetSocketAddress.createUnresolved(settings.host, settings.port);
        // An explicit proxy excludes direct routes. OkHttp's pool key cannot distinguish HTTP
        // from TLS to the same proxy endpoint, so keep each setting's connections separate.
        client.proxy(new Proxy(kind, endpoint)).connectionPool(new ConnectionPool());
        if (settings.type == ProxySettings.Type.HTTPS) {
            X509TrustManager trust = base.x509TrustManager();
            try {
                // Android 9 can write destination TLS to the file descriptor directly.
                // Engine sockets keep it inside the already encrypted proxy connection.
                SSLContext context = SSLContext.getInstance("TLS", Conscrypt.newProvider());
                context.init(null, new TrustManager[]{trust}, null);
                SSLSocketFactory factory = context.getSocketFactory();
                Conscrypt.setUseEngineSocket(factory, true);
                client.sslSocketFactory(factory, trust).socketFactory(new ProxyTlsFactory(settings));
            } catch (GeneralSecurityException | LinkageError | RuntimeException unavailable) {
                // Keep settings reachable on devices without a compatible TLS provider.
                client.socketFactory(new ProxyTlsFactory(null));
            }
        }
        return client.build();
    }

    /** TLS to the proxy precedes CONNECT. OkHttp still verifies the destination separately. */
    private static final class ProxyTlsFactory extends SocketFactory {
        private final ProxySettings settings;

        ProxyTlsFactory(ProxySettings settings) { this.settings = settings; }

        @Override public Socket createSocket() throws IOException {
            if (settings == null) throw new SocketException("TLS to proxy unavailable");
            SSLSocket socket = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
            try {
                SSLParameters tls = socket.getSSLParameters();
                tls.setEndpointIdentificationAlgorithm("HTTPS");
                if (!settings.numeric())
                    tls.setServerNames(Collections.singletonList(new SNIHostName(settings.host)));
                socket.setSSLParameters(tls);
                if (!"HTTPS".equals(socket.getSSLParameters().getEndpointIdentificationAlgorithm()))
                    throw new SocketException("Proxy hostname verification unavailable");
                return socket;
            } catch (RuntimeException | IOException failure) {
                socket.close();
                throw new IOException("Cannot configure TLS to proxy", failure);
            }
        }

        // OkHttp requests an unconnected socket and owns the connect timeout and cancellation.
        private static SocketException unsupported() {
            return new SocketException("Expected an unconnected proxy socket");
        }
        @Override public Socket createSocket(String host, int port) throws IOException { throw unsupported(); }
        @Override public Socket createSocket(InetAddress host, int port) throws IOException { throw unsupported(); }
        @Override public Socket createSocket(String host, int port, InetAddress local, int localPort)
                throws IOException { throw unsupported(); }
        @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort)
                throws IOException { throw unsupported(); }
    }
}
