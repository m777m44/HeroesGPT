package com.heroes.gpt;

import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;

/** Single bounded request; never follows redirects or puts credentials in URLs. */
final class GatewayHttp {
    private GatewayHttp() {}
    static String exchange(HttpURLConnection conn, byte[] payload, int connectMs, int readMs,
                           BooleanSupplier cancelled) throws Exception {
        if (cancelled.getAsBoolean()) throw new Exception("GENERATION_STOPPED");
        conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        try (OutputStream output = conn.getOutputStream()) { output.write(payload); }
        int status = conn.getResponseCode();
        if (status < 200 || status >= 300) throw new Exception("Gateway HTTP " + status);
        StringBuilder response = new StringBuilder();
        try (Reader input = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
            char[] buf = new char[4096]; int n;
            while ((n = input.read(buf)) != -1) {
                if (cancelled.getAsBoolean()) throw new Exception("GENERATION_STOPPED");
                if (response.length() + n > 1024 * 1024) throw new Exception("Gateway response too large");
                response.append(buf, 0, n);
            }
        }
        return response.toString();
    }
}
