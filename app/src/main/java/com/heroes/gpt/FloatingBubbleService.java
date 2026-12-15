package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Floating Buddy-style mascot bubble + expandable "Heroes All" dark overlay sheet.
 * Matches the 4 reference screenshots:
 * - Translucent draggable bubble with Buddy's smiling/thinking/paused vector face
 *   (`bubble_face*.xml`) + live status pill ("Using your phone · Reading the screen…").
 * - Expands directly over ANY active app into a sleek rounded dark sheet with:
 *   • Title bar + Stop button (red circle) + History / + New Chat / × Close pills
 *   • User & assistant chat bubbles + collapsible monospace step logs (`· Reading the screen`)
 *   • Smooth 60fps ThinkingView with sculpted "M" shatter/reassemble + color-cycling "Thinking"
 *   • Prominent "NEEDS YOUR OK" approval card with Deny, Change (editable!), and Approve buttons
 *   • Bottom input bar with quick Read Screen / Mic + bold circular up-arrow Send button
 *
 * Uses TYPE_APPLICATION_OVERLAY when Draw over other apps is granted, or gracefully falls
 * back to TYPE_ACCESSIBILITY_OVERLAY via BuddyAccessibilityService if active.
 */
public class FloatingBubbleService extends Service implements BuddyGuard.ApprovalUi {

    public static final String ACTION_START = "com.heroes.gpt.BUBBLE_START";
    public static final String ACTION_STOP = "com.heroes.gpt.BUBBLE_STOP";
    public static final String ACTION_EXPAND = "com.heroes.gpt.BUBBLE_EXPAND";
    private static final String CHANNEL_ID = "heroes_buddy_bubble";
    private static final int NOTIF_ID = 1201;

    private static volatile boolean running = false;
    private static volatile FloatingBubbleService instance;

    private WindowManager wm;
    private View bubbleRoot;
    private WindowManager.LayoutParams bubbleParams;
    private ImageView bubbleFace;
    private TextView bubbleStatusPill;

    private View sheetRoot;
    private WindowManager.LayoutParams sheetParams;
    private LinearLayout chatContainer;
    private ScrollView chatScroll;
    private ThinkingView sheetThinking;
    private LinearLayout approvalBox;
    private TextView approvalTitle;
    private TextView approvalDetail;
    private EditText approvalEdit;
    private TextView approvalDeny;
    private TextView approvalChange;
    private TextView approvalApprove;
    private EditText inputEdit;
    private View stopBtn;
    private TextView titleView;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<String> contextLog = new ArrayList<>();
    private boolean expanded = false;
    private boolean minimized = false;
    private float bubbleAlpha = 1f;
    private View dropZone;
    private ProgressRingView progressRing;
    private boolean usingAccessibilityOverlay = false;
    private String currentApprovalId = null;

    public static boolean isRunning() {
        return running;
    }

    public static boolean canShowOverlay(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return Settings.canDrawOverlays(c) || BuddyAccessibilityService.isConnected();
    }

