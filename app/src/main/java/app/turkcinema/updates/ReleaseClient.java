package app.turkcinema.updates;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

import app.turkcinema.Calls;
import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** A cancellable update operation. Use a new instance after cancellation. Call on a worker thread. */
public final class ReleaseClient {
    private static final String API = "https://api.github.com/repos/" + Release.REPOSITORY;
    private static final String LATEST = API + "/releases/latest";
    private static final String LISTS = API + "/contents/lists/sites.json";
    // Numeric GitHub repository ID used by the signed release asset redirects.
    private static final String ASSET_PATH = "/github-production-release-asset/1512601647/";
    private static final int MAX_METADATA = 1024 * 1024, MAX_LISTS = 64 * 1024;
    private final OkHttpClient client;
    private final Set<Call> active = new HashSet<>();
    private volatile boolean cancelled;

    public ReleaseClient(OkHttpClient shared) {
        client = shared.newBuilder().cache(null).followRedirects(false).followSslRedirects(false)
                .connectTimeout(12, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
                .callTimeout(25, TimeUnit.SECONDS).build();
    }

    public Release latest(String installedVersion) throws IOException {
        String json = get(LATEST, response -> smallText(response, MAX_METADATA));
        checkCancelled();
        return Release.parse(json, installedVersion);
    }

    /** The main branch is read through the same host as the releases, so no other address has to be reachable. */
    public String lists() throws IOException {
        return get(LISTS, response -> smallText(response, MAX_LISTS));
    }

    /** GitHub may answer 403 or 429 to a shared proxy address. Any answer proves that the route works. */
    public boolean reachable() {
        Request request = new Request.Builder().url(LATEST).header("Cache-Control", "no-cache, no-store").build();
        try (Response ignored = client.newCall(request).execute()) {
            return true;
        } catch (IOException | RuntimeException unavailable) {
            return false;
        }
    }

    /** The destination remains untouched until the complete APK has passed both checks. */
    public void download(Release release, File output, IntConsumer percent) throws IOException {
        checkCancelled();
        percent.accept(0);
        String expected = release.digest != null ? release.digest
                : release.checksum(get(release.url + ".sha256", response -> smallText(response, Release.MAX_CHECKSUM)));
        File temp = File.createTempFile("turkcinema-", ".part", output.getAbsoluteFile().getParentFile());
        try {
            String actual = get(release.url, response -> save(response, release.size, temp, percent));
            if (!expected.equals(actual)) throw new IOException("APK checksum mismatch");
            synchronized (this) {
                checkCancelled();
                Files.move(temp.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            }
            percent.accept(100);
        } finally {
            Files.deleteIfExists(temp.toPath());
        }
    }

    private String save(Response response, long expectedSize, File file, IntConsumer percent) throws IOException {
        ResponseBody body = response.body();
        if (body == null || (body.contentLength() >= 0 && body.contentLength() != expectedSize))
            throw new IOException("Unexpected APK length");
        MessageDigest hash;
        try {
            hash = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 unavailable", e);
        }
        try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            long received = 0;
            int previous = 0;
            for (int n; (n = in.read(buffer)) != -1; ) {
                checkCancelled();
                received += n;
                if (received > expectedSize) throw new IOException("APK larger than expected");
                hash.update(buffer, 0, n);
                out.write(buffer, 0, n);
                int progress = (int) Math.min(99, received * 100 / expectedSize);
                if (progress > previous) {
                    percent.accept(progress);
                    previous = progress;
                }
            }
            if (received != expectedSize) throw new IOException("Incomplete APK");
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte b : hash.digest()) hex.append(Character.forDigit((b >>> 4) & 15, 16))
                .append(Character.forDigit(b & 15, 16));
        return hex.toString();
    }

    private static String smallText(Response response, int limit) throws IOException {
        try (ResponseBody body = response.peekBody(limit + 1L)) {
            if (body.contentLength() > limit) throw new IOException("Response too large");
            return body.string();
        }
    }

    private interface ReadBody {
        String read(Response response) throws IOException;
    }

    private String get(String url, ReadBody read) throws IOException {
        HttpUrl target = HttpUrl.get(url);
        boolean api = url.startsWith(API);
        String accept = url.equals(LISTS) ? "application/vnd.github.raw+json"
                : api ? "application/vnd.github+json" : "application/octet-stream";
        for (int redirects = 0; redirects <= 2; redirects++) {
            Request request = new Request.Builder().url(target)
                    .header("Cache-Control", "no-cache, no-store")
                    .header("Accept", accept)
                    .build();
            Call call = client.newCall(request);
            // A slow line may need far longer. The read timeout still ends a stalled transfer.
            if (url.endsWith(".apk")) call.timeout().timeout(1, TimeUnit.HOURS);
            synchronized (this) {
                checkCancelled();
                active.add(call);
            }
            try (Response response = call.execute()) {
                checkCancelled();
                if (!api && response.isRedirect()) {
                    target = assetRedirect(response.header("Location"));
                    continue;
                }
                if (response.code() != 200) throw new IOException("HTTP " + response.code());
                return read.read(response);
            } finally {
                synchronized (this) { active.remove(call); }
            }
        }
        throw new IOException("Too many asset redirects");
    }

    private static HttpUrl assetRedirect(String location) throws IOException {
        HttpUrl next = location == null ? null : HttpUrl.parse(location);
        if (next == null || !next.isHttps() || next.port() != 443 || !next.username().isEmpty()
                || !next.password().isEmpty() || !next.host().equals("release-assets.githubusercontent.com")
                || !next.encodedPath().startsWith(ASSET_PATH))
            throw new IOException("Unexpected release asset redirect");
        return next;
    }

    public synchronized void cancel() {
        cancelled = true;
        for (Call call : active) Calls.cancel(call);
    }

    private void checkCancelled() throws InterruptedIOException {
        if (cancelled || Thread.currentThread().isInterrupted())
            throw new InterruptedIOException("Update cancelled");
    }
}
