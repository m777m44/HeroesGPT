package com.heroes.gpt;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;

/** Native Workspace operations. Network calls must run on a worker thread.
 * Authentication is delegated to the existing Google AuthorizationClient integration;
 * each service requires the user's separate consent and may have a different account. */
public final class GoogleWorkspaceManager {
    interface Transport {
        HttpKit.Response call(String service, String method, String path, String body, String type) throws Exception;
        HttpKit.Response upload(String body, String type) throws Exception;
    }
    private final Transport transport;
    public GoogleWorkspaceManager(Context context) {
        Context app = context.getApplicationContext();
        transport = new Transport() {
            public HttpKit.Response call(String service, String method, String path, String body, String type) throws Exception {
                return OAuthClient.apiCall(app, service, method, path, body, type);
            }
            public HttpKit.Response upload(String body, String type) throws Exception {
                return OAuthClient.googleDriveUpload(app, body, type);
            }
        };
    }
    GoogleWorkspaceManager(Transport transport) { this.transport = transport; }

    private JSONObject read(String service, String path) throws Exception {
        for (int attempt = 1; ; attempt++) {
            HttpKit.Response response = null;
            try {
                response = transport.call(service, "GET", path, null, null);
            } catch (IOException e) {
                if (!WorkspaceRetry.shouldRetry("GET", 0, attempt)) throw e;
            }
            if (response != null) {
                if (response.ok()) return new JSONObject(response.body());
                if (!WorkspaceRetry.shouldRetry("GET", response.code, attempt))
                    throw new IOException(service + " HTTP " + response.code + ": " + safeError(response.body()));
            }
            try { Thread.sleep(WorkspaceRetry.delayMs(attempt)); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw interrupted; }
        }
    }
    private static String safeError(String body) {
        try {
            JSONObject e = new JSONObject(body).optJSONObject("error");
            if (e != null) return e.optString("message", "request failed");
        } catch (Exception ignored) { }
        return "request failed";
    }
    private static String enc(String s) throws Exception { return URLEncoder.encode(s, "UTF-8"); }

    /** Only non-trashed files visible under drive.file; not all files on the user's Drive. */
    public JSONArray listDriveFiles() throws Exception {
        JSONObject result = read("google_drive", "/files?q=" + enc("trashed=false")
                + "&spaces=drive&pageSize=10&fields=" + enc("nextPageToken,files(id,name,mimeType,createdTime,modifiedTime)"));
        JSONArray files = result.optJSONArray("files");
        return files == null ? new JSONArray() : files;
    }

    /** Creates one new file, exactly like the supplied Python code; it does not overwrite matches.
     * Caller must obtain explicit approval. A timed-out upload has an uncertain outcome: do not replay. */
    public JSONObject openOrCreateFile(String filename, String content) throws Exception {
        if (filename == null || filename.trim().isEmpty() || filename.length() > 255)
            throw new IllegalArgumentException("A filename of at most 255 characters is required.");
        if (content == null) content = "";
        if (content.getBytes(StandardCharsets.UTF_8).length > 1024 * 1024)
            throw new IllegalArgumentException("Text is larger than 1 MiB.");
        String boundary = "heroes_" + UUID.randomUUID().toString().replace("-", "");
        JSONObject metadata = new JSONObject().put("name", filename).put("mimeType", "text/plain");
        String body = "--" + boundary + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
                + metadata + "\r\n--" + boundary + "\r\nContent-Type: text/plain; charset=UTF-8\r\n"
                + "Content-Transfer-Encoding: base64\r\n\r\n"
                + java.util.Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8))
                + "\r\n--" + boundary + "--\r\n";
        HttpKit.Response response;
        try { response = transport.upload(body, "multipart/related; boundary=" + boundary); }
        catch (IOException e) { throw new IOException("Upload outcome unknown; check Drive before retrying. " + e.getMessage(), e); }
        if (!response.ok()) throw new IOException("Drive upload HTTP " + response.code + ": " + safeError(response.body())
                + (response.code >= 500 ? ". Outcome may be uncertain; check Drive before retrying." : ""));
        return new JSONObject(response.body());
    }

    /** Fetches the latest five inbox message headers. No email body is sent elsewhere. */
    public JSONArray checkInbox() throws Exception {
        JSONObject list = read("gmail", "/users/me/messages?labelIds=INBOX&maxResults=5");
        JSONArray ids = list.optJSONArray("messages"), result = new JSONArray();
        if (ids == null) return result;
        for (int i = 0; i < Math.min(5, ids.length()); i++) {
            String id = ids.getJSONObject(i).optString("id", "");
            if (id.isEmpty()) continue;
            JSONObject message = read("gmail", "/users/me/messages/" + enc(id)
                    + "?format=metadata&metadataHeaders=Subject&metadataHeaders=From");
            JSONObject payload = message.optJSONObject("payload");
            JSONArray headers = payload == null ? null : payload.optJSONArray("headers");
            String subject = "No Subject", from = "Unknown";
            if (headers != null) for (int j = 0; j < headers.length(); j++) {
                JSONObject h = headers.optJSONObject(j);
                if (h == null) continue;
                if ("Subject".equalsIgnoreCase(h.optString("name"))) subject = h.optString("value", subject);
                if ("From".equalsIgnoreCase(h.optString("name"))) from = h.optString("value", from);
            }
            result.put(new JSONObject().put("id", id).put("subject", subject).put("from", from));
        }
        return result;
    }

    /** Reads the text/plain body of one selected message; attachments and HTML are not fetched. */
    public JSONObject readMessage(String id) throws Exception {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,128}")) throw new IllegalArgumentException("Invalid message id.");
        JSONObject message = read("gmail", "/users/me/messages/" + enc(id) + "?format=full");
        StringBuilder body = new StringBuilder();
        appendPlain(message.optJSONObject("payload"), body, 0);
        return new JSONObject().put("id", id).put("text", body.toString())
                .put("note", "Plain-text parts only; attachments and HTML are not included.");
    }
    private static void appendPlain(JSONObject part, StringBuilder out, int depth) {
        if (part == null || depth > 12 || out.length() >= 65536) return;
        String type = part.optString("mimeType", "");
        JSONObject data = part.optJSONObject("body");
        if ("text/plain".equalsIgnoreCase(type) && data != null) {
            String encoded = data.optString("data", "");
            if (!encoded.isEmpty() && encoded.length() <= 1024 * 1024) {
                try {
                    String text = new String(java.util.Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
                    int remaining = 65536 - out.length();
                    out.append(text, 0, Math.min(text.length(), remaining));
                } catch (IllegalArgumentException ignored) { }
            }
        }
        JSONArray parts = part.optJSONArray("parts");
        if (parts != null) for (int i = 0; i < parts.length() && out.length() < 65536; i++)
            appendPlain(parts.optJSONObject(i), out, depth + 1);
    }

    /** Read-only Calendar scope: no event or reminder creation. */
    public JSONArray getUpcomingEvents(int limit) throws Exception {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        JSONObject result = read("google_calendar", "/calendars/primary/events?timeMin=" + enc(fmt.format(new Date()))
                + "&maxResults=" + Math.max(1, Math.min(50, limit)) + "&singleEvents=true&orderBy=startTime");
        JSONArray events = result.optJSONArray("items");
        return events == null ? new JSONArray() : events;
    }
}
