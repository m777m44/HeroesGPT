package com.heroes.gpt;

import java.io.IOException;
import java.net.ConnectException;
import java.net.ServerSocket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.SSLHandshakeException;

/** v63: backoff shape, retry eligibility and the real retry loop of {@link HttpRetry}. */
public final class HttpRetryTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    public static void main(String[] args) throws Exception {
        // --- backoff shape: 1 s, 2 s, 4 s, each with up to 250 ms of jitter ---
        check(HttpRetry.delayMs(1, 0) == 1_000L, "retry 1 waits 1 s");
        check(HttpRetry.delayMs(2, 0) == 2_000L, "retry 2 waits 2 s");
        check(HttpRetry.delayMs(3, 0) == 4_000L, "retry 3 waits 4 s");
        check(HttpRetry.delayMs(4, 0) == 8_000L, "retry 4 waits 8 s (capped shift)");
        check(HttpRetry.delayMs(1, 999) == 1_250L, "jitter is capped at 250 ms");
        for (int i = 0; i < 50; i++) {
            long d = HttpRetry.delayMs(2);
            check(d >= 2_000L && d <= 2_250L, "random jitter stays in range: " + d);
        }

        // --- eligibility ---
        check(HttpRetry.shouldRetry("GET", new UnknownHostException("api.github.com")), "DNS never left the device");
        check(HttpRetry.shouldRetry("POST", new ConnectException("Connection refused")), "connect never reached the server");
        check(HttpRetry.shouldRetry("POST", new SocketTimeoutException("failed to connect to x (port 443) after 15000ms")),
                "connect timeout is safe for any method");
        check(!HttpRetry.shouldRetry("POST", new SocketTimeoutException("Read timed out")),
                "a POST whose read timed out may already be applied");
        check(HttpRetry.shouldRetry("GET", new SocketTimeoutException("Read timed out")),
                "a GET read timeout is repeated");
        check(HttpRetry.shouldRetry("GET", new SSLHandshakeException("handshake_failure")),
                "transient handshake on a GET is retried");
        check(!HttpRetry.shouldRetry("POST", new SSLHandshakeException("handshake_failure")),
                "a handshake on a POST is not blindly repeated");
        check(HttpRetry.shouldRetry("GET", new SocketException("Connection reset")), "reset read is repeated");
        check(!HttpRetry.shouldRetry("POST", new SocketException("Connection reset")), "reset write is not repeated");
        check(!HttpRetry.shouldRetry("GET", new IOException("GENERATION_STOPPED")), "stop is never retried");
        check(!HttpRetry.shouldRetry("GET", null), "no failure");
        check(HttpRetry.idempotent("get") && HttpRetry.idempotent("HEAD") && !HttpRetry.idempotent("PATCH"),
                "idempotence table");

        // --- the loop: two failures then success ---
        AtomicInteger tries = new AtomicInteger();
        String text = HttpRetry.run("GET", () -> {
            if (tries.incrementAndGet() < 3) throw new UnknownHostException("flaky.example");
            return "ok";
        });
        check("ok".equals(text) && tries.get() == 3, "two failures then success on attempt 3");

        // --- a non-retryable failure stops after the first try ---
        AtomicInteger once = new AtomicInteger();
        try {
            HttpRetry.run("GET", () -> {
                once.incrementAndGet();
                throw new IOException("GENERATION_STOPPED");
            });
            throw new AssertionError("expected the failure to propagate");
        } catch (IOException expected) {
            check(once.get() == 1, "non-retryable failures are not repeated");
        }

        // --- exhausted retries: every attempt is made (1 + 3 retries) ---
        AtomicInteger all = new AtomicInteger();
        try {
            HttpRetry.run("GET", () -> {
                all.incrementAndGet();
                throw new UnknownHostException("dead.example");
            });
            throw new AssertionError("expected the DNS failure to propagate");
        } catch (UnknownHostException expected) {
            check(all.get() == HttpRetry.MAX_ATTEMPTS, "3 retries after the first try: " + all.get());
        }

        // --- HttpKit wiring: one live request succeeds through the retry wrapper ---
        ServerSocket server = new ServerSocket(0);
        AtomicInteger accepted = new AtomicInteger();
        Thread serve = new Thread(() -> {
            try {
                java.net.Socket s = server.accept();
                accepted.incrementAndGet();
                java.io.InputStream in = s.getInputStream();
                byte[] buf = new byte[1024];
                // read the request head, then answer one small page
                int n;
                long deadline = System.currentTimeMillis() + 3000;
                String head = "";
                while (System.currentTimeMillis() < deadline && !head.contains("\r\n\r\n")) {
                    n = in.read(buf);
                    if (n <= 0) break;
                    head += new String(buf, 0, n, java.nio.charset.StandardCharsets.US_ASCII);
                }
                byte[] body = "hi".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
                String response = "HTTP/1.1 200 OK\r\nContent-Length: " + body.length
                        + "\r\nConnection: close\r\n\r\n";
                s.getOutputStream().write(response.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                s.getOutputStream().write(body);
                s.getOutputStream().flush();
                s.close();
            } catch (IOException ignored) { }
        });
        serve.setDaemon(true);
        serve.start();
        try {
            HttpKit.Response r = HttpKit.send("GET", "http://127.0.0.1:" + server.getLocalPort() + "/", null, null);
            check(r.code == 200 && "hi".equals(r.body()), "HttpKit reaches the server through HttpRetry");
            check(accepted.get() == 1, "a healthy request is not retried: " + accepted.get());
        } finally {
            server.close();
        }
        System.out.println("Http retry tests passed");
    }
}
