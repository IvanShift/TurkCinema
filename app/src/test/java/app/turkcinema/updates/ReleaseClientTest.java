package app.turkcinema.updates;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.Assert.*;

public class ReleaseClientTest {
    private static final String API = "https://api.github.com/repos/IvanShift/TurkCinema/releases/latest";
    private static final String APK = "https://github.com/IvanShift/TurkCinema/releases/download/v0.1/TurkCinema-0.1.apk";
    private static final String CDN = "https://release-assets.githubusercontent.com/github-production-release-asset/1512601647/example?sample";
    private static final String SHA = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String DATA = """
            {"tag_name":"v0.1","draft":false,"prerelease":false,"assets":[
              {"name":"TurkCinema-0.1.apk","size":3,"state":"uploaded","digest":"sha256:%s","browser_download_url":"%s"},
              {"name":"TurkCinema-0.1.apk.sha256","size":85,"state":"uploaded","browser_download_url":"%s.sha256"}
            ]}""".formatted(SHA, APK, APK);

    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static Response reply(Interceptor.Chain chain, String text) {
        return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(ResponseBody.create(text, null)).build();
    }

    /** Simulate GitHub's public API, asset redirect and file server without accessing the network. */
    private static ReleaseClient client(String data, String redirect, String body, String checksum) {
        return new ReleaseClient(new OkHttpClient.Builder().addInterceptor(chain -> {
            String url = chain.request().url().toString();
            if (url.equals(API)) {
                assertTrue(chain.request().cacheControl().noCache());
                return reply(chain, data);
            }
            if (url.equals(APK + ".sha256") && checksum != null) return reply(chain, checksum);
            if (url.equals(APK)) return reply(chain, "").newBuilder().code(302).header("Location", redirect).build();
            if (url.equals(CDN)) return reply(chain, body);
            throw new AssertionError("Unexpected request " + url);
        }).build());
    }

    private static Release check(String data, String installed) throws IOException {
        return client(data, CDN, "abc", null).latest(installed);
    }

    @Test public void listsComeFromTheMainBranchAndAreNeverRedirected() throws Exception {
        String lists = "https://api.github.com/repos/IvanShift/TurkCinema/contents/lists/sites.json";
        int[] code = {200};
        String[] body = {"{\"format\":1}"};
        ReleaseClient client = new ReleaseClient(new OkHttpClient.Builder().addInterceptor(chain -> {
            assertEquals(lists, chain.request().url().toString());
            assertEquals("application/vnd.github.raw+json", chain.request().header("Accept"));
            return reply(chain, body[0]).newBuilder().code(code[0]).header("Location", CDN).build();
        }).build());
        assertEquals(body[0], client.lists());
        for (int refused : new int[] {302, 403, 404}) {
            code[0] = refused;
            assertThrows(IOException.class, client::lists);
        }
        code[0] = 200;
        body[0] = " ".repeat(64 * 1024 + 1);
        assertThrows(IOException.class, client::lists);
    }

    @Test public void comparesNumericSegmentsAndTreatsMissingPatchAsZero() throws Exception {
        String next = DATA.replace("0.1", "0.10");
        Release release = check(next, "0.9.9");
        assertNotNull(release);
        assertEquals("0.10", release.version);
        assertEquals(3, release.size);
        assertNull(check(next, "0.10.0"));
        assertNull(check(next, "1.0"));
        assertNotNull(check(DATA.replace("0.1", "1.0.12"), "1.0.9"));
    }

    @Test public void excludesDraftsAndPrereleases() throws Exception {
        assertNull(check(DATA.replace("\"draft\":false", "\"draft\":true"), "0.0"));
        assertNull(check(DATA.replace("\"prerelease\":false", "\"prerelease\":true"), "0.0"));
        assertNull(check(DATA.replace("v0.1", "v0.1-beta"), "0.0"));
    }

    @Test public void stableReleaseUpgradesAllPreviousFeatureVersions() throws Exception {
        String stable = DATA.replace("0.1", "1.0");
        for (int minor = 9; minor <= 19; minor++) {
            Release update = check(stable, "0." + minor);
            assertEquals("1.0", update.version);
        }
        assertNull(check(stable, "1.0"));
        assertNull(check(stable, "1.0.1"));
    }

    @Test public void ignoresOverflowAndRejectsInvalidInstalledVersion() throws Exception {
        assertNull(check(DATA.replace("v0.1", "v999999999999999999999.1"), "0.0"));
        assertThrows(IOException.class, () -> check(DATA, "unknown"));
    }

