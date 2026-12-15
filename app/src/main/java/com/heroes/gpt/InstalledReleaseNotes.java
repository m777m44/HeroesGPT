package com.heroes.gpt;

import android.content.Context;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Offline, version-matched notes embedded in the installed APK, never the latest remote release. */
final class InstalledReleaseNotes {
    private InstalledReleaseNotes() {}

    static JSONObject jsonForVersion(Context context, String version) {
        if (context == null || version == null || version.trim().isEmpty()) return null;
        try (InputStream in = context.getAssets().open("release-notes.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) != -1) {
                if (out.size() + n > 65536) return null;
                out.write(buf, 0, n);
            }
            JSONObject o = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            if (!version.equals(o.optString("versionName", ""))) return null;
            return o;
        } catch (Exception e) {
            return null;
        }
    }

    static String forVersion(Context context, String version) {
        JSONObject o = jsonForVersion(context, version);
        if (o == null) return "";
        return Updater.changelogText(o, "").trim();
    }
}
