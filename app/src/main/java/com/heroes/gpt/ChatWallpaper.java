package com.heroes.gpt;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * v28 — the picture behind the chat: one of the bundled wallpapers, a painted gradient, or a
 * picture the user imported from the gallery. Pictures are decoded once, downsampled to the
 * screen, and cached; decoding never happens on the UI thread.
 */
public final class ChatWallpaper {

    private static final String PREFS = "heroes_wallpaper";
    private static final String K_ID = "id";
    private static final String CUSTOM_FILE = "wallpaper_custom.jpg";
    private static final int MAX_SIDE = 1440;

    private static final Object LOCK = new Object();
    private static String cachedKey;
    private static Bitmap cachedBitmap;

    private ChatWallpaper() { }

    /** The chosen wallpaper id, {@link ThemeCatalog#WALL_NONE} by default. */
    public static String current(Context c) {
        String id = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(K_ID, ThemeCatalog.WALL_NONE);
        if (ThemeCatalog.WALL_CUSTOM.equals(id)) return customFile(c).exists() ? id : ThemeCatalog.WALL_NONE;
        if (ThemeCatalog.WALL_NONE.equals(id) || ThemeCatalog.wallpaperById(id) != null) return id;
        return ThemeCatalog.WALL_NONE;
    }

    public static void set(Context c, String id) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(K_ID, id == null ? ThemeCatalog.WALL_NONE : id).apply();
    }

    private static File customFile(Context c) {
        return new File(c.getFilesDir(), CUSTOM_FILE);
    }

    /** The painted gradient wallpaper in use, or null. */
    public static ThemeCatalog.Wallpaper currentGradient(Context c) {
        ThemeCatalog.Wallpaper w = ThemeCatalog.wallpaperById(current(c));
        return w != null && w.asset.isEmpty() ? w : null;
    }

    /**
     * Copies a gallery picture into the app (downsampled) and selects it. Call off the UI thread.
     *
     * @return true when the picture was read and saved
     */
    public static boolean importCustom(Context c, Uri uri) {
        if (uri == null) return false;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null) return false;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, MAX_SIDE, MAX_SIDE);
            Bitmap bmp;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null) return false;
                bmp = BitmapFactory.decodeStream(in, null, opts);
            }
            if (bmp == null) return false;
            int w = bmp.getWidth(), h = bmp.getHeight();
            float scale = Math.min(1f, MAX_SIDE / (float) Math.max(w, h));
            if (scale < 1f) {
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, (int) (w * scale)),
                        Math.max(1, (int) (h * scale)), true);
                if (scaled != bmp) bmp.recycle();
                bmp = scaled;
            }
            File tmp = new File(c.getFilesDir(), CUSTOM_FILE + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, 86, out)) return false;
            }
            File dst = customFile(c);
            if (dst.exists() && !dst.delete()) return false;
            if (!tmp.renameTo(dst)) return false;
            synchronized (LOCK) {
                cachedKey = null;
                cachedBitmap = null;
            }
            set(c, ThemeCatalog.WALL_CUSTOM);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Decodes the current picture for a view of the given size. Call off the UI thread.
     *
     * @return the bitmap, or null when no picture is selected (none or a gradient)
     */
    public static Bitmap load(Context c, int reqW, int reqH) {
        String id = current(c);
        if (ThemeCatalog.WALL_NONE.equals(id)) return null;
        ThemeCatalog.Wallpaper w = ThemeCatalog.wallpaperById(id);
        boolean custom = ThemeCatalog.WALL_CUSTOM.equals(id);
        if (!custom && (w == null || w.asset.isEmpty())) return null;
        String key = id + "@" + (custom ? customFile(c).lastModified() : 0L);
        synchronized (LOCK) {
            if (key.equals(cachedKey) && cachedBitmap != null && !cachedBitmap.isRecycled()) return cachedBitmap;
        }
        Bitmap bmp = decode(c, custom ? null : w.asset, custom ? customFile(c) : null,
                Math.max(reqW, 360), Math.max(reqH, 640));
        if (bmp != null) {
            synchronized (LOCK) {
                cachedKey = key;
                cachedBitmap = bmp;
            }
        }
        return bmp;
    }

    /** A small preview of a bundled picture for the gallery. Call off the UI thread. */
    public static Bitmap thumb(Context c, ThemeCatalog.Wallpaper w, int reqW, int reqH) {
        if (w == null || w.asset.isEmpty()) return null;
        return decode(c, w.asset, null, reqW, reqH);
    }

    /** A small preview of the imported picture, or null. Call off the UI thread. */
    public static Bitmap customThumb(Context c, int reqW, int reqH) {
        File f = customFile(c);
        return f.exists() ? decode(c, null, f, reqW, reqH) : null;
    }

    private static Bitmap decode(Context c, String asset, File file, int reqW, int reqH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            if (asset != null) {
                try (InputStream in = c.getAssets().open(asset)) {
                    BitmapFactory.decodeStream(in, null, bounds);
                }
            } else {
                BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, reqW, reqH);
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            if (asset != null) {
                try (InputStream in = c.getAssets().open(asset)) {
                    return BitmapFactory.decodeStream(in, null, opts);
                }
            }
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Largest power-of-two sample size that keeps both sides at least as large as requested. */
    static int sampleFor(int w, int h, int reqW, int reqH) {
        int sample = 1;
        while (w / (sample * 2) >= reqW && h / (sample * 2) >= reqH) sample *= 2;
        return sample;
    }
}
