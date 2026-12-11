package com.heroes.gpt;

import java.net.SocketTimeoutException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * Hard wall-clock limit for one provider attempt.
 *
 * Socket timeouts alone do not bound an attempt: a DNS lookup cannot be timed
 * out, a host with several addresses multiplies the connect timeout, and a
 * keep-alive connection can stay open without ever sending an answer. The
 * attempt therefore runs on a worker thread while the caller watches for
 * progress; when the provider stays silent for too long the caller abandons
 * the attempt and the relay moves on to the next provider.
 */
final class AttemptDeadline {
    interface Body { String call() throws Exception; }

    /** Progress shared between the worker (transport) and the watching caller. */
    static final class Monitor {
        private final LongSupplier clock;
        private final long firstByteMs;
        private final long stallMs;
        private final long startedAt;
        private volatile long lastProgressAt;
        private volatile long silenceLimitMs;
        private volatile boolean started;
        private volatile boolean pinned;
        private volatile boolean abandoned;

        Monitor(long firstByteMs, long stallMs) {
            this(firstByteMs, stallMs, System::currentTimeMillis);
        }

        Monitor(long firstByteMs, long stallMs, LongSupplier clock) {
            this.clock = clock;
            this.firstByteMs = firstByteMs;
            this.stallMs = stallMs;
            this.silenceLimitMs = firstByteMs;
            this.startedAt = clock.getAsLong();
            this.lastProgressAt = startedAt;
        }

        /**
         * The provider sent bytes that are not part of the answer yet (keep-alive
         * comments while a request is queued). They prove the connection works, so
         * the first-byte limit is extended — but to at most twice its length, so a
         * provider cannot keep an attempt open forever without answering.
         */
        void alive() {
            if (started || pinned) return;
            lastProgressAt = Math.min(clock.getAsLong(), startedAt + firstByteMs);
        }

        /** A real answer event arrived from the provider. */
        void progress() {
            lastProgressAt = clock.getAsLong();
            if (!started) {
                started = true;
                if (!pinned) silenceLimitMs = stallMs;
            }
        }

        /** A blocking (non-streamed) request legitimately stays silent until it completes. */
        void expectSilence(long limitMs) {
            pinned = true;
            silenceLimitMs = limitMs;
            lastProgressAt = clock.getAsLong();
        }

        boolean started() { return started; }
        boolean abandoned() { return abandoned; }
        long silentForMs() { return clock.getAsLong() - lastProgressAt; }
        boolean overdue() { return silentForMs() > silenceLimitMs; }
    }

    private static final long POLL_MS = 200L;

    private AttemptDeadline() {}

    static String run(Monitor monitor, BooleanSupplier cancelled, Runnable abort, Body body)
            throws Exception {
        final Object[] outcome = new Object[2];
        final CountDownLatch done = new CountDownLatch(1);
        Thread worker = new Thread(() -> {
            try {
                outcome[0] = body.call();
            } catch (Throwable failure) {
                outcome[1] = failure;
            } finally {
                done.countDown();
            }
        }, "heroes-relay-attempt");
        worker.setDaemon(true);
        worker.start();
        try {
            while (!done.await(POLL_MS, TimeUnit.MILLISECONDS)) {
                if (cancelled.getAsBoolean()) {
                    giveUp(monitor, abort, worker);
                    throw new java.io.IOException("GENERATION_STOPPED");
                }
                if (monitor.overdue()) {
                    boolean streaming = monitor.started();
                    giveUp(monitor, abort, worker);
                    throw new SocketTimeoutException(streaming
                            ? "Provider stream stalled (timeout)"
                            : "Provider did not answer before the attempt deadline (timeout)");
                }
            }
        } catch (InterruptedException interrupted) {
            giveUp(monitor, abort, worker);
            Thread.currentThread().interrupt();
            throw new java.io.IOException("GENERATION_STOPPED");
        }
        Object failure = outcome[1];
        if (failure instanceof Exception) throw (Exception) failure;
        if (failure instanceof Throwable) throw new Exception(String.valueOf(failure), (Throwable) failure);
        return (String) outcome[0];
    }

    private static void giveUp(Monitor monitor, Runnable abort, Thread worker) {
        monitor.abandoned = true;
        try { abort.run(); } catch (Throwable ignored) { }
        worker.interrupt();
    }
}
