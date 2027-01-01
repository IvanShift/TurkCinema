package app.turkcinema;

import app.turkcinema.updates.ReleaseClient;
import org.junit.Test;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.EventListener;
import okhttp3.OkHttpClient;

import static org.junit.Assert.*;

/** Android throws NetworkOnMainThreadException when a TLS proxy socket is closed on the UI thread. */
public class CallsTest {
    private final CompletableFuture<Thread> cancelledOn = new CompletableFuture<>();
    private final CountDownLatch started = new CountDownLatch(1);
    private final OkHttpClient client = new OkHttpClient.Builder().eventListener(new EventListener() {
        @Override public void canceled(Call call) { cancelledOn.complete(Thread.currentThread()); }
    }).addInterceptor(chain -> {
        started.countDown();
        try { cancelledOn.get(5, TimeUnit.SECONDS); }
        catch (Exception timeout) { throw new AssertionError(timeout); }
        throw new IOException("Cancelled");
    }).build();

    private void cancelsElsewhere(Runnable request, Runnable cancel) throws Exception {
        Thread worker = new Thread(request);
        worker.start();
        assertTrue(started.await(5, TimeUnit.SECONDS));
        cancel.run();
        assertNotSame(Thread.currentThread(), cancelledOn.get(5, TimeUnit.SECONDS));
        worker.join(5000);
        assertFalse(worker.isAlive());
    }

    @Test public void sourceCheckNeverClosesItsConnectionOnTheCallingThread() throws Exception {
        SourceProbe probe = new SourceProbe(client, Map.of(), "turserial.ru");
        cancelsElsewhere(() -> probe.check(() -> {}), probe::cancel);
    }

    @Test public void updateNeverClosesItsConnectionOnTheCallingThread() throws Exception {
        ReleaseClient updates = new ReleaseClient(client);
        cancelsElsewhere(() -> assertThrows(IOException.class, () -> updates.latest("0.0")), updates::cancel);
    }
}
