package com.heroes.gpt;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewParent;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared "run with live terminal" helper for every screen that executes code
 * (emulator sheet, Mahdi editor, artifact preview, script runner).
 *
 * Shell scripts stream their output line by line while the Linux sandbox is
 * downloading, installing tools and running; other languages behave as before.
 */
public final class SandboxRunUi {

    public interface Done {
        void onDone(UniversalRunner.Result result);
    }

    /** Handle for a run in progress. */
    public static final class Session {
        private final LinuxSandbox.Cancel cancel = new LinuxSandbox.Cancel();
        private volatile boolean running = true;

        public boolean isRunning() {
            return running;
        }

        public void cancel() {
            cancel.cancel();
        }
    }

    private static final int LIVE_CHARS = 24_000;
    private static final long FRAME_MS = 90L;

    private SandboxRunUi() {}

    /** Turns the visible project into /workspace files so scripts can use package.json etc. */
    public static Map<String, String> projectFiles(List<CodeArtifacts.Artifact> project) {
        Map<String, String> out = new LinkedHashMap<>();
        if (project == null) return out;
        long budget = 8L * 1024 * 1024;
        for (CodeArtifacts.Artifact a : project) {
            if (a == null || a.fileName == null || a.content == null) continue;
            String rel = SandboxScript.safeRelativePath(a.fileName);
            if (rel == null) continue;
            budget -= a.content.length();
            if (budget < 0) break;
            out.put(rel, a.content);
        }
        return out;
    }

    public static Session run(final Activity activity, final TextView term, final String fileName,
                              final String ext, final String code, final String stdin,
                              final List<CodeArtifacts.Artifact> project, final Done done) {
        final Session session = new Session();
        final Handler ui = new Handler(Looper.getMainLooper());
        final boolean shell = UniversalRunner.isShellExt(UniversalRunner.normalizeExt(fileName, ext));
        final StringBuilder live = new StringBuilder();
        final boolean[] framePending = {false};
        final String header = term == null || term.getText() == null ? "" : term.getText().toString();

        final Runnable paint = () -> {
            String snapshot;
            synchronized (live) {
                framePending[0] = false;
                snapshot = live.toString();
            }
            if (term == null || !session.running) return;
            if (activity.isFinishing() || activity.isDestroyed()) return;
            int maxLines = term.getMaxLines();
            if (maxLines > 0 && maxLines < 400) {
                // Small strips can only show a few rows: keep the newest ones visible.
                term.setText(lastLines(snapshot.trim(), maxLines));
            } else {
                term.setText(header.isEmpty() ? snapshot : header + "\n" + snapshot);
            }
            scrollToEnd(term);
        };

        final UniversalRunner.RunOptions opts = new UniversalRunner.RunOptions();
        opts.cancel = session.cancel;
        if (shell) {
            opts.projectFiles = projectFiles(project);
            opts.output = line -> {
                boolean schedule;
                synchronized (live) {
                    live.append(line).append('\n');
                    if (live.length() > LIVE_CHARS) {
                        int cut = live.indexOf("\n", live.length() - LIVE_CHARS);
                        live.delete(0, cut < 0 ? live.length() - LIVE_CHARS : cut + 1);
                    }
                    schedule = !framePending[0];
                    framePending[0] = true;
                }
                if (schedule) ui.postDelayed(paint, FRAME_MS);
            };
        }

        Thread worker = new Thread(() -> {
            UniversalRunner.Result r;
            try {
                r = UniversalRunner.run(activity.getApplicationContext(), fileName, ext, code, stdin, opts);
            } catch (Throwable t) {
                r = new UniversalRunner.Result();
                r.ok = false;
                r.exitCode = 1;
                r.engine = "HEROES Runner";
                r.stderr = "تعذّر التشغيل: " + t.getClass().getSimpleName()
                        + (t.getMessage() == null ? "" : " — " + t.getMessage());
            }
            final UniversalRunner.Result fr = r;
            ui.post(() -> {
                session.running = false;
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (done != null) done.onDone(fr);
                if (term != null && shell) scrollToEnd(term);
            });
        }, "heroes-run");
        worker.setDaemon(true);
        worker.start();
        return session;
    }

    /** Keeps the end of a long run log: that is where errors are. */
    public static String lastLines(String text, int maxLines) {
        if (text == null) return "";
        if (maxLines <= 0) return text;
        String[] lines = text.split("\n", -1);
        if (lines.length <= maxLines) return text;
        int keep = Math.max(1, maxLines - 1);
        StringBuilder sb = new StringBuilder("… (+" + (lines.length - keep) + " lines)\n");
        for (int i = lines.length - keep; i < lines.length; i++) {
            sb.append(lines[i]);
            if (i < lines.length - 1) sb.append('\n');
        }
        return sb.toString();
    }

    private static void scrollToEnd(final View v) {
        ViewParent p = v.getParent();
        while (p instanceof View) {
            if (p instanceof ScrollView) {
                final ScrollView sv = (ScrollView) p;
                sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
                return;
            }
            p = p.getParent();
        }
    }
}
