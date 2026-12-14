package com.heroes.gpt;

import java.util.concurrent.ConcurrentHashMap;

/**
 * v52: tracks which conversations currently have a live background run, so the history
 * list can show a live badge while the user reads another chat.
 */
public final class LiveRuns {

    private static final ConcurrentHashMap<String, Long> ACTIVE = new ConcurrentHashMap<>();

    private LiveRuns() { }

    public static void setActive(String chatId) {
        if (chatId != null && !chatId.trim().isEmpty()) {
            ACTIVE.put(chatId, System.currentTimeMillis());
        }
    }

    public static void clear(String chatId) {
        if (chatId != null) ACTIVE.remove(chatId);
    }

    public static boolean isActive(String chatId) {
        return chatId != null && ACTIVE.containsKey(chatId);
    }

    public static void clearAll() {
        ACTIVE.clear();
    }
}
