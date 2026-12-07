package com.heroes.gpt;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * App-enforced hard limits (inspired by ghorbelhamdi/buddy-android Guard.java).
 *
 * Security is enforced in Java code BEFORE an action is dispatched — never left solely
 * to model prompts. Protects destructive taps (send, pay, buy, delete, install, call),
 * password/payment fields, notification replies, APK installs, and local shell commands.
 *
 * Supports Approve, Deny, and Change (inline edited value) through any active UI sink
 * (FloatingBubbleService overlay card or ConsoleActivity inline NEEDS YOUR OK card).
 */
public final class BuddyGuard {

    public enum DecisionKind { APPROVE, DENY, CHANGE }

    public static final class Decision {
        public final DecisionKind kind;
        public final String editedValue;
        public final String note;

        public Decision(DecisionKind kind, String editedValue, String note) {
            this.kind = kind;
            this.editedValue = editedValue;
            this.note = note;
        }

        public boolean isApproved() { return kind == DecisionKind.APPROVE || kind == DecisionKind.CHANGE; }
        public static Decision approve() { return new Decision(DecisionKind.APPROVE, null, "Approved by user"); }
        public static Decision deny(String note) { return new Decision(DecisionKind.DENY, null, note); }
        public static Decision change(String val) { return new Decision(DecisionKind.CHANGE, val, "Approved with changes"); }
    }

    public static final class ApprovalRequest {
        public final String id;
        public final String header;        // e.g. "NEEDS YOUR OK"
        public final String title;         // e.g. "Open Tapo & turn on living room light"
        public final String detail;        // e.g. "Tapping button \"Send\" in WhatsApp"
        public final String editableValue; // non-null when Change lets user edit text/cmd
        public final String actionType;    // tap | type | send | pay | shell | apk | notify | confirm
        private final CountDownLatch latch = new CountDownLatch(1);
        private final AtomicReference<Decision> result = new AtomicReference<>();

        public ApprovalRequest(String id, String title, String detail, String editableValue, String actionType) {
            this.id = id;
            this.header = "NEEDS YOUR OK";
            this.title = title == null ? "Confirm action" : title;
            this.detail = detail == null ? "" : detail;
            this.editableValue = editableValue;
            this.actionType = actionType == null ? "confirm" : actionType;
        }

        public void resolve(Decision d) {
            if (result.compareAndSet(null, d != null ? d : Decision.deny("Cancelled"))) {
                latch.countDown();
            }
        }

        public Decision await(long timeoutSeconds) {
            try {
                if (!latch.await(timeoutSeconds, TimeUnit.SECONDS)) {
                    return Decision.deny("Approval timed out after " + timeoutSeconds + "s");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Decision.deny("Interrupted while waiting for approval");
            }
            Decision d = result.get();
            return d != null ? d : Decision.deny("Denied");
        }
    }

    public interface ApprovalUi {
        void showApproval(ApprovalRequest request);
        void clearApproval(String id);
    }

    private static final String PREFS = "heroes_buddy_guard";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicReference<ApprovalUi> activeBubbleUi = new AtomicReference<>();
    private static final AtomicReference<ApprovalUi> activeActivityUi = new AtomicReference<>();
    private static volatile ApprovalRequest currentPending;

    // App policy modes
    public static final String MODE_RISKY = "risky";     // Ask on destructive/risky buttons (default)
    public static final String MODE_ALWAYS = "always";   // Ask before every tap/type in this app
    public static final String MODE_TRUSTED = "trusted"; // Still blocks passwords & payments!

    // Multilingual risky action text (English, Arabic, French, German, Spanish, Turkish, etc.)
    private static final Pattern RISKY_TEXT = Pattern.compile(
            "(?iu)(^|\\b|[^\\p{L}])(" +
            "send|post|publish|reply|forward|tweet|share now|submit|" +
            "pay|pay now|buy|buy now|purchase|checkout|place order|order now|subscribe|confirm order|add to cart|donate|transfer|withdraw|deposit|wire|" +
            "delete|remove|erase|clear all|wipe|uninstall|deactivate|close account|reset|format|factory reset|" +
            "call|dial|allow|grant|install|approve|authorize|confirm|sign out|log out|block|report|unfriend|leave group|" +
            "إرسال|ارسال|أرسل|ارسل|نشر|رد|تحويل|دفع|ادفع|شراء|اشتر|إتمام الطلب|تأكيد الطلب|أضف إلى السلة|اشتراك|" +
            "حذف|احذف|إزالة|مسح|إلغاء التثبيت|تثبيت|اتصال|مكالمة|تأكيد|موافق|سماح|تسجيل الخروج|حظر|إبلاغ|" +
            "envoyer|payer|acheter|supprimer|commander|confirmer|appeler|installer|" +
            "senden|bezahlen|kaufen|löschen|bestellen|bestätigen|anrufen|installieren|" +
            "enviar|pagar|comprar|eliminar|borrar|confirmar|llamar|instalar|" +
            "gönder|öde|satın al|sil|onayla|ara|yükle" +
            ")($|\\b|[^\\p{L}])"
    );

    private static final Pattern RISKY_VIEW_ID = Pattern.compile(
            "(?i)(^|[/:_.-])(send|btn_send|send_btn|send_button|pay|buy|checkout|purchase|order|delete|remove|trash|uninstall|install|confirm|submit|call|dial|transfer|add_to_cart|positive_button|permission_allow)($|[_.-])"
    );

    private static final Pattern SENSITIVE_FIELD = Pattern.compile(
            "(?iu)(password|passwd|passcode|pin code|secret|cvv|cvc|security code|card number|credit card|debit card|iban|routing number|ssn|otp|verification code|2fa|كلمة المرور|كلمة السر|الرمز السري|رقم البطاقة|رمز التحقق|رمز الأمان|بطاقة الائتمان)"
    );

