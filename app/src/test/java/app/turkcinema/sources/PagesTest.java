package app.turkcinema.sources;

import org.junit.Test;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;

import static org.junit.Assert.*;

public class PagesTest {
    @Test(timeout = 20_000) public void leavingAScreenFreesItsWorkerWhileTheSiteStaysSilent() throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try (ServerSocket silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Pages pages = new Pages(new OkHttpClient.Builder().proxy(new Proxy(Proxy.Type.HTTP,
                    new InetSocketAddress(silent.getInetAddress(), silent.getLocalPort()))).build());
            AtomicReference<Exception> failure = new AtomicReference<>();
            Future<?> job = worker.submit(() -> {
                try { pages.get("sample.test", "https://sample.test/1-show.html"); }
                catch (IOException expected) { failure.set(expected); }
            });
            try (Socket accepted = silent.accept()) {
                // Cancel only once the worker is blocked while waiting for the answer.
                java.io.InputStream request = accepted.getInputStream();
                for (int tail = 0; tail != 0x0D0A0D0A; ) tail = tail << 8 | request.read();
                Thread.sleep(300);
                job.cancel(true);
                // The next screen must not wait for the 15-second network deadline.
                assertEquals("free", worker.submit(() -> "free").get(3, TimeUnit.SECONDS));
                assertTrue(String.valueOf(failure.get()), failure.get() instanceof InterruptedIOException);
            }
        } finally {
            worker.shutdownNow();
        }
    }

    @Test public void unexpectedClientFailuresStillReachTheCaller() {
        Pages pages = new Pages(new OkHttpClient.Builder().addInterceptor(chain -> {
            throw new IllegalStateException("broken");
        }).build());
        assertThrows(IllegalStateException.class,
                () -> pages.get("sample.test", "https://sample.test/1-show.html"));
    }
}
