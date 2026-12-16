package com.heroes.gpt;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** End-to-end checks for the native Titan adapter on a real Android runtime. */
@RunWith(AndroidJUnit4.class)
public class TitanIntegrationTest {
    private String token;
    private String session = "";
    private String base;

    private static final class Reply {
        final int code;
        final byte[] body;
        Reply(int code, byte[] body) { this.code = code; this.body = body; }
        String text() { return new String(body, StandardCharsets.UTF_8); }
        JSONObject json() throws Exception { return new JSONObject(text()); }
    }

    private Reply request(String method, String path, JSONObject body, int expected) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(base + path).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("X-Token", token);
        if (!session.isEmpty()) conn.setRequestProperty("X-Session", session);
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
            OutputStream out = conn.getOutputStream();
            out.write(data);
            out.close();
        }
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        byte[] data = read(in);
        conn.disconnect();
        Reply reply = new Reply(code, data);
        if (code != expected) {
            fail(method + " " + path + " expected " + expected + " but got " + code + ": " + reply.text());
        }
        return reply;
    }

    private JSONObject json(String method, String path, JSONObject body) throws Exception {
        return request(method, path, body, 200).json();
    }

    private JSONArray jsonArray(String method, String path, JSONObject body) throws Exception {
        return new JSONArray(request(method, path, body, 200).text());
    }

    private static byte[] read(InputStream in) throws Exception {
        if (in == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toByteArray();
    }

    private static void write(File file, byte[] data) throws Exception {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        FileOutputStream out = new FileOutputStream(file);
        out.write(data);
        out.close();
    }

    private static JSONObject find(JSONArray rows, String key, String value) throws Exception {
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            if (value.equals(row.optString(key))) return row;
        }
        return null;
    }

    @org.junit.Test
    public void testTitanAdapterAgainstAndroidRuntime() throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();

        // A pre-existing plaintext DB larger than the old 16 MiB read cap must
        // be parsed intact, then safely migrated without destroying its data.
        File legacy = new File(c.getFilesDir(), "titan/db.json");
        StringBuilder large = new StringBuilder();
        large.append("{\"probe\":\"alive\",\"blob\":\"");
        char[] chunk = new char[65536];
        java.util.Arrays.fill(chunk, 'x');
        for (int i = 0; i < 260; i++) large.append(chunk);
        large.append("\"}");
        write(legacy, large.toString().getBytes(StandardCharsets.UTF_8));
        TitanStore.init(c);
        assertEquals("alive", TitanStore.db().optString("probe"));
        assertTrue(TitanStore.db().optString("blob").length() > 16 * 1024 * 1024);
        TitanStore.db().remove("blob");
        TitanStore.save();

        // Agent bridge uses the explicitly named Titan project and fences file data.
        File bridged = TitanStore.safeFile("agent-test", "hello.txt");
        write(bridged, "bridge works".getBytes(StandardCharsets.UTF_8));
        String agentRead = AgentTools.run(c, "titan_workspace", new JSONObject()
                .put("operation", "read").put("project", "agent-test").put("path", "hello.txt"));
        assertTrue(agentRead.contains("bridge works"));
        assertTrue(agentRead.contains("TITAN_WORKSPACE"));
        String escape = AgentTools.run(c, "titan_workspace", new JSONObject()
                .put("operation", "read").put("project", "agent-test").put("path", "../db.json"));
        assertTrue(escape.startsWith("Error:"));
        assertTrue(InstalledReleaseNotes.forVersion(c, "62.0.0").contains("HEROES"));
        assertNotNull(InstalledReleaseNotes.jsonForVersion(c, "62.0.0"));
        assertEquals("", InstalledReleaseNotes.forVersion(c, "55.0.0"));
        assertEquals("", InstalledReleaseNotes.forVersion(c, "44.1.0"));
        assertEquals("echo hi\n", SandboxAutoFix.normalizeScript("\uFEFFecho hi\r\n"));
        assertTrue(SandboxAutoFix.isPermissionOrExecError(126, "Permission denied"));
        assertEquals("debug", HeroesDoctrine.modeFor("fix bug"));
        assertEquals("defend", HeroesDoctrine.modeFor("security"));
        assertTrue(HeroesDoctrine.appBuilderBlueprint().contains("0 إلى 100"));
        assertTrue(HeroesDoctrine.activeBlock("ابنِ تطبيق متجر كامل").contains("مُهندس برومبتات"));
        assertTrue(WandboxCompat.isUnknownCompilerError(500, "Error: Unknown compiler"));

        File oversized = TitanStore.safeFile("agent-test", "large.txt");
        try (java.io.RandomAccessFile largeFile = new java.io.RandomAccessFile(oversized, "rw")) {
            largeFile.setLength(4_000_001L);
        }
        try {
            TitanTools.runNative(c, "agent-test", "replace", new JSONObject()
                    .put("path", "large.txt").put("old", "a").put("new", "b"), new JSONObject());
            fail("oversized replace should not truncate the file");
        } catch (Exception expected) { assertEquals(4_000_001L, oversized.length()); }


        TitanServer server = TitanServer.get(c);
        server.start();
        base = server.baseUrl();
        token = server.url().substring(server.url().indexOf("t=") + 2);

        JSONObject setup = json("POST", "/api/auth/setup", new JSONObject()
                .put("email", "titan@example.com").put("password", "correct horse battery staple"));
        session = setup.getString("session");
        assertFalse(session.isEmpty());

        JSONObject health = json("GET", "/api/health", null);
        assertTrue(health.optBoolean("ok"));
        assertEquals("heroes-backend", health.optString("server"));
        assertEquals("62.0.0", health.optString("version"));

        JSONObject rpcInit = json("POST", "/api/mcp/rpc", new JSONObject()
                .put("jsonrpc", "2.0").put("id", 1).put("method", "initialize"));
        assertEquals("heroes-backend-mcp",
                rpcInit.getJSONObject("result").getJSONObject("serverInfo").optString("name"));
        JSONObject rpcList = json("POST", "/api/mcp/rpc", new JSONObject()
                .put("jsonrpc", "2.0").put("id", 2).put("method", "tools/list"));
        assertTrue(rpcList.getJSONObject("result").getJSONArray("tools").length() >= 20);

        JSONObject boot = json("GET", "/api/app/boot", null);
        assertTrue(boot.getJSONObject("engine").getBoolean("ready"));
        JSONArray local = boot.getJSONArray("local");
        for (int i = 0; i < local.length(); i++) {
            JSONObject row = local.getJSONObject(i);
            if (row.optBoolean("downloaded") && !row.optBoolean("runnable")) {
                assertEquals("none", row.optString("runtime"));
            }
        }
        JSONArray providers = jsonArray("GET", "/api/providers", null);
        for (int i = 0; i < providers.length(); i++) {
            JSONObject provider = providers.getJSONObject(i);
            if (provider.optString("base_url").contains("chat.qwen.ai")) {
                assertEquals("qwen_guest", provider.optString("kind"));
            }
        }

        String project = json("POST", "/api/projects", new JSONObject().put("name", "TitanSmoke"))
                .getString("name");
        assertEquals("TitanSmoke", project);
        String text = "Titan attachment and snapshot round-trip.";
        String encoded = android.util.Base64.encodeToString(
                text.getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
        JSONObject upload = json("POST", "/api/upload", new JSONObject()
                .put("project", project).put("name", "note.txt").put("data", encoded));
        String notePath = upload.getString("path");

        JSONArray files = jsonArray("GET", "/api/files?project=" + project, null);
        assertNotNull(find(files, "path", notePath));
        JSONObject readFile = json("GET", "/api/file?project=" + project
                + "&path=" + java.net.URLEncoder.encode(notePath, "UTF-8"), null);
        assertEquals(text, readFile.optString("text"));
        Reply raw = request("GET", "/api/file/raw?project=" + project
                + "&path=" + java.net.URLEncoder.encode(notePath, "UTF-8"), null, 200);
        assertEquals(text, new String(raw.body, StandardCharsets.UTF_8));

        // A file created after a snapshot must disappear when the snapshot is
        // restored, while the original file remains.
        String snapshot = json("POST", "/api/features/snapshot",
                new JSONObject().put("project", project)).getString("id");
        json("POST", "/api/upload", new JSONObject().put("project", project)
                .put("name", "later.txt").put("data", encoded));
        json("POST", "/api/features/restore", new JSONObject().put("project", project).put("id", snapshot));
        files = jsonArray("GET", "/api/files?project=" + project, null);
        assertNotNull(find(files, "path", notePath));
        assertNull(find(files, "path", "uploads/later.txt"));
        JSONObject sweep = json("POST", "/api/features/sweep", new JSONObject().put("project", project));
        assertTrue(sweep.getInt("scanned") >= 1);
        JSONObject xray = json("POST", "/api/features/xray", new JSONObject().put("project", project));
        assertTrue(xray.getLong("files") >= 1);
        JSONObject backup = json("POST", "/api/features/backup",
                new JSONObject().put("passphrase", "titan smoke passphrase"));
        byte[] backupBytes = android.util.Base64.decode(backup.getString("data"), android.util.Base64.NO_WRAP);
        assertTrue(backupBytes.length > 32);
        assertEquals("PTB2", new String(backupBytes, 0, 4, StandardCharsets.US_ASCII));

        // Empty/root file deletion must be rejected instead of removing the
        // whole project.
        request("DELETE", "/api/file?project=" + project + "&path=", null, 400);
        files = jsonArray("GET", "/api/files?project=" + project, null);
        assertNotNull(find(files, "path", notePath));

        // Stream a file larger than the old 32 MiB truncation limit and verify
        // every byte is returned.
        File big = new File(c.getFilesDir(), "titan/Projects/TitanSmoke/big.bin");
        int bigLength = 32 * 1024 * 1024 + 123;
        byte[] block = new byte[65536];
        FileOutputStream bigOut = new FileOutputStream(big);
        int remaining = bigLength;
        while (remaining > 0) {
            int n = Math.min(block.length, remaining);
            bigOut.write(block, 0, n);
            remaining -= n;
        }
        bigOut.close();
        Reply bigReply = request("GET", "/api/file/raw?project=" + project + "&path=big.bin", null, 200);
        assertEquals(bigLength, bigReply.body.length);
        big.delete();

        assertTrue(jsonArray("GET", "/api/skills", null).length() > 0);
        assertTrue(jsonArray("GET", "/api/tools", null).length() > 0);
        JSONObject chat = json("POST", "/api/chats", new JSONObject()
                .put("project", project).put("model", "").put("mode", ""));
        String chatId = chat.getString("id");
        assertEquals(chatId, json("GET", "/api/chats/" + chatId, null).getString("id"));

        server.stop();
    }
}
