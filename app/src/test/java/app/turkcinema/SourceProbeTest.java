package app.turkcinema;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static app.turkcinema.Diagnostics.Status.*;
import static app.turkcinema.HealthReport.Stage.*;
import static org.junit.Assert.*;

/** Exercise the production parsers and HTTP boundaries without contacting a provider. */
public class SourceProbeTest {
    private static final Runnable NO_TIMER = () -> {};
    private static final String SITE = "turserial.ru";
    private static final String ROOT = "https://newhost.tv/";
    private static final String ONE = ROOT + "serials/1-example.html";
    private static final String TWO = ROOT + "serials/2-example.html";
    private static final String SHOWS = card(1) + card(2) + card(3);
    private static final String LIST = "<div class='episodes'><a href='/1-episode.html'>1 серия</a></div>";
    private final List<String> requests = new ArrayList<>();

    private static String card(int number) {
        return "<div class='short-item'><a class='short-title' href='/serials/"
                + number + "-example.html'>Series " + number + "</a></div>";
    }

    private SourceProbe probe(Map<String, String> pages) {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            String url = chain.request().url().toString();
            requests.add(url);
            String body = pages.get(url);
            if (body == null) throw new AssertionError("Unexpected request " + url);
            if (body.equals("offline")) throw new IOException("Private details " + url);
            Response.Builder reply = new Response.Builder().request(chain.request())
                    .protocol(Protocol.HTTP_1_1).code(200).message("OK");
            if (body.equals("403")) reply.code(403);
            if (body.startsWith("redirect:")) reply.code(302).header("Location", body.substring(9));
            return reply.body(ResponseBody.create(body, MediaType.get("text/html; charset=utf-8"))).build();
        }).build();
        return new SourceProbe(client, Map.of(SITE, "newhost.tv"), SITE);
    }

    @Test public void samplesNumberedEpisodesOnConfiguredRouteWithoutPlayingAnything() {
        HealthReport report = probe(Map.of(ROOT, SHOWS, ONE, LIST)).check(NO_TIMER);
        assertEquals(List.of(ROOT, ONE), requests);
        assertEquals(EPISODES, report.stage);
        assertTrue(report.status == READY || report.status == SLOW);
        assertTrue(report.checkedAt > 0);
        assertTrue(report.elapsed >= 0);
    }

    @Test public void rejectsEmptyCatalogueAndKeepsDeniedSeparate() {
        HealthReport empty = probe(Map.of(ROOT, "")).check(NO_TIMER);
        assertEquals(CATALOGUE, empty.stage);
        assertEquals(UNAVAILABLE, empty.status);
        HealthReport denied = probe(Map.of(ROOT, "403")).check(NO_TIMER);
        assertEquals(CATALOGUE, denied.stage);
        assertEquals(BLOCKED, denied.status);
        assertEquals(List.of(ROOT, ROOT), requests);
    }

    @Test public void reportsTheFailedStepAndNeverRecordsMirrorsOrExceptionDetails() {
        HealthReport details = probe(Map.of(ROOT, SHOWS, ONE, "offline", TWO, "offline")).check(NO_TIMER);
        assertEquals(DETAILS, details.stage);
        assertEquals(UNAVAILABLE, details.status);
        assertFalse(details.encode().contains("Private"));
        assertFalse(details.encode().contains("newhost"));
        HealthReport denied = probe(Map.of(ROOT, SHOWS, ONE, "403")).check(NO_TIMER);
        assertEquals(BLOCKED, denied.status);
        assertEquals(DETAILS, denied.stage);
        assertEquals(List.of(ROOT, ONE, TWO, ROOT, ONE), requests);
    }

    @Test public void standalonePlayerAndTrailersAreNotAnEpisodeList() {
        String standalone = "<video src='https://newhost.tv/only.mp4'></video>";
        String preview = "<div class='episodes'><a href='/1-episode.html'>Трейлер</a></div>";
        HealthReport report = probe(Map.of(ROOT, SHOWS, ONE, standalone, TWO, preview)).check(NO_TIMER);
        assertEquals(EPISODES, report.stage);
        assertEquals(UNAVAILABLE, report.status);
        assertEquals(List.of(ROOT, ONE, TWO), requests);
    }

    @Test public void oneBrokenArticleDoesNotMarkAnEntireSourceUnavailable() {
        HealthReport report = probe(Map.of(ROOT, SHOWS, ONE, "<div>Coming soon</div>", TWO, LIST)).check(NO_TIMER);
        assertEquals(EPISODES, report.stage);
        assertTrue(report.status == READY || report.status == SLOW);
        assertEquals(List.of(ROOT, ONE, TWO), requests);
    }

    @Test public void redirectsAndEmbeddedSelectorsCountTowardsOneRequestBudget() {
        String a = ROOT + "a", b = ROOT + "b", c = ROOT + "c", d = ROOT + "d";
        HealthReport report = probe(Map.of(ROOT, "redirect:" + a, a, "redirect:" + b, b, "redirect:" + c,
                c, "redirect:" + d, d, SHOWS, ONE, "redirect:" + TWO)).check(NO_TIMER);
        assertEquals(DETAILS, report.stage);
        assertEquals(UNAVAILABLE, report.status);
        assertEquals(List.of(ROOT, a, b, c, d, ONE), requests);
    }

    @Test public void leavingHomeAbortsTheInFlightRequestWithoutRecordingAnOutage() {
        AtomicReference<SourceProbe> probe = new AtomicReference<>();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.add(chain.request().url().toString());
            probe.get().cancel();
            assertTrue(chain.call().isCanceled());
            throw new IOException("Cancelled");
        }).build();
        probe.set(new SourceProbe(client, Map.of(SITE, "newhost.tv"), SITE));
        assertNull(probe.get().check(NO_TIMER));
        assertEquals(List.of(ROOT), requests);
    }

    @Test public void timeoutIsArmedOnlyWhenWorkStartsAndStaleCallbacksCannotFailCancelledProbes() {
        AtomicInteger alarms = new AtomicInteger();
        SourceProbe cancelled = probe(Map.of());
        cancelled.cancel();
        assertNull(cancelled.check(alarms::incrementAndGet));
        assertNull(cancelled.timeout());
        SourceProbe queued = probe(Map.of(ROOT, SHOWS, ONE, LIST));
        Runnable worker = () -> queued.check(() -> {
            assertTrue(requests.isEmpty());
            alarms.incrementAndGet();
        });
        assertEquals(0, alarms.get());
        worker.run();
        assertEquals(1, alarms.get());
        assertEquals(List.of(ROOT, ONE), requests);
    }

    @Test public void timeoutIncludesTheActiveStageButCancellationDoesNotReportAnOutage() {
        AtomicReference<SourceProbe> probe = new AtomicReference<>();
        AtomicReference<HealthReport> timeout = new AtomicReference<>();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            if (chain.request().url().toString().equals(ROOT)) {
                return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                        .code(200).message("OK").body(ResponseBody.create(SHOWS,
                                MediaType.get("text/html; charset=utf-8"))).build();
            }
            timeout.set(probe.get().timeout());
            throw new IOException("Timed out");
        }).build();
        probe.set(new SourceProbe(client, Map.of(SITE, "newhost.tv"), SITE));
        assertNull(probe.get().check(NO_TIMER));
        assertEquals(DETAILS, timeout.get().stage);
        assertEquals(UNAVAILABLE, timeout.get().status);
        assertEquals(SourceProbe.LIMIT_MS, timeout.get().elapsed);
    }

    @Test public void resultsSurviveRoundtripAndExpireDailyEvenAfterAClockRollback() {
        HealthReport saved = new HealthReport(EPISODES, SLOW, 3700, 1000);
        HealthReport restored = HealthReport.decode(saved.encode());
        assertEquals(SLOW, restored.status);
        assertEquals(EPISODES, restored.stage);
        assertEquals(3700, restored.elapsed);
        assertEquals(1000, restored.checkedAt);
        assertEquals(86_400_000, restored.delay(1000));
        assertEquals(1, restored.delay(86_400_999));
        assertEquals(0, restored.delay(86_401_000));
        assertEquals(0, restored.delay(999));
        assertNull(HealthReport.decode(null));
        assertNull(HealthReport.decode("unknown"));
        assertNull(HealthReport.decode(saved.encode().replace("SLOW", "FUTURE")));
        assertNull(HealthReport.decode(saved.encode().replace("3700", "-1")));
    }
}
