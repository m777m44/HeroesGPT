package com.heroes.gpt;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

/**
 * v45 — keeps a DSH harness session alive (local sandbox run or an open
 * remote host connection) when the app goes to the background: an ongoing
 * notification with a stop action, mirroring dsh-Go's foreground engine
 * service. Registered as specialUse like FloatingBubbleService; the actual
 * work runs on the app's own threads — this service only pins the process
 * and reports state through DshStatusLine.
 */
public class DshForegroundService extends Service {

    static final String CHANNEL = "heroes_dsh_engine";
    static final int NOTIF = 7401;
    static final String ACTION_STOP = "com.heroes.gpt.dsh.STOP";

    private static volatile boolean running;

    static void start(Context c, String label) {
        try {
            Intent i = new Intent(c, DshForegroundService.class);
            Context app = c.getApplicationContext();
            if (android.os.Build.VERSION.SDK_INT >= 26) app.startForegroundService(i);
            else app.startService(i);
            running = true;
            DshStatusLine.push("dsh-engine", label);
        } catch (Exception ignored) {
        }
    }

    static void stop(Context c) {
        try {
            c.getApplicationContext().stopService(new Intent(c, DshForegroundService.class));
        } catch (Exception ignored) {
        }
        running = false;
    }

    static boolean isRunning() {
        return running;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            DshEngine.exec(getApplicationContext(), "stop", "");
            stopSelf();
            return android.app.Service.START_NOT_STICKY;
        }
        startForeground(NOTIF, buildNotification());
        return android.app.Service.START_STICKY;
    }

    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (android.os.Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "محرك DSH",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("يجعل جلسة DSH حية في الخلفية");
            nm.createNotificationChannel(ch);
        }
        Notification.Builder b = android.os.Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("HEROES · محرك DSH يعمل")
                .setContentText("جلسة DeepSeek Harness نشطة — اضغط للعودة")
                .setOngoing(true);
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (open != null) {
            b.setContentIntent(PendingIntent.getActivity(this, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        Intent stop = new Intent(this, DshForegroundService.class).setAction(ACTION_STOP);
        b.addAction(new Notification.Action.Builder(null, "إيقاف",
                PendingIntent.getService(this, 1, stop,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        return b.build();
    }
}
