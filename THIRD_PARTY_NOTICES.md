# Third-party sources bundled in HEROESGPT v15.0 · HEROES AGENTS

HEROESGPT bundles source snapshots for inspection and interoperability. The
application name, original Agent Heroes implementation, unified HEROES AGENTS engine,
and UI integrations remain HEROESGPT work. Upstream files are not relicensed by this project.

## m777m44 / Mahdi-editor (MIT) & Gpt.Nader.heroes integrations (v15.0)

- **Mahdi-editor** (`https://github.com/m777m44/Mahdi-editor`, **MIT License**): Arabic RTL multi-tab code editor architecture (`MahdiEditorSheet.java`), 42-language toolchain installation map (`LanguageToolchain.kt` -> `UniversalRunner.java`), reference model entries (`BuiltinProviders.kt`), 20 built-in text/JSON/Arabic/crypto/diff utilities, and 8 editor color presets (`BuddyTheme.java`).
- **Gpt.Nader.heroes** (`https://github.com/m777m44/Gpt.Nader.heroes`):
  - `app/src/main/assets/engine/` (`runner.py`, `heroes-agent.yml`, `android-build.yml`, `heroes-engine-check.yml`) — 11-CLI-agent GitHub Actions orchestration & fast no-Gradle `aapt2 + javac + d8 + apksigner` APK build workflow (`HeroesCloudBridge.java`).
  - `app/src/main/assets/fonts/Tajawal-*.ttf` — Tajawal Arabic typeface (**SIL Open Font License 1.1**).
  - Keyless Kilo Gateway v1 model registry (`https://ai-gateway.kilo.ai/api/v1`) and multi-runtime concepts (OpenCode / Claude Code / Antigravity).
- **Wandbox Public Compiler API** (`https://wandbox.org/api/`): optional keyless multi-language execution backend invoked by `UniversalRunner.java` when executing non-local scripts.

## ghorbelhamdi / Buddy Android source & assets snapshot

