package com.heroes.gpt;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * v31 — woken by the alarm that {@link TaskService} sets (after a swipe out of the recent apps
 * and as a watchdog while a task runs) and once after a reboot. It only asks the service's
 * static side to look at the task: keep the foreground service up when the task is running, or
 * tell the user that the system ended it. Never starts work by itself.
 */
public class TaskRestartReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        if (TaskService.ACTION_REVIVE.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            try {
                TaskService.revive(context);
            } catch (Throwable ignored) { }
        }
        if (HeroesBackendService.ACTION_REVIVE.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            try {
                HeroesBackendService.revive(context);
            } catch (Throwable ignored) { }
        }
    }
}
