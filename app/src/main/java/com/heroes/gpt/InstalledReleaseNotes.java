package com.heroes.gpt;

import android.content.Context;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Offline, version-matched notes embedded in the installed APK, never the latest remote release. */
final class InstalledReleaseNotes {
    private InstalledReleaseNotes() {}
    static String forVersion(Context context, String version) {
        try (InputStream in = context.getAssets().open("release-notes.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[2048]; int n;
            while ((n = in.read(buf)) != -1) {
                if (out.size() + n > 32768) return "";
                out.write(buf, 0, n);
            }
            JSONObject o = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            if (version == null || !version.equals(o.optString("versionName", ""))) return "";
            return Updater.changelogText(o, "").trim();
        } catch (Exception e) { return ""; }
    }
}
