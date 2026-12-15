package com.heroes.gpt;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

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
    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();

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
        if (l != null) deliver(l, e);
        for (Listener subscriber : LISTENERS) if (subscriber != l) deliver(subscriber, e);
        return true;
    }

    public static void setListener(Listener l) {
        listener = l;
    }

    /** Independent listeners can be removed without detaching another screen. */
    public static void addListener(Listener l) {
        if (l != null) LISTENERS.addIfAbsent(l);
    }

    public static void removeListener(Listener l) {
        if (l != null) LISTENERS.remove(l);
    }

    private static void deliver(Listener l, Event event) {
        try { l.onEvent(event); } catch (Throwable ignored) { }
    }

    /** Empty session IDs never match: unscoped events are not a conversation's events. */
    public static boolean belongsTo(Event event, String session) {
        return event != null && session != null && !session.trim().isEmpty()
                && session.equals(event.session);
    }

    /** Recent events for one exact session, newest last. */
    public static Event[] recent(String session) {
        if (session == null || session.trim().isEmpty()) return new Event[0];
        List<Event> events = new ArrayList<>();
        synchronized (LOCK) {
            for (Event event : RECENT) if (belongsTo(event, session)) events.add(event);
        }
        return events.toArray(new Event[0]);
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
