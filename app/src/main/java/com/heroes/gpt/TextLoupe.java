package com.heroes.gpt;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Layout;
import android.text.Selection;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;

/**
 * v53: character-level text selection with a magnifying loupe, per-character haptics and a
 * glassmorphic copy/share menu. Attach to any TextView (chat bubbles, code boxes, terminal
 * output). Long-press starts a drag selection that follows the finger with an enlarged live
 * preview (platform {@link android.widget.Magnifier} on API 28+, plain precise selection
 * below), double-tap selects a word, and a floating glass menu offers
 * نسخ / تحديد الكل / نسخ الكود / مشاركة.
 *
 * <p>Never throws: every platform call is guarded so a selection bug can never crash chat.
 * RTL and LTR both work because offsets come from {@link Layout}, not geometry assumptions.</p>
 */
public final class TextLoupe {

    /** Supplies the raw code/content behind the view, for the "نسخ الكود" action. */
    public interface CodeSource {
        String code();
    }

    private static final long LONG_PRESS_MS = 340L;
    private static final int MAG_MIN_API = 28;

    private final TextView tv;
    private final WeakReference<Activity> act;
    private CodeSource codeSource;
    private View.OnTouchListener linkFallback;
    private Runnable plainLongPress;
    private boolean dragged;

    private boolean selecting;
    private boolean longFired;
    private int selStart = -1;
    private int selEnd = -1;
    private int lastOffset = -1;
    private float downX, downY;
    private Object magnifier;
    private final Runnable longPress = this::beginSelection;
    private PopupWindow menu;

    private TextLoupe(TextView tv, Activity act) {
        this.tv = tv;
        this.act = new WeakReference<>(act);
    }

    /** Installs the loupe on a text view. Safe to call on any thread that owns the view. */
    public static TextLoupe attach(TextView tv, Activity act) {
        return attach(tv, act, null, null);
    }

    public static TextLoupe attach(TextView tv, Activity act, CodeSource code) {
        return attach(tv, act, code, null);
    }

    public static TextLoupe attach(TextView tv, Activity act, CodeSource code,
                                   View.OnTouchListener tapFallback) {
        return attach(tv, act, code, tapFallback, null);
    }

    public static TextLoupe attach(TextView tv, Activity act, CodeSource code,
                                   View.OnTouchListener tapFallback, Runnable plainLongPress) {
        if (tv == null || act == null) return null;
        TextLoupe loupe = new TextLoupe(tv, act);
        loupe.codeSource = code;
        loupe.linkFallback = tapFallback;
        loupe.plainLongPress = plainLongPress;
        try {
            tv.setTextIsSelectable(true);
            tv.setFocusable(true);
            tv.setFocusableInTouchMode(true);
            tv.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        } catch (Throwable ignored) { }
        tv.setOnTouchListener(loupe::onTouch);
        return loupe;
    }

