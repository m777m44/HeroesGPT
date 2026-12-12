package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * v28 — the Plugins menu: connect services, and for GitHub pick a repository to start a new
 * project in, open its files, or upgrade the project it already holds.
 */
public final class PluginsSheet {

    /** What the chat does with the user's GitHub choices. */
    public interface Host {
        /** A repository became the active project. {@code mode} is "new" or "upgrade". */
        void onRepoLinked(String repo, String mode, String summary);

        /** A file of the repository was opened for editing. */
        void onRepoFileOpened(String repo, String path, String content);
    }

    private static final int MAX_FILE_BYTES = 200_000;

    private PluginsSheet() { }

    /** Redraws the list that is open now, if any (set by {@link #show}). */
    private static volatile java.lang.ref.WeakReference<Runnable> openList;

    /** Called on the UI thread after a sign-in finished outside the sheet. */
    public static void refreshOpenList() {
        java.lang.ref.WeakReference<Runnable> ref = openList;
        Runnable r = ref == null ? null : ref.get();
        if (r != null) {
            try { r.run(); } catch (Throwable ignored) { }
        }
    }

    /** A green connection state, independent of the theme’s accent colour. */
    static final int CONNECTED_COLOR = 0xFF22C55E;

    /** Number of connected plugins, for the pill above the composer. */
    public static int connectedCount(Context c) {
        int n = 0;
        for (PluginCatalog.Plugin p : PluginCatalog.all()) if (OAuthClient.isConnected(c, p.id)) n++;
        return n;
    }

