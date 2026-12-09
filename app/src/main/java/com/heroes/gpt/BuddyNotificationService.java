package com.heroes.gpt;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Notification listener service for Heroes All (v12).
 * Captures recent incoming notifications so local agents can read them (fenced as untrusted data)
 * and reply via Notification.Action + RemoteInput — ALWAYS gated behind BuddyGuard user approval.
 */
public class BuddyNotificationService extends NotificationListenerService {

    public static final class Entry {
        public final String key;
        public final String pkg;
        public final String appLabel;
        public final String title;
        public final String text;
        public final long timeMs;
        public final boolean canReply;

        Entry(String key, String pkg, String appLabel, String title, String text, long timeMs, boolean canReply) {
            this.key = key;
            this.pkg = pkg;
            this.appLabel = appLabel;
            this.title = title;
            this.text = text;
            this.timeMs = timeMs;
            this.canReply = canReply;
        }
    }

    private static volatile BuddyNotificationService instance;
    private static final int MAX_ITEMS = 60;
    private static final Deque<Entry> recent = new ArrayDeque<>();
    private static final Map<String, Notification.Action> replyActions = new ConcurrentHashMap<>();

    public static boolean isConnected() {
        return instance != null;
    }

    public static boolean isEnabledInSettings(Context c) {
        if (c == null) return false;
        try {
            String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            if (flat == null || flat.isEmpty()) return false;
            ComponentName cn = new ComponentName(c, BuddyNotificationService.class);
            return flat.contains(cn.flattenToString()) || flat.contains(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        instance = this;
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    record(sbn);
                }
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        if (instance == this) instance = null;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        record(sbn);
    }

    private void record(StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        if (pkg == null || pkg.equals(getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        CharSequence titleCs = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textCs = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (textCs == null) textCs = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        String title = titleCs == null ? "" : titleCs.toString().trim();
        String text = textCs == null ? "" : textCs.toString().trim();
        if (title.isEmpty() && text.isEmpty()) return;

        Notification.Action replyAct = findReplyAction(n);
        String key = sbn.getKey() != null ? sbn.getKey() : (pkg + ":" + sbn.getId());
        if (replyAct != null) {
            replyActions.put(key, replyAct);
        }
        String appLabel = resolveAppLabel(this, pkg);
        Entry e = new Entry(key, pkg, appLabel, title, text, sbn.getPostTime(), replyAct != null);
        synchronized (recent) {
            recent.removeIf(old -> old.key.equals(key) && old.text.equals(text));
            recent.addFirst(e);
            while (recent.size() > MAX_ITEMS) recent.removeLast();
        }
    }

    private static Notification.Action findReplyAction(Notification n) {
        if (n.actions == null) return null;
        for (Notification.Action act : n.actions) {
            if (act == null) continue;
            RemoteInput[] ris = act.getRemoteInputs();
            if (ris != null && ris.length > 0 && act.actionIntent != null) {
                return act;
            }
        }
        return null;
    }

    private static String resolveAppLabel(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            return l != null ? l.toString() : pkg;
        } catch (Throwable t) {
            return pkg;
        }
    }

    /** Returns recent notifications safely fenced as untrusted content. */
    public static String readFormatted(int limit) {
        if (instance == null) {
            return "Notification access is not enabled yet. Open Settings -> Notification Access -> enable HEROESGPT.";
        }
        StringBuilder sb = new StringBuilder();
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.US);
        int count = 0;
        synchronized (recent) {
            for (Entry e : recent) {
                if (count >= Math.max(1, limit)) break;
                count++;
                sb.append("[").append(count).append("] ")
                        .append(fmt.format(new Date(e.timeMs))).append(" · ")
                        .append(BuddyUntrusted.line(e.appLabel))
                        .append(" (").append(e.pkg).append(")")
                        .append(e.canReply ? " [can_reply]" : "")
                        .append("\n  key: ").append(e.key)
                        .append("\n  title: ").append(BuddyUntrusted.line(e.title))
                        .append("\n  text: ").append(BuddyUntrusted.block(e.text))
                        .append("\n");
            }
        }
        if (count == 0) return "No recent notifications.";
        return BuddyUntrusted.fenced("NOTIFICATIONS", sb.toString().trim());
    }

    public static JSONArray listJson(int limit) {
        JSONArray arr = new JSONArray();
        synchronized (recent) {
            int count = 0;
            for (Entry e : recent) {
                if (count >= Math.max(1, limit)) break;
                count++;
                try {
                    arr.put(new JSONObject()
                            .put("key", e.key)
                            .put("pkg", e.pkg)
                            .put("app", e.appLabel)
                            .put("title", e.title)
                            .put("text", e.text)
                            .put("time", e.timeMs)
                            .put("canReply", e.canReply));
                } catch (Throwable ignored) {}
            }
        }
        return arr;
    }

    /** Sends a notification reply ONLY after explicit user approval (supports Approve / Deny / Change). */
    public static String replyWithApproval(Context c, String key, String replyText) {
        BuddyNotificationService svc = instance;
        if (svc == null) return "Error: Notification access is not enabled.";
        if (replyText == null || replyText.trim().isEmpty()) return "Error: Empty reply text.";
        Notification.Action act = replyActions.get(key);
        Entry target = null;
        synchronized (recent) {
            for (Entry e : recent) {
                if (e.key.equals(key) || (key != null && e.appLabel.equalsIgnoreCase(key))) {
                    target = e;
                    if (act == null) act = replyActions.get(e.key);
                    break;
                }
            }
        }
        if (act == null || act.actionIntent == null) {
            return "Error: No direct-reply action available for that notification.";
        }
        String appName = target != null ? target.appLabel : "notification";
        String sender = target != null ? target.title : key;
        BuddyGuard.Decision decision = BuddyGuard.requestApproval(
                "Reply in " + appName + " to " + sender,
                "Message: \"" + replyText + "\"",
                replyText,
                "notify"
        );
        if (!decision.isApproved()) {
            BuddyDb.get(c).logAction("reply_notification", "Denied reply to " + sender, false);
            return "Denied by user: " + decision.note;
        }
        String finalMsg = (decision.kind == BuddyGuard.DecisionKind.CHANGE && decision.editedValue != null)
                ? decision.editedValue : replyText;
        try {
            Intent fill = new Intent();
            Bundle bundle = new Bundle();
            RemoteInput[] ris = act.getRemoteInputs();
            if (ris != null) {
                for (RemoteInput ri : ris) {
                    bundle.putCharSequence(ri.getResultKey(), finalMsg);
                }
                RemoteInput.addResultsToIntent(ris, fill, bundle);
            }
            act.actionIntent.send(svc, 0, fill);
            BuddyDb.get(c).logAction("reply_notification", "Replied in " + appName + " to " + sender, true);
            return "✓ Approved & sent reply to " + sender + " in " + appName + ": \"" + finalMsg + "\"";
        } catch (PendingIntent.CanceledException e) {
            return "Error: Notification reply intent expired.";
        } catch (Throwable t) {
            return "Error sending reply: " + t.getMessage();
        }
    }
}
