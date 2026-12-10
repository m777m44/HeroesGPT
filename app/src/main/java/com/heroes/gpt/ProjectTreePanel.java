package com.heroes.gpt;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * HEROES AGENTS project card shown inside an assistant message: a header, the file tree
 * and — while a file is being generated — a live view of its text as it is written.
 */
public class ProjectTreePanel extends LinearLayout {

    public interface Callbacks {
        void onFileClick(String path);

        void onOpenExplorer();

        void onPanelCollapsed(boolean collapsed);
    }

    private final TextView title;
    private final TextView status;
    private final TextView explorerBtn;
    private final TextView chevron;
    private final FileTreeView tree;
    private final LinearLayout liveBox;
    private final TextView liveLabel;
    private final LiveCodeView liveCode;
    private Callbacks callbacks;
    private boolean collapsed;

    public ProjectTreePanel(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        setPadding(dp(8), dp(6), dp(8), dp(8));

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(2), 0, 0, dp(2));

        chevron = new TextView(c);
        chevron.setTextSize(12f);
        chevron.setGravity(Gravity.CENTER);
        head.addView(chevron, new LayoutParams(dp(20), dp(30)));

        title = new TextView(c);
        title.setTextSize(12.5f);
        title.setSingleLine(true);
        title.setTypeface(BuddyTheme.sansBold(c), Typeface.BOLD);
        head.addView(title, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        status = new TextView(c);
        status.setTextSize(10.5f);
        status.setSingleLine(true);
        status.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LayoutParams slp = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.setMarginStart(dp(8));
        head.addView(status, slp);

        explorerBtn = new TextView(c);
        explorerBtn.setText("⤢");
        explorerBtn.setTextSize(14f);
        explorerBtn.setGravity(Gravity.CENTER);
        explorerBtn.setContentDescription("Open file explorer");
        head.addView(explorerBtn, new LayoutParams(dp(34), dp(30)));
        addView(head, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        liveBox = new LinearLayout(c);
        liveBox.setOrientation(VERTICAL);
        liveLabel = new TextView(c);
        liveLabel.setTextSize(10.5f);
        liveLabel.setSingleLine(true);
        liveLabel.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        liveLabel.setTypeface(BuddyTheme.mono(c), Typeface.BOLD);
        liveLabel.setPadding(dp(10), dp(6), dp(10), 0);
        liveBox.addView(liveLabel, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        liveCode = new LiveCodeView(c);
        liveBox.addView(liveCode, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                liveCode.heightForRows(9)));
        LayoutParams lblp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lblp.topMargin = dp(4);
        lblp.bottomMargin = dp(6);
        // The live pane sits above the tree so it stays on screen however many files exist.
        addView(liveBox, lblp);

        tree = new FileTreeView(c);
        addView(tree, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        BuddyTheme.attachInteractive(explorerBtn, 0.9f);
        explorerBtn.setOnClickListener(v -> {
            if (callbacks != null) callbacks.onOpenExplorer();
        });
        View.OnClickListener toggle = v -> {
            collapsed = !collapsed;
            applyCollapsed(true);
            if (callbacks != null) callbacks.onPanelCollapsed(collapsed);
        };
        chevron.setOnClickListener(toggle);
        title.setOnClickListener(toggle);
        tree.setListener(path -> {
            if (callbacks != null) callbacks.onFileClick(path);
        });
    }

    /**
     * @param key            identity of the message / project
     * @param paths          all files (finished ones and the one in progress)
     * @param meta           right-hand label per file path
     * @param activePath     file being written, or null when nothing is streaming
     * @param activeContent  text of that file so far
     * @param collapsedDirs  folder state owned by the host
     * @param panelCollapsed whether the whole card is folded to its header
     */
    public void bind(String key, List<String> paths, Map<String, String> meta, String activePath,
                     String activeContent, int activeLines, Set<String> collapsedDirs,
                     boolean panelCollapsed, Callbacks cb) {
        Context c = getContext();
        this.callbacks = cb;
        boolean light = BuddyTheme.isLight(c);
        int accent = BuddyTheme.accent(c);
        int text = BuddyTheme.text(c);
        int dim = BuddyTheme.textDim(c);
        boolean streaming = activePath != null;

        setBackground(BuddyTheme.cardGradient(
                light ? 0xF2FFFFFF : BuddyTheme.withAlpha(BuddyTheme.blend(Glass.BASE, accent, 0.05f), 0xD8),
                light ? 0xE6F4F0EA : BuddyTheme.withAlpha(Glass.BASE, 0xC8),
                BuddyTheme.withAlpha(streaming ? accent : BuddyTheme.border(c), streaming ? 0x8C : 0xFF),
                dp(14), dp(1)));

        int count = paths == null ? 0 : paths.size();
        title.setText(AppLocale.t(c, "📁 Project files · " + count, "📁 ملفات المشروع · " + count));
        title.setTextColor(text);
        chevron.setTextColor(dim);
        explorerBtn.setTextColor(accent);
        status.setTextColor(streaming ? accent : dim);
        status.setText(streaming
                ? AppLocale.t(c, "✍ writing ", "✍ جارٍ كتابة ") + CodeArtifacts.shortName(activePath)
                : "");

        tree.setActiveGlyph("✍");
        tree.bind(key, paths, activePath, meta, collapsedDirs);

        liveLabel.setTextColor(accent);
        liveBox.setBackground(BuddyTheme.round(light ? 0xFFF7F3ED : 0xFF0B0B11,
                BuddyTheme.withAlpha(accent, 0x55), dp(10), dp(1)));
        if (streaming) {
            liveLabel.setText("✍ " + activePath + "  ·  " + activeLines
                    + AppLocale.t(c, " lines", " سطر"));
            liveCode.setTarget(key + "|" + activePath, activeContent, true);
        }

        boolean keyChanged = key == null || !key.equals(getTag());
        setTag(key);
        if (keyChanged || collapsed != panelCollapsed) {
            collapsed = panelCollapsed;
            applyCollapsed(false);
        }
        liveBox.setVisibility(streaming && !collapsed ? VISIBLE : GONE);
    }

    private void applyCollapsed(boolean animate) {
        chevron.setText(collapsed ? "▸" : "▾");
        boolean streaming = status.getText() != null && status.getText().length() > 0;
        if (!animate) {
            tree.animate().cancel();
            tree.setAlpha(1f);
            tree.setVisibility(collapsed ? GONE : VISIBLE);
            liveBox.setVisibility(streaming && !collapsed ? VISIBLE : GONE);
            return;
        }
        if (collapsed) {
            tree.animate().alpha(0f).setDuration(BuddyTheme.animMs(getContext(), 120L))
                    .withEndAction(() -> {
                        tree.setVisibility(GONE);
                        tree.setAlpha(1f);
                    }).start();
            liveBox.setVisibility(GONE);
        } else {
            tree.setAlpha(0f);
            tree.setVisibility(VISIBLE);
            tree.animate().alpha(1f).setDuration(BuddyTheme.animMs(getContext(), 180L)).start();
            liveBox.setVisibility(streaming ? VISIBLE : GONE);
        }
    }

    private int dp(int v) {
        return BuddyTheme.dp(getContext(), v);
    }
}
