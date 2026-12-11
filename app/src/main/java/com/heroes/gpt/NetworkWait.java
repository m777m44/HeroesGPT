package com.heroes.gpt;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.SystemClock;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * v32: instead of failing a task because the phone is offline, wait until the connection is back.
 *
 * "Offline" is only decided when Android reports no network with internet access AND a provider
 * host cannot be resolved by any resolver, so a phone whose connectivity report is wrong (some
 * VPNs) is never held back. The wait ends when the network returns, when the user stops the
 * task, or after {@link #MAX_WAIT_MS}.
 */
final class NetworkWait {
    /** Longest wait for the connection before the task reports "offline". */
    static final long MAX_WAIT_MS = 2 * 60 * 60_000L;
    private static final long POLL_MS = 500L;
    private static final long PROBE_EVERY_MS = 15_000L;
    private static final long TICK_EVERY_MS = 5_000L;
    /** After the network is reported, DNS needs a moment. */
    private static final long SETTLE_MS = 1_500L;

    interface Listener { void waiting(long waitedMs); }

    private NetworkWait() { }

    /** True when the phone is certainly offline: no network and the host cannot be found. */
    static boolean offline(Context ctx, String probeHost) {
        if (NetworkPreflight.hasActiveNetwork(ctx)) return false;
        if (probeHost == null || probeHost.isEmpty()) return true;
        try {
            return !DnsFallback.resolves(probeHost);
        } catch (Throwable unknown) {
            return false;
        }
    }

    /**
     * Blocks until the phone is online again.
     *
     * @return true when the connection is back; false when stopped or the limit passed
     */
    static boolean await(Context ctx, String probeHost, BooleanSupplier cancelled, long maxMs, Listener listener) {
        final AtomicBoolean available = new AtomicBoolean(false);
        ConnectivityManager cm = null;
        ConnectivityManager.NetworkCallback callback = null;
        try {
            cm = (ConnectivityManager) ctx.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                callback = new ConnectivityManager.NetworkCallback() {
                    @Override public void onAvailable(Network network) { available.set(true); }
                };
                cm.registerDefaultNetworkCallback(callback);
            }
        } catch (Throwable ignored) {
            callback = null;
        }
        final long startedAt = SystemClock.elapsedRealtime();
        long lastProbe = startedAt;
        long lastTick = 0L;
        try {
            while (true) {
                if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) return false;
                long now = SystemClock.elapsedRealtime();
                long waited = now - startedAt;
                if (available.get() || NetworkPreflight.hasActiveNetwork(ctx)) {
                    if (!sleep(SETTLE_MS, cancelled)) return false;
                    return true;
                }
                if (probeHost != null && !probeHost.isEmpty() && now - lastProbe >= PROBE_EVERY_MS) {
                    lastProbe = now;
                    // The connectivity report can be wrong; a name that resolves settles it.
                    try {
                        if (DnsFallback.resolves(probeHost)) return true;
                    } catch (Throwable ignored) { }
                }
                if (waited >= maxMs) return false;
                if (listener != null && (lastTick == 0L || now - lastTick >= TICK_EVERY_MS)) {
                    lastTick = now;
                    try { listener.waiting(waited); } catch (Throwable ignored) { }
                }
                if (!sleep(POLL_MS, cancelled)) return false;
            }
        } finally {
            if (cm != null && callback != null) {
                try { cm.unregisterNetworkCallback(callback); } catch (Throwable ignored) { }
            }
        }
    }

    /** @return false when the wait was stopped */
    static boolean sleep(long ms, BooleanSupplier cancelled) {
        long left = ms;
        while (left > 0) {
            if (cancelled.getAsBoolean()) return false;
            long slice = Math.min(200L, left);
            try {
                Thread.sleep(slice);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            }
            left -= slice;
        }
        return !cancelled.getAsBoolean();
    }
}
