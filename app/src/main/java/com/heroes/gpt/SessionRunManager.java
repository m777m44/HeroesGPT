package com.heroes.gpt;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * Thread-safe per-session run leases. A session can have one active lease, while separate
 * sessions may execute concurrently on the supplied executor. Callers must bind all of a
 * task's I/O and callbacks to its lease; this class alone does not isolate legacy code.
 */
public final class SessionRunManager {
    public enum State { QUEUED, RUNNING, STOPPING, COMPLETED, CANCELLED, FAILED }

    public interface Work { void run(Run run) throws Exception; }

    public static final class Run {
        public final String sessionId;
        private final List<AutoCloseable> cancelResources = new ArrayList<>();
        private State state = State.QUEUED;
        private boolean cancelled;
        private String failure = "";

        private Run(String sessionId) { this.sessionId = sessionId; }

        public synchronized State state() { return state; }
        public synchronized boolean isCancelled() { return cancelled; }
        public synchronized String failure() { return failure; }
        private synchronized boolean isTerminal() {
            return state == State.COMPLETED || state == State.CANCELLED || state == State.FAILED;
        }

        /** Register a run-owned resource to be closed on cancellation. */
        public void register(AutoCloseable resource) {
            if (resource == null) return;
            boolean closeNow;
            synchronized (this) {
                closeNow = cancelled || isTerminal();
                if (!closeNow) cancelResources.add(resource);
            }
            if (closeNow) closeQuietly(resource);
        }

        /** Unregister a resource once its owner has finished using it. */
        public synchronized void unregister(AutoCloseable resource) { cancelResources.remove(resource); }

        /** Cooperatively stop only this run and close its registered I/O resources. */
        public boolean cancel() {
            List<AutoCloseable> resources;
            synchronized (this) {
                if (isTerminal() || cancelled) return false;
                cancelled = true;
                state = State.STOPPING;
                resources = new ArrayList<>(cancelResources);
                cancelResources.clear();
            }
            for (AutoCloseable resource : resources) closeQuietly(resource);
            return true;
        }

        private synchronized boolean start() {
            if (cancelled) return false;
            state = State.RUNNING;
            return true;
        }

        private synchronized void finish(Throwable error) {
            if (isTerminal()) return;
            failure = error == null ? "" : String.valueOf(error.getMessage());
            state = cancelled ? State.CANCELLED : error == null ? State.COMPLETED : State.FAILED;
            cancelResources.clear();
        }

        private static void closeQuietly(AutoCloseable resource) {
            try { resource.close(); } catch (Exception ignored) { }
        }
    }

    private final Executor executor;
    private final ConcurrentHashMap<String, Run> sessions = new ConcurrentHashMap<>();

    public SessionRunManager(Executor executor) {
        if (executor == null) throw new IllegalArgumentException("executor is required");
        this.executor = executor;
    }

    public Run start(String sessionId, Work work) {
        if (sessionId == null || sessionId.trim().isEmpty() || work == null)
            throw new IllegalArgumentException("session and work are required");
        final String key = sessionId.trim();
        final Run run = new Run(key);
        sessions.compute(key, (id, prior) -> {
            if (prior != null && !prior.isTerminal())
                throw new IllegalStateException("session already running");
            return run;
        });
        try {
            executor.execute(() -> {
                Throwable error = null;
                try {
                    if (run.start()) work.run(run);
                } catch (Throwable t) { error = t; }
                finally { run.finish(error); }
            });
        } catch (RuntimeException error) {
            run.finish(error);
            throw error;
        }
        return run;
    }

    public Run get(String sessionId) {
        return sessionId == null ? null : sessions.get(sessionId.trim());
    }

    public boolean cancel(String sessionId) {
        Run run = get(sessionId);
        return run != null && run.cancel();
    }

    /** A running or stopping lease cannot be forgotten and replaced. */
    public boolean forget(String sessionId) {
        Run run = get(sessionId);
        return run != null && run.isTerminal() && sessions.remove(run.sessionId, run);
    }
}
