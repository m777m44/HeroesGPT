package com.heroes.gpt;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * VS Code style file explorer for generated projects: 📁 / 📂 folders that expand and
 * collapse, 📄 files, and a highlighted row for the file being written right now.
 *
 * The view is rebuilt only when what it shows actually changes (see
 * {@link FileTreeModel#signature}), so it can be re-bound on every streaming tick for free.
 */
public class FileTreeView extends LinearLayout {

    public interface Listener {
        void onFileClick(String path);
    }

    private Listener listener;
    private List<String> paths = new ArrayList<>();
    private Map<String, String> meta;
    private String activePath;
    private Set<String> collapsed = new HashSet<>();
    private String shownSignature = "";
    private Set<String> shownPaths = new HashSet<>();
    private String boundKey;
    private ValueAnimator heightAnim;
    private String activeGlyph = "✍";

    public FileTreeView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        setClipChildren(true);
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    /** Marker shown on the highlighted row: "✍" while writing, e.g. "●" for a selection. */
    public void setActiveGlyph(String glyph) {
        String g = glyph == null ? "" : glyph;
        if (!g.equals(activeGlyph)) {
            activeGlyph = g;
            shownSignature = "";
        }
    }

    /**
     * @param key           identity of the project this tree shows (rows animate in only for
     *                      files that appear while the same project is displayed)
     * @param filePaths     every generated file path
     * @param active        path being written now, or null
     * @param metaByPath    optional small right-hand label per file (e.g. "42 L")
     * @param collapsedDirs mutable set owned by the host; survives row recycling
     */
    public void bind(String key, List<String> filePaths, String active, Map<String, String> metaByPath,
                     Set<String> collapsedDirs) {
        boolean sameProject = key != null && key.equals(boundKey);
        boundKey = key;
        paths = filePaths == null ? new ArrayList<String>() : filePaths;
        meta = metaByPath;
        String newActive = FileTreeModel.normalize(active);
        collapsed = collapsedDirs == null ? new HashSet<String>() : collapsedDirs;
        if (newActive != null && !newActive.equals(activePath)) {
            // Follow the writer: make sure the file being generated is visible.
            FileTreeModel.reveal(collapsed, newActive);
        }
        activePath = newActive;
        rebuild(sameProject, false);
    }

    private void rebuild(boolean animateNewRows, boolean animateHeight) {
        List<FileTreeModel.Row> rows = FileTreeModel.flatten(FileTreeModel.build(paths), collapsed, activePath);
        String sig = FileTreeModel.signature(rows) + metaSignature(rows);
        if (sig.equals(shownSignature) && getChildCount() == rows.size()) return;

        int oldHeight = getHeight();
        if (heightAnim != null) {
            heightAnim.cancel();
            heightAnim = null;
        }
        Set<String> previous = shownPaths;
        Set<String> now = new HashSet<>();
        removeAllViews();
        int fresh = 0;
        for (FileTreeModel.Row r : rows) {
            View row = makeRow(r);
            addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)));
            String id = (r.dir ? "d:" : "f:") + r.path;
            now.add(id);
            if ((animateNewRows || animateHeight) && !previous.contains(id) && fresh < 14) {
                row.setAlpha(0f);
                row.setTranslationX(-dp(10));
                row.animate().alpha(1f).translationX(0f)
                        .setStartDelay(BuddyTheme.animMs(getContext(), 18L * fresh))
                        .setDuration(BuddyTheme.animMs(getContext(), 190L))
                        .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f))
                        .start();
                fresh++;
            }
        }
        shownPaths = now;
        shownSignature = sig;

        if (animateHeight && oldHeight > 0 && getWidth() > 0) {
            int newHeight = rows.size() * dp(30) + getPaddingTop() + getPaddingBottom();
            if (newHeight != oldHeight) animateHeight(oldHeight, newHeight);
        }
    }

    private String metaSignature(List<FileTreeModel.Row> rows) {
        if (meta == null || meta.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (FileTreeModel.Row r : rows) {
            if (r.dir) continue;
            String m = meta.get(r.path);
            if (m != null) sb.append(m);
            sb.append('|');
        }
        return sb.toString();
    }

    /** Smoothly grows / shrinks the tree when a folder is toggled. */
    private void animateHeight(final int from, final int to) {
        final ViewGroup.LayoutParams lp = getLayoutParams();
        if (lp == null) return;
        ValueAnimator va = ValueAnimator.ofInt(from, to);
        va.setDuration(BuddyTheme.animMs(getContext(), 220L));
        va.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        va.addUpdateListener(a -> {
            lp.height = (int) a.getAnimatedValue();
            requestLayout();
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                requestLayout();
                if (heightAnim == animation) heightAnim = null;
            }
        });
        heightAnim = va;
        va.start();
    }

    private View makeRow(final FileTreeModel.Row r) {
        Context c = getContext();
        boolean light = BuddyTheme.isLight(c);
        int accent = BuddyTheme.accent(c);
        int text = BuddyTheme.text(c);
        int dim = BuddyTheme.textDim(c);
        int faint = BuddyTheme.textFaint(c);

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6) + r.depth * dp(14), 0, dp(8), 0);
        row.setClickable(true);
        row.setFocusable(true);
        boolean activeFile = r.active && !r.dir;
        if (activeFile) {
            row.setBackground(Glass.chip(c, dp(8), true));
        } else {
            row.setBackground(BuddyTheme.round(0x00000000, 0, dp(8), 0));
        }

        TextView chevron = new TextView(c);
        chevron.setText(r.dir ? (r.expanded ? "▾" : "▸") : "");
        chevron.setTextSize(11f);
        chevron.setTextColor(r.active ? accent : faint);
        chevron.setGravity(Gravity.CENTER);
        row.addView(chevron, new LayoutParams(dp(14), ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView icon = new TextView(c);
        icon.setText(FileTreeModel.icon(r));
        icon.setTextSize(13f);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon, new LayoutParams(dp(22), ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView name = new TextView(c);
        name.setText(r.name);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        name.setTextSize(12.5f);
        name.setTypeface(BuddyTheme.mono(c), activeFile || r.dir ? Typeface.BOLD : Typeface.NORMAL);
        name.setTextColor(activeFile ? (light ? BuddyTheme.blend(accent, 0xFF000000, 0.25f) : accent)
                : (r.dir ? (r.active ? BuddyTheme.blend(text, accent, 0.5f) : text) : dim));
        LayoutParams nlp = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nlp.setMarginStart(dp(3));
        row.addView(name, nlp);

        TextView tail = new TextView(c);
        tail.setSingleLine(true);
        tail.setTextSize(10f);
        tail.setTextColor(activeFile ? accent : faint);
        if (r.dir) {
            tail.setText(String.valueOf(r.fileCount));
        } else if (activeFile) {
            String m = meta == null ? null : meta.get(r.path);
            tail.setText(m == null ? activeGlyph : (activeGlyph + " " + m).trim());
        } else {
            String m = meta == null ? null : meta.get(r.path);
            tail.setText(m == null ? "" : m);
        }
        row.addView(tail, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        row.setContentDescription((r.dir ? "Folder " : "File ") + r.path);
        BuddyTheme.attachInteractive(row, 0.975f);
        row.setOnClickListener(v -> {
            if (r.dir) {
                if (collapsed.contains(r.path)) collapsed.remove(r.path);
                else collapsed.add(r.path);
                rebuild(false, true);
            } else if (listener != null) {
                listener.onFileClick(r.path);
            }
        });
        return row;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (heightAnim != null) {
            heightAnim.cancel();
            heightAnim = null;
        }
        super.onDetachedFromWindow();
    }

    private int dp(int v) {
        return BuddyTheme.dp(getContext(), v);
    }
}
