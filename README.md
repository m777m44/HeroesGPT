# HEROESGPT v56.0 · HEROES UNIFIED AI OS & AUTONOMOUS AGENT ENGINE

**HEROESGPT** is a local autonomous AI phone-control agent, coder, and app builder
for Android (Arabic + English). **v56.0.0** deeply integrates the HEROES backend,
JSON-RPC 2.0 MCP bridge, persistent background engine, automatic `exit=126` / `exit=127`
sandbox self-healing with Wandbox Cloud fallback, autonomous multi-agent tool loops,
unified HEROES branding, and a glassmorphic post-update "What's New" panel.

## What's new in v56.0.0

- **Persistent Background Engine (`HeroesBackendService`):** Sticky `dataSync` Foreground Service keeps the local HTTP backend and JSON-RPC 2.0 MCP server (`127.0.0.1:8765`) alive across screen changes and restarts, with a one-tap Stop button in the ongoing notification.
- **Native JSON-RPC 2.0 MCP Bridge & Health API (`TitanServer`):** Added `GET /api/health` and `POST /api/mcp/rpc` (`initialize`, `ping`, `tools/list`, `tools/call`) alongside 20 new `titan_*` tools wired into `AgentTools`, `BuddyMcpServer`, `AgentTeam` (autonomous multi-step tool loop), and `HeroesAllAgent`.
- **Sandbox `exit=126` / `exit=127` Auto-Fix & Wandbox Cloud Fallback (`SandboxAutoFix`):** Fixed the unwaited `chmod` race in `UniversalRunner`, added `.sh`/`.bash`/`.py` `chmod +x` pre-pass + CRLF stripping in `SandboxScript`/`LinuxSandbox`/`TitanTools`, upgraded `DshEngine`, fixed `buddy-run` `shift 4` argument handling with a pure-shell JSON fallback, and added automatic Wandbox Cloud fallback when PRoot fails (skipping scripts containing potential secrets).
- **Glassmorphic Post-Update Panel (`WhatsNewSheet`):** Displays **only** the newly installed version's `added`/`changed`/`fixed` entries in Arabic RTL / English LTR after updating.
- **Unified HEROES Branding & Glassmorphism:** Updated UI strings across all 23 locales, `app.js`, Java docs/labels, and `TitanWebHelper` glassmorphic styling while preserving upstream legal attribution in `THIRD_PARTY_NOTICES.md`.

---

## Previous highlight — v41.0 · HEROES ALL × BUDDY ANDROID

**HEROESGPT** is a local autonomous AI phone-control agent, coder, and app builder
for Android (Arabic + English). **v41.0** adds an official **website with a
browser-based web version**, a **delta-changelog updater**, the **HEROESGPT**
name (formerly MAHDI AI), and an **~84 MB smaller APK** via on-demand source
vaults.

## Official website & web version

