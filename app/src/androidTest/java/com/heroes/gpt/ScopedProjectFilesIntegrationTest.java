package com.heroes.gpt;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** Verifies AgentTools respects worker-owned sources and sinks on Android. */
@RunWith(AndroidJUnit4.class)
public class ScopedProjectFilesIntegrationTest {
    @Test public void twoWorkersUseOnlyTheirOwnProject() throws Exception {
        CountDownLatch entered = new CountDownLatch(2), go = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread a = worker("A", entered, go, failure);
        Thread b = worker("B", entered, go, failure);
        a.start(); b.start();
        assertTrue(entered.await(10, TimeUnit.SECONDS));
        go.countDown();
        a.join(10000); b.join(10000);
        assertFalse(a.isAlive()); assertFalse(b.isAlive());
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static Thread worker(String id, CountDownLatch entered, CountDownLatch go,
                                 AtomicReference<Throwable> failure) {
        return new Thread(() -> {
            try (ScopedProjectFiles.Binding ignored = ScopedProjectFiles.open(
                    () -> Collections.singletonMap("project.txt", id),
                    values -> assertEquals(id, values.get("project.txt")))) {
                entered.countDown();
                assertTrue(go.await(10, TimeUnit.SECONDS));
                Map<String, String> project = AgentTools.peekChatFiles();
                assertEquals(id, project.get("project.txt"));
                assertEquals(Collections.singletonList("project.txt"), AgentTools.writeChatFiles(project));
                try (ScopedProjectFiles.Binding empty = ScopedProjectFiles.open(null, null)) {
                    assertTrue(AgentTools.peekChatFiles().isEmpty());
                    assertNull(AgentTools.writeChatFiles(project));
                }
                assertEquals(id, AgentTools.peekChatFiles().get("project.txt"));
            } catch (Throwable t) { failure.compareAndSet(null, t); }
        }, "android-project-" + id);
    }
}
