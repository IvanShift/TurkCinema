package app.turkcinema.sources;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Restricted HTML transport. Validate the destination before every request, including redirects. */
final class Pages {
    static final class AccessDenied extends IOException {
        AccessDenied() { super("HTTP 403"); }
    }
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    // OkHttp's own queue limits requests per host and rethrows unexpected failures on its threads.
    private static final ExecutorService TRANSPORT = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "pages");
        thread.setDaemon(true);
        return thread;
    });
    private final OkHttpClient client;

    /** Everything needed after the connection has been returned to the pool. */
    private static final class Page {
        final Response response;
        final ResponseBody body;

        Page(Response response) throws IOException {
            this.response = response;
            body = response.isSuccessful() ? response.peekBody(MAX_BYTES + 1) : null;
        }
    }

    Pages(OkHttpClient client) {
        this.client = client.newBuilder().followRedirects(false)
                .callTimeout(15, TimeUnit.SECONDS).build();
    }

    static HttpUrl https(String link) {
        HttpUrl url = HttpUrl.parse(link);
        return url != null && url.isHttps() && url.port() == 443 && url.username().isEmpty()
                && url.password().isEmpty() ? url : null;
    }

    static String host(String link) throws IOException {
        HttpUrl url = https(link);
        if (url == null) throw new IOException("Expected HTTPS");
        return url.host().replaceFirst("^www\\.", "");
    }

    static boolean onSite(String domain, String link) {
        HttpUrl url = https(link);
        return url != null && (domain.equals(url.host()) || ("www." + domain).equals(url.host()));
    }

    static Document parse(String domain, String link, String html) throws IOException {
        if (!onSite(domain, link)) throw new IOException("Outside source");
        if (html.length() > MAX_BYTES) throw new IOException("HTML too large");
        Document doc = Jsoup.parse(html, link);
        if (doc.selectFirst("#cf-error-details, #challenge-form, #cf-challenge-running") != null
                || doc.title().equalsIgnoreCase("Just a moment...")) throw new AccessDenied();
        return doc;
    }

    Document get(String domain, String link) throws IOException {
        return get(domain, link, false);
    }

    /** Optional HTML lookup before playback. Do not wait through redirects or reuse old player URLs. */
    Document player(String domain, String link) throws IOException {
        return get(domain, link, true);
    }

    private Document get(String domain, String link, boolean player) throws IOException {
        for (int i = 0; i <= (player ? 0 : 4); i++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Cancelled");
            if (!onSite(domain, link)) throw new IOException("Outside source");
            Request.Builder builder = new Request.Builder().url(link).header("Accept", "text/html");
            // Catalogue and episode lists can change while their URLs remain identical.
            builder.header("Cache-Control", player ? "no-cache, no-store" : "no-cache");
            Request request = builder.build();
            Call call = client.newCall(request);
            if (player) call.timeout().timeout(4, TimeUnit.SECONDS);
            Page page = load(call);
            Response response = page.response;
            if (response.cacheControl().noStore()) SnapshotPolicy.noStore();
            if (response.isRedirect()) {
                String location = response.header("Location");
                HttpUrl next = location == null ? null : request.url().resolve(location);
                if (next == null) throw new IOException("Invalid redirect");
                link = next.toString();
                continue;
            }
            if (response.code() == 403) throw new AccessDenied();
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            if (page.body.contentLength() > MAX_BYTES) throw new IOException("HTML too large");
            return parse(domain, link, page.body.string());
        }
        throw new IOException("Too many redirects");
    }

    /** A blocked socket ignores interruption. Wait separately so a cancelled screen frees its worker. */
    private static Page load(Call call) throws IOException {
        Future<Page> transfer = TRANSPORT.submit(() -> {
            try (Response response = call.execute()) { return new Page(response); }
        });
        try {
            return transfer.get();
        } catch (InterruptedException cancelled) {
            call.cancel();
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Cancelled");
        } catch (ExecutionException failed) {
            Throwable cause = failed.getCause();
            if (cause instanceof IOException expected) throw expected;
            if (cause instanceof RuntimeException unexpected) throw unexpected;
            throw new IOException(cause);
        }
    }
}
