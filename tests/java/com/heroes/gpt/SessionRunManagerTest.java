package com.heroes.gpt;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class SessionRunManagerTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static boolean waitFor(CountDownLatch latch) throws Exception {
        return latch.await(5, TimeUnit.SECONDS);
    }
    private static void awaitFinished(SessionRunManager.Run run) throws Exception {
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while ((run.state() == SessionRunManager.State.RUNNING
                || run.state() == SessionRunManager.State.QUEUED
                || run.state() == SessionRunManager.State.STOPPING) && System.nanoTime() < limit) {
            Thread.sleep(5);
        }
    }
    public static void main(String[] args) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            SessionRunManager manager = new SessionRunManager(pool);
            CountDownLatch enteredA = new CountDownLatch(1), enteredB = new CountDownLatch(1);
            CountDownLatch releaseA = new CountDownLatch(1), releaseB = new CountDownLatch(1);
            AtomicBoolean aClosed = new AtomicBoolean(false), bClosed = new AtomicBoolean(false);
            SessionRunManager.Run a = manager.start("A", run -> {
                run.register(() -> aClosed.set(true));
                enteredA.countDown(); releaseA.await(5, TimeUnit.SECONDS);
            });
            check(waitFor(enteredA), "A started");
            SessionRunManager.Run b = manager.start("B", run -> {
                run.register(() -> bClosed.set(true));
                enteredB.countDown(); releaseB.await(5, TimeUnit.SECONDS);
            });
            check(waitFor(enteredB), "B starts before A finishes");
            check(manager.get("A") == a && manager.get("B") == b, "runs remain session scoped");
            try { manager.start("A", run -> {}); throw new AssertionError("duplicate accepted"); }
            catch (IllegalStateException expected) { }
            check(manager.cancel("A"), "cancel A exists");
            check(aClosed.get() && !bClosed.get() && a.isCancelled() && !b.isCancelled(),
                    "cancel closes A resource only");
            check(!manager.forget("A"), "cannot forget stopping task");
            releaseB.countDown(); releaseA.countDown();
            awaitFinished(a); awaitFinished(b);
            check(a.state() == SessionRunManager.State.CANCELLED, "A cancelled");
            check(b.state() == SessionRunManager.State.COMPLETED, "B completed");
            check(!manager.cancel("B"), "completed run cannot be cancelled");
            check(manager.forget("A") && manager.get("A") == null, "finished run forgotten");
            SessionRunManager.Run retry = manager.start("A", run -> {});
            awaitFinished(retry);
            check(retry.state() == SessionRunManager.State.COMPLETED, "new A after completion");
            SessionRunManager.Run failure = manager.start("fail", run -> { throw new Exception("expected"); });
            awaitFinished(failure);
            check(failure.state() == SessionRunManager.State.FAILED && "expected".equals(failure.failure()),
                    "failure retained in its own run");
            java.util.List<Runnable> queued = new java.util.ArrayList<>();
            SessionRunManager paused = new SessionRunManager(queued::add);
            AtomicBoolean ran = new AtomicBoolean(false), lateClosed = new AtomicBoolean(false);
            SessionRunManager.Run pending = paused.start("queued", run -> ran.set(true));
            pending.cancel();
            pending.register(() -> lateClosed.set(true));
            check(lateClosed.get() && pending.state() == SessionRunManager.State.STOPPING,
                    "queued cancellation closes late resource");
            queued.get(0).run();
            check(!ran.get() && pending.state() == SessionRunManager.State.CANCELLED,
                    "cancelled queued work does not execute");
            SessionRunManager rejected = new SessionRunManager(command -> {
                throw new java.util.concurrent.RejectedExecutionException("rejected");
            });
            try { rejected.start("R", run -> {}); throw new AssertionError("rejection hidden"); }
            catch (java.util.concurrent.RejectedExecutionException expected) { }
            check(rejected.get("R").state() == SessionRunManager.State.FAILED,
                    "executor rejection releases session");
            System.out.println("Session run manager tests passed");
        } finally { pool.shutdownNow(); }
    }
}
