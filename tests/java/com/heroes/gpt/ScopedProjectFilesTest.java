package com.heroes.gpt;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class ScopedProjectFilesTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        CountDownLatch entered = new CountDownLatch(2), proceed = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Thread a = worker("A", entered, proceed, error);
        Thread b = worker("B", entered, proceed, error);
        a.start(); b.start();
        check(entered.await(5, TimeUnit.SECONDS), "both scopes entered");
        proceed.countDown(); a.join(5000); b.join(5000);
        check(!a.isAlive() && !b.isAlive(), "workers finished");
        if (error.get() != null) throw new AssertionError(error.get());
        check(ScopedProjectFiles.current() == null, "main thread unaffected");
        try (ScopedProjectFiles.Binding outer = ScopedProjectFiles.open(() -> Collections.singletonMap("id", "outer"), null)) {
            try (ScopedProjectFiles.Binding inner = ScopedProjectFiles.open(null, null)) {
                check(ScopedProjectFiles.current() == inner && inner.source == null,
                        "null scoped source does not fall back to another session");
            }
            check(ScopedProjectFiles.current() == outer, "nested scope restored");
        }
        check(ScopedProjectFiles.current() == null, "scope cleared");
        System.out.println("Scoped project files tests passed");
    }
    private static Thread worker(String id, CountDownLatch entered, CountDownLatch proceed,
                                 AtomicReference<Throwable> error) {
        return new Thread(() -> {
            try (ScopedProjectFiles.Binding scope = ScopedProjectFiles.open(
                    () -> Collections.singletonMap("id", id), files -> {
                        if (!id.equals(files.get("id"))) throw new AssertionError("wrong sink");
                    })) {
                entered.countDown();
                check(proceed.await(5, TimeUnit.SECONDS), "start barrier");
                Map<String, String> files = ScopedProjectFiles.current().source.files();
                check(id.equals(files.get("id")), "wrong project source");
                ScopedProjectFiles.current().sink.write(files);
            } catch (Throwable t) { error.compareAndSet(null, t); }
        }, "project-" + id);
    }
}
