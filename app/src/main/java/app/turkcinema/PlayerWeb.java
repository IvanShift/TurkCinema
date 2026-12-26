package app.turkcinema;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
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

import org.json.JSONArray;
import org.json.JSONException;

import java.util.Collections;

import app.turkcinema.Models.Stream;
import app.turkcinema.sources.Sources;

/** The embed is a separate, fullscreen player. No browser chrome or JavaScript-to-Java bridge. */
final class PlayerWeb {
    interface Listener {
        void found(Stream frame);
        void loaded();
        void failed();
        void video(long time, long duration, boolean playing, boolean ended);
    }

    private final WebView view;
    private final Listener listener;
    private final String pageUrl, frameQuery;
    private boolean closed, checking;
    private long resume;
    private boolean start;

    @SuppressLint("SetJavaScriptEnabled")
    PlayerWeb(Context context, ViewGroup container, Stream stream, long position,
              boolean play, Listener listener) {
        this.listener = listener;
        pageUrl = stream.url;
        String selector = Sources.embedSelector(stream);
        frameQuery = selector.isEmpty() ? null : PlayerFrames.query(selector);
        resume = position;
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
                return req.isForMainFrame() ? !PlayerRules.allowsNavigation(stream.url, url)
                        : !PlayerRules.https(url);
            }

            @Override public void onPageFinished(WebView webView, String url) {
                if (closed) return;
                if (!PlayerRules.allowsNavigation(stream.url, url)) {
                    listener.failed();
                    return;
                }
                if (!resolving()) listener.loaded();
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
        if (PlayerRules.https(stream.referer)) {
            view.loadUrl(stream.url, Collections.singletonMap("Referer", stream.referer));
        } else {
            view.loadUrl(stream.url);
        }
    }

    boolean resolving() { return frameQuery != null; }

    // Only the ordinary HTMLMediaElement in the embed document is accessible.
    // A cross-origin nested player keeps its own keyboard handling.
    private static String script(String action) {
        return "(function(){var v=document.querySelector('video');if(!v)return null;"
                + action + "})()";
    }

    void poll() {
        if (checking || closed) return;
        if (resolving()) {
            if (!PlayerRules.allowsNavigation(pageUrl, view.getUrl())) return;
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
        view.evaluateJavascript(script("if(!v.readyState)return null;"
                + "return [v.currentTime,v.duration,!v.paused,v.ended];"), result -> {
            checking = false;
            if (closed || result == null || !result.startsWith("[") || result.length() > 160) return;
            try {
                JSONArray data = new JSONArray(result);
                double t = data.getDouble(0), d = data.optDouble(1, 0);
                if (!Double.isFinite(t) || t < 0 || t > 86400 || d < 0 || d > 86400) return;
                boolean playing = data.getBoolean(2), ended = data.getBoolean(3);
                if (resume >= 0) {
                    if (resume > 0 && resume < d * 1000) {
                        t = resume / 1000d;
                        seek(resume);
                    }
                    resume = -1;
                    setPlaying(start);
                    playing = start;
                }
                listener.video((long) (t * 1000), (long) (d * 1000), playing, ended);
            } catch (JSONException ignored) {
                // No accessible HTML5 video. The embed receives remote key events directly.
            }
        });
    }

    void setPlaying(boolean play) {
        start = play;
        if (!closed) view.evaluateJavascript(script(play ? "v.play();" : "v.pause();"), null);
    }

    void seek(long position) {
        if (!closed) view.evaluateJavascript(script("v.currentTime=" + position + "/1000;"), null);
    }

    void resize(int size) {
        String mode = size == 0 ? "contain" : size == 1 ? "cover" : "fill";
        if (!closed) view.evaluateJavascript(script("v.style.objectFit='" + mode + "';"), null);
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
