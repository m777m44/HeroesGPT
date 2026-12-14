package com.heroes.gpt;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Local SQLite database for Heroes All (v12):
 * - sessions (chat mirror with search, rename, archive, delete, per-chat SAF folder URI, team mode)
 * - routines (saved reusable multi-step prompts/workflows)
 * - notif_rules (notification-triggered automation rules with approval/countdown/auto mode)
 * - audit_log (monospaced phone-control action & approval log)
 */
public final class BuddyDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "heroes_buddy.db";
    private static final int DB_VERSION = 1;
    private static volatile BuddyDb instance;

    public static BuddyDb get(Context c) {
        if (instance == null) {
            synchronized (BuddyDb.class) {
                if (instance == null) {
                    instance = new BuddyDb(c.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private BuddyDb(Context c) {
        super(c, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sessions (" +
                "id TEXT PRIMARY KEY," +
                "title TEXT NOT NULL," +
                "mode TEXT DEFAULT 'all'," +
                "model TEXT DEFAULT ''," +
                "folder_uri TEXT DEFAULT ''," +
                "folder_label TEXT DEFAULT ''," +
                "archived INTEGER DEFAULT 0," +
                "updated_at INTEGER DEFAULT 0," +
                "preview TEXT DEFAULT ''," +
                "messages_json TEXT DEFAULT '[]')");
        db.execSQL("CREATE TABLE IF NOT EXISTS routines (" +
                "id TEXT PRIMARY KEY," +
                "name TEXT NOT NULL," +
                "prompt TEXT NOT NULL," +
                "team_mode TEXT DEFAULT 'solo'," +
                "created_at INTEGER DEFAULT 0," +
                "last_run INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS notif_rules (" +
                "id TEXT PRIMARY KEY," +
                "pkg TEXT NOT NULL," +
                "app_label TEXT NOT NULL," +
                "keyword TEXT DEFAULT ''," +
                "instruction TEXT NOT NULL," +
                "approval_mode TEXT DEFAULT 'ask'," + // ask | countdown | auto
                "enabled INTEGER DEFAULT 1)");
        db.execSQL("CREATE TABLE IF NOT EXISTS audit_log (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "ts INTEGER NOT NULL," +
                "tool TEXT NOT NULL," +
                "summary TEXT NOT NULL," +
                "approved INTEGER DEFAULT 1)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        onCreate(db);
    }

    // ---- Session sync & queries ----

    public void upsertSession(String id, String title, String model, boolean archived,
                              long updatedAt, String preview, String messagesJson) {
        if (id == null || id.isEmpty()) return;
        try {
            SQLiteDatabase db = getWritableDatabase();
            String existingUri = "";
            String existingLabel = "";
            try (Cursor cur = db.rawQuery("SELECT folder_uri, folder_label FROM sessions WHERE id=?", new String[]{id})) {
                if (cur.moveToFirst()) {
                    existingUri = cur.getString(0);
                    existingLabel = cur.getString(1);
                }
            }
            ContentValues cv = new ContentValues();
            cv.put("id", id);
            cv.put("title", title == null ? "Heroes All chat" : title);
            cv.put("model", model == null ? "" : model);
            cv.put("folder_uri", existingUri == null ? "" : existingUri);
            cv.put("folder_label", existingLabel == null ? "" : existingLabel);
            cv.put("archived", archived ? 1 : 0);
            cv.put("updated_at", updatedAt > 0 ? updatedAt : System.currentTimeMillis());
            cv.put("preview", preview == null ? "" : preview);
            if (messagesJson != null) cv.put("messages_json", messagesJson);
            db.insertWithOnConflict("sessions", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Throwable ignored) {}
    }

    public void setSessionFolder(String id, String uri, String label) {
        if (id == null || id.isEmpty()) return;
        try {
            SQLiteDatabase db = getWritableDatabase();
            ContentValues cv = new ContentValues();
            cv.put("folder_uri", uri == null ? "" : uri);
            cv.put("folder_label", label == null ? "" : label);
            int rows = db.update("sessions", cv, "id=?", new String[]{id});
            if (rows == 0) {
                cv.put("id", id);
                cv.put("title", "Heroes All chat");
                cv.put("updated_at", System.currentTimeMillis());
                db.insert("sessions", null, cv);
            }
        } catch (Throwable ignored) {}
    }

    public String[] getSessionFolder(String id) {
        if (id == null || id.isEmpty()) return new String[]{"", ""};
        try (Cursor cur = getReadableDatabase().rawQuery(
                "SELECT folder_uri, folder_label FROM sessions WHERE id=?", new String[]{id})) {
            if (cur.moveToFirst()) {
                return new String[]{
                        cur.getString(0) == null ? "" : cur.getString(0),
                        cur.getString(1) == null ? "" : cur.getString(1)
                };
            }
        } catch (Throwable ignored) {}
        return new String[]{"", ""};
    }

    /** v52: removes every session row (used by "clear all recent chats"). */
    public void clearAllSessions() {
        try {
            getWritableDatabase().delete("sessions", null, null);
        } catch (Throwable ignored) {}
    }

    public void deleteSession(String id) {
        try {
            getWritableDatabase().delete("sessions", "id=?", new String[]{id});
        } catch (Throwable ignored) {}
    }

    public void renameSession(String id, String newTitle) {
        try {
            ContentValues cv = new ContentValues();
            cv.put("title", newTitle);
            cv.put("updated_at", System.currentTimeMillis());
            getWritableDatabase().update("sessions", cv, "id=?", new String[]{id});
        } catch (Throwable ignored) {}
    }

    public List<JSONObject> searchSessions(String query) {
        List<JSONObject> out = new ArrayList<>();
        String q = "%" + (query == null ? "" : query.trim()) + "%";
        try (Cursor cur = getReadableDatabase().rawQuery(
                "SELECT id, title, model, folder_label, archived, updated_at, preview FROM sessions " +
                "WHERE title LIKE ? OR preview LIKE ? OR messages_json LIKE ? ORDER BY updated_at DESC LIMIT 100",
                new String[]{q, q, q})) {
            while (cur.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", cur.getString(0));
                o.put("title", cur.getString(1));
                o.put("model", cur.getString(2));
                o.put("folderLabel", cur.getString(3));
                o.put("archived", cur.getInt(4) == 1);
                o.put("updatedAt", cur.getLong(5));
                o.put("preview", cur.getString(6));
                out.add(o);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public String exportAllSessionsJson() {
        JSONArray arr = new JSONArray();
        try (Cursor cur = getReadableDatabase().rawQuery(
                "SELECT id, title, model, folder_uri, folder_label, archived, updated_at, preview, messages_json FROM sessions ORDER BY updated_at DESC", null)) {
            while (cur.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", cur.getString(0));
                o.put("title", cur.getString(1));
                o.put("model", cur.getString(2));
                o.put("folderUri", cur.getString(3));
                o.put("folderLabel", cur.getString(4));
                o.put("archived", cur.getInt(5) == 1);
                o.put("updatedAt", cur.getLong(6));
                o.put("preview", cur.getString(7));
                try {
                    o.put("messages", new JSONArray(cur.getString(8)));
                } catch (Throwable t) {
                    o.put("messages", new JSONArray());
                }
                arr.put(o);
            }
        } catch (Throwable ignored) {}
        try {
            return new JSONObject()
                    .put("app", "HeroesGPT v12.0.0 · Heroes All")
                    .put("exportedAt", System.currentTimeMillis())
                    .put("count", arr.length())
                    .put("sessions", arr)
                    .toString(2);
        } catch (Throwable t) {
            return "[]";
        }
    }

    public int countSessions() {
        try (Cursor cur = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM sessions", null)) {
            if (cur.moveToFirst()) return cur.getInt(0);
        } catch (Throwable ignored) {}
        return 0;
    }

    // ---- Routines ----

    public void saveRoutine(String id, String name, String prompt, String teamMode) {
        try {
            ContentValues cv = new ContentValues();
            cv.put("id", (id == null || id.isEmpty()) ? ("rt_" + System.currentTimeMillis()) : id);
            cv.put("name", name);
            cv.put("prompt", prompt);
            cv.put("team_mode", teamMode == null ? "solo" : teamMode);
            cv.put("created_at", System.currentTimeMillis());
            getWritableDatabase().insertWithOnConflict("routines", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Throwable ignored) {}
    }

    public void deleteRoutine(String id) {
        try { getWritableDatabase().delete("routines", "id=?", new String[]{id}); } catch (Throwable ignored) {}
    }

    public List<JSONObject> listRoutines() {
        List<JSONObject> out = new ArrayList<>();
        try (Cursor cur = getReadableDatabase().rawQuery(
                "SELECT id, name, prompt, team_mode, created_at FROM routines ORDER BY created_at DESC", null)) {
            while (cur.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", cur.getString(0));
                o.put("name", cur.getString(1));
                o.put("prompt", cur.getString(2));
                o.put("teamMode", cur.getString(3));
                o.put("createdAt", cur.getLong(4));
                out.add(o);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    // ---- Notification Rules ----

    public void saveNotifRule(String id, String pkg, String appLabel, String keyword, String instruction, String mode) {
        try {
            ContentValues cv = new ContentValues();
            cv.put("id", (id == null || id.isEmpty()) ? ("nr_" + System.currentTimeMillis()) : id);
            cv.put("pkg", pkg == null ? "*" : pkg);
            cv.put("app_label", appLabel == null ? "Any app" : appLabel);
            cv.put("keyword", keyword == null ? "" : keyword);
            cv.put("instruction", instruction);
            cv.put("approval_mode", mode == null ? "ask" : mode);
            cv.put("enabled", 1);
            getWritableDatabase().insertWithOnConflict("notif_rules", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Throwable ignored) {}
    }

    public void deleteNotifRule(String id) {
        try { getWritableDatabase().delete("notif_rules", "id=?", new String[]{id}); } catch (Throwable ignored) {}
    }

    public List<JSONObject> listNotifRules() {
        List<JSONObject> out = new ArrayList<>();
        try (Cursor cur = getReadableDatabase().rawQuery(
                "SELECT id, pkg, app_label, keyword, instruction, approval_mode, enabled FROM notif_rules ORDER BY id DESC", null)) {
            while (cur.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", cur.getString(0));
                o.put("pkg", cur.getString(1));
                o.put("appLabel", cur.getString(2));
                o.put("keyword", cur.getString(3));
                o.put("instruction", cur.getString(4));
                o.put("approvalMode", cur.getString(5));
                o.put("enabled", cur.getInt(6) == 1);
                out.add(o);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    // ---- Phone Action Audit Log ----

    public void logAction(String tool, String summary, boolean approved) {
        try {
            ContentValues cv = new ContentValues();
            cv.put("ts", System.currentTimeMillis());
            cv.put("tool", tool == null ? "action" : tool);
            cv.put("summary", summary == null ? "" : summary);
            cv.put("approved", approved ? 1 : 0);
            getWritableDatabase().insert("audit_log", null, cv);
            getWritableDatabase().execSQL("DELETE FROM audit_log WHERE id NOT IN (SELECT id FROM audit_log ORDER BY id DESC LIMIT 200)");
        } catch (Throwable ignored) {}
    }

    public List<String> recentAudit(int limit) {
        List<String> out = new ArrayList<>();
        try (Cursor cur = getReadableDatabase().rawQuery(
                "SELECT tool, summary, approved FROM audit_log ORDER BY id DESC LIMIT " + Math.max(1, limit), null)) {
            while (cur.moveToNext()) {
                boolean ok = cur.getInt(2) == 1;
                out.add((ok ? "✓ " : "✕ ") + cur.getString(0) + " · " + cur.getString(1));
            }
        } catch (Throwable ignored) {}
        return out;
    }
}
