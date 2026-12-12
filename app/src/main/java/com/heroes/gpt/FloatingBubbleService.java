package com.heroes.gpt;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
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
        final int slop = BuddyTheme.dp(this, 10);

        target.setOnTouchListener((v, e) -> {
            if (bubbleParams == null || wm == null) return false;
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downRaw[0] = e.getRawX();
                    downRaw[1] = e.getRawY();
                    startPos[0] = bubbleParams.x;
                    startPos[1] = bubbleParams.y;
                    moved[0] = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downRaw[0];
                    float dy = e.getRawY() - downRaw[1];
                    if (Math.hypot(dx, dy) > slop) moved[0] = true;
                    if (moved[0]) {
                        bubbleParams.x = Math.max(0, Math.min(dm.widthPixels - sz, (int) (startPos[0] + dx)));
                        bubbleParams.y = Math.max(40, Math.min(dm.heightPixels - sz - 40, (int) (startPos[1] + dy)));
                        try { wm.updateViewLayout(bubbleRoot, bubbleParams); } catch (Throwable ignored) {}
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved[0]) {
                        expandSheet();
                    }
                    return true;
            }
            return false;
        });
    }

    private void updatePill(String text, boolean active) {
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
        if (expanded || wm == null) return;
        expanded = true;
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
            addAssistantBubble("New chat ready. Ask me to read this screen, control an app, search the web, write code, or build a Sketchware (.swb) project.");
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

        addAssistantBubble("Hi! I'm floating over your screen. Tap 👁 below or ask anything — destructive actions always pause for your OK.");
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
        badge.setText("NEEDS YOUR OK");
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
        approvalDeny.setText("Deny");
        approvalDeny.setTextColor(0xFFF09990);
        approvalDeny.setTextSize(13f);
        approvalDeny.setTypeface(BuddyTheme.sans(this), android.graphics.Typeface.BOLD);
        approvalDeny.setGravity(Gravity.CENTER);
        approvalDeny.setBackground(BuddyTheme.round(0xFF2E1D1B, 0xFF4B2C28, 999 * dp, dp));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, 40 * dp, 1f);
        dlp.rightMargin = 6 * dp;
        btnRow.addView(approvalDeny, dlp);

        approvalChange = new TextView(this);
        approvalChange.setText("Change");
        approvalChange.setTextColor(BuddyTheme.text(this));
        approvalChange.setTextSize(12.5f);
        approvalChange.setGravity(Gravity.CENTER);
        approvalChange.setBackground(BuddyTheme.round(BuddyTheme.surface2(this), BuddyTheme.border(this), 999 * dp, dp));
        approvalChange.setVisibility(View.GONE);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, 40 * dp, 0.9f);
        clp.rightMargin = 6 * dp;
        btnRow.addView(approvalChange, clp);

        approvalApprove = new TextView(this);
        approvalApprove.setText("Approve");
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
        quick.addView(quickChip("👁 Read screen", () -> sendPrompt("Read what is on my screen right now and summarize it.")));
        quick.addView(quickChip("🔔 Notifs", () -> sendPrompt("Check my recent notifications.")));
        quick.addView(quickChip("⏸ Hide", this::stopSelf));
        card.addView(quick);

        // Bottom composer pill matching Buddy screenshots
        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(10 * dp, 6 * dp, 6 * dp, 6 * dp);
        composer.setBackground(BuddyTheme.round(BuddyTheme.surface(this), BuddyTheme.border(this), 26 * dp, dp));

        inputEdit = new EditText(this);
        inputEdit.setHint("Ask Heroes All…");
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
        TextView resizeHandle = new TextView(this);
        resizeHandle.setText("↘  سحب لتغيير الحجم");
        resizeHandle.setTextColor(BuddyTheme.textDim(this));
        resizeHandle.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        resizeHandle.setPadding(8 * dp, 2 * dp, 16 * dp, 8 * dp);
        resizeHandle.setContentDescription("Resize floating panel");
        card.addView(resizeHandle, new LinearLayout.LayoutParams(-1, 36 * dp));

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

        sheetRoot = card;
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
        final float[] resizeDown = new float[2];
        final int[] resizeStart = new int[2];
        resizeHandle.setOnTouchListener((v, e) -> {
            if (sheetRoot == null || sheetParams == null) return false;
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                resizeDown[0] = e.getRawX(); resizeDown[1] = e.getRawY();
                resizeStart[0] = sheetParams.width; resizeStart[1] = sheetParams.height;
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                DisplayMetrics bounds = getResources().getDisplayMetrics();
                int maxW = Math.max(1, bounds.widthPixels - sheetParams.x);
                int maxH = Math.max(1, bounds.heightPixels - sheetParams.y);
                sheetParams.width = Math.min(maxW, Math.max(Math.min(260 * dp, maxW), resizeStart[0] + (int) (e.getRawX() - resizeDown[0])));
                sheetParams.height = Math.min(maxH, Math.max(Math.min(320 * dp, maxH), resizeStart[1] + (int) (e.getRawY() - resizeDown[1])));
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

    private void collapseSheet() {
        expanded = false;
        if (sheetRoot != null && wm != null) {
            try { wm.removeView(sheetRoot); } catch (Throwable ignored) {}
            sheetRoot = null;
        }
        if (bubbleRoot != null) bubbleRoot.setVisibility(View.VISIBLE);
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

    private static final class TypefaceHelper {
        static android.graphics.Typeface bold(Context c) {
            return android.graphics.Typeface.create(BuddyTheme.sans(c), android.graphics.Typeface.BOLD);
        }
    }
}
