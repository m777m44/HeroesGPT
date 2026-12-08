package com.heroes.gpt;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/** AndroidHarness × Sanuu7 — مركز الدمج والمصادر داخل HEROESGPT. */
public class HarnessActivity extends Activity {

    private int repoCount;
    private int fileCount;
    private long totalBytes;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        readStats();
        build();
    }

    private void readStats() {
        JSONArray projects = SourceFiles.repoProjects(this);
        for (int i = 0; i < projects.length(); i++) {
            JSONObject p = projects.optJSONObject(i);
            if (p == null || !p.optString("source", "").startsWith("Sanuu7/")) continue;
            repoCount++;
            fileCount += p.optInt("count", 0);
            totalBytes += p.optLong("bytes", 0);
        }
    }

    private void build() {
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
        titles.setPadding(NexusUi.dp(this, 4), 0, 0, 0);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView hhTitle = NexusUi.text(this, "HEROES // HARNESS", 19, NexusUi.TEXT, true);
        hhTitle.setContentDescription("NEXUS // HARNESS");
        titles.addView(hhTitle);
        TextView sub = NexusUi.text(this, "HEROES AGENTS INTEGRATION · SOURCE TO SURFACE", 9.5f,
                NexusUi.VIOLET, true);
        sub.setLetterSpacing(0.11f);
        titles.addView(sub);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(NexusUi.dp(this, 14), NexusUi.dp(this, 4),
                NexusUi.dp(this, 14), NexusUi.dp(this, 34));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        FrameLayout hero = new FrameLayout(this);
        hero.setBackground(NexusUi.gradient(0xFF171C3D, 0xFF0C3440, 28, this));
        hero.setPadding(NexusUi.dp(this, 22), NexusUi.dp(this, 22),
                NexusUi.dp(this, 22), NexusUi.dp(this, 22));
        content.addView(hero, NexusUi.matchWrap(this));
        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.VERTICAL);
        hero.addView(hc, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView eyebrow = NexusUi.text(this, "ANDROIDHARNESS × HEROESGPT", 10,
                NexusUi.MINT, true);
        eyebrow.setLetterSpacing(0.14f);
        hc.addView(eyebrow);
        TextView title = NexusUi.text(this, "A complete engineering\necosystem, inside one app.", 28,
                NexusUi.TEXT, true);
        title.setPadding(0, NexusUi.dp(this, 10), 0, NexusUi.dp(this, 9));
        hc.addView(title);
        hc.addView(NexusUi.text(this,
                "Agent runtime · model fabric · terminal · local models · 9Router · GPU runtime · browser · memory · MCP · plugins · source vault.",
                12.5f, NexusUi.MUTED, false));
        TextView counter = NexusUi.text(this,
                repoCount + " REPOSITORIES   ·   " + fileCount + " FILES   ·   "
                        + human(totalBytes) + " SOURCE",
                10.5f, NexusUi.CYAN, true);
        counter.setLetterSpacing(0.06f);
        counter.setPadding(0, NexusUi.dp(this, 16), 0, 0);
        hc.addView(counter);

        LinearLayout actions = NexusUi.row(this);
        actions.setPadding(0, NexusUi.dp(this, 12), 0, 0);
        content.addView(actions, NexusUi.matchWrap(this));
        addAction(actions, "HEROES MODELS", NexusUi.CYAN, v ->
                startActivity(new Intent(this, NexusActivity.class)));
        addAction(actions, "AGENT HEROES", NexusUi.VIOLET, v ->
                startActivity(new Intent(this, AgentHeroesActivity.class)));
        LinearLayout actions2 = NexusUi.row(this);
        actions2.setPadding(0, NexusUi.dp(this, 8), 0, 0);
        content.addView(actions2, NexusUi.matchWrap(this));
        addAction(actions2, "SOURCE VAULT", NexusUi.MINT, v -> openVault("Sanuu7/", ""));
        addAction(actions2, "PUTER AI", NexusUi.GOLD, v ->
                startActivity(new Intent(this, PuterActivity.class)));

        LinearLayout actions3 = NexusUi.row(this);
        actions3.setPadding(0, NexusUi.dp(this, 8), 0, 0);
        content.addView(actions3, NexusUi.matchWrap(this));
        addAction(actions3, "HEROES TOOLS", NexusUi.CYAN, v ->
                startActivity(new Intent(this, OmegaActivity.class)));
        addAction(actions3, "AGENT CORE", NexusUi.VIOLET, v ->
                startActivity(new Intent(this, OmegaAgentActivity.class)));

        LinearLayout actions4 = NexusUi.row(this);
        actions4.setPadding(0, NexusUi.dp(this, 8), 0, 0);
        content.addView(actions4, NexusUi.matchWrap(this));
        addAction(actions4, "HEROES STUDIO", NexusUi.CYAN, v ->
                startActivity(new Intent(this, TitanActivity.class)));
        addAction(actions4, "HEROES SOURCE", NexusUi.GOLD, v -> openVault("dark-ps_Titan/", ""));

        content.addView(NexusUi.section(this, "HEROES CORE · INTEGRATED SYSTEMS"));
        TextView omegaIntro = NexusUi.text(this,
                "AndroidHarness remains the central runtime. Echo, RCLI, The harness, Rover, WeKnora, FinRobot, cursor-security-automation and phantom-lang are connected to the same executable tool fabric, source vault, voice and model routing.",
                12, NexusUi.MUTED, false);
        omegaIntro.setPadding(0, 0, 0, NexusUi.dp(this, 12));
        content.addView(omegaIntro);
        addOmegaRepo(content, "HEROES Studio Workspace", "dark-ps_Titan",
                "Web workspace (23 languages, RTL, 10 TGS animations), Cloudflare WS models, 1,002 skills, 19 native tools, HTTP/SSE MCP, API Builder & encrypted backups.");
        addOmegaRepo(content, "Echo", "hari8421_Echo", "Documents, durable memory and cited local Q&A.");
        addOmegaRepo(content, "RCLI", "RunanywhereAI_RCLI", "Model routing, endpoint profiles and CLI intent parsing.");
        addOmegaRepo(content, "The harness", "EvolvingLMMs-Lab_the-harness", "Environment runs, events and replay.");
        addOmegaRepo(content, "Rover", "endorhq_rover", "Persistent engineering task orchestration.");
        addOmegaRepo(content, "WeKnora", "Tencent_WeKnora", "RAG, cited retrieval, hybrid search and graphs.");
        addOmegaRepo(content, "FinRobot", "AI4Finance-Foundation_FinRobot", "Deterministic valuation, risk and portfolio analytics.");
        addOmegaRepo(content, "cursor-security-automation", "mcpeak_cursor-security-automation", "Findings, routing and SARIF export.");
        addOmegaRepo(content, "phantom-lang", "alok-108_phantom", "Trojan Source, provenance and instruction validation.");

        content.addView(NexusUi.section(this, "REPOSITORY VAULT · 9 SOURCES"));
        addRepository(content, "AndroidHarness", "Flagship agent runtime · 75 documented systems",
                "Sanuu7/AndroidHarness");
        addRepository(content, "AndroidHarness CLI", "Termux/Node agent CLI · binaries and source",
                "Sanuu7/AndroidHarnessCLI");
        addRepository(content, "9Router", "Local AI gateway · providers, combos and usage analytics",
                "Sanuu7/9router");
        addRepository(content, "AH GPU Runtime", "Vulkan/llama.cpp acceleration runtime",
                "Sanuu7/AH-GPU-Runtime");
        addRepository(content, "Lindroid", "Linux-on-Android integration and native libraries",
                "Sanuu7/lindroid");
        addRepository(content, "WoodyCut", "Video/media tooling source", "Sanuu7/WoodyCut");
        addRepository(content, "Proxy Checker Pro", "Proxy validation and network tooling",
                "Sanuu7/proxy-checker-pro");
        addRepository(content, "Arch ZSH Utils", "Shell environment utilities", "Sanuu7/archzshutils");
        addRepository(content, "Discord Beta Builds", "Official beta distribution channel",
                "Sanuu7/ahdiscordbetatestbuilds");

        content.addView(NexusUi.section(this, "CAPABILITY MODULES · TAP TO INSPECT"));
        addModule(content, "01", "Adaptive thinking", "Per-model reasoning efforts, native protocol fields, timing and output budgets.",
                "17-reasoning-and-thinking-levels.md", NexusUi.VIOLET);
        addModule(content, "02", "Streaming fallback", "Retry policy, provider fallback chains, free-limit handling and recovery.",
                "18-streaming-retries-and-fallback.md", NexusUi.CYAN);
        addModule(content, "03", "Agent runtime", "Run lifecycle, verification evidence, goal judging and resumable execution.",
                "14-agent-execution-engine.md", NexusUi.MINT);
        addModule(content, "04", "Subagents", "Specialist child runs with independent models and task control.",
                "19-subagents.md", NexusUi.GOLD);
        addModule(content, "05", "Tool framework", "Typed tool schemas, approvals, permissions and background processes.",
                "33-tool-framework-and-permissions.md", NexusUi.CYAN);
        addModule(content, "06", "Code intelligence", "CodeGraph, repository maps, language servers and workspace search.",
                "44-codegraph-repo-map-and-code-search.md", NexusUi.VIOLET);
        addModule(content, "07", "Browser & research", "Search backends, structured pages, screenshots and web previews.",
                "40-web-research-and-search-backends.md", NexusUi.MINT);
        addModule(content, "08", "Memory & context", "Universal memory, project notes, compaction and context hygiene.",
                "16-context-management-and-compaction.md", NexusUi.GOLD);
        addModule(content, "09", "MCP & plugins", "MCP transports, OAuth, skills, slash commands and sandboxed plugins.",
                "57-mcp-client-manager.md", NexusUi.CYAN);
        addModule(content, "10", "Secure execution", "Shell policy, secret redaction, approvals and workspace trust.",
                "35-shell-policy-and-secret-redaction.md", NexusUi.DANGER);
        addModule(content, "11", "Local model runtime", "GGUF metadata, llama.cpp, GPU backends, benchmarks and telemetry.",
                "32-local-models-and-9router.md", NexusUi.VIOLET);
        addModule(content, "12", "Encrypted persistence", "Room, backups, encryption, checkpoints, undo and file history.",
                "69-backups-and-encryption.md", NexusUi.MINT);

        content.addView(NexusUi.section(this, "HARNESS TOOLKIT · LAUNCH A WORKFLOW"));
        addWorkflow(content, "DEEP RESEARCH", "Multi-source investigation with citations and open questions.",
                "Research this topic rigorously. Return sourced findings, compare sources, and list open questions: ",
                "chat", NexusUi.CYAN);
        addWorkflow(content, "CODE REVIEW", "Architecture, correctness, security and test review.",
                "Review the following project or code for correctness, security, performance, and maintainability. Produce a prioritized fix plan and tests: ",
                "code", NexusUi.VIOLET);
        addWorkflow(content, "AGENT BUILD", "Send a full product brief to the 10-agent team.",
                "Design and deliver a complete, polished product for this brief: ", "agents", NexusUi.MINT);
        addWorkflow(content, "SECURITY AUDIT", "Threat model, trust boundaries and defensive remediation.",
                "Perform a defensive security audit. Identify trust boundaries, vulnerabilities, and concrete remediations without executing harmful actions: ",
                "code", NexusUi.GOLD);

        content.addView(NexusUi.section(this, "ON-DEVICE MODEL RECIPES · RESEARCH LAB"));
        TextView localNote = NexusUi.text(this,
                "Source-backed GGUF recommendations from AndroidHarness. These cards expose model metadata and source; HEROESGPT does not claim to include the native local inference engine.",
                11.5f, NexusUi.MUTED, false);
        localNote.setPadding(NexusUi.dp(this, 4), 0, NexusUi.dp(this, 4), NexusUi.dp(this, 10));
        content.addView(localNote);
        addLocalModel(content, "Qwen 3 0.6B", "484 MB · 3 GB RAM · 40K context", "https://huggingface.co/bartowski/Qwen_Qwen3-0.6B-GGUF");
        addLocalModel(content, "Qwen 3 1.7B", "1.28 GB · 4 GB RAM · 40K context", "https://huggingface.co/bartowski/Qwen_Qwen3-1.7B-GGUF");
        addLocalModel(content, "Qwen 3 4B", "2.50 GB · 6 GB RAM · 40K context", "https://huggingface.co/Qwen/Qwen3-4B-GGUF");
        addLocalModel(content, "Qwen 2.5 Coder 1.5B", "1.12 GB · 4 GB RAM · coding", "https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF");
        addLocalModel(content, "SmolLM2 360M", "271 MB · 2 GB RAM · compact chat", "https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF");
        addLocalModel(content, "SmolLM2 1.7B", "1.06 GB · 4 GB RAM · compact chat", "https://huggingface.co/bartowski/SmolLM2-1.7B-Instruct-GGUF");

        content.addView(NexusUi.section(this, "RUNNABLE SOURCE · ANDROIDHARNESS"));
        addRunnableSource(content,
                "Harness rich-text renderer",
                "Open the original HTML from the compressed Sanuu7 archive, then tap ▶ to run it in the secure in-app preview.",
                "Sanuu7_AndroidHarness/app/src/main/assets/richtext/index.html",
                "index.html");
        addRunnableSource(content,
                "Harness editor host",
                "Inspect the original JavaScript bridge used by the AndroidHarness editor tools.",
                "Sanuu7_AndroidHarness/app/src/main/assets/editor-tools/host.js",
                "host.js");

        content.addView(NexusUi.section(this, "INTEGRATION INTEGRITY"));
        LinearLayout integrity = NexusUi.card(this);
        integrity.addView(NexusUi.text(this, "LEGAL · KEYLESS · VERIFIABLE", 11,
                NexusUi.MINT, true));
        TextView integrityBody = NexusUi.text(this,
                "HEROESGPT keeps its name and Agent Heroes team. Sources are bundled verbatim with their notices. Cloud models use documented anonymous endpoints or official Puter authentication; external availability and rate limits can change. No API key purchase, session theft or hidden balance is required.",
                12, NexusUi.MUTED, false);
        integrityBody.setPadding(0, NexusUi.dp(this, 10), 0, 0);
        integrity.addView(integrityBody);
        content.addView(integrity, NexusUi.matchWrap(this));
    }

    private void addOmegaRepo(LinearLayout parent, String name, String project, String desc) {
        LinearLayout card = NexusUi.card(this);
        NexusUi.margins(card, this, 0, 0, 0, 8);
        parent.addView(card, NexusUi.matchWrap(this));
        LinearLayout row = NexusUi.row(this);
        card.addView(row, NexusUi.matchWrap(this));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        row.addView(box, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        box.addView(NexusUi.text(this, name, 14, NexusUi.TEXT, true));
        TextView d = NexusUi.text(this, desc, 11.5f, NexusUi.MUTED, false);
        d.setPadding(0, NexusUi.dp(this, 3), 0, 0);
        box.addView(d);
        TextView open = NexusUi.text(this, "TOOLS + SOURCE  →", 9.5f, NexusUi.CYAN, true);
        open.setPadding(0, NexusUi.dp(this, 10), 0, 0);
        card.addView(open);
        card.setOnClickListener(v -> {
            Intent i = new Intent(this, OmegaToolsActivity.class);
            i.putExtra("repo", name);
            startActivity(i);
        });
        card.setOnLongClickListener(v -> {
            Intent i = new Intent(this, RepoLibraryActivity.class);
            i.putExtra("repo_source", sourceForProject(project));
            i.putExtra("repo_title", name + " Source");
            startActivity(i);
            return true;
        });
    }

    private String sourceForProject(String project) {
        try {
            org.json.JSONArray projects = SourceFiles.repoProjects(this);
            for (int i = 0; i < projects.length(); i++) {
                org.json.JSONObject p = projects.optJSONObject(i);
                if (p != null && project.equals(p.optString("name"))) return p.optString("source", "");
            }
        } catch (Exception ignored) { }
        return "";
    }

    private void addAction(LinearLayout row, String label, int color, View.OnClickListener click) {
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


    private void addRunnableSource(LinearLayout parent, String name, String desc,
                                   String archivePath, String title) {
        LinearLayout card = NexusUi.card(this);
        NexusUi.margins(card, this, 0, 0, 0, 8);
        parent.addView(card, NexusUi.matchWrap(this));
        LinearLayout row = NexusUi.row(this);
        card.addView(row, NexusUi.matchWrap(this));
        TextView icon = NexusUi.text(this, "▶", 20, NexusUi.MINT, true);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(NexusUi.dp(this, 42),
                NexusUi.dp(this, 42)));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(NexusUi.dp(this, 5), 0, 0, 0);
        row.addView(box, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        box.addView(NexusUi.text(this, name, 14, NexusUi.TEXT, true));
        TextView d = NexusUi.text(this, desc, 11.5f, NexusUi.MUTED, false);
        d.setPadding(0, NexusUi.dp(this, 3), 0, 0);
        box.addView(d);
        TextView open = NexusUi.text(this, "OPEN & RUN  ↗", 9.5f, NexusUi.MINT, true);
        open.setLetterSpacing(0.07f);
        open.setPadding(0, NexusUi.dp(this, 11), 0, 0);
        card.addView(open);
        card.setOnClickListener(v -> openSource(archivePath, title));
    }

    private void addRepository(LinearLayout parent, String name, String desc, String source) {
        LinearLayout card = NexusUi.card(this);
        NexusUi.margins(card, this, 0, 0, 0, 8);
        parent.addView(card, NexusUi.matchWrap(this));
        LinearLayout row = NexusUi.row(this);
        card.addView(row, NexusUi.matchWrap(this));
        TextView icon = NexusUi.text(this, "◈", 25, NexusUi.CYAN, false);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(NexusUi.dp(this, 42),
                NexusUi.dp(this, 42)));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(NexusUi.dp(this, 5), 0, 0, 0);
        row.addView(box, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        box.addView(NexusUi.text(this, name, 14.5f, NexusUi.TEXT, true));
        TextView d = NexusUi.text(this, desc, 11.5f, NexusUi.MUTED, false);
        d.setPadding(0, NexusUi.dp(this, 3), 0, 0);
        box.addView(d);
        TextView open = NexusUi.text(this, "↗", 20, NexusUi.FAINT, false);
        open.setGravity(Gravity.CENTER);
        row.addView(open, new LinearLayout.LayoutParams(NexusUi.dp(this, 36),
                NexusUi.dp(this, 42)));
        card.setOnClickListener(v -> openVault("Sanuu7/", source));
    }

    private void openVault(String prefix, String source) {
        Intent i = new Intent(this, RepoLibraryActivity.class);
        i.putExtra("repo_prefix", prefix);
        i.putExtra("repo_source", source);
        String title = prefix != null && prefix.startsWith("dark-ps_Titan")
                ? "HEROES Studio Vault" : "HEROES Source Vault";
        i.putExtra("repo_title", title);
        startActivity(i);
    }

    private void addModule(LinearLayout parent, String number, String title, String desc,
                           String doc, int color) {
        LinearLayout card = NexusUi.card(this);
        NexusUi.margins(card, this, 0, 0, 0, 8);
        parent.addView(card, NexusUi.matchWrap(this));
        LinearLayout row = NexusUi.row(this);
        card.addView(row, NexusUi.matchWrap(this));
        TextView n = NexusUi.text(this, number, 12, color, true);
        n.setGravity(Gravity.CENTER);
        n.setBackground(NexusUi.rounded(NexusUi.SURFACE_2, 12, this,
                color & 0x66FFFFFF, 1));
        row.addView(n, new LinearLayout.LayoutParams(NexusUi.dp(this, 38),
                NexusUi.dp(this, 38)));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(NexusUi.dp(this, 12), 0, 0, 0);
        row.addView(box, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        box.addView(NexusUi.text(this, title, 14, NexusUi.TEXT, true));
        TextView d = NexusUi.text(this, desc, 11.5f, NexusUi.MUTED, false);
        d.setPadding(0, NexusUi.dp(this, 3), 0, 0);
        box.addView(d);
        TextView open = NexusUi.text(this, "SOURCE  ↗", 9.5f, color, true);
        open.setLetterSpacing(0.07f);
        open.setPadding(0, NexusUi.dp(this, 11), 0, 0);
        card.addView(open);
        card.setOnClickListener(v -> openSource(
                "Sanuu7_AndroidHarness/repowiki/" + doc, title));
    }

    private void addWorkflow(LinearLayout parent, String title, String desc,
                             String prompt, String target, int color) {
        LinearLayout card = NexusUi.card(this);
        NexusUi.margins(card, this, 0, 0, 0, 8);
        parent.addView(card, NexusUi.matchWrap(this));
        card.addView(NexusUi.text(this, title, 13, color, true));
        TextView d = NexusUi.text(this, desc, 11.5f, NexusUi.MUTED, false);
        d.setPadding(0, NexusUi.dp(this, 5), 0, NexusUi.dp(this, 10));
        card.addView(d);
        TextView launch = NexusUi.text(this, "LAUNCH WORKFLOW  →", 10, NexusUi.TEXT, true);
        launch.setLetterSpacing(0.08f);
        card.addView(launch);
        card.setOnClickListener(v -> {
            if ("agents".equals(target)) {
                Intent i = new Intent(this, AgentHeroesActivity.class);
                i.putExtra("prefill", prompt);
                startActivity(i);
            } else {
                Intent i = new Intent(this, ConsoleActivity.class);
                i.putExtra("section", target);
                i.putExtra("prefill", prompt);
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(i);
            }
        });
    }

    private void addLocalModel(LinearLayout parent, String name, String meta, String url) {
        LinearLayout row = NexusUi.card(this);
        NexusUi.margins(row, this, 0, 0, 0, 7);
        parent.addView(row, NexusUi.matchWrap(this));
        LinearLayout line = NexusUi.row(this);
        row.addView(line, NexusUi.matchWrap(this));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        line.addView(box, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        box.addView(NexusUi.text(this, name, 13.5f, NexusUi.TEXT, true));
        TextView m = NexusUi.text(this, meta, 11, NexusUi.MUTED, false);
        m.setPadding(0, NexusUi.dp(this, 3), 0, 0);
        box.addView(m);
        TextView open = NexusUi.text(this, "MODEL  ↗", 9.5f, NexusUi.CYAN, true);
        line.addView(open);
        row.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception e) {
                Toast.makeText(this, "No browser available", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void openSource(String path, String title) {
        Intent i = new Intent(this, SourcePanelActivity.class);
        i.putExtra("mode", "repoasset");
        i.putExtra("asset_path", "repos/" + path);
        i.putExtra("title", title);
        startActivity(i);
    }

    private static String human(long b) {
        if (b >= 1024L * 1024 * 1024) {
            return String.format(java.util.Locale.US, "%.2f GB", b / 1073741824.0);
        }
        if (b >= 1024 * 1024) return Math.round(b / 1048576.0) + " MB";
        if (b >= 1024) return Math.round(b / 1024.0) + " KB";
        return b + " B";
    }
}
