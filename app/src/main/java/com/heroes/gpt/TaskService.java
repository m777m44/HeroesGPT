package com.heroes.gpt;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

/**
 * Keeps a running task (model calls, builds, GitHub commits) alive when the app is left or the
 * screen is locked: a foreground service with a partial wake lock and an ongoing notification
 * that shows the current step and has a button to cancel the task.
 *
 * The work itself runs on the app's own threads; this service only keeps the process running
 * and reports. All entry points are safe to call from any thread and never throw.
 *
 * v31 — the safety net around it (rules in {@link TaskRevival}):
 * <ul>
 *   <li>the service is sticky while a task runs, so the system recreates it after reclaiming
 *       the process;</li>
 *   <li>a swipe out of the recent apps schedules an alarm that checks the service a moment
 *       later, and a watchdog alarm checks it every few minutes;</li>
 *   <li>the task in flight is noted on disk. When a restart finds the note but no running task
 *       (the process was ended), the user gets a notice with a Resume button that continues the
 *       task in its chat. A dead process cannot be continued silently: its threads are gone.</li>
 * </ul>
 */
public class TaskService extends Service {

    static final String CHANNEL_RUNNING = "heroes_task_running";
    static final String CHANNEL_DONE = "heroes_task_done";
    static final int NOTIF_RUNNING = 7301;
    static final int NOTIF_DONE = 7302;
    static final int NOTIF_INTERRUPTED = 7303;
    /** v32: "the connection is back" after a task ended as offline. */
    static final int NOTIF_NETWORK_BACK = 7304;
    static final String ACTION_START = "com.heroes.gpt.task.START";
    static final String ACTION_STOP = "com.heroes.gpt.task.STOP";
    static final String ACTION_REVIVE = "com.heroes.gpt.task.REVIVE";
    /** Intent extra of the chat screen: offer to continue the interrupted task. */
    static final String EXTRA_RESUME = "resume_task";
    private static final String PREFS = "heroes_task";
    private static final String K_STARTED = "started";
    private static final String K_CHAT = "chat";
    private static final String K_STATUS = "status";
    private static final String K_NOTIFIED = "notified";
    /** The wake lock is renewed by the watchdog for at most this long after a task began. */
    private static final long WAKE_LOCK_TOTAL_MS = 12 * 60 * 60 * 1000L;
    /** The wake lock is released after this long even if a task never reports its end. */
    private static final long WAKE_LOCK_MAX_MS = 3 * 60 * 60 * 1000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile TaskService instance;
    /** A task is in flight (set by begin, cleared by end). */
    private static volatile boolean wanted;
    /** A task's threads are running in this process, with or without the service. */
    private static volatile boolean alive;
    private static long lastMarkerWrite;
    private static volatile String status = "";
    private static volatile String chatId = "";
    private static volatile long startedAt;
    private static volatile boolean stopRequested;
    private static long lastPost;

    private PowerManager.WakeLock wakeLock;
    private boolean foreground;

    static boolean isRunning() { return wanted; }

    /** True while a task's threads run in this process (also when the service could not start). */
    static boolean isAlive() { return alive; }

    /** True from the moment the user pressed the notification's stop button until the next task. */
    static boolean stoppedByUser() { return stopRequested; }

