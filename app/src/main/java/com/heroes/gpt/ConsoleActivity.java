package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HEROESGPT — واجهة موحّدة بتصميم مرجعي داكن.
 * محادثة + برمجة + بناء تطبيقات + فريق داخلي، مع درج جانبي
 * ونوافذ المرفقات والنماذج والأدوات والملفات.
 */
public class ConsoleActivity extends Activity implements BuddyGuard.ApprovalUi {

    private static final int CTX_STEP_BUDGET = 3500;
    private static final int CTX_TOTAL_BUDGET = 14000;
    private static final int LIVE_TAIL = 2500;

    private static final int REQ_CAMERA = 71;
    private static final int REQ_PHOTOS = 72;
    private static final int REQ_FILES = 73;
    private static final int REQ_FOLDER = 74;
    private static final int REQ_VOICE = 75;

    private static final Pattern FILE_PATTERN = Pattern.compile(
            "(?i)\\b([A-Za-z0-9_\\- ]{1,48}\\.(?:txt|md|java|kt|py|js|ts|html|css|xml|json|cpp|c|sh|gradle))\\b");

    private static final String[] SKILL_NAMES = {
            "accessibility", "agent-architecture", "agent-benchmarks",
            "agent-capability-discovery", "agent-context", "agent-evals",
            "agent-events", "agent-execution", "agent-fallback",
            "agent-human-loop", "agent-loop", "agent-memory",
            "agent-multimodal", "agent-observability", "agent-planning",
            "agent-resume", "agent-routing", "agent-safety",
            "agent-skills", "agent-streaming", "agent-task-write",
            "browser-auth", "browser-automation", "browser-debug",
            "browser-dom", "browser-downloads", "browser-forms",
            "browser-js", "browser-network", "browser-research",
            "browser-screenshots", "software-development", "web-development"
    };

    private static final String[] SKILL_DESCS = {
            "Apply WCAG-oriented semantics and keyboard accessibility.",
            "AI agent architecture. Use when the task involves agents.",
            "Agent benchmarking. Use when measuring agent quality.",
            "Discover tools and capabilities available to an agent.",
            "Context engineering. Use when the task needs context design.",
            "Agent evaluation. Use when the task involves evals.",
            "Agent event protocol. Use for structured agent events.",
            "Agent execution patterns and safe task completion.",
            "Fallback strategies for resilient agent workflows.",
            "Human-in-the-loop approval and collaboration patterns.",
            "Agent loop design and iterative execution.",
            "Memory architecture for short and long-term agent state.",
            "Multimodal prompts, images and cross-modal reasoning.",
            "Observability, traces and debugging for agent runs.",
            "Planning and decomposing complex tasks.",
            "Resume long-running agent work safely.",
            "Route work between models and specialized agents.",
            "Safety controls, guardrails and policy checks.",
            "Build and use reusable agent skills.",
            "Stream responses and tool events to the interface.",
            "Task writing and clear agent instructions.",
            "Browser authentication workflows.",
            "Operate a real browser when available.",
            "Diagnose browser automation failures.",
            "DOM inspection and element reasoning.",
            "Browser downloads and file handling.",
            "Browser form automation.",
            "Browser JavaScript execution.",
            "Browser network debugging.",
            "Browser research workflows.",
            "Browser screenshot inspection.",
            "Software development and complete code delivery.",
            "Web development, UI implementation and testing."
    };

