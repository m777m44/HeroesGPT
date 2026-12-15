package com.heroes.gpt;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Full Buddy-grade AccessibilityService for HEROESGPT v12 (Heroes All).
 * - Reads active app UI tree with numbered interactive elements ([1], [2], ...),
 *   strictly ignoring our own com.heroes.gpt overlay/approval windows.
 * - Wraps all screen text in BuddyUntrusted nonced fences to mitigate prompt injection.
 * - Enforces BuddyGuard hard limits BEFORE dispatching risky taps or submit typing.
 * - Strictly refuses typing into password, OTP, CVV, or payment card fields.
 * - Supports tap, long_press, type_text, scroll, swipe, press, open_app, list_apps,
 *   open_url, screenshot (API 30+), wait_for, point_out visual highlight, clipboard,
 *   device_status, alarm/timer, share, and save_to_downloads.
 */
public class BuddyAccessibilityService extends AccessibilityService {

    public static final class UiElement {
        public final int id;
        public final String pkg;
        public final String cls;
        public final String text;
        public final String desc;
        public final String hint;
        public final String viewId;
        public final Rect bounds;
        public final boolean clickable;
        public final boolean editable;
        public final boolean scrollable;
        public final boolean checkable;
        public final boolean checked;
        public final boolean password;

        UiElement(int id, String pkg, String cls, String text, String desc, String hint,
                  String viewId, Rect bounds, boolean clickable, boolean editable,
                  boolean scrollable, boolean checkable, boolean checked, boolean password) {
            this.id = id;
            this.pkg = pkg;
            this.cls = cls;
            this.text = text;
            this.desc = desc;
            this.hint = hint;
            this.viewId = viewId;
            this.bounds = bounds;
            this.clickable = clickable;
            this.editable = editable;
            this.scrollable = scrollable;
            this.checkable = checkable;
            this.checked = checked;
            this.password = password;
        }

        public String bestLabel() {
            if (text != null && !text.isEmpty()) return text;
            if (desc != null && !desc.isEmpty()) return desc;
            if (hint != null && !hint.isEmpty()) return hint;
            if (viewId != null && !viewId.isEmpty()) {
                int sl = viewId.indexOf('/');
                return sl >= 0 ? viewId.substring(sl + 1) : viewId;
            }
            return cls;
        }
    }

    public interface StatusListener {
        void onPhoneActionStatus(String text, boolean active);
    }

    private static volatile BuddyAccessibilityService instance;
    private static volatile String lastForegroundPackage = "";
    private static final Map<Integer, UiElement> lastElements = new ConcurrentHashMap<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean paused = new AtomicBoolean(false);
    private static volatile long cooldownUntilMs = 0L;
    private static volatile StatusListener statusListener;

    public static BuddyAccessibilityService get() {
        return instance;
    }

    public static boolean isConnected() {
        return instance != null;
    }

