package com.heroes.gpt;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** v63 (pack 3.8): parallel sessions stay isolated; delete cancels jobs and purges files. */
public final class SessionExecutionManagerTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    public static void main(String[] args) throws Exception {
        // --- two conversations run at once and cannot see each other's state ---
        SessionExecutionManager.SessionState a = SessionExecutionManager.begin("chat-a");
        SessionExecutionManager.SessionState b = SessionExecutionManager.begin("chat-b");
        check(a != null && b != null && a != b, "each session owns its own state");
        check(SessionExecutionManager.isRunning("chat-a") && SessionExecutionManager.isRunning("chat-b"),
                "both are running in parallel");
        check(SessionExecutionManager.size() == 2, "exactly two tracked sessions");

        a.progress = "building APK · 41%";
        a.plan = "step 1";
        a.appendTerminal("A: compiling");
        b.plan = "step 9";
        b.appendTerminal("B: linting");
        check("building APK · 41%".equals(SessionExecutionManager.progressOf("chat-a")),
                "progress belongs to its session");
        check("".equals(SessionExecutionManager.progressOf("chat-b")),
                "session B does not see A's progress");
        check(a.terminalText().contains("A: compiling") && !a.terminalText().contains("B:"),
                "terminal buffers are isolated");
        check("step 1".equals(a.plan) && "step 9".equals(b.plan), "plans are isolated");

        // Re-beginning the same session joins it instead of duplicating or resetting it.
        check(SessionExecutionManager.begin("chat-a") == a, "begin is idempotent for a live session");
        check(SessionExecutionManager.begin(null) == null && SessionExecutionManager.begin("  ") == null,
                "blank sessions are ignored");

        // --- sidebar listing ---
        List<String> running = SessionExecutionManager.runningSessions();
        check(running.size() == 2 && running.contains("chat-a") && running.contains("chat-b"),
                "both live sessions are listed for the history badge");

        // --- jobs are bound to their session; finishing releases the state ---
        AtomicBoolean jobCancelled = new AtomicBoolean(false);
        SessionExecutionManager.attachJob("chat-a", () -> jobCancelled.set(true));
        SessionExecutionManager.finish("chat-a");
        check(!SessionExecutionManager.isRunning("chat-a"), "finished session is no longer live");
        check(SessionExecutionManager.isRunning("chat-b"), "finishing A does not touch B");
        check(!jobCancelled.get(), "a normal finish does not cancel the job");

        // A job attached to an unknown/finished session is cancelled immediately (no leak).
        AtomicBoolean orphanCancelled = new AtomicBoolean(false);
        SessionExecutionManager.attachJob("chat-gone", () -> orphanCancelled.set(true));
        check(orphanCancelled.get(), "orphan jobs never outlive their session");

        // --- cancel: every bound job runs, the sandbox process dies, state is dropped ---
        SessionExecutionManager.SessionState c = SessionExecutionManager.begin("chat-c");
        CountDownLatch latch = new CountDownLatch(2);
        AtomicBoolean j1 = new AtomicBoolean(false);
        AtomicBoolean j2 = new AtomicBoolean(false);
        SessionExecutionManager.attachJob("chat-c", () -> { j1.set(true); latch.countDown(); });
        SessionExecutionManager.attachJob("chat-c", () -> { j2.set(true); latch.countDown(); });
        Process sleep = new ProcessBuilder("sleep", "30").start();
        c.sandboxProcess = sleep;
        check(SessionExecutionManager.cancel("chat-c"), "cancel reports work it stopped");
        check(latch.await(2, TimeUnit.SECONDS) && j1.get() && j2.get(), "every job of the session was cancelled");
        Thread.sleep(150);
        check(!sleep.isAlive(), "the session's sandbox process was destroyed");
        check(!SessionExecutionManager.isRunning("chat-c"), "cancelled session is gone");
        check(!SessionExecutionManager.cancel("chat-c"), "cancelling twice is a no-op");

        // --- deleting a chat purges its temporary files too ---
        File tmp = Files.createTempDirectory("heroes-session").toFile();
        File scratch = new File(tmp, "scratch");
        scratch.mkdirs();
        Files.write(new File(scratch, "out.log").toPath(), "x".getBytes(StandardCharsets.UTF_8));
        SessionExecutionManager.begin("chat-d");
        check(SessionExecutionManager.remove("chat-d", tmp), "remove cancels and purges");
        check(!tmp.exists(), "the session's temp directory is gone");
        check(!SessionExecutionManager.isRunning("chat-d"), "removed session is not running");

        // --- clearAll (teardown) stops everything ---
        SessionExecutionManager.begin("chat-e");
        SessionExecutionManager.clearAll();
        check(SessionExecutionManager.size() == 0 && !SessionExecutionManager.anyRunning(),
                "teardown empties the registry");

        // --- the facade keeps the old LiveRuns contract ---
        LiveRuns.setActive("chat-f");
        check(LiveRuns.isActive("chat-f"), "LiveRuns facade reports the live run");
        LiveRuns.clear("chat-f");
        check(!LiveRuns.isActive("chat-f"), "LiveRuns facade clears it");
        LiveRuns.setActive(null);
        LiveRuns.setActive("   ");
        check(!LiveRuns.isActive(null), "blank ids stay ignored");
        LiveRuns.setActive("chat-g");
        LiveRuns.clearAll();
        check(!LiveRuns.isActive("chat-g"), "clearAll stops every facade entry");

        System.out.println("Session execution manager tests passed");
    }
}