    private final List<String[]> messages = new ArrayList<>(); // {role: user|ai, text}
    private final Set<Integer> expandedThoughts = new HashSet<>();
    private final Set<String> selectedSkills = new LinkedHashSet<>();
    private final List<String> workspaceFiles = new ArrayList<>();
    private final Map<String, String> workspaceContents = new HashMap<>();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private ConsoleAdapter adapter;
    private Hero agent;
    private boolean busy = false;
    private boolean chatStarted = false;
    private boolean drawerOpen = false;
    private boolean webEnabled = false;
    private String lastUserText = null;
    private boolean lastWasTeam = false;
    private final List<Attachment> pendingAttachments = new ArrayList<>();
    private String currentChatId = null;
    private String section = "chat";
    private View sidebar;
    private View scrim;
    private Dialog activeSheet;
    private String teamMode = HeroesAllAgent.TEAM_SOLO;
    private String currentApprovalId = null;
    private final StringBuilder teamPanelLog = new StringBuilder();
    private final StringBuilder activeStepsLog = new StringBuilder();
    private android.speech.tts.TextToSpeech tts;
    private final java.util.concurrent.ExecutorService buddyPool =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashCatcher.install(this);
        BuddyTheme.applyWindowBars(this);
        try {
            setContentView(R.layout.activity_console);
            setup();
            handleIncoming(getIntent());
            CrashCatcher.reportIfCrashed(this);
        } catch (Throwable t) {
            CrashCatcher.showErrorScreen(this, t);
            return;
        }
        BuddyGuard.attachActivityUi(this);
        BuddyMcpServer.ensureStarted(this);
        buddyPool.execute(() -> BuddyEnvManager.extractBundledScripts(this));
        KeyVault.autoRestoreIfEmpty(this);
        Stores.ensureRecommendedFreeProviders(this);
        NexusCatalog.ensureCoreProviders(this);
        KeyConfig.refreshFromGithubAsync(this);
        checkForInternalUpdate();
        showVersionNotesOnce();
    }

    private void checkForInternalUpdate() {
        new Thread(() -> {
            try {
                Updater.Info info = Updater.check();
                if (!Updater.isNewer(this, info)) return;
                ui.post(() -> {
                    if (isFinishing()) return;
                    new AlertDialog.Builder(this)
                            .setTitle("Internal update · v" + info.versionName)
                            .setMessage(info.notes == null || info.notes.isEmpty()
                                    ? "A new Agent Heroes build is ready." : info.notes)
                            .setPositiveButton("Update", (d, w) ->
                                    startActivity(new Intent(this, UpdateActivity.class)))
                            .setNegativeButton("Later", null)
                            .show();
                });
            } catch (Exception ignored) { }
        }).start();
    }

    private void showVersionNotesOnce() {
        String current = Updater.currentVersionName(this);
        String seen = Stores.setting(this, "last_version_seen");
        Stores.setSetting(this, "last_version_seen", current);
        if (seen.isEmpty() || seen.equals(current)) return;
        new AlertDialog.Builder(this)
                .setTitle("Updated to v" + current)
                .setMessage("HEROESGPT v12.0 · HEROES ALL × BUDDY ANDROID: unified Heroes All (هيروس الكل) interface,"
                        + " full AccessibilityService phone control (UI tree reader, tap, type, scroll, swipe, open app, API 30+ screenshot, point_out),"
                        + " floating Buddy mascot bubble & translucent chat sheet over any app,"
                        + " app-enforced NEEDS YOUR OK approval cards (Approve / Deny / Change) + password/payment field hard block + prompt-injection nonced fencing,"
                        + " NotificationListenerService read & approved replies,"
                        + " local 127.0.0.1:8765 MCP server (per-install Bearer token, 35 tools) + Alpine Linux proot bootstrap & GGUF local model downloader (Gemma 4, Qwen 3.5),"
                        + " Sketchware Pro (.swb) + standalone Android APK + HTML5 game builder,"
                        + " 60fps smooth rotating 🤔/💭 thinking animation, SQLite session DB + SAF folder persistence,"
                        + " unified 9-engine Search All with caching, Voice STT/TTS, plus all v11 TITAN × NEXUS × OMEGA features & bundled ghorbelhamdi source repos.")
                .setPositiveButton("Explore", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        BuddyTheme.applyWindowBars(this);
        BuddyGuard.attachActivityUi(this);
        applyLiveBuddyTheme();
        refreshBuddyStatusPill();
        refreshRecents();
    }

    @Override
    protected void onDestroy() {
        BuddyGuard.detachActivityUi(this);
        if (tts != null) {
            try { tts.stop(); tts.shutdown(); } catch (Throwable ignored) {}
            tts = null;
        }
        buddyPool.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncoming(intent);
    }

    private void handleIncoming(Intent intent) {
        if (intent == null) return;
        String runPrompt = intent.getStringExtra("buddy_run_prompt");
        if (runPrompt != null && !runPrompt.trim().isEmpty()) {
            String rtTeam = intent.getStringExtra("buddy_run_team");
            if (rtTeam != null && !rtTeam.isEmpty()) {
                teamMode = rtTeam;
                updateTeamChipLabel();
            }
            EditText input = findViewById(R.id.con_input);
            if (input != null) {
                input.setText(runPrompt.trim());
                intent.removeExtra("buddy_run_prompt");
                ui.post(this::onSend);
            }
            return;
        }
        String chatId = intent.getStringExtra("chat_id");
        String targetSection = intent.getStringExtra("section");
        if (targetSection != null && !targetSection.isEmpty() && !targetSection.equals(section)) {
            section = targetSection;
            clearChat();
            updateSectionUi();
        }
        if (chatId != null && !chatId.isEmpty()) openSavedChat(chatId);
        String selectedProvider = Stores.setting(this, "selected_provider");
        if (!selectedProvider.isEmpty()) agent.providerId = selectedProvider;
        updateModelLabel();
        String prefill = intent.getStringExtra("prefill");
        if (prefill != null && !prefill.trim().isEmpty()) {
            showHome();
            EditText input = findViewById(R.id.con_input);
            input.setText(prefill);
            input.setSelection(input.getText().length());
            intent.removeExtra("prefill");
            Toast.makeText(this, "Harness workflow loaded — review and send",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void setup() {
        agent = Hero.make("✦", "HEROESGPT", "");
        agent.id = "heroesgpt";
        String savedProvider = Stores.setting(this, "selected_provider");
        agent.providerId = savedProvider.isEmpty() ? "auto" : savedProvider;

        String savedSkills = Stores.setting(this, "selected_skills");
        if (!savedSkills.isEmpty()) {
            for (String s : savedSkills.split(",")) {
                if (!s.trim().isEmpty()) selectedSkills.add(s.trim());
            }
        }

        adapter = new ConsoleAdapter();
        ListView lv = findViewById(R.id.con_list);
        lv.setAdapter(adapter);
        lv.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < messages.size()) {
                showMessageActions(position);
                return true;
            }
            return false;
        });

        sidebar = findViewById(R.id.con_sidebar);
        scrim = findViewById(R.id.con_scrim);
        sidebar.setVisibility(View.GONE);
        scrim.setVisibility(View.GONE);

        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greeting = hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening";
        ((TextView) findViewById(R.id.con_greeting)).setText(greeting);

        findViewById(R.id.con_menu).setOnClickListener(v -> openDrawer());
        findViewById(R.id.con_new_chat).setOnClickListener(v -> clearChat());
        scrim.setOnClickListener(v -> closeDrawer());
        findViewById(R.id.side_close).setOnClickListener(v -> closeDrawer());

        findViewById(R.id.side_chats).setOnClickListener(v -> openAndClose(RecordsActivity.class));
        findViewById(R.id.side_archived).setOnClickListener(v -> {
            closeDrawer();
            Intent i = new Intent(this, RecordsActivity.class);
            i.putExtra("archived", true);
            startActivity(i);
        });
        findViewById(R.id.side_projects).setOnClickListener(v -> openAndClose(ProjectsActivity.class));
        View sHub = findViewById(R.id.side_buddy_hub);
        if (sHub != null) sHub.setOnClickListener(v -> openAndClose(BuddyControlActivity.class));
        View sBub = findViewById(R.id.side_bubble);
        if (sBub != null) sBub.setOnClickListener(v -> { closeDrawer(); toggleFloatingBubble(); });
        View sSrch = findViewById(R.id.side_search);
        if (sSrch != null) sSrch.setOnClickListener(v -> openAndClose(SearchActivity.class));
        View sKeys = findViewById(R.id.side_keys);
        if (sKeys != null) sKeys.setOnClickListener(v -> openAndClose(ProvidersActivity.class));
        findViewById(R.id.side_nexus).setOnClickListener(v -> openAndClose(NexusActivity.class));
        findViewById(R.id.side_harness).setOnClickListener(v -> openAndClose(HarnessActivity.class));
        findViewById(R.id.side_titan).setOnClickListener(v -> openAndClose(TitanActivity.class));
        findViewById(R.id.side_chat).setOnClickListener(v -> switchSection("chat"));
        findViewById(R.id.side_code).setOnClickListener(v -> switchSection("code"));
        findViewById(R.id.side_new_chat).setOnClickListener(v -> {
            closeDrawer();
            clearChat();
        });
        findViewById(R.id.side_new_heroes).setOnClickListener(v -> {
            closeDrawer();
            startActivity(new Intent(this, AgentHeroesActivity.class));
        });
        findViewById(R.id.side_services).setOnClickListener(v -> openAndClose(ServicesActivity.class));
        findViewById(R.id.side_puter).setOnClickListener(v -> openAndClose(PuterActivity.class));
        findViewById(R.id.side_updates).setOnClickListener(v -> openAndClose(UpdateActivity.class));

        // Buddy top minimalist toolbar buttons
        View bSearch = findViewById(R.id.con_btn_search);
        if (bSearch != null) bSearch.setOnClickListener(v -> startActivity(new Intent(this, SearchActivity.class)));
        View bKeys = findViewById(R.id.con_btn_keys);
        if (bKeys != null) bKeys.setOnClickListener(v -> startActivity(new Intent(this, ProvidersActivity.class)));
        View bBubble = findViewById(R.id.con_btn_bubble);
        if (bBubble != null) bBubble.setOnClickListener(v -> toggleFloatingBubble());
        View bSettings = findViewById(R.id.con_btn_settings);
        if (bSettings != null) bSettings.setOnClickListener(v -> startActivity(new Intent(this, BuddyControlActivity.class)));
        View bStatus = findViewById(R.id.con_buddy_status);
        if (bStatus != null) bStatus.setOnClickListener(v -> startActivity(new Intent(this, BuddyControlActivity.class)));

        View teamChip = findViewById(R.id.con_team_chip);
        if (teamChip != null) teamChip.setOnClickListener(v -> cycleTeamMode());
        View teamClose = findViewById(R.id.con_team_panel_close);
        if (teamClose != null) teamClose.setOnClickListener(v ->
                findViewById(R.id.con_team_panel).setVisibility(View.GONE));
        View micBtn = findViewById(R.id.con_mic);
        if (micBtn != null) micBtn.setOnClickListener(v -> startVoiceInput());

        findViewById(R.id.con_open_nexus).setOnClickListener(v ->
                startActivity(new Intent(this, NexusActivity.class)));
        findViewById(R.id.con_open_harness).setOnClickListener(v ->
                startActivity(new Intent(this, HarnessActivity.class)));
        findViewById(R.id.con_open_titan).setOnClickListener(v ->
                startActivity(new Intent(this, TitanActivity.class)));
        findViewById(R.id.con_code).setOnClickListener(v -> useSuggestion("Read my screen and help me: "));
        findViewById(R.id.con_terminal).setOnClickListener(v -> useSuggestion("/swb "));
        findViewById(R.id.con_research).setOnClickListener(v ->
                startActivity(new Intent(this, SearchActivity.class)));

        findViewById(R.id.con_attach).setOnClickListener(v -> showAttachSheet());
        findViewById(R.id.con_tools).setOnClickListener(v -> showToolsSheet());
        findViewById(R.id.con_web).setOnClickListener(v -> {
            webEnabled = !webEnabled;
            v.setAlpha(webEnabled ? 1f : 0.55f);
            Toast.makeText(this, webEnabled ? "Web access enabled" : "Web access disabled",
                    Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.con_model).setOnClickListener(v -> showModelSheet());
        findViewById(R.id.con_send).setOnClickListener(v -> onSend());
        findViewById(R.id.con_stop).setOnClickListener(v -> onStopClicked());

        updateModelLabel();
        refreshRecents();
        showHome();
    }

    private void openAndClose(Class<? extends Activity> target) {
        closeDrawer();
        startActivity(new Intent(this, target));
    }

    private void useSuggestion(String prefix) {
        EditText input = findViewById(R.id.con_input);
        input.setText(prefix);
        input.setSelection(input.getText().length());
        input.requestFocus();
    }

    // ===== Navigation / drawer =====

    private void openDrawer() {
        refreshRecents();
        View ss = findViewById(R.id.side_scroll);
        if (ss != null) ss.scrollTo(0, 0);
        drawerOpen = true;
        scrim.setVisibility(View.VISIBLE);
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(180).start();
        sidebar.setVisibility(View.VISIBLE);
        float width = sidebar.getWidth() > 0 ? sidebar.getWidth()
                : 280 * getResources().getDisplayMetrics().density;
        sidebar.setTranslationX(-width);
        sidebar.animate().translationX(0).setDuration(220).start();
    }

    private void closeDrawer() {
        if (!drawerOpen && sidebar.getVisibility() != View.VISIBLE) return;
        drawerOpen = false;
        scrim.animate().alpha(0f).setDuration(160).withEndAction(() -> {
            scrim.setVisibility(View.GONE);
            scrim.setAlpha(1f);
        }).start();
        float width = sidebar.getWidth() > 0 ? sidebar.getWidth()
                : 280 * getResources().getDisplayMetrics().density;
        sidebar.animate().translationX(-width).setDuration(200).withEndAction(() -> {
            sidebar.setVisibility(View.GONE);
            sidebar.setTranslationX(0);
        }).start();
    }

    @Override
    public void onBackPressed() {
        if (drawerOpen) {
            closeDrawer();
            return;
        }
        super.onBackPressed();
    }

    private void showHome() {
        chatStarted = false;
        findViewById(R.id.con_home).setVisibility(View.VISIBLE);
        findViewById(R.id.con_suggestions).setVisibility(View.VISIBLE);
        findViewById(R.id.con_list).setVisibility(View.GONE);
        findViewById(R.id.con_title).setVisibility(View.GONE);
        findViewById(R.id.con_title_chevron).setVisibility(View.GONE);
        View bs = findViewById(R.id.con_btn_search);
        if (bs != null) bs.setVisibility(View.VISIBLE);
        View bk = findViewById(R.id.con_btn_keys);
        if (bk != null) bk.setVisibility(View.VISIBLE);
        findViewById(R.id.con_title_pill).getLayoutParams().width =
                ViewGroup.LayoutParams.WRAP_CONTENT;
        View logo = findViewById(R.id.con_logo);
        logo.setScaleX(0.86f);
        logo.setScaleY(0.86f);
        logo.setAlpha(0f);
        logo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(460).start();
        findViewById(R.id.con_open_nexus).setTranslationY(8f);
        findViewById(R.id.con_open_nexus).setAlpha(0f);
        findViewById(R.id.con_open_nexus).animate().translationY(0f).alpha(1f)
                .setStartDelay(120).setDuration(320).start();
        findViewById(R.id.con_open_harness).setTranslationY(8f);
        findViewById(R.id.con_open_harness).setAlpha(0f);
        findViewById(R.id.con_open_harness).animate().translationY(0f).alpha(1f)
                .setStartDelay(190).setDuration(320).start();
        EditText input = findViewById(R.id.con_input);
        input.setHint(section.equals("code")
                ? "Describe an app or script to build…" : "How can I help you today?");
        updateSectionUi();
    }

    private void switchSection(String target) {
        if (busy) {
            Toast.makeText(this, R.string.console_busy, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!target.equals(section)) {
            section = target;
            clearChat();
        }
        updateSectionUi();
        closeDrawer();
    }

    private void updateSectionUi() {
        TextView chat = findViewById(R.id.side_chat);
        TextView code = findViewById(R.id.side_code);
        boolean codeMode = section.equals("code");
        chat.setBackgroundResource(codeMode ? android.R.drawable.list_selector_background
                : R.drawable.bg_sidebar_selected);
        code.setBackgroundResource(codeMode ? R.drawable.bg_sidebar_selected
                : android.R.drawable.list_selector_background);
        chat.setTextColor(getColor(codeMode ? R.color.text_dim : R.color.text));
        code.setTextColor(getColor(codeMode ? R.color.text : R.color.text_dim));
        if (!chatStarted) {
            ((TextView) findViewById(R.id.con_greeting)).setText(
                    codeMode ? "Programming" : "Good " + dayPart());
        }
    }

    private String dayPart() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return hour < 12 ? "morning" : hour < 18 ? "afternoon" : "evening";
    }

    private void showChat() {
        if (chatStarted) return;
        chatStarted = true;
        findViewById(R.id.con_home).setVisibility(View.GONE);
        findViewById(R.id.con_suggestions).setVisibility(View.GONE);
        findViewById(R.id.con_list).setVisibility(View.VISIBLE);
        findViewById(R.id.con_title).setVisibility(View.VISIBLE);
        findViewById(R.id.con_title_chevron).setVisibility(View.VISIBLE);
        View bs = findViewById(R.id.con_btn_search);
        if (bs != null) bs.setVisibility(View.GONE);
        View bk = findViewById(R.id.con_btn_keys);
        if (bk != null) bk.setVisibility(View.GONE);
        findViewById(R.id.con_title_pill).getLayoutParams().width =
                ViewGroup.LayoutParams.WRAP_CONTENT;
        ((TextView) findViewById(R.id.con_title)).setText(
                section.equals("code") ? "New build" : "New chat");
        ((EditText) findViewById(R.id.con_input)).setHint(
                section.equals("code") ? "Reply to the programming team" : "Reply to HEROESGPT");
    }

    private void refreshRecents() {
        LinearLayout box = findViewById(R.id.side_recents);
        if (box == null) return;
        box.removeAllViews();
        List<Stores.SavedChat> chats = Stores.activeChats(this);
        TextView count = findViewById(R.id.side_recents_count);
        if (count != null) count.setText(chats.size() + " saved");
        if (chats.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No saved chats yet — every conversation is kept automatically.");
            empty.setTextColor(getColor(R.color.text_faint));
            empty.setTextSize(11);
            empty.setLineSpacing(2, 1.1f);
            empty.setPadding(dp(12), dp(10), dp(12), dp(10));
            box.addView(empty);
            return;
        }
        int limit = Math.min(chats.size(), 12);
        for (int i = 0; i < limit; i++) {
            Stores.SavedChat chat = chats.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(3), dp(4), dp(3));
            row.setBackgroundResource(i == 0 ? R.drawable.bg_recent_selected
                    : android.R.drawable.list_selector_background);

            LinearLayout textBox = new LinearLayout(this);
            textBox.setOrientation(LinearLayout.VERTICAL);
            textBox.setPadding(dp(8), dp(7), dp(4), dp(7));
            LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(textBox, textLp);

            TextView title = new TextView(this);
            String prefix = "agents".equals(chat.mode) ? "🦸 " : "code".equals(chat.mode) ? "⌨ " : "💬 ";
            title.setText(prefix + (chat.title == null || chat.title.trim().isEmpty()
                    ? "Untitled chat" : chat.title));
            title.setTextColor(getColor(i == 0 ? R.color.text : R.color.text_dim));
            title.setTextSize(12);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            textBox.addView(title);

            TextView meta = new TextView(this);
            meta.setText("agents".equals(chat.mode) ? "Agent Heroes team"
                    : "code".equals(chat.mode) ? "Programming session" : "Chat session");
            meta.setTextColor(getColor(R.color.text_faint));
            meta.setTextSize(10);
            meta.setPadding(0, dp(2), 0, 0);
            textBox.addView(meta);

            TextView menu = new TextView(this);
            menu.setText("⋮");
            menu.setTextSize(20);
            menu.setTextColor(getColor(R.color.text_dim));
            menu.setGravity(Gravity.CENTER);
            menu.setPadding(dp(10), dp(8), dp(8), dp(8));
            menu.setBackgroundResource(android.R.drawable.list_selector_background);
            menu.setContentDescription("History actions");
            menu.setOnClickListener(v -> showHistoryMenu(chat));
            row.addView(menu);

            textBox.setOnClickListener(v -> {
                if ("agents".equals(chat.mode)) {
                    closeDrawer();
                    Intent intent = new Intent(this, AgentHeroesActivity.class);
                    intent.putExtra("chat_id", chat.id);
                    startActivity(intent);
                } else {
                    openSavedChat(chat.id);
                    closeDrawer();
                }
            });
            row.setAlpha(0f);
            row.setTranslationX(-10f);
            row.animate().alpha(1f).translationX(0f).setDuration(200)
                    .setStartDelay(Math.min(i, 8) * 25L).start();
            box.addView(row);
        }
    }

    private void showHistoryMenu(Stores.SavedChat chat) {
        String[] actions = {"Archive", "Rename", "Delete"};
        new AlertDialog.Builder(this)
                .setTitle(chat.title == null || chat.title.trim().isEmpty() ? "Untitled chat" : chat.title)
                .setItems(actions, (d, which) -> {
                    if (which == 0) {
                        Stores.setChatArchived(this, chat.id, true);
                        Toast.makeText(this, "Archived — kept permanently", Toast.LENGTH_SHORT).show();
                        refreshRecents();
                    } else if (which == 1) {
                        showRenameDialog(chat);
                    } else {
                        confirmDelete(chat);
                    }
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void showRenameDialog(Stores.SavedChat chat) {
        EditText input = new EditText(this);
        input.setText(chat.title);
        input.setSelection(input.getText().length());
        input.setSingleLine(true);
        input.setTextColor(getColor(R.color.text));
        input.setHint("Conversation name");
        int pad = dp(20);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(pad, dp(8), pad, 0);
        wrap.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle("Rename")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = "Untitled chat";
                    Stores.renameChat(this, chat.id, name);
                    refreshRecents();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void confirmDelete(Stores.SavedChat chat) {
        new AlertDialog.Builder(this)
                .setTitle("Delete permanently?")
                .setMessage("This removes the conversation only because you explicitly chose Delete.")
                .setPositiveButton("Delete", (d, w) -> {
                    Stores.deleteChat(this, chat.id);
                    if (chat.id.equals(currentChatId)) clearChat();
                    refreshRecents();
                    Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void openSavedChat(String id) {
        Stores.SavedChat chat = Stores.loadChat(this, id);
        if (chat == null) return;
        if ("agents".equals(chat.mode)) {
            Intent intent = new Intent(this, AgentHeroesActivity.class);
            intent.putExtra("chat_id", id);
            startActivity(intent);
            return;
        }
        currentChatId = chat.id;
        section = "code".equals(chat.mode) ? "code" : "chat";
        messages.clear();
        expandedThoughts.clear();
        boolean restored = false;
        if (chat.messages != null && !chat.messages.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(chat.messages);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    String role = o.optString("role", "ai");
                    String text = o.optString("text", "");
                    messages.add(new String[]{role.equals("user") ? "user" : "ai", text, ""});
                }
                restored = arr.length() > 0;
            } catch (Exception ignored) { }
        }
        if (!restored && chat.text != null && !chat.text.isEmpty()) {
            messages.add(new String[]{"ai", chat.text, ""});
        }
        showChat();
        ((TextView) findViewById(R.id.con_title)).setText(
                chat.title == null || chat.title.trim().isEmpty() ? "Saved chat" : chat.title);
        updateSectionUi();
        adapter.notifyDataSetChanged();
        scrollChat();
    }

    private void persistConversation() {
        if (messages.isEmpty()) return;
        StringBuilder transcript = new StringBuilder();
        String title = null;
        for (String[] m : messages) {
            if (m[0].equals("user") && title == null) {
                String first = m[1] == null ? "" : m[1];
                title = first.length() > 34 ? first.substring(0, 34) + "…" : first;
            }
            transcript.append(m[0].equals("user") ? "You:\n" : "HEROESGPT:\n")
                    .append(m[1]).append("\n\n");
        }
        if (title == null || title.trim().isEmpty()) title = "Untitled chat";
        JSONArray arr = new JSONArray();
        try {
            for (String[] m : messages) {
                JSONObject o = new JSONObject();
                o.put("role", m[0]);
                o.put("text", m[1]);
                arr.put(o);
            }
        } catch (Exception ignored) { }
        Stores.SavedChat sc = Stores.upsertChat(this, currentChatId, title,
                transcript.toString(), section, arr.toString());
        currentChatId = sc.id;
        String preview = messages.isEmpty() ? "" : messages.get(messages.size() - 1)[1];
        if (preview != null && preview.length() > 140) preview = preview.substring(0, 140) + "…";
        String modelLbl = ((TextView) findViewById(R.id.con_model)).getText().toString();
        BuddyDb.get(this).upsertSession(sc.id, title, modelLbl, false,
                System.currentTimeMillis(), preview, arr.toString());
        refreshRecents();
    }

    // ===== Bottom sheets =====

    private Dialog makeSheet(View content) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(content);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.BOTTOM;
            lp.dimAmount = 0.62f;
            w.setAttributes(lp);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.setOnDismissListener(d -> {
            if (activeSheet == dialog) activeSheet = null;
        });
        activeSheet = dialog;
        return dialog;
    }

    private Dialog makeTopSheet(View content) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(content);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.TOP;
            lp.dimAmount = 0.55f;
            w.setAttributes(lp);
        }
        return dialog;
    }

    private void showAttachSheet() {
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_attach, null);
        Dialog dialog = makeSheet(view);
        view.findViewById(R.id.attach_close).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.attach_camera).setOnClickListener(v -> {
            dialog.dismiss();
            launchForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), REQ_CAMERA);
        });
        view.findViewById(R.id.attach_photos).setOnClickListener(v -> {
            dialog.dismiss();
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            launchForResult(i, REQ_PHOTOS);
        });
        view.findViewById(R.id.attach_files).setOnClickListener(v -> {
            dialog.dismiss();
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            launchForResult(i, REQ_FILES);
        });
        view.findViewById(R.id.attach_workspace).setOnClickListener(v -> {
            dialog.dismiss();
            Intent tree = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            tree.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            launchForResult(tree, REQ_FOLDER);
        });
        view.findViewById(R.id.attach_new_project).setOnClickListener(v -> {
            dialog.dismiss();
            startActivity(new Intent(this, ProjectsActivity.class));
        });
        dialog.show();
    }

    private void launchForResult(Intent intent, int requestCode) {
        try {
            startActivityForResult(intent, requestCode);
        } catch (Exception e) {
            Toast.makeText(this, "No app can handle this action", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == REQ_CAMERA) {
            addNamedAttachment("Camera photo.jpg");
            return;
        }
        if (requestCode == REQ_FOLDER && data.getData() != null) {
            Uri treeUri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) {
                try {
                    getContentResolver().takePersistableUriPermission(treeUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored2) { }
            }
            String folderName = treeUri.getLastPathSegment();
            if (folderName == null || folderName.isEmpty()) folderName = "Project folder";
            String cid = (currentChatId != null && !currentChatId.isEmpty()) ? currentChatId : "active_default";
            BuddyDb.get(this).setSessionFolder(cid, treeUri.toString(), folderName);
            addNamedAttachment("📁 " + folderName);
            Toast.makeText(this, "Project folder saved across restarts: " + folderName, Toast.LENGTH_LONG).show();
            return;
        }
        if (requestCode == REQ_VOICE) {
            ArrayList<String> spoken = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (spoken != null && !spoken.isEmpty()) {
                EditText input = findViewById(R.id.con_input);
                String cur = input.getText().toString().trim();
                input.setText(cur.isEmpty() ? spoken.get(0) : (cur + " " + spoken.get(0)));
                input.setSelection(input.getText().length());
            }
            return;
        }
        if (requestCode != REQ_PHOTOS && requestCode != REQ_FILES) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getData() != null) uris.add(data.getData());
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri u = clip.getItemAt(i).getUri();
                if (u != null && !uris.contains(u)) uris.add(u);
            }
        }
        if (uris.isEmpty()) return;
        addAttachments(uris);
    }

    private String queryDisplayName(Uri uri) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, null, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return null;
    }

    private void addNamedAttachment(String name) {
        if (pendingAttachments.size() >= AppLimits.MAX_RECEIVED_FILES) {
            Toast.makeText(this, "Maximum is " + AppLimits.MAX_RECEIVED_FILES + " files", Toast.LENGTH_LONG).show();
            return;
        }
        Attachment a = new Attachment();
        a.name = name;
        a.uri = "";
        pendingAttachments.add(a);
        if (!workspaceFiles.contains(name)) workspaceFiles.add(name);
        updateAttachmentPreview();
    }

    private void addAttachments(List<Uri> uris) {
        int slots = AppLimits.MAX_RECEIVED_FILES - pendingAttachments.size();
        int accepted = 0, tooLarge = 0, skipped = 0;
        for (Uri uri : uris) {
            if (accepted >= slots) { skipped++; continue; }
            Attachment a = AttachmentInspector.describe(this, uri);
            if (a.size > AppLimits.MAX_INSPECT_FILE_BYTES) {
                tooLarge++;
                continue;
            }
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) { }
            pendingAttachments.add(a);
            if (!workspaceFiles.contains(a.name)) workspaceFiles.add(a.name);
            accepted++;
        }
        updateAttachmentPreview();
        StringBuilder msg = new StringBuilder();
        if (accepted > 0) msg.append("Attached ").append(accepted).append(" file(s)");
        if (tooLarge > 0) msg.append(msg.length() > 0 ? " · " : "")
                .append(tooLarge).append(" over 1 GB rejected");
        if (skipped > 0) msg.append(msg.length() > 0 ? " · " : "")
                .append(skipped).append(" skipped (300 max)");
        if (msg.length() > 0) Toast.makeText(this, msg.toString(), Toast.LENGTH_LONG).show();
    }

    private void updateAttachmentPreview() {
        TextView preview = findViewById(R.id.con_attachment_preview);
        if (pendingAttachments.isEmpty()) {
            preview.setVisibility(View.GONE);
            preview.setOnClickListener(null);
            return;
        }
        String label = pendingAttachments.size() == 1
                ? "📎 " + pendingAttachments.get(0).label() + " · tap to inspect"
                : "📎 " + pendingAttachments.size() + " attachments · tap to inspect (max 300)";
        preview.setText(label);
        preview.setVisibility(View.VISIBLE);
        preview.setOnClickListener(v -> showAttachmentsDialog());
    }

    private void showAttachmentsDialog() {
        final List<String> labels = new ArrayList<>();
        for (Attachment a : pendingAttachments) labels.add(a.label());
        ListView list = new ListView(this);
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, labels);
        list.setAdapter(adapter);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Attachments · " + pendingAttachments.size() + "/" + AppLimits.MAX_RECEIVED_FILES)
                .setView(list)
                .setPositiveButton(R.string.close, null)
                .setNeutralButton("Clear all", (d, w) -> {
                    pendingAttachments.clear();
                    updateAttachmentPreview();
                })
                .show();
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < pendingAttachments.size()) {
                inspectAttachment(pendingAttachments.get(position));
            }
        });
    }

    private void inspectAttachment(Attachment attachment) {
        AlertDialog progress = new AlertDialog.Builder(this)
                .setTitle(attachment.name)
                .setMessage("Scanning locally (up to 1 GB)…")
                .setPositiveButton(R.string.close, null)
                .show();
        new Thread(() -> {
            AttachmentInspector.Info info = AttachmentInspector.inspect(this, attachment);
            ui.post(() -> {
                if (isFinishing()) return;
                StringBuilder msg = new StringBuilder();
                msg.append("Name: ").append(info.name).append("\n");
                msg.append("Size: ").append(AppLimits.humanSize(info.size)).append("\n");
                msg.append("Type: ").append(info.mime == null || info.mime.isEmpty()
                        ? "unknown" : info.mime).append("\n");
                msg.append("Read for inspection: ").append(AppLimits.humanSize(info.bytesRead)).append("\n");
                msg.append("Content: ").append(info.binary ? "binary" : "text");
                if (!info.error.isEmpty()) msg.append("\n\n⚠️ ").append(info.error);
                if (!info.sample.isEmpty()) {
                    String sample = info.sample.length() > 1600
                            ? info.sample.substring(0, 1600) + "…" : info.sample;
                    msg.append("\n\n--- Preview ---\n").append(sample);
                }
                progress.setTitle(info.tooLarge ? "File exceeds 1 GB" : attachment.name);
                progress.setMessage(msg.toString());
            });
        }).start();
    }

    private void showModelSheet() {
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_models, null);
        Dialog dialog = makeSheet(view);
        view.findViewById(R.id.models_close).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.models_open_nexus).setOnClickListener(v -> {
            dialog.dismiss();
            startActivity(new Intent(this, NexusActivity.class));
        });

        List<Provider> items = new ArrayList<>();
        Provider auto = new Provider();
        auto.id = "auto";
        auto.name = "NEXUS · smart routing";
        auto.model = "Auto";
        items.add(auto);
        items.addAll(Stores.providers(this));

        ListView list = view.findViewById(R.id.models_list);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int position) { return items.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View row = convertView;
                if (row == null) row = LayoutInflater.from(ConsoleActivity.this)
                        .inflate(R.layout.item_model, parent, false);
                Provider p = items.get(position);
                ((TextView) row.findViewById(R.id.model_name)).setText(
                        p.model == null || p.model.trim().isEmpty() ? p.name : p.model);
                String subtitle = p.id.equals("auto") ? "NEXUS · keyless smart routing" : p.name;
                if (!p.id.equals("auto") && !p.noKeyNeeded && (p.key == null || p.key.trim().isEmpty())) {
                    subtitle += " • API key required";
                }
                ((TextView) row.findViewById(R.id.model_provider)).setText(subtitle);
                row.findViewById(R.id.model_check).setVisibility(
                        p.id.equals(agent.providerId) ? View.VISIBLE : View.INVISIBLE);
                return row;
            }
        });
        list.setOnItemClickListener((parent, view1, position, id) -> {
            Provider selected = items.get(position);
            agent.providerId = selected.id;
            Stores.setSetting(this, "selected_provider", selected.id);
            updateModelLabel();
            dialog.dismiss();
        });
        dialog.show();
    }

    private void updateModelLabel() {
        TextView label = findViewById(R.id.con_model);
        if ("auto".equals(agent.providerId)) {
            label.setText("NEXUS AUTO");
            return;
        }
        for (Provider p : Stores.providers(this)) {
            if (p.id.equals(agent.providerId)) {
                String model = p.model == null || p.model.trim().isEmpty() ? p.name : p.model;
                label.setText(model);
                return;
            }
        }
        agent.providerId = "auto";
        label.setText("NEXUS AUTO");
    }

    private void showToolsSheet() {
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_tools, null);
        Dialog dialog = makeSheet(view);
        view.findViewById(R.id.tools_close).setOnClickListener(v -> dialog.dismiss());

        Switch auto = view.findViewById(R.id.tools_auto);
        auto.setChecked("1".equals(Stores.setting(this, "auto_approve")));
        auto.setOnCheckedChangeListener((button, checked) ->
                Stores.setSetting(this, "auto_approve", checked ? "1" : "0"));

        TextView count = view.findViewById(R.id.tools_count);
        List<Integer> filtered = new ArrayList<>();
        for (int i = 0; i < SKILL_NAMES.length; i++) filtered.add(i);

        Runnable updateCount = () -> count.setText(selectedSkills.isEmpty()
                ? "Skills for this chat" : "Skills for this chat (" + selectedSkills.size() + ")");
        updateCount.run();

        ListView list = view.findViewById(R.id.tools_list);
        BaseAdapter skillAdapter = new BaseAdapter() {
            @Override public int getCount() { return filtered.size(); }
            @Override public Object getItem(int position) { return filtered.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View row = convertView;
                if (row == null) row = LayoutInflater.from(ConsoleActivity.this)
                        .inflate(R.layout.item_skill, parent, false);
                int index = filtered.get(position);
                String name = SKILL_NAMES[index];
                ((TextView) row.findViewById(R.id.skill_name)).setText(name);
                ((TextView) row.findViewById(R.id.skill_desc)).setText(SKILL_DESCS[index]);
                row.findViewById(R.id.skill_check).setVisibility(
                        selectedSkills.contains(name) ? View.VISIBLE : View.INVISIBLE);
                return row;
            }
        };
        list.setAdapter(skillAdapter);
        list.setOnItemClickListener((parent, view1, position, id) -> {
            String name = SKILL_NAMES[filtered.get(position)];
            if (selectedSkills.contains(name)) selectedSkills.remove(name);
            else selectedSkills.add(name);
            Stores.setSetting(this, "selected_skills", joinSkills());
            updateCount.run();
            skillAdapter.notifyDataSetChanged();
        });

        EditText search = view.findViewById(R.id.tools_search);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase(Locale.US);
                filtered.clear();
                for (int i = 0; i < SKILL_NAMES.length; i++) {
                    if (q.isEmpty() || SKILL_NAMES[i].toLowerCase(Locale.US).contains(q)
                            || SKILL_DESCS[i].toLowerCase(Locale.US).contains(q)) filtered.add(i);
                }
                skillAdapter.notifyDataSetChanged();
            }
        });
        dialog.show();
    }

    private String joinSkills() {
        StringBuilder sb = new StringBuilder();
        for (String skill : selectedSkills) {
            if (sb.length() > 0) sb.append(',');
            sb.append(skill);
        }
        return sb.toString();
    }

    private void showWorkspaceSheet() {
        View view = LayoutInflater.from(this).inflate(R.layout.sheet_workspace, null);
        Dialog dialog = makeTopSheet(view);
        view.findViewById(R.id.workspace_close).setOnClickListener(v -> dialog.dismiss());

        ListView list = view.findViewById(R.id.workspace_list);
        TextView empty = view.findViewById(R.id.workspace_empty);
        if (workspaceFiles.isEmpty()) {
            list.setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
        } else {
            list.setVisibility(View.VISIBLE);
            empty.setVisibility(View.GONE);
            list.setAdapter(new BaseAdapter() {
                @Override public int getCount() { return workspaceFiles.size(); }
                @Override public Object getItem(int position) { return workspaceFiles.get(position); }
                @Override public long getItemId(int position) { return position; }

                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    View row = convertView;
                    if (row == null) row = LayoutInflater.from(ConsoleActivity.this)
                            .inflate(R.layout.item_workspace_file, parent, false);
                    String name = workspaceFiles.get(position);
                    ((TextView) row.findViewById(R.id.workspace_file_name)).setText(name);
                    ((TextView) row.findViewById(R.id.workspace_file_type)).setText(fileType(name));
                    return row;
                }
            });
            list.setOnItemClickListener((parent, view1, position, id) -> {
                String name = workspaceFiles.get(position);
                String content = workspaceContents.containsKey(name)
                        ? workspaceContents.get(name) : "Workspace file\n\n" + name;
                showGeneratedFile(name, content);
            });
        }
        dialog.show();
    }

    private void showGeneratedFile(String name, String content) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_generated_file, null);
        dialog.setContentView(view);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94f),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
        ((TextView) view.findViewById(R.id.file_dialog_name)).setText(name);
        ((TextView) view.findViewById(R.id.file_dialog_type)).setText(fileType(name));
        ((TextView) view.findViewById(R.id.file_dialog_content)).setText(content);
        view.findViewById(R.id.file_dialog_copy).setOnClickListener(v -> {
            Utils.copy(this, content);
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        });
        view.findViewById(R.id.file_dialog_close).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private static String fileType(String name) {
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 && dot < name.length() - 1
                ? name.substring(dot + 1).toUpperCase(Locale.US) : "FILE";
        return "File  ›  " + ext;
    }

    // ===== Settings / sessions =====

    private void showSettings() {
        String[] items = {
                getString(R.string.mode_fast),
                getString(R.string.mode_balanced),
                getString(R.string.mode_deep),
                getString(R.string.con_save_session),
                getString(R.string.con_clear)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_title)
                .setItems(items, (d, w) -> {
                    if (w <= 2) {
                        String mode = w == 0 ? Orchestrator.MODE_FAST
                                : w == 1 ? Orchestrator.MODE_BALANCED : Orchestrator.MODE_DEEP;
                        Orchestrator.setMode(this, mode);
                        Toast.makeText(this, getString(R.string.settings_mode_set, items[w]),
                                Toast.LENGTH_SHORT).show();
                    } else if (w == 3) {
                        saveSession();
                    } else {
                        clearChat();
                    }
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void saveSession() {
        if (messages.isEmpty()) {
            Toast.makeText(this, "No messages to save", Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String[] m : messages) {
            sb.append(m[0].equals("user") ? "You:\n" : "HEROESGPT:\n")
              .append(m[1]).append("\n\n");
        }
        persistConversation();
        MemoryLog.log(this, "chat", "💬",
                "حفظ جلسة محادثة (" + messages.size() + " رسالة)",
                sb.length() > 120 ? sb.substring(0, 120) + "…" : sb.toString(), "");
        Toast.makeText(this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
    }

    private void clearChat() {
        if (busy) {
            Toast.makeText(this, R.string.console_busy, Toast.LENGTH_SHORT).show();
            return;
        }
        messages.clear();
        expandedThoughts.clear();
        lastUserText = null;
        lastWasTeam = false;
        currentChatId = null;
        pendingAttachments.clear();
        TextView preview = findViewById(R.id.con_attachment_preview);
        if (preview != null) {
            preview.setVisibility(View.GONE);
            preview.setOnClickListener(null);
        }
        adapter.notifyDataSetChanged();
        showHome();
    }

    // ===== Sending / generation =====

    private void onSend() {
        if (busy) {
            Toast.makeText(this, R.string.console_busy, Toast.LENGTH_SHORT).show();
            return;
        }
        EditText input = findViewById(R.id.con_input);
        String text = input.getText().toString().trim();
        if (text.isEmpty() && pendingAttachments.isEmpty()) return;
        if (text.isEmpty()) text = pendingAttachments.size() > 1
                ? "Review the attached files." : "Review the attached file.";
        if (!pendingAttachments.isEmpty()) {
            StringBuilder names = new StringBuilder();
            int show = Math.min(pendingAttachments.size(), 20);
            for (int i = 0; i < show; i++) {
                if (i > 0) names.append(", ");
                names.append(pendingAttachments.get(i).name);
            }
            if (pendingAttachments.size() > show) {
                names.append(" … +").append(pendingAttachments.size() - show).append(" more");
            }
            text += "\n\n[Attachments: " + pendingAttachments.size()
                    + " file(s), max 1 GB each]\n" + names;
        }
        input.setText("");
        pendingAttachments.clear();
        findViewById(R.id.con_attachment_preview).setVisibility(View.GONE);

        showChat();
        lastUserText = text;
        messages.add(new String[]{"user", text});
        if (messages.size() == 1) {
            String title = text.length() > 30 ? text.substring(0, 30) + "…" : text;
            ((TextView) findViewById(R.id.con_title)).setText(title);
        }
        adapter.notifyDataSetChanged();
        scrollChat();

        if (!HeroesAllAgent.TEAM_SOLO.equals(teamMode) || HeroesAllAgent.looksLikeAgentTask(text)) {
            lastWasTeam = !HeroesAllAgent.TEAM_SOLO.equals(teamMode);
            runBuddyAgent(text);
        } else if (looksLikeTask(text) || (section.equals("code") && text.length() > 18)) {
            lastWasTeam = true;
            runInternalTeam(text);
        } else {
            lastWasTeam = false;
            runDirect(text);
        }
    }

    private void runBuddyAgent(final String prompt) {
        BuddyAccessibilityService.setPaused(false);
        beginThinking();
        final TextView stepsTv = findViewById(R.id.con_steps_strip);
        final View teamPanel = findViewById(R.id.con_team_panel);
        final TextView teamTitle = findViewById(R.id.con_team_panel_title);
        final TextView teamLog = findViewById(R.id.con_team_panel_log);
        activeStepsLog.setLength(0);
        teamPanelLog.setLength(0);
        if (stepsTv != null) { stepsTv.setText(""); stepsTv.setVisibility(View.GONE); }
        if (!HeroesAllAgent.TEAM_SOLO.equals(teamMode) && teamPanel != null) {
            teamTitle.setText("TEAM PANEL · " + HeroesAllAgent.teamLabel(teamMode));
            teamLog.setText("Starting specialists…");
            teamPanel.setVisibility(View.VISIBLE);
        }

        // Build compact history context
        StringBuilder ctx = new StringBuilder();
        int start = Math.max(0, messages.size() - 7);
        for (int i = start; i < messages.size() - 1; i++) {
            String[] m = messages.get(i);
            ctx.append(m[0].equals("user") ? "User: " : "Assistant: ").append(m[1]).append("\n");
        }
        if (currentChatId != null) {
            String[] f = BuddyDb.get(this).getSessionFolder(currentChatId);
            if (!f[1].isEmpty()) ctx.append("[Assigned project folder: ").append(f[1]).append("]\n");
        }
        final String ctxStr = ctx.toString();
        final String mode = teamMode;
        Provider chosen = null;
        String selId = Stores.setting(this, "selected_provider");
        for (Provider p : Stores.providers(this)) {
            if (p != null && p.id != null && p.id.equals(selId)) { chosen = p; break; }
        }
        final Provider prefProvider = chosen;
        final String[] aiMsg = new String[]{"ai", ""};
        final boolean[] added = {false};

        buddyPool.execute(() -> HeroesAllAgent.run(this, prefProvider, prompt, ctxStr, mode, true,
                new HeroesAllAgent.Callbacks() {
                    @Override public void onStep(String stepLine) {
                        ui.post(() -> {
                            if (activeStepsLog.length() > 0) activeStepsLog.append("\n");
                            activeStepsLog.append(stepLine);
                            if (stepsTv != null) {
                                stepsTv.setText(activeStepsLog.toString());
                                stepsTv.setVisibility(View.VISIBLE);
                            }
                        });
                    }
                    @Override public void onThinking(String statusLabel, String glyph) {
                        ui.post(() -> {
                            ThinkingView th = findViewById(R.id.con_thinking);
                            if (th != null) th.start(statusLabel, glyph);
                        });
                    }
                    @Override public void onTeamUpdate(String member, String role, String colorHex, String snippet) {
                        ui.post(() -> {
                            String shortSnip = snippet == null ? "" : snippet.replaceAll("\\s+", " ").trim();
                            if (shortSnip.length() > 95) shortSnip = shortSnip.substring(0, 95) + "…";
                            if (teamPanelLog.length() > 0) teamPanelLog.append("\n");
                            teamPanelLog.append("● ").append(member).append(" (").append(role).append("): ").append(shortSnip);
                            if (teamLog != null) teamLog.setText(teamPanelLog.toString());
                            if (teamPanel != null) teamPanel.setVisibility(View.VISIBLE);
                        });
                    }
                    @Override public void onDelta(String chunk) {
                        if (chunk == null || chunk.isEmpty()) return;
                        ui.post(() -> {
                            if (!added[0]) {
                                added[0] = true;
                                messages.add(aiMsg);
                                ThinkingView th = findViewById(R.id.con_thinking);
                                if (th != null) th.stop();
                            }
                            aiMsg[1] += chunk;
                            adapter.notifyDataSetChanged();
                            scrollChat();
                        });
                    }
                    @Override public void onDone(String finalAnswer, List<String> steps) {
                        ui.post(() -> {
                            endThinking();
                            StringBuilder out = new StringBuilder();
                            if (steps != null && !steps.isEmpty()) {
                                out.append("▸ ").append(steps.size()).append(" agent step")
                                        .append(steps.size() == 1 ? "" : "s").append("\n");
                                for (String s : steps) out.append(s).append("\n");
                                out.append("\n");
                            }
                            out.append((finalAnswer == null || finalAnswer.isEmpty()) ? "Done." : finalAnswer);
                            if (!added[0]) {
                                aiMsg[1] = out.toString();
                                messages.add(aiMsg);
                            } else {
                                aiMsg[1] = out.toString();
                            }
                            if (stepsTv != null) stepsTv.setVisibility(View.GONE);
                            adapter.notifyDataSetChanged();
                            scrollChat();
                            persistConversation();
                        });
                    }
                    @Override public void onError(String message) {
                        ui.post(() -> {
                            endThinking();
                            if (stepsTv != null) stepsTv.setVisibility(View.GONE);
                            messages.add(new String[]{"ai", "⚠️ " + message});
                            adapter.notifyDataSetChanged();
                            scrollChat();
                        });
                    }
                }));
    }

    private void cycleTeamMode() {
        if (HeroesAllAgent.TEAM_SOLO.equals(teamMode)) teamMode = HeroesAllAgent.TEAM_LEADER;
        else if (HeroesAllAgent.TEAM_LEADER.equals(teamMode)) teamMode = HeroesAllAgent.TEAM_PIPELINE;
        else if (HeroesAllAgent.TEAM_PIPELINE.equals(teamMode)) teamMode = HeroesAllAgent.TEAM_CHECKER;
        else teamMode = HeroesAllAgent.TEAM_SOLO;
        updateTeamChipLabel();
        Toast.makeText(this, "Team mode: " + HeroesAllAgent.teamLabel(teamMode), Toast.LENGTH_SHORT).show();
    }

    private void updateTeamChipLabel() {
        TextView chip = findViewById(R.id.con_team_chip);
        if (chip == null) return;
        String shortLbl = HeroesAllAgent.TEAM_SOLO.equals(teamMode) ? "Solo"
                : HeroesAllAgent.TEAM_LEADER.equals(teamMode) ? "Team:L+W"
                : HeroesAllAgent.TEAM_PIPELINE.equals(teamMode) ? "Team:Pipe" : "Team:D+C";
        chip.setText(shortLbl);
        boolean active = !HeroesAllAgent.TEAM_SOLO.equals(teamMode);
        chip.setTextColor(active ? BuddyTheme.accent(this) : BuddyTheme.textDim(this));
    }

    private void toggleFloatingBubble() {
        if (FloatingBubbleService.isRunning()) {
            FloatingBubbleService.stop(this);
            Toast.makeText(this, "Floating bubble hidden", Toast.LENGTH_SHORT).show();
        } else if (!FloatingBubbleService.canShowOverlay(this)) {
            Toast.makeText(this, "Grant 'Display over other apps' or enable Accessibility to show the floating bubble", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, BuddyControlActivity.class));
        } else {
            FloatingBubbleService.start(this, false);
            Toast.makeText(this, "Floating Buddy bubble active!", Toast.LENGTH_SHORT).show();
        }
        ui.postDelayed(this::refreshBuddyStatusPill, 350);
    }

    private void startVoiceInput() {
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Speak to Heroes All…");
        launchForResult(i, REQ_VOICE);
    }

    private void speakText(String text) {
        if (text == null || text.trim().isEmpty()) return;
        final String clean = text.length() > 1500 ? text.substring(0, 1500) : text;
        if (tts == null) {
            tts = new android.speech.tts.TextToSpeech(this, status -> {
                if (status == android.speech.tts.TextToSpeech.SUCCESS && tts != null) {
                    tts.speak(clean, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "hgpt_tts");
                }
            });
        } else {
            tts.speak(clean, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "hgpt_tts");
        }
    }

    private void applyLiveBuddyTheme() {
        View root = findViewById(R.id.con_root);
        if (root != null) root.setBackgroundColor(BuddyTheme.bg(this));
        View side = findViewById(R.id.con_sidebar);
        if (side != null) side.setBackgroundColor(BuddyTheme.surface(this));
        TextView greeting = findViewById(R.id.con_greeting);
        if (greeting != null) greeting.setTextColor(BuddyTheme.text(this));
        TextView sub = findViewById(R.id.con_subtitle);
        if (sub != null) sub.setTextColor(BuddyTheme.textDim(this));
        TextView badge = findViewById(R.id.con_badge);
        if (badge != null) badge.setTextColor(BuddyTheme.accent(this));
        View comp = findViewById(R.id.con_composer);
        if (comp != null) {
            comp.setBackground(BuddyTheme.round(BuddyTheme.surface(this), BuddyTheme.border(this),
                    BuddyTheme.dp(this, 20), BuddyTheme.dp(this, 1)));
        }
        EditText inp = findViewById(R.id.con_input);
        if (inp != null) {
            inp.setTextColor(BuddyTheme.text(this));
            inp.setHintTextColor(BuddyTheme.textFaint(this));
        }
        View send = findViewById(R.id.con_send);
        if (send != null) {
            send.setBackground(BuddyTheme.round(BuddyTheme.accent(this), 0, BuddyTheme.dp(this, 99), 0));
        }
        View logo = findViewById(R.id.con_logo);
        if (logo != null) {
            logo.setBackground(BuddyTheme.round(BuddyTheme.accent(this), 0, BuddyTheme.dp(this, 20), 0));
        }
        View bubBtn = findViewById(R.id.con_btn_bubble);
        if (bubBtn != null) {
            bubBtn.setBackground(BuddyTheme.round(BuddyTheme.accent(this), 0, BuddyTheme.dp(this, 99), 0));
        }
        ThinkingView th = findViewById(R.id.con_thinking);
        if (th != null) th.refreshColors();
        updateTeamChipLabel();
    }

    private void refreshBuddyStatusPill() {
        TextView pill = findViewById(R.id.con_buddy_status);
        if (pill == null) return;
        boolean acc = BuddyAccessibilityService.isConnected();
        boolean bub = FloatingBubbleService.isRunning();
        boolean mcp = BuddyMcpServer.isRunning();
        String s = (mcp ? "● MCP :8765" : "○ MCP")
                + (acc ? " · Phone ON" : " · Phone OFF")
                + (bub ? " · Bubble ON" : "")
                + " · Setup";
        pill.setText(s);
        pill.setTextColor(acc ? BuddyTheme.ok(this) : BuddyTheme.textDim(this));
    }

    // ---- BuddyGuard.ApprovalUi (inline NEEDS YOUR OK card) ----

    @Override
    public void showApproval(BuddyGuard.ApprovalRequest req) {
        View card = findViewById(R.id.con_approval_card);
        if (card == null) return;
        currentApprovalId = req.id;
        ((TextView) findViewById(R.id.con_approval_title)).setText(req.title);
        ((TextView) findViewById(R.id.con_approval_detail)).setText(req.detail);
        EditText edit = findViewById(R.id.con_approval_edit);
        TextView chg = findViewById(R.id.con_approval_change);
        TextView app = findViewById(R.id.con_approval_approve);
        TextView den = findViewById(R.id.con_approval_deny);
        edit.setVisibility(View.GONE);
        edit.setText(req.editableValue != null ? req.editableValue : "");
        chg.setVisibility(req.editableValue != null ? View.VISIBLE : View.GONE);
        app.setText(R.string.buddy_approve);
        card.setVisibility(View.VISIBLE);

        den.setOnClickListener(v -> {
            card.setVisibility(View.GONE);
            req.resolve(BuddyGuard.Decision.deny("Denied by user"));
        });
        chg.setOnClickListener(v -> {
            edit.setVisibility(View.VISIBLE);
            edit.requestFocus();
            app.setText("Save & OK");
        });
        app.setOnClickListener(v -> {
            card.setVisibility(View.GONE);
            if (edit.getVisibility() == View.VISIBLE) {
                req.resolve(BuddyGuard.Decision.change(edit.getText().toString()));
            } else {
                req.resolve(BuddyGuard.Decision.approve());
            }
        });
    }

    @Override
    public void clearApproval(String id) {
        View card = findViewById(R.id.con_approval_card);
        if (card != null && (id == null || id.equals(currentApprovalId))) {
            card.setVisibility(View.GONE);
            currentApprovalId = null;
        }
    }

    /** كشف المهام البرمجية/البناء — عندئذٍ يعمل فريق الأبطال داخليًا وخفيةً. */
    private static boolean looksLikeTask(String text) {
        String t = text.toLowerCase(Locale.US);
        String[] keys = {"ابني", "ابنِ", "أنشئ", "انشئ", "اصنع", "صمم", "برمج", "اكتب تطبيق",
                "اكتب سكربت", "أنشئ تطبيق", "انشئ تطبيق", "build", "create", "develop",
                "make an app", "write an app", "write a script", "تطبيق ", "موقع ", "سكربت"};
        for (String k : keys) if (t.contains(k)) return true;
        return false;
    }

    private void setBusy(boolean b) {
        busy = b;
        findViewById(R.id.con_stop).setVisibility(b ? View.VISIBLE : View.GONE);
        View send = findViewById(R.id.con_send);
        send.setEnabled(!b);
        send.setAlpha(b ? 0.45f : 1f);
    }

    private void onStopClicked() {
        BuddyAccessibilityService.takeBackControl();
        Api.CANCEL.set(true);
        Toast.makeText(this, R.string.con_stopping, Toast.LENGTH_SHORT).show();
    }

    private void showMessageActions(int position) {
        final String[] m = messages.get(position);
        boolean isAi = m[0].equals("ai");
        List<String> opts = new ArrayList<>();
        opts.add(getString(R.string.search_copy));
        opts.add("🔊 Speak (TTS)");
        boolean canRegen = isAi && !busy && lastUserText != null
                && position == messages.size() - 1;
        if (canRegen) opts.add(getString(R.string.con_regen));
        new AlertDialog.Builder(this)
                .setTitle(isAi ? "HEROESGPT" : "Your message")
                .setItems(opts.toArray(new String[0]), (d, w) -> {
                    String pick = opts.get(w);
                    if (pick.equals(getString(R.string.con_regen))) {
                        regenerate();
                    } else if (pick.contains("Speak")) {
                        speakText(m[1]);
                    } else {
                        Utils.copy(this, m[1]);
                        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void regenerate() {
        if (busy || lastUserText == null) return;
        if (!messages.isEmpty() && messages.get(messages.size() - 1)[0].equals("ai")) {
            messages.remove(messages.size() - 1);
            adapter.notifyDataSetChanged();
        }
        if (lastWasTeam) runInternalTeam(lastUserText);
        else runDirect(lastUserText);
    }

    private void beginThinking() {
        Api.CANCEL.set(false);
        setBusy(true);
        ThinkingView th = findViewById(R.id.con_thinking);
        th.start();
    }

    private void endThinking() {
        ThinkingView th = findViewById(R.id.con_thinking);
        th.stop();
        setBusy(false);
    }

    private static boolean isStopped(Exception e) {
        return String.valueOf(e.getMessage()).contains("GENERATION_STOPPED");
    }

    // ===== Direct chat =====

    private void runDirect(String text) {
        beginThinking();
        final long startedAt = System.currentTimeMillis();
        final int ph = addAi("Thinking…");
        new Thread(() -> {
            String sys = systemFor();
            String ctx = buildChatContext(text);
            String lastErr = null;
            String out = null;
            for (int attempt = 0; attempt < 3 && out == null; attempt++) {
                Provider p = Orchestrator.pickProvider(this, agent, attempt);
                try {
                    out = Api.chatLive(p, sys, ctx, (header, partial) -> {
                        String tail = partial == null ? "" : partial;
                        if (tail.length() > LIVE_TAIL) tail = "…\n" + tail.substring(tail.length() - LIVE_TAIL);
                        updateAi(ph, tail);
                    });
                } catch (Exception e) {
                    if (isStopped(e)) break;
                    lastErr = e.getMessage() == null ? "خطأ غير معروف" : e.getMessage();
                    try { Thread.sleep(1200L * (attempt + 1)); } catch (InterruptedException ie) { }
                }
            }
            if (Api.CANCEL.get() && out == null) {
                updateAi(ph, getString(R.string.con_stopped));
            } else if (out != null) {
                updateAi(ph, out);
            } else {
                updateAi(ph, "⚠️ " + getString(R.string.chat_error, String.valueOf(lastErr)));
            }
            if (ph >= 0 && ph < messages.size() && messages.get(ph).length > 2) {
                messages.get(ph)[2] = currentModelLabel() + " · " + elapsed(startedAt);
            }
            ui.post(() -> {
                endThinking();
                adapter.notifyDataSetChanged();
                scrollChat();
                persistConversation();
            });
        }).start();
    }

    private String systemFor() {
        StringBuilder sb = new StringBuilder();
        if (section.equals("code")) {
            sb.append("أنت HEROESGPT ⚡ في قسم Programming المستقل — فريق برمجة وبناء تطبيقات متكامل. ")
              .append("حوّل الفكرة إلى بنية ملفات وكود كامل قابل للتشغيل، مع التصميم والاختبار وخطوات النشر. ")
              .append("ردّ بلغة المستخدم، واستخدم كتل ``` مع مسار كل ملف، ولا تترك placeholders.");
        } else {
            sb.append("أنت HEROESGPT ⚡ — وكيل ذكاء اصطناعي متطور يعمل داخل تطبيق HEROESGPT في قسم Chat المستقل. ")
              .append("تردد بلغة المستخدم نفسها (العربية غالبًا)، بإجابات دقيقة ومنظمة واحترافية بدون حشو. ")
              .append("عند كتابة كود، ضعه داخل كتل ``` بشكل صحيح مع تحديد اللغة.");
        }
        if (!selectedSkills.isEmpty()) {
            sb.append("\n\nEnabled skills for this chat: ").append(joinSkills()).append(".");
        }
        sb.append(styleFor(Orchestrator.currentMode(this)));
        return sb.toString();
    }

    private static String styleFor(String m) {
        if (Orchestrator.MODE_FAST.equals(m)) {
            return "\n\n⚡ أسلوب الرد: سريع ومباشر ودقيق، بدون شروحات طويلة.";
        }
        if (Orchestrator.MODE_DEEP.equals(m)) {
            return "\n\n🧠 أسلوب الرد: تفكير عميق — حلّل بهدوء، خطط خطواتك، أنجز بأعلى جودة، راجع نفسك، ثم أخرج النتيجة النهائية فقط.";
        }
        return "\n\n⚖️ أسلوب الرد: متوازن — فكرة قصيرة قبل الإجابة ثم إنجاز بإيجاز محترف.";
    }

    private String buildChatContext(String latest) {
        StringBuilder sb = new StringBuilder("المحادثة حتى الآن:\n\n");
        int end = messages.size();
        if (end > 0 && messages.get(end - 1)[0].equals("user")
                && messages.get(end - 1)[1].equals(latest)) end--;
        for (int i = 0; i < end; i++) {
            String[] m = messages.get(i);
            if (m[0].equals("ai") && m[1].startsWith("⚡ HEROESGPT • ")) continue;
            sb.append(m[0].equals("user") ? "المستخدم: " : "HEROESGPT: ")
              .append(m[1].length() > 2000 ? m[1].substring(0, 2000) + "…" : m[1])
              .append("\n\n");
            if (sb.length() > 12000) break;
        }
        sb.append("المستخدم: ").append(latest)
          .append("\n\nردّ على آخر رسالة للمستخدم ردًّا مباشرًا كـ HEROESGPT.");
        return sb.toString();
    }

    // ===== Internal team =====

    private void runInternalTeam(String goal) {
        beginThinking();
        final int ph = addAi("Thinking…");
        new Thread(() -> {
            final List<Hero> heroes = Stores.heroes(this);
            Hero planner = heroes.size() > 0 ? heroes.get(0) : Hero.make("🧠", "المخطط", "");
            Hero builder = heroes.size() > 1 ? heroes.get(1) : Hero.make("🛠", "الباني", "");
            Hero reviewer = heroes.size() > 2 ? heroes.get(heroes.size() - 1) : Hero.make("🎓", "المراجع", "");
            final String modeStyle = styleFor(Orchestrator.currentMode(this));

            StringBuilder ctx = new StringBuilder("مهمة المستخدم:\n").append(goal).append("\n\n");
            String plan = stepAgent(ph, planner, "خطط المهمة بدقة: المتطلبات، البنية، الملفات، خطوات التنفيذ. كن مختصرًا ومحترفًا.",
                    goal, ctx, modeStyle, "المخطط");
            if (plan != null && ctx.length() < CTX_TOTAL_BUDGET) {
                ctx.append("--- الخطة ---\n").append(trim(plan)).append("\n\n");
            }
            if (Api.CANCEL.get()) { finishTeam(ph, null, plan, null); return; }

            String build = stepAgent(ph, builder, "نفّذ الخطة: اكتب كل الملفات/الكود كاملًا جاهزًا للتشغيل داخل كتل ``` مع تحديد مسار كل ملف.",
                    goal, ctx, modeStyle, "الباني");
            if (build != null && ctx.length() < CTX_TOTAL_BUDGET) {
                ctx.append("--- التنفيذ ---\n").append(trim(build)).append("\n\n");
            }
            if (Api.CANCEL.get()) { finishTeam(ph, null, plan, build); return; }

            String review = stepAgent(ph, reviewer, "راجع التنفيذ: أخطاء، تحسينات، ملاحظات نهائية قصيرة. إن كان سليمًا قل ذلك.",
                    goal, ctx, modeStyle, "المراجع");

            finishTeam(ph, review, plan, build);
        }).start();
    }

    private String stepAgent(int ph, Hero h, String rolePrompt,
                             String goal, StringBuilder ctx, String modeStyle, String stageLabel) {
        ui.post(() -> updateAi(ph, "Thinking…"));
        StringBuilder prompt = new StringBuilder();
        prompt.append("مهمة المستخدم:\n").append(goal).append("\n\n");
        if (ctx.length() < CTX_TOTAL_BUDGET) {
            prompt.append("سياق العمل:\n").append(ctx).append("\n");
        }
        prompt.append("\nدورك: ").append(rolePrompt)
              .append("\nأنت الآن ").append(h.name).append(" في فريق HEROESGPT الداخلي. أنجز دورك بأعلى جودة وبنفس لغة المستخدم.")
              .append(modeStyle);

        String out = null;
        String lastErr = null;
        for (int a = 0; a < 3 && out == null; a++) {
            Provider p = Orchestrator.pickProvider(this, h, a);
            try {
                out = Api.chatLive(p, h.system, prompt.toString(), null);
            } catch (Exception e) {
                if (isStopped(e)) break;
                lastErr = e.getMessage() == null ? "خطأ غير معروف" : e.getMessage();
                try { Thread.sleep(1200L * (a + 1)); } catch (InterruptedException ie) { }
            }
        }
        if (out == null && !Api.CANCEL.get()) {
            final String e0 = lastErr;
            ui.post(() -> updateAi(ph, "⚠️ " + getString(R.string.chat_error, String.valueOf(e0))));
        }
        return out;
    }

    private void finishTeam(int ph, String review, String plan, String build) {
        StringBuilder finalOut = new StringBuilder();
        if (Api.CANCEL.get()) {
            finalOut.append(getString(R.string.con_stopped));
            if (build != null) finalOut.append("\n\n--- ما أُنجز قبل الإيقاف ---\n").append(build);
        } else if (build != null) {
            if (plan != null && plan.length() <= 1200) {
                finalOut.append("📋 الخطة:\n").append(plan).append("\n\n");
            }
            finalOut.append(build);
            if (review != null && review.length() <= 800) {
                finalOut.append("\n\n🎓 مراجعة نهائية:\n").append(review);
            }
            finalOut.append("\n\n⚙️ ").append(getString(R.string.con_team_note));
        } else {
            finalOut.append("⚠️ ").append(getString(R.string.chat_error, "تعذّر إنجاز المهمة — حاول مجددًا"));
        }
        final String out = finalOut.toString();
        ui.post(() -> {
            updateAi(ph, out);
            endThinking();
            adapter.notifyDataSetChanged();
            scrollChat();
            persistConversation();
        });
    }

    private static String trim(String s) {
        return s.length() > CTX_STEP_BUDGET ? s.substring(0, CTX_STEP_BUDGET) + "…\n[اقتُطع جزء لطول النص]" : s;
    }

    private int addAi(String text) {
        messages.add(new String[]{"ai", text, ""});
        ui.post(() -> { adapter.notifyDataSetChanged(); scrollChat(); });
        return messages.size() - 1;
    }

    private void updateAi(int idx, String text) {
        if (idx >= 0 && idx < messages.size()) {
            messages.get(idx)[1] = text;
            ui.post(() -> { adapter.notifyDataSetChanged(); scrollChat(); });
        }
    }

    private void setAiMeta(int idx, String meta) {
        if (idx >= 0 && idx < messages.size() && messages.get(idx).length > 2) {
            messages.get(idx)[2] = meta;
            ui.post(() -> adapter.notifyDataSetChanged());
        }
    }

    private String currentModelLabel() {
        if ("auto".equals(agent.providerId)) return "NEXUS AUTO";
        for (Provider p : Stores.providers(this)) {
            if (p.id.equals(agent.providerId)) {
                return p.model == null || p.model.trim().isEmpty() ? p.name : p.model;
            }
        }
        return "Auto";
    }

    private static String elapsed(long startedAt) {
        double seconds = (System.currentTimeMillis() - startedAt) / 1000.0;
        return String.format(Locale.US, "%.1fs", seconds);
    }

    private void scrollChat() {
        if (!chatStarted) return;
        ListView list = findViewById(R.id.con_list);
        if (list != null && adapter != null && adapter.getCount() > 0) {
            list.setSelection(adapter.getCount() - 1);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ===== Message rendering =====

    private static String detectFileName(String text) {
        if (text == null) return null;
        Matcher matcher = FILE_PATTERN.matcher(text);
        if (matcher.find()) return matcher.group(1).trim();
        return null;
    }

    private static String displayAiText(String text) {
        if (text == null) return "";
        return text.replace("⚡ HEROESGPT • يفكّر…", "Thinking…")
                .replace("⚡ HEROESGPT • ⏳ يكتب الآن…\n\n", "");
    }

    private class ConsoleAdapter extends BaseAdapter {
        @Override public int getCount() { return messages.size(); }
        @Override public Object getItem(int position) { return messages.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int position) {
            return messages.get(position)[0].equals("user") ? 0 : 1;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            String[] m = messages.get(position);
            boolean user = m[0].equals("user");
            if (user) {
                View row = convertView;
                if (row == null) row = LayoutInflater.from(ConsoleActivity.this)
                        .inflate(R.layout.item_message_user, parent, false);
                ((TextView) row.findViewById(R.id.msg_user)).setText(m[1]);
                return row;
            }

            View row = convertView;
            if (row == null) row = LayoutInflater.from(ConsoleActivity.this)
                    .inflate(R.layout.item_message_ai, parent, false);
            TextView thought = row.findViewById(R.id.msg_thought);
            TextView body = row.findViewById(R.id.msg_ai);
            TextView meta = row.findViewById(R.id.msg_meta);
            TextView reasoning = row.findViewById(R.id.msg_reasoning);
            body.setText(displayAiText(m[1]));
            String metaText = m.length > 2 && m[2] != null ? m[2] : "";
            meta.setText(metaText);
            meta.setVisibility(metaText.isEmpty() ? View.GONE : View.VISIBLE);
            reasoning.setVisibility(expandedThoughts.contains(position) ? View.VISIBLE : View.GONE);
            body.setVisibility(View.VISIBLE);
            thought.setOnClickListener(v -> {
                if (expandedThoughts.contains(position)) expandedThoughts.remove(position);
                else expandedThoughts.add(position);
                notifyDataSetChanged();
            });

            String fileName = detectFileName(m[1]);
            View fileCard = row.findViewById(R.id.msg_file_card);
            if (fileName != null) {
                fileCard.setVisibility(View.VISIBLE);
                ((TextView) row.findViewById(R.id.msg_file_name)).setText(fileName);
                ((TextView) row.findViewById(R.id.msg_file_type)).setText(fileType(fileName));
                if (!workspaceFiles.contains(fileName)) workspaceFiles.add(fileName);
                workspaceContents.put(fileName, m[1]);
                row.findViewById(R.id.msg_file_open).setOnClickListener(v -> showWorkspaceSheet());
            } else {
                fileCard.setVisibility(View.GONE);
            }
            return row;
        }
    }
}