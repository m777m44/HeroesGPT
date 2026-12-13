package com.heroes.gpt;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * v32: DNS fallback (Cloudflare / Google), connection by address, same-provider retries with
 * 1 s / 2 s / 4 s pauses, the session blacklist, the repeat rounds, the Google sign-in wording.
 * No real network: the "public resolver" is a UDP server on this machine.
 */
public final class V32LogicTest {
    private static int checks;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        // The desktop JVM drops a "Host" header unless this is set; Android sends it.
        System.setProperty("sun.net.http.allowRestrictedHeaders", "true");
        addresses();
        packets();
        json();
        lookups();
        certificateNames();
        byAddress();
        retriesAndBlacklist();
        repeatRounds();
        google();
        statusLines();
        everyRequestGoesThroughTheRoute();
        System.out.println("V32LogicTest: " + checks + " checks passed");
    }

    // ---- addresses ----

    private static void addresses() {
        check(Arrays.equals(DnsFallback.ipv4("1.2.3.4"), new byte[]{1, 2, 3, 4}), "ipv4");
        check(Arrays.equals(DnsFallback.ipv4(" 255.0.10.200 "), new byte[]{(byte) 255, 0, 10, (byte) 200}), "ipv4 trimmed");
        for (String bad : new String[]{null, "", "1.2.3", "1.2.3.4.5", "256.1.1.1", "a.b.c.d", "1..2.3", "1.2.3.-4", "1234.1.1.1", "api.github.com"}) {
            check(DnsFallback.ipv4(bad) == null, "not an address: " + bad);
        }
        for (String ok : new String[]{"1.1.1.1", "8.8.8.8", "140.82.121.6", "172.15.0.1", "172.32.0.1", "100.63.0.1", "100.128.0.1", "169.253.1.1", "192.167.1.1", "223.255.255.1"}) {
            check(DnsFallback.usable(DnsFallback.ipv4(ok)), "public address accepted: " + ok);
        }
        for (String no : new String[]{"0.0.0.0", "10.0.0.1", "127.0.0.1", "127.9.9.9", "169.254.1.1", "172.16.0.1", "172.31.255.255", "192.168.1.1", "100.64.0.1", "100.127.0.1", "224.0.0.1", "255.255.255.255"}) {
            check(!DnsFallback.usable(DnsFallback.ipv4(no)), "local or reserved address refused: " + no);
        }
        check(DnsFallback.isLiteral("10.0.0.1") && DnsFallback.isLiteral("::1") && DnsFallback.isLiteral("[2001:db8::1]"), "literals");
        check(!DnsFallback.isLiteral("api.github.com"), "a name is not a literal");
        check(DnsFallback.isLocalName("localhost") && DnsFallback.isLocalName("printer.local")
                && DnsFallback.isLocalName("a.localhost") && DnsFallback.isLocalName("router"), "local names");
        check(!DnsFallback.isLocalName("api.github.com"), "public name");
        check(DnsFallback.DOH.length >= 2 && DnsFallback.DOH[0].startsWith("https://1.1.1.1/")
                && DnsFallback.DOH[1].startsWith("https://8.8.8.8/"), "Cloudflare first, then Google, both by address over HTTPS");
        check(Arrays.asList(DnsFallback.UDP).contains("1.1.1.1:53") && Arrays.asList(DnsFallback.UDP).contains("8.8.8.8:53"), "plain DNS servers");
    }

    // ---- DNS packets ----

    /** A DNS answer: the question, then (name pointer, type, class, ttl, data) records. */
    private static byte[] answer(int id, int rcode, String host, Object... records) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(id >> 8); o.write(id);
        o.write(0x81); o.write(0x80 | rcode);
        o.write(0); o.write(1);
        o.write(0); o.write(records.length / 2);
        o.write(0); o.write(0); o.write(0); o.write(0);
        for (String label : host.split("\\.")) {
            o.write(label.length());
            o.write(label.getBytes(StandardCharsets.US_ASCII), 0, label.length());
        }
        o.write(0);
        o.write(0); o.write(1); o.write(0); o.write(1);
        for (int i = 0; i < records.length; i += 2) {
            int type = (Integer) records[i];
            byte[] data = (byte[]) records[i + 1];
            o.write(0xC0); o.write(12);            // pointer to the question name
            o.write(0); o.write(type);
            o.write(0); o.write(1);
            o.write(0); o.write(0); o.write(0); o.write(60);
            o.write(data.length >> 8); o.write(data.length);
            o.write(data, 0, data.length);
        }
        return o.toByteArray();
    }

    private static void packets() throws Exception {
        byte[] q = DnsFallback.buildQuery(0xBEEF, "api.github.com");
        check((q[0] & 0xFF) == 0xBE && (q[1] & 0xFF) == 0xEF && q[2] == 1 && q[5] == 1, "query header");
        check(q[12] == 3 && q[13] == 'a' && q[16] == 6 && q[23] == 3 && q[27] == 0, "query labels");
        check(q[q.length - 3] == 1 && q[q.length - 1] == 1 && q.length == 12 + 16 + 4, "type A, class IN");
        boolean threw = false;
        try { DnsFallback.buildQuery(1, "a..b"); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "an empty label is refused");
        StringBuilder longLabel = new StringBuilder();
        for (int i = 0; i < 64; i++) longLabel.append('a');
        threw = false;
        try { DnsFallback.buildQuery(1, longLabel + ".com"); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "a label over 63 bytes is refused");

        byte[] cname = {3, 'w', 'w', 'w', (byte) 0xC0, 12};
        byte[] p = answer(7, 0, "api.github.com", 5, cname, 1, new byte[]{(byte) 140, 82, 121, 6}, 1, new byte[]{(byte) 140, 82, 121, 5});
        InetAddress[] a = DnsFallback.parsePacket("api.github.com", 7, p, p.length);
        check(a != null && a.length == 2 && "140.82.121.6".equals(a[0].getHostAddress())
                && "140.82.121.5".equals(a[1].getHostAddress()), "A records behind a CNAME");
        check("api.github.com".equals(a[0].getHostName()), "the address carries the host name");
        check(DnsFallback.parsePacket("api.github.com", 8, p, p.length) == null, "an answer to another query is ignored");
        byte[] notAnswer = p.clone();
        notAnswer[2] = 0x01;
        check(DnsFallback.parsePacket("api.github.com", 7, notAnswer, notAnswer.length) == null, "a query is not an answer");
        byte[] nx = answer(7, 3, "nope.example.com");
        InetAddress[] none = DnsFallback.parsePacket("nope.example.com", 7, nx, nx.length);
        check(none != null && none.length == 0, "no such name is an answer, an empty one");
        byte[] servfail = answer(7, 2, "x.example.com");
        check(DnsFallback.parsePacket("x.example.com", 7, servfail, servfail.length) == null, "a server failure is no answer");
        byte[] local = answer(7, 0, "api.github.com", 1, new byte[]{10, 0, 0, 1}, 1, new byte[]{127, 0, 0, 1});
        InetAddress[] filtered = DnsFallback.parsePacket("api.github.com", 7, local, local.length);
        check(filtered != null && filtered.length == 0, "local addresses in an answer are dropped");
        check(DnsFallback.parsePacket("api.github.com", 7, p, 5) == null, "a short packet is ignored");
        InetAddress[] cut = DnsFallback.parsePacket("api.github.com", 7, p, p.length - 3);
        check(cut != null && cut.length == 1, "a cut packet gives what was complete");
        byte[] v6 = answer(7, 0, "api.github.com", 28, new byte[16]);
        InetAddress[] onlyV6 = DnsFallback.parsePacket("api.github.com", 7, v6, v6.length);
        check(onlyV6 != null && onlyV6.length == 0, "other record types are skipped");
    }

    // ---- DNS over HTTPS answers ----

    private static void json() {
        String cf = "{\"Status\":0,\"TC\":false,\"RD\":true,\"RA\":true,\"AD\":false,\"CD\":false,"
                + "\"Question\":[{\"name\":\"api.github.com\",\"type\":1}],"
                + "\"Answer\":[{\"name\":\"api.github.com\",\"type\":5,\"TTL\":30,\"data\":\"lb.github.com.\"},"
                + "{\"name\":\"lb.github.com\",\"type\":1,\"TTL\":30,\"data\":\"140.82.121.6\"},"
                + "{\"name\":\"lb.github.com\",\"type\":1,\"TTL\":30,\"data\":\"192.168.1.1\"},"
                + "{\"name\":\"lb.github.com\",\"type\":1,\"TTL\":30,\"data\":\"140.82.121.5\"}]}";
        InetAddress[] a = DnsFallback.parseJson("api.github.com", cf);
        check(a != null && a.length == 2 && "140.82.121.6".equals(a[0].getHostAddress())
                && "140.82.121.5".equals(a[1].getHostAddress()), "A records of a JSON answer, local ones dropped");
        InetAddress[] nx = DnsFallback.parseJson("nope.example.com", "{\"Status\":3,\"Question\":[]}");
        check(nx != null && nx.length == 0, "status 3 means no such name");
        InetAddress[] noA = DnsFallback.parseJson("v6.example.com", "{\"Status\":0}");
        check(noA != null && noA.length == 0, "status 0 without answers");
        check(DnsFallback.parseJson("x.example.com", "{\"Status\":2}") == null, "a resolver error is no answer");
        check(DnsFallback.parseJson("x.example.com", "<html>blocked</html>") == null, "a block page is no answer");
        check(DnsFallback.parseJson("x.example.com", "") == null, "an empty body is no answer");
        StringBuilder many = new StringBuilder("{\"Status\":0,\"Answer\":[");
        for (int i = 1; i <= 12; i++) many.append(i > 1 ? "," : "").append("{\"type\":1,\"data\":\"9.9.9.").append(i).append("\"}");
        many.append("]}");
        check(DnsFallback.parseJson("many.example.com", many.toString()).length == 6, "at most six addresses");
    }

    // ---- lookups: the phone's resolver first, then the public ones ----

    /** A DNS server on this machine. mode: 0 answer, 1 no such name, 2 silent. */
    private static final class FakeDns implements AutoCloseable {
        final DatagramSocket socket = new DatagramSocket(0, InetAddress.getByName("127.0.0.1"));
        final AtomicInteger queries = new AtomicInteger();
        volatile int mode;
        volatile byte[] ip = {(byte) 140, 82, 121, 6};
        final Thread thread;

        FakeDns() throws Exception {
            thread = new Thread(() -> {
                byte[] buf = new byte[512];
                while (!socket.isClosed()) {
                    try {
                        DatagramPacket in = new DatagramPacket(buf, buf.length);
                        socket.receive(in);
                        queries.incrementAndGet();
                        if (mode == 2) continue;
                        int id = ((buf[0] & 0xFF) << 8) | (buf[1] & 0xFF);
                        StringBuilder host = new StringBuilder();
                        int at = 12;
                        while (buf[at] != 0) {
                            if (host.length() > 0) host.append('.');
                            host.append(new String(buf, at + 1, buf[at], StandardCharsets.US_ASCII));
                            at += buf[at] + 1;
                        }
                        byte[] out = mode == 1 ? answer(id, 3, host.toString()) : answer(id, 0, host.toString(), 1, ip);
                        socket.send(new DatagramPacket(out, out.length, in.getAddress(), in.getPort()));
                    } catch (Exception closed) {
                        return;
                    }
                }
            }, "fake-dns");
            thread.setDaemon(true);
            thread.start();
        }

        String address() { return "127.0.0.1:" + socket.getLocalPort(); }
        @Override public void close() { socket.close(); }
    }

    private static void lookups() throws Exception {
        String[] doh = DnsFallback.DOH;
        String[] udp = DnsFallback.UDP;
        long systemWait = DnsFallback.SYSTEM_WAIT_MS;
        int timeout = DnsFallback.TIMEOUT_MS;
        DnsFallback.SystemLookup realSystem = DnsFallback.system;
        try (FakeDns dns = new FakeDns()) {
            DnsFallback.DOH = new String[0];
            DnsFallback.UDP = new String[]{dns.address()};
            DnsFallback.TIMEOUT_MS = 400;
            final AtomicInteger systemCalls = new AtomicInteger();

            // The phone's resolver works: nothing else is asked.
            DnsFallback.reset();
            DnsFallback.system = host -> { systemCalls.incrementAndGet(); return new InetAddress[]{InetAddress.getByAddress(host, new byte[]{1, 2, 3, 4})}; };
            check(DnsFallback.lookupIfSystemFails("api.provider.test") == null, "a working resolver is left alone");
            check(DnsFallback.resolves("api.provider.test") && DnsFallback.rescued() == 0 && dns.queries.get() == 0, "no public query when the phone resolves");
            check(systemCalls.get() == 1, "the working answer is remembered");

            // The phone's resolver fails: the public one answers.
            DnsFallback.reset();
            systemCalls.set(0);
            DnsFallback.system = host -> { systemCalls.incrementAndGet(); throw new UnknownHostException(host); };
            InetAddress[] found = DnsFallback.lookupIfSystemFails("API.Provider.test");
            check(found != null && found.length == 1 && "140.82.121.6".equals(found[0].getHostAddress()), "the public resolver answers when the phone's fails");
            check(DnsFallback.rescued() == 1 && dns.queries.get() == 1, "one rescue, one public query");
            check(DnsFallback.resolves("api.provider.test") && DnsFallback.lookupIfSystemFails("api.provider.test") != null
                    && dns.queries.get() == 1 && systemCalls.get() == 1, "the rescue is remembered, case-insensitively");
            DnsFallback.networkChanged();
            DnsFallback.lookupIfSystemFails("api.provider.test");
            check(dns.queries.get() == 2, "another network asks again");

            // Nobody knows the name.
            DnsFallback.reset();
            dns.mode = 1;
            int before = dns.queries.get();
            check(DnsFallback.lookupIfSystemFails("gone.provider.test") == null && !DnsFallback.resolves("gone.provider.test"), "an unknown name stays unknown");
            check(dns.queries.get() == before + 1 && DnsFallback.rescued() == 0, "the miss is remembered for a moment");

            // A public resolver must not send the app into the local network.
            DnsFallback.reset();
            dns.mode = 0;
            dns.ip = new byte[]{(byte) 192, (byte) 168, 1, 1};
            check(DnsFallback.lookupIfSystemFails("hijacked.provider.test") == null && DnsFallback.rescued() == 0, "a local address from a public resolver is refused");
            dns.ip = new byte[]{(byte) 140, 82, 121, 6};

            // A resolver that stays silent is not waited for forever.
            DnsFallback.reset();
            DnsFallback.SYSTEM_WAIT_MS = 150;
            DnsFallback.system = host -> { try { Thread.sleep(5000); } catch (InterruptedException e) { } throw new UnknownHostException(host); };
            long t0 = System.currentTimeMillis();
            InetAddress[] slow = DnsFallback.lookupIfSystemFails("slow.provider.test");
            check(slow != null && slow.length == 1 && System.currentTimeMillis() - t0 < 3000, "a silent phone resolver is bypassed quickly");

            // Forced failure (the on-device self-test uses it).
            DnsFallback.reset();
            DnsFallback.system = host -> new InetAddress[]{InetAddress.getByAddress(host, new byte[]{1, 2, 3, 4})};
            DnsFallback.forceSystemFailure = true;
            check(DnsFallback.lookupIfSystemFails("forced.provider.test") != null, "forced failure goes to the public resolver");
            DnsFallback.forceSystemFailure = false;

            // No public resolver reachable: one round of waiting, then they are left alone.
            DnsFallback.reset();
            DnsFallback.system = host -> { throw new UnknownHostException(host); };
            dns.mode = 2;
            before = dns.queries.get();
            t0 = System.currentTimeMillis();
            check(DnsFallback.lookupIfSystemFails("one.provider.test") == null, "no resolver, no address");
            long firstCost = System.currentTimeMillis() - t0;
            t0 = System.currentTimeMillis();
            check(DnsFallback.lookupIfSystemFails("two.provider.test") == null, "still no address");
            long secondCost = System.currentTimeMillis() - t0;
            check(dns.queries.get() == before + 1, "unreachable resolvers are asked once, not per host");
            check(firstCost >= 350 && secondCost < 300, "the second host does not wait again: " + firstCost + " / " + secondCost);
            DnsFallback.networkChanged();
            dns.mode = 0;
            check(DnsFallback.lookupIfSystemFails("three.provider.test") != null, "a new network asks the resolvers again");

            // Never on the UI thread, never for addresses or local names.
            DnsFallback.reset();
            before = dns.queries.get();
            DnsFallback.mustNotBlock = () -> true;
            check(DnsFallback.lookupIfSystemFails("ui.provider.test") == null && !DnsFallback.resolves("ui.provider.test")
                    && dns.queries.get() == before, "no lookup on a thread that must not wait");
            DnsFallback.mustNotBlock = () -> false;
            for (String skip : new String[]{"140.82.121.6", "localhost", "router", "nas.local", "", null, "[::1]"}) {
                check(DnsFallback.lookupIfSystemFails(skip) == null, "never looked up: " + skip);
            }
            check(dns.queries.get() == before, "addresses and local names are not sent to a public resolver");
        } finally {
            DnsFallback.DOH = doh;
            DnsFallback.UDP = udp;
            DnsFallback.SYSTEM_WAIT_MS = systemWait;
            DnsFallback.TIMEOUT_MS = timeout;
            DnsFallback.system = realSystem;
            DnsFallback.forceSystemFailure = false;
            DnsFallback.mustNotBlock = () -> false;
            DnsFallback.reset();
        }
    }

    // ---- connection by address ----

    private static void certificateNames() {
        check(NetRoute.matchesName("api.github.com", "api.github.com"), "exact name");
        check(NetRoute.matchesName("API.GitHub.com.", "api.github.com"), "case and trailing dot");
        check(NetRoute.matchesName("api.github.com", "*.github.com"), "one wildcard label");
        check(!NetRoute.matchesName("github.com", "*.github.com"), "a wildcard does not cover the bare domain");
        check(!NetRoute.matchesName("a.api.github.com", "*.github.com"), "a wildcard covers one label only");
        check(!NetRoute.matchesName("api.github.com", "*.com"), "a top-level wildcard covers nothing");
        check(!NetRoute.matchesName("api.github.com", "*"), "a lone star covers nothing");
        check(!NetRoute.matchesName("api.github.com", "a*.github.com"), "partial wildcards are refused");
        check(!NetRoute.matchesName("api.github.com", "*.*.com"), "two wildcards are refused");
        check(!NetRoute.matchesName("api.github.com", "api.*.com"), "a wildcard in the middle is refused");
        check(!NetRoute.matchesName("api.github.com.evil.org", "api.github.com"), "a longer name does not match");
        check(!NetRoute.matchesName("evilgithub.com", "*.github.com") && !NetRoute.matchesName("xgithub.com", "github.com"), "suffix tricks");
        check(!NetRoute.matchesName("140.82.121.6", "140.82.121.6") && !NetRoute.matchesName("140.82.121.6", "*.82.121.6"), "addresses are never matched as names");
        check(!NetRoute.matchesName(null, "a.b") && !NetRoute.matchesName("a.b", null) && !NetRoute.matchesName("", ""), "nothing matches nothing");
    }

    private static void byAddress() throws Exception {
        // An address or a local name: an ordinary connection.
        HttpURLConnection plain = NetRoute.open("http://127.0.0.1:9/x");
        check("127.0.0.1".equals(plain.getURL().getHost()), "an address is opened as it is");

        final List<String> seen = new ArrayList<>();
        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            Thread t = new Thread(() -> {
                try (Socket s = server.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
                    String line;
                    while ((line = in.readLine()) != null && !line.isEmpty()) seen.add(line);
                    OutputStream out = s.getOutputStream();
                    out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".getBytes(StandardCharsets.ISO_8859_1));
                    out.flush();
                } catch (Exception ignored) { }
            }, "fake-http");
            t.setDaemon(true);
            t.start();
            int port = server.getLocalPort();
            URL real = new URL("http://api.provider.test:" + port + "/v1/chat/completions?stream=true");
            HttpURLConnection c = NetRoute.direct(real, InetAddress.getByName("127.0.0.1"));
            c.setConnectTimeout(3000);
            c.setReadTimeout(3000);
            check(c.getResponseCode() == 200, "the request arrives at the address");
            t.join(3000);
            check(!seen.isEmpty() && seen.get(0).startsWith("GET /v1/chat/completions?stream=true "), "path and query are kept: " + seen);
            boolean hostHeader = false;
            for (String h : seen) if (h.equalsIgnoreCase("Host: api.provider.test:" + port)) hostHeader = true;
            check(hostHeader, "the Host header names the real server: " + seen);
            check("127.0.0.1".equals(c.getURL().getHost()), "the connection itself goes to the address");
        }

        // open(): a host only the public resolver knows is opened by address.
        String[] doh = DnsFallback.DOH;
        String[] udp = DnsFallback.UDP;
        DnsFallback.SystemLookup realSystem = DnsFallback.system;
        try (FakeDns dns = new FakeDns()) {
            DnsFallback.reset();
            DnsFallback.DOH = new String[0];
            DnsFallback.UDP = new String[]{dns.address()};
            DnsFallback.system = host -> { throw new UnknownHostException(host); };
            HttpURLConnection c = NetRoute.open("https://api.provider.test/v1/models");
            check("140.82.121.6".equals(c.getURL().getHost()) && "/v1/models".equals(c.getURL().getPath())
                    && "https".equals(c.getURL().getProtocol()), "a rescued host is opened by its address");
            check(c instanceof javax.net.ssl.HttpsURLConnection
                    && ((javax.net.ssl.HttpsURLConnection) c).getSSLSocketFactory() instanceof NetRoute.NamedFactory,
                    "TLS still names the real host");
            DnsFallback.reset();
            DnsFallback.system = host -> new InetAddress[]{InetAddress.getByAddress(host, new byte[]{1, 2, 3, 4})};
            HttpURLConnection normal = NetRoute.open("https://api.provider.test/v1/models");
            check("api.provider.test".equals(normal.getURL().getHost()), "a host the phone resolves is opened the usual way");
        } finally {
            DnsFallback.DOH = doh;
            DnsFallback.UDP = udp;
            DnsFallback.system = realSystem;
            DnsFallback.reset();
        }
    }

    // ---- relay: retries, blacklist ----

    private static final class Recorder implements RelayPolicy.Hooks<String> {
        final List<String> events = new ArrayList<>();
        public void switching(String from, String to, String error) { events.add("switch " + from + ">" + to); }
        public void failed(String candidate, String error) { events.add("failed " + candidate); }
        @Override public void retrying(String candidate, int retry, long waitMs) { events.add("retry " + candidate + " #" + retry + " " + waitMs); }
        @Override public void blacklisted(String candidate, String host) { events.add("blacklist " + host); }
    }

    private static void retriesAndBlacklist() {
        check(RelayPolicy.SAME_PROVIDER_RETRIES == 3, "three retries");
        check(RelayPolicy.retryDelayMs(1) == 1000 && RelayPolicy.retryDelayMs(2) == 2000 && RelayPolicy.retryDelayMs(3) == 4000, "1 s, 2 s, 4 s");
        check(RelayPolicy.SESSION_BLOCK_MS >= 6 * 60 * 60_000L, "the blacklist lasts for the session");

        // A provider that times out: three retries, then blacklisted, then the next one answers.
        RelayTestSupport t = new RelayTestSupport();
        Recorder rec = new Recorder();
        List<String> tried = new ArrayList<>();
        RelayPolicy.Result<String> r = RelayPolicy.run(Arrays.asList("slow/a", "slow/b", "good/a"), t.options(), (c, firstByte) -> {
            tried.add(c);
            if (c.startsWith("slow/")) throw new SocketTimeoutException("timeout");
            return "answer";
        }, rec);
        check("answer".equals(r.text) && "good/a".equals(r.candidate), "the build goes on with the next provider");
        check(tried.equals(Arrays.asList("slow/a", "slow/a", "slow/a", "slow/a", "good/a")), "retried three times, sibling skipped: " + tried);
        check(rec.events.contains("retry slow/a #1 1000") && rec.events.contains("retry slow/a #2 2000")
                && rec.events.contains("retry slow/a #3 4000"), "retry notices: " + rec.events);
        check(rec.events.contains("blacklist slow") && r.blacklisted == 1 && t.health.blocked("slow"), "blacklisted after the third retry");
        check(t.slept() == 7000 && r.sameProviderRetries == 3 && r.switches == 1, "7 s of pauses, one switch");
        t.now[0] += 60 * 60_000L;
        check(t.health.blocked("slow"), "still blacklisted an hour later");
        // The next call in the same session does not touch it.
        tried.clear();
        RelayPolicy.Result<String> again = RelayPolicy.run(Arrays.asList("slow/a", "good/a"), t.options(), (c, firstByte) -> {
            tried.add(c);
            return "answer";
        }, new Recorder());
        check("answer".equals(again.text) && tried.equals(Arrays.asList("good/a")) && again.skipped == 1, "a blacklisted provider is skipped in the next call");

        // A name that is not found is treated the same way.
        t = new RelayTestSupport();
        rec = new Recorder();
        tried.clear();
        r = RelayPolicy.run(Arrays.asList("lost/a", "good/a"), t.options(), (c, firstByte) -> {
            tried.add(c);
            if (c.startsWith("lost/")) throw new UnknownHostException("lost.example");
            return "answer";
        }, rec);
        check("answer".equals(r.text) && tried.size() == 5 && r.blacklisted == 1 && t.slept() == 7000, "an unknown host gets the same three retries");

        // A hiccup: the retry succeeds, nobody is blacklisted.
        t = new RelayTestSupport();
        rec = new Recorder();
        final int[] calls = {0};
        r = RelayPolicy.run(Arrays.asList("flaky/a", "good/a"), t.options(), (c, firstByte) -> {
            if (c.startsWith("flaky/") && ++calls[0] <= 2) throw new SocketTimeoutException("timeout");
            return "answer from " + c;
        }, rec);
        check("answer from flaky/a".equals(r.text) && r.sameProviderRetries == 2 && r.blacklisted == 0
                && !t.health.blocked("flaky") && t.slept() == 3000 && r.switches == 0, "a retry that works keeps the provider: " + rec.events);

        // A provider that answers with an error is not retried on the spot.
        t = new RelayTestSupport();
        tried.clear();
        r = RelayPolicy.run(Arrays.asList("busy/a", "good/a"), t.options(), (c, firstByte) -> {
            tried.add(c);
            if (c.startsWith("busy/")) throw new Exception("HTTP 429 quota exceeded");
            return "answer";
        }, new Recorder());
        check("answer".equals(r.text) && tried.equals(Arrays.asList("busy/a", "good/a")) && r.sameProviderRetries == 0, "an HTTP error moves on at once: " + tried);

        // An optional stage (attempt cap) does not spend time on retries.
        t = new RelayTestSupport();
        tried.clear();
        RelayPolicy.Options<String> capped = t.options();
        capped.requested = 2;
        r = RelayPolicy.run(Arrays.asList("slow/a", "other/a", "good/a"), capped, (c, firstByte) -> {
            tried.add(c);
            throw new SocketTimeoutException("timeout");
        }, new Recorder());
        check(r.text == null && r.sameProviderRetries == 0 && tried.equals(Arrays.asList("slow/a", "other/a")) && r.limited, "an optional stage keeps its cap: " + tried);

        // The cap of the caller counts providers, not retries.
        t = new RelayTestSupport();
        tried.clear();
        r = RelayPolicy.run(Arrays.asList("lost/a", "good/a"), t.options(), (c, firstByte) -> {
            tried.add(c);
            if (c.startsWith("lost/")) throw new UnknownHostException("lost.example");
            return "answer";
        }, new Recorder());
        check(r.attempted == 5 && r.total == 2 && "answer".equals(r.text), "retries do not use up the list");

        // The whole network is down: providers are not blamed, so the next round can try them.
        t = new RelayTestSupport();
        rec = new Recorder();
        r = RelayPolicy.run(Arrays.asList("one/a", "two/a", "three/a"), t.options(), (c, firstByte) -> {
            throw new UnknownHostException(c);
        }, rec);
        check(r.text == null && r.blacklisted == 0 && t.health.blockedCount() == 0, "a dead network blacklists nobody: " + rec.events);
        check(r.mainKind() == NetworkFailure.Kind.DNS, "the failure is reported as DNS");

        // Stop during a retry pause ends the run.
        final RelayTestSupport ts = new RelayTestSupport();
        tried.clear();
        RelayPolicy.Options<String> o = ts.options();
        o.sleeper = ms -> { ts.sleeps.add(ms); ts.cancelled = true; };
        r = RelayPolicy.run(Arrays.asList("slow/a", "good/a"), o, (c, firstByte) -> {
            tried.add(c);
            throw new SocketTimeoutException("timeout");
        }, new Recorder());
        check(r.text == null && tried.equals(Arrays.asList("slow/a")), "Stop during the pause ends the run: " + tried);
    }

    private static void repeatRounds() {
        check(RelayPolicy.NETWORK_ROUNDS == 3, "three repeat rounds");
        check(RelayPolicy.roundPauseMs(1) == 5000 && RelayPolicy.roundPauseMs(2) == 15000 && RelayPolicy.roundPauseMs(3) == 30000, "5 s, 15 s, 30 s");
        for (NetworkFailure.Kind k : new NetworkFailure.Kind[]{NetworkFailure.Kind.DNS, NetworkFailure.Kind.TIMEOUT,
                NetworkFailure.Kind.CONNECTION, NetworkFailure.Kind.OFFLINE}) {
            check(RelayPolicy.shouldRepeatPass(k, 0, false) && RelayPolicy.shouldRepeatPass(k, 2, false), "a network failure repeats the round: " + k);
            check(!RelayPolicy.shouldRepeatPass(k, 3, false), "not more than three rounds: " + k);
            check(!RelayPolicy.shouldRepeatPass(k, 0, true), "an optional stage is never repeated: " + k);
        }
        for (NetworkFailure.Kind k : NetworkFailure.Kind.values()) {
            boolean network = k == NetworkFailure.Kind.DNS || k == NetworkFailure.Kind.TIMEOUT
                    || k == NetworkFailure.Kind.CONNECTION || k == NetworkFailure.Kind.OFFLINE;
            if (!network) check(!RelayPolicy.shouldRepeatPass(k, 0, false), "a provider's own error does not repeat the round: " + k);
        }
        check(!RelayPolicy.shouldRepeatPass(null, 0, false), "nothing to repeat without a failure");
    }

    // ---- Google sign-in ----

    private static void google() {
        check(PluginCatalog.isGoogle("google_drive") && PluginCatalog.isGoogle("gmail") && PluginCatalog.isGoogle("google_calendar"), "the three Google services");
        for (PluginCatalog.Plugin p : PluginCatalog.all()) {
            boolean googleAuth = p.authUrl != null && p.authUrl.contains("accounts.google.com");
            check(googleAuth == PluginCatalog.isGoogle(p.id), "every service that signs in at Google uses the account list: " + p.id);
        }
        check(!PluginCatalog.isGoogle("github") && !PluginCatalog.isGoogle("figma") && !PluginCatalog.isGoogle(null), "others are not Google");
        check(PluginCatalog.scopeList(PluginCatalog.byId("google_drive")).equals(
                Arrays.asList("openid", "email", "https://www.googleapis.com/auth/drive.file")), "Drive scopes");
        check(PluginCatalog.scopeList(PluginCatalog.byId("gmail")).contains("https://www.googleapis.com/auth/gmail.readonly"), "Gmail scope");
        check(PluginCatalog.scopeList(PluginCatalog.byId("google_calendar")).contains("https://www.googleapis.com/auth/calendar.readonly"), "Calendar scope");
        check(PluginCatalog.scopeList(null).isEmpty(), "no plugin, no scopes");

        check(GoogleSignInText.kind(16) == GoogleSignInText.Kind.CANCELLED && GoogleSignInText.kind(12501) == GoogleSignInText.Kind.CANCELLED, "cancelled");
        check(GoogleSignInText.kind(7) == GoogleSignInText.Kind.NETWORK && GoogleSignInText.kind(15) == GoogleSignInText.Kind.NETWORK, "network");
        check(GoogleSignInText.kind(10) == GoogleSignInText.Kind.NOT_REGISTERED && GoogleSignInText.kind(12500) == GoogleSignInText.Kind.NOT_REGISTERED, "not registered");
        check(GoogleSignInText.kind(17) == GoogleSignInText.Kind.NO_PLAY_SERVICES, "no Play services");
        check(GoogleSignInText.kind(8) == GoogleSignInText.Kind.OTHER && GoogleSignInText.kind(-1) == GoogleSignInText.Kind.OTHER, "other");
        String sha = "56:1F:46:3F:7E:28:F1:F1:CF:3E:1C:30:74:47:F7:4C:79:3B:00:1C";
        for (boolean ar : new boolean[]{false, true}) {
            String notRegistered = GoogleSignInText.message(GoogleSignInText.Kind.NOT_REGISTERED, 10, "Google Drive", ar, "com.heroes.gpt", sha);
            check(notRegistered.contains("com.heroes.gpt") && notRegistered.contains(sha) && notRegistered.contains("10")
                    && notRegistered.contains("Android") && notRegistered.contains("Google Drive"), "the refusal names what to register");
            check(!notRegistered.toLowerCase().contains("client id"), "nobody is asked to type a client ID");
            String cancelled = GoogleSignInText.message(GoogleSignInText.Kind.CANCELLED, 16, "Gmail", ar, "com.heroes.gpt", sha);
            check(!cancelled.contains(sha) && !cancelled.contains("com.heroes.gpt"), "a cancelled sign-in is one short line");
            String noPlay = GoogleSignInText.message(GoogleSignInText.Kind.NO_PLAY_SERVICES, 17, "Gmail", ar, "com.heroes.gpt", sha);
            check(noPlay.contains("Google Play") && !noPlay.contains(sha), "missing Play services is said plainly");
            String network = GoogleSignInText.message(GoogleSignInText.Kind.NETWORK, 7, "Gmail", ar, "com.heroes.gpt", sha);
            check(!network.contains(sha) && network.contains("Google"), "a network failure does not blame the registration");
            String other = GoogleSignInText.message(GoogleSignInText.Kind.OTHER, 8, "Gmail", ar, "com.heroes.gpt", "");
            check(other.contains("com.heroes.gpt") && other.contains("8") && !other.contains("SHA-1: \n"), "an unknown failure shows its code");
            if (!ar) check(other.contains("internal") && other.contains("update Google Play services"), "status 8 gets actionable, non-definitive guidance");
        }
        check(GoogleSignInText.showsRegistration(GoogleSignInText.Kind.NOT_REGISTERED) && GoogleSignInText.showsRegistration(GoogleSignInText.Kind.OTHER)
                && !GoogleSignInText.showsRegistration(GoogleSignInText.Kind.CANCELLED) && !GoogleSignInText.showsRegistration(GoogleSignInText.Kind.NETWORK)
                && !GoogleSignInText.showsRegistration(GoogleSignInText.Kind.NO_PLAY_SERVICES), "when the SHA-1 is offered");
    }

    private static void statusLines() {
        check(TaskStatus.waitingForNetwork(false, 0).contains("waiting for the connection") && TaskStatus.waitingForNetwork(false, 0).endsWith("…"), "waiting line");
        check(TaskStatus.waitingForNetwork(false, 65_000).endsWith("(1:05)") && TaskStatus.waitingForNetwork(true, 600_000).endsWith("(10:00)"), "the wait is counted");
        check(TaskStatus.waitingForNetwork(true, 0).contains("بانتظار"), "Arabic waiting line");
        check(TaskStatus.networkIsBack(false).contains("back") && TaskStatus.networkIsBack(true).contains("عاد"), "back line");
        String round = TaskStatus.repeatingPass(false, 2, 3, 15_000);
        check(round.contains("15 s") && round.contains("round 2 of 3"), "repeat line: " + round);
        check(TaskStatus.repeatingPass(true, 1, 3, 5_000).contains("5") && TaskStatus.repeatingPass(true, 1, 3, 5_000).contains("جولة 1 من 3"), "Arabic repeat line");
        check(!TaskStatus.networkBackTitle(false).isEmpty() && !TaskStatus.networkBackText(true).isEmpty(), "notice texts");
    }

    // ---- the source: every request is opened through NetRoute ----

    private static void everyRequestGoesThroughTheRoute() throws Exception {
        File dir = new File("app/src/main/java/com/heroes/gpt");
        File[] sources = dir.listFiles((d, name) -> name.endsWith(".java"));
        check(sources != null && sources.length > 100, "sources found from the repository root");
        List<String> direct = new ArrayList<>();
        int routed = 0;
        for (File f : sources) {
            String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            if (text.contains("NetRoute.open(")) routed++;
            if (!text.contains(".openConnection()")) continue;
            String name = f.getName();
            // NetRoute and DnsFallback are the route itself; OmegaOps asks one fixed test page.
            if (name.equals("NetRoute.java") || name.equals("DnsFallback.java") || name.equals("OmegaOps.java")) continue;
            direct.add(name);
        }
        check(direct.isEmpty(), "these files open connections past the DNS fallback: " + direct);
        check(routed >= 18, "the app's HTTP goes through NetRoute: " + routed + " files");

        String sheet = new String(Files.readAllBytes(new File(dir, "PluginsSheet.java").toPath()), StandardCharsets.UTF_8);
        int google = sheet.indexOf("if (PluginCatalog.isGoogle(p.id)) {");
        int oauth = sheet.indexOf("// --- OAuth sign-in ---");
        check(google > 0 && oauth > google, "the Google panel comes before the generic sign-in");
        String panel = sheet.substring(google, oauth);
        check(panel.contains("GoogleSignInActivity.start(act, p.id)") && panel.contains("return;"), "the Google panel only starts the account list");
        check(!panel.contains("field(") && !panel.contains("EditText") && !panel.contains("saveClient"), "the Google panel has no input field");
        String manifest = new String(Files.readAllBytes(new File("app/src/main/AndroidManifest.xml").toPath()), StandardCharsets.UTF_8);
        check(manifest.contains(".GoogleSignInActivity"), "the sign-in screen is declared");
        String gradle = new String(Files.readAllBytes(new File("app/build.gradle").toPath()), StandardCharsets.UTF_8);
        check(gradle.contains("play-services-auth") && gradle.contains("androidx.work:work-runtime"), "libraries declared");
        check(gradle.matches("(?s).*versionCode \\d+.*") && gradle.matches("(?s).*versionName \"\\d+\\.\\d+\\.\\d+\".*"), "a declared app version");
    }
}