Archives / assets:
- `app/src/main/assets/repos/buddy-bundle.tar.xz` (5 original repositories, 786 files, 16,904,126 bytes uncompressed; excludes `.git` and large demo video/screenshots `docs/buddy-demo.mp4`, `docs/banner.png`, `docs/images`, `docs/screens` to keep the signed APK under Git's 100 MiB object cap)
- `app/src/main/assets/fonts/` (`Geist.ttf`, `GeistMono.ttf`, `OFL-Geist.txt` — SIL Open Font License 1.1)
- `app/src/main/assets/buddy/` (`android-app/{build-apk.sh,setup-toolchain.sh,SKILL.md}`, `mcp-bridge/{bridge.mjs,tools.json,package.json,README.md}`, `system-prompt.md`, `lite-prompt.md`, `browser-prompt.md`, `profile.sh` — Apache-2.0)
- `app/src/main/res/drawable/bubble_face*.xml` (Buddy Android mascot vectors — Apache-2.0) and `ms_*.xml` (Google Material Symbols — Apache-2.0)

| Repository | Default branch | Snapshot commit | License detected on upstream |
|---|---|---|---|
| ghorbelhamdi/buddy-android | main | c59e796 | **Apache-2.0** (bundles third-party notes for Geist OFL-1.1, Material Symbols Apache-2.0, proot GPL-2.0, talloc LGPL-3.0, libandroid-shmem BSD-3-Clause, JLaTeXMath) |
| ghorbelhamdi/ghorbelhamdi.github.io | main | c2b0dab | Upstream (Buddy landing site & icons) |
| ghorbelhamdi/empire-earth-mmr | main | 75e672f | Upstream |
| ghorbelhamdi/crumbs-and-coins-privacy | main | 8d6c5ec | Upstream |
| ghorbelhamdi/duoboard-privacy | main | 9bb0f57 | Upstream |

Note on `ghorbelhamdi`'s 5 large third-party upstream forks (`opencode` ~628 MB, `awesome-mcp-servers` ~559 MB, `ollama` ~98 MB, `halo` ~55 MB, `awesome-agents` ~398 KB): these are mirrors of external upstream repositories and are **not** duplicated into the APK binary; OpenCode Zen/Mobile, Ollama (`127.0.0.1:11434`), and MCP (`127.0.0.1:8765`) are integrated directly at runtime instead.

## dark-ps/Titan source & web workspace snapshot

Archives / assets:
- `app/src/main/assets/repos/titan-bundle.tar.xz` (1,194 files, 14,664,309 bytes uncompressed)
- `app/src/main/assets/titan/` (compiled `static/app.js`, `static/app.css`, logo, fonts, 10 `.tgs` animations, 23 `i18/*.json` locales, `skills-index.json` with 1,002 skills, `mcp-catalog.json` with 10 entries, and `index.html`)

| Repository | Default branch | Snapshot commit | License detected on upstream |
|---|---|---|---|
| dark-ps/Titan | main | ab4916f | Dual license: **Apache-2.0** outside `webui/`; **DarkPs NonCommercial License 1.0** inside `webui/` |

Upstream `LICENSE` and `webui/LICENSE` files are preserved verbatim inside `titan-bundle.tar.xz`. The `webui/` frontend assets (`static/app.js`, `static/app.css`, `index.html`, fonts, animations, translations) remain subject to the **DarkPs NonCommercial License 1.0** and are **not** relicensed under Apache-2.0 or commercial terms by HEROESGPT.

### v56.0.0 HEROES Integration Changes (Apache-2.0 §4(b) & Ps-NC-1.0 notice)
- Rebranded user-facing labels and localized UI strings (`app.js`, `i18/*.json`, `TitanWebHelper.java`, `ProviderDirectory.java`) from "Titan" to **HEROES** while preserving the required `Licensed under DarkPs/FanuonAI` credit and upstream licenses.
- Added persistent background Foreground Service (`HeroesBackendService.java`), `/api/health`, and JSON-RPC 2.0 `/api/mcp/rpc` in `TitanServer.java`.
- Expanded `AgentTools.java`, `BuddyMcpServer.java`, `AgentTeam.java`, and `HeroesAllAgent.java` with 20 unified workspace/web/GitHub/HF/sandbox/shell/xray/sweep/snapshot/MCP tools and autonomous tool execution loops.
- Added `SandboxAutoFix.java` (`chmod +x` pre-pass, CRLF normalization, automatic `apk add` self-heal on `exit=127`, explicit interpreter retry, and Wandbox Cloud fallback on `exit=126`/PRoot failure), fixed `UniversalRunner.java` unwaited `chmod` race, and fixed `app/src/main/assets/linux/buddy-run` `shift 4` argument bug.
- Added glassmorphic `WhatsNewSheet.java` displaying only the newly installed version's `added`/`changed`/`fixed` entries.
- Upstream telemetry module `webui/static/feedback.js` (`dark.ps:9102`) is intentionally excluded.

Runtime notes for Titan & external endpoints:
- Titan's Cloudflare Playground WebSocket route connects to `wss://playground.ai.cloudflare.com`.
- Optional remote interpreter tools (`sandbox` -> `https://runlet.codealong.live/execute`, `upload_catbox` -> `https://catbox.moe/user/api.php`) contact third-party public services only when explicitly invoked by the user/approved tool call.
- **OpenCode Zen / Mobile** (`https://opencode.ai/zen/v1`) and **models.dev** (`https://models.dev/api.json`) are queried for live `$0` free models and metadata; unauthenticated usage may encounter provider `429 FreeUsageLimitError` rate limits and users may optionally supply their own `OPENCODE_API_KEY`.
- `FREE KEY` cards (OpenRouter `:free`, Groq, Cerebras, Google Gemini, GitHub Models, NVIDIA NIM, Hugging Face Router, Z.ai) represent provider-documented free tiers that require the user's own free API key.

## Sanuu7 source snapshot

Archive: `app/src/main/assets/repos/sanu7-bundle.tar.xz`
Manifest: `app/src/main/assets/repos/index.json`
Snapshot commit date: 2026-12-05 (UTC)
Contents: 9 repositories, 4,984 files, 90,306,800 bytes of uncompressed source.

| Repository | Default branch | Snapshot commit | License detected on upstream |
|---|---|---|---|
| Sanuu7/AndroidHarness | main | 2fa9aa7f876a581df579b766f745e834241c54e9 | MIT |
| Sanuu7/AndroidHarnessCLI | main | 71bb866f0b6229aaa61e0c7eb38cec68b039e250 | MIT |
| Sanuu7/9router | master | 1fe586bb1cf35e1ed0cb2150a8ef7d1db040b21d | MIT |
| Sanuu7/AH-GPU-Runtime | main | e6562740e1f976d9df99b6ff15fd7ead27ad1d60 | No license file detected |
| Sanuu7/lindroid | main | c779f6453c4350c67a06c24808038307f694978b | No license file detected |
| Sanuu7/WoodyCut | main | 32b439ff54f38beac52cde6bd71e46a19359eb0a | MIT |
| Sanuu7/proxy-checker-pro | main | d845e75c157b4260df20de534a56d3efbd21fe05 | MIT |
| Sanuu7/archzshutils | main | 8e29b2e6540090e1d8fca57d03ded6d0374979a3 | No license file detected |
| Sanuu7/ahdiscordbetatestbuilds | main | 5a31dbcef21fafbce7fd7250aa8ed81083b5221c | No license file detected |

Where a repository has its own LICENSE, NOTICE or ORIGIN file, that file is
preserved verbatim in the archive. In particular, AndroidHarness and
AndroidHarnessCLI carry MIT notices copyright (c) 2026 Sanuu7; 9router carries
its upstream MIT notice copyright (c) 2024-2026 decolua and contributors;
WoodyCut carries an MIT notice copyright (c) 2026 Sanukey; proxy-checker-pro
carries an MIT notice copyright (c) 2025 FairyRoot.

“No license file detected” means exactly that. It is not a claim that reuse is
permitted. Those source snapshots are surfaced as references and should not be
reused, sublicensed or republished as open-source components without permission
from their respective owners. This notice does not replace any upstream terms.

## Runtime integrations

NEXUS model cards describe endpoints that are used by the app itself. A card is
not a promise that a third-party endpoint is always available. Anonymous access
limits belong to each provider. Puter is offered through its official
user-authenticated mechanism, not by extracting or selling session credentials.
The AndroidHarness local GGUF cards expose source-backed research metadata;
HEROESGPT v10 does not claim to embed AndroidHarness's native llama.cpp engine.

## PROJECT OMEGA source snapshot

Archive: `app/src/main/assets/repos/omega-bundle.tar.xz`
Manifest: `app/src/main/assets/repos/index.json`
Snapshot date: 2026-12-05 (UTC)
Contents: 8 repositories, 10,845 files, 107,338,970 bytes of uncompressed source,
with source, docs, tests, configuration and license material. Binary videos,
media, PDFs, notebooks and model artifacts are excluded from this archive. No
upstream source file is relicensed by HEROESGPT.

| Repository | Snapshot HEAD | License detected on upstream |
|---|---|---|
| hari8421/Echo | b59179dff0d1ed4d899e5ce1f110f3eb14af66db | No license file detected |
| RunanywhereAI/RCLI | e2b4776183a4a088fc504e376a4bc0c7407f6962 | MIT |
| EvolvingLMMs-Lab/the-harness | f7ce54cd8844dbe18d5930d1ea9f01804d615cc2 | MIT |
| endorhq/rover | 165b689f84a1f74f60c4d8c0706bdfd00f132899 | Apache-2.0 |
| Tencent/WeKnora | 2bb781eb6a25bc48c0d5b52d1d7ee259d8996a90 | MIT, with third-party notices |
| AI4Finance-Foundation/FinRobot | 6950e9a712ec76f382b7bc34c017077a742b6fad | Apache-2.0 |
| mcpeak/cursor-security-automation | 856e3bdd51b50f74aa5c196ff6166eb6c5eeaa62 | No license file detected |
| alok-108/phantom | 36c1b1f8215ae5e771a13a6fe2f87c3cc163b197 | MIT |

“No license file detected” is a factual statement, not a claim that reuse is
permitted. Those snapshots are provided for source inspection and interoperability
review. Consult the respective owners before reuse, sublicensing or republication.
All available upstream LICENSE, NOTICE, AUTHORS and third-party notices are kept
verbatim in the archive.

## OMEGA runtime integrations

The Android implementations are native, deterministic integrations inspired by
the corresponding source projects. They do not silently install upstream desktop
packages, start remote servers, scrape private sessions, or claim that a remote
service is running when it is not. Source-backed functions operate on the bundled
archives or on user-provided data:

- Echo writes private on-device Markdown files and retrieves real excerpts.
- RCLI parses commands and validates endpoint profiles; it does not execute
  desktop installers on Android.
- The Harness records real event/replay data and reports actual device capability.
- Rover persists engineering tasks and states in app-private storage.
- WeKnora chunks/ingests user documents and returns ranked, cited retrieval.
- FinRobot performs arithmetic on explicit user assumptions and never fabricates
  quotes, filings or investment advice.
- Security automation redacts evidence and exports standards-shaped SARIF.
- Phantom-compatible checks operate on supplied or bundled source and do not
  execute untrusted instruction layers.

## dark-ps/Titan integration

Snapshot: `app/src/main/assets/repos/titan-bundle.tar.xz`
Upstream: `https://github.com/dark-ps/Titan` (commit
`ab4916f5755947571f319857a6d3a666d2240e67`, 2026-12-06)
Bundled files: 1,222 archive entries including the complete Python source,
frontend source, compiled Web UI, fonts, animations and license files.

Titan uses two distinct upstream license notices, both preserved verbatim in the
archive:

- `dark-ps_Titan/LICENSE` — Apache License 2.0, copyright 2027 Mr Dark, covering
  the Titan core. A copy of the Apache-2.0 text is included at that archive path.
- `dark-ps_Titan/webui/LICENSE` — Ps NonCommercial License 1.0 (`Ps-NC-1.0`),
  copyright 2026 DarkPs / FanuonAI, covering the Web UI and associated AI
  material. The Web UI credit is also visible in its interface.

HEROESGPT's Android adapter (`TitanServer`, `TitanStore`, `TitanVault`,
`TitanActivity`, native provider/transport bridges) is a separate integration
layer. It replaces Titan's desktop Python server with a loopback-only Android
service, retains the original compiled interface, adds encrypted app-private
storage, and routes supported features through existing HEROESGPT providers and
OMEGA tools. These modifications are identified here as required by the upstream
licenses; no upstream file is relicensed by HEROESGPT. The Web UI remains subject
to its noncommercial terms. No Titan Python runtime, desktop MCP process or
native GGUF engine is claimed to run inside the Android app.