    public static void start(Context c, boolean openExpanded) {
        Intent i = new Intent(c, FloatingBubbleService.class);
        i.setAction(openExpanded ? ACTION_EXPAND : ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) {
            c.startForegroundService(i);
        } else {
            c.startService(i);
        }
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, FloatingBubbleService.class));
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        running = true;
        ensureNotificationChannel();
        Notification notif = buildNotification("Heroes All bubble active · tap to open");
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notif);
        }
        BuddyMcpServer.ensureStarted(this);
        BuddyGuard.attachBubbleUi(this);
        BuddyAccessibilityService.setStatusListener((text, active) -> updatePill(text, active));
        attachBubbleView();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_EXPAND.equals(intent.getAction())) {
            main.post(this::expandSheet);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        instance = null;
        BuddyGuard.detachBubbleUi(this);
        BuddyAccessibilityService.setStatusListener(null);
        removeOverlays();
        executor.shutdownNow();
        super.onDestroy();
    }

    private int overlayWindowType() {
        if (Build.VERSION.SDK_INT >= 23 && Settings.canDrawOverlays(this)) {
            usingAccessibilityOverlay = false;
            return Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
        }
        if (BuddyAccessibilityService.isConnected()) {
            usingAccessibilityOverlay = true;
            return WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        }
        return Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private WindowManager resolveWindowManager() {
        if (usingAccessibilityOverlay && BuddyAccessibilityService.get() != null) {
            return (WindowManager) BuddyAccessibilityService.get().getSystemService(WINDOW_SERVICE);
        }
        return (WindowManager) getSystemService(WINDOW_SERVICE);
    }

    private void attachBubbleView() {
        try {
            int type = overlayWindowType();
            wm = resolveWindowManager();
            if (wm == null) return;

            int dp = BuddyTheme.dp(this, 1);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            // Live status pill (matches screenshot #4: "Using your phone · Taking a screen...")
            bubbleStatusPill = new TextView(this);
            bubbleStatusPill.setTextColor(Color.WHITE);
            bubbleStatusPill.setTextSize(12f);
            bubbleStatusPill.setTypeface(BuddyTheme.sans(this));
            bubbleStatusPill.setMaxLines(1);
            bubbleStatusPill.setEllipsize(TextUtils.TruncateAt.END);
            bubbleStatusPill.setMaxWidth(210 * dp);
            bubbleStatusPill.setPadding(12 * dp, 7 * dp, 12 * dp, 7 * dp);
            bubbleStatusPill.setBackground(BuddyTheme.round(
                    BuddyTheme.withAlpha(BuddyTheme.approveBlue(this), 232),
                    BuddyTheme.withAlpha(Color.WHITE, 45), 999 * dp, dp));
            bubbleStatusPill.setVisibility(View.GONE);
            bubbleStatusPill.setOnClickListener(v -> expandSheet());

            // Circular Buddy face bubble
            FrameLayout circle = new FrameLayout(this);
            int sz = 56 * dp;
            GradientDrawable ring = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{BuddyTheme.accent(this), BuddyTheme.blend(BuddyTheme.accent(this), 0xFF000000, 0.22f)});
            ring.setShape(GradientDrawable.OVAL);
            ring.setStroke(2 * dp, BuddyTheme.withAlpha(Color.WHITE, 72));
            circle.setBackground(ring);
            circle.setElevation(10 * dp);

            bubbleFace = new ImageView(this);
            bubbleFace.setImageResource(R.drawable.bubble_face);
            bubbleFace.setPadding(10 * dp, 10 * dp, 10 * dp, 10 * dp);
            circle.addView(bubbleFace, new FrameLayout.LayoutParams(sz, sz));

            progressRing = new ProgressRingView(this);
            circle.addView(progressRing, new FrameLayout.LayoutParams(sz, sz));

            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(-2, -2);
            pillLp.rightMargin = 8 * dp;
            row.addView(bubbleStatusPill, pillLp);
            row.addView(circle, new LinearLayout.LayoutParams(sz, sz));

            DisplayMetrics dm = getResources().getDisplayMetrics();
            bubbleParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
            );
            bubbleParams.gravity = Gravity.TOP | Gravity.START;
            bubbleParams.x = dm.widthPixels - sz - 14 * dp;
            bubbleParams.y = (int) (dm.heightPixels * 0.22f);

            setupDragTouch(circle, dm, sz);
            bubbleRoot = row;
            wm.addView(bubbleRoot, bubbleParams);
        } catch (Throwable t) {
            Toast.makeText(this, "Grant 'Display over other apps' or Accessibility to show floating bubble.", Toast.LENGTH_LONG).show();
            stopSelf();
        }
    }

    private void setupDragTouch(View target, DisplayMetrics dm, int sz) {
        final float[] downRaw = new float[2];
        final int[] startPos = new int[2];
        final boolean[] moved = {false};
        final long[] lastTap = {0L};
        final Runnable[] longPress = {null};
        final int slop = BuddyTheme.dp(this, 12);

        target.setOnTouchListener((v, e) -> {
            if (bubbleParams == null || wm == null) return false;
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downRaw[0] = e.getRawX();
                    downRaw[1] = e.getRawY();
                    startPos[0] = bubbleParams.x;
                    startPos[1] = bubbleParams.y;
                    moved[0] = false;
                    if (longPress[0] != null) main.removeCallbacks(longPress[0]);
                    longPress[0] = () -> {
                        if (!moved[0]) showQuickMenu();
                    };
                    main.postDelayed(longPress[0], 480);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downRaw[0];
                    float dy = e.getRawY() - downRaw[1];
                    if (Math.hypot(dx, dy) > slop) {
                        moved[0] = true;
                        if (longPress[0] != null) { main.removeCallbacks(longPress[0]); longPress[0] = null; }
                    }
                    if (moved[0]) {
                        bubbleParams.x = Math.max(0, Math.min(dm.widthPixels - sz, (int) (startPos[0] + dx)));
                        bubbleParams.y = Math.max(40, Math.min(dm.heightPixels - sz - 40, (int) (startPos[1] + dy)));
                        try { wm.updateViewLayout(bubbleRoot, bubbleParams); } catch (Throwable ignored) {}
                        boolean over = overDropZone(e.getRawX(), e.getRawY(), dm);
                        if (over && dropZone == null) showDropZone(dm);
                        if (!over && dropZone != null) hideDropZone();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (longPress[0] != null) { main.removeCallbacks(longPress[0]); longPress[0] = null; }
                    boolean closeNow = e.getAction() == MotionEvent.ACTION_UP && moved[0]
                            && overDropZone(e.getRawX(), e.getRawY(), dm);
                    hideDropZone();
                    if (closeNow) {
                        lightningClose();
                        return true;
                    }
                    if (moved[0]) {
                        magneticSnap(dm, sz);
                        return true;
                    }
                    if (e.getAction() == MotionEvent.ACTION_UP) {
                        long now = SystemClock.uptimeMillis();
                        boolean doubleTap = now - lastTap[0] <= 300;
                        lastTap[0] = now;
                        // Single tap opens (or restores) the sheet; a double tap does too.
                        if (doubleTap || sheetRoot == null || !expanded) expandSheet();
                    }
                    return true;
                }
            }
            return false;
        });
    }

    /** v52: the glowing ❌ drop zone shown while dragging the bubble downward. */
    private boolean overDropZone(float rawX, float rawY, DisplayMetrics dm) {
        int dp = BuddyTheme.dp(this, 1);
        return rawY > dm.heightPixels - 190 * dp
                && Math.abs(rawX - dm.widthPixels / 2f) < dm.widthPixels * 0.35f;
    }

    private void showDropZone(DisplayMetrics dm) {
        if (dropZone != null || wm == null) return;
        int dp = BuddyTheme.dp(this, 1);
        TextView x = new TextView(this);
        x.setText("❌");
        x.setTextSize(36f);
        x.setGravity(Gravity.CENTER);
        GradientDrawable glow = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x667B2CBF, 0x339D4EDD, 0x22C77DFF});
        glow.setShape(GradientDrawable.OVAL);
        x.setBackground(glow);
        try {
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    190 * dp, 110 * dp, overlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            lp.y = 40 * dp;
            x.setAlpha(0f);
            wm.addView(x, lp);
            dropZone = x;
            x.animate().alpha(1f).scaleX(1.06f).scaleY(1.06f).setDuration(180).start();
        } catch (Throwable ignored) { }
    }

    private void hideDropZone() {
        if (dropZone != null && wm != null) {
            try { wm.removeView(dropZone); } catch (Throwable ignored) { }
            dropZone = null;
        }
    }

    /** v52: magnetic edge snap with a springy settle after every drop. */
    private void magneticSnap(DisplayMetrics dm, int sz) {
        if (bubbleParams == null || bubbleRoot == null || wm == null) return;
        int margin = 8 * BuddyTheme.dp(this, 1);
        int targetX = bubbleParams.x + sz / 2 < dm.widthPixels / 2
                ? margin : dm.widthPixels - sz - margin;
        ValueAnimator a = ValueAnimator.ofInt(bubbleParams.x, targetX);
        a.setDuration(280);
        a.setInterpolator(new DecelerateInterpolator(1.4f));
        a.addUpdateListener(anim -> {
            if (bubbleParams == null || bubbleRoot == null || wm == null) return;
            bubbleParams.x = (int) anim.getAnimatedValue();
            try { wm.updateViewLayout(bubbleRoot, bubbleParams); } catch (Throwable ignored) { }
        });
        a.start();
    }

    /** v52: purple thunderbolt burst, then a clean service shutdown. */
    private void lightningClose() {
        hideDropZone();
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null) {
                if (Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(VibrationEffect.createOneShot(90, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(90);
                }
            }
        } catch (Throwable ignored) { }
        final LightningView bolt = new LightningView(this);
        boolean added = false;
        try {
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    overlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT);
            wm.addView(bolt, lp);
            added = true;
        } catch (Throwable ignored) { }
        // v54: thunder shake — quick horizontal oscillation while the bolt strikes (video parity).
        if (bubbleRoot != null) {
            bubbleRoot.setPivotX(bubbleRoot.getWidth() / 2f);
            final View shakeView = bubbleRoot;
            for (int i = 0; i < 6; i++) {
                float dx = (i % 2 == 0 ? 1 : -1) * (14f - i * 2f) * BuddyTheme.dp(this, 1);
                main.postDelayed(() -> {
                    try { shakeView.setTranslationX(dx); } catch (Throwable ignored) { }
                }, i * 28L);
            }
            main.postDelayed(() -> {
                try { shakeView.setTranslationX(0f); } catch (Throwable ignored) { }
            }, 190L);
        }
        Runnable end = () -> {
            if (bubbleRoot != null) {
                bubbleRoot.animate().alpha(0f).scaleX(0.25f).scaleY(0.25f).setDuration(220).start();
            }
            main.postDelayed(this::stopSelf, 260);
        };
        if (added) bolt.start(680, end);
        else main.postDelayed(end, 160);
    }

    /** v52: glass quick menu on long-press. */
    private void showQuickMenu() {
        if (wm == null || bubbleRoot == null) return;
        boolean ar = AppLocale.isArabic(this);
        int dp = BuddyTheme.dp(this, 1);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(BuddyTheme.round(
                BuddyTheme.withAlpha(BuddyTheme.bg(this), 242),
                BuddyTheme.border(this), 20 * dp, dp));
        box.setPadding(8 * dp, 8 * dp, 8 * dp, 8 * dp);
        box.setElevation(16 * dp);

        Runnable dismiss = () -> {
            try { wm.removeView(box); } catch (Throwable ignored) { }
        };
        String[] labels = {
                ar ? "📂 فتح التطبيق" : "📂 Open app",
                ar ? "⏸ إيقاف الوكيل مؤقتًا" : "⏸ Pause the agent",
                ar ? "🌗 دورة الشفافية" : "🌗 Cycle opacity",
                ar ? "⚡ إغلاق بصاعقة" : "⚡ Lightning close"
        };
        Runnable[] actions = {
                () -> {
                    dismiss.run();
                    Intent i = new Intent(this, ConsoleActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    try { startActivity(i); } catch (Throwable ignored) { }
                },
                () -> {
                    dismiss.run();
                    boolean nowPaused = !BuddyAccessibilityService.isPaused();
                    BuddyAccessibilityService.setPaused(nowPaused);
                    Toast.makeText(this, nowPaused
                            ? (ar ? "⏸ تم إيقاف الوكيل مؤقتًا" : "⏸ Agent paused")
                            : (ar ? "▶️ تم استئناف الوكيل" : "▶️ Agent resumed"),
                            Toast.LENGTH_SHORT).show();
                },
                () -> {
                    dismiss.run();
                    bubbleAlpha = bubbleAlpha > 0.85f ? 0.72f : bubbleAlpha > 0.6f ? 0.45f : 1f;
                    if (bubbleRoot != null) bubbleRoot.setAlpha(bubbleAlpha);
                    if (sheetRoot != null) sheetRoot.setAlpha(bubbleAlpha);
                },
                () -> {
                    dismiss.run();
                    lightningClose();
                }
        };
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView item = new TextView(this);
            item.setText(labels[i]);
            item.setTextColor(BuddyTheme.text(this));
            item.setTextSize(13.5f);
            item.setTypeface(BuddyTheme.sans(this));
            item.setPadding(14 * dp, 11 * dp, 14 * dp, 11 * dp);
            item.setBackgroundResource(android.R.drawable.list_selector_background);
            item.setOnClickListener(v -> actions[idx].run());
            box.addView(item, new LinearLayout.LayoutParams(-1, -2));
        }
        try {
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            DisplayMetrics dm = getResources().getDisplayMetrics();
            lp.x = Math.max(8 * dp, Math.min(dm.widthPixels - 230 * dp, bubbleParams.x));
            lp.y = Math.max(40 * dp, Math.min(dm.heightPixels - 320 * dp, bubbleParams.y + 60 * dp));
            box.setScaleX(0.86f);
            box.setScaleY(0.86f);
            box.setAlpha(0f);
            wm.addView(box, lp);
            box.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(150).start();
            box.postDelayed(dismiss, 6000);
        } catch (Throwable ignored) { }
    }

    private void updatePill(String text, boolean active) {
        if (progressRing != null) progressRing.setActive(active);
        if (bubbleStatusPill == null || bubbleFace == null) return;
        if (active && text != null && !text.trim().isEmpty()) {
            bubbleStatusPill.setText(text);
            bubbleStatusPill.setVisibility(View.VISIBLE);
            bubbleFace.setImageResource(BuddyAccessibilityService.isPaused()
                    ? R.drawable.bubble_face_paused
                    : R.drawable.bubble_face_thinking);
        } else {
            bubbleStatusPill.setVisibility(View.GONE);
            bubbleFace.setImageResource(BuddyAccessibilityService.isPaused()
                    ? R.drawable.bubble_face_paused
                    : R.drawable.bubble_face);
        }
    }

    private void expandSheet() {
        if (wm == null) return;
        if (sheetRoot != null) {
            // v52: the sheet is only minimized — restore it as-is, conversation fully intact.
            minimized = false;
            expanded = true;
            sheetRoot.setVisibility(View.VISIBLE);
            sheetRoot.setAlpha(bubbleAlpha);
            try {
                sheetParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                sheetParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
                wm.updateViewLayout(sheetRoot, sheetParams);
            } catch (Throwable ignored) { }
            return;
        }
        if (expanded) return;
        expanded = true;
        minimized = false;
        if (bubbleRoot != null) bubbleRoot.setVisibility(View.GONE);

        int dp = BuddyTheme.dp(this, 1);
        DisplayMetrics dm = getResources().getDisplayMetrics();

        // Outer translucent card frame matching screenshots #1–#3
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(BuddyTheme.round(
                BuddyTheme.withAlpha(BuddyTheme.bg(this), 245),
                BuddyTheme.border(this), 24 * dp, dp));
        card.setElevation(18 * dp);

        // Top Buddy sheet header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(14 * dp, 12 * dp, 12 * dp, 10 * dp);

        ImageView miniFace = new ImageView(this);
        miniFace.setImageResource(R.drawable.bubble_face);
        miniFace.setBackground(BuddyTheme.round(BuddyTheme.accent(this), 0, 999 * dp, 0));
        miniFace.setPadding(4 * dp, 4 * dp, 4 * dp, 4 * dp);
        header.addView(miniFace, new LinearLayout.LayoutParams(26 * dp, 26 * dp));

        titleView = new TextView(this);
        titleView.setText("Heroes All · هيروس الكل");
        titleView.setTextColor(BuddyTheme.text(this));
        titleView.setTextSize(14.5f);
        titleView.setTypeface(BuddyTheme.sans(this), android.graphics.Typeface.BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = 10 * dp;
        header.addView(titleView, tlp);

        // Red circular Stop button (visible while running — screenshot #1/#2)
        TextView stopTv = new TextView(this);
        stopTv.setText("■");
        stopTv.setTextColor(Color.WHITE);
        stopTv.setTextSize(11f);
        stopTv.setGravity(Gravity.CENTER);
        stopTv.setBackground(BuddyTheme.round(0xFFE0524C, 0, 999 * dp, 0));
        stopTv.setVisibility(View.GONE);
        stopTv.setOnClickListener(v -> {
            BuddyAccessibilityService.takeBackControl();
            addStepLine("· ✕ Stopped — you have control");
            stopBtn.setVisibility(View.GONE);
            sheetThinking.stop();
        });
        stopBtn = stopTv;
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(30 * dp, 30 * dp);
        slp.rightMargin = 6 * dp;
        header.addView(stopTv, slp);

        // Open full app pill
        TextView fullBtn = pillIcon("↗");
        fullBtn.setOnClickListener(v -> {
            collapseSheet();
            Intent i = new Intent(this, ConsoleActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        });
        header.addView(fullBtn, iconLp(dp));

        // + New chat pill
        TextView newBtn = pillIcon("+");
        newBtn.setOnClickListener(v -> {
            contextLog.clear();
            clearSavedConversation();
            chatContainer.removeAllViews();
            addAssistantBubble(AppLocale.t(this,
                    "New chat ready. Ask me to read this screen, control an app, search the web, write code, or build a Sketchware (.swb) project.",
                    "محادثة جديدة جاهزة. اطلب مني قراءة الشاشة، التحكم بتطبيق، البحث، كتابة كود، أو بناء مشروع \u2066.swb\u2069."));
        });
        header.addView(newBtn, iconLp(dp));

        // × Collapse to bubble pill
        TextView closeBtn = pillIcon("×");
        closeBtn.setOnClickListener(v -> collapseSheet());
        header.addView(closeBtn, iconLp(dp));

        card.addView(header);

        View div = new View(this);
        div.setBackgroundColor(BuddyTheme.border(this));
        card.addView(div, new LinearLayout.LayoutParams(-1, dp));

        // Scrollable conversation log
        chatScroll = new ScrollView(this);
        chatScroll.setVerticalScrollBarEnabled(false);
        chatContainer = new LinearLayout(this);
        chatContainer.setOrientation(LinearLayout.VERTICAL);
        chatContainer.setPadding(12 * dp, 12 * dp, 12 * dp, 12 * dp);
        chatScroll.addView(chatContainer, new FrameLayout.LayoutParams(-1, -2));
        card.addView(chatScroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        addAssistantBubble(AppLocale.t(this,
                "Hi! I'm floating over your screen. Tap 👁 below or ask anything — destructive actions always pause for your OK.",
                "مرحبًا! أنا أطفو فوق شاشتك. اضغط 👁 بالأسفل أو اسأل أي شيء — الإجراءات الحساسة تتوقف دائمًا بانتظار موافقتك."));
        restoreSavedConversation();

        // 60fps ThinkingView with sculpted "M" shatter/reassemble + color-cycling "Thinking"
        sheetThinking = new ThinkingView(this);
        sheetThinking.setCompact(true);
        sheetThinking.setVisibility(View.GONE);
        card.addView(sheetThinking, new LinearLayout.LayoutParams(-1, 46 * dp));

        // Prominent "NEEDS YOUR OK" Approval Card (matches screenshot #2!)
        approvalBox = new LinearLayout(this);
        approvalBox.setOrientation(LinearLayout.VERTICAL);
        approvalBox.setPadding(14 * dp, 12 * dp, 14 * dp, 12 * dp);
        approvalBox.setBackground(BuddyTheme.round(0xFF12141C, 0xFF2E405E, 18 * dp, (int) (1.3f * dp)));
        approvalBox.setVisibility(View.GONE);

        TextView badge = new TextView(this);
        badge.setText(AppLocale.t(this, "NEEDS YOUR OK", "يتطلب موافقتك"));
        badge.setTextColor(BuddyTheme.approveBlue(this));
        badge.setTextSize(10.5f);
        badge.setLetterSpacing(0.10f);
        badge.setTypeface(BuddyTheme.sans(this), android.graphics.Typeface.BOLD);
        approvalBox.addView(badge);

        approvalTitle = new TextView(this);
        approvalTitle.setTextColor(BuddyTheme.text(this));
        approvalTitle.setTextSize(14.5f);
        approvalTitle.setTypeface(BuddyTheme.sans(this), android.graphics.Typeface.BOLD);
        approvalTitle.setPadding(0, 4 * dp, 0, 2 * dp);
        approvalBox.addView(approvalTitle);

        approvalDetail = new TextView(this);
        approvalDetail.setTextColor(BuddyTheme.textDim(this));
        approvalDetail.setTextSize(12.5f);
        approvalDetail.setTypeface(BuddyTheme.mono(this));
        approvalDetail.setPadding(0, 0, 0, 8 * dp);
        approvalBox.addView(approvalDetail);

        approvalEdit = new EditText(this);
        approvalEdit.setTextColor(BuddyTheme.text(this));
        approvalEdit.setHintTextColor(BuddyTheme.textFaint(this));
        approvalEdit.setTextSize(13f);
        approvalEdit.setPadding(10 * dp, 8 * dp, 10 * dp, 8 * dp);
        approvalEdit.setBackground(BuddyTheme.round(BuddyTheme.surface2(this), BuddyTheme.border(this), 10 * dp, dp));
        approvalEdit.setVisibility(View.GONE);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
        elp.bottomMargin = 8 * dp;
        approvalBox.addView(approvalEdit, elp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        approvalDeny = new TextView(this);
        approvalDeny.setText(AppLocale.t(this, "Deny", "رفض"));
        approvalDeny.setTextColor(0xFFF09990);
        approvalDeny.setTextSize(13f);
        approvalDeny.setTypeface(BuddyTheme.sans(this), android.graphics.Typeface.BOLD);
        approvalDeny.setGravity(Gravity.CENTER);
        approvalDeny.setBackground(BuddyTheme.round(0xFF2E1D1B, 0xFF4B2C28, 999 * dp, dp));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, 40 * dp, 1f);
        dlp.rightMargin = 6 * dp;
        btnRow.addView(approvalDeny, dlp);

        approvalChange = new TextView(this);
        approvalChange.setText(AppLocale.t(this, "Change", "تعديل"));
        approvalChange.setTextColor(BuddyTheme.text(this));
        approvalChange.setTextSize(12.5f);
        approvalChange.setGravity(Gravity.CENTER);
        approvalChange.setBackground(BuddyTheme.round(BuddyTheme.surface2(this), BuddyTheme.border(this), 999 * dp, dp));
        approvalChange.setVisibility(View.GONE);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, 40 * dp, 0.9f);
        clp.rightMargin = 6 * dp;
        btnRow.addView(approvalChange, clp);

        approvalApprove = new TextView(this);
        approvalApprove.setText(AppLocale.t(this, "Approve", "موافقة"));
        approvalApprove.setTextColor(Color.WHITE);
        approvalApprove.setTextSize(13f);
        approvalApprove.setTypeface(BuddyTheme.sans(this), android.graphics.Typeface.BOLD);
        approvalApprove.setGravity(Gravity.CENTER);
        approvalApprove.setBackground(BuddyTheme.round(BuddyTheme.approveBlue(this), 0, 999 * dp, 0));
        btnRow.addView(approvalApprove, new LinearLayout.LayoutParams(0, 40 * dp, 1.15f));

        approvalBox.addView(btnRow);
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(-1, -2);
        abLp.setMargins(12 * dp, 4 * dp, 12 * dp, 8 * dp);
        card.addView(approvalBox, abLp);

        // Quick action chips inside overlay
        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setPadding(12 * dp, 2 * dp, 12 * dp, 6 * dp);
        quick.addView(quickChip(AppLocale.t(this, "👁 Read screen", "👁 قراءة الشاشة"), () -> sendPrompt("Read what is on my screen right now and summarize it.")));
        quick.addView(quickChip(AppLocale.t(this, "🔔 Notifs", "🔔 الإشعارات"), () -> sendPrompt("Check my recent notifications.")));
        quick.addView(quickChip(AppLocale.t(this, "⬇ Hide", "⬇ إخفاء"), this::minimizeSheet));
        card.addView(quick);

        // Bottom composer pill matching Buddy screenshots
        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(10 * dp, 6 * dp, 6 * dp, 6 * dp);
        composer.setBackground(BuddyTheme.round(BuddyTheme.surface(this), BuddyTheme.border(this), 26 * dp, dp));

        inputEdit = new EditText(this);
        inputEdit.setHint(AppLocale.t(this, "Ask Heroes All…", "اسأل \u2066Heroes All\u2069…"));
        inputEdit.setHintTextColor(BuddyTheme.textFaint(this));
        inputEdit.setTextColor(BuddyTheme.text(this));
        inputEdit.setTextSize(14f);
        inputEdit.setBackgroundColor(Color.TRANSPARENT);
        inputEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        inputEdit.setMaxLines(4);
        inputEdit.setPadding(6 * dp, 6 * dp, 6 * dp, 6 * dp);
        composer.addView(inputEdit, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView sendBtn = new TextView(this);
        sendBtn.setText("↑");
        sendBtn.setTextColor(Color.WHITE);
        sendBtn.setTextSize(18f);
        sendBtn.setTypeface(TypefaceHelper.bold(this));
        sendBtn.setGravity(Gravity.CENTER);
        sendBtn.setBackground(BuddyTheme.round(BuddyTheme.approveBlue(this), 0, 999 * dp, 0));
        sendBtn.setOnClickListener(v -> {
            String q = inputEdit.getText().toString().trim();
            if (!q.isEmpty()) {
                inputEdit.setText("");
                sendPrompt(q);
            }
        });
        composer.addView(sendBtn, new LinearLayout.LayoutParams(38 * dp, 38 * dp));

        LinearLayout.LayoutParams compLp = new LinearLayout.LayoutParams(-1, -2);
        compLp.setMargins(12 * dp, 0, 12 * dp, 12 * dp);
        card.addView(composer, compLp);
        int w = Math.min(dm.widthPixels - 24 * dp, BuddyTheme.dp(this, 440));
        int h = (int) (dm.heightPixels * 0.62f);
        sheetParams = new WindowManager.LayoutParams(
                w, h,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_DIM_BEHIND
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
        );
        sheetParams.dimAmount = 0.25f;
        sheetParams.gravity = Gravity.TOP | Gravity.LEFT;
        sheetParams.x = Math.max(0, (dm.widthPixels - w) / 2);
        sheetParams.y = 32 * dp;
        sheetParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;

        // v52: wrapper hosts the card + 8 free-resize handles (4 edges + 4 corners).
        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(card, new FrameLayout.LayoutParams(-1, -1));
        addResizeHandles(wrap, dp, dm);
        sheetRoot = wrap;
        final float[] dragDown = new float[2];
        final int[] dragStart = new int[2];
        titleView.setContentDescription("Move floating panel");
        titleView.setOnTouchListener((v, e) -> {
            if (sheetRoot == null || sheetParams == null) return false;
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                dragDown[0] = e.getRawX(); dragDown[1] = e.getRawY();
                dragStart[0] = sheetParams.x; dragStart[1] = sheetParams.y;
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                DisplayMetrics bounds = getResources().getDisplayMetrics();
                sheetParams.x = Math.max(0, Math.min(Math.max(0, bounds.widthPixels - sheetParams.width), dragStart[0] + (int) (e.getRawX() - dragDown[0])));
                sheetParams.y = Math.max(0, Math.min(Math.max(0, bounds.heightPixels - sheetParams.height), dragStart[1] + (int) (e.getRawY() - dragDown[1])));
                try { wm.updateViewLayout(sheetRoot, sheetParams); } catch (RuntimeException ignored) {}
                return true;
            }
            return e.getAction() == MotionEvent.ACTION_UP;
        });
        try {
            wm.addView(sheetRoot, sheetParams);
            BuddyGuard.ApprovalRequest pending = BuddyGuard.getPending();
            if (pending != null) showApproval(pending);
        } catch (Throwable t) {
            expanded = false;
            if (bubbleRoot != null) bubbleRoot.setVisibility(View.VISIBLE);
        }
    }

    /**
     * v52: × and ⏸ now MINIMIZE instead of destroying the sheet. Every message, scroll
     * position, draft text and the running stream stay alive in memory; tapping the bubble
     * restores the exact same conversation instantly.
     */
    private void collapseSheet() {
        minimizeSheet();
    }

    private void minimizeSheet() {
        if (sheetRoot == null || wm == null) {
            expanded = false;
            if (bubbleRoot != null) bubbleRoot.setVisibility(View.VISIBLE);
            return;
        }
        minimized = true;
        expanded = false;
        sheetRoot.setVisibility(View.GONE);
        try {
            sheetParams.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            sheetParams.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            wm.updateViewLayout(sheetRoot, sheetParams);
        } catch (Throwable ignored) { }
        if (bubbleRoot != null) {
            bubbleRoot.setVisibility(View.VISIBLE);
            bubbleRoot.setAlpha(bubbleAlpha);
        }
    }

    /** v52: 8 free-resize handles — 4 edges + 4 corners — with safe min/max bounds. */
    private void addResizeHandles(FrameLayout wrap, int dp, DisplayMetrics dm) {
        int t = 12 * dp;
        int c = 26 * dp;
        int col = BuddyTheme.withAlpha(BuddyTheme.accent(this), 130);
        GradientDrawable edgeBg = new GradientDrawable();
        edgeBg.setColor(col);
        edgeBg.setCornerRadius(7 * dp);
        GradientDrawable cornerBg = new GradientDrawable();
        cornerBg.setColor(col);
        cornerBg.setCornerRadius(13 * dp);
        addResizeHandle(wrap, edgeBg, FrameLayout.LayoutParams.MATCH_PARENT, t, Gravity.TOP | Gravity.START, "n");
        addResizeHandle(wrap, edgeBg, FrameLayout.LayoutParams.MATCH_PARENT, t, Gravity.BOTTOM | Gravity.START, "s");
        addResizeHandle(wrap, edgeBg, t, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START, "w");
        addResizeHandle(wrap, edgeBg, t, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.END, "e");
        addResizeHandle(wrap, cornerBg, c, c, Gravity.TOP | Gravity.START, "nw");
        addResizeHandle(wrap, cornerBg, c, c, Gravity.TOP | Gravity.END, "ne");
        addResizeHandle(wrap, cornerBg, c, c, Gravity.BOTTOM | Gravity.START, "sw");
        addResizeHandle(wrap, cornerBg, c, c, Gravity.BOTTOM | Gravity.END, "se");
    }

    private void addResizeHandle(FrameLayout wrap, GradientDrawable bg, int w, int h,
                                 int gravity, final String mode) {
        int dp = BuddyTheme.dp(this, 1);
        View handle = new View(this);
        handle.setBackground(bg);
        handle.setContentDescription("Resize " + mode);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, gravity);
        wrap.addView(handle, lp);
        final float[] down = new float[2];
        final int[] start = new int[4];
        final int minW = 260 * dp;
        final int minH = 320 * dp;
        handle.setOnTouchListener((v, e) -> {
            if (sheetRoot == null || sheetParams == null || wm == null) return false;
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    down[0] = e.getRawX();
                    down[1] = e.getRawY();
                    start[0] = sheetParams.x;
                    start[1] = sheetParams.y;
                    start[2] = sheetParams.width;
                    start[3] = sheetParams.height;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    DisplayMetrics bounds = getResources().getDisplayMetrics();
                    int dx = (int) (e.getRawX() - down[0]);
                    int dy = (int) (e.getRawY() - down[1]);
                    int nx = start[0], ny = start[1], nw = start[2], nh = start[3];
                    if (mode.contains("e")) nw = Math.max(minW, start[2] + dx);
                    if (mode.contains("s")) nh = Math.max(minH, start[3] + dy);
                    if (mode.contains("w")) {
                        nx = Math.max(0, start[0] + dx);
                        nw = Math.max(minW, start[2] - (nx - start[0]));
                        if (nx + nw > bounds.widthPixels) nw = bounds.widthPixels - nx;
                    }
                    if (mode.contains("n")) {
                        ny = Math.max(0, start[1] + dy);
                        nh = Math.max(minH, start[3] - (ny - start[1]));
                        if (ny + nh > bounds.heightPixels) nh = bounds.heightPixels - ny;
                    }
                    if (mode.contains("e") && nx + nw > bounds.widthPixels) nw = bounds.widthPixels - nx;
                    if (mode.contains("s") && ny + nh > bounds.heightPixels) nh = bounds.heightPixels - ny;
                    sheetParams.x = nx;
                    sheetParams.y = ny;
                    sheetParams.width = nw;
                    sheetParams.height = nh;
                    try { wm.updateViewLayout(sheetRoot, sheetParams); } catch (RuntimeException ignored) { }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    return true;
            }
            return false;
        });
    }

    private void sendPrompt(String prompt) {
        BuddyAccessibilityService.setPaused(false);
        addUserBubble(prompt);
        contextLog.add("User: " + prompt);
        stopBtn.setVisibility(View.VISIBLE);
        sheetThinking.start("Thinking");
        String ctx = String.join("\n", contextLog.subList(Math.max(0, contextLog.size() - 6), contextLog.size()));

        executor.execute(() -> HeroesAllAgent.run(this, null, prompt, ctx, HeroesAllAgent.TEAM_SOLO, true,
                new HeroesAllAgent.Callbacks() {
                    @Override public void onStep(String stepLine) {
                        main.post(() -> addStepLine(stepLine));
                    }
                    @Override public void onThinking(String statusLabel, String glyph) {
                        main.post(() -> {
                            if (sheetThinking != null) sheetThinking.start(statusLabel, glyph);
                            updatePill("Using your phone · " + statusLabel, true);
                        });
                    }
                    @Override public void onTeamUpdate(String member, String role, String colorHex, String snippet) {}
                    @Override public void onDelta(String chunk) {}
                    @Override public void onDone(String finalAnswer, List<String> steps) {
                        main.post(() -> {
                            if (sheetThinking != null) sheetThinking.stop();
                            if (stopBtn != null) stopBtn.setVisibility(View.GONE);
                            updatePill("", false);
                            String ans = (finalAnswer == null || finalAnswer.isEmpty()) ? "Done." : finalAnswer;
                            contextLog.add("Assistant: " + ans);
                            addAssistantBubble(ans);
                        });
                    }
                    @Override public void onError(String message) {
                        main.post(() -> {
                            if (sheetThinking != null) sheetThinking.stop();
                            if (stopBtn != null) stopBtn.setVisibility(View.GONE);
                            updatePill("", false);
                            addStepLine("· ✕ " + message);
                        });
                    }
                }));
    }

    private void addUserBubble(String text) {
        if (chatContainer == null) return;
        persistLog();
        int dp = BuddyTheme.dp(this, 1);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.END);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(BuddyTheme.text(this));
        tv.setTextSize(13.5f);
        tv.setTypeface(BuddyTheme.sans(this));
        tv.setPadding(12 * dp, 9 * dp, 12 * dp, 9 * dp);
        tv.setBackground(BuddyTheme.round(0xFF1A2B45, 0xFF284266, 16 * dp, dp));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = 38 * dp;
        lp.bottomMargin = 6 * dp;
        row.addView(tv, lp);
        chatContainer.addView(row);
        scrollBottom();
    }

    private void addAssistantBubble(String text) {
        if (chatContainer == null) return;
        persistLog();
        int dp = BuddyTheme.dp(this, 1);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(BuddyTheme.text(this));
        tv.setTextSize(13.5f);
        tv.setTypeface(BuddyTheme.sans(this));
        tv.setLineSpacing(2 * dp, 1.05f);
        tv.setPadding(12 * dp, 9 * dp, 12 * dp, 9 * dp);
        tv.setBackground(BuddyTheme.round(BuddyTheme.surface(this), BuddyTheme.border(this), 16 * dp, dp));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = 20 * dp;
        lp.bottomMargin = 8 * dp;
        chatContainer.addView(tv, lp);
        scrollBottom();
    }

    /** The bubble remembers its conversation across service restarts and sheet open/close. */
    private static final String BUBBLE_LOG_PREFS = "bubble_log";

    private void persistLog() {
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            synchronized (contextLog) {
                for (String line : contextLog) arr.put(line);
            }
            getSharedPreferences(BUBBLE_LOG_PREFS, MODE_PRIVATE)
                    .edit().putString("log", arr.toString()).apply();
        } catch (Throwable ignored) { }
    }

    private void restoreSavedConversation() {
        try {
            String raw = getSharedPreferences(BUBBLE_LOG_PREFS, MODE_PRIVATE).getString("log", null);
            if (raw == null || raw.isEmpty()) return;
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            int from = Math.max(0, arr.length() - 40);
            for (int i = from; i < arr.length(); i++) {
                String line = arr.optString(i, "");
                if (line.startsWith("User: ")) addUserBubble(line.substring(6));
                else if (line.startsWith("Assistant: ")) addAssistantBubble(line.substring(11));
                else addAssistantBubble(line);
            }
        } catch (Throwable ignored) { }
    }

    private void clearSavedConversation() {
        try {
            getSharedPreferences(BUBBLE_LOG_PREFS, MODE_PRIVATE).edit().remove("log").apply();
        } catch (Throwable ignored) { }
    }

    private void addStepLine(String text) {
        if (chatContainer == null) return;
        int dp = BuddyTheme.dp(this, 1);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(text.contains("✓") ? BuddyTheme.ok(this)
                : text.contains("✕") ? BuddyTheme.danger(this) : BuddyTheme.textDim(this));
        tv.setTextSize(11.5f);
        tv.setTypeface(BuddyTheme.mono(this));
        tv.setPadding(6 * dp, 2 * dp, 6 * dp, 2 * dp);
        chatContainer.addView(tv);
        scrollBottom();
    }

    private void scrollBottom() {
        if (chatScroll != null) {
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private TextView pillIcon(String glyph) {
        int dp = BuddyTheme.dp(this, 1);
        TextView tv = new TextView(this);
        tv.setText(glyph);
        tv.setTextColor(BuddyTheme.text(this));
        tv.setTextSize(15f);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(BuddyTheme.round(BuddyTheme.surface2(this), BuddyTheme.border(this), 999 * dp, dp));
        return tv;
    }

    private LinearLayout.LayoutParams iconLp(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(30 * dp, 30 * dp);
        lp.leftMargin = 6 * dp;
        return lp;
    }

    private TextView quickChip(String label, Runnable onClick) {
        int dp = BuddyTheme.dp(this, 1);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(BuddyTheme.textDim(this));
        tv.setTextSize(11f);
        tv.setPadding(10 * dp, 5 * dp, 10 * dp, 5 * dp);
        tv.setBackground(BuddyTheme.round(BuddyTheme.surface2(this), BuddyTheme.border(this), 999 * dp, dp));
        tv.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = 6 * dp;
        tv.setLayoutParams(lp);
        return tv;
    }

    // ---- BuddyGuard.ApprovalUi ----

    @Override
    public void showApproval(BuddyGuard.ApprovalRequest req) {
        if (!expanded) expandSheet();
        if (approvalBox == null) return;
        currentApprovalId = req.id;
        approvalTitle.setText(req.title);
        approvalDetail.setText(req.detail);
        boolean editable = req.editableValue != null;
        approvalEdit.setVisibility(View.GONE);
        approvalEdit.setText(editable ? req.editableValue : "");
        approvalChange.setVisibility(editable ? View.VISIBLE : View.GONE);
        approvalBox.setVisibility(View.VISIBLE);
        if (bubbleFace != null) bubbleFace.setImageResource(R.drawable.bubble_face_brace);

        approvalDeny.setOnClickListener(v -> {
            approvalBox.setVisibility(View.GONE);
            req.resolve(BuddyGuard.Decision.deny("Denied from floating bubble"));
        });
        approvalChange.setOnClickListener(v -> {
            approvalEdit.setVisibility(View.VISIBLE);
            approvalEdit.requestFocus();
            approvalApprove.setText("Save & OK");
        });
        approvalApprove.setText("Approve");
        approvalApprove.setOnClickListener(v -> {
            approvalBox.setVisibility(View.GONE);
            if (approvalEdit.getVisibility() == View.VISIBLE) {
                req.resolve(BuddyGuard.Decision.change(approvalEdit.getText().toString()));
            } else {
                req.resolve(BuddyGuard.Decision.approve());
            }
        });
        scrollBottom();
    }

    @Override
    public void clearApproval(String id) {
        if (approvalBox != null && (id == null || id.equals(currentApprovalId))) {
            approvalBox.setVisibility(View.GONE);
            currentApprovalId = null;
        }
        if (bubbleFace != null) bubbleFace.setImageResource(R.drawable.bubble_face);
    }

    private void removeOverlays() {
        hideDropZone();
        if (wm != null) {
            if (sheetRoot != null) { try { wm.removeView(sheetRoot); } catch (Throwable ignored) {} sheetRoot = null; }
            if (bubbleRoot != null) { try { wm.removeView(bubbleRoot); } catch (Throwable ignored) {} bubbleRoot = null; }
        }
    }

    private void ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Heroes All Floating Bubble",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Keeps the Heroes All floating bubble and local MCP bridge active.");
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    @SuppressWarnings("deprecation")
    private Notification buildNotification(String text) {
        PendingIntent openPi = PendingIntent.getActivity(this, 1,
                new Intent(this, ConsoleActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stopPi = PendingIntent.getService(this, 2,
                new Intent(this, FloatingBubbleService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return b.setContentTitle("HEROESGPT · Heroes All")
                .setContentText(text)
                .setSmallIcon(R.drawable.bubble_face)
                .setContentIntent(openPi)
                .addAction(0, "Hide Bubble", stopPi)
                .setOngoing(true)
                .build();
    }

    /** v52: live progress ring drawn around the bubble while HEROES AGENTS work. */
    private static final class ProgressRingView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Handler h = new Handler(Looper.getMainLooper());
        private long phase = 0L;
        private boolean active = false;
        private final Runnable tick = new Runnable() {
            @Override public void run() {
                if (!active) return;
                phase += 6L;
                invalidate();
                h.postDelayed(this, 33);
            }
        };

        ProgressRingView(Context c) {
            super(c);
        }

        void setActive(boolean on) {
            if (active == on) return;
            active = on;
            if (on) {
                h.post(tick);
            } else {
                h.removeCallbacks(tick);
                invalidate();
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            if (!active) return;
            float r = Math.min(getWidth(), getHeight()) / 2f - 5f;
            if (r <= 0) return;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(5f);
            paint.setColor(0xFF9D4EDD);
            float sweep = 70f + 50f * (float) Math.abs(Math.sin(phase / 38.0));
            canvas.drawArc(getWidth() / 2f - r, getHeight() / 2f - r,
                    getWidth() / 2f + r, getHeight() / 2f + r,
                    phase % 360, sweep, false, paint);
            paint.setStrokeWidth(2f);
            paint.setColor(0x66C77DFF);
            canvas.drawArc(getWidth() / 2f - r, getHeight() / 2f - r,
                    getWidth() / 2f + r, getHeight() / 2f + r,
                    (phase % 360) + sweep + 12, 26, false, paint);
        }

        @Override protected void onDetachedFromWindow() {
            active = false;
            h.removeCallbacks(tick);
            super.onDetachedFromWindow();
        }
    }

    /** v52: purple thunderbolt burst played when the bubble is dropped on the ❌ zone. */
    private static final class LightningView extends View {
        private final Paint bolt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final java.util.Random rnd = new java.util.Random();
        private float progress = 1f;
        private Runnable onEnd;

        LightningView(Context c) {
            super(c);
        }

        void start(long ms, Runnable end) {
            onEnd = end;
            progress = 0f;
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(ms);
            a.addUpdateListener(anim -> {
                progress = (float) anim.getAnimatedValue();
                invalidate();
                if (progress >= 1f) {
                    detach();
                    if (onEnd != null) onEnd.run();
                }
            });
            a.start();
        }

        private void detach() {
            try {
                WindowManager w = (WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE);
                w.removeView(this);
            } catch (Throwable ignored) { }
        }

        @Override protected void onDraw(Canvas canvas) {
            if (progress >= 1f) return;
            float w = getWidth();
            float h = getHeight();
            for (int layer = 0; layer < 3; layer++) {
                drawBolt(canvas, w / 2f + (rnd.nextFloat() - 0.5f) * w * 0.3f, h * 0.04f,
                        h * 0.92f, w * 0.08f, layer);
            }
            float flash = Math.max(0f, 1f - progress);
            glow.setStyle(Paint.Style.FILL);
            glow.setColor(Color.argb((int) (64 * flash), 157, 78, 221));
            canvas.drawRect(0, 0, w, h, glow);
        }

        private void drawBolt(Canvas canvas, float x, float y0, float y1, float spread, int layer) {
            path.reset();
            path.moveTo(x, y0);
            float yy = y0;
            float xx = x;
            int seg = 9;
            for (int i = 1; i <= seg; i++) {
                yy = y0 + (y1 - y0) * i / seg;
                xx = x + (rnd.nextFloat() - 0.5f) * spread * (0.4f + i / (float) seg);
                path.lineTo(xx, yy);
            }
            int alpha = (int) (210 * (1f - progress));
            int[] colors = {0xFFC77DFF, 0xFF9D4EDD, 0xFF7B2CBF};
            int col = colors[layer % colors.length];
            int r = Color.red(col);
            int g = Color.green(col);
            int b = Color.blue(col);
            bolt.setStyle(Paint.Style.STROKE);
            bolt.setStrokeWidth(18f);
            bolt.setColor(Color.argb(alpha / 3, r, g, b));
            canvas.drawPath(path, bolt);
            bolt.setStrokeWidth(6f);
            bolt.setColor(Color.argb(alpha, r, g, b));
            canvas.drawPath(path, bolt);
        }
    }

    private static final class TypefaceHelper {
        static android.graphics.Typeface bold(Context c) {
            return android.graphics.Typeface.create(BuddyTheme.sans(c), android.graphics.Typeface.BOLD);
        }
    }
}