- **Landing page:** [https://m777m44.github.io/HeroesGPT/](https://m777m44.github.io/HeroesGPT/) — animated
  turquoise/teal design, two download paths: the **web version** (opens in any
  browser) and the signed **HEROESGPT.APK**.
- **Web version:** [web/](web/index.html) — a light browser companion chat on
  keyless free engines (Arabic/English, RTL/LTR). The native app remains the
  full experience (agents, APK builder, Google Workspace automation).
- The site is served by GitHub Pages from the repository root.

## What's new in v41.0

- **Delta-changelog updates (`Updater.changelogText`):** `latest.json` now
  carries `added` / `changed` / `fixed` arrays and the update dialog shows only
  what changed. Android still installs a full signed package (no partial
  updates exist outside the Play Store); the app downloads only when
  `versionCode` increases and reports only the delta.
- **~84 MB smaller APK (on-demand vaults, `VaultStore`):** `library-`,
  `sanu7-` and `omega-bundle.tar.xz` moved out of the APK into the repo's
  `vaults/` folder and download on demand from the Vault screen with a
  one-tap prompt and progress. `titan-` and `buddy-` vaults stay bundled.
- **Renamed MAHDI AI → HEROESGPT** (`app_name`).
- **Sidebar cleanup at the user's request:** WORKSPACE label, Chat, All history
  and Archived rows are hidden (the chat itself is untouched).
- **Repo slimming:** old versioned APKs removed from `apk/` (releases keep them).

## What's new in v40.0

- **Google Workspace Automations (`SkillCatalog.CAT_GWORKSPACE`):** a dedicated
  category with 243 skills, including multi-step workflows the agents execute
  through the existing `google_workspace` tool with per-write approval:
  *email summary → Drive file* (`gws-email-summary-to-drive`), inbox digest,
  Drive report, calendar brief, connect/disconnect guidance, and Google
  sign-in error help (code 8 / code 10 → package + SHA-1 registration fix).
- **10,033-skill catalogue (`SkillCatalogExtra`):** 9,682 generated
  guidance playbooks across 206 topics × 47 variants (fundamentals, checklists,
  best practices, troubleshooting, performance, security, teaching plans,
  architecture notes, deployment runbooks, and more), split into nested chunk
  classes because Java caps a single initializer at 64KB of bytecode.
- **Tabbed Google Workspace dashboard (`GoogleWorkspaceSheet`):** Drive / Gmail /
  Calendar tabs with one-tap native sign-in per service, icon-labelled file,
  message and event lists, read-message-by-ID, create-Drive-file with approval,
  and local disconnect.
- **Honesty note:** the catalogue is text guidance for the agents, not 10,000
  executable tools. Google data authorization still uses Play services
  `AuthorizationClient`; error 8 is not verified fixed on a real device.

## Download

- **Official site (web version + APK):** [https://m777m44.github.io/HeroesGPT/](https://m777m44.github.io/HeroesGPT/)
- **Signed production APK (`app-release.apk`):** [app-release.apk](https://github.com/m777m44/HeroesGPT/releases/download/v41.0.0/app-release.apk)
- **Signed production APK (versioned):** [HeroesGPT-v41.0.0.apk](https://github.com/m777m44/HeroesGPT/releases/download/v41.0.0/HeroesGPT-v41.0.0.apk)
- **Permanent mirror:** [HeroesGPT.apk](https://github.com/m777m44/HeroesGPT/raw/main/apk/HeroesGPT.apk)
- **Release:** [v41.0.0](https://github.com/m777m44/HeroesGPT/releases/tag/v41.0.0)
- **Internal update manifest:** [`latest.json`](latest.json) (`versionCode 41`, `versionName 41.0.0`, `minSdk 26`, `targetSdk 34`).

# HEROESGPT v12.0 · HEROES ALL × BUDDY ANDROID

**HEROESGPT** is a local autonomous AI phone-control agent, coder, and app builder
for Android (Arabic + English). **v12.0** fuses the design, UX, and full phone-control
capabilities of **[`ghorbelhamdi/buddy-android`](https://github.com/ghorbelhamdi/buddy-android)**
(`c59e796`, Apache-2.0) + all 4 of the author's other original repositories into the
unified **"Heroes All / هيروس الكل"** interface, while preserving 100% of **v11.0**
(`dark-ps/Titan`, OpenCode Zen/Mobile keyless free models, `PROJECT OMEGA`, and `NEXUS`).

## Download

- **Signed production APK (`app-release.apk`):** [app-release.apk](https://github.com/m777m44/HeroesGPT/releases/download/v12.0.0/app-release.apk)
- **Signed production APK (versioned):** [HeroesGPT-v12.0.0.apk](https://github.com/m777m44/HeroesGPT/releases/download/v12.0.0/HeroesGPT-v12.0.0.apk)
- **Release:** [v12.0.0](https://github.com/m777m44/HeroesGPT/releases/tag/v12.0.0)
- **Internal update manifest:** [`latest.json`](latest.json) (`versionCode 12`, `versionName 12.0.0`, `minSdk 26`, `targetSdk 34`).

## What's new in v12.0 (HEROES ALL × BUDDY ANDROID)

- **Unified "Heroes All / هيروس الكل" Buddy UI (`BuddyTheme` + `ConsoleActivity` + `BuddyControlActivity`):** Deep dark (`#07070B`), Warm, Neutral, True Black, and Light modes; 6 accent swatches (`#D77757` Coral, `#4F8BFF` Ocean, `#3FB98A` Mint, `#9A7CFF` Violet, `#E5678F` Rose, `#E0A43A` Amber); official Geist & GeistMono fonts; minimalist toolbar (`Search All`, `Keys`, `Floating Bubble`, `Settings/Setup`, `New Chat`).
- **60fps Smooth Thinking Animation (`ThinkingView`):** Hardware-accelerated 360°-rotating & vertical sine-wave bobbing `🤔` / `💭` emoji with pulsing accent halo and smooth fade-in/fade-out, reused across chat, floating bubble, search, team agents, and tool steps.
- **Full Phone Control (`BuddyAccessibilityService`):** Reads active app UI tree with numbered elements, taps, long-presses, types text, scrolls, swipes, presses system keys, opens/lists apps, opens URLs, takes screenshots (Android 11+ / API 30+), visually highlights elements (`point_out`), checks device status, clipboard, alarms/timers, share, and saves to `Downloads/HeroesGPT/`. Ignores `com.heroes.gpt` own overlay windows so agents can never tap their own `Approve` button.
- **App-Enforced Safety & Prompt-Injection Guards (`BuddyGuard` + `BuddyUntrusted`):** Hard-coded multilingual risky-action detector (incl. Arabic `إرسال / دفع / شراء / حذف / تأكيد / تثبيت / اتصال`), default hard-limit protection on messaging/banking/shopping apps, per-app rules (`risky` / `always` / `trusted`), strict `NEEDS YOUR OK` cards (`Approve` / `Deny` / editable `Change`), hard block on password/OTP/CVV/payment inputs, instant emergency Stop ("Take back control"), and random-nonce fencing (`<<<nonce ... nonce>>>`) around all screen/web/notification text.
- **Floating Buddy Bubble (`FloatingBubbleService`):** Draggable smiling/thinking/paused/brace Buddy vector mascot (`bubble_face*.xml`) with live status pill (`Using your phone · Reading the screen…`) and expandable translucent dark overlay sheet over any app (supports `TYPE_APPLICATION_OVERLAY` and `TYPE_ACCESSIBILITY_OVERLAY`).
- **Notification Listener (`BuddyNotificationService`):** Reads recent notifications and sends `RemoteInput` direct replies **only** with explicit user approval.
- **Background Browser (`BuddyBrowser`):** Silent headless WebView opens, reads, and clicks web pages without interrupting the user's screen.
- **Local MCP Server (`BuddyMcpServer`):** Strictly bound to **`127.0.0.1:8765`** with a random 256-bit per-install `Bearer` token (`POST /mcp`, Streamable HTTP JSON-RPC 2.0 `2025-06-18`, 35 tools) ready for Claude Code, Codex, OpenCode, Gemini (Antigravity CLI), Grok, Copilot, and Pi (plus bundled `mcp-bridge/bridge.mjs`).
- **Local Linux (Alpine `proot`) & Offline GGUF Models (`BuddyEnvManager`):** One-tap Alpine 3.21 minirootfs downloader, bundled Buddy scripts (`build-apk.sh`, `setup-toolchain.sh`), per-command approved local shell, and direct Hugging Face GGUF downloader (Gemma 4 E2B/E4B, Qwen 3.5 4B, Qwen 2.5 Coder 3B, SmolLM2 1.7B) with GGUF magic verification.
- **Sketchware Pro (`.swb`), Android APK & HTML5 Game Builder (`SketchwareBuilder`):** Exports importable `.swb` Sketchware Pro backups to `Downloads/HeroesGPT/`, generates standalone plain-Java Android projects compatible with `build-apk.sh`, builds instant playable HTML5 games, and installs APKs with explicit user approval.
- **Hidden Multi-Agent Team Modes (`HeroesAllAgent`):** Switch between `Solo`, `Leader + Workers`, `Pipeline` (`Architect → Builder → Reviewer`), and `Doer + Checker` inside the same chat with a live collapsible Team Panel and monospace step logs.
- **SQLite Session DB, SAF Persistence & Voice (`BuddyDb`):** Search/rename/archive/delete/export chats to JSON, saved routines, notification rules, action audit log, persistent SAF `ACTION_OPEN_DOCUMENT` (`*/*`) & `ACTION_OPEN_DOCUMENT_TREE` per-chat folders (`takePersistableUriPermission`), Voice STT input & TTS playback.
- **Unified Search All (`SearchEngines` + `KeyConfig`):** 9 engines (Brave, Serper.dev, Tavily, Google Programmable Search, Bing, DuckDuckGo with HTML fallback, SearXNG, Exa.ai, Perplexity API) with 5-minute caching & retry; keys auto-loaded from `keys.json` (never hard-coded).
- **Bundled `ghorbelhamdi` Source Vault:** `buddy-bundle.tar.xz` (786 files across 5 original repositories). See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## What's retained from v11.0 (TITAN × OpenCode)

- **Full `dark-ps/Titan` workspace (`TitanActivity` + `TitanServer`):** Original compiled React UI synced to `ab4916f` (23 languages with Arabic/Persian/Urdu RTL, 10 TGS animations, fonts, logo, `fix2.css`, dark/light edge-to-edge system bars, SPA back navigation, Blob & `data:` downloads, runtime microphone permission).
- **16-step streaming agent loop:** Live SSE deltas (`think`, `text`, `demote`, `close`, `tool`, `out`, `toolend`, `approve`/`approved`, `ask`/`asked`, `file`, `sources`), `TOOL:` / `FINAL:` / `ASK:` / fenced JSON block parsing, plus upstream `ab4916f` unfulfilled plain-text promise nudge.
- **19 native Android Titan tools + 72 OMEGA tools (`TitanTools`):** `read`, `write`, `replace`, `list`, `delete`, `move`, `grep`, `titan.workspace.search`, `shell`, `sandbox` (Runlet), `web_search` (DuckDuckGo + Wikipedia AR/EN + GitHub), `web_fetch`, `github_search`, `github_repo`, `huggingface_search`, `upload_catbox`, `environment`, `titan.skill.search`, `titan.skill.read`, plus `xray`, `sweep`, `snapshot_create`, `snapshot_list`, and live **HTTP/SSE MCP** (`MCP-Protocol-Version: 2025-06-18`) + **`curl` API Builder**.
- **Titan security & storage (`TitanStore` + `Scrypt`):** AES-256-GCM at-rest secret vault (`enc:v1:`), daily rotating encrypted backups (keeps 7), RFC 7914 `scrypt` password auth (`N=4096, r=8, p=1` with PBKDF2 migration), `HttpOnly; SameSite=Strict` `titan_session` cookie (400-day TTL), login backoff rate-limiting (HTTP 429), and upstream-compatible **`PTB2`** encrypted backup export & restore (`scrypt N=32768` + zlib + AES-256-GCM).
- **OpenCode Zen / Mobile & expanded free models (`NexusCatalog` + `Api`):**
  - **OpenCode Zen / Mobile** (`https://opencode.ai/zen/v1`, keyless `Bearer public` + optional `OPENCODE_API_KEY`): `big-pickle`, `glm-5.3-flash-free`, `deepseek-v4.1-flash-free`, `mimo-v2.6-flash-free`, `mimo-v2.5-free`, `nemotron-3-ultra-free`, `nemotron-3.5-lightning-free`, `nemotron-3.5-super-vl-free`, `beam-free`, `flint-40b-free`, `longcat-2.5-free`, `hy4-flash-free`, `iceman-free`, `inkling-2-small-free`, `ling-3.0-flash-fin-free`, and `muse-spark-free` (routed automatically to `/responses`), with live `/models` refresh enriched by `models.dev/api.json`.
  - **Titan Cloudflare Workers AI Playground** (`wss://playground.ai.cloudflare.com`, fixed `cf_agent_state` envelope): `glm-4.7-flash`, `glm-5.2`, `@cf/meta/llama-3.3-70b-instruct-fp8-fast`, `@cf/qwen/qwen2.5-coder-32b-instruct`, `@cf/deepseek-ai/deepseek-r1-distill-qwen-32b`, `@cf/mistralai/mistral-small-3.1-24b-instruct`.
  - **Kilo**, **Pollinations**, **LLM7**, **OVHcloud**, **Qwen Guest**, **Puter**, **OpenRouter `:free`** (live filtered `FREE KEY`), **Groq**, **Cerebras**, **Google Gemini**, **GitHub Models**, **NVIDIA NIM**, **Hugging Face Router**, **Z.ai**, **OpenCode Mobile Local Server (`:4096`)**, and **Ollama** on-device tags.
- **1,002 bundled Titan skills** (incl. `product-experience-builder` / `website-builder.md`) and full `titan-bundle.tar.xz` source vault (1,194 files, 14.66 MB uncompressed).
- **Dynamic internal updater (`Updater`):** Reads `apkUrl` directly from `latest.json` with automatic fallback to GitHub Releases API `/releases/latest`.

See [`docs/TITAN_INTEGRATION.md`](docs/TITAN_INTEGRATION.md) for architecture details and [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for licensing (`dark-ps/Titan` dual license: Apache-2.0 outside `webui/`, DarkPs NonCommercial License 1.0 inside `webui/`).

## PROJECT OMEGA

| Repository | Runtime capability in HEROESGPT |
|---|---|
| **Sanuu7/AndroidHarness** | Central Plan / Act / Explore / Review / Swarm runtime, parallel subagents, checkpoints, tool event journal, model routing, source-backed code intelligence and runnable original rich-text/editor sources. |
| **hari8421/Echo** | Real private Markdown documents, append/search/delete, grounded cited Q&A, durable memory, library organization and draft-only social outbox. |
| **RunanywhereAI/RCLI** | Wally command parsing, model routing, model catalog, validated endpoint profiles and network/storage diagnostics. |
| **EvolvingLMMs-Lab/the-harness** | Runtime diagnostics, tool-backed environment plans, library search, events and persistent replay. |
| **endorhq/rover** | Persistent engineering tasks, assignment, review states, history and cycle-time metrics. |
| **Tencent/WeKnora** | Document chunking/ingestion, ranked citations, hybrid knowledge + bundled-source retrieval and term graphs. |
| **AI4Finance-Foundation/FinRobot** | DCF, financial ratios, volatility/drawdown/Sharpe, portfolio concentration and reproducible research worksheets. |
| **mcpeak/cursor-security-automation** | Secret scanning with redaction, finding deduplication, severity routing and SARIF 2.1.0 export. |
| **alok-108/phantom** | Trojan Source/bidi/zero-width/Unicode-tag scans, invisible-character stripping, provenance extraction and instruction validation. |
| **dark-ps/Titan** | Original Titan Web UI with a native Android adapter: chats, projects, providers, encrypted backup, snapshots, secret sweep, project X-ray, skills, tools, MCP configuration and native model routing. Desktop-only Python, MCP stdio and GGUF runtime claims are not made. |

The **Tool Fabric** exposes **72 executable tools** with visible parameters and
real output. **Model Nexus** contains **38 bundled local/cloud models**, including
keyless cloud routes and Ollama local model tags. Tools can be invoked manually,
through AndroidHarness ACT, or by parallel native swarm/subagent workers. Every
run is checkpointed. Knowledge answers cite actual ingested chunks or bundled
source; financial outputs are deterministic calculations over user-supplied
inputs rather than fabricated quotes or recommendations.

## Source vault

The APK carries compressed archives rather than tens of thousands of loose
files:

- `library-bundle.tar.xz` — the v9.2 source library (107 projects).
- `sanu7-bundle.tar.xz` — nine Sanuu7 repositories, including complete
  AndroidHarness source and runnable assets.
- `omega-bundle.tar.xz` — eight additional OMEGA source snapshots, including
  source, docs, tests and configuration.
- `titan-bundle.tar.xz` — the complete dark-ps/Titan core and Web UI source,
  compiled web assets and license files, with a native Android integration
  layer (no embedded Python or GGUF runtime).

`app/src/main/assets/repos/index.json` is the archive-relative manifest. No source
file is downloaded on first use. Binary videos, media, PDFs, notebooks and model
artifacts are excluded from the new OMEGA archive to keep the signed APK below
GitHub's 100 MiB per-file limit; upstream license/notice files are preserved.

## Voice, offline behavior and safety

Voice input uses Android speech recognition and voice replies use Android TTS.
Cloud models require connectivity; tools, source search, checkpoints, memory,
knowledge retrieval, finance calculations and security scans run locally. Ollama
entries are real local endpoint configurations for a user-installed Ollama
runtime (for example in Termux), not a claim that a native inference engine is
embedded. Writes, deletes, task state changes and drafts are only performed after
explicit tool invocation. Social drafts are never auto-published.

## Build

Native Android Java/XML (`minSdk 26`, `targetSdk 34`, `versionCode 10`,
`versionName 10.0.0`). GitHub Actions builds and signs with
`keystore/heroes.jks`. Release assets and update metadata are published from the
same tag. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for source and
license details.