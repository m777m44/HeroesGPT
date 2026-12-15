package com.heroes.gpt;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;

/**
 * Persistent foreground service keeping the HEROES local HTTP backend ({@link TitanServer})
 * and the local JSON-RPC 2.0 MCP server ({@link BuddyMcpServer} on 127.0.0.1:8765) running
 * continuously in the background even when the user leaves or closes the app.
 *
 * Users can stop it at any time via the ongoing notification's Stop action or by disabling
 * the {@code heroes_bg_engine} setting.
 */
public class HeroesBackendService extends Service {

    static final String CHANNEL_ID = "heroes_backend_engine";
    static final int NOTIF_ID = 7350;
    static final String ACTION_START = "com.heroes.gpt.backend.START";
    static final String ACTION_STOP = "com.heroes.gpt.backend.STOP";
    static final String ACTION_REVIVE = "com.heroes.gpt.backend.REVIVE";
    static final String SETTING_ENABLED = "heroes_bg_engine";
    private static final long WAKE_LOCK_MS = 6L * 60 * 60 * 1000L;

    private static volatile boolean running;
    private static volatile int serverPort;
    private static volatile String lastError = "";
    private PowerManager.WakeLock wakeLock;
    private boolean foreground;

    public static boolean isRunning() {
        return running;
    }

    public static int backendPort() {
        return serverPort;
    }

    public static boolean isEnabled(Context c) {
        if (c == null) return true;
        try {
            return !"0".equals(Stores.setting(c, SETTING_ENABLED));
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static String statusLine() {
        if (running) {
            return "Running" + (serverPort > 0 ? " (:" + serverPort + " · MCP :8765)" : " (MCP :8765)");
        }
        if (lastError != null && !lastError.isEmpty()) return "Standby (" + lastError + ")";
        return "Standby";
    }

    /** Safe entry point to boot the persistent background engine from any screen. */
    public static void start(Context c) {
        if (c == null) return;
        Context app = c.getApplicationContext();
        if (!isEnabled(app)) return;
        // Always warm the loopback servers inside the process even if FGS start is deferred.
        ensureLoopbackServersAsync(app);
        try {
            Intent i = new Intent(app, HeroesBackendService.class).setAction(ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) {
                app.startForegroundService(i);
            } else {
                app.startService(i);
            }
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName();
        }
    }

    /** Called by TaskRestartReceiver after reboot, package update, or task removal. */
    public static void revive(Context c) {
        if (c == null) return;
        Context app = c.getApplicationContext();
        if (!isEnabled(app)) return;
        start(app);
    }

    public static void stop(Context c) {
        if (c == null) return;
        Context app = c.getApplicationContext();
        running = false;
        try {
            cancelReviveAlarm(app);
            Intent i = new Intent(app, HeroesBackendService.class).setAction(ACTION_STOP);
            app.startService(i);
        } catch (Throwable ignored) {
            try { app.stopService(new Intent(app, HeroesBackendService.class)); } catch (Throwable ignored2) { }
        }
    }

    private static void ensureLoopbackServersAsync(Context app) {
        Thread t = new Thread(() -> {
            try {
                TitanStore.init(app);
                TitanServer srv = TitanServer.get(app);
                srv.start();
                serverPort = srv.port();
            } catch (Throwable e) {
                lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            try {
                BuddyMcpServer.ensureStarted(app);
            } catch (Throwable ignored) { }
        }, "heroes-backend-boot");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            running = false;
            releaseWakeLock();
            cancelReviveAlarm(this);
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!isEnabled(this)) {
            running = false;
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }
        ensureChannel();
        startForegroundCompat();
        running = true;
        acquireWakeLock();
        ensureLoopbackServersAsync(getApplicationContext());
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (isEnabled(this)) {
            scheduleReviveAlarm(this, 3_000L);
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        releaseWakeLock();
        if (running && isEnabled(this)) {
            scheduleReviveAlarm(this, 5_000L);
        }
        super.onDestroy();
    }

    private void startForegroundCompat() {
        try {
            Notification n = buildNotification();
            startForeground(NOTIF_ID, n);
            foreground = true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName();
        }
    }

    private void stopForegroundCompat() {
        if (!foreground) return;
        try {
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
            else stopForeground(true);
        } catch (Throwable ignored) { }
        foreground = false;
    }

    private Notification buildNotification() {
        boolean ar = AppLocale.isArabic(this);
        String title = ar ? "HEROES · المحرك الخلفي يعمل" : "HEROES · Background Engine Active";
        String body = ar
                ? "الخادم المحلي و MCP (:8765) جاهزان للوكلاء والأدوات"
                : "Local Backend & MCP (:8765) ready for agents and tools";
        Intent open = new Intent(this, ConsoleActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 7351, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, HeroesBackendService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 7352, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.bubble_face)
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openPi)
                .addAction(0, ar ? "إيقاف" : "Stop", stopPi);
        if (Build.VERSION.SDK_INT >= 21) b.setCategory(Notification.CATEGORY_SERVICE);
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null || nm.getNotificationChannel(CHANNEL_ID) != null) return;
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "HEROES Background Engine", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Keeps the local HEROES backend and MCP server alive for autonomous agents.");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        } catch (Throwable ignored) { }
    }

    private void acquireWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) return;
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null) return;
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "heroesgpt:backend");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(WAKE_LOCK_MS);
        } catch (Throwable ignored) { }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Throwable ignored) { }
        wakeLock = null;
    }

    private static void scheduleReviveAlarm(Context c, long delayMs) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(c, TaskRestartReceiver.class).setAction(ACTION_REVIVE);
            PendingIntent pi = PendingIntent.getBroadcast(c, 7359, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long at = SystemClock.elapsedRealtime() + delayMs;
            am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
        } catch (Throwable ignored) { }
    }

    private static void cancelReviveAlarm(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(c, TaskRestartReceiver.class).setAction(ACTION_REVIVE);
            PendingIntent pi = PendingIntent.getBroadcast(c, 7359, i,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (pi != null) am.cancel(pi);
        } catch (Throwable ignored) { }
    }
}
