package com.heroes.gpt;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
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
        // v63 (pack 3.7): a ZIP goes through the deep engine — unpacked into an isolated
        // scratch directory and fully indexed (tree + catalogue + text) for the prompt.
        if (ZipEngine.isZip(attachment.name)
                && attachment.size <= ZipEngine.MAX_TOTAL_BYTES + 8L * 1024 * 1024) {
            InputStream zin = null;
            try {
                zin = c.getContentResolver().openInputStream(Uri.parse(attachment.uri));
                if (zin != null) {
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[64 * 1024];
                    long cap = ZipEngine.MAX_TOTAL_BYTES + 8L * 1024 * 1024;
                    long total = 0;
                    int n;
                    while ((n = zin.read(buf)) > 0 && total + n <= cap) {
                        bos.write(buf, 0, n);
                        total += n;
                    }
                    byte[] raw = bos.toByteArray();
                    String safe = attachment.name.replaceAll("[^A-Za-z0-9._-]", "_");
                    File dest = new File(c.getCacheDir(), "zip_scratch/" + safe);
                    ZipEngine.Index idx = ZipEngine.open(raw, dest);
                    info.bytesRead = total;
                    if (info.size < 0) info.size = total;
                    info.binary = false;
                    info.sample = idx.summaryText()
                            + "\n[extracted to] " + dest.getAbsolutePath();
                    return info;
                }
            } catch (Throwable t) {
                info.error = t.getMessage() == null ? "تعذّر فكّ الأرشيف." : t.getMessage();
                return info;
            } finally {
                try { if (zin != null) zin.close(); } catch (Exception ignored) { }
            }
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