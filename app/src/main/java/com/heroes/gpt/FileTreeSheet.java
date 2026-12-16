package com.heroes.gpt;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.PathInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Glass file explorer overlay for the whole conversation's generated project:
 * tree on top, read-only preview of the selected file below, quick actions at the bottom.
 */
final class FileTreeSheet {

    interface Callbacks {
        void onOpen(CodeArtifacts.Artifact a);

        void onEdit(CodeArtifacts.Artifact a);

        void onRun(CodeArtifacts.Artifact a);
    }

    private static final int PREVIEW_LINES = 220;

    private FileTreeSheet() {}

    static Dialog show(final Activity act, List<CodeArtifacts.Artifact> files, String focusPath,
                       final Callbacks cb) {
        if (act.isFinishing() || act.isDestroyed() || files == null || files.isEmpty()) return null;

        // Later artifacts with the same path replace earlier ones (newest version wins).
        final Map<String, CodeArtifacts.Artifact> byPath = new LinkedHashMap<>();
        for (CodeArtifacts.Artifact a : files) {
            if (a == null || a.fileName == null) continue;
            String p = FileTreeModel.normalize(a.fileName);
            if (p == null) continue;
            byPath.remove(p);
            byPath.put(p, a);
        }
        if (byPath.isEmpty()) return null;
        final List<String> paths = new ArrayList<>(byPath.keySet());
        final Map<String, String> meta = new LinkedHashMap<>();
        for (Map.Entry<String, CodeArtifacts.Artifact> e : byPath.entrySet()) {
            meta.put(e.getKey(), e.getValue().lines + " L");
        }

        final boolean light = BuddyTheme.isLight(act);
        final int accent = BuddyTheme.accent(act);
        final int text = BuddyTheme.text(act);
        final int dim = BuddyTheme.textDim(act);

        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.setPadding(dp(act, 14), dp(act, 10), dp(act, 14), dp(act, 14));
        root.setBackground(ThemeWrapper.panelPx(act, dp(act, 26), true));

        View handle = new View(act);
        handle.setBackground(BuddyTheme.round(light ? 0x33000000 : 0x55FFFFFF, 0, dp(act, 8), 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(act, 40), dp(act, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(act, 10);
        root.addView(handle, hlp);

        LinearLayout head = new LinearLayout(act);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(act);
        title.setText(AppLocale.t(act, "📁 Project explorer", "📁 مستكشف ملفات المشروع"));
        title.setTextColor(text);
        title.setTextSize(16f);
        title.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = new TextView(act);
        count.setText(paths.size() + AppLocale.t(act, " files", " ملف"));
        count.setTextColor(accent);
        count.setTextSize(11f);
        count.setPadding(dp(act, 10), dp(act, 4), dp(act, 10), dp(act, 4));
        count.setBackground(Glass.chip(act, dp(act, 99), true));
        head.addView(count);
        TextView close = new TextView(act);
        close.setText("✕");
        close.setTextColor(dim);
        close.setTextSize(15f);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close");
        BuddyTheme.attachInteractive(close, 0.88f);
        close.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(dp(act, 38), dp(act, 34));
        xlp.setMarginStart(dp(act, 6));
        head.addView(close, xlp);
        root.addView(head);

        final FileTreeView tree = new FileTreeView(act);
        tree.setActiveGlyph("●");
        ScrollView treeScroll = new ScrollView(act);
        treeScroll.setVerticalScrollBarEnabled(true);
        treeScroll.setBackground(Glass.chip(act, dp(act, 14), false));
        treeScroll.setPadding(dp(act, 4), dp(act, 4), dp(act, 4), dp(act, 4));
        treeScroll.addView(tree, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        tlp.topMargin = dp(act, 10);
        root.addView(treeScroll, tlp);

        final TextView fileLabel = new TextView(act);
        fileLabel.setTextColor(accent);
        fileLabel.setTextSize(11.5f);
        fileLabel.setSingleLine(true);
        fileLabel.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        fileLabel.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        LinearLayout.LayoutParams fllp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fllp.topMargin = dp(act, 10);
        fllp.bottomMargin = dp(act, 4);
        root.addView(fileLabel, fllp);

        final TextView code = new TextView(act);
        code.setTypeface(BuddyTheme.mono(act));
        code.setTextSize(11f);
        code.setTextColor(light ? 0xFF1F2430 : 0xFFE6E1DA);
        code.setTextIsSelectable(false);
        code.setPadding(dp(act, 10), dp(act, 8), dp(act, 10), dp(act, 8));
        HorizontalScrollView hsv = new HorizontalScrollView(act);
        hsv.addView(code, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        final ScrollView codeScroll = new ScrollView(act);
        codeScroll.setBackground(BuddyTheme.round(light ? 0xE6F7F3ED : 0xCC0B0B11,
                BuddyTheme.withAlpha(accent, 0x44), dp(act, 12), dp(act, 1)));
        codeScroll.addView(hsv, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(codeScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.15f));

        LinearLayout actions = new LinearLayout(act);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(act, 10);
        root.addView(actions, alp);

        final String[] selected = {null};
        final Set<String> collapsed = new HashSet<>();

        final Runnable refresh = () -> {
            tree.bind("explorer", paths, selected[0], meta, collapsed);
            CodeArtifacts.Artifact a = selected[0] == null ? null : byPath.get(selected[0]);
            if (a == null) return;
            fileLabel.setText("📄 " + selected[0] + "  ·  " + a.lines + " L  ·  " + a.sizeLabel());
            code.setText(head(a.content, PREVIEW_LINES, act));
            codeScroll.scrollTo(0, 0);
            code.setAlpha(0f);
            code.animate().alpha(1f).setDuration(BuddyTheme.animMs(act, 160L)).start();
        };

        tree.setListener(path -> {
            if (path.equals(selected[0])) return;
            selected[0] = path;
            refresh.run();
        });

        actions.addView(actionBtn(act, AppLocale.t(act, "📜 Open", "📜 فتح"), false, v -> {
            CodeArtifacts.Artifact a = byPath.get(selected[0]);
            if (a == null) return;
            dialog.dismiss();
            if (cb != null) cb.onOpen(a);
        }), weightLp(act, 0));
        actions.addView(actionBtn(act, AppLocale.t(act, "📋 Copy", "📋 نسخ"), false, v -> {
            CodeArtifacts.Artifact a = byPath.get(selected[0]);
            if (a == null) return;
            ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(a.fileName, a.content == null ? "" : a.content));
            Toast.makeText(act, AppLocale.t(act, "Copied", "تم النسخ"), Toast.LENGTH_SHORT).show();
        }), weightLp(act, 6));
        actions.addView(actionBtn(act, AppLocale.t(act, "✏ Edit", "✏ تعديل"), false, v -> {
            CodeArtifacts.Artifact a = byPath.get(selected[0]);
            if (a == null) return;
            dialog.dismiss();
            if (cb != null) cb.onEdit(a);
        }), weightLp(act, 6));
        actions.addView(actionBtn(act, AppLocale.t(act, "▶ Run", "▶ تشغيل"), true, v -> {
            CodeArtifacts.Artifact a = byPath.get(selected[0]);
            if (a == null) return;
            dialog.dismiss();
            if (cb != null) cb.onRun(a);
        }), weightLp(act, 6));

        String focus = FileTreeModel.normalize(focusPath);
        selected[0] = focus != null && byPath.containsKey(focus) ? focus : paths.get(paths.size() - 1);
        refresh.run();

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, act, 0.5f, 28);
            int h = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.82f);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, h);
            w.setGravity(Gravity.BOTTOM);
        }
        dialog.show();
        root.setAlpha(0f);
        root.setTranslationY(dp(act, 28));
        root.animate().alpha(1f).translationY(0f)
                .setDuration(BuddyTheme.animMs(act, 240L))
                .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f))
                .start();
        return dialog;
    }

    private static LinearLayout.LayoutParams weightLp(Activity a, int startMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(a, 42), 1f);
        lp.setMarginStart(dp(a, startMarginDp));
        return lp;
    }

    private static TextView actionBtn(Activity a, String label, boolean primary, View.OnClickListener l) {
        TextView b = new TextView(a);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setTextSize(12.5f);
        b.setTypeface(BuddyTheme.sansBold(a), Typeface.BOLD);
        if (primary) {
            b.setTextColor(Color.WHITE);
            b.setBackground(BuddyTheme.gradientRound(BuddyTheme.accent(a), BuddyTheme.accent2(a),
                    0, dp(a, 14), 0));
        } else {
            b.setTextColor(BuddyTheme.text(a));
            b.setBackground(Glass.chip(a, dp(a, 14), false));
        }
        b.setContentDescription(label);
        BuddyTheme.attachInteractive(b, 0.95f);
        b.setOnClickListener(l);
        return b;
    }

    /** First lines of a file for the read-only preview (the full file opens via "Open"). */
    private static String head(String content, int maxLines, Activity a) {
        if (content == null || content.isEmpty()) return "";
        int lines = 0;
        int i = 0;
        int n = content.length();
        while (i < n && lines < maxLines) {
            int nl = content.indexOf('\n', i);
            if (nl < 0) {
                i = n;
                break;
            }
            i = nl + 1;
            lines++;
        }
        if (i >= n) return content;
        int rest = CodeArtifacts.countLines(content) - maxLines;
        return content.substring(0, i) + "…  (+" + rest
                + AppLocale.t(a, " more lines — tap Open)", " سطر إضافي — اضغط فتح)");
    }

    private static int dp(Activity a, float v) {
        return BuddyTheme.dp(a, v);
    }
}