    public boolean onTouch(View v, MotionEvent ev) {
        try {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    longFired = false;
                    hideMagnifier();
                    if (tv.getSelectionStart() >= 0 && tv.getSelectionStart() != tv.getSelectionEnd()) {
                        // v54.1: tapping outside an active selection clears it (loupe hides too).
                        clearSelection();
                    }
                    tv.removeCallbacks(longPress);
                    tv.postDelayed(longPress, LONG_PRESS_MS);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (selecting) {
                        if (moved(ev) > tv.getResources().getDisplayMetrics().density * 6) dragged = true;
                        track(ev);
                        return true;
                    }
                    if (!longFired && moved(ev) > tv.getResources().getDisplayMetrics().density * 12) {
                        tv.removeCallbacks(longPress);
                    }
                    return false;
                case MotionEvent.ACTION_UP:
                    tv.removeCallbacks(longPress);
                    if (selecting) {
                        selecting = false;
                        endSelection(ev);
                        return true;
                    }
                    if (!longFired && linkFallback != null) {
                        return linkFallback.onTouch(v, ev);
                    }
                    return false;
                case MotionEvent.ACTION_CANCEL:
                    tv.removeCallbacks(longPress);
                    if (selecting) selecting = false;
                    hideMagnifier();
                    return false;
                default:
                    return false;
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    private float moved(MotionEvent ev) {
        float dx = ev.getX() - downX;
        float dy = ev.getY() - downY;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private void beginSelection() {
        longFired = true;
        selecting = true;
        int off = offsetAt(downX, downY);
        if (off < 0) off = 0;
        CharSequence text = tv.getText();
        int len = text == null ? 0 : text.length();
        selStart = Math.min(off, len);
        selEnd = selStart;
        lastOffset = selStart;
        dragged = false;
        // v54.1: focus the word under the finger right away, then drag extends the selection.
        selectWord(selStart);
        selStart = Math.min(selStart, selEnd);
        lastOffset = selEnd;
        applySelection();
        haptic();
        showMagnifier(downX, downY - tv.getTotalPaddingTop() + tv.getScrollY());
    }

    private void track(MotionEvent ev) {
        int off = offsetAt(ev.getX(), ev.getY());
        if (off < 0) return;
        if (off != lastOffset) {
            lastOffset = off;
            selEnd = off;
            applySelection();
            haptic();
        }
        showMagnifier(ev.getX(), ev.getY() - tv.getTotalPaddingTop() + tv.getScrollY());
    }

    private void endSelection(MotionEvent ev) {
        hideMagnifier();
        if (!dragged && plainLongPress != null) {
            clearSelection();
            plainLongPress.run();
            return;
        }
        int a = Math.min(selStart, selEnd);
        int b = Math.max(selStart, selEnd);
        if (b - a <= 0) {
            // plain long-press without drag: treat as select-word
            int off = offsetAt(ev.getX(), ev.getY());
            selectWord(off);
        }
        showMenu();
    }

    private void clearSelection() {
        try {
            CharSequence text = tv.getText();
            if (text instanceof android.text.Spannable) Selection.removeSelection((android.text.Spannable) text);
        } catch (Throwable ignored) { }
        selStart = selEnd = -1;
        lastOffset = -1;
        hideMagnifier();
    }

    private void selectWord(int off) {
        try {
            CharSequence text = tv.getText();
            if (text == null || off < 0 || off >= text.length()) return;
            int s = off;
            int e = off;
            boolean word = Character.isLetterOrDigit(text.charAt(off));
            while (s > 0 && Character.isLetterOrDigit(text.charAt(s - 1)) == word && word) s--;
            while (e < text.length() - 1 && Character.isLetterOrDigit(text.charAt(e + 1)) && word) e++;
            if (!word) {
                // punctuation: expand to the surrounding non-space run
                while (s > 0 && !Character.isWhitespace(text.charAt(s - 1))) s--;
                while (e < text.length() - 1 && !Character.isWhitespace(text.charAt(e + 1))) e++;
            }
            selStart = s;
            selEnd = e + 1;
            applySelection();
        } catch (Throwable ignored) { }
    }

    private int offsetAt(float touchX, float touchY) {
        try {
            Layout layout = tv.getLayout();
            if (layout == null) return -1;
            int x = (int) touchX - tv.getTotalPaddingLeft() + tv.getScrollX();
            int y = (int) touchY - tv.getTotalPaddingTop() + tv.getScrollY();
            if (y < 0) y = 0;
            if (y > layout.getHeight()) y = layout.getHeight();
            int line = layout.getLineForVertical(y);
            x = Math.max((int) layout.getLineLeft(line) - 1, Math.min(x, (int) layout.getLineRight(line) + 1));
            return layout.getOffsetForHorizontal(line, x);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private void applySelection() {
        try {
            CharSequence text = tv.getText();
            if (!(text instanceof android.text.Spannable) || text == null) return;
            int len = text.length();
            int a = Math.max(0, Math.min(selStart, selEnd));
            int b = Math.max(0, Math.max(selStart, selEnd));
            if (b > len) b = len;
            if (a > b) a = b;
            Selection.setSelection((android.text.Spannable) text, a, b);
        } catch (Throwable ignored) { }
    }

    private void haptic() {
        try {
            tv.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        } catch (Throwable ignored) { }
    }

    // ------------------------------------------------------------------ magnifier

    private void showMagnifier(float viewX, float viewY) {
        if (Build.VERSION.SDK_INT < MAG_MIN_API) return;
        try {
            if (magnifier == null) {
                if (Build.VERSION.SDK_INT >= 29) {
                    magnifier = new android.widget.Magnifier.Builder(tv)
                            .setInitialZoom(1.8f)
                            .build();
                } else {
                    magnifier = new android.widget.Magnifier(tv);
                }
            }
            int[] loc = new int[2];
            tv.getLocationOnScreen(loc);
            android.util.DisplayMetrics dm = tv.getResources().getDisplayMetrics();
            float screenW = dm.widthPixels;
            float screenH = dm.heightPixels;
            float x = Math.max(0, Math.min(loc[0] + viewX, screenW));
            float y = Math.max(0, Math.min(loc[1] + viewY - dp(56), screenH));
            ((android.widget.Magnifier) magnifier).show(x, y);
        } catch (Throwable ignored) { }
    }

    private void hideMagnifier() {
        try {
            if (magnifier != null) {
                ((android.widget.Magnifier) magnifier).dismiss();
            }
        } catch (Throwable ignored) { }
        magnifier = null;
    }

    // ------------------------------------------------------------------ glass menu

    private void showMenu() {
        try {
            dismissMenu();
            Activity a = act.get();
            if (a == null || a.isFinishing()) return;
            CharSequence text = tv.getText();
            if (text == null) return;
            int a0 = Math.min(tv.getSelectionStart(), tv.getSelectionEnd());
            int b0 = Math.max(tv.getSelectionStart(), tv.getSelectionEnd());
            if (a0 < 0 || b0 <= a0) return;

            LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.HORIZONTAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(0xF2140E1E);
            bg.setStroke((int) dp(1), 0x669D4EDD);
            box.setBackground(bg);
            box.setPadding((int) dp(4), (int) dp(2), (int) dp(4), (int) dp(2));

            boolean arabic = AppLocale.isArabic(a);
            addMenuBtn(box, arabic ? "📋 نسخ" : "📋 Copy", () -> copySelected(false));
            addMenuBtn(box, arabic ? "🔠 تحديد الكل" : "🔠 Select all", this::selectAll);
            if (codeSource != null) addMenuBtn(box, arabic ? "🧬 نسخ الكود" : "🧬 Copy code", () -> copySelected(true));
            addMenuBtn(box, arabic ? "📤 مشاركة" : "📤 Share", this::shareSelected);

            PopupWindow pw = new PopupWindow(box, ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, true);
            pw.setBackgroundDrawable(null);
            pw.setElevation(dp(10));
            pw.setEnterTransition(makeFade(true));
            pw.setExitTransition(makeFade(false));
            menu = pw;

            int[] loc = new int[2];
            tv.getLocationOnScreen(loc);
            Layout layout = tv.getLayout();
            int anchorX = loc[0] + tv.getWidth() / 2;
            int anchorY = loc[1];
            try {
                if (layout != null) {
                    int line = layout.getLineForOffset(a0);
                    anchorY = loc[1] + tv.getTotalPaddingTop() + (int) layout.getLineTop(line) - (int) dp(44);
                    float lx = layout.getPrimaryHorizontal(a0);
                    anchorX = loc[0] + tv.getTotalPaddingLeft() + (int) lx;
                }
            } catch (Throwable ignored) { }
            int maxX = a.getResources().getDisplayMetrics().widthPixels - (int) dp(90);
            anchorX = Math.max((int) dp(90), Math.min(anchorX, maxX));
            anchorY = Math.max((int) dp(60), anchorY);
            pw.showAtLocation(tv, Gravity.TOP | Gravity.START,
                    anchorX - (int) dp(45), anchorY);
        } catch (Throwable ignored) { }
    }

    private android.transition.Transition makeFade(boolean in) {
        try {
            android.transition.Fade f = new android.transition.Fade(in ? android.transition.Fade.IN : android.transition.Fade.OUT);
            f.setDuration(140L);
            return f;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void addMenuBtn(LinearLayout box, String label, Runnable action) {
        TextView b = new TextView(tv.getContext());
        b.setText(label);
        b.setTextColor(0xFFF2F2F8);
        b.setTextSize(12.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding((int) dp(10), (int) dp(8), (int) dp(10), (int) dp(8));
        b.setOnClickListener(v -> {
            dismissMenu();
            action.run();
        });
        box.addView(b);
    }

    private void dismissMenu() {
        try {
            if (menu != null) menu.dismiss();
        } catch (Throwable ignored) { }
        menu = null;
    }

    private void selectAll() {
        try {
            CharSequence text = tv.getText();
            if (text == null) return;
            hideMagnifier();
            selStart = 0;
            selEnd = text.length();
            applySelection();
            toast(AppLocale.isArabic(tv.getContext()) ? "🔠 تم تحديد كل النص" : "🔠 Selected all");
        } catch (Throwable ignored) { }
    }

    private void copySelected(boolean code) {
        try {
            CharSequence text = code && codeSource != null ? codeSource.code() : tv.getText();
            if (text == null) return;
            String out;
            if (code) {
                out = text.toString();
            } else {
                int a = Math.min(tv.getSelectionStart(), tv.getSelectionEnd());
                int b = Math.max(tv.getSelectionStart(), tv.getSelectionEnd());
                if (a < 0 || b <= a) return;
                out = text.subSequence(a, b).toString();
            }
            if (out.isEmpty()) return;
            android.content.ClipData clip = android.content.ClipData.newPlainText("HEROES", out);
            android.content.Context ctx = tv.getContext();
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(clip);
            hideMagnifier();
            if (!code) clearSelection();
            boolean arabic = AppLocale.isArabic(ctx);
            toast(arabic ? "✅ تم النسخ (" + out.length() + " حرفًا)"
                    : "✅ Copied (" + out.length() + " chars)");
        } catch (Throwable ignored) { }
    }

    private void shareSelected() {
        try {
            CharSequence text = tv.getText();
            if (text == null) return;
            int a = Math.min(tv.getSelectionStart(), tv.getSelectionEnd());
            int b = Math.max(tv.getSelectionStart(), tv.getSelectionEnd());
            if (a < 0 || b <= a) return;
            String out = text.subSequence(a, b).toString();
            android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(android.content.Intent.EXTRA_TEXT, out);
            android.content.Context ctx = tv.getContext();
            ctx.startActivity(android.content.Intent.createChooser(send,
                    AppLocale.isArabic(ctx) ? "مشاركة النص" : "Share text"));
        } catch (Throwable ignored) { }
    }

    private void toast(String msg) {
        try {
            Activity a = act.get();
            Toast.makeText(a == null ? tv.getContext() : a, msg, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) { }
    }

    private float dp(float v) {
        return v * tv.getResources().getDisplayMetrics().density;
    }
}
