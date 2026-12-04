package com.heroes.gpt;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.InputStream;

/**
 * فحص محلي للمرفقات: الاسم، الحجم، النوع، عينة نصية وبصمة قراءة.
 * الحد الأقصى للفحص 1 GB للملف، والعدّ الأقصى 300 ملفًا يُفرض عند الاستقبال.
 */
public final class AttachmentInspector {

    public static class Info {
        public String name;
        public long size = -1;
        public String mime = "";
        public long bytesRead;
        public boolean binary;
        public boolean tooLarge;
        public String sample = "";
        public String error = "";
    }

    private AttachmentInspector() { }

    public static Attachment describe(Context c, Uri uri) {
        Attachment a = new Attachment();
        a.uri = uri.toString();
        Cursor cursor = null;
        try {
            cursor = c.getContentResolver().query(uri, null, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int ni = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int si = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (ni >= 0) a.name = cursor.getString(ni);
                if (si >= 0 && !cursor.isNull(si)) a.size = cursor.getLong(si);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        if (a.name == null || a.name.trim().isEmpty()) a.name = "attachment_" + System.currentTimeMillis();
        try {
            String type = c.getContentResolver().getType(uri);
            if (type != null) a.mime = type;
            else {
                String ext = MimeTypeMap.getFileExtensionFromUrl(a.name);
                if (ext != null) {
                    String guess = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase());
                    if (guess != null) a.mime = guess;
                }
            }
        } catch (Exception ignored) { }
        return a;
    }

    public static Info inspect(Context c, Attachment attachment) {
        Info info = new Info();
        info.name = attachment.name;
        info.size = attachment.size;
        info.mime = attachment.mime;
        if (attachment.size > AppLimits.MAX_INSPECT_FILE_BYTES) {
            info.tooLarge = true;
            info.error = "الملف أكبر من 1 GB؛ الحد الأقصى للفحص هو 1 GB.";
            return info;
        }
        InputStream in = null;
        try {
            in = c.getContentResolver().openInputStream(Uri.parse(attachment.uri));
            if (in == null) {
                info.error = "تعذّر فتح الملف.";
                return info;
            }
            byte[] buf = new byte[64 * 1024];
            byte[] head = new byte[8192];
            int headLen = 0;
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                if (total + n > AppLimits.MAX_INSPECT_FILE_BYTES) {
                    info.tooLarge = true;
                    info.error = "تجاوز الملف حد الفحص 1 GB.";
                    break;
                }
                if (headLen < head.length) {
                    int take = Math.min(n, head.length - headLen);
                    System.arraycopy(buf, 0, head, headLen, take);
                    headLen += take;
                }
                total += n;
            }
            info.bytesRead = total;
            if (info.size < 0) info.size = total;
            int zeros = 0;
            for (int i = 0; i < headLen; i++) if (head[i] == 0) zeros++;
            info.binary = headLen > 0 && zeros > headLen / 20;
            if (!info.binary && headLen > 0) {
                info.sample = new String(head, 0, headLen, java.nio.charset.StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            info.error = e.getMessage() == null ? "فشل فحص الملف." : e.getMessage();
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) { }
        }
        return info;
    }
}