    @Test public void malformedResponseOrUntrustedAssetCannotBeOffered() {
        for (String data : List.of("not JSON", DATA.replace("TurkCinema-", "Unrelated-"),
                DATA.replace(APK, "https://example.org/TurkCinema-0.1.apk"),
                DATA.replace("\"size\":3", "\"size\":3000000000"),
                DATA.replace("\"size\":3", "\"size\":0"),
                DATA.replace("uploaded", "new"),
                DATA.replace(SHA, "invalid"))) {
            assertThrows(IOException.class, () -> check(data, "0.0"));
        }
    }

    @Test public void publishesOnlyAfterExactLengthAndDigestMatch() throws Exception {
        File output = new File(folder.getRoot(), "update.apk");
        ReleaseClient api = client(DATA, CDN, "abc", null);
        List<Integer> values = new ArrayList<>();
        api.download(api.latest("0.0"), output, value -> {
            if (value < 100) assertFalse(output.exists());
            values.add(value);
        });
        assertEquals("abc", read(output));
        assertEquals(Integer.valueOf(100), values.get(values.size() - 1));
    }

    @Test public void rejectsTruncationExtraBytesAndDigestMismatchWithoutPublishing() throws Exception {
        File output = new File(folder.getRoot(), "update.apk");
        for (String payload : List.of("ab", "abcd", "xyz")) {
            ReleaseClient api = client(DATA, CDN, payload, null);
            List<Integer> events = new ArrayList<>();
            assertThrows(IOException.class, () -> api.download(api.latest("0.0"), output, events::add));
            assertFalse(output.exists());
            assertFalse(events.contains(100));
            assertEquals(0, folder.getRoot().list().length);
        }
    }

    @Test public void fallbackChecksumMustBeForThisApk() throws Exception {
        String data = DATA.replace("\"sha256:" + SHA + "\"", "null");
        String checksum = SHA + "  TurkCinema-0.1.apk\n";
        File output = new File(folder.getRoot(), "update.apk");
        ReleaseClient wrong = client(data, CDN, "abc", checksum.replace("0.1", "0.2"));
        assertThrows(IOException.class, () -> wrong.download(wrong.latest("0.0"), output, value -> {}));
        assertFalse(output.exists());
        ReleaseClient api = client(data, CDN, "abc", checksum);
        api.download(api.latest("0.0"), output, value -> {});
        assertEquals("abc", read(output));
    }

    @Test public void noChecksumSourceMeansNoDownload() {
        String data = DATA.replace("\"sha256:" + SHA + "\"", "null").replace(".apk.sha256", ".txt");
        assertThrows(IOException.class, () -> check(data, "0.0"));
    }

    @Test public void rejectsUnexpectedHostsRepositoryAndCleartextOnRedirect() {
        File output = new File(folder.getRoot(), "update.apk");
        for (String redirect : List.of(CDN.replace("https:", "http:"), CDN.replace(".com/", ".com.evil.org/"),
                CDN.replace("1512601647", "1234"), "https://github.com/another/page")) {
            ReleaseClient api = client(DATA, redirect, "abc", null);
            assertThrows(IOException.class, () -> api.download(api.latest("0.0"), output, value -> {}));
            assertFalse(output.exists());
        }
    }

    @Test public void anyAnswerFromGitHubProvesThatAProxyWorks() {
        for (int code : new int[]{200, 403, 429, 503}) assertTrue(new ReleaseClient(new OkHttpClient.Builder()
                .addInterceptor(chain -> reply(chain, "").newBuilder().code(code).build()).build()).reachable());
        assertFalse(new ReleaseClient(new OkHttpClient.Builder().addInterceptor(chain -> {
            throw new IOException("Proxy refused");
        }).build()).reachable());
    }

    @Test public void cancellationIsStickyAndNeverCancelsAnUnrelatedRequest() throws Exception {
        ReleaseClient stopped = client(DATA, CDN, "abc", null);
        stopped.cancel();
        assertThrows(IOException.class, () -> stopped.latest("0.0"));
        assertNotNull(check(DATA, "0.0"));
    }

    @Test public void cancellationDuringDownloadPreservesPreviousFile() throws Exception {
        ReleaseClient api = client(DATA, CDN, "abc", null);
        File output = folder.newFile("update.apk");
        Files.write(output.toPath(), "previous".getBytes(StandardCharsets.UTF_8));
        Release release = api.latest("0.0");
        assertThrows(IOException.class, () -> api.download(release, output, progress -> {
            if (progress > 0 && progress < 100) api.cancel();
        }));
        assertEquals("previous", read(output));
    }
}
