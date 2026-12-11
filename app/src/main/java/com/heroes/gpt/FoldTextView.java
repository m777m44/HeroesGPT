package com.heroes.gpt;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.text.Layout;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

import java.util.Set;

/**
 * TextView that folds long content: collapsed it shows the first
 * {@link FoldPolicy#COLLAPSED_LINES} lines with a soft fade at the bottom, and a small
 * toggle expands or collapses it with a height animation driven by the display's vsync.
 *
 * The text is always laid out in full; only the reported height changes, so toggling
 * never re-wraps the paragraph and stays cheap inside a ListView row.
 */
public class FoldTextView extends TextView {

    private boolean foldingEnabled = true;
    private boolean expanded;
    private boolean foldable;
    private int hiddenLines;
    private int fullHeight;
    private int collapsedHeight;

    private ValueAnimator animator;
    private int animHeight = -1;
    /** Height to start a collapse animation from once the collapsed size is known. */
    private int pendingCollapseFrom = -1;

    private TextView toggle;
    private String foldKey;
    private Set<String> expandedKeys;

    private final Paint fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int fadeShaderHeight = -1;
    private final int fadePx;

    public FoldTextView(Context context) {
        this(context, null);
    }

    public FoldTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
        fadePx = Math.round(46f * getResources().getDisplayMetrics().density);
        fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }

    public FoldTextView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        fadePx = Math.round(46f * getResources().getDisplayMetrics().density);
        fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }

    /**
     * Binds this view to its toggle control and to the set that remembers which
     * messages the user expanded, so the state survives row recycling while scrolling.
     *
     * @param enabled false while the text is still streaming (never fold a live answer)
     */
    public void bindFold(TextView toggleView, String key, Set<String> expandedSet, boolean enabled) {
        boolean sameKey = key != null && key.equals(foldKey);
        boolean wasEnabled = foldingEnabled;
        this.toggle = toggleView;
        this.foldKey = key;
        this.expandedKeys = expandedSet;
        boolean wantExpanded = expandedSet != null && key != null && expandedSet.contains(key);

        if (!sameKey) {
            cancelAnimation();
            pendingCollapseFrom = -1;
        }
        // A streamed answer has just finished: glide down to the folded size instead of jumping.
        if (sameKey && !wasEnabled && enabled && !wantExpanded && getHeight() > 0 && isLaidOut()) {
            pendingCollapseFrom = getHeight();
        }
        if (foldingEnabled != enabled || expanded != wantExpanded || !sameKey) {
            foldingEnabled = enabled;
            expanded = wantExpanded;
            if (animator == null) requestLayout();
        }
        if (toggle != null) {
            toggle.setOnClickListener(v -> toggleFold());
            syncToggle();
        }
    }

    public boolean isFoldable() {
        return foldable;
    }

    public boolean isExpanded() {
        return expanded;
    }

    public int getHiddenLines() {
        return hiddenLines;
    }

    /** Expands or collapses with animation and records the choice. */
    public void toggleFold() {
        if (!foldable) return;
        int from = getHeight();
        expanded = !expanded;
        if (expandedKeys != null && foldKey != null) {
            if (expanded) expandedKeys.add(foldKey);
            else expandedKeys.remove(foldKey);
        }
        syncToggle();
        animateHeight(from, expanded ? fullHeight : collapsedHeight);
    }

    private void animateHeight(final int from, final int to) {
        cancelAnimation();
        if (from == to || from <= 0) {
            requestLayout();
            return;
        }
        animHeight = from;
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        // Scale the duration gently with distance so short and long texts both feel natural.
        float dp = Math.abs(to - from) / getResources().getDisplayMetrics().density;
        va.setDuration(BuddyTheme.animMs(getContext(), Math.round(Math.min(420f, 200f + dp * 0.18f))));
        va.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        va.addUpdateListener(a -> {
            animHeight = FoldPolicy.animatedHeight(from, to, (float) a.getAnimatedValue());
            requestLayout();
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (animator == animation) {
                    animator = null;
                    animHeight = -1;
                    requestLayout();
                }
            }
        });
        animator = va;
        va.start();
    }

    private void cancelAnimation() {
        ValueAnimator a = animator;
        animator = null;
        animHeight = -1;
        if (a != null) a.cancel();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        Layout layout = getLayout();
        int lines = layout == null ? 0 : layout.getLineCount();
        boolean nowFoldable = foldingEnabled && FoldPolicy.shouldFold(lines);
        int nowHidden = nowFoldable ? FoldPolicy.hiddenLines(lines) : 0;

        if (nowFoldable) {
            fullHeight = getMeasuredHeight();
            collapsedHeight = Math.min(fullHeight, layout.getLineTop(FoldPolicy.COLLAPSED_LINES)
                    + getCompoundPaddingTop() + getCompoundPaddingBottom());
            int target = expanded ? fullHeight : collapsedHeight;
            if (pendingCollapseFrom > 0 && animator == null) {
                final int from = Math.min(pendingCollapseFrom, fullHeight);
                pendingCollapseFrom = -1;
                if (!expanded && from > collapsedHeight) {
                    animHeight = from;
                    post(() -> {
                        if (foldable && !expanded && animator == null) animateHeight(from, collapsedHeight);
                    });
                }
            }
            int h = animHeight > 0 ? Math.min(animHeight, fullHeight) : target;
            setMeasuredDimension(getMeasuredWidth(), h);
        } else {
            pendingCollapseFrom = -1;
            if (animator != null) {
                // Content shrank below the threshold mid-animation: drop the animation.
                post(this::cancelAnimation);
            }
        }

        if (nowFoldable != foldable || nowHidden != hiddenLines) {
            foldable = nowFoldable;
            hiddenLines = nowHidden;
            post(this::syncToggle);
        }
    }

    private void syncToggle() {
        final TextView t = toggle;
        if (t == null) return;
        if (!foldable) {
            if (t.getVisibility() != View.GONE) t.setVisibility(View.GONE);
            return;
        }
        String label = FoldPolicy.label(expanded, hiddenLines, AppLocale.isArabic(getContext()));
        if (!label.contentEquals(t.getText())) t.setText(label);
        if (t.getVisibility() != View.VISIBLE) t.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float strength = foldable ? FoldPolicy.fadeStrength(getHeight(), fullHeight, fadePx) : 0f;
        if (strength <= 0.01f) {
            super.onDraw(canvas);
            return;
        }
        int w = getWidth();
        int h = getHeight();
        int sx = getScrollX();
        int sy = getScrollY();
        int save = canvas.saveLayer(sx, sy, sx + w, sy + h, null);
        super.onDraw(canvas);
        int fade = Math.min(fadePx, h);
        if (fadeShaderHeight != fade) {
            fadeShaderHeight = fade;
            fadePaint.setShader(new LinearGradient(0, 0, 0, fade,
                    0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
        }
        fadePaint.setAlpha(Math.round(255 * strength));
        canvas.translate(sx, sy + h - fade);
        canvas.drawRect(0, 0, w, fade, fadePaint);
        canvas.restoreToCount(save);
    }

    /** The text is never scrolled inside its own box: the folded part is revealed by the toggle. */
    @Override
    public void scrollTo(int x, int y) {
        super.scrollTo(0, 0);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnimation();
        super.onDetachedFromWindow();
    }
}