    /** System-prompt lines about connected plugins and the active repository; "" when none. */
    public static String contextHint(Context c) {
        try {
            StringBuilder names = new StringBuilder();
            for (PluginCatalog.Plugin p : PluginCatalog.all()) {
                if (!OAuthClient.isConnected(c, p.id)) continue;
                if (names.length() > 0) names.append(", ");
                names.append(p.name);
                String u = OAuthClient.user(c, p.id);
                if (!u.isEmpty() && !"connected".equals(u)) names.append(" (").append(u).append(')');
            }
            if (names.length() == 0) return "";
            StringBuilder sb = new StringBuilder("CONNECTED PLUGINS: ").append(names).append('.');
            // v30: how the connected services are used, and where a project can be published.
            List<String> targets = Deployer.connectedTargets(c);
            sb.append("\nThe app's agent can call these services' APIs with the user's sign-in (tools: services, "
                    + "service_api) — reading without a question, any change only after the user approves. Never ask "
                    + "the user for a token or key of a connected service, and never print one.");
            if (!targets.isEmpty()) {
                sb.append("\nDEPLOY TARGETS CONNECTED: ").append(targets).append(". When the user asks to publish or "
                        + "deploy, use one of these (tool: deploy, or the Deploy button in the project sheet). Vercel is "
                        + "not available in this app; do not suggest it.");
            }
            String repo = Stores.setting(c, "gh_repo");
            if (!repo.isEmpty() && OAuthClient.isConnected(c, "github")) {
                String mode = Stores.setting(c, "plg_repo_mode");
                sb.append("\nACTIVE GITHUB REPOSITORY: ").append(repo);
                if ("new".equals(mode)) {
                    sb.append(" (empty target for a new project: write complete files with their paths; "
                            + "they are committed to this repository).");
                } else if ("upgrade".equals(mode)) {
                    sb.append(" (existing project to upgrade: keep its structure and conventions, change only "
                            + "what is needed, and write every changed file in full with its real path).");
                } else {
                    sb.append('.');
                }
                String ctx = Stores.setting(c, "plg_repo_ctx");
                if (!ctx.isEmpty()) sb.append("\nREPOSITORY OVERVIEW:\n").append(ctx);
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    // ---- the list of plugins ----

    public static void show(final Activity act, final Host host, final Runnable onChanged) {
        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ThemeWrapper.panelPx(act, dp(act, 26), true));
        root.setPadding(dp(act, 16), dp(act, 10), dp(act, 16), dp(act, 14));

        final Runnable[] rebuild = new Runnable[1];
        final ScrollView[] currentScroll = new ScrollView[1];
        rebuild[0] = () -> {
            int oldScrollY = currentScroll[0] == null ? 0 : currentScroll[0].getScrollY();
            root.removeAllViews();
            int text = BuddyTheme.text(act);
            int dim = BuddyTheme.textDim(act);

            View handle = new View(act);
            handle.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(dim, 90), 0, dp(act, 99), 0));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(act, 42), dp(act, 4));
            hlp.gravity = Gravity.CENTER_HORIZONTAL;
            hlp.bottomMargin = dp(act, 10);
            root.addView(handle, hlp);

            TextView title = new TextView(act);
            title.setText(AppLocale.t(act, "Connections", "الاتصالات"));
            title.setTextColor(text);
            title.setTextSize(18f);
            title.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
            root.addView(title);
            TextView sub = new TextView(act);
            sub.setText(AppLocale.t(act,
                    "Manage saved connections. Access may expire or be revoked.",
                    "إدارة الاتصالات المحفوظة. قد تنتهي الصلاحية أو تُسحب."));
            sub.setTextColor(dim);
            sub.setTextSize(12f);
            sub.setPadding(0, dp(act, 2), 0, dp(act, 10));
            root.addView(sub);

            ScrollView scroll = new ScrollView(act);
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout list = new LinearLayout(act);
            list.setOrientation(LinearLayout.VERTICAL);
            List<PluginCatalog.Plugin> connectedPlugins = new ArrayList<>();
            List<PluginCatalog.Plugin> availablePlugins = new ArrayList<>();
            for (PluginCatalog.Plugin p : PluginCatalog.all()) {
                (OAuthClient.isConnected(act, p.id) ? connectedPlugins : availablePlugins).add(p);
            }
            for (boolean connected : new boolean[]{true, false}) {
                List<PluginCatalog.Plugin> group = connected ? connectedPlugins : availablePlugins;
                if (group.isEmpty()) continue;
                list.addView(label(act, connected
                        ? AppLocale.t(act, "CONNECTED", "متصل")
                        : AppLocale.t(act, "AVAILABLE", "متاح")));
                for (final PluginCatalog.Plugin p : group) {
                    list.addView(pluginRow(act, p, connected, () -> showPlugin(act, p, host, () -> {
                        rebuild[0].run();
                        if (onChanged != null) onChanged.run();
                    })));
                }
            }
            scroll.addView(list);
            currentScroll[0] = scroll;
            root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            if (oldScrollY > 0) scroll.post(() -> scroll.scrollTo(0, oldScrollY));
        };
        rebuild[0].run();
        // v30: a sign-in that ends in the browser tab redraws this list when the app is back.
        final Runnable redraw = () -> {
            if (act.isFinishing() || !dialog.isShowing()) return;
            rebuild[0].run();
            if (onChanged != null) onChanged.run();
        };
        openList = new java.lang.ref.WeakReference<>(redraw);
        dialog.setOnDismissListener(d -> {
            java.lang.ref.WeakReference<Runnable> cur = openList;
            if (cur != null && cur.get() == redraw) openList = null;
        });

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, act, 0.5f, 28);
            int h = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.78f);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, h);
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(R.style.ConnectionSheetAnimation);
        }
        dialog.show();
    }

    static View pluginRow(Context act, PluginCatalog.Plugin p, final Runnable onClick) {
        return pluginRow(act, p, OAuthClient.isConnected(act, p.id), onClick);
    }

    private static View pluginRow(Context act, PluginCatalog.Plugin p, boolean on, final Runnable onClick) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(act, 12), dp(act, 11), dp(act, 12), dp(act, 11));
        row.setBackground(Glass.chip(act, dp(act, 16), false));
        row.setMinimumHeight(dp(act, 56));

        TextView glyph = new TextView(act);
        glyph.setText(p.glyph);
        glyph.setTextSize(19f);
        glyph.setGravity(Gravity.CENTER);
        glyph.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(p.color, 46), BuddyTheme.withAlpha(p.color, 120),
                dp(act, 12), dp(act, 1)));
        row.addView(glyph, new LinearLayout.LayoutParams(dp(act, 38), dp(act, 38)));

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(act);
        name.setText(p.name);
        name.setTextColor(BuddyTheme.text(act));
        name.setTextSize(14.5f);
        name.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
        TextView status = new TextView(act);
        String user = OAuthClient.user(act, p.id);
        if (on) {
            String who = user.isEmpty() || "connected".equals(user) ? "" : " · " + user;
            String repo = "github".equals(p.id) ? Stores.setting(act, "gh_repo") : "";
            status.setText(AppLocale.t(act, "Connected", "متصل") + " ✅" + who + (repo.isEmpty() ? "" : " · " + repo));
            status.setTextColor(CONNECTED_COLOR);
        } else {
            status.setText(AppLocale.isArabic(act) ? p.descAr : p.descEn);
            status.setTextColor(BuddyTheme.textDim(act));
        }
        status.setTextSize(11.5f);
        status.setMaxLines(2);
        col.addView(name);
        col.addView(status);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.setMarginStart(dp(act, 12));
        row.addView(col, clp);

        // This is an action, not an optimistic toggle: authentication and disconnection
        // happen in the detail panel. The checked state changes only after storage changes.
        GlowSwitch action = new GlowSwitch(act);
        action.setOnColor(CONNECTED_COLOR);
        action.setChecked(on);
        action.setContentDescription(p.name + " · " + (on
                ? AppLocale.t(act, "Connected, manage connection", "متصل، إدارة الاتصال")
                : AppLocale.t(act, "Not connected, connect", "غير متصل، ربط")));
        action.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams actionLp = new LinearLayout.LayoutParams(dp(act, 52), dp(act, 48));
        actionLp.setMarginStart(dp(act, 6));
        row.addView(action, actionLp);

        row.setContentDescription(p.name + (on ? " · " + AppLocale.t(act, "Connected", "متصل") : ""));
        row.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(act, 8);
        row.setLayoutParams(lp);
        return row;
    }

    // ---- one plugin ----

    private static void showPlugin(final Activity act, final PluginCatalog.Plugin p, final Host host,
                                   final Runnable onChanged) {
        final boolean on = OAuthClient.isConnected(act, p.id);
        final LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] ref = new Dialog[1];
        final String dialogTitle = p.glyph + "  " + p.name;

        if (on) {
            String user = OAuthClient.user(act, p.id);
            box.addView(note(act, AppLocale.t(act, "Connected", "متصل")
                    + (user.isEmpty() || "connected".equals(user) ? "" : ": " + user)));
            if ("github".equals(p.id)) {
                String repo = Stores.setting(act, "gh_repo");
                box.addView(note(act, repo.isEmpty()
                        ? AppLocale.t(act, "No repository chosen yet.", "لم يُختر مستودع بعد.")
                        : AppLocale.t(act, "Active repository: ", "المستودع النشط: ") + repo));
                box.addView(button(act, AppLocale.t(act, "Choose a repository", "اختر مستودعًا"), true, v -> {
                    if (ref[0] != null) ref[0].dismiss();
                    showRepoPicker(act, host, onChanged);
                }));
            } else {
                box.addView(note(act, AppLocale.t(act,
                        "HEROES AGENTS use this token by themselves when a request needs " + p.name
                                + ": they call its API at " + PluginCatalog.apiBase(p.id)
                                + ". Reading needs no question; anything that creates, changes or deletes "
                                + "asks for your approval first.",
                        "يستخدم HEROES AGENTS هذا الرمز تلقائيًا عندما يحتاج الطلب إلى " + p.name
                                + ": يستدعون واجهته على " + PluginCatalog.apiBase(p.id)
                                + ". القراءة لا تحتاج سؤالًا؛ أي إنشاء أو تعديل أو حذف يطلب موافقتك أولًا.")));
                if (PluginCatalog.isDeployTarget(p.id)) {
                    box.addView(note(act, AppLocale.t(act,
                            "Deployment target: ask in the chat to publish the project to " + p.name + ".",
                            "وجهة نشر: اطلب في المحادثة نشر المشروع على " + p.name + ".")));
                }
            }
            ref[0] = panelDialog(act, dialogTitle, box, AppLocale.t(act, "Disconnect", "قطع الاتصال"), () -> {
                OAuthClient.disconnect(act, p.id);
                onChanged.run();
            }, null);
            return;
        }

        // --- v32: Google services: the phone's own account list, nothing to type ---
        if (PluginCatalog.isGoogle(p.id)) {
            box.addView(label(act, AppLocale.t(act, "GOOGLE ACCOUNT", "حساب Google")));
            box.addView(note(act, AppLocale.t(act,
                    "Choose one of the Google accounts on this phone and approve the access. "
                            + "There is nothing to type or paste in the app.",
                    "اختر أحد حسابات Google الموجودة على هذا الهاتف ثم وافق على الصلاحية. "
                            + "لا شيء تكتبه أو تلصقه داخل التطبيق.")));
            box.addView(note(act, AppLocale.isArabic(act) ? p.descAr : p.descEn));
            box.addView(note(act, AppLocale.t(act,
                    "1. Add your Google account to Android. 2. Tap below and approve the requested access. "
                            + "Google Play services and a registered Android OAuth client are required.",
                    "١. أضف حساب Google إلى Android. ٢. اضغط الزر ووافق على الصلاحيات المطلوبة. "
                            + "تحتاج العملية إلى خدمات Google Play وتسجيل عميل Android OAuth للتطبيق.")));
            box.addView(button(act, AppLocale.t(act, "Google account setup help ↗", "شرح إضافة حساب Google ↗"), false, v -> {
                if (!AuthBrowser.open(act, "https://support.google.com/android/answer/7664951"))
                    toast(act, AppLocale.t(act, "No browser available", "لا يوجد متصفح متاح"));
            }));
            box.addView(button(act, AppLocale.t(act, "Sign in with Google", "تسجيل الدخول عبر Google"), true, v -> {
                if (ref[0] != null) ref[0].dismiss();
                try {
                    GoogleSignInActivity.start(act, p.id);
                } catch (Throwable t) {
                    toast(act, errorText(act, t));
                }
            }));
            ref[0] = panelDialog(act, dialogTitle, box, null, null, null);
            return;
        }

        // --- OAuth sign-in ---
        if (p.oauth()) {
            box.addView(label(act, AppLocale.t(act, "SIGN IN WITH OAUTH 2.0", "تسجيل الدخول عبر OAuth 2.0")));
            box.addView(note(act, PluginCatalog.FLOW_DEVICE.equals(p.flow)
                    ? AppLocale.t(act,
                    "Needs the client ID of a GitHub OAuth app with \"Enable Device Flow\" ticked. "
                            + "HeroesGPT does not ship one: create it once on GitHub and paste its client ID here.",
                    "يحتاج Client ID لتطبيق GitHub OAuth مفعّل فيه خيار \"Enable Device Flow\". "
                            + "لا يحتوي HeroesGPT على واحد جاهز: أنشئه مرة واحدة في GitHub والصق الـ Client ID هنا.")
                    : AppLocale.t(act,
                    "Needs a client ID you registered with " + p.name + ", with this redirect URI:\n"
                            + PluginCatalog.redirectFor(p)
                            + "\nThe sign-in page opens in a secure browser tab (Chrome Custom Tab).",
                    "يحتاج Client ID سجّلته لدى " + p.name + " مع عنوان إعادة التوجيه التالي:\n"
                            + PluginCatalog.redirectFor(p)
                            + "\nتُفتح صفحة الدخول في تبويب متصفح آمن (Chrome Custom Tab).")));
            final EditText client = field(act, "Client ID", false);
            client.setText(OAuthClient.clientId(act, p.id));
            box.addView(client);
            final EditText secret = PluginCatalog.FLOW_PKCE.equals(p.flow)
                    ? field(act, AppLocale.t(act, "Client secret (only if the service requires it)",
                    "Client secret (فقط إن طلبته الخدمة)"), true) : null;
            if (secret != null) {
                secret.setText(OAuthClient.clientSecret(act, p.id));
                box.addView(secret);
            }
            box.addView(button(act, AppLocale.t(act, "Sign in with " + p.name, "سجّل الدخول عبر " + p.name), true, v -> {
                String id = client.getText().toString().trim();
                if (id.isEmpty()) {
                    toast(act, AppLocale.t(act, "Enter the client ID first.", "أدخل الـ Client ID أولًا."));
                    return;
                }
                OAuthClient.saveClient(act, p.id, id, secret == null ? "" : secret.getText().toString());
                if (ref[0] != null) ref[0].dismiss();
                if (PluginCatalog.FLOW_DEVICE.equals(p.flow)) {
                    startDeviceFlow(act, p, id, host, onChanged);
                } else {
                    // v30: the sign-in page opens in a Chrome Custom Tab, never in a WebView.
                    String authUrl = OAuthClient.beginPkce(act, p, id);
                    if (!AuthLinks.isSecureAuthAddress(authUrl) || !AuthBrowser.open(act, authUrl)) {
                        toast(act, AppLocale.t(act, "No browser found.", "لا يوجد متصفح."));
                    }
                }
            }));
            box.addView(link(act, AppLocale.t(act, "Where do I create a client ID?", "أين أنشئ Client ID؟"),
                    p.clientHelpUrl));
        }

        // --- access token ---
        box.addView(label(act, p.oauth()
                ? AppLocale.t(act, "OR PASTE AN ACCESS TOKEN", "أو الصق رمز وصول (Token)")
                : AppLocale.t(act, "PASTE AN ACCESS TOKEN", "الصق رمز وصول (Token)")));
        if (PluginCatalog.keyOnly(p.id)) {
            box.addView(note(act, AppLocale.t(act,
                    p.name + " has no sign-in page for third-party apps, so it is connected with an API key "
                            + "you create on its own page. The page opens in a secure browser tab.",
                    p.name + " لا يوفّر صفحة دخول لتطبيقات الطرف الثالث، لذلك يُربط بمفتاح API "
                            + "تنشئه في صفحته. تُفتح الصفحة في تبويب متصفح آمن.")));
            if ("railway".equals(p.id)) {
                box.addView(note(act, AppLocale.t(act,
                        "Create an account token: on Railway's token page leave the workspace choice empty. "
                                + "Railway must also be allowed to read your GitHub repositories (its GitHub app), "
                                + "because it builds from a repository.",
                        "أنشئ رمز حساب (Account token): في صفحة الرموز لدى Railway اترك خانة مساحة العمل فارغة. "
                                + "ويجب السماح لـ Railway بقراءة مستودعاتك على GitHub (تطبيق Railway على GitHub) لأنه يبني من مستودع.")));
            }
        } else if (!p.oauth()) {
            box.addView(note(act, AppLocale.t(act,
                    p.name + " accepts only https redirect addresses, which a phone app cannot receive, "
                            + "so this service is connected with a token you create on its own page.",
                    p.name + " يقبل عناوين إعادة توجيه https فقط، وتطبيق الهاتف لا يستطيع استقبالها، "
                            + "لذلك تُربط هذه الخدمة برمز تنشئه في صفحتها.")));
        }
        final EditText token = field(act, AppLocale.t(act, "Access token", "رمز الوصول"), true);
        box.addView(token);
        box.addView(button(act, AppLocale.t(act, "Connect with this token", "اربط بهذا الرمز"), !p.oauth(), v -> {
            final String t = token.getText().toString().trim();
            if (t.isEmpty()) {
                toast(act, AppLocale.t(act, "Paste the token first.", "الصق الرمز أولًا."));
                return;
            }
            v.setEnabled(false);
            new Thread(() -> {
                String user = "";
                String error = null;
                try {
                    user = OAuthClient.verify(p, t);
                } catch (Exception e) {
                    error = errorText(act, e);
                }
                final String fUser = user;
                final String fError = error;
                act.runOnUiThread(() -> {
                    if (act.isFinishing()) return;
                    v.setEnabled(true);
                    if (fError != null) {
                        toast(act, fError);
                        return;
                    }
                    OAuthClient.saveToken(act, p.id, t, fUser, "");
                    toast(act, p.verify.isEmpty()
                            ? AppLocale.t(act, "Saved. This service has no check call, so the token was not verified.",
                            "تم الحفظ. لا يوجد فحص لهذه الخدمة، لذلك لم يُتحقق من الرمز.")
                            : AppLocale.t(act, "Connected as ", "تم الربط باسم ") + fUser);
                    if (ref[0] != null) ref[0].dismiss();
                    onChanged.run();
                    if ("github".equals(p.id)) showRepoPicker(act, host, onChanged);
                });
            }, "plugin-verify").start();
        }));
        box.addView(link(act, AppLocale.t(act, "Create a token on " + p.name, "أنشئ رمزًا في " + p.name),
                p.tokenHelpUrl));

        ref[0] = panelDialog(act, dialogTitle, box, null, null, null);
    }

    // ---- GitHub device flow ----

    private static void startDeviceFlow(final Activity act, final PluginCatalog.Plugin p, final String clientId,
                                        final Host host, final Runnable onChanged) {
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        final TextView info = note(act, AppLocale.t(act, "Asking GitHub for a code…", "جارٍ طلب الرمز من GitHub…"));
        box.addView(info);
        final TextView code = new TextView(act);
        code.setTextSize(30f);
        code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        code.setTextColor(BuddyTheme.accent(act));
        code.setGravity(Gravity.CENTER);
        code.setLetterSpacing(0.12f);
        code.setPadding(0, dp(act, 10), 0, dp(act, 10));
        code.setTextIsSelectable(true);
        box.addView(code);
        final TextView open = button(act, AppLocale.t(act, "Copy the code and open GitHub", "انسخ الرمز وافتح GitHub"),
                true, null);
        open.setVisibility(View.GONE);
        box.addView(open);

        final Dialog dialog = panelDialog(act,
                AppLocale.t(act, "Sign in with GitHub", "تسجيل الدخول عبر GitHub"), box, null, null,
                () -> cancelled.set(true));

        new Thread(() -> {
            try {
                final JSONObject start = OAuthClient.deviceStart(p, clientId);
                final String userCode = start.optString("user_code");
                final String verifyUrl = start.optString("verification_uri", "https://github.com/login/device");
                final int[] interval = {Math.max(5, start.optInt("interval", 5))};
                long deadline = System.currentTimeMillis() + Math.max(60, start.optInt("expires_in", 900)) * 1000L;
                act.runOnUiThread(() -> {
                    if (cancelled.get() || act.isFinishing()) return;
                    code.setText(userCode);
                    info.setText(AppLocale.t(act,
                            "Enter this code on GitHub, then come back. This window closes by itself.",
                            "أدخل هذا الرمز في GitHub ثم عُد. تُغلق هذه النافذة تلقائيًا."));
                    open.setVisibility(View.VISIBLE);
                    open.setOnClickListener(v -> {
                        try {
                            ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("code", userCode));
                            if (!AuthBrowser.open(act, verifyUrl)) {
                                toast(act, AppLocale.t(act, "No browser found.", "لا يوجد متصفح."));
                            }
                        } catch (Throwable t) {
                            toast(act, AppLocale.t(act, "No browser found.", "لا يوجد متصفح."));
                        }
                    });
                });
                String token = null;
                while (!cancelled.get() && token == null && System.currentTimeMillis() < deadline) {
                    Thread.sleep(interval[0] * 1000L);
                    if (cancelled.get()) return;
                    token = OAuthClient.devicePoll(p, clientId, start.optString("device_code"), interval);
                }
                if (cancelled.get()) return;
                if (token == null) throw new OAuthClient.AuthException("The code expired. Start again.");
                String login;
                try {
                    login = OAuthClient.verify(p, token);
                } catch (Exception e) {
                    login = "connected";
                }
                final String fToken = token;
                final String fLogin = login;
                act.runOnUiThread(() -> {
                    if (act.isFinishing()) return;
                    OAuthClient.saveToken(act, p.id, fToken, fLogin, "");
                    toast(act, AppLocale.t(act, "Connected as ", "تم الربط باسم ") + fLogin);
                    cancelled.set(true);
                    try { dialog.dismiss(); } catch (Throwable ignored) { }
                    onChanged.run();
                    showRepoPicker(act, host, onChanged);
                });
            } catch (final Exception e) {
                if (cancelled.get()) return;
                act.runOnUiThread(() -> {
                    if (act.isFinishing()) return;
                    info.setText(errorText(act, e));
                    info.setTextColor(GlowSwitch.OFF_COLOR);
                    open.setVisibility(View.GONE);
                });
            }
        }, "github-device-flow").start();
    }

    // ---- GitHub: repositories ----

    /** Lists the user's repositories; a tap offers what to do with the chosen one. */
    public static void showRepoPicker(final Activity act, final Host host, final Runnable onChanged) {
        final String token = OAuthClient.token(act, "github");
        if (token.isEmpty()) {
            toast(act, AppLocale.t(act, "Connect GitHub first.", "اربط GitHub أولًا."));
            return;
        }
        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ThemeWrapper.panelPx(act, dp(act, 26), true));
        root.setPadding(dp(act, 16), dp(act, 14), dp(act, 16), dp(act, 12));

        TextView title = new TextView(act);
        title.setText(AppLocale.t(act, "Your repositories", "مستودعاتك"));
        title.setTextColor(BuddyTheme.text(act));
        title.setTextSize(17f);
        title.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
        root.addView(title);
        final TextView status = note(act, AppLocale.t(act, "Loading…", "جارٍ التحميل…"));
        root.addView(status);

        final EditText search = field(act, AppLocale.t(act, "Search repositories", "ابحث في المستودعات"), false);
        root.addView(search);

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final List<Github.Repo> all = new ArrayList<>();
        final Runnable fill = () -> {
            list.removeAllViews();
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            int shown = 0;
            for (final Github.Repo r : all) {
                if (r == null || r.fullName == null) continue;
                if (!q.isEmpty() && !r.fullName.toLowerCase(Locale.ROOT).contains(q)) continue;
                if (shown >= 120) break;
                shown++;
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10));
                row.setBackground(Glass.chip(act, dp(act, 14), r.fullName.equals(Stores.setting(act, "gh_repo"))));
                TextView name = new TextView(act);
                name.setText((r.isPrivate ? "🔒 " : "📦 ") + r.fullName);
                name.setTextColor(BuddyTheme.text(act));
                name.setTextSize(14f);
                name.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
                row.addView(name);
                if (r.description != null && !r.description.trim().isEmpty()) {
                    TextView desc = new TextView(act);
                    desc.setText(r.description.trim());
                    desc.setTextColor(BuddyTheme.textDim(act));
                    desc.setTextSize(11.5f);
                    desc.setMaxLines(2);
                    row.addView(desc);
                }
                row.setOnClickListener(v -> showRepoActions(act, r.fullName, host, () -> {
                    try { dialog.dismiss(); } catch (Throwable ignored) { }
                    if (onChanged != null) onChanged.run();
                }));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(act, 6);
                list.addView(row, lp);
            }
            if (!all.isEmpty()) {
                status.setText(AppLocale.isArabic(act)
                        ? (all.size() + " مستودع" + (shown < all.size() ? " · المعروض " + shown : ""))
                        : (all.size() + " repositories" + (shown < all.size() ? " · showing " + shown : "")));
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { fill.run(); }
        });

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, act, 0.5f, 28);
            int h = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.82f);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, h);
            w.setGravity(Gravity.BOTTOM);
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();

        new Thread(() -> {
            try {
                final List<Github.Repo> repos = Github.myReposAll(token);
                act.runOnUiThread(() -> {
                    if (act.isFinishing() || !dialog.isShowing()) return;
                    all.clear();
                    if (repos != null) all.addAll(repos);
                    if (all.isEmpty()) {
                        status.setText(AppLocale.t(act, "This account has no repositories.",
                                "لا توجد مستودعات في هذا الحساب."));
                    }
                    fill.run();
                });
            } catch (final Exception e) {
                act.runOnUiThread(() -> {
                    if (act.isFinishing() || !dialog.isShowing()) return;
                    status.setText(AppLocale.t(act, "Could not load repositories: ", "تعذّر تحميل المستودعات: ")
                            + errorText(act, e));
                    status.setTextColor(GlowSwitch.OFF_COLOR);
                });
            }
        }, "github-repos").start();
    }

    private static void showRepoActions(final Activity act, final String repo, final Host host, final Runnable done) {
        final LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(act, 6), 0, 0);
        final Dialog[] holder = new Dialog[1];
        final boolean editing = repo.equals(Stores.setting(act, "gh_repo"))
                && "upgrade".equals(Stores.setting(act, "plg_repo_mode"));

        box.addView(optionCard(act, "⬆️",
                AppLocale.t(act, "Upgrade the project it holds", "طوّر المشروع الموجود فيه"),
                AppLocale.t(act, "Write what you want in the chat: the agent reads the files, edits them and commits.",
                        "اكتب طلبك في المحادثة: يقرأ الوكيل الملفات ويعدّلها ويحفظها (commit) مباشرة."),
                v -> {
                    dismiss(holder[0]);
                    linkForUpgrade(act, repo, host, done);
                }));
        box.addView(optionCard(act, "📂",
                AppLocale.t(act, "Open and edit its files", "افتح ملفاته وعدّلها"),
                AppLocale.t(act, "Browse the folders and open a file in the editor.",
                        "تصفّح المجلدات وافتح أي ملف في المحرّر."),
                v -> {
                    dismiss(holder[0]);
                    Stores.setSetting(act, "gh_repo", repo);
                    if (Stores.setting(act, "plg_repo_mode").isEmpty()) {
                        Stores.setSetting(act, "plg_repo_mode", "upgrade");
                    }
                    done.run();
                    showFileBrowser(act, repo, "", host);
                }));
        box.addView(optionCard(act, "🚀",
                AppLocale.t(act, "Start a new project in it", "ابدأ مشروعًا جديدًا فيه"),
                AppLocale.t(act, "Use this repository as the home of a project built from scratch.",
                        "اجعل هذا المستودع وجهة مشروع يُبنى من الصفر."),
                v -> {
                    dismiss(holder[0]);
                    Stores.setSetting(act, "gh_repo", repo);
                    Stores.setSetting(act, "plg_repo_mode", "new");
                    Stores.setSetting(act, "plg_repo_ctx", "");
                    done.run();
                    if (host != null) host.onRepoLinked(repo, "new", "");
                }));
        if (editing) {
            box.addView(optionCard(act, "⏏️",
                    AppLocale.t(act, "Stop editing this repository", "أوقف تعديل هذا المستودع"),
                    AppLocale.t(act, "Chat messages will no longer change it.", "لن تغيّر رسائل المحادثة المستودع بعد الآن."),
                    v -> {
                        dismiss(holder[0]);
                        Stores.setSetting(act, "plg_repo_mode", "");
                        Stores.setSetting(act, "plg_repo_ctx", "");
                        done.run();
                        toast(act, AppLocale.t(act, "Repository editing is off.", "تم إيقاف تعديل المستودع."));
                    }));
        }
        holder[0] = panelDialog(act, repo, box, null, null, null);
        // The cards arrive one after another.
        for (int i = 0; i < box.getChildCount(); i++) {
            View card = box.getChildAt(i);
            card.setAlpha(0f);
            card.setTranslationY(dp(act, 14));
            card.animate().alpha(1f).translationY(0f).setStartDelay(60 + i * 45L)
                    .setDuration(BuddyTheme.animMs(act, 220))
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
        }
    }

    /** Debug builds (emulator smoke): the repository sheet without a GitHub account. */
    static void demoRepoActions(Activity act) {
        showRepoActions(act, "demo/heroes-smart-calculator", null, () -> { });
    }

    private static void dismiss(Dialog d) {
        try { if (d != null && d.isShowing()) d.dismiss(); } catch (Throwable ignored) { }
    }

    /** A large tappable card: emoji, title and one line of explanation. */
    private static View optionCard(Activity act, String emoji, String title, String subtitle, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(act, 14), dp(act, 13), dp(act, 14), dp(act, 13));
        row.setMinimumHeight(dp(act, 64));
        row.setBackground(Glass.chip(act, dp(act, 18), false));

        TextView icon = new TextView(act);
        icon.setText(emoji);
        icon.setTextSize(22f);
        icon.setGravity(Gravity.CENTER);
        int accent = BuddyTheme.accent(act);
        icon.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(accent, 0x26), BuddyTheme.withAlpha(accent, 0x66),
                dp(act, 14), dp(act, 1)));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(act, 44), dp(act, 44));
        ilp.setMarginEnd(dp(act, 12));
        row.addView(icon, ilp);

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(act);
        t.setText(title);
        t.setTextColor(BuddyTheme.text(act));
        t.setTextSize(15f);
        t.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
        col.addView(t);
        TextView sub = new TextView(act);
        sub.setText(subtitle);
        sub.setTextColor(BuddyTheme.textDim(act));
        sub.setTextSize(12.5f);
        sub.setPadding(0, dp(act, 2), 0, 0);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(click);
        BuddyTheme.attachInteractive(row, 0.97f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(act, 10);
        row.setLayoutParams(lp);
        return row;
    }

    /** A short reason a GitHub call failed, never the raw response. */
    static String errorText(Context c, Throwable e) {
        boolean ar = AppLocale.isArabic(c);
        if (e instanceof org.json.JSONException) {
            return ar ? "ردّ غير متوقع من GitHub. حاول مجددًا." : "Unexpected response from GitHub. Try again.";
        }
        if (e instanceof java.io.IOException && !(e instanceof java.io.FileNotFoundException)) {
            return ar ? "تعذّر الاتصال بـ GitHub. تحقّق من الإنترنت ثم حاول مجددًا."
                    : "Could not reach GitHub. Check the connection and try again.";
        }
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        m = m.replace('\n', ' ').trim();
        // A message that carries a response body is cut at the body.
        int brace = Math.min(m.indexOf('{') < 0 ? m.length() : m.indexOf('{'), m.indexOf('[') < 0 ? m.length() : m.indexOf('['));
        if (brace > 12) m = m.substring(0, brace).trim();
        else if (brace <= 12 && brace < m.length()) {
            m = ar ? "ردّ غير متوقع من GitHub. حاول مجددًا." : "Unexpected response from GitHub. Try again.";
        }
        return m.length() > 160 ? m.substring(0, 160) + "…" : m;
    }

    /** Reads the top of the repository so the assistant knows what it is upgrading. */
    private static void linkForUpgrade(final Activity act, final String repo, final Host host, final Runnable done) {
        final String token = OAuthClient.token(act, "github");
        toast(act, AppLocale.t(act, "Reading the repository…", "جارٍ قراءة المستودع…"));
        new Thread(() -> {
            final StringBuilder overview = new StringBuilder();
            String error = null;
            try {
                // One call for the whole tree, however many files the project has.
                Github.Tree tree = Github.tree(token, repo, null);
                java.util.Map<String, Long> sizes = new java.util.LinkedHashMap<>();
                String readme = null;
                for (Github.GFile f : tree.files) {
                    if ("dir".equals(f.type) || f.path == null) continue;
                    sizes.put(f.path, f.size);
                    if (readme == null && !f.path.contains("/")
                            && f.path.toLowerCase(Locale.ROOT).startsWith("readme")) readme = f.path;
                }
                overview.append("Branch ").append(tree.branch).append(" · ").append(sizes.size()).append(" files")
                        .append(tree.truncated ? " (listing cut by GitHub)" : "").append('\n')
                        .append(RepoEdits.compactTree(sizes, "", 2000));
                if (readme != null) {
                    try {
                        String text = Github.fileContent(token, repo, readme);
                        if (text != null && !text.trim().isEmpty()) {
                            overview.append("\nREADME (start):\n")
                                    .append(text.length() > 1200 ? text.substring(0, 1200) + "…" : text);
                        }
                    } catch (Exception ignored) { }
                }
            } catch (Exception e) {
                error = errorText(act, e);
            }
            final String fError = error;
            act.runOnUiThread(() -> {
                if (act.isFinishing()) return;
                if (fError != null) {
                    toast(act, AppLocale.t(act, "Could not read the repository: ", "تعذّرت قراءة المستودع: ") + fError);
                    return;
                }
                String text = overview.toString();
                if (text.length() > 3600) text = text.substring(0, 3600) + "…";
                Stores.setSetting(act, "gh_repo", repo);
                Stores.setSetting(act, "plg_repo_mode", "upgrade");
                Stores.setSetting(act, "plg_repo_ctx", text);
                done.run();
                if (host != null) host.onRepoLinked(repo, "upgrade", text);
            });
        }, "github-overview").start();
    }

    private static void sortFiles(List<Github.GFile> files) {
        if (files == null) return;
        Collections.sort(files, (a, b) -> {
            boolean da = "dir".equals(a.type), db = "dir".equals(b.type);
            if (da != db) return da ? -1 : 1;
            return String.valueOf(a.name).compareToIgnoreCase(String.valueOf(b.name));
        });
    }

    // ---- GitHub: files ----

    private static void showFileBrowser(final Activity act, final String repo, final String startPath, final Host host) {
        final String token = OAuthClient.token(act, "github");
        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ThemeWrapper.panelPx(act, dp(act, 26), true));
        root.setPadding(dp(act, 16), dp(act, 14), dp(act, 16), dp(act, 12));

        TextView title = new TextView(act);
        title.setText(repo);
        title.setTextColor(BuddyTheme.text(act));
        title.setTextSize(16f);
        title.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
        title.setSingleLine(true);
        root.addView(title);
        final TextView pathTv = note(act, "/");
        pathTv.setTypeface(Typeface.MONOSPACE);
        root.addView(pathTv);

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final String[] current = {startPath == null ? "" : startPath};
        final int[] generation = {0};
        final Runnable[] load = new Runnable[1];
        load[0] = () -> {
            final int gen = ++generation[0];
            final String path = current[0];
            pathTv.setText("/" + path);
            pathTv.setTextColor(BuddyTheme.textDim(act));
            list.removeAllViews();
            list.addView(note(act, AppLocale.t(act, "Loading…", "جارٍ التحميل…")));
            new Thread(() -> {
                List<Github.GFile> files = null;
                String error = null;
                try {
                    files = Github.listPath(token, repo, path);
                    sortFiles(files);
                } catch (Exception e) {
                    error = errorText(act, e);
                }
                final List<Github.GFile> fFiles = files;
                final String fError = error;
                act.runOnUiThread(() -> {
                    if (act.isFinishing() || !dialog.isShowing() || gen != generation[0]) return;
                    list.removeAllViews();
                    if (!path.isEmpty()) {
                        list.addView(fileRow(act, "⬆  ..", "", v -> {
                            int cut = current[0].lastIndexOf('/');
                            current[0] = cut < 0 ? "" : current[0].substring(0, cut);
                            load[0].run();
                        }));
                    }
                    if (fError != null) {
                        TextView err = note(act, fError);
                        err.setTextColor(GlowSwitch.OFF_COLOR);
                        list.addView(err);
                        return;
                    }
                    if (fFiles == null || fFiles.isEmpty()) {
                        list.addView(note(act, AppLocale.t(act, "This folder is empty.", "هذا المجلد فارغ.")));
                        return;
                    }
                    for (final Github.GFile f : fFiles) {
                        final boolean dir = "dir".equals(f.type);
                        String size = dir ? "" : (f.size >= 1024 ? (f.size / 1024) + " KB" : f.size + " B");
                        list.addView(fileRow(act, (dir ? "📁  " : "📄  ") + f.name, size, v -> {
                            if (dir) {
                                current[0] = f.path;
                                load[0].run();
                            } else if (f.size > MAX_FILE_BYTES) {
                                toast(act, AppLocale.t(act, "This file is too large to open in the chat.",
                                        "هذا الملف أكبر من أن يُفتح في المحادثة."));
                            } else {
                                openFile(act, repo, f.path, host, dialog);
                            }
                        }));
                    }
                });
            }, "github-list").start();
        };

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
        load[0].run();
    }

    private static void openFile(final Activity act, final String repo, final String path, final Host host,
                                 final Dialog browser) {
        final String token = OAuthClient.token(act, "github");
        toast(act, AppLocale.t(act, "Opening ", "جارٍ فتح ") + path);
        new Thread(() -> {
            String content = null;
            String error = null;
            try {
                content = Github.fileContent(token, repo, path);
            } catch (Exception e) {
                error = errorText(act, e);
            }
            final String fContent = content;
            final String fError = error;
            act.runOnUiThread(() -> {
                if (act.isFinishing()) return;
                if (fError != null || fContent == null) {
                    toast(act, AppLocale.t(act, "Could not open the file: ", "تعذّر فتح الملف: ")
                            + (fError == null ? "empty" : fError));
                    return;
                }
                try { browser.dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.onRepoFileOpened(repo, path, fContent);
            });
        }, "github-file").start();
    }

    // ---- small view helpers ----

    /**
     * A centred glass dialog with a title, scrolling content and a Close button.
     *
     * @param leftLabel  optional second button (for example "Disconnect"); it also closes the dialog
     * @param onDismiss  optional, run when the dialog goes away for any reason
     */
    private static Dialog panelDialog(Activity act, String title, View content, String leftLabel,
                                      final Runnable leftAction, final Runnable onDismiss) {
        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ThemeWrapper.panelPx(act, dp(act, 24), false));
        root.setPadding(dp(act, 20), dp(act, 18), dp(act, 20), dp(act, 14));

        TextView t = new TextView(act);
        t.setText(title);
        t.setTextColor(BuddyTheme.text(act));
        t.setTextSize(17f);
        t.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
        root.addView(t);

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout buttons = new LinearLayout(act);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        if (leftLabel != null) {
            TextView left = button(act, leftLabel, false, v -> {
                dialog.dismiss();
                if (leftAction != null) leftAction.run();
            });
            left.setTextColor(GlowSwitch.OFF_COLOR);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            llp.topMargin = dp(act, 10);
            llp.setMarginEnd(dp(act, 8));
            buttons.addView(left, llp);
        }
        TextView close = button(act, AppLocale.t(act, "Close", "إغلاق"), false, v -> dialog.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.topMargin = dp(act, 10);
        buttons.addView(close, clp);
        root.addView(buttons);

        if (onDismiss != null) dialog.setOnDismissListener(d -> onDismiss.run());
        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, act, 0.55f, 28);
            android.util.DisplayMetrics dm = act.getResources().getDisplayMetrics();
            // Height wraps the content; the scrolling part shrinks when the screen is too short.
            w.setLayout((int) (dm.widthPixels * 0.92f), ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setWindowAnimations(R.style.ConnectionPanelAnimation);
        }
        dialog.show();
        return dialog;
    }

    private static View fileRow(Activity act, String name, String size, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(act, 12), dp(act, 11), dp(act, 12), dp(act, 11));
        row.setMinimumHeight(dp(act, 46));
        row.setBackground(Glass.chip(act, dp(act, 12), false));
        TextView n = new TextView(act);
        n.setText(name);
        n.setTextColor(BuddyTheme.text(act));
        n.setTextSize(13.5f);
        n.setSingleLine(true);
        row.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (size != null && !size.isEmpty()) {
            TextView s = new TextView(act);
            s.setText(size);
            s.setTextColor(BuddyTheme.textFaint(act));
            s.setTextSize(11f);
            row.addView(s);
        }
        row.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(act, 5);
        row.setLayoutParams(lp);
        return row;
    }

    private static TextView note(Activity act, String text) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(BuddyTheme.textDim(act));
        tv.setTextSize(12.5f);
        tv.setLineSpacing(dp(act, 2), 1f);
        tv.setPadding(0, dp(act, 4), 0, dp(act, 8));
        return tv;
    }

    private static TextView label(Activity act, String text) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(BuddyTheme.accent(act));
        tv.setTextSize(10.5f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setPadding(0, dp(act, 12), 0, dp(act, 2));
        return tv;
    }

    private static EditText field(Activity act, String hint, boolean secret) {
        EditText e = new EditText(act);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextSize(13.5f);
        e.setTextColor(BuddyTheme.text(act));
        e.setHintTextColor(BuddyTheme.textFaint(act));
        e.setInputType(secret
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setBackground(Glass.chip(act, dp(act, 12), false));
        e.setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(act, 6);
        e.setLayoutParams(lp);
        return e;
    }

    private static TextView button(Activity act, String text, boolean primary, View.OnClickListener click) {
        TextView b = new TextView(act);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(13.5f);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(primary ? Color.WHITE : BuddyTheme.text(act));
        b.setMinHeight(dp(act, 44));
        b.setPadding(dp(act, 14), dp(act, 10), dp(act, 14), dp(act, 10));
        b.setBackground(primary
                ? BuddyTheme.gradientRound(BuddyTheme.accent(act), BuddyTheme.accent2(act), 0, dp(act, 14), 0)
                : Glass.chip(act, dp(act, 14), false));
        if (click != null) b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(act, 10);
        b.setLayoutParams(lp);
        return b;
    }

    private static TextView link(final Activity act, String text, final String url) {
        TextView tv = new TextView(act);
        tv.setText(text + " ↗");
        tv.setTextColor(BuddyTheme.accent(act));
        tv.setTextSize(12.5f);
        tv.setPadding(0, dp(act, 10), 0, dp(act, 6));
        tv.setMinHeight(dp(act, 40));
        tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.setOnClickListener(v -> {
            if (!AuthBrowser.open(act, url)) {
                toast(act, AppLocale.t(act, "No browser found.", "لا يوجد متصفح."));
            }
        });
        return tv;
    }

    private static void toast(Activity act, String msg) {
        Toast.makeText(act, msg, Toast.LENGTH_LONG).show();
    }

    private static int dp(Context c, float v) {
        return BuddyTheme.dp(c, v);
    }
}
