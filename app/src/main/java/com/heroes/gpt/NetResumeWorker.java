package com.heroes.gpt;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/**
 * v32: a WorkManager job that runs once the phone has a connection again.
 *
 * A task that is waiting for the network waits inside the app and continues by itself. This job
 * is the safety net for the two cases the app cannot handle from inside:
 * <ul>
 *   <li>the system ended the app while the task waited: the job brings the app back, and the task
 *       service posts its "Resume" notice;</li>
 *   <li>the wait ran out and the task ended as "offline": the job posts a notice that the
 *       connection is back, which opens the chat of that task.</li>
 * </ul>
 * WorkManager keeps the job across app kills and reboots.
 */
public final class NetResumeWorker extends Worker {
    static final String WORK_NAME = "heroes-net-resume";
    private static final String KEY_NOTICE = "notice";
    private static final String KEY_CHAT = "chat";

    public NetResumeWorker(Context context, WorkerParameters params) {
        super(context, params);
    }

    @Override
    public Result doWork() {
        final Context app = getApplicationContext();
        final boolean notice = getInputData().getBoolean(KEY_NOTICE, false);
        final String chat = getInputData().getString(KEY_CHAT);
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                if (notice) TaskService.postNetworkBack(app, chat == null ? "" : chat);
                else TaskService.revive(app);
            } catch (Throwable ignored) { }
        });
        return Result.success();
    }

    /** While a task waits for the network: check on it when the connection returns. */
    static void scheduleCheck(Context c) {
        enqueue(c, false, "");
    }

    /** After a task ended as "offline": tell the user when the connection returns. */
    static void scheduleNotice(Context c, String chat) {
        enqueue(c, true, chat);
    }

    private static void enqueue(Context c, boolean notice, String chat) {
        try {
            Constraints online = new Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build();
            Data input = new Data.Builder()
                    .putBoolean(KEY_NOTICE, notice)
                    .putString(KEY_CHAT, chat == null ? "" : chat)
                    .build();
            OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(NetResumeWorker.class)
                    .setConstraints(online)
                    .setInputData(input)
                    .build();
            WorkManager.getInstance(c.getApplicationContext())
                    .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request);
        } catch (Throwable ignored) {
            // The job is a safety net; the task itself does not depend on it.
        }
    }

    static void cancel(Context c) {
        try {
            WorkManager.getInstance(c.getApplicationContext()).cancelUniqueWork(WORK_NAME);
        } catch (Throwable ignored) { }
    }
}
