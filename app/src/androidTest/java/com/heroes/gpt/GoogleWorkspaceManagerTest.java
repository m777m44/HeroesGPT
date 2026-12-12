package com.heroes.gpt;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class GoogleWorkspaceManagerTest {
    private static HttpKit.Response response(int code, String body) {
        HttpKit.Response r = new HttpKit.Response();
        r.code = code; r.bytes = body.getBytes(StandardCharsets.UTF_8); return r;
    }
    private static final class Fake implements GoogleWorkspaceManager.Transport {
        final List<String> calls = new ArrayList<>();
        int uploads;
        String uploadBody, uploadType;
        int driveCode = 200;
        boolean timeout;
        @Override public HttpKit.Response call(String service, String method, String path, String body, String type) {
            calls.add(service + " " + path);
            if (service.equals("google_drive")) return response(driveCode, "{\"files\":[{\"id\":\"f1\",\"name\":\"note.txt\"}]}");
            if (service.equals("google_calendar")) return response(200, "{\"items\":[{\"summary\":\"Appointment\"}]}");
            if (path.contains("messages?")) return response(200, "{\"messages\":[{\"id\":\"m1\"}]}");
            if (path.contains("format=full")) return response(200, "{\"payload\":{\"mimeType\":\"multipart/alternative\",\"parts\":[{\"mimeType\":\"text/plain\",\"body\":{\"data\":\"SGVsbG8\"}}]}}");
            return response(200, "{\"payload\":{\"headers\":[{\"name\":\"subject\",\"value\":\"Invoice\"},{\"name\":\"From\",\"value\":\"Alice\"}]}}");
        }
        @Override public HttpKit.Response upload(String body, String type) throws IOException {
            uploads++; uploadBody = body; uploadType = type;
            if (timeout) throw new IOException("timeout");
            return response(200, "{\"id\":\"created\"}");
        }
    }
    @Test public void driveInboxCalendarAndUpload() throws Exception {
        Fake fake = new Fake(); GoogleWorkspaceManager manager = new GoogleWorkspaceManager(fake);
        assertEquals("note.txt", manager.listDriveFiles().getJSONObject(0).getString("name"));
        assertTrue(fake.calls.get(0).contains("trashed%3Dfalse"));
        JSONArray inbox = manager.checkInbox();
        assertEquals("Invoice", inbox.getJSONObject(0).getString("subject"));
        assertEquals("Alice", inbox.getJSONObject(0).getString("from"));
        assertEquals("Hello", manager.readMessage("m1").getString("text"));
        try { manager.readMessage("../evil"); fail("expected invalid id"); } catch (IllegalArgumentException expected) { }
        assertEquals("Appointment", manager.getUpcomingEvents(5).getJSONObject(0).getString("summary"));
        String calendarPath = fake.calls.get(fake.calls.size() - 1);
        assertTrue(calendarPath.contains("timeMin="));
        assertFalse(calendarPath.contains("2023-01-01"));
        assertEquals("created", manager.openOrCreateFile("test.txt", "hello").getString("id"));
        assertEquals(1, fake.uploads);
        assertTrue(fake.uploadBody.contains("aGVsbG8="));
        assertTrue(fake.uploadType.startsWith("multipart/related; boundary="));
    }
    @Test public void failuresDoNotReplayWritesOrRetryForbiddenReads() throws Exception {
        Fake fake = new Fake(); GoogleWorkspaceManager manager = new GoogleWorkspaceManager(fake);
        fake.driveCode = 403;
        try { manager.listDriveFiles(); fail("expected 403"); } catch (IOException expected) { assertTrue(expected.getMessage().contains("403")); }
        assertEquals(1, fake.calls.size());
        fake.timeout = true;
        try { manager.openOrCreateFile("note.txt", "hi"); fail("expected timeout"); }
        catch (IOException expected) { assertTrue(expected.getMessage().contains("outcome unknown")); }
        assertEquals(1, fake.uploads);
    }
    @Test public void encryptedPreferencesMigrateLegacyWithoutPlaintext() throws Exception {
        android.content.Context context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
        String id = "workspace_test_" + java.util.UUID.randomUUID().toString().replace("-", "");
        String key = "plg_" + id + "_token";
        String secret = "test-token-not-plain";
        Stores.setSetting(context, key, secret);
        assertEquals(secret, GoogleTokenStore.read(context, id, "token"));
        assertEquals("", Stores.setting(context, key));
        java.io.File prefs = new java.io.File(context.getApplicationInfo().dataDir, "shared_prefs/google_workspace_secure.xml");
        String disk = new String(java.nio.file.Files.readAllBytes(prefs.toPath()), StandardCharsets.UTF_8);
        assertFalse(disk.contains(secret));
        GoogleTokenStore.write(context, id, "", "");
    }
    @Test public void retryPolicyIsBoundedAndOnlyReads() {
        assertTrue(WorkspaceRetry.shouldRetry("GET", 429, 1));
        assertTrue(WorkspaceRetry.shouldRetry("GET", 503, 2));
        assertFalse(WorkspaceRetry.shouldRetry("GET", 503, 3));
        assertFalse(WorkspaceRetry.shouldRetry("POST", 503, 1));
        assertFalse(WorkspaceRetry.shouldRetry("GET", 403, 1));
        assertEquals(500, WorkspaceRetry.delayMs(1));
        assertEquals(1000, WorkspaceRetry.delayMs(2));
    }
}