    /** Starts the service for a new task. Call while the app is visible. */
    static void begin(final Context c, final String chat, final String firstStatus) {
        final Context app = c.getApplicationContext();
        MAIN.post(() -> {
            wanted = true;
            alive = true;
            stopRequested = false;
            chatId = chat == null ? "" : chat;
            status = TaskStatus.clip(firstStatus);
            startedAt = System.currentTimeMillis();
            writeMarker(app, startedAt, chatId, status);
            scheduleCheck(app, false);
            try {
                NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    nm.cancel(NOTIF_DONE);
                    nm.cancel(NOTIF_INTERRUPTED);
                }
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
            if (alive && TaskRevival.markerDue(lastMarkerWrite, now)) {
                lastMarkerWrite = now;
                try {
                    Context app = s != null ? s.getApplicationContext() : appContext;
                    if (app != null) prefs(app).edit().putString(K_STATUS, clipped).apply();
                } catch (Throwable ignored) { }
            }
            if (s == null || !s.foreground || now - lastPost < 2000) return;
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
            alive = false;
            clearMarker(app);
            cancelCheck(app);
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
        appContext = getApplicationContext();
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
            // The user ended it: nothing to resume later.
            clearMarker(this);
            cancelCheck(this);
            shutDown();
            return START_NOT_STICKY;
        }
        if (intent == null && !wanted) {
            // v31: the system recreated the sticky service in a new process. The task's threads
            // went with the old one, so say so and offer to continue instead of pretending.
            revive(this);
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
        // v31: sticky, so the system brings the service back if it reclaims the process.
        return TaskRevival.sticky(wanted, false) ? START_STICKY : START_NOT_STICKY;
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
        // v31: an alarm looks again in a moment. It puts the service back when a vendor's task
        // manager stopped it, and tells the user when the whole process was ended.
        if (alive) scheduleCheck(this, true);
        super.onTaskRemoved(rootIntent);
    }

    // ------------------------------------------------------------------ v31: marker, alarm, revival

    private static volatile Context appContext;

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void writeMarker(Context c, long started, String chat, String firstStatus) {
        try {
            appContext = c.getApplicationContext();
            lastMarkerWrite = System.currentTimeMillis();
            // commit(): the note must be on disk before the process can be ended.
            prefs(c).edit().putLong(K_STARTED, started).putString(K_CHAT, chat == null ? "" : chat)
                    .putString(K_STATUS, firstStatus == null ? "" : firstStatus)
                    .putBoolean(K_NOTIFIED, false).commit();
        } catch (Throwable ignored) { }
    }

    private static void clearMarker(Context c) {
        try {
            prefs(c).edit().clear().commit();
        } catch (Throwable ignored) { }
    }

    private static PendingIntent checkIntent(Context c) {
        Intent i = new Intent(c, TaskRestartReceiver.class).setAction(ACTION_REVIVE);
        return PendingIntent.getBroadcast(c, 5, i, PendingIntent.FLAG_UPDATE_CURRENT | immutable());
    }

    /** Schedules the next look at the task: soon after a swipe, otherwise the watchdog interval. */
    static void scheduleCheck(Context c, boolean afterSwipe) {
        try {
            Context app = c.getApplicationContext();
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            long at = SystemClock.elapsedRealtime() + TaskRevival.delay(afterSwipe);
            PendingIntent pi = checkIntent(app);
            if (afterSwipe) {
                // An exact alarm when the phone allows it (always below Android 12, and for apps
                // freed from battery restrictions); otherwise the system picks the moment.
                try {
                    if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                        am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
                        return;
                    }
                } catch (Throwable ignored) { }
            }
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
        } catch (Throwable ignored) { }
    }

    private static void cancelCheck(Context c) {
        try {
            Context app = c.getApplicationContext();
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(checkIntent(app));
        } catch (Throwable ignored) { }
    }

    /**
     * Called by the alarm, after a reboot and when the system recreates the service: keeps the
     * service of a running task in the foreground, or tells the user that the task was ended.
     * Main thread.
     */
    static void revive(Context c) {
        try {
            Context app = c.getApplicationContext();
            SharedPreferences sp = prefs(app);
            long started = sp.getLong(K_STARTED, 0);
            long now = System.currentTimeMillis();
            int what = TaskRevival.decide(alive, started, sp.getBoolean(K_NOTIFIED, false), now);
            if (what == TaskRevival.KEEP) {
                TaskService s = instance;
                if (wanted && (s == null || !s.foreground)) {
                    try {
                        Intent i = new Intent(app, TaskService.class).setAction(ACTION_START);
                        if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i);
                        else app.startService(i);
                    } catch (Throwable ignored) {
                        // Not allowed from the background on this phone: the task still runs.
                    }
                } else if (s != null && wanted && now - startedAt < WAKE_LOCK_TOTAL_MS) {
                    s.acquireWakeLock();
                }
                scheduleCheck(app, false);
            } else if (what == TaskRevival.INTERRUPTED) {
                sp.edit().putBoolean(K_NOTIFIED, true).commit();
                postInterrupted(app, sp.getString(K_CHAT, ""), sp.getString(K_STATUS, ""));
            } else if (started > 0 && TaskRevival.isStale(started, now)) {
                clearMarker(app);
            }
        } catch (Throwable ignored) { }
    }