## Linux sandbox (PRoot, talloc, Alpine Linux)

The APK contains PRoot executables (`lib/<abi>/libproot.so`, `libproot-loader.so`) built
from the Termux fork of PRoot (**GNU GPL version 2**, <https://github.com/termux/proot>)
and statically linked with talloc 2.5.0 (**LGPL-3.0-or-later**). Sources, build script,
exact versions and checksums are in [`third_party/proot/`](third_party/proot/NOTICE.md).
PRoot runs as a separate process and is not linked into the app. Alpine Linux is not
bundled; the app downloads the official minirootfs and packages from Alpine mirrors at
run time, each package under its own license.

## Ideas adopted in v30 (no upstream code is included)

Version 30 re-implements, in this project's own Java, several ideas first seen in the
projects below. No source file, asset or text of these projects is part of HEROESGPT.

- **arena-agent ("Skainet Bridge")** — <https://github.com/IvanSkainet/arena-agent>, MIT
  License, © its authors. Ideas: a "cautious" command profile (a first-word allowlist that
  also refuses shell operators), tools the agent defines itself as wrappers over built-in
  tools, an agent-side client for external MCP servers with a time limit per call, and tool
  calls written as a fenced `arena-tool` block. Implemented in `AgentBridge.java`,
  `AgentTools.java` and `McpClient.java`.
- **DSH-TUI** — <https://github.com/ccch1mneyyy/dsh-TUI>, MIT License, © its authors.
  Idea: plugins described by plain data rather than code, which informed the row format of
  the hidden tools in `SkillCatalog.java`.
- **DSH-Go** — <https://github.com/ccch1mneyyy/dsh-Go>, GNU AGPL-3.0. Only the product idea
  of folding the finished steps of a task into one line was taken (`AgentBridge.fold`). No
  code, schema or asset from this AGPL project was copied or adapted, so its licence terms
  do not extend to HEROESGPT.

The Chrome Custom Tabs sign-in uses the AndroidX Browser library
(`androidx.browser:browser`, Apache License 2.0, © The Android Open Source Project).

## References checked in v31 (no upstream code is included)

- **Railway CLI** — <https://github.com/railwayapp/cli>, MIT License, © Railway Corp. The
  names of the GraphQL queries, mutations and input fields that `DeployApi.railwayDeploy`
  sends to Railway's public API were checked against the schema file published in that
  repository (`src/gql/schema.json`). The requests themselves are written for this project;
  no source file of the CLI is part of HEROESGPT.

The encrypted storage of tokens (`SecretCodec.java`, `SecretStore.java`) uses only the
AES-GCM cipher and the AndroidKeyStore provider that ship with the platform.

## Libraries added in v32

- **Google Play services Auth** (`com.google.android.gms:play-services-auth`), distributed by
  Google under the Android Software Development Kit License. Used for the "Sign in with
  Google" button of Google Drive, Gmail and Google Calendar (the Identity authorization API).
- **AndroidX WorkManager** (`androidx.work:work-runtime`), Apache License 2.0, © The Android
  Open Source Project. Used for the job that runs when the connection returns.
- **Kotlin standard library** (`org.jetbrains.kotlin:kotlin-stdlib`), Apache License 2.0,
  © JetBrains s.r.o. A dependency of the two libraries above; the app itself is Java.

The DNS fallback sends lookups to Cloudflare (`1.1.1.1`, `1.0.0.1`) and Google (`8.8.8.8`,
`8.8.4.4`) public resolvers, only when the phone's own resolver fails. No code of theirs is
included.

## Open Design skill references

Five Markdown skill references are included from
[nexu-io/open-design](https://github.com/nexu-io/open-design) at commit
`5898d2fe6b4fe3696dac5b813a52a2ddeabbff45`, under Apache-2.0; the license
is included at `app/src/main/assets/open-design/LICENSE`. The frontend-design
skill is adapted upstream from Anthropic's skills repository and retains its
own license at `app/src/main/assets/open-design/skills/frontend-design-LICENSE.txt`.
The other references retain their upstream source attribution within their files.
These are bounded, untrusted text references, not the Open Design application,
its server, or executable skills. HEROES AGENTS does not run their commands.
