package app.turkcinema.sources;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;

import org.junit.Test;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.Assert.*;

public class SourcesTest {
    private static final String TUR = "turserial.ru";
    private static final String PAGE = "https://turserial.ru/serials/4-example.html";
    private static final String EP = "https://turserial.ru/serials/4-example/3-episode.html";
    private static final String FRAME = "https://militorys.net/tag/12?season=1&ser=3";
    private static final String VIDEO = "<div class='video-box'><iframe src='" + FRAME + "'></iframe></div>";

    /** Replaces the network only. Parsing, URL validation and request construction run as in the app. */
    private static Sources source(Map<String, String> pages) {
        return new Sources(new OkHttpClient.Builder().addInterceptor(chain -> {
            String url = chain.request().url().toString();
            String page = pages.get(url);
            if (page == null) throw new AssertionError("Unexpected request " + url);
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(page,
                            MediaType.get("text/html; charset=utf-8"))).build();
        }).build());
    }

    private final Sources offline = source(Collections.emptyMap());

    private static Show show(String url) {
        return new Show(HttpUrl.get(url).host(), url, "Название", "", "", "", "");
    }

    @Test public void pageTwoUsesCatalogPathAndSiteSpecificSearchFields() throws Exception {
        assertEquals("https://turserial.ru/tureckie-serialy-online/page/2/", Sources.catalogUrl(TUR, 2));
        HttpUrl a = HttpUrl.get(Sources.searchUrl(TUR, "Море & я", 2));
        assertEquals("Море & я", a.queryParameter("story"));
        assertEquals("2", a.queryParameter("from_page"));
        HttpUrl b = HttpUrl.get(Sources.searchUrl("hd.turkserial.pro", "я", 2));
        assertEquals("2", b.queryParameter("search_start"));
        assertEquals("13", b.queryParameter("result_from"));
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
        Show result = source(Map.of(Sources.searchUrl(domain, "Море", 1), html))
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
        Sources api = source(Map.of(Sources.searchUrl(domain, "землей", 1), html));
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
        assertEquals(".playlists-ajax iframe[src]", Sources.embedSelector(player));
        Stream embedded = Sources.embedded(ep, "https://armdb.org/player/100?site=demo");
        assertNotNull(embedded);
        assertEquals(ep, embedded.referer);
        assertEquals("", Sources.embedSelector(embedded));
        assertNull(Sources.embedded(ep, "https://armdb.org.example.org/player/123"));
        assertNull(Sources.embedded(ep, "https://armdb.org/ad.html"));
        assertNull(Sources.embedded("https://other.org/page", "https://armdb.org/player/123"));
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
        assertEquals("", Sources.embedSelector(streams.get(0)));
    }
}
