package com.heroes.gpt;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * v54 (Buddy parity): in-app event tunnel for agent helpers running inside the HEROES Linux
 * sandbox. {@code buddy-run} streams JSON events (stage, chunk, done, error) to
 * {@code POST http://127.0.0.1:8765/event}; BuddyMcpServer feeds them here and whoever is on
 * screen (console, bubble, terminal) can subscribe.
 */
public final class AgentEventBus {

    /** A single streamed event from a sandbox agent run. */
    public static final class Event {
        public final String session;
        public final String type;
        public final String payload;
        public final long at;

        Event(String session, String type, String payload, long at) {
            this.session = session;
            this.type = type;
            this.payload = payload;
            this.at = at;
        }
    }

    public interface Listener {
        void onEvent(Event e);
    }

    private static final Object LOCK = new Object();
    private static final Deque<Event> RECENT = new ArrayDeque<>();
    private static volatile Listener listener;

    private AgentEventBus() { }

    /** Called by BuddyMcpServer for every POST /event. Returns true when accepted. */
    public static boolean post(String session, String type, String payload) {
        if (type == null || type.isEmpty()) return false;
        Event e = new Event(session == null ? "" : session, type,
                payload == null ? "" : payload, System.currentTimeMillis());
        synchronized (LOCK) {
            RECENT.addLast(e);
            while (RECENT.size() > 200) RECENT.removeFirst();
        }
        Listener l = listener;
        if (l != null) {
            try {
                l.onEvent(e);
            } catch (Throwable ignored) { }
        }
        return true;
    }

    public static void setListener(Listener l) {
        listener = l;
    }

    /** Last events (newest last), for screens that just opened. */
    public static Event[] recent() {
        synchronized (LOCK) {
            return RECENT.toArray(new Event[0]);
        }
    }

    /** Latest event summary line for the status strip, or null. */
    public static String latestLine() {
        synchronized (LOCK) {
            if (RECENT.isEmpty()) return null;
            Event e = RECENT.getLast();
            String p = e.payload == null ? "" : e.payload.replace('\n', ' ').trim();
            if (p.length() > 120) p = p.substring(0, 120) + "…";
            return "[buddy-run · " + e.type + "] " + p;
        }
    }
}