    /**
     * The task the system ended, for the chat screen: {chat id, last status}, or null when there
     * is none. Reading it removes the note and its notification, so the question is asked once.
     */
    static String[] takeInterrupted(Context c) {
        try {
            SharedPreferences sp = prefs(c);
            long started = sp.getLong(K_STARTED, 0);
            if (started <= 0) return null;
            if (!TaskRevival.shouldOfferResume(alive, started, System.currentTimeMillis())) {
                if (!alive) clearMarker(c);
                return null;
            }
            String[] out = {sp.getString(K_CHAT, ""), sp.getString(K_STATUS, "")};
            clearMarker(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_INTERRUPTED);
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Debug and tests: writes the note a task leaves behind, as if its process had just been ended. */
    static void leaveMarkerForTest(Context c, String chat, String lastStatus) {
        alive = false;
        wanted = false;
        writeMarker(c, System.currentTimeMillis(), chat, TaskStatus.clip(lastStatus));
    }

    private static void postInterrupted(Context c, String chat, String lastStatus) {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            ensureChannels(c);
            boolean ar = AppLocale.isArabic(c);
            String text = TaskStatus.interruptedText(ar, lastStatus);
            PendingIntent resume = openChat(c, chat, 4, true);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CHANNEL_DONE) : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.bubble_face)
                    .setContentTitle(TaskStatus.interruptedTitle(ar))
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setShowWhen(true)
                    .setContentIntent(resume)
                    .addAction(new Notification.Action.Builder(null, TaskStatus.resumeLabel(ar), resume).build());
            if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
            if (Build.VERSION.SDK_INT >= 21) b.setCategory(Notification.CATEGORY_ERROR);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_INTERRUPTED, b.build());
        } catch (Throwable ignored) { }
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
        return openChat(c, chat, requestCode, false);
    }

    private static PendingIntent openChat(Context c, String chat, int requestCode, boolean resume) {
        Intent open = new Intent(c, ConsoleActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (chat != null && !chat.isEmpty()) open.putExtra("chat_id", chat);
        if (resume) open.putExtra(EXTRA_RESUME, true);
        else open.putExtra("from_task_notification", true);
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
                .addAction(new Notification.Action.Builder(null, TaskStatus.stopLabel(ar), stop).build())
                // v31: an explicit way back next to the stop button.
                .addAction(new Notification.Action.Builder(null, TaskStatus.openLabel(ar), openChat(this, chatId, 2)).build());
        if (Build.VERSION.SDK_INT >= 21) b.setCategory(Notification.CATEGORY_PROGRESS);
        // Android 12+ shows the notification of a foreground service after ten seconds: a quick
        // answer comes and goes without one, a long task gets it.
        return b.build();
    }

    /** v32: the chat of the task that is running now; "" when there is none. */
    static String currentChat() {
        String chat = chatId;
        return chat == null ? "" : chat;
    }

    /**
     * v32: a task ended as "offline" earlier and the connection is back now (called by the
     * WorkManager job). The notice opens the chat of that task.
     */
    static void postNetworkBack(Context c, String chat) {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            ensureChannels(c);
            boolean ar = AppLocale.isArabic(c);
            String text = TaskStatus.networkBackText(ar);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CHANNEL_DONE) : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.bubble_face)
                    .setContentTitle(TaskStatus.networkBackTitle(ar))
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setShowWhen(true)
                    .setContentIntent(openChat(c, chat, 6));
            if (Build.VERSION.SDK_INT >= 21) b.setCategory(Notification.CATEGORY_STATUS);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_NETWORK_BACK, b.build());
        } catch (Throwable ignored) { }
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
