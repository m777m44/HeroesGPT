package com.heroes.gpt;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/**
 * Keeps a running task (model calls, builds, GitHub commits) alive when the app is left or the
 * screen is locked: a foreground service with a partial wake lock and an ongoing notification
 * that shows the current step and has a button to cancel the task.
 *
 * The work itself runs on the app's own threads; this service only keeps the process running
 * and reports. All entry points are safe to call from any thread and never throw.
 */
public class TaskService extends Service {

    static final String CHANNEL_RUNNING = "heroes_task_running";
    static final String CHANNEL_DONE = "heroes_task_done";
    static final int NOTIF_RUNNING = 7301;
    static final int NOTIF_DONE = 7302;
    static final String ACTION_START = "com.heroes.gpt.task.START";
    static final String ACTION_STOP = "com.heroes.gpt.task.STOP";
    /** The wake lock is released after this long even if a task never reports its end. */
    private static final long WAKE_LOCK_MAX_MS = 3 * 60 * 60 * 1000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile TaskService instance;
    /** A task is in flight (set by begin, cleared by end). */
    private static volatile boolean wanted;
    private static volatile String status = "";
    private static volatile String chatId = "";
    private static volatile long startedAt;
    private static volatile boolean stopRequested;
    private static long lastPost;

    private PowerManager.WakeLock wakeLock;
    private boolean foreground;

    static boolean isRunning() { return wanted; }

    /** True from the moment the user pressed the notification's stop button until the next task. */
    static boolean stoppedByUser() { return stopRequested; }

    /** Starts the service for a new task. Call while the app is visible. */
    static void begin(final Context c, final String chat, final String firstStatus) {
        final Context app = c.getApplicationContext();
        MAIN.post(() -> {
            wanted = true;
            stopRequested = false;
            chatId = chat == null ? "" : chat;
            status = TaskStatus.clip(firstStatus);
            startedAt = System.currentTimeMillis();
            try {
                NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(NOTIF_DONE);
                Intent i = new Intent(app, TaskService.class).setAction(ACTION_START);
                if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i);
                else app.startService(i);
            } catch (Throwable t) {
                // Started from the background or blocked by the system: the task still runs,
                // only without the keep-alive.
                wanted = false;
            }
        });
    }

    /** Updates the line shown in the ongoing notification. */
    static void update(final String text) {
        final String clipped = TaskStatus.clip(text);
        if (clipped.isEmpty() || !wanted) return;
        MAIN.post(() -> {
            status = clipped;
            TaskService s = instance;
            long now = System.currentTimeMillis();
            if (s == null || !s.foreground || now - lastPost < 900) return;
            lastPost = now;
            s.postRunning();
        });
    }

    /**
     * The task ended: stops the service and, when {@code notify} is set, posts the completion
     * notification that opens the chat.
     */
    static void end(final Context c, final boolean ok, final boolean stopped, final String summary,
                    final boolean notify) {
        final Context app = c.getApplicationContext();
        MAIN.post(() -> {
            boolean was = wanted;
            wanted = false;
            TaskService s = instance;
            if (s != null) s.shutDown();
            if (was && notify) postDone(app, ok, stopped, summary);
        });
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            // The user pressed the stop button: cancel the task, then go away.
            stopRequested = true;
            try { BuddyAccessibilityService.takeBackControl(); } catch (Throwable ignored) { }
            try { Api.cancelActive(); } catch (Throwable ignored) { }
            wanted = false;
            shutDown();
            return START_NOT_STICKY;
        }
        // startForegroundService() must always be answered with startForeground().
        goForeground();
        if (!wanted) {
            // The task ended before the service came up.
            shutDown();
            return START_NOT_STICKY;
        }
        acquireWakeLock();
        return START_NOT_STICKY;
    }

    private void goForeground() {
        try {
            ensureChannels(this);
            Notification n = buildRunning();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_RUNNING, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIF_RUNNING, n);
            }
            foreground = true;
        } catch (Throwable t) {
            foreground = false;
        }
    }

    private void acquireWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) return;
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HeroesGPT:task");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(WAKE_LOCK_MAX_MS);
        } catch (Throwable ignored) { }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Throwable ignored) { }
        wakeLock = null;
    }

    private void shutDown() {
        releaseWakeLock();
        try {
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
            else stopForeground(true);
        } catch (Throwable ignored) { }
        foreground = false;
        try { stopSelf(); } catch (Throwable ignored) { }
    }

    @Override
    public void onDestroy() {
        releaseWakeLock();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Swiped away from recents: the task keeps running; the notification stays as the way back.
        super.onTaskRemoved(rootIntent);
    }

    private void postRunning() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_RUNNING, buildRunning());
        } catch (Throwable ignored) { }
    }

    private static int immutable() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    private static PendingIntent openChat(Context c, String chat, int requestCode) {
        Intent open = new Intent(c, ConsoleActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (chat != null && !chat.isEmpty()) open.putExtra("chat_id", chat);
        open.putExtra("from_task_notification", true);
        return PendingIntent.getActivity(c, requestCode, open, PendingIntent.FLAG_UPDATE_CURRENT | immutable());
    }

    private Notification buildRunning() {
        boolean ar = AppLocale.isArabic(this);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, TaskService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | immutable());
        String line = status == null || status.isEmpty() ? TaskStatus.defaultStatus(ar) : status;
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_RUNNING) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.bubble_face)
                .setContentTitle(TaskStatus.title(ar, true))
                .setContentText(line)
                .setStyle(new Notification.BigTextStyle().bigText(line))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setWhen(startedAt == 0 ? System.currentTimeMillis() : startedAt)
                .setUsesChronometer(true)
                .setContentIntent(openChat(this, chatId, 2))
                .addAction(new Notification.Action.Builder(null, TaskStatus.stopLabel(ar), stop).build());
        if (Build.VERSION.SDK_INT >= 21) b.setCategory(Notification.CATEGORY_PROGRESS);
        // Android 12+ shows the notification of a foreground service after ten seconds: a quick
        // answer comes and goes without one, a long task gets it.
        return b.build();
    }

    private static void postDone(Context c, boolean ok, boolean stopped, String summary) {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            ensureChannels(c);
            boolean ar = AppLocale.isArabic(c);
            String text = TaskStatus.clip(summary);
            if (text.isEmpty()) text = TaskStatus.doneText(ar);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CHANNEL_DONE) : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.bubble_face)
                    .setContentTitle(TaskStatus.doneTitle(ar, ok, stopped))
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setShowWhen(true)
                    .setContentIntent(openChat(c, chatId, 3));
            if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
            if (Build.VERSION.SDK_INT >= 21) b.setCategory(Notification.CATEGORY_STATUS);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_DONE, b.build());
        } catch (Throwable ignored) { }
    }

    static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        boolean ar = AppLocale.isArabic(c);
        NotificationChannel running = new NotificationChannel(CHANNEL_RUNNING,
                ar ? "المهام الجارية" : "Running tasks", NotificationManager.IMPORTANCE_LOW);
        running.setDescription(ar ? "يظهر أثناء عمل HEROES AGENTS في الخلفية" : "Shown while HEROES AGENTS works in the background");
        running.setShowBadge(false);
        nm.createNotificationChannel(running);
        NotificationChannel done = new NotificationChannel(CHANNEL_DONE,
                ar ? "اكتمال المهام" : "Finished tasks", NotificationManager.IMPORTANCE_HIGH);
        done.setDescription(ar ? "تنبيه عند اكتمال مهمة في الخلفية" : "Alert when a background task finishes");
        nm.createNotificationChannel(done);
    }
}
