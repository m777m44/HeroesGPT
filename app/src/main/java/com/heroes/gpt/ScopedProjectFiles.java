package com.heroes.gpt;

import java.util.Map;

/** A worker-owned project source/sink binding; it must be closed on the binding thread. */
public final class ScopedProjectFiles {
    public interface Source { Map<String, String> files(); }
    public interface Sink { void write(Map<String, String> files); }

    private static final ThreadLocal<Binding> CURRENT = new ThreadLocal<>();

    public static final class Binding implements AutoCloseable {
        private final Thread owner;
        private final Binding previous;
        public final Source source;
        public final Sink sink;
        private boolean closed;

        private Binding(Source source, Sink sink) {
            this.owner = Thread.currentThread();
            this.previous = CURRENT.get();
            this.source = source;
            this.sink = sink;
        }

        @Override public void close() {
            if (closed) return;
            if (owner != Thread.currentThread() || CURRENT.get() != this)
                throw new IllegalStateException("Project bindings must close in order on their owning thread");
            closed = true;
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    private ScopedProjectFiles() { }

    public static Binding open(Source source, Sink sink) {
        Binding binding = new Binding(source, sink);
        CURRENT.set(binding);
        return binding;
    }

    /** Null means the caller has no binding; a binding may deliberately have no source/sink. */
    public static Binding current() { return CURRENT.get(); }
}