    public static boolean isEnabledInSettings(Context c) {
        if (c == null) return false;
        try {
            String enabled = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            return enabled.contains(c.getPackageName() + "/" + BuddyAccessibilityService.class.getName())
                    || enabled.contains(c.getPackageName() + "/.BuddyAccessibilityService");
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setStatusListener(StatusListener listener) {
        statusListener = listener;
    }

    private static void emitStatus(String msg, boolean active) {
        StatusListener l = statusListener;
        if (l != null) MAIN.post(() -> l.onPhoneActionStatus(msg, active));
    }

    public static boolean isPaused() {
        return paused.get() || System.currentTimeMillis() < cooldownUntilMs;
    }

    public static void setPaused(boolean p) {
        paused.set(p);
        if (p) {
            BuddyGuard.cancelPending("Paused by user");
            emitStatus("Paused", false);
        }
    }

    /** Instant emergency hand-back-control cooldown. */
    public static void takeBackControl() {
        paused.set(true);
        cooldownUntilMs = System.currentTimeMillis() + 6000L;
        BuddyGuard.cancelPending("User took back control");
        Api.CANCEL.set(true);
        emitStatus("You're in control", false);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg != null) {
            String p = pkg.toString();
            if (!p.equals(getPackageName()) && !p.equals("com.android.systemui")) {
                lastForegroundPackage = p;
            }
        }
    }

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    private String checkReady() {
        if (isPaused()) return "Error: Phone control is paused — you have control. Resume to allow actions.";
        return null;
    }

    /** Finds the root window belonging to the active external app (never our own overlay). */
    private AccessibilityNodeInfo findTargetRoot() {
        String myPkg = getPackageName();
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo win : windows) {
                    if (win == null || win.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                    AccessibilityNodeInfo root = win.getRoot();
                    if (root == null) continue;
                    CharSequence p = root.getPackageName();
                    if (p != null && !myPkg.equals(p.toString())) {
                        return root;
                    }
                    root.recycle();
                }
            }
        } catch (Throwable ignored) {}
        AccessibilityNodeInfo fallback = getRootInActiveWindow();
        if (fallback != null && myPkg.equals(String.valueOf(fallback.getPackageName()))) {
            fallback.recycle();
            return null;
        }
        return fallback;
    }

    /** Reads the active screen UI hierarchy and numbers every useful element. */
    public String readScreen() {
        emitStatus("Using your phone · Reading the screen…", true);
        try {
            AccessibilityNodeInfo root = findTargetRoot();
            if (root == null) {
                return "No external app window is currently focused (HeroesGPT is in foreground). Use open_app first or launch the floating bubble over another app.";
            }
            String pkg = root.getPackageName() != null ? root.getPackageName().toString() : lastForegroundPackage;
            String appLabel = resolveAppLabel(this, pkg);
            List<UiElement> list = new ArrayList<>();
            int[] counter = {0};
            walk(root, pkg, list, counter, 0);
            root.recycle();

            lastElements.clear();
            StringBuilder sb = new StringBuilder();
            sb.append("App: ").append(BuddyUntrusted.line(appLabel)).append(" (").append(pkg).append(")\n");
            DisplayMetrics dm = getResources().getDisplayMetrics();
            sb.append("Screen: ").append(dm.widthPixels).append("x").append(dm.heightPixels)
                    .append(" · Elements: ").append(list.size()).append("\n");
            if (BuddyGuard.isHardLimitPackage(pkg)) {
                sb.append("Guard: HARD_LIMIT app (destructive taps require explicit user approval)\n");
            }
            for (UiElement el : list) {
                lastElements.put(el.id, el);
                sb.append("[").append(el.id).append("] ").append(el.cls);
                if (el.clickable) sb.append(" click");
                if (el.editable) sb.append(" edit");
                if (el.scrollable) sb.append(" scroll");
                if (el.checkable) sb.append(el.checked ? " [checked]" : " [unchecked]");
                if (el.password) sb.append(" [PASSWORD-PROTECTED]");
                String lbl = el.password ? "••••" : BuddyUntrusted.line(el.text);
                String dsc = BuddyUntrusted.line(el.desc);
                String hnt = BuddyUntrusted.line(el.hint);
                if (!lbl.isEmpty()) sb.append(" \"").append(truncate(lbl, 110)).append("\"");
                if (!dsc.isEmpty() && !dsc.equals(lbl)) sb.append(" desc=\"").append(truncate(dsc, 80)).append("\"");
                if (!hnt.isEmpty() && !hnt.equals(lbl)) sb.append(" hint=\"").append(truncate(hnt, 60)).append("\"");
                if (el.viewId != null && !el.viewId.isEmpty()) {
                    int sl = el.viewId.indexOf('/');
                    sb.append(" id=").append(sl >= 0 ? el.viewId.substring(sl + 1) : el.viewId);
                }
                sb.append(" @(").append(el.bounds.centerX()).append(",").append(el.bounds.centerY()).append(")\n");
            }
            return BuddyUntrusted.fenced("SCREEN", sb.toString().trim());
        } catch (Throwable t) {
            return "Error reading screen: " + t.getMessage();
        } finally {
            emitStatus("Ready", false);
        }
    }

    private void walk(AccessibilityNodeInfo node, String pkg, List<UiElement> out, int[] counter, int depth) {
        if (node == null || depth > 28 || out.size() >= 180) return;
        if (!node.isVisibleToUser()) return;
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        if (r.width() <= 0 || r.height() <= 0) return;

        String rawCls = node.getClassName() != null ? node.getClassName().toString() : "View";
        String shortCls = rawCls.contains(".") ? rawCls.substring(rawCls.lastIndexOf('.') + 1) : rawCls;
        String text = node.getText() != null ? node.getText().toString().trim() : "";
        String desc = node.getContentDescription() != null ? node.getContentDescription().toString().trim() : "";
        String hint = (Build.VERSION.SDK_INT >= 26 && node.getHintText() != null)
                ? node.getHintText().toString().trim() : "";
        String vid = node.getViewIdResourceName() != null ? node.getViewIdResourceName() : "";
        boolean click = node.isClickable();
        boolean edit = node.isEditable();
        boolean scroll = node.isScrollable();
        boolean checkable = node.isCheckable();
        boolean checked = node.isChecked();
        boolean pass = node.isPassword();

        boolean meaningful = click || edit || scroll || checkable || !text.isEmpty() || !desc.isEmpty();
        if (meaningful) {
            counter[0]++;
            out.add(new UiElement(counter[0], pkg, shortCls, text, desc, hint, vid, r,
                    click, edit, scroll, checkable, checked, pass));
        }

        int n = node.getChildCount();
        for (int i = 0; i < n; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                walk(child, pkg, out, counter, depth + 1);
                child.recycle();
            }
        }
    }

    public String tapElement(int id) {
        String err = checkReady();
        if (err != null) return err;
        UiElement el = lastElements.get(id);
        if (el == null) return "Error: Element [" + id + "] not found. Call read_screen first.";
        if (getPackageName().equals(el.pkg)) return "Blocked: Agents cannot tap inside HeroesGPT's own UI.";

        String label = el.bestLabel();
        AppTrustPolicy.remember(this, el.pkg);
        String trustWhy = AppTrustPolicy.approvalReason(this, el.pkg, label);
        boolean risky = BuddyGuard.isRiskyTap(this, el.pkg, label, el.viewId);
        if (trustWhy != null && !risky) risky = true;
        if (risky) {
            emitStatus("Waiting for your approval…", true);
            BuddyGuard.Decision d = BuddyGuard.requestApproval(
                    "Tap \"" + truncate(label, 52) + "\"",
                    "In " + resolveAppLabel(this, el.pkg) + " · element [" + id + "] (" + el.cls + ")",
                    null,
                    "tap"
            );
            if (!d.isApproved()) {
                BuddyDb.get(this).logAction("tap", "Denied tap [" + id + "] " + label, false);
                emitStatus("Ready", false);
                return "Denied by user: " + d.note;
            }
        }
        emitStatus("Using your phone · Tapping element " + id + "…", true);
        boolean ok = dispatchTapGesture(el.bounds.centerX(), el.bounds.centerY(), 55);
        BuddyDb.get(this).logAction("tap", "[" + id + "] " + label + " in " + el.pkg, ok);
        emitStatus("Ready", false);
        return ok ? ("✓ Tapped element [" + id + "] \"" + label + "\" at (" + el.bounds.centerX() + "," + el.bounds.centerY() + ")")
                : "Error: Tap gesture was cancelled or rejected.";
    }

    public String tapXY(int x, int y) {
        String err = checkReady();
        if (err != null) return err;
        if (BuddyGuard.isGlobalStrict(this)) {
            BuddyGuard.Decision d = BuddyGuard.requestApproval(
                    "Tap coordinates (" + x + ", " + y + ")",
                    "Strict safety mode is enabled.",
                    null,
                    "tap"
            );
            if (!d.isApproved()) return "Denied by user: " + d.note;
        }
        emitStatus("Using your phone · Tapping (" + x + "," + y + ")…", true);
        boolean ok = dispatchTapGesture(x, y, 55);
        BuddyDb.get(this).logAction("tap_xy", "(" + x + "," + y + ")", ok);
        emitStatus("Ready", false);
        return ok ? ("✓ Tapped (" + x + ", " + y + ")") : "Error: Tap gesture failed.";
    }

    public String longPressElement(int id) {
        String err = checkReady();
        if (err != null) return err;
        UiElement el = lastElements.get(id);
        if (el == null) return "Error: Element [" + id + "] not found. Call read_screen first.";
        emitStatus("Using your phone · Long-pressing element " + id + "…", true);
        boolean ok = dispatchTapGesture(el.bounds.centerX(), el.bounds.centerY(), 680);
        BuddyDb.get(this).logAction("long_press", "[" + id + "] " + el.bestLabel(), ok);
        emitStatus("Ready", false);
        return ok ? ("✓ Long-pressed element [" + id + "] \"" + el.bestLabel() + "\"")
                : "Error: Long press gesture failed.";
    }

    public String typeText(int id, String text, boolean submit) {
        String err = checkReady();
        if (err != null) return err;
        UiElement el = lastElements.get(id);
        if (el == null) return "Error: Element [" + id + "] not found. Call read_screen first.";
        if (getPackageName().equals(el.pkg)) return "Blocked: Agents cannot type inside HeroesGPT's own UI.";

        if (AppTrustPolicy.approvalReason(this, el.pkg, text) != null) {
            emitStatus("Waiting for your approval…", true);
            BuddyGuard.Decision d = BuddyGuard.requestApproval(
                    "Type in \"" + resolveAppLabel(this, el.pkg) + "\"",
                    "Text: " + truncate(text, 80),
                    null,
                    "type"
            );
            if (!d.isApproved()) {
                BuddyDb.get(this).logAction("type", "Denied typing in " + el.pkg, false);
                emitStatus("Ready", false);
                return "Denied by user: " + d.note;
            }
        }

        // HARD SECURITY BLOCK: never enter passwords, OTPs, CVVs, or payment cards!
        if (BuddyGuard.isSensitiveInput(el.password, el.bestLabel(), el.hint, el.viewId)) {
            BuddyDb.get(this).logAction("type_text", "BLOCKED sensitive/password field [" + id + "]", false);
            return "BLOCKED FOR SAFETY: Element [" + id + "] is a password, verification code, or payment field. Ask the user to type it themselves.";
        }

        String valueToType = text == null ? "" : text;
        if (submit || BuddyGuard.isGlobalStrict(this) || BuddyGuard.MODE_ALWAYS.equals(BuddyGuard.getAppMode(this, el.pkg))) {
            emitStatus("Waiting for your approval…", true);
            BuddyGuard.Decision d = BuddyGuard.requestApproval(
                    (submit ? "Type & submit in " : "Type in ") + resolveAppLabel(this, el.pkg),
                    "Field [" + id + "] \"" + truncate(el.bestLabel(), 40) + "\"",
                    valueToType,
                    "type"
            );
            if (!d.isApproved()) {
                BuddyDb.get(this).logAction("type_text", "Denied typing in " + el.pkg, false);
                emitStatus("Ready", false);
                return "Denied by user: " + d.note;
            }
            if (d.kind == BuddyGuard.DecisionKind.CHANGE && d.editedValue != null) {
                valueToType = d.editedValue;
            }
        }

        emitStatus("Using your phone · Typing text…", true);
        // Tap to focus then set text via ACTION_SET_TEXT
        dispatchTapGesture(el.bounds.centerX(), el.bounds.centerY(), 45);
        try { Thread.sleep(180); } catch (InterruptedException ignored) {}

        boolean setOk = false;
        AccessibilityNodeInfo root = findTargetRoot();
        if (root != null) {
            AccessibilityNodeInfo target = findNodeNear(root, el.bounds);
            if (target != null) {
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, valueToType);
                setOk = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
                if (submit && setOk && Build.VERSION.SDK_INT >= 30) {
                    target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
                }
                target.recycle();
            }
            root.recycle();
        }
        BuddyDb.get(this).logAction("type_text", "Field [" + id + "] in " + el.pkg + " (" + valueToType.length() + " chars)", setOk);
        emitStatus("Ready", false);
        return setOk ? ("✓ Typed " + valueToType.length() + " chars into [" + id + "]" + (submit ? " and submitted" : ""))
                : "Could not set text directly on [" + id + "]; element was focused — try pasting via clipboard_write.";
    }

    private AccessibilityNodeInfo findNodeNear(AccessibilityNodeInfo node, Rect want) {
        if (node == null) return null;
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        if (node.isEditable() && Math.abs(r.centerX() - want.centerX()) <= 20 && Math.abs(r.centerY() - want.centerY()) <= 20) {
            return AccessibilityNodeInfo.obtain(node);
        }
        int n = node.getChildCount();
        for (int i = 0; i < n; i++) {
            AccessibilityNodeInfo ch = node.getChild(i);
            if (ch != null) {
                AccessibilityNodeInfo found = findNodeNear(ch, want);
                ch.recycle();
                if (found != null) return found;
            }
        }
        return null;
    }

    public String scroll(String direction) {
        String err = checkReady();
        if (err != null) return err;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = dm.widthPixels, h = dm.heightPixels;
        String d = direction == null ? "down" : direction.trim().toLowerCase(Locale.US);
        int x1 = w / 2, y1 = (int) (h * 0.72), x2 = w / 2, y2 = (int) (h * 0.28);
        switch (d) {
            case "up": y1 = (int) (h * 0.28); y2 = (int) (h * 0.72); break;
            case "left": x1 = (int) (w * 0.80); x2 = (int) (w * 0.20); y1 = h / 2; y2 = h / 2; break;
            case "right": x1 = (int) (w * 0.20); x2 = (int) (w * 0.80); y1 = h / 2; y2 = h / 2; break;
        }
        emitStatus("Using your phone · Scrolling " + d + "…", true);
        boolean ok = dispatchSwipeGesture(x1, y1, x2, y2, 320);
        emitStatus("Ready", false);
        return ok ? ("✓ Scrolled " + d) : "Error: Scroll gesture failed.";
    }

    public String swipe(int x1, int y1, int x2, int y2, int durationMs) {
        String err = checkReady();
        if (err != null) return err;
        emitStatus("Using your phone · Swiping…", true);
        boolean ok = dispatchSwipeGesture(x1, y1, x2, y2, Math.max(80, Math.min(durationMs, 2500)));
        emitStatus("Ready", false);
        return ok ? ("✓ Swiped (" + x1 + "," + y1 + ") -> (" + x2 + "," + y2 + ")") : "Error: Swipe failed.";
    }

    public String pressKey(String key) {
        String err = checkReady();
        if (err != null) return err;
        String k = key == null ? "back" : key.trim().toLowerCase(Locale.US);
        int action;
        switch (k) {
            case "home": action = GLOBAL_ACTION_HOME; break;
            case "recents": case "overview": action = GLOBAL_ACTION_RECENTS; break;
            case "notifications": action = GLOBAL_ACTION_NOTIFICATIONS; break;
            case "quick_settings": action = GLOBAL_ACTION_QUICK_SETTINGS; break;
            case "power": action = GLOBAL_ACTION_POWER_DIALOG; break;
            default: action = GLOBAL_ACTION_BACK; break;
        }
        boolean ok = performGlobalAction(action);
        BuddyDb.get(this).logAction("press", k, ok);
        return ok ? ("✓ Pressed " + k) : ("Error: Could not press " + k);
    }

    public String openApp(String nameOrPkg) {
        String err = checkReady();
        if (err != null) return err;
        if (nameOrPkg == null || nameOrPkg.trim().isEmpty()) return "Error: App name or package required.";
        String q = nameOrPkg.trim();
        PackageManager pm = getPackageManager();
        // Direct package match
        Intent launch = pm.getLaunchIntentForPackage(q);
        String resolvedName = q;
        if (launch == null) {
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
            String qLow = q.toLowerCase(Locale.US);
            ResolveInfo best = null;
            for (ResolveInfo ri : apps) {
                String lbl = ri.loadLabel(pm).toString();
                String pkg = ri.activityInfo.packageName;
                if (lbl.equalsIgnoreCase(q) || pkg.equalsIgnoreCase(q)) {
                    best = ri; break;
                }
                if (best == null && (lbl.toLowerCase(Locale.US).contains(qLow) || pkg.toLowerCase(Locale.US).contains(qLow))) {
                    best = ri;
                }
            }
            if (best != null) {
                resolvedName = best.loadLabel(pm).toString();
                launch = pm.getLaunchIntentForPackage(best.activityInfo.packageName);
            }
        }
        if (launch == null) return "Error: App \"" + q + "\" not found. Call list_apps to see installed apps.";
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        emitStatus("Using your phone · Opening " + resolvedName + "…", true);
        startActivity(launch);
        BuddyDb.get(this).logAction("open_app", resolvedName, true);
        emitStatus("Ready", false);
        return "✓ Opened " + resolvedName;
    }

    public String listApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        List<String> lines = new ArrayList<>();
        for (ResolveInfo ri : apps) {
            String lbl = BuddyUntrusted.line(ri.loadLabel(pm).toString());
            String pkg = ri.activityInfo.packageName;
            lines.add(lbl + " (" + pkg + ")");
        }
        Collections.sort(lines, String.CASE_INSENSITIVE_ORDER);
        StringBuilder sb = new StringBuilder();
        sb.append("Installed launchable apps (").append(lines.size()).append("):\n");
        for (String l : lines) sb.append("- ").append(l).append("\n");
        return sb.toString().trim();
    }

    public String openUrl(String url) {
        if (url == null || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            return "Error: Only http:// and https:// URLs are permitted.";
        }
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        return "✓ Opened URL: " + url;
    }

    /** Captures a screenshot on Android 11+ (API 30+) and saves to app cache. */
    public String captureScreenshot() {
        if (Build.VERSION.SDK_INT < 30) {
            return "Screenshot capture requires Android 11 (API 30) or higher. Use read_screen instead on Android " + Build.VERSION.RELEASE + ".";
        }
        emitStatus("Using your phone · Taking a screenshot…", true);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> out = new AtomicReference<>("Error: Screenshot timed out.");
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                @Override
                public void onSuccess(ScreenshotResult result) {
                    try {
                        Bitmap hw = Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(), result.getColorSpace());
                        if (hw != null) {
                            Bitmap sw = hw.copy(Bitmap.Config.ARGB_8888, false);
                            File dir = new File(getCacheDir(), "buddy_screens");
                            if (!dir.exists()) dir.mkdirs();
                            File f = new File(dir, "screen_" + System.currentTimeMillis() + ".jpg");
                            try (FileOutputStream fos = new FileOutputStream(f)) {
                                sw.compress(Bitmap.CompressFormat.JPEG, 78, fos);
                            }
                            sw.recycle();
                            hw.recycle();
                            out.set("✓ Screenshot saved: " + f.getAbsolutePath() + " (" + f.length() + " bytes)");
                        }
                        result.getHardwareBuffer().close();
                    } catch (Throwable t) {
                        out.set("Error saving screenshot: " + t.getMessage());
                    } finally {
                        latch.countDown();
                    }
                }

                @Override
                public void onFailure(int errorCode) {
                    out.set("Error: takeScreenshot failed (code " + errorCode + ").");
                    latch.countDown();
                }
            });
            latch.await(6, TimeUnit.SECONDS);
        } catch (Throwable t) {
            out.set("Error capturing screenshot: " + t.getMessage());
        } finally {
            emitStatus("Ready", false);
        }
        return out.get();
    }

    public String waitForText(String text, long timeoutMs) {
        if (text == null || text.trim().isEmpty()) return "Error: text required.";
        String needle = text.trim().toLowerCase(Locale.US);
        long end = System.currentTimeMillis() + Math.min(Math.max(timeoutMs, 500), 15000);
        while (System.currentTimeMillis() < end) {
            String dump = readScreen();
            if (dump.toLowerCase(Locale.US).contains(needle)) {
                return "✓ Found \"" + text + "\" on screen.\n" + dump;
            }
            try { Thread.sleep(500); } catch (InterruptedException e) { break; }
        }
        return "Timed out waiting for \"" + text + "\" on screen.";
    }

    /** "Shows you how" — draws a bright glowing rounded highlight ring around an element. */
    public String pointOut(int id, String note) {
        UiElement el = lastElements.get(id);
        if (el == null) return "Error: Element [" + id + "] not found. Call read_screen first.";
        MAIN.post(() -> {
            try {
                WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
                if (wm == null) return;
                View ring = new View(this);
                GradientDrawable gd = new GradientDrawable();
                gd.setColor(0x284F8BFF);
                gd.setStroke(BuddyTheme.dp(this, 3), BuddyTheme.approveBlue(this));
                gd.setCornerRadius(BuddyTheme.dp(this, 12));
                ring.setBackground(gd);
                int pad = BuddyTheme.dp(this, 6);
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                        Math.max(36, el.bounds.width() + pad * 2),
                        Math.max(36, el.bounds.height() + pad * 2),
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                );
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.x = Math.max(0, el.bounds.left - pad);
                lp.y = Math.max(0, el.bounds.top - pad);
                wm.addView(ring, lp);
                ring.animate().alpha(0.25f).setDuration(450).withEndAction(() ->
                        ring.animate().alpha(1f).setDuration(450).start()).start();
                MAIN.postDelayed(() -> {
                    try { wm.removeView(ring); } catch (Throwable ignored) {}
                }, 3200);
            } catch (Throwable ignored) {}
        });
        return "✓ Highlighted element [" + id + "] \"" + el.bestLabel() + "\"" + (note != null && !note.isEmpty() ? (": " + note) : "");
    }

    public static String clipboardRead(Context c) {
        AtomicReference<String> res = new AtomicReference<>("");
        CountDownLatch l = new CountDownLatch(1);
        MAIN.post(() -> {
            try {
                ClipboardManager cm = (ClipboardManager) c.getSystemService(CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(c);
                    res.set(cs != null ? cs.toString() : "");
                }
            } catch (Throwable ignored) {}
            l.countDown();
        });
        try { l.await(2, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        return BuddyUntrusted.fenced("CLIPBOARD", res.get());
    }

    public static String clipboardWrite(Context c, String text) {
        MAIN.post(() -> {
            try {
                ClipboardManager cm = (ClipboardManager) c.getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("HeroesGPT", text == null ? "" : text));
            } catch (Throwable ignored) {}
        });
        return "✓ Copied to clipboard (" + (text == null ? 0 : text.length()) + " chars).";
    }

    @SuppressWarnings("deprecation")
    public static String deviceStatus(Context c) {
        StringBuilder sb = new StringBuilder();
        try {
            Intent bat = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int lvl = bat != null ? bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) : -1;
            int scale = bat != null ? bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100) : 100;
            int pct = (lvl >= 0 && scale > 0) ? (lvl * 100 / scale) : -1;
            int status = bat != null ? bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1) : -1;
            boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
            sb.append("Battery: ").append(pct).append("%").append(charging ? " (charging)" : "").append("\n");
        } catch (Throwable ignored) {}
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm != null ? cm.getActiveNetworkInfo() : null;
            sb.append("Network: ").append(ni != null && ni.isConnected() ? ni.getTypeName() : "offline").append("\n");
        } catch (Throwable ignored) {}
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        sb.append("Accessibility: ").append(isConnected() ? "connected" : "off").append("\n");
        sb.append("Notifications: ").append(BuddyNotificationService.isConnected() ? "connected" : "off").append("\n");
        sb.append("MCP Server: ").append(BuddyMcpServer.isRunning() ? ("http://127.0.0.1:" + BuddyMcpServer.PORT + "/mcp") : "stopped").append("\n");
        sb.append("Last foreground app: ").append(lastForegroundPackage.isEmpty() ? "(none)" : lastForegroundPackage);
        return sb.toString();
    }

    public static String setAlarm(Context c, int hour, int minute, String message) {
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, Math.max(0, Math.min(23, hour)))
                .putExtra(AlarmClock.EXTRA_MINUTES, Math.max(0, Math.min(59, minute)))
                .putExtra(AlarmClock.EXTRA_MESSAGE, message == null ? "Heroes All" : message)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
        return String.format(Locale.US, "✓ Opened alarm for %02d:%02d", hour, minute);
    }

    public static String setTimer(Context c, int seconds, String message) {
        Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, Math.max(1, seconds))
                .putExtra(AlarmClock.EXTRA_MESSAGE, message == null ? "Heroes All" : message)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
        return "✓ Opened timer for " + seconds + "s";
    }

    public static String shareText(Context c, String text) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text == null ? "" : text);
        Intent chooser = Intent.createChooser(send, "Share from Heroes All");
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(chooser);
        return "✓ Opened Android share sheet.";
    }

    public static String saveToDownloads(Context c, String filename, String content) {
        String safe = (filename == null || filename.trim().isEmpty())
                ? ("heroes_" + System.currentTimeMillis() + ".txt")
                : filename.trim().replaceAll("[^A-Za-z0-9._-]", "_");
        byte[] bytes = (content == null ? "" : content).getBytes(StandardCharsets.UTF_8);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, safe);
                cv.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/HeroesGPT");
                Uri uri = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    try (OutputStream os = c.getContentResolver().openOutputStream(uri)) {
                        if (os != null) os.write(bytes);
                    }
                    return "✓ Saved to Downloads/HeroesGPT/" + safe + " (" + bytes.length + " bytes)";
                }
            }
            File dir = new File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "HeroesGPT");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, safe);
            try (FileOutputStream fos = new FileOutputStream(f)) { fos.write(bytes); }
            return "✓ Saved to " + f.getAbsolutePath() + " (" + bytes.length + " bytes)";
        } catch (Throwable t) {
            return "Error saving file: " + t.getMessage();
        }
    }

    private boolean dispatchTapGesture(float x, float y, long durationMs) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription gd = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, durationMs))
                .build();
        return dispatchSync(gd);
    }

    private boolean dispatchSwipeGesture(float x1, float y1, float x2, float y2, long durationMs) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        GestureDescription gd = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, durationMs))
                .build();
        return dispatchSync(gd);
    }

    private boolean dispatchSync(GestureDescription gd) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean ok = new AtomicBoolean(false);
        MAIN.post(() -> {
            try {
                boolean started = dispatchGesture(gd, new GestureResultCallback() {
                    @Override public void onCompleted(GestureDescription gestureDescription) {
                        ok.set(true);
                        latch.countDown();
                    }
                    @Override public void onCancelled(GestureDescription gestureDescription) {
                        ok.set(false);
                        latch.countDown();
                    }
                }, null);
                if (!started) latch.countDown();
            } catch (Throwable t) {
                latch.countDown();
            }
        });
        try { latch.await(4, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        return ok.get();
    }

    private static String resolveAppLabel(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            return l != null ? l.toString() : pkg;
        } catch (Throwable t) {
            return pkg == null ? "" : pkg;
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
