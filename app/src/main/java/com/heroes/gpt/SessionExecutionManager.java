package com.heroes.gpt;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * v63 (pack 3.8): the per-conversation execution registry.
 *
 * <p>Every conversation that is running right now owns exactly one {@link SessionState} here,
 * keyed by its session/chat id — never a single "current session" field. The state carries
 * everything that used to live in activity-level singletons: the cancellable job handles, the
 * live progress line the sidebar badge shows, the plan text, the rolling terminal buffer, the
 * PRoot process and the streaming socket of that one session. Two sessions therefore cannot
 * see each other's progress, plan or output.</p>
 *
 * <p>{@link LiveRuns} is now a thin facade over this class, so the history badge and the
 * engine share one source of truth. Deleting a session cancels its jobs, kills its sandbox
 * process and (with {@link #remove}) purges its temporary files, so nothing keeps running or
 * leaks after the chat is gone.</p>
 *
 * Pure Java (no android.* imports) so the JVM suite can drive it with real threads.
 */
public final class SessionExecutionManager {

    /** One cancellable unit of background work bound to a session (thread, socket, PRoot). */
    public interface Job {
        void cancel();
    }

    /** Everything one executing conversation owns. Fields are volatile: read from the UI. */
    public static final class SessionState {
        public final String sessionId;
        public final long startedAt = System.currentTimeMillis();
        /** Live one-liner for the sidebar (e.g. "building APK · 41%"). */
        volatile String progress = "";
        /** Current plan text of this session only. */
        volatile String plan = "";
        /** Rolling terminal output of this session only. */
        final StringBuilder terminalBuffer = new StringBuilder();
        /** PRoot/sandbox process of this session; killed on cancel. */
        volatile Process sandboxProcess;
        /** Streaming transport of this session (opaque: a socket, a connection, …). */
        volatile Object streamingSocket;
        private volatile boolean running = true;
        private final List<Job> jobs = new ArrayList<>();

        private SessionState(String sessionId) {
            this.sessionId = sessionId == null ? "" : sessionId;
        }

        public boolean isRunning() {
            return running;
        }

        public String progress() {
            return progress == null ? "" : progress;
        }

        public String plan() {
            return plan == null ? "" : plan;
        }

        public String terminalText() {
            synchronized (terminalBuffer) {
                return terminalBuffer.toString();
            }
        }

        public void appendTerminal(String line) {
            if (line == null || line.isEmpty()) return;
            synchronized (terminalBuffer) {
                if (terminalBuffer.length() > 256 * 1024) terminalBuffer.delete(0, 128 * 1024);
                terminalBuffer.append(line);
                if (!line.endsWith("\n")) terminalBuffer.append('\n');
            }
        }
    }

    private static final ConcurrentHashMap<String, SessionState> STATES = new ConcurrentHashMap<>();

    private SessionExecutionManager() { }

    /**
     * Marks {@code sessionId} as running and returns its state (created on first use).
     * Calling it twice for the same session keeps the existing state — a re-sent message in
     * the same chat joins the session that is already there instead of duplicating it.
     */
    public static SessionState begin(String sessionId) {
        if (sessionId == null || sessionId.trim().isEmpty()) return null;
        SessionState created = new SessionState(sessionId);
        SessionState existing = STATES.putIfAbsent(sessionId, created);
        SessionState state = existing != null ? existing : created;
        state.running = true;
        return state;
    }

    /** The live state of one session, or null when it is not executing. */
    public static SessionState get(String sessionId) {
        if (sessionId == null) return null;
        SessionState s = STATES.get(sessionId);
        return s != null && s.running ? s : null;
    }

    public static boolean isRunning(String sessionId) {
        return get(sessionId) != null;
    }

    /** Progress line of a running session ("" when unknown) — for the sidebar live badge. */
    public static String progressOf(String sessionId) {
        SessionState s = get(sessionId);
        return s == null ? "" : s.progress();
    }

    /** Every session id currently executing, in no particular order. */
    public static List<String> runningSessions() {
        List<String> out = new ArrayList<>();
        for (SessionState s : STATES.values()) if (s.running) out.add(s.sessionId);
        return out;
    }

    /** True when at least one session is executing. */
    public static boolean anyRunning() {
        return !runningSessions().isEmpty();
    }

    /**
     * Binds a cancellable job to a session. If the session already finished (or never
     * existed), the job is cancelled immediately so nothing can outlive its chat.
     */
    public static void attachJob(String sessionId, Job job) {
        if (job == null || sessionId == null) return;
        SessionState s = STATES.get(sessionId);
        if (s == null || !s.running) {
            try {
                job.cancel();
            } catch (Throwable ignored) { }
            return;
        }
        synchronized (s.jobs) {
            if (!s.running) {
                try {
                    job.cancel();
                } catch (Throwable ignored) { }
                return;
            }
            s.jobs.add(job);
        }
    }

    /** Ends the session normally: jobs are released (not cancelled), state is dropped. */
    public static void finish(String sessionId) {
        if (sessionId == null) return;
        STATES.remove(sessionId);
    }

    /**
     * Cancels everything bound to the session — jobs, sandbox process, streaming socket —
     * then drops its state. Returns true when something was actually cancelled.
     */
    public static boolean cancel(String sessionId) {
        if (sessionId == null) return false;
        SessionState s = STATES.remove(sessionId);
        if (s == null) return false;
        return cancelState(s);
    }

    /**
     * Deleting a chat: cancel its execution and purge its temporary files so no process,
     * job or byte of scratch data survives the conversation.
     */
    public static boolean remove(String sessionId, File tempDir) {
        boolean cancelled = cancel(sessionId);
        if (tempDir != null && tempDir.exists()) cancelled |= deleteRecursively(tempDir);
        return cancelled;
    }

    /** Cancels and forgets every session — used when the app tears the engine down. */
    public static void clearAll() {
        for (String id : runningSessions()) cancel(id);
        STATES.clear();
    }

    private static boolean cancelState(SessionState s) {
        boolean did = false;
        List<Job> copy;
        synchronized (s.jobs) {
            s.running = false;
            copy = new ArrayList<>(s.jobs);
            s.jobs.clear();
        }
        for (Job job : copy) {
            try {
                job.cancel();
                did = true;
            } catch (Throwable ignored) { }
        }
        Process p = s.sandboxProcess;
        if (p != null) {
            try {
                p.destroy();
                did = true;
            } catch (Throwable ignored) { }
            s.sandboxProcess = null;
        }
        Object sock = s.streamingSocket;
        if (sock instanceof java.io.Closeable) {
            try {
                ((java.io.Closeable) sock).close();
                did = true;
            } catch (Throwable ignored) { }
        }
        s.streamingSocket = null;
        return did;
    }

    /** Recursive delete that never throws — best effort purge of a session's scratch space. */
    static boolean deleteRecursively(File root) {
        if (root == null || !root.exists()) return false;
        File[] children = root.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        return root.delete() || !root.exists();
    }

    /** Test hook: how many states are tracked (running or not). */
    static int size() {
        return STATES.size();
    }

    /** Test hook: states currently tracked. */
    static Collection<SessionState> all() {
        return STATES.values();
    }
}
