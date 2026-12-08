package com.heroes.gpt;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** PROJECT OMEGA command surface — nine real source integrations and one executable tool fabric. */
public class OmegaActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NexusUi.BG);
        setContentView(root);

        LinearLayout header = NexusUi.row(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(NexusUi.dp(this, 10), NexusUi.dp(this, 10),
                NexusUi.dp(this, 18), NexusUi.dp(this, 8));
        root.addView(header, NexusUi.matchWrap(this));
        header.addView(NexusUi.backButton(this));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(NexusUi.dp(this, 6), 0, 0, 0);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        titles.addView(NexusUi.text(this, "HEROES CORE TOOLS", 20, NexusUi.TEXT, true));
        TextView sub = NexusUi.text(this, "ANDROIDHARNESS × NINE REPOSITORIES", 9.5f, NexusUi.CYAN, true);
        sub.setLetterSpacing(0.10f);
        titles.addView(sub);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(NexusUi.dp(this, 14), NexusUi.dp(this, 4),
                NexusUi.dp(this, 14), NexusUi.dp(this, 40));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        FrameLayout hero = new FrameLayout(this);
        hero.setBackground(NexusUi.gradient(0xFF15214B, 0xFF071F35, 28, this));
        hero.setPadding(NexusUi.dp(this, 22), NexusUi.dp(this, 22),
                NexusUi.dp(this, 22), NexusUi.dp(this, 22));
        content.addView(hero, NexusUi.matchWrap(this));
        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.VERTICAL);
        hero.addView(hc, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView eyebrow = NexusUi.text(this, "CENTRAL AGENT RUNTIME · v11.0", 10,
                NexusUi.MINT, true);
        eyebrow.setLetterSpacing(0.12f);
        hc.addView(eyebrow);
        TextView title = NexusUi.text(this, "AndroidHarness is the core.\nNine systems. One executable fabric.", 25,
                NexusUi.TEXT, true);
        title.setPadding(0, NexusUi.dp(this, 10), 0, NexusUi.dp(this, 10));
        hc.addView(title);
        hc.addView(NexusUi.text(this,
                "Plan, act, explore, review and swarm through real native tools. Source-backed memory, voice, coding, knowledge, finance, security and Phantom auditing — online or offline.",
                12.5f, NexusUi.MUTED, false));
        TextView stats = NexusUi.text(this, "9 REPOS  ·  " + OmegaTools.count()
                        + " TOOLS  ·  " + NexusCatalog.load(this).size() + " MODELS  ·  "
                        + OmegaTools.sourceFileCount(this) + " SOURCE FILES",
                10, NexusUi.CYAN, true);
        stats.setLetterSpacing(0.04f);
        stats.setPadding(0, NexusUi.dp(this, 16), 0, 0);
        hc.addView(stats);

        LinearLayout primary = NexusUi.row(this);
        primary.setPadding(0, NexusUi.dp(this, 12), 0, 0);
        content.addView(primary, NexusUi.matchWrap(this));
        action(primary, "AGENT CORE", NexusUi.CYAN, v ->
                startActivity(new Intent(this, OmegaAgentActivity.class)));
        action(primary, OmegaTools.count() + " TOOLS", NexusUi.VIOLET, v ->
                startActivity(new Intent(this, OmegaToolsActivity.class)));
        LinearLayout secondary = NexusUi.row(this);
        secondary.setPadding(0, NexusUi.dp(this, 8), 0, 0);
        content.addView(secondary, NexusUi.matchWrap(this));
        action(secondary, "HEROES MODELS", NexusUi.GOLD, v ->
                startActivity(new Intent(this, NexusActivity.class)));
        action(secondary, "SOURCE VAULT", NexusUi.MINT, v -> openVault("", "", "HEROES Source Vault"));

        content.addView(NexusUi.section(this, "18 INTERNAL HEROES TOOLS · AUTO-ACTIVE"));
        String[][] modules = {
                {"Agent Core", "agent"}, {"Tool Fabric", "tools"},
                {"Model Router", "route"}, {"Model Telemetry", "stats"},
                {"Echo Memory", "echo"}, {"RCLI Doctor", "rcli"},
                {"Harness Replay", "replay"}, {"Rover Board", "rover"},
                {"Knowledge RAG", "knowledge"}, {"Finance Lab", "finance"},
                {"Security Ops", "security"}, {"Phantom Lab", "phantom"},
                {"Voice Console", "voice"}, {"Source Vault", "vault"},
                {"Model Arena", "arena"}, {"Checkpoints", "checkpoints"},
                {"Event Stream", "events"}, {"Model Nexus", "nexus"}
        };
        for (int i = 0; i < modules.length; i += 2) {
            LinearLayout row = NexusUi.row(this);
            row.setPadding(0, NexusUi.dp(this, 3), 0, NexusUi.dp(this, 3));
            content.addView(row, NexusUi.matchWrap(this));
            moduleButton(row, modules[i][0], modules[i][1]);
            if (i + 1 < modules.length) moduleButton(row, modules[i + 1][0], modules[i + 1][1]);
        }

        content.addView(NexusUi.section(this, "NINE INTEGRATED REPOSITORIES"));
        repo(content, "AndroidHarness", "CENTRAL RUNTIME", "Plan/Act/Explore/Review/Swarm, subagents, checkpoints, model routing, source vault and streaming tool events.",
                "Sanuu7/AndroidHarness", ANDROID_COLOR, true);
        repo(content, "Echo", "LOCAL MEMORY", "Markdown library, grounded Q&A, durable memory, organization and social draft outbox.",
                "hari8421/Echo", NexusUi.CYAN, false);
        repo(content, "RCLI", "MODEL CLI", "Wally command parsing, model routing, endpoint profiles and real diagnostics.",
                "RunanywhereAI/RCLI", NexusUi.VIOLET, false);
        repo(content, "The harness", "AGENT ENVIRONMENT", "Environment diagnostics, tool-backed runs and persistent event replay.",
                "EvolvingLMMs-Lab/the-harness", NexusUi.MINT, false);
        repo(content, "Rover", "DEV AGENT MANAGER", "Persistent engineering tasks, assignment, review states and cycle-time metrics.",
                "endorhq/rover", NexusUi.GOLD, false);
        repo(content, "WeKnora", "RAG + KNOWLEDGE", "Chunk ingestion, cited retrieval, hybrid source search and knowledge graphs.",
                "Tencent/WeKnora", NexusUi.CYAN, false);
        repo(content, "FinRobot", "FINANCE", "DCF, ratios, risk, portfolio concentration and reproducible research worksheets.",
                "AI4Finance-Foundation/FinRobot", NexusUi.MINT, false);
        repo(content, "cursor-security-automation", "SECURITY OPS", "Secret findings, dedupe, severity routing and SARIF 2.1.0 export.",
                "mcpeak/cursor-security-automation", NexusUi.DANGER, false);
        repo(content, "phantom-lang", "CODE INTEGRITY", "Trojan Source scans, invisible stripping, provenance and instruction validation.",
                "alok-108/phantom", NexusUi.VIOLET, false);

        content.addView(NexusUi.section(this, "ANDROIDHARNESS · RUNNABLE ORIGINAL SOURCE"));
        runnable(content, "Harness rich-text renderer",
                "Open the original HTML from the compressed AndroidHarness archive and run it in the in-app secure preview.",
                "Sanuu7_AndroidHarness/app/src/main/assets/richtext/index.html", "index.html");
        runnable(content, "Harness editor host",
                "Inspect the original JavaScript bridge used by AndroidHarness editor tools.",
                "Sanuu7_AndroidHarness/app/src/main/assets/editor-tools/host.js", "host.js");
    }

    private static final int ANDROID_COLOR = 0xFF4DDDFF;

    private void action(LinearLayout row, String label, int color, View.OnClickListener click) {
        TextView b = NexusUi.button(this, label, false);
        b.setTextSize(11);
        b.setTextColor(color);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMarginEnd(NexusUi.dp(this, 6));
        row.addView(b, lp);
    }

    private void moduleButton(LinearLayout row, String label, String target) {
        TextView b = NexusUi.button(this, label, false);
        b.setTextSize(10);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(v -> openModule(target));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMarginEnd(NexusUi.dp(this, 5));
        row.addView(b, lp);
    }

    private void openModule(String target) {
        Intent i;
        switch (target) {
            case "agent": i = new Intent(this, OmegaAgentActivity.class); break;
            case "tools": i = new Intent(this, OmegaToolsActivity.class); break;
            case "route": i = runner("harness.model_route"); break;
            case "stats": i = runner("harness.model_stats"); break;
            case "echo": i = filtered(OmegaTools.ECHO); break;
            case "rcli": i = runner("rcli.doctor"); break;
            case "replay": i = runner("the_harness.replay.list"); break;
            case "rover": i = runner("rover.board"); break;
            case "knowledge": i = filtered(OmegaTools.WEKNORA); break;
            case "finance": i = filtered(OmegaTools.FINROBOT); break;
            case "security": i = filtered(OmegaTools.CURSOR_SECURITY); break;
            case "phantom": i = filtered(OmegaTools.PHANTOM); break;
            case "voice":
                i = new Intent(this, OmegaAgentActivity.class);
                i.putExtra("voice", true);
                break;
            case "vault": i = new Intent(this, RepoLibraryActivity.class);
                i.putExtra("repo_title", "OMEGA Source Vault");
                break;
            case "arena": i = new Intent(this, ArenaActivity.class); break;
            case "checkpoints": i = runner("harness.checkpoint.list"); break;
            case "events": i = runner("harness.run_events"); break;
            default: i = new Intent(this, NexusActivity.class); break;
        }
        startActivity(i);
    }

    private Intent runner(String tool) {
        Intent i = new Intent(this, OmegaToolRunnerActivity.class);
        i.putExtra("tool_id", tool);
        return i;
    }

    private Intent filtered(String repo) {
        Intent i = new Intent(this, OmegaToolsActivity.class);
        i.putExtra("repo", repo);
        return i;
    }

    private void repo(LinearLayout parent, String name, String role, String desc, String source,
                      int color, boolean central) {
        LinearLayout card = NexusUi.card(this);
        card.setBackground(NexusUi.rounded(central ? 0xFF122943 : NexusUi.SURFACE, 18, this,
                central ? color : NexusUi.STROKE, central ? 1.4f : 1));
        NexusUi.margins(card, this, 0, 0, 0, 9);
        parent.addView(card, NexusUi.matchWrap(this));
        LinearLayout row = NexusUi.row(this);
        card.addView(row, NexusUi.matchWrap(this));
        TextView icon = NexusUi.text(this, central ? "⬡" : "◈", 27, color, true);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(NexusUi.dp(this, 44),
                NexusUi.dp(this, 44)));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(NexusUi.dp(this, 7), 0, 0, 0);
        row.addView(box, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        box.addView(NexusUi.text(this, name, 15, NexusUi.TEXT, true));
        TextView r = NexusUi.text(this, role, 9, color, true);
        r.setLetterSpacing(0.08f);
        r.setPadding(0, NexusUi.dp(this, 3), 0, 0);
        box.addView(r);
        TextView d = NexusUi.text(this, desc, 11.5f, NexusUi.MUTED, false);
        d.setPadding(0, NexusUi.dp(this, 7), 0, 0);
        card.addView(d);
        TextView open = NexusUi.text(this, "OPEN CAPABILITIES  →", 9.5f, color, true);
        open.setPadding(0, NexusUi.dp(this, 10), 0, 0);
        card.addView(open);
        card.setOnClickListener(v -> {
            Intent i = new Intent(this, OmegaToolsActivity.class);
            i.putExtra("repo", name);
            startActivity(i);
        });
        card.setOnLongClickListener(v -> {
            openVault("", source, name + " Source");
            return true;
        });
    }

    private void runnable(LinearLayout parent, String name, String desc, String path, String title) {
        LinearLayout card = NexusUi.card(this);
        NexusUi.margins(card, this, 0, 0, 0, 8);
        parent.addView(card, NexusUi.matchWrap(this));
        card.addView(NexusUi.text(this, name, 14, NexusUi.TEXT, true));
        TextView d = NexusUi.text(this, desc, 11.5f, NexusUi.MUTED, false);
        d.setPadding(0, NexusUi.dp(this, 5), 0, NexusUi.dp(this, 9));
        card.addView(d);
        card.addView(NexusUi.text(this, "OPEN & RUN  ↗", 10, NexusUi.MINT, true));
        card.setOnClickListener(v -> {
            Intent i = new Intent(this, SourcePanelActivity.class);
            i.putExtra("mode", "repoasset");
            i.putExtra("asset_path", "repos/" + path);
            i.putExtra("title", title);
            startActivity(i);
        });
    }

    private void openVault(String prefix, String source, String title) {
        Intent i = new Intent(this, RepoLibraryActivity.class);
        i.putExtra("repo_prefix", prefix);
        i.putExtra("repo_source", source);
        i.putExtra("repo_title", title);
        startActivity(i);
    }
}