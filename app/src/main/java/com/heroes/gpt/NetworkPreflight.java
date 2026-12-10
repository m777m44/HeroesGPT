package com.heroes.gpt;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Pre-flight check run before a relay starts: is the device online at all, and
 * which provider host names resolve?
 *
 * The check is advisory. It only reports "offline" when Android has no active
 * network AND no provider host resolves, and it never blacklists hosts when
 * every lookup fails (that is a device problem, not a provider problem).
 */
final class NetworkPreflight {
    private static final long CACHE_MS = 20_000L;
    private static final long DNS_WAIT_MS = 2_500L;
    private static final int MAX_HOSTS = 12;

    static final class Report {
        boolean offline;
        int resolved;
        int failed;
        int pending;
    }

    private static volatile long lastHealthyAt;

    private NetworkPreflight() {}

    /** Forget the cached healthy result, e.g. after a relay failed on every provider. */
    static void invalidate() { lastHealthyAt = 0L; }

    static Report check(Context ctx, Collection<String> hosts, RelayHealth health) {
        Report report = new Report();
        long now = SystemClock.elapsedRealtime();
        long healthyAt = lastHealthyAt;
        if (healthyAt != 0L && now - healthyAt < CACHE_MS) return report;

        Set<String> unique = new LinkedHashSet<>();
        if (hosts != null) {
            for (String host : hosts) {
                if (host == null || host.trim().isEmpty()) continue;
                unique.add(host.trim());
                if (unique.size() >= MAX_HOSTS) break;
            }
        }
        if (unique.isEmpty()) return report;

        final List<String> targets = new ArrayList<>(unique);
        final ConcurrentHashMap<String, Boolean> outcome = new ConcurrentHashMap<>();
        final CountDownLatch latch = new CountDownLatch(targets.size());
        for (final String host : targets) {
            Thread lookup = new Thread(() -> {
                try {
                    InetAddress.getAllByName(host);
                    outcome.put(host, Boolean.TRUE);
                } catch (UnknownHostException unknown) {
                    outcome.put(host, Boolean.FALSE);
                } catch (Throwable ignored) {
                    // Unknown state: neither resolved nor definitely failed.
                } finally {
                    latch.countDown();
                }
            }, "heroes-preflight-dns");
            lookup.setDaemon(true);
            lookup.start();
        }
        try {
            latch.await(DNS_WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return report;
        }

        List<String> failedHosts = new ArrayList<>();
        for (String host : targets) {
            Boolean ok = outcome.get(host);
            if (ok == null) {
                report.pending++;
            } else if (ok) {
                report.resolved++;
                health.clear(host);
            } else {
                report.failed++;
                failedHosts.add(host);
            }
        }
        if (report.resolved > 0) {
            // DNS works in general, so a failed lookup is specific to that provider.
            for (String host : failedHosts) health.block(host, RelayHealth.DNS_BLOCK_MS);
            lastHealthyAt = now;
        } else if (report.failed > 0 && report.pending == 0 && !hasActiveNetwork(ctx)) {
            report.offline = true;
        }
        return report;
    }

    /** Unknown states count as "online" so the check can never block a working device. */
    private static boolean hasActiveNetwork(Context ctx) {
        try {
            if (ctx == null) return true;
            ConnectivityManager cm =
                    (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network network = cm.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Throwable unknown) {
            return true;
        }
    }
}
