package app.turkcinema;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import app.turkcinema.PlayerRecovery.Link;

/** Observe the default route only while the catalogue or player is visible, including network handovers. */
final class PlayerConnection {
    private final ConnectivityManager service;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable changed;
    private ConnectivityManager.NetworkCallback callback;

    PlayerConnection(Context context, Runnable changed) {
        service = context.getSystemService(ConnectivityManager.class);
        this.changed = changed;
    }

    Link link() {
        return read(service, Link.ONLINE);
    }

    /** A present but unvalidated route may still reach the provider on a TV box. */
    static Link read(ConnectivityManager service, Link unknown) {
        if (service == null) return unknown;
        try {
            Network network = service.getActiveNetwork();
            if (network == null) return Link.OFFLINE;
            NetworkCapabilities caps = service.getNetworkCapabilities(network);
            if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL))
                return Link.OFFLINE;
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    ? Link.ONLINE : Link.UNVERIFIED;
        } catch (SecurityException unavailable) {
            return unknown;
        }
    }

    void start() {
        if (service == null || callback != null) return;
        callback = new ConnectivityManager.NetworkCallback() {
            private void schedule() {
                if (callback != this) return;
                // Avoid synchronous queries in the callback and allow Wi-Fi/Ethernet transitions.
                main.removeCallbacks(changed);
                main.postDelayed(changed, 800);
            }
            @Override public void onLost(Network network) { schedule(); }
            @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) { schedule(); }
        };
        try {
            service.registerDefaultNetworkCallback(callback, main);
        } catch (RuntimeException unsupported) {
            callback = null;
            main.postDelayed(poll, 3000);
        }
    }

    // Firmware can reject callback registration. Use a slow foreground-only check in that case.
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            main.postDelayed(this, 3000);
            changed.run();
        }
    };

    void stop() {
        main.removeCallbacksAndMessages(null);
        if (callback == null) return;
        try { service.unregisterNetworkCallback(callback); }
        catch (RuntimeException ignored) { /* Service was already disconnected. */ }
        callback = null;
    }
}
