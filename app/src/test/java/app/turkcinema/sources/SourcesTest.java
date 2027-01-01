package app.turkcinema.sources;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.Assert.*;

public class SourcesTest {
    @Test public void usesOnlyMetadataThatWasAlreadyServedWithTheShow() throws Exception {
        String markup = "<ul class='short-list'><li>Оригинальное название: Uzak Şehir</li>"
                + "<li>В ролях: Ozan Akbaba, Sinem Ünsal</li></ul>";
        Show result = source(Map.of(PAGE, markup)).details(show(PAGE)).show;
        assertEquals("Uzak Şehir", result.originalTitle);
        assertEquals("Ozan Akbaba, Sinem Ünsal", result.cast);
    }

    private static final String TUR = "turserial.ru";
    private static final String PAGE = "https://turserial.ru/serials/4-example.html";
    private static final String EP = "https://turserial.ru/serials/4-example/3-episode.html";
    private static final String FRAME = "https://militorys.net/tag/12?season=1&ser=3";
    private static final String VIDEO = "<div class='video-box'><iframe src='" + FRAME + "'></iframe></div>";
    private static final String ARM_SETUP = """
            let temp = sources[0].file;
            if(sources.length > 1){
                temp = temp.split('/');
                temp.pop();
                temp.push('p.m3u8');
                temp = temp.join('/');
            }
            playerInstance.setup({
                sources: [{file:temp}],
            });
            """;

    /** Replaces the network only. Parsing, URL validation and request construction run as in the app. */
    private static Sources source(Map<String, String> pages) {
        return source(pages, new AtomicInteger());
    }

    private static Sources source(Map<String, String> pages, AtomicInteger requests) {
        return new Sources(client(pages, requests));
    }

