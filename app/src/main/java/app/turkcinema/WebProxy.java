package app.turkcinema;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** One process-wide WebView proxy. All transitions and callbacks run on the main thread. */
@MainThread
final class WebProxy {
    private enum State { INITIAL, APPLYING, READY, BLOCKED }

    private static final long TIMEOUT_MS = 10_000;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor executor = main::post;
    private final List<Consumer<Boolean>> pending = new ArrayList<>();
    private final Runnable timeout = () -> settle(false);
    private State state = State.INITIAL;
    private String requested;
    private int revision, inFlight;
    private boolean mayHaveOverride;

    boolean supported() {
        try {
            return WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    boolean ready() { return state == State.READY; }

    /** False means unavailable now, with no callback. Otherwise report the outcome once. */
    boolean whenReady(Consumer<Boolean> callback) {
        if (ready()) callback.accept(true);
        else if (state == State.APPLYING) pending.add(callback);
        else return false;
        return true;
    }

    void apply(ProxySettings settings) {
        String next = settings.enabled() ? Objects.toString(settings.webRule(), "") : null;
        if (Objects.equals(requested, next) && (ready() || state == State.APPLYING)) return;
        List<Consumer<Boolean>> previous = drain();
        requested = next;
        revision++;
        // A timed-out operation can still complete later. Never run two overrides concurrently.
        if (inFlight == 0) start();
        for (Consumer<Boolean> callback : previous) callback.accept(false);
    }

    private void start() {
        // Older TV WebViews need no support or initialization while the setting is off.
        if (requested == null && !mayHaveOverride) {
            settle(true);
            return;
        }
        state = State.APPLYING;
        int request = revision;
        inFlight = request;
        boolean enable = requested != null;
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                applyOverride(ProxyController.getInstance(), request, enable);
            } else {
                complete(request, enable, false);
            }
        } catch (RuntimeException | LinkageError unavailable) {
            complete(request, enable, false);
        }
    }

    private void applyOverride(ProxyController controller, int request, boolean enable) {
        Runnable applied = () -> complete(request, enable, true);
        main.postDelayed(timeout, TIMEOUT_MS);
        if (enable) {
            // No DIRECT rule and no implicit localhost or link-local bypass.
            ProxyConfig config = new ProxyConfig.Builder().addProxyRule(requested)
                    .removeImplicitRules().build();
            mayHaveOverride = true;
            controller.setProxyOverride(config, executor, applied);
        } else {
            controller.clearProxyOverride(executor, applied);
        }
    }

    private void complete(int request, boolean enabled, boolean success) {
        if (request != inFlight) return;
        main.removeCallbacks(timeout);
        inFlight = 0;
        if (success) mayHaveOverride = enabled;
        if (revision != request) start();
        else settle(success);
    }

    private void settle(boolean success) {
        state = success ? State.READY : State.BLOCKED;
        int current = revision;
        for (Consumer<Boolean> callback : drain()) callback.accept(success && current == revision);
    }

    private List<Consumer<Boolean>> drain() {
        List<Consumer<Boolean>> callbacks = new ArrayList<>(pending);
        pending.clear();
        return callbacks;
    }
}
