package com.heroes.gpt;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class GatewayHttpTest {
    private static final class Fake extends HttpURLConnection {
        final ByteArrayOutputStream sent = new ByteArrayOutputStream();
        byte[] response = "{\"success\":true,\"reply\":\"مرحباً\"}".getBytes(StandardCharsets.UTF_8);
        int status = 200;
        Fake() throws Exception { super(new URL("https://example.invalid")); }
        public void disconnect() { }
        public boolean usingProxy() { return false; }
        public void connect() { }
        public OutputStream getOutputStream() { return sent; }
        public int getResponseCode() { return status; }
        public InputStream getInputStream() { return new ByteArrayInputStream(response); }
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        Fake conn = new Fake();
        byte[] payload = "{\"key\":\"example\",\"message\":\"hi\"}".getBytes(StandardCharsets.UTF_8);
        String response = GatewayHttp.exchange(conn, payload, 2345, 6789, () -> false);
        check("POST".equals(conn.getRequestMethod()) && !conn.getInstanceFollowRedirects(), "POST and no redirects");
        check(conn.getConnectTimeout() == 2345 && conn.getReadTimeout() == 6789, "relay timeouts");
        check(java.util.Arrays.equals(payload, conn.sent.toByteArray()) && response.contains("مرحباً"), "body and UTF-8 response");
        Fake redirect = new Fake(); redirect.status = 302;
        try { GatewayHttp.exchange(redirect, payload, 1, 1, () -> false); throw new AssertionError("redirect accepted"); }
        catch (Exception e) { check(e.getMessage().contains("302"), "redirect rejected"); }
        Fake cancelled = new Fake();
        try { GatewayHttp.exchange(cancelled, payload, 1, 1, () -> true); throw new AssertionError("cancel ignored"); }
        catch (Exception e) { check(e.getMessage().contains("GENERATION_STOPPED") && cancelled.sent.size() == 0, "cancel before request"); }
        Fake large = new Fake(); large.response = new byte[1024 * 1024 + 1];
        try { GatewayHttp.exchange(large, payload, 1, 1, () -> false); throw new AssertionError("large response accepted"); }
        catch (Exception e) { check(e.getMessage().contains("too large"), "response cap"); }
        System.out.println("Gateway HTTP tests passed");
    }
}
