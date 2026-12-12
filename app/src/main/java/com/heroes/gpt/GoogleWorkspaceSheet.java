package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * v40 — the Google Workspace dashboard with three tabs: Drive, Gmail and Calendar.
 * One-click native login per service, live lists, create/read/disconnect actions.
 * No Workspace contents are cached on disk.
 */
final class GoogleWorkspaceSheet {
    private static final String[] SERVICE_IDS = {"google_drive", "gmail", "google_calendar"};
    private GoogleWorkspaceSheet() {}
    private interface Job { String run() throws Exception; }

    static void show(Activity activity) {
        boolean ar = AppLocale.isArabic(activity);
        int pad = BuddyTheme.dp(activity, 16);

        TextView status = new TextView(activity);
        status.setTextIsSelectable(true);

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        int half = BuddyTheme.dp(activity, 4);
        tabRow.setPadding(0, half, 0, half);

        LinearLayout driveTab = new LinearLayout(activity);
        LinearLayout gmailTab = new LinearLayout(activity);
        LinearLayout calendarTab = new LinearLayout(activity);
        LinearLayout[] tabs = {driveTab, gmailTab, calendarTab};
        for (LinearLayout tab : tabs) { tab.setOrientation(LinearLayout.VERTICAL); tab.setVisibility(View.GONE); }

        TextView result = new TextView(activity);
        result.setTextIsSelectable(true);
        result.setPadding(0, pad, 0, 0);

        GoogleWorkspaceManager workspace = new GoogleWorkspaceManager(activity);
        java.util.concurrent.atomic.AtomicBoolean busy = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicInteger current = new java.util.concurrent.atomic.AtomicInteger(0);
        Dialog[] holder = new Dialog[1];

        Runnable refreshStatus = () -> {
            StringBuilder text = new StringBuilder();
            for (String id : SERVICE_IDS) {
                PluginCatalog.Plugin p = PluginCatalog.byId(id);
                text.append(p.name).append(": ").append(OAuthClient.isConnected(activity, id)
                        ? (ar ? "متصل · " : "connected · ") + OAuthClient.user(activity, id)
                        : (ar ? "غير متصل" : "not connected")).append('\n');
            }
            status.setText(text.toString());
        };
        refreshStatus.run();

        Runnable[] selectTab = new Runnable[1];
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            Button tab = new Button(activity, null, 0);
            tab.setText(tabTitle(ar, index));
            tab.setAllCaps(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(half, 0, half, 0);
            tab.setLayoutParams(lp);
            tab.setOnClickListener(v -> { current.set(index); selectTab[0].run(); });
            tabRow.addView(tab);
        }
        selectTab[0] = () -> {
            for (int i = 0; i < tabs.length; i++) tabs[i].setVisibility(i == current.get() ? View.VISIBLE : View.GONE);
            for (int i = 0; i < tabRow.getChildCount(); i++) {
                Button b = (Button) tabRow.getChildAt(i);
                boolean on = i == current.get();
                b.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                b.setTextColor(BuddyTheme.withAlpha(BuddyTheme.accent(activity), on ? 255 : 140));
            }
        };

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        TextView info = new TextView(activity);
        info.setText(ar ? "اربط كل خدمة بنقرة واحدة ووافق على صلاحيتها. Drive يعرض ملفات التطبيق المصرّح بها فقط، وGmail وCalendar للقراءة فقط."
                : "Connect each service with one tap and approve its permission. Drive shows app-authorized files only; Gmail and Calendar are read-only.");
        root.addView(info);
        root.addView(status);
        root.addView(tabRow);
        root.addView(driveTab); root.addView(gmailTab); root.addView(calendarTab);
        root.addView(result);
        selectTab[0].run();

        // ---- Drive tab ----
        connectButton(activity, driveTab, "google_drive", ar, refreshStatus);
        addAction(activity, driveTab, ar ? "📄 عرض الملفات الأخيرة" : "📄 List recent files",
                result, holder, busy, () -> renderDrive(workspace.listDriveFiles(), ar));
        addAction(activity, driveTab, ar ? "➕ إنشاء ملف نصي (بعد موافقتك)" : "➕ Create text file (with your approval)",
                result, holder, busy, null);
        Button create = (Button) driveTab.getChildAt(driveTab.getChildCount() - 1);
        create.setOnClickListener(v -> {
            if (busy.get()) return;
            LinearLayout inputs = new LinearLayout(activity);
            inputs.setOrientation(LinearLayout.VERTICAL);
            inputs.setPadding(pad, 0, pad, 0);
            EditText filename = new EditText(activity);
            filename.setHint(ar ? "اسم الملف" : "File name");
            inputs.addView(filename);
            EditText content = new EditText(activity);
            content.setHint(ar ? "المحتوى" : "Content");
            content.setMinLines(3);
            inputs.addView(content);
            new AlertDialog.Builder(activity).setTitle(ar ? "إنشاء ملف جديد (لن يُعدّل ملفاً موجوداً)" : "Create new file (does not update existing files)")
                    .setView(inputs).setNegativeButton(ar ? "إلغاء" : "Cancel", null)
                    .setPositiveButton(ar ? "إنشاء" : "Create", (d, which) -> {
                        String name = filename.getText().toString();
                        String body = content.getText().toString();
                        run(activity, holder[0], result, busy, () -> {
                            JSONObject created = workspace.openOrCreateFile(name, body);
                            return "✅ " + created.optString("name", name) + "\nID: " + created.optString("id", "");
                        });
                    }).show();
        });

        // ---- Gmail tab ----
        connectButton(activity, gmailTab, "gmail", ar, refreshStatus);
        addAction(activity, gmailTab, ar ? "✉ آخر 5 رسائل واردة" : "✉ Latest 5 inbox messages",
                result, holder, busy, () -> renderInbox(workspace.checkInbox(), ar));
        addAction(activity, gmailTab, ar ? "🔍 قراءة رسالة بالمعرّف" : "🔍 Read message by ID",
                result, holder, busy, null);
        Button readMessage = (Button) gmailTab.getChildAt(gmailTab.getChildCount() - 1);
        readMessage.setOnClickListener(v -> {
            if (busy.get()) return;
            EditText id = new EditText(activity);
            id.setHint("Gmail message ID");
            new AlertDialog.Builder(activity).setTitle(ar ? "قراءة نص الرسالة" : "Read message text")
                    .setView(id).setNegativeButton(ar ? "إلغاء" : "Cancel", null)
                    .setPositiveButton(ar ? "قراءة" : "Read", (d, w) -> {
                        String messageId = id.getText().toString().trim();
                        run(activity, holder[0], result, busy, () -> {
                            JSONObject m = workspace.readMessage(messageId);
                            return "✉ " + messageId + "\n\n" + m.optString("text", "");
                        });
                    }).show();
        });

        // ---- Calendar tab ----
        connectButton(activity, calendarTab, "google_calendar", ar, refreshStatus);
        addAction(activity, calendarTab, ar ? "📅 المواعيد القادمة" : "📅 Upcoming events",
                result, holder, busy, () -> renderEvents(workspace.getUpcomingEvents(10), ar));

        // ---- Disconnect ----
        Button disconnect = new Button(activity);
        disconnect.setText(ar ? "🔌 فصل خدمات Google محلياً" : "🔌 Disconnect Google services locally");
        disconnect.setOnClickListener(v -> new AlertDialog.Builder(activity)
                .setMessage(ar ? "حذف رموز الخدمات من الجهاز؟ لا يلغي ذلك الموافقة لدى Google."
                        : "Remove service tokens from this device? This does not revoke Google consent.")
                .setNegativeButton(ar ? "إلغاء" : "Cancel", null)
                .setPositiveButton(ar ? "فصل" : "Disconnect", (d, w) -> {
                    for (String id : SERVICE_IDS) OAuthClient.disconnect(activity, id);
                    result.setText("");
                    refreshStatus.run();
                }).show());
        root.addView(disconnect);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(root);
        Dialog dialog = new AlertDialog.Builder(activity).setTitle("Google Workspace")
                .setView(scroll).setNegativeButton(ar ? "إغلاق" : "Close", null).create();
        holder[0] = dialog;
        dialog.show();
    }

