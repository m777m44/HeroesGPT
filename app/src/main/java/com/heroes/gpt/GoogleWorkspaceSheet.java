package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A small, on-demand dashboard. No Workspace contents are cached on disk. */
final class GoogleWorkspaceSheet {
    private GoogleWorkspaceSheet() {}
    private interface Job { String run() throws Exception; }

    static void show(Activity activity) {
        boolean ar = AppLocale.isArabic(activity);
        int pad = BuddyTheme.dp(activity, 16);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        TextView info = new TextView(activity);
        info.setText(ar ? "اختر كل خدمة ووافق على صلاحيتها. قد تستخدم الخدمات حسابات مختلفة؛ تحقق قبل العمل. Drive يعرض ملفات التطبيق المصرّح بها فقط، وGmail وCalendar للقراءة فقط."
                : "Connect and approve each service separately. Services may use different accounts; check before acting. Drive shows app-authorized files only; Gmail and Calendar are read-only.");
        root.addView(info);
        TextView state = new TextView(activity);
        state.setTextIsSelectable(true);
        root.addView(state);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.VERTICAL);
        root.addView(actions);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(root);
        Dialog dialog = new AlertDialog.Builder(activity).setTitle("Google Workspace")
                .setView(scroll).setNegativeButton(ar ? "إغلاق" : "Close", null).create();
        Runnable refresh = () -> {
            StringBuilder text = new StringBuilder();
            for (String id : new String[]{"google_drive", "gmail", "google_calendar"}) {
                PluginCatalog.Plugin p = PluginCatalog.byId(id);
                text.append(p.name).append(": ").append(OAuthClient.isConnected(activity, id)
                        ? (ar ? "متصل · " : "connected · ") + OAuthClient.user(activity, id)
                        : (ar ? "غير متصل" : "not connected")).append('\n');
            }
            state.setText(text.toString());
        };
        refresh.run();
        for (String id : new String[]{"google_drive", "gmail", "google_calendar"}) {
            PluginCatalog.Plugin p = PluginCatalog.byId(id);
            android.widget.Button connect = new android.widget.Button(activity);
            connect.setText((ar ? "ربط " : "Connect ") + p.name);
            connect.setOnClickListener(v -> GoogleSignInActivity.start(activity, id));
            actions.addView(connect);
        }
        android.widget.Button refreshState = new android.widget.Button(activity);
        refreshState.setText(ar ? "تحديث حالة الاتصال" : "Refresh connection status");
        refreshState.setOnClickListener(v -> refresh.run());
        actions.addView(refreshState);
        TextView result = new TextView(activity);
        result.setTextIsSelectable(true);
        result.setPadding(0, pad, 0, pad);
        GoogleWorkspaceManager workspace = new GoogleWorkspaceManager(activity);
        java.util.concurrent.atomic.AtomicBoolean busy = new java.util.concurrent.atomic.AtomicBoolean(false);
        addAction(activity, actions, ar ? "عرض ملفات Drive" : "List Drive files", result, dialog, busy,
                () -> workspace.listDriveFiles().toString(2));
        addAction(activity, actions, ar ? "آخر 5 رسائل واردة" : "Latest 5 inbox headers", result, dialog, busy,
                () -> workspace.checkInbox().toString(2));
        addAction(activity, actions, ar ? "المواعيد القادمة" : "Upcoming events", result, dialog, busy,
                () -> workspace.getUpcomingEvents(5).toString(2));
        android.widget.Button readMessage = new android.widget.Button(activity);
        readMessage.setText(ar ? "قراءة رسالة بواسطة المعرّف" : "Read message by ID");
        readMessage.setOnClickListener(v -> {
            if (busy.get()) return;
            EditText id = new EditText(activity);
            id.setHint("Gmail message ID");
            new AlertDialog.Builder(activity).setTitle(ar ? "قراءة نص الرسالة" : "Read message text")
                    .setView(id).setNegativeButton(ar ? "إلغاء" : "Cancel", null)
                    .setPositiveButton(ar ? "قراءة" : "Read", (d, w) -> {
                        String messageId = id.getText().toString().trim();
                        run(activity, dialog, result, busy, () -> workspace.readMessage(messageId).toString(2));
                    }).show();
        });
        actions.addView(readMessage);
        android.widget.Button create = new android.widget.Button(activity);
        create.setText(ar ? "إنشاء ملف نصي في Drive" : "Create Drive text file");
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
                        run(activity, dialog, result, busy, () -> workspace.openOrCreateFile(name, body).toString(2));
                    }).show();
        });
        actions.addView(create);
        android.widget.Button disconnect = new android.widget.Button(activity);
        disconnect.setText(ar ? "فصل خدمات Google محلياً" : "Disconnect Google services locally");
        disconnect.setOnClickListener(v -> new AlertDialog.Builder(activity)
                .setMessage(ar ? "حذف رموز الخدمات من الجهاز؟ لا يلغي ذلك الموافقة لدى Google." : "Remove service tokens from this device? This does not revoke Google consent.")
                .setNegativeButton(ar ? "إلغاء" : "Cancel", null)
                .setPositiveButton(ar ? "فصل" : "Disconnect", (d, w) -> {
                    for (String id : new String[]{"google_drive", "gmail", "google_calendar"}) OAuthClient.disconnect(activity, id);
                    result.setText(""); refresh.run();
                }).show());
        actions.addView(disconnect);
        root.addView(result);
        dialog.show();
    }

    private static void addAction(Activity a, LinearLayout parent, String label, TextView result, Dialog dialog, java.util.concurrent.atomic.AtomicBoolean busy, Job job) {
        android.widget.Button button = new android.widget.Button(a);
        button.setText(label);
        button.setOnClickListener(v -> run(a, dialog, result, busy, job));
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
                if (!a.isFinishing() && !a.isDestroyed() && dialog.isShowing()) output.setText(answer);
            });
        }, "workspace-request").start();
    }
}