    private static OkHttpClient client(Map<String, String> pages, AtomicInteger requests) {
        return new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.incrementAndGet();
            String url = chain.request().url().toString();
            String page = pages.get(url);
            if (page == null) throw new AssertionError("Unexpected request " + url);
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(page,
                            MediaType.get("text/html; charset=utf-8"))).build();
        }).build();
    }

    private final Sources offline = source(Collections.emptyMap());

    @Test public void acceptsOnlyPlainHttpsSiteRoots() {
        assertEquals("turok.tv", Sources.normalizeAddress("  HTTPS://WWW.TuRoK.TV:443/ "));
        assertEquals("hd.turok.tv", Sources.normalizeAddress("hd.turok.tv"));
        for (String bad : new String[]{null, "", "http://turok.tv", "file:///a.b", "https://", "//a.tv",
                "https://a.tv/login", "a.tv/../", "a.tv/?a=b", "a.tv/#f", "a.tv:8080", "a.tv:443:443",
                "user@a.tv", "https://@a.tv", "a.tv\\evil", "127.0.0.1", "[::1]", "10.0.0.2", "localhost",
                "tv.local", "tv.internal", ".com", "-a.tv", "bad..com", "bad host.tv", "bad\nname.tv"})
            assertNull(bad, Sources.normalizeAddress(bad));
    }

    @Test public void customAddressesAreAnIndependentSnapshotAndCannotClaimOtherProviders() {
        Map<String, String> configured = new HashMap<>();
        configured.put(TUR, "newhost.tv");
        configured.put("made-up.tv", "newsource.tv");
        configured.put("hd.turkserial.pro", "otherhost.tv");
        Sources api = new Sources(client(Map.of(), new AtomicInteger()), configured);
        configured.clear();
        assertEquals("newhost.tv", api.address(TUR));
        assertEquals(TUR, offline.address(TUR));
        assertEquals("hd.turkserial.pro", api.address("hd.turkserial.pro"));
        assertTrue(api.acceptsAddress(TUR, "www.newhost.tv"));
        assertTrue(api.acceptsAddress(TUR, TUR));
        assertFalse(api.acceptsAddress(TUR, "www.turoktv.com"));
        assertFalse(api.acceptsAddress(TUR, "hd.turkserial.pro"));
        assertFalse(api.acceptsAddress("turoktv.com", "newhost.tv"));
        assertFalse(api.acceptsAddress("turoktv.com", TUR));
        assertFalse(api.acceptsAddress("made-up.tv", "newsource.tv"));
    }

    @Test public void domainMovePreservesOldFavoritesAndRoutesEpisodesAndDynamicFrames() throws Exception {
        String source = "turoktv.com";
        String active = "https://turok.tv/";
        String episode = active + "123-a-seria-2.html";
        String catalog = "<article class='navodchik'><a href='/show/'>Show</a><img src='https://img.turok.tv/p.jpg'></article>";
        String details = "<a href='" + episode + "'><article class='shttoppp'><div class='nmuuyyrt'>2 серия</div></article></a>";
        Sources api = new Sources(client(Map.of(active, catalog, active + "show/", details,
                episode, "<div class='playlists-ajax'></div>"), new AtomicInteger()), Map.of(source, "turok.tv"));
        Show moved = api.catalog(source, 1).get(0);
        Show old = new Show(source, "https://turoktv.com/show/", "Show", "https://img.turoktv.com/p.jpg", "", "", "");
        assertEquals(old.id(), moved.id());
        assertEquals(active + "show/", api.pageUrl(old));
        assertEquals("https://img.turok.tv/p.jpg", api.posterUrl(old));
        assertEquals(old.poster, moved.poster);
        Details list = api.details(old);
        assertEquals(old.id(), list.show.id());
        assertEquals(episode, list.episodes.get(0).url);
        Stream web = api.resolve(list.episodes.get(0)).get(0);
        assertEquals(episode, web.url);
        assertEquals(".playlists-ajax iframe[src]", api.embedSelector(web));
        assertEquals("", offline.embedSelector(web));
        assertEquals(episode, api.embedded(episode, "https://armdb.org/player/123").referer);
        assertNull(api.embedded(episode, "https://unrelated.org/player/123"));
        assertNull(api.embedded("https://turoktv.com/123-a-seria-2.html", "https://armdb.org/player/123"));
    }

    @Test public void movedSearchAndFirstPartyMediaUseTheNewOriginOnly() throws Exception {
        String origin = "https://newserial.tv";
        String search = origin + "/index.php?do=search&subaction=search&story=Show&from_page=2";
        String show = origin + "/serials/4-example.html";
        String video = origin + "/video/movie.mp4";
        String body = "<div class='short-item'><a class='short-title' href='" + show + "'>Show</a></div>";
        Sources api = new Sources(client(Map.of(search, body, show, "<video src='/video/movie.mp4'></video>"),
                new AtomicInteger()), Map.of(TUR, "newserial.tv"));
        Show result = api.search(TUR, "Show", 2).get(0);
        assertEquals(PAGE, result.url);
        assertEquals(TUR, result.source);
        Stream stream = api.resolve(api.details(result).episodes.get(0)).get(0);
        assertEquals(video, stream.url);
        assertEquals(show, stream.referer);
        assertThrows(IOException.class, () -> api.details(new Show(TUR, "https://third.tv/4.html", "", "", "", "", "")));
        assertThrows(IOException.class, () -> api.parseCatalog(TUR, PAGE, body));
    }

    @Test public void redirectsCannotChangeTheSelectedOriginAndWwwKeepsSavedShowIdentity() throws Exception {
        String id = "turoktv.com";
        String origin = "https://newhost.tv";
        String requested = origin + "/show/?q=a%2Fb";
        String redirected = "https://www.newhost.tv/show/?q=a%2Fb";
        String stock = "https://www.turoktv.com/show/?q=a%2Fb";
        Show saved = new Show(id, stock, "Show", "", "", "", "");
        OkHttpClient transport = new OkHttpClient.Builder().addInterceptor(chain -> {
            String url = chain.request().url().toString();
            Response.Builder response = new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .body(ResponseBody.create("", MediaType.get("text/html")));
            if (url.equals(redirected)) return response.code(200).message("OK").build();
            if (url.equals(requested) || url.equals(origin + "/"))
                return response.code(302).message("Moved")
                        .header("Location", url.equals(requested) ? redirected : stock).build();
            throw new AssertionError("Unexpected request " + url);
        }).build();
        Sources api = new Sources(transport, Map.of(id, "https://www.newhost.tv/"));
        assertEquals(requested, api.pageUrl(saved));
        assertEquals(saved.id(), api.details(saved).show.id());
        assertThrows(IOException.class, () -> api.catalog(id, 1));
    }

    @Test public void separateSourcesChangeHostsIndependentlyAndResetWithoutRewritingSavedData() throws Exception {
        String ru = "ruturkserial.net", tv = "turkishtv.cc";
        Sources first = new Sources(client(Map.of(), new AtomicInteger()), Map.of(ru, "newru.tv", tv, "newtv.tv"));
        assertEquals("https://newru.tv/", first.searchUrl(ru, "title", 1));
        assertEquals("https://newtv.tv/page/2/", first.catalogUrl(tv, 2));
        Show show = first.parseCatalog(ru, "https://www.newru.tv/",
                "<article><h3><a href='/123-title.html'>Title [1 - 5 серия]</a></h3>"
                        + "<img src='https://img.newru.tv/photo.jpg'></article>").get(0);
        Sources second = new Sources(client(Map.of(), new AtomicInteger()), Map.of(ru, "second.tv"));
        assertEquals("https://second.tv/123-title.html", second.pageUrl(show));
        assertEquals("https://img.second.tv/photo.jpg", second.posterUrl(show));
        assertEquals("https://ruturkserial.net/123-title.html", offline.pageUrl(show));
        assertEquals("https://img.ruturkserial.net/photo.jpg", offline.posterUrl(show));
        Show foreign = new Show(ru, "https://unrelated.tv/123-title.html", "T", "https://x.newru.tv/p.jpg", "", "", "");
        assertEquals("", first.pageUrl(foreign));
        assertEquals("", first.posterUrl(foreign));
        assertFalse(first.acceptsAddress(ru, "www.www.turoktv.com"));
    }

    @Test public void refreshedListsRequestCurrentHtmlEvenWithAPreviouslyCachedResponse() throws IOException {
        Pages pages = new Pages(new OkHttpClient.Builder().addInterceptor(chain -> {
            assertEquals("no-cache", chain.request().header("Cache-Control"));
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create("<title>Updated</title>",
                            MediaType.get("text/html; charset=utf-8"))).build();
        }).build());
        assertEquals("Updated", pages.get(TUR, PAGE).title());
    }

    @Test public void blockedEpisodePagesAreReportedSeparatelyFromPlaybackFailures() {
        String url = "https://turoktv.com/123-show-seria-151.html";
        Sources blocked = source(Map.of(url, "<title>Attention Required!</title><div id='cf-error-details'></div>"));
        Episode episode = new Episode(1, 151, "", url, Collections.emptyList());
        assertTrue(Sources.accessDenied(assertThrows(IOException.class, () -> blocked.resolve(episode))));
        assertFalse(Sources.accessDenied(new IOException("HTTP 503")));
        assertFalse(Sources.accessDenied(new IOException("Timeout")));
    }

    @Test public void sourcePreferencesKeepRegistryOrderAndIgnoreRetiredEntries() {
        java.util.Set<String> selected = new java.util.LinkedHashSet<>(
                java.util.Arrays.asList("turkishtv.cc", "hd.turkserial.pro", "turoktv.com", "unknown.test"));
        Map<String, String> enabled = Sources.selected(selected);
        assertEquals(java.util.Arrays.asList("turoktv.com", "turkishtv.cc"), new ArrayList<>(enabled.keySet()));
        selected.clear();
        assertEquals(2, enabled.size());
        assertEquals(4, Sources.sites().size());
    }

    @Test public void freshOrObsoleteSelectionUsesAllAvailableSources() {
        assertEquals(Sources.sites(), Sources.selected(Collections.emptySet()));
        assertEquals(Sources.sites(), Sources.selected(Collections.singleton("hd.turkserial.pro")));
        assertEquals(Collections.singletonMap(TUR, "TurSerial"), Sources.selected(Collections.singleton(TUR)));
    }

    @Test public void activeSitesMatchTheCatalogSearchAndFilterOrder() {
        assertEquals(List.of("turoktv.com", "ruturkserial.net", "turserial.ru", "turkishtv.cc"),
                new ArrayList<>(Sources.sites().keySet()));
        assertEquals(List.of("TurokTV", "RuTurkSerial", "TurSerial", "TurkishTV"),
                new ArrayList<>(Sources.sites().values()));
        assertThrows(UnsupportedOperationException.class, () -> Sources.sites().clear());
    }

    @Test public void inactiveSourceSkipsNetworkSearchButSavedShowsStillOpen() throws Exception {
        String domain = "hd.turkserial.pro";
        assertFalse(Sources.paged(domain));
        assertTrue(offline.catalog(domain, 1).isEmpty());
        assertTrue(offline.search(domain, "Море", 1).isEmpty());
        assertTrue(offline.search(domain, "", 1).isEmpty());

        Show saved = new Show(domain, "https://hd.turkserial.pro/1-show.html", "Море", "", "", "", "");
        Show restored = Show.fromJson(saved.toJson());
        Details details = source(Map.of(saved.url, "<div class='fdesc full-text'>Сюжет</div>")).details(restored);
        assertEquals("HD TurkSerial", Sources.name(restored.source));
        assertEquals("legacy.example", Sources.name("legacy.example"));
        assertEquals(saved.id(), details.show.id());
        assertEquals("Сюжет", details.show.description);
    }

    @Test public void visibleMediaKeepsTheApprovedPlayerAsReferer() {
        Stream frame = MediaLinks.frame(PAGE, "https://armdb.org/player/123");
        for (String address : List.of("https://hls.armdb.org/episodes/show.m3u8?quality=auto",
                "https://armdb.org/episodes/movie.mp4", "https://cdn.armdb.org/dash/video.mpd",
                "https://s2.cdn.armdb.org/show/video.webm")) {
            Stream media = Sources.visibleMedia(frame, address);
            assertNotNull(address, media);
            assertEquals(address, media.url);
            assertEquals(frame.url, media.referer);
            assertFalse(media.web);
        }
        assertNotNull(Sources.visibleMedia(MediaLinks.frame(PAGE, FRAME), "https://s1.militorys.net/a.m3u8"));
        assertNotNull(Sources.visibleMedia(MediaLinks.frame(PAGE, "https://kodikplayer.com/serial/1/example/720p"),
                "https://cdn.kodikplayer.com/episode.mp4"));
        assertNotNull(Sources.visibleMedia(MediaLinks.frame(PAGE, "https://vkvideo.ru/video_ext.php?oid=-1&id=2"),
                "https://cdn.vkvideo.ru/episode.mp4"));
    }

    @Test public void visibleMediaRejectsStreamsOutsideTheProviderAndNonEpisodeFiles() {
        Stream frame = MediaLinks.frame(PAGE, "https://armdb.org/player/123");
        String valid = "https://hls.armdb.org/show/episode.m3u8";
        assertNull(Sources.visibleMedia(null, valid));
        assertNull(Sources.visibleMedia(frame, null));
        assertNull(Sources.visibleMedia(new Stream(frame.url, PAGE, false, ""), valid));
        assertNull(Sources.visibleMedia(MediaLinks.frame(PAGE, "https://militorys.net/other"), "https://s1.militorys.net/a.m3u8"));
        assertNull(Sources.visibleMedia(MediaLinks.frame(PAGE, "https://kodikplayer.com/other"), "https://kodikplayer.com/a.mp4"));
        for (String address : List.of("https://armdb.org/any", "https://armdb.org.example/player/1",
                "https://example.org/player/1", "https://armdb.org:444/player/1",
                "https://armdb.org/player/123?type=preview", "https://armdb.org/player/123?auth=example",
                "https://user@armdb.org/player/123", "https://turoktv.com/1-example-seria-75.html")) {
            assertNull(address, Sources.visibleMedia(new Stream(address, PAGE, true, ""), valid));
        }
        for (String address : List.of("", "blob:" + valid, "data:video/mp4;base64,AAAA", "/video.mp4",
                "https://other.example/video.mp4", "https://hls.armdb.org.example/video.mp4",
                "https://fakearmdb.org/video.mp4", "https://hls.intrdb.com/video.mp4",
                "http://armdb.org/video.mp4", "https://user:secret@armdb.org/video.mp4",
                "https://armdb.org:8443/video.mp4", "https://armdb.org/part.ts?label=movie.mp4",
                "https://armdb.org/movie.mp4?access_token=example", "https://armdb.org/preview.mp4",
                "https://armdb.org/%70review/movie.mp4", "https://armdb.org/video-trailer.mp4",
                "https://armdb.org/video.mp4?type=preview", "https://ads.armdb.org/movie.webm",
                "https://armdb.org/ads/video.mp4", "https://armdb.org/preroll/movie.m3u8",
                "https://armdb.org/movie_ad.mp4", "https://armdb.org/movie.mp4?ad=1",
                "https://armdb.org/movie.mp4#preview")) {
            assertNull(address, Sources.visibleMedia(frame, address));
        }
    }

    @Test public void explicitRetryRefreshesOnlyDirectFilesFromTheSingleEpisodePage() throws Exception {
        Map<String, String> pages = new HashMap<>();
        pages.put(PAGE, "<video src='/stale.mp4'></video>");
        AtomicInteger calls = new AtomicInteger();
        Sources api = source(pages, calls);
        Episode episode = api.details(show(PAGE)).episodes.get(0);
        pages.put(PAGE, "<video src='/fresh.mp4'></video>");
        assertEquals("https://turserial.ru/stale.mp4", api.resolve(episode).get(0).url);
        assertEquals(1, calls.get());
        assertEquals("https://turserial.ru/fresh.mp4", api.resolve(episode, true).get(0).url);
        assertEquals(2, calls.get());
        Stream frame = MediaLinks.frame(PAGE, "https://kodikplayer.com/serial/3/example/720p?episode=4");
        Episode fourth = new Episode(1, 4, "", PAGE, List.of(frame));
        assertEquals(frame.url, api.resolve(fourth, true).get(0).url);
        assertEquals(2, calls.get());
    }

    @Test public void playerJsHandlesLiteralAndBase64FileListsWithoutRunningScripts() {
        String frame = "https://armdb.org/player/123?site=demo";
        String files = "[480p]https://hls.armdb.org/a.m3u8,[720p]https://hls.armdb.org/b.m3u8";
        String encoded = java.util.Base64.getEncoder().encodeToString(files.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for (String expression : List.of("'" + files + "'", "atob(\"" + encoded + "\")")) {
            String html = "<script>const player = new Playerjs({id: 'player', file: " + expression + ", hlsconfig:{}});</script>";
            List<Stream> variants = source(Map.of(frame, html)).resolveEmbed(MediaLinks.frame(PAGE, frame));
            assertEquals(3, variants.size());
            // Parsers preserve the published order. PlayerPlan owns the startup policy.
            assertEquals("480p", variants.get(0).label);
            assertEquals("https://hls.armdb.org/a.m3u8", variants.get(0).url);
            assertEquals(frame, variants.get(0).referer);
            assertEquals("720p", variants.get(1).label);
            assertEquals("https://hls.armdb.org/b.m3u8", variants.get(1).url);
            assertTrue(variants.get(2).web);
        }
    }

    @Test public void playerJsRejectsUnrelatedHostsFragmentsAndExpressions() {
        String frame = "https://armdb.org/player/456";
        for (String value : List.of("atob('!')", "atob(variable)", "'https://hls.armdb.org/x.ts'",
                "'https://fakearmdb.org/1.m3u8'", "'https://hls.armdb.org/part.mp4' + other")) {
            String html = "<script>new Playerjs({file:" + value + "});</script>";
            assertEquals(1, source(Map.of(frame, html)).resolveEmbed(MediaLinks.frame(PAGE, frame)).size());
        }
    }

    @Test public void aSharedPlayerCanAlsoAppearOnTheEpisodePage() throws Exception {
        String file = "https://cdn.turserial.ru/show/index.m3u8";
        List<Stream> variants = offline.parseStreams(EP, "<script>new Playerjs({file:'" + file + "'});</script>");
        assertEquals(file, variants.get(0).url);
        assertFalse(variants.get(0).web);
    }

    @Test public void vkFramesWorkInStaticAndDynamicLayouts() throws Exception {
        String vk = "https://vkvideo.ru/video_ext.php?oid=-123&id=543";
        String page = "https://turoktv.com/123-example-seria-75.html";
        assertEquals(vk, offline.embedded(page, vk).url);
        assertTrue(offline.parseStreams(EP, "<iframe data-src='" + vk + "'></iframe>").get(0).web);
        assertTrue(offline.parseStreams(EP, "<iframe src='https://vk.com/feed'></iframe>").isEmpty());
    }

    private static Show show(String url) {
        return new Show(HttpUrl.get(url).host(), url, "Название", "", "", "", "");
    }

    @Test public void pageTwoUsesCatalogPathAndSiteSpecificSearchFields() throws Exception {
        assertEquals("https://turserial.ru/tureckie-serialy-online/page/2/", offline.catalogUrl(TUR, 2));
        HttpUrl a = HttpUrl.get(offline.searchUrl(TUR, "Море & я", 2));
        assertEquals("Море & я", a.queryParameter("story"));
        assertEquals("2", a.queryParameter("from_page"));
        HttpUrl b = HttpUrl.get(offline.searchUrl("hd.turkserial.pro", "я", 2));
        assertEquals("2", b.queryParameter("search_start"));
        assertEquals("13", b.queryParameter("result_from"));
    }

    /** The layout of January 2027. Without its list the newest episode opened under the number 1. */
    @Test public void turSerialEpisodeLinksReplaceThePlayerOfTheNewestEpisode() throws Exception {
        String base = "https://turserial.ru/serials/4-example/";
        Details details = source(Map.of(PAGE, """
                <h1>Example</h1><iframe src="https://militorys.net/tag/1921"></iframe>
                <nav class="episode-links"><ul class="episode-links-list" id="episode-links-list">
                <li><a href="%1$s4-episode.html" data-episode-number="4">4 серия
                  <span class="episode-links-fragment">фрагмент</span></a></li>
                <li><a href="%1$s3-episode.html" data-episode-number="3">3 серия</a></li>
                <li><a href="%1$s2-episode.html" data-episode-number="2">2 серия</a></li>
                </ul></nav>""".formatted(base))).details(new Show(TUR, PAGE, "Example", "", "", "", ""));
        assertEquals(2, details.episodes.size());
        for (int i = 0; i < 2; i++) {
            Episode episode = details.episodes.get(i);
            assertEquals(1, episode.season);
            assertEquals(i + 2, episode.number);
            assertEquals(base + (i + 2) + "-episode.html", episode.url);
            assertTrue(episode.confirmed());
        }
    }

    @Test public void turSerialKeepsSynopsisAndMetadataButSkipsFilmsAndDuplicateLinks() throws Exception {
        String card = """
                <div class="short-item">
                    <a class="short-img" href="/serials/4-example.html"><img src="/p.jpg"></a>
                    <a class="short-title" href="/serials/4-example.html">Пример</a>
                    <div class="short-story"><p>Море и его жители</p></div>
                    <ul class="short-list"><li><span>Год выхода:</span> 2025</li>
                    <li><span>Жанр:</span><span>драма, мелодрама</span></li></ul>
                </div>""";
        List<Show> result = source(Map.of("https://turserial.ru/", card + card + card.replace("/serials/", "/films/")))
                .catalog(TUR, 1);
        assertEquals(1, result.size());
        Show item = result.get(0);
        assertEquals(PAGE, item.url);
        assertEquals("Пример", item.title);
        assertEquals("https://turserial.ru/p.jpg", item.poster);
        assertEquals("Море и его жители", item.description);
        assertEquals("2025", item.year);
        assertEquals("драма, мелодрама", item.genres);
    }

    @Test public void turkishTvSearchParsesNestedTitleAndSiblingPoster() throws Exception {
        String html = """
                <div class="poster">
                   <a class="poster__link" href="/serialy/19-example.html"><div class="poster__title">Море</div></a>
                   <div class="poster__img"><img data-src="/poster.jpg" src="blank.jpg"></div>
                   <div class="has-overlay__meta">2024, Турция</div>
                   <div class="has-overlay__meta">Драма</div>
                </div>""";
        String domain = "turkishtv.cc";
        Show result = source(Map.of(offline.searchUrl(domain, "Море", 1), html))
                .search(domain, "Море", 1).get(0);
        assertEquals("Море", result.title);
        assertEquals("2024", result.year);
        assertEquals("Драма", result.genres);
        assertEquals("https://turkishtv.cc/poster.jpg", result.poster);
    }

    @Test public void remoteSearchDropsSynopsisOnlyHitsAndTreatsYoAsYe() throws Exception {
        String domain = "turkishtv.cc";
        String html = """
                <div class="poster"><a class="poster__link" href="/serialy/1-show.html">Новости</a></div>
                <div class="poster"><a class="poster__link" href="/serialy/2-show.html">Под землёй</a></div>""";
        Sources api = source(Map.of(offline.searchUrl(domain, "землей", 1), html));
        List<Show> matches = api.search(domain, "землей", 1);
        assertEquals(1, matches.size());
        assertEquals("Под землёй", matches.get(0).title);
    }

    @Test public void hdTurkSerialRemovesEpisodeSuffixAndIgnoresTrailers() throws Exception {
        String html = """
                <a class="th-in js-tip" href="/23-film.html" title="Жизнь 2 сезон 119 серия">
                  <img src="/1.jpg"><h3 class="th-title">Жизнь 2 сезон 119 серия на русском</h3>
                  <div class="th-cat">драма</div></a>""";
        String base = "https://hd.turkserial.pro/";
        Show item = offline.parseCatalog("hd.turkserial.pro", base, html).get(0);
        assertEquals("Жизнь", item.title);
        assertEquals("драма", item.genres);
        assertEquals("", item.year);
        Details details = offline.parseDetails(item, item.url, """
                <div class="short-info"><span>Год выхода:</span> 2016</div>
                <div class="fdesc full-text"><div class="fsubtitle">Описание</div>Сюжет</div>
                <div class="fplayer"><iframe src="https://www.youtube.com/embed/trailer"></iframe></div>""");
        assertEquals("Сюжет", details.show.description);
        assertEquals("2016", details.show.year);
        assertTrue(details.episodes.isEmpty());
    }

    @Test public void redirectedHomeResolvesRelativeImageAndRemovesEpisodeRange() throws Exception {
        String html = """
                <article><img data-src="//img.ruturkserial.net/p.jpg">
                <h3><a href="../shows/42-series.html">Море [1 - 5 серия]</a></h3>
                <a>Турецкие сериалы 2026 года</a></article>""";
        Show s = offline.parseCatalog("ruturkserial.net", "https://ruturkserial.net/home123/", html).get(0);
        assertEquals("Море", s.title);
        assertEquals("https://ruturkserial.net/shows/42-series.html", s.url);
        assertEquals("https://img.ruturkserial.net/p.jpg", s.poster);
        assertEquals("2026", s.year);
    }

    @Test public void genericLayoutKeepsOnlySameSiteShows() throws Exception {
        String html = """
                <article><h2><a href="/11-show.html">Лето</a></h2></article>
                <article><h2><a href="https://turoktv.com.other.org/12-ad.html">Реклама</a></h2></article>""";
        List<Show> shows = offline.parseCatalog("turoktv.com", "https://turoktv.com/", html);
        assertEquals(1, shows.size());
        assertEquals("Лето", shows.get(0).title);
    }

    @Test public void arbitraryPagesAndChallengesAreNotReportedAsEmptyCatalogs() {
        assertThrows(IOException.class, () -> offline.parseCatalog(TUR, "https://example.org/", ""));
        assertThrows(IOException.class, () -> offline.parseCatalog(TUR, PAGE, "<div id='cf-error-details'></div>"));
        assertThrows(IOException.class, () -> offline.catalog("localhost", 1));
    }

    @Test public void catalogRedirectCannotLeaveSource() {
        Sources api = new Sources(new OkHttpClient.Builder().addInterceptor(chain -> {
            if (!chain.request().url().host().equals(TUR)) throw new AssertionError("Left origin");
            return new Response.Builder().request(chain.request()).code(302).protocol(Protocol.HTTP_1_1)
                    .message("Moved").header("Location", "https://example.org/")
                    .body(ResponseBody.create("", null)).build();
        }).build());
        assertThrows(IOException.class, () -> api.catalog(TUR, 1));
    }

    @Test public void missingEpisodesDoNotTurnPreviewsIntoFullEpisodes() throws Exception {
        Details result = offline.parseDetails(show(PAGE), PAGE, VIDEO + """
                <ul id="simple-episodes-list">
                  <a href="/serials/4-example/1-episode.html"><li>1 серия фрагмент</li></a>
                </ul>""");
        assertTrue(result.episodes.isEmpty());
    }

    @Test public void episodesSkipPreviewsAndRemainOrderedForAutoplay() throws Exception {
        Details details = offline.parseDetails(show(PAGE), PAGE, """
                <div class="ftext">Смотреть онлайн<p>Анонс: История семьи</p></div>
                <ul id="simple-episodes-list">
                  <a href="/serials/4-example/4-episode.html"><li>4 серия фрагмент</li></a>
                  <a href="/serials/4-example/3-episode.html"><li>3 серия</li></a>
                  <a href="/serials/4-example/1-episode.html"><li>1 серия</li></a>
                </ul>""");
        assertEquals(2, details.episodes.size());
        assertEquals(1, details.episodes.get(0).number);
        assertEquals(3, details.episodes.get(1).number);
        assertEquals(EP, details.episodes.get(1).url);
        assertEquals("История семьи", details.show.description);
    }

    @Test public void kodikUsesRealOptionsPerSeasonAndSelectsEpisodeInEmbed() throws Exception {
        String page = "https://turkishtv.cc/serialy/1-example.html";
        String embed = "https://kodikplayer.com/serial/3/example/720p";
        Details details = source(Map.of(page, """
                <div id="serial-description">Абзац</div>
                <div class="pmovie__player"><iframe src="//kodikplayer.com/serial/3/example/720p"></iframe></div>""",
                embed, """
                <div class="series-options">
                  <div class="season-1"><option value="7">7 серия</option></div>
                  <div class="season-2"><option value="2">2 серия</option></div>
                </div>""")).details(show(page));
        assertEquals("Абзац", details.show.description);
        assertEquals(2, details.episodes.size());
        Episode next = details.episodes.get(1);
        assertEquals(2, next.season);
        assertEquals(2, next.number);
        Stream stream = offline.resolve(next).get(0);
        assertTrue(stream.web);
        assertEquals(embed + "?season=2&episode=2", stream.url);
    }

    @Test public void publicHlsPrecedesWebFallbackAndHasPlayerReferer() throws Exception {
        Sources api = source(Map.of(EP, VIDEO, FRAME, """
                <script>
                    config: {"hls":"https:\\/\\/s1.militorys.net\\/series\\/index.m3u8","buffer":"160"},
                    season: 1, episode: 3,
                </script>"""));
        List<Stream> options = api.resolve(new Episode(1, 3, "", EP, Collections.emptyList()));
        assertEquals(2, options.size());
        assertFalse(options.get(0).web);
        assertEquals("https://s1.militorys.net/series/index.m3u8", options.get(0).url);
        assertEquals(FRAME, options.get(0).referer);
        assertTrue(options.get(1).web);
        assertEquals(FRAME, options.get(1).url);
        assertEquals(EP, options.get(1).referer);
    }

    @Test public void explicitVideoSourceSkipsUnrelatedIframesAndNonHttps() throws Exception {
        List<Stream> streams = offline.parseStreams(EP, """
                <iframe src="https://ads.example.org/"></iframe>
                <video><source src="http://turserial.ru/bad.mp4"><source src="/show.mp4"></video>""");
        assertEquals(1, streams.size());
        assertEquals("https://turserial.ru/show.mp4", streams.get(0).url);
        assertFalse(streams.get(0).web);
    }

    @Test public void mismatchedHlsEpisodeDoesNotPlayTheDefaultEpisode() throws Exception {
        Sources api = source(Map.of(EP, VIDEO, FRAME, """
                <script>
                   config: {"hls":"https://s1.militorys.net/wrong/index.m3u8"},
                   season: 1, episode: 1,
                </script>"""));
        List<Stream> options = api.resolve(new Episode(1, 3, "", EP, Collections.emptyList()));
        assertEquals(1, options.size());
        assertTrue(options.get(0).web);
        assertEquals(FRAME, options.get(0).url);
    }

    @Test public void ruTurkSerialSkipsNewsActorsAndSeriesPreviews() throws Exception {
        String home = "https://ruturkserial.net/";
        String cards = """
                <article><h3><a href="/actors/1-actor.html">Актёр</a></h3></article>
                <article><h3><a href="/news/9-news.html">Новости</a></h3></article>
                <article><h3><a href="/serialy/55-film.html">Море [1 - 3 серия]</a></h3></article>""";
        List<Show> catalog = offline.parseCatalog("ruturkserial.net", home, cards);
        assertEquals(1, catalog.size());
        Show show = catalog.get(0);
        assertEquals("Море", show.title);
        String html = """
                <ul class="card__meta"><li><span>Год:</span> 2023</li></ul>
                <div class="ws-lastbot">Сюжет</div>
                <script>
                RalodePlayer.init({"9":{"items":{
                  "3.":{"sname":"3 (Анонс)","lssort":"3","scode_begin":"ifr::https://armdb.org/player/55"},
                  "2.":{"sname":"2 (Тур)","lssort":"2","scode_begin":"ifr::https://armdb.org/player/54"},
                  "1.":{"sname":"1","lssort":"1","scode_begin":"ifr::https://intrdb.com/player/53"}
                }}},{"scount":3});
                </script>""";
        Details details = offline.parseDetails(show, show.url, html);
        assertEquals("2023", details.show.year);
        assertEquals("Сюжет", details.show.description);
        assertEquals(2, details.episodes.size());
        assertEquals(1, details.episodes.get(0).number);
        assertEquals("https://armdb.org/player/54", details.episodes.get(1).streams.get(0).url);
    }

    @Test public void turokTvFindsSeriesPagesAndResolvesEarlierEpisodesOnDemand() throws Exception {
        String url = "https://turoktv.com/more/";
        String first = """
                <a href="/5-more-seria-3.html"><article class="shttoppp">
                  <div class="translate_serial">Фраг (Тур)</div><div class="nmuuyyrt">3 серия</div>
                </article></a>
                <a href="/4-more-seria-2.html"><article class="shttoppp">
                  <div class="translate_serial">Оригинал</div><div class="nmuuyyrt">2 серия</div>
                </article></a>
                <div class="beerttee"><a href="/more/page/2/">2</a></div>
                <div class="rtywwrrr"><section><h2>Описание</h2>Сюжет</section></div>""";
        String ep = "https://turoktv.com/3-more-seria-1.html";
        Sources api = source(Map.of("https://turoktv.com/", """
                <article class="navodchik"><a href="/more/">
                  <img src="//img.turoktv.com/uploads/icons/more.jpg" alt="Море">
                  <h3 class="nmuuyyrt">Море</h3></a></article>""",
                url, first, url + "page/2/", """
                <a href="/3-more-seria-1.html"><article class="shttoppp">
                  <div class="nmuuyyrt">1 серия</div></article></a>""",
                ep, "<div class='playlists-ajax'></div>"));
        List<Show> catalog = api.catalog("turoktv.com", 1);
        assertEquals(1, catalog.size());
        assertEquals(url, catalog.get(0).url);
        Details details = api.details(catalog.get(0));
        assertEquals("Сюжет", details.show.description);
        assertEquals(2, details.episodes.size());
        assertEquals(1, details.episodes.get(0).number);
        assertEquals("?", details.episodes.get(0).label);
        assertEquals(2, details.episodes.get(1).number);
        Stream player = api.resolve(details.episodes.get(0)).get(0);
        assertTrue(player.web);
        assertEquals(ep, player.url);
        assertEquals(".playlists-ajax iframe[src]", offline.embedSelector(player));
        Stream embedded = offline.embedded(ep, "https://armdb.org/player/100?site=demo");
        assertNotNull(embedded);
        assertEquals(ep, embedded.referer);
        assertEquals("", offline.embedSelector(embedded));
        assertNull(offline.embedded(ep, "https://armdb.org.example.org/player/123"));
        assertNull(offline.embedded(ep, "https://armdb.org/ad.html"));
        assertNull(offline.embedded("https://other.org/page", "https://armdb.org/player/123"));
    }

    @Test public void oldEpisodePageMustConfirmNumberInLabelAndLink() throws Exception {
        String page = "https://turoktv.com/more/page/2/";
        Sources api = source(Map.of(page, """
                <a href="/5-more-seria-3.html"><article class="shttoppp">
                  <div class="nmuuyyrt">1 серия</div></article></a>
                <a href="/4-more-seria-2.html"><article class="shttoppp">
                  <div class="nmuuyyrt">2 серия</div></article></a>"""));
        assertTrue(api.resolve(new Episode(1, 1, "?", page, Collections.emptyList())).isEmpty());
    }

    @Test public void turokTvOlderEpisodeUsesTheStaticIframeDirectly() throws Exception {
        String page = "https://turoktv.com/99-example-seria-1.html";
        List<Stream> streams = offline.parseStreams(page, """
                <div class="vidoeplay"><iframe src="https://armdb.org/player/52"></iframe></div>
                <iframe src="https://ads.example.com/player/1"></iframe>""");
        assertEquals(1, streams.size());
        assertTrue(streams.get(0).web);
        assertEquals("https://armdb.org/player/52", streams.get(0).url);
        assertEquals(page, streams.get(0).referer);
        assertEquals("", offline.embedSelector(streams.get(0)));
    }

    @Test public void lazyVideoAndSourceElementsRetainAllowedNativeAndWebOptions() throws Exception {
        List<Stream> streams = offline.parseStreams(EP, """
                <iframe data-src="https://kodikplayer.com/serial/1/example/720p"></iframe>
                <video data-src="https://cdn.turserial.ru/master.m3u8">
                  <source data-src="/show.mp4" label="HD">
                  <source src="/show.mp4">
                  <source data-src="https://other.example/foreign.mp4">
                </video>""");
        assertEquals(3, streams.size());
        assertTrue(streams.stream().anyMatch(s -> s.web && s.url.startsWith("https://kodikplayer.com/")));
        assertTrue(streams.stream().anyMatch(s -> !s.web && s.url.endsWith("master.m3u8")));
        assertTrue(streams.stream().anyMatch(s -> !s.web && s.url.endsWith("show.mp4") && s.label.equals("HD")));
    }

    @Test public void aSinglePlayerWithoutEpisodeLinksUsesTheAvailableHlsOnlyOnce() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Sources api = source(Map.of(PAGE, VIDEO + VIDEO, FRAME, """
                <script>
                config: {"hls":"https://s1.militorys.net/example.m3u8"},
                season: 1, episode: 3,
                </script>"""), calls);
        Details details = api.details(show(PAGE));
        assertEquals(1, details.episodes.size());
        assertEquals(1, calls.get()); // No temporary playback links in the stored session.
        List<Stream> options = api.resolve(details.episodes.get(0));
        assertEquals(2, options.size());
        assertEquals("https://s1.militorys.net/example.m3u8", options.get(0).url);
        assertEquals(FRAME, options.get(1).url);
        assertEquals(2, calls.get());
    }

    @Test public void fallbackAfterFailedPlayerLookupDoesNotWaitTwice() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Sources api = source(Map.of(PAGE, VIDEO + VIDEO, FRAME, "<title>Player offline</title>"), calls);
        Episode episode = api.details(show(PAGE)).episodes.get(0);
        List<Stream> options = api.resolve(episode);
        assertEquals(2, calls.get());
        assertEquals(1, options.size());
        assertTrue(options.get(0).web);
    }

    @Test public void placeholderDataSrcCannotMaskAnExplicitVideoSrc() throws Exception {
        List<Stream> streams = offline.parseStreams(EP,
                "<video data-src='placeholder.svg' src='/movie.mp4'></video>");
        assertEquals(1, streams.size());
        assertEquals("https://turserial.ru/movie.mp4", streams.get(0).url);
    }

    @Test public void turokTvPublishedPlayerQualitiesKeepOriginalIframeAsFallback() throws Exception {
        String page = "https://turoktv.com/123-example-seria-75.html";
        String frame = "https://armdb.org/player/123";
        String html = """
                <script>
                const sources = [{"file":"https://hls.armdb.org/episode/1080p.m3u8","label":"1080p"},
                    {"file":"https://hls.armdb.org/episode/480p.m3u8","label":"480p"},
                    {"file":"https://hls.armdb.org/episode/480p.m3u8","label":"480p"}];
                </script>""";
        Sources api = source(Map.of(page, "<div class='vidoeplay'><iframe src='" + frame + "'></iframe></div>",
                frame, html));
        List<Stream> streams = api.resolve(new Episode(1, 75, "", page, Collections.emptyList()));
        assertEquals(3, streams.size());
        assertEquals("1080p", streams.get(0).label);
        assertEquals(frame, streams.get(0).referer);
        assertFalse(streams.get(1).web);
        assertTrue(streams.get(2).web);
        assertEquals(page, streams.get(2).referer);
        assertEquals(frame, streams.get(2).url);
    }

    @Test public void explicitAdaptiveSetupPrecedesFixedQualitiesAndOriginalEmbed() {
        String page = "https://turoktv.com/123-example-seria-75.html";
        String frame = "https://armdb.org/player/123";
        String html = """
                <script>
                const sources = [{"file":"https://hls.armdb.org/episode/480p.m3u8","label":"480p"},
                    {"file":"https://hls.armdb.org/episode/720p.m3u8","label":"720p"}];
                """ + ARM_SETUP + "</script>";
        AtomicInteger requests = new AtomicInteger();
        List<Stream> streams = source(Map.of(frame, html), requests).resolveEmbed(offline.embedded(page, frame));
        assertEquals(1, requests.get());
        assertEquals(4, streams.size());
        assertEquals("https://hls.armdb.org/episode/p.m3u8", streams.get(0).url);
        assertFalse(streams.get(0).web);
        assertEquals("", streams.get(0).label);
        assertEquals(frame, streams.get(0).referer);
        assertEquals("480p", streams.get(1).label);
        assertEquals("720p", streams.get(2).label);
        assertTrue(streams.get(3).web);
        assertEquals(frame, streams.get(3).url);
    }

    @Test public void neverGuessAdaptivePlaybackFromUnrelatedOrIncompleteSetup() {
        String frame = "https://armdb.org/player/123";
        Stream embed = offline.embedded("https://turoktv.com/123-example-seria-75.html", frame);
        String first = "{\"file\":\"https://hls.armdb.org/episode/480p.m3u8\"}";
        String second = "{\"file\":\"https://hls.armdb.org/episode/720p.m3u8\"}";
        String pair = first + "," + second;
        for (String setup : List.of(first + "];" + ARM_SETUP,
                pair + "];" + ARM_SETUP.replace("file:temp", "file:other"),
                pair + "];" + ARM_SETUP.replace("p.m3u8", "different.m3u8"),
                pair + "];</script><script>" + ARM_SETUP,
                pair.replace("480p.m3u8", "480p.m3u8?sig=example") + "];" + ARM_SETUP,
                pair.replace("480p.m3u8", "480p.mp4") + "];" + ARM_SETUP,
                first.replace("hls.armdb.org", "unrelated.example") + "," + second + "];" + ARM_SETUP)) {
            String html = "<script>const sources = [" + setup + "</script>";
            List<Stream> options = source(Map.of(frame, html)).resolveEmbed(embed);
            assertFalse(options.stream().anyMatch(s -> s.url.endsWith("/p.m3u8")));
            assertEquals(frame, options.get(options.size() - 1).url);
        }
    }

    @Test public void dynamicEmbedRestrictsPublishedSourcesAndDoesNotCacheThePlaylist() {
        String page = "https://turoktv.com/123-example-seria-75.html";
        String frame = "https://intrdb.com/player/234";
        String html = """
                <script>
                const sources = [{"file":"http://hls.intrdb.com/a.m3u8"},
                    {"file":"https://hls.intrdb.com.evil.org/b.m3u8"},
                    {"file":"https://hls.intrdb.com/path/script.js"},
                    {"file":"https://hls.intrdb.com/path/episode.m3u8?quality=high","label":"720p"}];
                </script>""";
        Sources api = new Sources(new OkHttpClient.Builder().addInterceptor(chain -> {
            assertTrue(chain.request().cacheControl().noStore());
            assertTrue(chain.request().cacheControl().noCache());
            assertEquals(frame, chain.request().url().toString());
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(html, null)).build();
        }).build());
        List<Stream> streams = api.resolveEmbed(offline.embedded(page, frame));
        assertEquals(2, streams.size());
        assertEquals("https://hls.intrdb.com/path/episode.m3u8?quality=high", streams.get(0).url);
        assertEquals(frame, streams.get(1).url);
    }

    @Test public void embeddedPlayerStillWorksIfPublishedSourcesAreAbsentOrMalformed() {
        String page = "https://turoktv.com/123-example-seria-75.html";
        String frame = "https://armdb.org/player/555";
        for (String body : List.of("<script>const sources = [</script>",
                "<script>const sources = getPlayerData();</script>", "<div id='cf-error-details'></div>")) {
            Sources api = source(Map.of(frame, body));
            List<Stream> streams = api.resolveEmbed(offline.embedded(page, frame));
            assertEquals(1, streams.size());
            assertTrue(streams.get(0).web);
            assertEquals(frame, streams.get(0).url);
        }
    }

    @Test public void ruTurkSerialResolvesOnlyTheChosenEpisodeAndDeduplicatesEmbeds() throws Exception {
        String url = "https://ruturkserial.net/serialy/1-show.html";
        String frame = "https://armdb.org/player/42";
        AtomicInteger calls = new AtomicInteger();
        Sources api = source(Map.of(url, """
                <script>
                RalodePlayer.init({"9":{"items":{
                    "1":{"lssort":"1","scode_begin":"ifr::https://armdb.org/player/41"},
                    "2":{"lssort":"2","scode_begin":"ifr::https://armdb.org/player/42"},
                    "3":{"lssort":"2","scode_begin":"ifr::https://armdb.org/player/42"}
                }}},{"scount":2});
                </script>""", frame, """
                <script>const sources = [{"file":"https://hls.armdb.org/episode-2.m3u8"}];</script>"""), calls);
        Details details = api.details(show(url));
        assertEquals(1, calls.get());
        List<Stream> streams = api.resolve(details.episodes.get(1));
        assertEquals(2, calls.get());
        assertEquals(2, streams.size());
        assertEquals("https://hls.armdb.org/episode-2.m3u8", streams.get(0).url);
        assertEquals(frame, streams.get(1).url);
    }
}
