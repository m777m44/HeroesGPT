package com.heroes.gpt;

import java.net.SocketTimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class AttemptDeadlineTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    public static void main(String[] args) throws Exception {
        monitorRules();
        fastAnswerAndFailurePassThrough();
        silentProviderIsAbandoned();
        streamingAnswerMayTakeLong();
        stalledStreamIsAbandoned();
        blockingRequestMayStaySilent();
        stopEndsTheAttempt();
        hungHttpConnectionIsReleased();
        keepAliveOnlyServerIsAbandoned();
        System.out.println("Attempt deadline tests passed");
    }

    private static void monitorRules() {
        long[] now = {0};
        AttemptDeadline.Monitor m = new AttemptDeadline.Monitor(1_000, 5_000, () -> now[0]);
        now[0] = 1_000;
        check(!m.overdue(), "exactly at the limit is still allowed");
        now[0] = 1_001;
        check(m.overdue() && !m.started(), "silent past the first-byte limit");

        // Keep-alive bytes extend the wait for the first answer, but only to twice the limit.
        now[0] = 0;
        m = new AttemptDeadline.Monitor(1_000, 5_000, () -> now[0]);
        now[0] = 900; m.alive();
        now[0] = 1_500;
        check(!m.overdue(), "keep-alives extend the first-byte wait");
        now[0] = 1_800; m.alive();
        now[0] = 2_000; m.alive();
        check(!m.overdue(), "allowed up to twice the limit");
        now[0] = 2_001; m.alive();
        check(m.overdue(), "keep-alives cannot hold an attempt open forever");

        // Once the answer streams, only the stall limit applies.
        now[0] = 0;
        m = new AttemptDeadline.Monitor(1_000, 5_000, () -> now[0]);
        now[0] = 500; m.progress();
        check(m.started(), "started after the first answer event");
        now[0] = 5_400;
        check(!m.overdue(), "stall limit applies while streaming");
        m.progress();
        now[0] = 10_300;
        check(!m.overdue(), "every event resets the stall timer");
        now[0] = 10_401;
        check(m.overdue(), "stalled stream");

        // A blocking request has its own limit that progress() does not shorten.
        now[0] = 0;
        m = new AttemptDeadline.Monitor(1_000, 5_000, () -> now[0]);
        m.expectSilence(240_000);
        now[0] = 200_000;
        check(!m.overdue(), "blocking call may stay silent");
        m.alive();
        now[0] = 240_001;
        check(m.overdue(), "blocking limit still applies");
    }

    private static void fastAnswerAndFailurePassThrough() throws Exception {
        AtomicBoolean aborted = new AtomicBoolean();
        String out = AttemptDeadline.run(new AttemptDeadline.Monitor(5_000, 5_000), () -> false,
                () -> aborted.set(true), () -> "answer");
        check("answer".equals(out) && !aborted.get(), "fast answer returned without abort");
        Exception original = new Exception("HTTP 429 quota");
        try {
            AttemptDeadline.run(new AttemptDeadline.Monitor(5_000, 5_000), () -> false, () -> { }, () -> { throw original; });
            throw new AssertionError("failure swallowed");
        } catch (Exception e) {
            check(e == original, "provider failure is passed through unchanged");
        }
    }

    private static void silentProviderIsAbandoned() throws Exception {
        AtomicBoolean aborted = new AtomicBoolean();
        AtomicBoolean interrupted = new AtomicBoolean();
        AttemptDeadline.Monitor monitor = new AttemptDeadline.Monitor(300, 5_000);
        long started = System.nanoTime();
        try {
            AttemptDeadline.run(monitor, () -> false, () -> aborted.set(true), () -> {
                try { Thread.sleep(60_000); } catch (InterruptedException e) { interrupted.set(true); }
                return "too late";
            });
            throw new AssertionError("hung provider was not abandoned");
        } catch (SocketTimeoutException expected) {
            long tookMs = (System.nanoTime() - started) / 1_000_000;
            check(tookMs >= 300 && tookMs < 5_000, "abandoned near the first-byte limit: " + tookMs);
            check(NetworkFailure.classify(expected) == NetworkFailure.Kind.TIMEOUT, "classified as a timeout");
            check(aborted.get() && monitor.abandoned(), "transport is torn down");
        }
        Thread.sleep(100);
        check(interrupted.get(), "worker is interrupted");
    }

    private static void streamingAnswerMayTakeLong() throws Exception {
        AttemptDeadline.Monitor monitor = new AttemptDeadline.Monitor(300, 1_500);
        AtomicInteger events = new AtomicInteger();
        String out = AttemptDeadline.run(monitor, () -> false, () -> { }, () -> {
            for (int i = 0; i < 16; i++) { // 1.6 s in total: far longer than the first-byte limit
                Thread.sleep(100);
                monitor.progress();
                events.incrementAndGet();
            }
            return "long answer";
        });
        check("long answer".equals(out) && events.get() == 16, "a streaming answer is never cut by the first-byte limit");
    }

    private static void stalledStreamIsAbandoned() throws Exception {
        AttemptDeadline.Monitor monitor = new AttemptDeadline.Monitor(2_000, 400);
        try {
            AttemptDeadline.run(monitor, () -> false, () -> { }, () -> {
                monitor.progress();
                try { Thread.sleep(60_000); } catch (InterruptedException ignored) { }
                return "late";
            });
            throw new AssertionError("stalled stream was not abandoned");
        } catch (SocketTimeoutException expected) {
            check(expected.getMessage().contains("stalled"), "stall is named");
        }
    }

    private static void blockingRequestMayStaySilent() throws Exception {
        AttemptDeadline.Monitor monitor = new AttemptDeadline.Monitor(200, 200);
        String out = AttemptDeadline.run(monitor, () -> false, () -> { }, () -> {
            monitor.expectSilence(10_000);
            Thread.sleep(900);
            return "blocking answer";
        });
        check("blocking answer".equals(out), "a blocking request is not cut by the streaming limits");
    }

    /** Real sockets: a server that accepts the request and then never answers. */
    private static void hungHttpConnectionIsReleased() throws Exception {
        try (java.net.ServerSocket server = new java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress())) {
            Thread acceptor = new Thread(() -> {
                try (java.net.Socket client = server.accept()) {
                    client.getInputStream().read(new byte[4096]);
                    Thread.sleep(30_000);
                } catch (Exception ignored) { }
            });
            acceptor.setDaemon(true);
            acceptor.start();
            java.net.HttpURLConnection[] holder = new java.net.HttpURLConnection[1];
            java.util.concurrent.CountDownLatch workerDone = new java.util.concurrent.CountDownLatch(1);
            AttemptDeadline.Monitor monitor = new AttemptDeadline.Monitor(500, 500);
            long started = System.nanoTime();
            try {
                AttemptDeadline.run(monitor, () -> false,
                        () -> { if (holder[0] != null) holder[0].disconnect(); },
                        () -> {
                            try {
                                java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                                        new java.net.URL("http://127.0.0.1:" + server.getLocalPort() + "/v1/chat").openConnection();
                                holder[0] = conn;
                                conn.setConnectTimeout(30_000);
                                conn.setReadTimeout(240_000); // the socket timeout alone would wait 4 minutes
                                return String.valueOf(conn.getResponseCode());
                            } finally {
                                workerDone.countDown();
                            }
                        });
                throw new AssertionError("hung connection was not abandoned");
            } catch (SocketTimeoutException expected) {
                long tookMs = (System.nanoTime() - started) / 1_000_000;
                check(tookMs < 5_000, "caller released long before the socket timeout: " + tookMs);
            }
            check(workerDone.await(5, java.util.concurrent.TimeUnit.SECONDS),
                    "disconnect() unblocks the worker so no thread is leaked");
        }
    }

    /** Real sockets: a server that only ever sends SSE keep-alive comments. */
    private static void keepAliveOnlyServerIsAbandoned() throws Exception {
        try (java.net.ServerSocket server = new java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress())) {
            Thread acceptor = new Thread(() -> {
                try (java.net.Socket client = server.accept()) {
                    client.getInputStream().read(new byte[4096]);
                    java.io.OutputStream out = client.getOutputStream();
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nConnection: close\r\n\r\n".getBytes("UTF-8"));
                    for (int i = 0; i < 600; i++) {
                        out.write(": keep-alive\n\n".getBytes("UTF-8"));
                        out.flush();
                        Thread.sleep(50);
                    }
                } catch (Exception ignored) { }
            });
            acceptor.setDaemon(true);
            acceptor.start();
            java.net.HttpURLConnection[] holder = new java.net.HttpURLConnection[1];
            AttemptDeadline.Monitor monitor = new AttemptDeadline.Monitor(600, 600);
            AtomicInteger chunks = new AtomicInteger();
            long started = System.nanoTime();
            try {
                AttemptDeadline.run(monitor, () -> false,
                        () -> { if (holder[0] != null) holder[0].disconnect(); },
                        () -> {
                            java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                                    new java.net.URL("http://127.0.0.1:" + server.getLocalPort() + "/v1/chat").openConnection();
                            holder[0] = conn;
                            conn.setReadTimeout(60_000); // never fires: bytes keep arriving
                            java.io.InputStream in = conn.getInputStream();
                            byte[] buf = new byte[512];
                            while (in.read(buf) > 0) {
                                monitor.alive(); // same rule as the app's stream readers
                                chunks.incrementAndGet();
                            }
                            return "";
                        });
                throw new AssertionError("keep-alive only stream was not abandoned");
            } catch (SocketTimeoutException expected) {
                long tookMs = (System.nanoTime() - started) / 1_000_000;
                check(chunks.get() > 3, "keep-alives were received");
                check(tookMs >= 600 && tookMs < 6_000, "abandoned at about twice the first-byte limit: " + tookMs);
            }
        }
    }

    private static void stopEndsTheAttempt() throws Exception {
        AtomicBoolean stop = new AtomicBoolean();
        AtomicBoolean aborted = new AtomicBoolean();
        new Thread(() -> {
            try { Thread.sleep(250); } catch (InterruptedException ignored) { }
            stop.set(true);
        }).start();
        long started = System.nanoTime();
        try {
            AttemptDeadline.run(new AttemptDeadline.Monitor(60_000, 60_000), stop::get, () -> aborted.set(true), () -> {
                try { Thread.sleep(60_000); } catch (InterruptedException ignored) { }
                return "late";
            });
            throw new AssertionError("stop ignored");
        } catch (java.io.IOException expected) {
            long tookMs = (System.nanoTime() - started) / 1_000_000;
            check("GENERATION_STOPPED".equals(expected.getMessage()) && aborted.get() && tookMs < 5_000,
                    "stop is honoured immediately: " + tookMs);
            check(NetworkFailure.classify(expected) == NetworkFailure.Kind.STOPPED, "classified as stopped");
        }
    }
}