    private static final Set<String> HARD_LIMIT_PACKAGES = new HashSet<>(Arrays.asList(
            "com.whatsapp", "com.whatsapp.w4b",
            "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
            "com.google.android.apps.messaging", "com.samsung.android.messaging",
            "com.google.android.gm", "com.microsoft.office.outlook",
            "com.instagram.android", "com.facebook.orca", "com.facebook.katana",
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
            "com.twitter.android", "com.discord", "com.snapchat.android",
            "com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer",
            "com.android.vending", "com.google.android.packageinstaller", "com.android.packageinstaller",
            "com.amazon.mShop.android.shopping", "com.ebay.mobile", "com.alibaba.aliexpresshd",
            "com.paypal.android.p2pmobile", "com.google.android.apps.walletnfcrel",
            "com.revolut.revolut", "com.wise.android", "com.binance.dev", "com.coinbase.android",
            "com.ubercab", "com.ubercab.eats"
    ));

    private BuddyGuard() {}

    public static void attachBubbleUi(ApprovalUi ui) {
        activeBubbleUi.set(ui);
        ApprovalRequest p = currentPending;
        if (ui != null && p != null) {
            MAIN.post(() -> ui.showApproval(p));
        }
    }

    public static void detachBubbleUi(ApprovalUi ui) {
        activeBubbleUi.compareAndSet(ui, null);
    }

    public static void attachActivityUi(ApprovalUi ui) {
        activeActivityUi.set(ui);
        ApprovalRequest p = currentPending;
        if (ui != null && p != null) {
            MAIN.post(() -> ui.showApproval(p));
        }
    }

    public static void detachActivityUi(ApprovalUi ui) {
        activeActivityUi.compareAndSet(ui, null);
    }

    public static ApprovalRequest getPending() {
        return currentPending;
    }

    public static boolean isHardLimitPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        String low = pkg.toLowerCase(Locale.US);
        if (HARD_LIMIT_PACKAGES.contains(low)) return true;
        return low.contains("bank") || low.contains("wallet") || low.contains("pay")
                || low.contains("finance") || low.contains("crypto") || low.contains("zaincash")
                || low.contains("qicard") || low.contains("fastpay") || low.contains("fib");
    }

    public static String getAppMode(Context c, String pkg) {
        if (c == null || pkg == null) return MODE_RISKY;
        SharedPreferences sp = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return sp.getString("pkg_" + pkg, MODE_RISKY);
    }

    public static void setAppMode(Context c, String pkg, String mode) {
        if (c == null || pkg == null) return;
        c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString("pkg_" + pkg, mode).apply();
    }

    public static boolean isGlobalStrict(Context c) {
        if (c == null) return false;
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean("global_strict", false);
    }

    public static void setGlobalStrict(Context c, boolean strict) {
        if (c == null) return;
        c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean("global_strict", strict).apply();
    }

    /** Hard block: NEVER type into password, OTP, CVV, or payment card fields. */
    public static boolean isSensitiveInput(boolean isPasswordNode, String label, String hint, String viewId) {
        if (isPasswordNode) return true;
        String combined = (label == null ? "" : label) + " "
                + (hint == null ? "" : hint) + " "
                + (viewId == null ? "" : viewId);
        return SENSITIVE_FIELD.matcher(combined).find();
    }

    /** Returns true if tapping this UI element requires user approval. */
    public static boolean isRiskyTap(Context c, String pkg, String label, String viewId) {
        if (isGlobalStrict(c)) return true;
        String mode = getAppMode(c, pkg);
        if (MODE_ALWAYS.equals(mode)) return true;
        boolean labelRisk = label != null && !label.trim().isEmpty() && RISKY_TEXT.matcher(label.trim()).find();
        boolean idRisk = viewId != null && !viewId.trim().isEmpty() && RISKY_VIEW_ID.matcher(viewId.trim()).find();
        if (MODE_TRUSTED.equals(mode)) {
            // Even in trusted apps, still ask for payment/purchase/delete/install actions
            if (label != null && label.toLowerCase(Locale.US).matches(".*(pay|buy|purchase|checkout|delete|uninstall|transfer|دفع|شراء|حذف).*")) {
                return true;
            }
            return false;
        }
        return labelRisk || idRisk || (isHardLimitPackage(pkg) && (labelRisk || idRisk));
    }

    /** Blocking call (must run on background thread!) waiting for Approve / Deny / Change. */
    public static Decision requestApproval(String title, String detail, String editableValue, String actionType) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return Decision.deny("Cannot block UI thread for approval");
        }
        String id = "appr_" + System.currentTimeMillis();
        ApprovalRequest req = new ApprovalRequest(id, title, detail, editableValue, actionType);
        currentPending = req;
        ApprovalUi bubble = activeBubbleUi.get();
        ApprovalUi act = activeActivityUi.get();
        if (bubble == null && act == null) {
            currentPending = null;
            return Decision.deny("No Heroes All approval UI is visible — open the app or bubble to approve.");
        }
        MAIN.post(() -> {
            if (bubble != null) bubble.showApproval(req);
            if (act != null) act.showApproval(req);
        });
        Decision d = req.await(180);
        currentPending = null;
        MAIN.post(() -> {
            ApprovalUi b2 = activeBubbleUi.get();
            ApprovalUi a2 = activeActivityUi.get();
            if (b2 != null) b2.clearApproval(id);
            if (a2 != null) a2.clearApproval(id);
        });
        return d;
    }

    public static void cancelPending(String reason) {
        ApprovalRequest p = currentPending;
        if (p != null) p.resolve(Decision.deny(reason == null ? "Stopped by user" : reason));
    }
}
