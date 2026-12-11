package com.heroes.gpt;

/**
 * Pure rules for long-text folding (no Android types, unit tested).
 *
 * A block is folded only when folding hides a meaningful amount: text of up to
 * {@link #THRESHOLD_LINES} laid-out lines is shown whole, anything longer is cut to
 * {@link #COLLAPSED_LINES} lines with a "show more" control.
 */
public final class FoldPolicy {

    /** Lines kept visible while collapsed. */
    public static final int COLLAPSED_LINES = 12;
    /** Longest text that is still shown without folding. */
    public static final int THRESHOLD_LINES = 15;

    private FoldPolicy() {}

    public static boolean shouldFold(int lineCount) {
        return lineCount > THRESHOLD_LINES;
    }

    /** Number of lines hidden while collapsed (0 when the text is not foldable). */
    public static int hiddenLines(int lineCount) {
        return shouldFold(lineCount) ? lineCount - COLLAPSED_LINES : 0;
    }

    /** Label of the toggle control. */
    public static String label(boolean expanded, int hiddenLines, boolean arabic) {
        if (expanded) return arabic ? "▲ عرض أقل" : "▲ Show less";
        if (arabic) {
            return "▼ عرض المزيد · +" + hiddenLines + (hiddenLines >= 3 && hiddenLines <= 10 ? " أسطر" : " سطرًا");
        }
        return "▼ Show more · +" + hiddenLines + (hiddenLines == 1 ? " line" : " lines");
    }

    /**
     * Height to report while an expand/collapse animation is running.
     *
     * @param from     height at animation start
     * @param to       height at animation end
     * @param fraction eased progress in [0, 1]
     */
    public static int animatedHeight(int from, int to, float fraction) {
        float f = fraction < 0f ? 0f : (fraction > 1f ? 1f : fraction);
        return Math.round(from + (to - from) * f);
    }

    /** Opacity of the bottom fade for the current height (1 = fully collapsed, 0 = fully open). */
    public static float fadeStrength(int currentHeight, int fullHeight, int fadeHeight) {
        if (fadeHeight <= 0 || currentHeight >= fullHeight) return 0f;
        float f = (fullHeight - currentHeight) / (float) fadeHeight;
        return f > 1f ? 1f : f;
    }
}
