package app.turkcinema;

import android.os.SystemClock;
import android.view.MotionEvent;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;

import app.turkcinema.Models.Stream;
import app.turkcinema.sources.KodikEmbed;

/** The original cross-origin player has a pointer-only start button. Map one user OK to it. */
final class KodikPlayer {
    private final KodikEmbed embed;
    private final WebView view;
    private final PlayerWeb.Listener listener;
    private final String prepare;
    private boolean checking, ready, closed, offered, pendingPlay;
    private volatile boolean requested;

    KodikPlayer(KodikEmbed embed, WebView view, PlayerWeb.Listener listener) {
        this.embed = embed;
        this.view = view;
        this.listener = listener;
        prepare = embed.prepare();
    }

    void poll() {
        if (closed || ready || checking) return;
        checking = true;
        view.evaluateJavascript(prepare, result -> {
            checking = false;
            if (closed || !"true".equals(result)) return;
            ready = true;
            view.setAlpha(1f);
            listener.loaded();
            // A cross-origin video cannot report time through the parent page's ordinary DOM.
            listener.nested();
            if (pendingPlay) requestPlay();
        });
    }

    boolean requestPlay() {
        if (closed) return true;
        if (!ready) {
            pendingPlay = true;
            return true;
        }
        if (requested) return false;
        pendingPlay = false;
        requested = true;
        long time = SystemClock.uptimeMillis();
        touch(time, MotionEvent.ACTION_DOWN);
        touch(time, MotionEvent.ACTION_UP);
        return true;
    }

    boolean startedByUser() { return requested; }

    private void touch(long downTime, int action) {
        MotionEvent event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action,
                view.getWidth() / 2f, view.getHeight() / 2f, 0);
        try { view.dispatchTouchEvent(event); }
        finally { event.recycle(); }
    }

    /** Called by the WebView network thread. No cookies, headers or URLs are saved. */
    void observe(WebResourceRequest request) {
        String name = request.getUrl().getLastPathSegment();
        if (!requested || name == null || !name.endsWith(".m3u8")) return;
        String source = request.getRequestHeaders().get("Origin");
        if (source == null) source = request.getRequestHeaders().get("Referer");
        Stream media = embed.media(request.getUrl().toString(), source);
        if (media != null) view.post(() -> {
            if (closed || offered) return;
            offered = true;
            listener.direct(media);
        });
    }

    void close() { closed = true; }
}
