package com.heroes.gpt;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * v32: a second way to find a server's address when the phone's own DNS cannot.
 *
 * The phone's resolver is always asked first. Only when it fails (or stays silent for
 * {@link #SYSTEM_WAIT_MS}) are the public resolvers of Cloudflare (1.1.1.1, 1.0.0.1) and Google
 * (8.8.8.8, 8.8.4.4) asked: first over HTTPS on port 443, which passes most networks that
 * tamper with DNS, then with a plain DNS packet on port 53.
 *
 * An address found this way is only a hint where to connect: {@link NetRoute} still checks the
 * server's certificate against the real host name, so a wrong answer cannot impersonate a server.
 * Pure Java (no Android) so it is covered by JVM tests.
 */
final class DnsFallback {

    /** How long the phone's resolver may stay silent before the public resolvers are asked. */
    static long SYSTEM_WAIT_MS = 4_000L;
    /** A working system answer is trusted for this long without asking again. */
    static final long SYSTEM_OK_MS = 60_000L;
    /** A fallback answer is reused for this long. */
    static final long FALLBACK_TTL_MS = 5 * 60_000L;
    /** A host nobody could resolve is not asked about again for this long. */
    static final long NEGATIVE_MS = 8_000L;
    static int TIMEOUT_MS = 3_000;
    /** When no public resolver could be reached at all, they are left alone for this long. */
    static final long PUBLIC_DOWN_MS = 30_000L;
    private static volatile long publicDownUntil;

    /**
     * Set by the app: true on a thread that must not wait for the network (the UI thread).
     * There the fallback is skipped and the connection is opened the usual way.
     */
    static volatile java.util.function.BooleanSupplier mustNotBlock = () -> false;

    /** DNS-over-HTTPS (JSON) endpoints, reached by address so they need no DNS themselves. */
    static String[] DOH = {
            "https://1.1.1.1/dns-query",
            "https://8.8.8.8/resolve",
            "https://1.0.0.1/dns-query",
            "https://8.8.4.4/resolve",
    };
    /** Plain DNS servers, "address:port". */
    static String[] UDP = {"1.1.1.1:53", "8.8.8.8:53"};

    /** Tests: pretend the phone's resolver fails for every name. */
    static volatile boolean forceSystemFailure;
    /** Tests: replaces the phone's resolver. */
    interface SystemLookup { InetAddress[] lookup(String host) throws UnknownHostException; }
    static volatile SystemLookup system = InetAddress::getAllByName;

    private static final class Entry {
        final InetAddress[] addresses;   // null: nobody could resolve it
        final boolean viaFallback;
        final long until;
        Entry(InetAddress[] addresses, boolean viaFallback, long until) {
            this.addresses = addresses;
            this.viaFallback = viaFallback;
            this.until = until;
        }
    }

    private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();
    private static final AtomicInteger RESCUED = new AtomicInteger();

    private DnsFallback() { }

    /** How many lookups the public resolvers answered after the phone's resolver failed. */
    static int rescued() { return RESCUED.get(); }

    static void reset() {
        CACHE.clear();
        RESCUED.set(0);
        publicDownUntil = 0L;
    }

    /** Forget everything learned, e.g. when the phone joined another network. */
    static void networkChanged() {
        CACHE.clear();
        publicDownUntil = 0L;
    }

    /**
     * @return the addresses found by a public resolver when the phone's resolver could not
     * resolve {@code host}; null when the phone's resolver works (use it) or when nobody knows
     * the host
     */
    static InetAddress[] lookupIfSystemFails(String host) {
        Entry e = entry(host);
        return e != null && e.viaFallback ? e.addresses : null;
    }

    /** True when the host has an address, by either way. */
    static boolean resolves(String host) {
        Entry e = entry(host);
        return e != null && e.addresses != null;
    }

    private static Entry entry(String rawHost) {
        if (rawHost == null) return null;
        final String host = rawHost.trim().toLowerCase(Locale.ROOT);
        if (host.isEmpty() || isLiteral(host) || isLocalName(host)) return null;
        long now = System.currentTimeMillis();
        Entry cached = CACHE.get(host);
        if (cached != null && cached.until > now) return cached;
        try {
            if (mustNotBlock.getAsBoolean()) return null;
        } catch (Throwable ignored) { }

        InetAddress[] viaSystem = forceSystemFailure ? null : askSystem(host);
        if (viaSystem != null && viaSystem.length > 0) {
            Entry ok = new Entry(viaSystem, false, now + SYSTEM_OK_MS);
            CACHE.put(host, ok);
            return ok;
        }
        InetAddress[] found = askPublic(host);
        Entry out;
        if (found != null && found.length > 0) {
            RESCUED.incrementAndGet();
            out = new Entry(found, true, System.currentTimeMillis() + FALLBACK_TTL_MS);
        } else {
            out = new Entry(null, false, System.currentTimeMillis() + NEGATIVE_MS);
        }
        CACHE.put(host, out);
        return out;
    }

    /** The phone's resolver, bounded in time (a broken resolver can stay silent for a minute). */
    private static InetAddress[] askSystem(final String host) {
        final InetAddress[][] box = new InetAddress[1][];
        final CountDownLatch done = new CountDownLatch(1);
        final SystemLookup lookup = system;
        Thread t = new Thread(() -> {
            try {
                box[0] = lookup.lookup(host);
            } catch (Throwable ignored) {
                // Unknown host or no permission: the public resolvers are asked next.
            } finally {
                done.countDown();
            }
        }, "heroes-dns-system");
        t.setDaemon(true);
        t.start();
        try {
            if (!done.await(SYSTEM_WAIT_MS, TimeUnit.MILLISECONDS)) return null;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return null;
        }
        return box[0];
    }

    /**
     * Cloudflare and Google: over HTTPS first, then a plain DNS packet. The first resolver that
     * answers decides, also when its answer is "no such name". When none can be reached they are
     * not asked again for {@link #PUBLIC_DOWN_MS}, so a dead network costs one round of waiting,
     * not one per request.
     */
    static InetAddress[] askPublic(String host) {
        if (System.currentTimeMillis() < publicDownUntil) return null;
        for (String endpoint : DOH) {
            if (Thread.currentThread().isInterrupted()) return null;
            try {
                InetAddress[] a = overHttps(endpoint, host);
                if (a != null) return a.length > 0 ? a : null;
            } catch (Throwable ignored) {
                // Next resolver.
            }
        }
        for (String server : UDP) {
            if (Thread.currentThread().isInterrupted()) return null;
            try {
                InetAddress[] a = overUdp(server, host);
                if (a != null) return a.length > 0 ? a : null;
            } catch (Throwable ignored) {
                // Next resolver.
            }
        }
        publicDownUntil = System.currentTimeMillis() + PUBLIC_DOWN_MS;
        return null;
    }

    /** @return the addresses; an empty array for "no such name"; null when the resolver gave no usable answer */
    static InetAddress[] overHttps(String endpoint, String host) throws Exception {
        URL url = new URL(endpoint + "?name=" + URLEncoder.encode(host, "UTF-8") + "&type=A");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        try {
            c.setConnectTimeout(TIMEOUT_MS);
            c.setReadTimeout(TIMEOUT_MS);
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept", "application/dns-json");
            if (c.getResponseCode() != 200) return null;
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] chunk = new byte[2048];
                int n;
                while ((n = in.read(chunk)) > 0 && buf.size() < 64 * 1024) buf.write(chunk, 0, n);
            }
            return parseJson(host, new String(buf.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            c.disconnect();
        }
    }

    /**
     * Reads the A records out of a DNS-over-HTTPS JSON answer.
     *
     * @return the addresses; an empty array when the resolver says the name has none (status 0
     * without A records, or status 3 "no such name"); null for anything else (not JSON, a
     * resolver error)
     */
    static InetAddress[] parseJson(String host, String json) {
        List<InetAddress> out = new ArrayList<>();
        Map<String, Object> root;
        try {
            root = MiniJson.parseObject(json);
        } catch (Throwable malformed) {
            return null;
        }
        if (root == null) return null;
        long status = (long) MiniJson.num(root, "Status", -1);
        if (status == 3) return new InetAddress[0];
        if (status != 0) return null;
        List<Object> answers = MiniJson.arr(root, "Answer");
        if (answers == null) return new InetAddress[0];
        for (Object o : answers) {
            Map<String, Object> a = MiniJson.asObject(o);
            if (a == null || MiniJson.num(a, "type", 0) != 1) continue;
            byte[] ip = ipv4(MiniJson.str(a, "data"));
            if (ip == null || !usable(ip)) continue;
            try {
                out.add(InetAddress.getByAddress(host, ip));
            } catch (UnknownHostException ignored) { }
            if (out.size() >= 6) break;
        }
        return out.toArray(new InetAddress[0]);
    }

    /** @return as {@link #overHttps} */
    static InetAddress[] overUdp(String server, String host) throws Exception {
        int colon = server.lastIndexOf(':');
        byte[] serverIp = ipv4(server.substring(0, colon));
        if (serverIp == null) return null;
        int port = Integer.parseInt(server.substring(colon + 1));
        int id = (int) (System.nanoTime() & 0xFFFF);
        byte[] query = buildQuery(id, host);
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(TIMEOUT_MS);
            InetAddress to = InetAddress.getByAddress(serverIp);
            socket.send(new DatagramPacket(query, query.length, to, port));
            byte[] buf = new byte[1500];
            DatagramPacket answer = new DatagramPacket(buf, buf.length);
            socket.receive(answer);
            if (!answer.getAddress().equals(to)) return null;
            return parsePacket(host, id, buf, answer.getLength());
        }
    }

    /** One standard query for the A record of {@code host}. */
    static byte[] buildQuery(int id, String host) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(id >> 8);
        out.write(id);
        out.write(0x01);            // recursion desired
        out.write(0x00);
        out.write(0); out.write(1); // one question
        for (int i = 0; i < 6; i++) out.write(0);
        for (String label : host.split("\\.")) {
            byte[] b = label.getBytes(StandardCharsets.US_ASCII);
            if (b.length == 0 || b.length > 63) throw new IllegalArgumentException("bad host name");
            out.write(b.length);
            out.write(b, 0, b.length);
        }
        out.write(0);
        out.write(0); out.write(1); // type A
        out.write(0); out.write(1); // class IN
        return out.toByteArray();
    }

    /**
     * Reads the A records out of a DNS answer packet.
     *
     * @return the addresses; an empty array when the server says the name has none; null for a
     * packet that is not the answer to this query or is malformed
     */
    static InetAddress[] parsePacket(String host, int id, byte[] p, int len) {
        List<InetAddress> out = new ArrayList<>();
        try {
            if (len < 12 || (((p[0] & 0xFF) << 8) | (p[1] & 0xFF)) != (id & 0xFFFF)) return null;
            if ((p[2] & 0x80) == 0) return null;
            int rcode = p[3] & 0x0F;
            if (rcode == 3) return new InetAddress[0];
            if (rcode != 0) return null;
            int questions = ((p[4] & 0xFF) << 8) | (p[5] & 0xFF);
            int answers = ((p[6] & 0xFF) << 8) | (p[7] & 0xFF);
            int at = 12;
            for (int q = 0; q < questions; q++) at = skipName(p, at, len) + 4;
            for (int a = 0; a < answers && at < len; a++) {
                at = skipName(p, at, len);
                if (at + 10 > len) break;
                int type = ((p[at] & 0xFF) << 8) | (p[at + 1] & 0xFF);
                int size = ((p[at + 8] & 0xFF) << 8) | (p[at + 9] & 0xFF);
                at += 10;
                if (at + size > len) break;
                if (type == 1 && size == 4) {
                    byte[] ip = {p[at], p[at + 1], p[at + 2], p[at + 3]};
                    if (usable(ip)) out.add(InetAddress.getByAddress(host, ip));
                }
                at += size;
                if (out.size() >= 6) break;
            }
        } catch (Throwable malformed) {
            return null;
        }
        return out.toArray(new InetAddress[0]);
    }

    private static int skipName(byte[] p, int at, int len) {
        while (at < len) {
            int n = p[at] & 0xFF;
            if (n == 0) return at + 1;
            if ((n & 0xC0) == 0xC0) return at + 2;
            at += n + 1;
        }
        throw new IllegalArgumentException("truncated name");
    }

    /** "a.b.c.d" as four bytes; null for anything else. */
    static byte[] ipv4(String s) {
        if (s == null) return null;
        String[] parts = s.trim().split("\\.", -1);
        if (parts.length != 4) return null;
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            String part = parts[i];
            if (part.isEmpty() || part.length() > 3) return null;
            for (int k = 0; k < part.length(); k++) if (!Character.isDigit(part.charAt(k))) return null;
            int v = Integer.parseInt(part);
            if (v > 255) return null;
            out[i] = (byte) v;
        }
        return out;
    }

    /**
     * A public resolver must not send the app to the phone itself or into the local network:
     * such answers are how some networks redirect blocked names.
     */
    static boolean usable(byte[] ip) {
        int a = ip[0] & 0xFF, b = ip[1] & 0xFF;
        if (a == 0 || a == 10 || a == 127 || a >= 224) return false;
        if (a == 169 && b == 254) return false;
        if (a == 172 && b >= 16 && b <= 31) return false;
        if (a == 192 && b == 168) return false;
        return !(a == 100 && b >= 64 && b <= 127);
    }

    static boolean isLiteral(String host) {
        return ipv4(host) != null || host.indexOf(':') >= 0 || host.startsWith("[");
    }

    static boolean isLocalName(String host) {
        return host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.indexOf('.') < 0;
    }
}