    private static String tabTitle(boolean ar, int index) {
        switch (index) {
            case 0: return ar ? "📁 Drive" : "📁 Drive";
            case 1: return ar ? "✉ Gmail" : "✉ Gmail";
            default: return ar ? "📅 التقويم" : "📅 Calendar";
        }
    }

    private static void connectButton(Activity activity, LinearLayout tab, String serviceId, boolean ar, Runnable refresh) {
        Button connect = new Button(activity);
        connect.setText((ar ? "🔗 ربط " : "🔗 Connect ") + PluginCatalog.byId(serviceId).name);
        connect.setOnClickListener(v -> GoogleSignInActivity.start(activity, serviceId));
        tab.addView(connect);
    }

    private static String renderDrive(JSONArray files, boolean ar) {
        if (files.length() == 0) return ar ? "لا توجد ملفات." : "No files.";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.optJSONObject(i);
            if (f == null) continue;
            sb.append(driveIcon(f.optString("mimeType", ""))).append(' ')
                    .append(f.optString("name", "?")).append('\n')
                    .append("   ").append(f.optString("mimeType", "")).append(" · ")
                    .append(f.optString("modifiedTime", "")).append('\n');
        }
        return sb.toString().trim();
    }

    private static String driveIcon(String mimeType) {
        String m = mimeType.toLowerCase(java.util.Locale.US);
        if (m.contains("folder")) return "📁";
        if (m.contains("spreadsheet") || m.contains("csv") || m.contains("excel")) return "📊";
        if (m.contains("pdf")) return "📕";
        if (m.contains("image") || m.contains("photo")) return "🖼️";
        if (m.contains("audio")) return "🎵";
        if (m.contains("video")) return "🎬";
        if (m.contains("presentation") || m.contains("powerpoint")) return "📽️";
        if (m.contains("zip") || m.contains("compress")) return "🗜️";
        return "📄";
    }

    private static String renderInbox(JSONArray messages, boolean ar) {
        if (messages.length() == 0) return ar ? "لا توجد رسائل في الوارد." : "The inbox is empty.";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < messages.length(); i++) {
            JSONObject m = messages.optJSONObject(i);
            if (m == null) continue;
            sb.append("✉ ").append(m.optString("from", "Unknown")).append('\n')
                    .append("   ").append(m.optString("subject", ar ? "بدون عنوان" : "No Subject")).append('\n');
        }
        return sb.toString().trim();
    }

    private static String renderEvents(JSONArray events, boolean ar) {
        if (events.length() == 0) return ar ? "لا توجد مواعيد قادمة." : "No upcoming events.";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < events.length(); i++) {
            JSONObject e = events.optJSONObject(i);
            if (e == null) continue;
            JSONObject start = e.optJSONObject("start");
            String when = start == null ? "" : start.optString("dateTime", start.optString("date", ""));
            sb.append("📅 ").append(e.optString("summary", ar ? "بدون عنوان" : "No title")).append('\n')
                    .append("   ").append(when).append('\n');
        }
        return sb.toString().trim();
    }

    private static void addAction(Activity a, LinearLayout parent, String label, TextView result, Dialog[] holder,
                                  java.util.concurrent.atomic.AtomicBoolean busy, Job job) {
        Button button = new Button(a);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(v -> { if (job != null) run(a, holder[0], result, busy, job); });
        parent.addView(button);
    }

    private static void run(Activity a, Dialog dialog, TextView output, java.util.concurrent.atomic.AtomicBoolean busy, Job job) {
        if (!busy.compareAndSet(false, true)) return;
        output.setText(AppLocale.t(a, "Working…", "جارٍ العمل…"));
        new Thread(() -> {
            String value;
            try { value = job.run(); } catch (Exception e) { value = "Error: " + e.getMessage(); }
            final String answer = value;
            busy.set(false);
            a.runOnUiThread(() -> {
                if (!a.isFinishing() && !a.isDestroyed() && dialog != null && dialog.isShowing()) output.setText(answer);
            });
        }, "workspace-request").start();
    }
}
