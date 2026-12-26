package app.turkcinema;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import app.turkcinema.Models.Stream;
import app.turkcinema.sources.Sources;

/** The embed is a separate, fullscreen player. No browser chrome or JavaScript-to-Java bridge. */
final class PlayerWeb {
    interface Listener {
        void found(Stream frame);
        void loaded();
        void ad();
        void nested();
        boolean direct(Stream media);
        void failed();
        void video(long time, long duration, boolean playing, boolean ended);
    }

    private final WebView view;
    private final Listener listener;
    private final Stream frame;
    private final String pageUrl, frameQuery;
    private static final String LOCAL_PLAYER = "https://player.turkcinema.invalid/";
    private static final byte[] EMPTY_VAST = "<VAST version=\"3.0\"></VAST>".getBytes(StandardCharsets.UTF_8);
    private final boolean filter;
    private volatile boolean blocked;
    private boolean closed, checking, visible, inAd, passKeys;
    private int startPolls;
    private final PlayerWebState state;
    private boolean start, started;

    @SuppressLint("SetJavaScriptEnabled")
    PlayerWeb(Context context, ViewGroup container, Stream stream, long position,
              boolean play, boolean filter, Listener listener) {
        this.listener = listener;
        frame = stream;
        this.filter = filter;
        pageUrl = stream.web ? stream.url : LOCAL_PLAYER;
        String selector = Sources.embedSelector(stream);
        frameQuery = selector.isEmpty() ? null : PlayerFrames.query(selector);
        state = new PlayerWebState(position);
        start = play;
        view = new WebView(context);
        view.setBackgroundColor(Color.BLACK);
        WebSettings settings = view.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSafeBrowsingEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(true); // No WebChromeClient to accept pop-ups.
        settings.setGeolocationEnabled(false);
        settings.setMediaPlaybackRequiresUserGesture(resolving());
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptEnabled(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false);
        view.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView webView, WebResourceRequest req) {
                String url = req.getUrl().toString();
                return req.isForMainFrame() ? !PlayerRules.allowsNavigation(pageUrl, url)
                        : !PlayerRules.https(url);
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest req) {
                if (!filter || req.isForMainFrame() || !"GET".equals(req.getMethod())
                        || !AdFilter.block(req.getUrl().toString())) return null;
                // This callback runs off the UI thread. Never fetch or log the matched URL.
                blocked = true;
                Map<String, String> headers = new HashMap<>();
                headers.put("Access-Control-Allow-Origin", "*");
                headers.put("Cache-Control", "no-store");
                return new WebResourceResponse("application/xml", "UTF-8", 200, "OK", headers,
                        new ByteArrayInputStream(EMPTY_VAST));
            }

            @Override public void onPageCommitVisible(WebView webView, String url) {
                if (PlayerRules.allowsNavigation(pageUrl, url)) showPlayer();
            }

            @Override public void onPageFinished(WebView webView, String url) {
                if (closed) return;
                if (!PlayerRules.allowsNavigation(pageUrl, url)) {
                    listener.failed();
                    return;
                }
                showPlayer();
                poll();
            }

            @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError e) {
                if (!closed && r.isForMainFrame()) listener.failed();
            }

            @Override public void onReceivedHttpError(WebView w, WebResourceRequest r, WebResourceResponse e) {
                if (!closed && r.isForMainFrame()) listener.failed();
            }

            @Override public boolean onRenderProcessGone(WebView webView, RenderProcessGoneDetail detail) {
                if (!closed) listener.failed();
                return true;
            }
        });
        if (resolving()) {
            view.setAlpha(0f);
            view.setFocusable(false);
            view.setImportantForAccessibility(WebView.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        container.addView(view);
        if (!resolving()) view.requestFocus();
        if (!stream.web) {
            String html = "<body style='margin:0;background:black'><video controls playsinline "
                    + "style='width:100%;height:100%' src=\"" + TextUtils.htmlEncode(stream.url)
                    + "\"></video></body>";
            view.loadDataWithBaseURL(LOCAL_PLAYER, html, "text/html", "UTF-8", LOCAL_PLAYER);
        } else if (PlayerRules.https(stream.referer)) {
            view.loadUrl(stream.url, Collections.singletonMap("Referer", stream.referer));
        } else {
            view.loadUrl(stream.url);
        }
    }

    boolean resolving() { return frameQuery != null; }

    boolean blockedRequest() { return blocked; }

    private void showPlayer() {
        if (closed || visible || resolving()) return;
        visible = true;
        listener.loaded();
    }

    // A nested cross-origin player still needs the original key events.
    boolean requestPlay() {
        if (passKeys) return false;
        start = true;
        startPolls = 0;
        poll();
        return true;
    }

    void poll() {
        if (checking || closed || !PlayerRules.allowsNavigation(pageUrl, view.getUrl())) return;
        if (resolving()) {
            checking = true;
            view.evaluateJavascript(frameQuery, result -> {
                checking = false;
                if (closed) return;
                Stream frame = PlayerFrames.select(result, url -> Sources.embedded(pageUrl, url));
                if (frame != null && frame.web && Sources.embedSelector(frame).isEmpty()) {
                    listener.found(frame);
                }
            });
            return;
        }
        checking = true;
        boolean tryStart = start && !started && startPolls < 24 && startPolls % 6 == 0;
        if (startPolls < 24) startPolls++;
        view.evaluateJavascript(PlayerWebScript.snapshot(filter, tryStart), result -> {
            checking = false;
            if (closed) return;
            PlayerWebState.Result event = state.read(result);
            boolean wasAd = inAd;
            inAd = event == PlayerWebState.Result.AD;
            passKeys = event == PlayerWebState.Result.NESTED || event == PlayerWebState.Result.POSTER;
            if (passKeys || inAd) showPlayer();
            switch (event) {
                case NESTED -> { listener.nested(); return; }
                case POSTER, WAIT -> { return; }
                case AD -> {
                    if (!wasAd) listener.ad();
                    startPolls = 0;
                    return;
                }
                case ERROR -> { listener.failed(); return; }
                case SEEK -> { seek(state.position); setPlaying(start); return; }
                case SAMPLE -> {
                    if (!started && state.duration > 120_000 && !state.media.isEmpty()) {
                        Stream direct = Sources.visibleMedia(frame, state.media);
                        if (direct != null && listener.direct(direct)) return;
                    }
                    if (!started && !state.started(start)) {
                        // Metadata alone does not confirm that play() succeeded.
                        if (!start || startPolls % 6 == 1) setPlaying(start);
                        return;
                    }
                    started = true;
                    listener.video(state.position, state.duration, state.playing, state.ended);
                }
            }
        });
    }

    void setPlaying(boolean play) {
        start = play;
        if (!closed && !resolving()) {
            view.evaluateJavascript(PlayerWebScript.video(play ? "v.play();" : "v.pause();"), null);
        }
    }

    void seek(long position) {
        if (!closed) view.evaluateJavascript(PlayerWebScript.video("v.currentTime=" + position + "/1000;"), null);
    }

    void resize(int size) {
        String mode = size == 0 ? "contain" : size == 1 ? "cover" : "fill";
        if (!closed) view.evaluateJavascript(PlayerWebScript.video("v.style.objectFit='" + mode + "';"), null);
    }

    void key(KeyEvent event) {
        if (!closed) view.dispatchKeyEvent(event);
    }

    void release() {
        if (closed) return;
        closed = true;
        ((ViewGroup) view.getParent()).removeView(view);
        view.destroy();
    }
}
