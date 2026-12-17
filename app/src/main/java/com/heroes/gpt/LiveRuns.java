package com.heroes.gpt;

/**
 * v52 → v63: which conversations currently have a live background run, so the history list
 * can show a live badge while the user reads another chat.
 *
 * <p>Since v63 this is a thin facade over {@link SessionExecutionManager} — the badge and the
 * engine's execution state are the same map, so a chat can never show "live" after its run
 * was cancelled, and a deleted chat cannot keep a phantom entry behind.</p>
 */
public final class LiveRuns {

    private LiveRuns() { }

    public static void setActive(String chatId) {
        if (chatId != null && !chatId.trim().isEmpty()) {
            SessionExecutionManager.begin(chatId);
        }
    }

    public static void clear(String chatId) {
        if (chatId != null) SessionExecutionManager.finish(chatId);
    }

    public static boolean isActive(String chatId) {
        return chatId != null && SessionExecutionManager.isRunning(chatId);
    }

    public static void clearAll() {
        SessionExecutionManager.clearAll();
    }
}
