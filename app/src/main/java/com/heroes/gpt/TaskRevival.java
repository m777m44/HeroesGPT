package com.heroes.gpt;

/**
 * v31 — the decisions of the background task's safety net, without Android classes so the JVM
 * suite covers them.
 *
 * The work of a task runs on the app's own threads. A foreground service, a wake lock and a
 * battery exemption keep those threads alive in every ordinary case (app left, swiped out of the
 * recent apps, screen locked). When the system ends the whole process anyway (a force stop, an
 * aggressive vendor task killer, a reboot, running out of memory) the threads are gone and no
 * service can bring them back. What can be done is done here: a small marker of the task in
 * flight is kept on disk, the service is restarted by the system or by an alarm, and the user
 * gets a notice with one button that continues the task in its chat.
 */
final class TaskRevival {

    private TaskRevival() { }

    /** The task is running in this process: keep (or restore) the foreground service. */
    static final int KEEP = 0;
    /** A task was in flight but its process is gone: tell the user and offer to resume. */
    static final int INTERRUPTED = 1;
    /** Nothing to do. */
    static final int NOTHING = 2;

    /** How soon after a swipe out of the recent apps the service is checked again. */
    static final long RESTART_DELAY_MS = 1200L;
    /** How often a running task is checked. */
    static final long WATCHDOG_MS = 3 * 60 * 1000L;
    /** A marker older than this belongs to a task nobody is waiting for any more. */
    static final long STALE_MS = 24 * 60 * 60 * 1000L;
    /** The status line of the marker is written to disk at most this often. */
    static final long MARKER_WRITE_MS = 5000L;

    /**
     * What a restart (system restart of the sticky service, alarm, boot) should do.
     *
     * @param aliveInProcess a task is running in this very process
     * @param markerStarted  start time of the task on disk, 0 when there is none
     * @param markerNotified the user was already told about this marker
     * @param now            current wall-clock time
     */
    static int decide(boolean aliveInProcess, long markerStarted, boolean markerNotified, long now) {
        if (aliveInProcess) return KEEP;
        if (markerStarted <= 0) return NOTHING;
        if (isStale(markerStarted, now)) return NOTHING;
        return markerNotified ? NOTHING : INTERRUPTED;
    }

    /** True when the marker should be thrown away without a word. */
    static boolean isStale(long markerStarted, long now) {
        if (markerStarted <= 0) return true;
        long age = now - markerStarted;
        // A clock that jumped backwards must not keep a marker for ever.
        return age > STALE_MS || age < -STALE_MS;
    }

    /** True when the app should offer to resume: a marker of a task that is not running here. */
    static boolean shouldOfferResume(boolean aliveInProcess, long markerStarted, long now) {
        return !aliveInProcess && markerStarted > 0 && !isStale(markerStarted, now);
    }

    /** Delay of the next check: soon after a swipe, otherwise the watchdog interval. */
    static long delay(boolean afterSwipe) {
        return afterSwipe ? RESTART_DELAY_MS : WATCHDOG_MS;
    }

    /**
     * What {@code onStartCommand} returns: sticky while a task is wanted, so the system brings
     * the service back after it reclaims the process; not sticky once the task has ended.
     */
    static boolean sticky(boolean taskWanted, boolean stopAction) {
        return taskWanted && !stopAction;
    }

    /** True when the status line on disk is due for a rewrite. */
    static boolean markerDue(long lastWrite, long now) {
        return now - lastWrite >= MARKER_WRITE_MS || now < lastWrite;
    }
}
