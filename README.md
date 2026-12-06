# HEROESGPT v11.0 · TITAN × PROJECT OMEGA

**HEROESGPT** is an Arabic-first Android AI workspace. **v11.0** integrates the
full **dark-ps/Titan** (`ab4916f`) workspace, assets, design, skills, cryptography,
and native toolset alongside **OpenCode Zen / Mobile** keyless free models and
the **PROJECT OMEGA** / **Sanuu7/AndroidHarness** 9-repository runtime. The
complete baseline is retained: Agent Heroes (10-agent team), separate Chat and
Programming, permanent history, voice, multi-model routing, offline Ollama &
self-hosted OpenCode server endpoints, all themes, attachments, Puter, sources,
services and dynamic internal updates.

## Download

- **Signed production APK:** [HeroesGPT-v11.0.apk](https://github.com/m777m44/HeroesGPT/releases/download/v11.0/HeroesGPT-v11.0.apk)
- **Release:** [v11.0](https://github.com/m777m44/HeroesGPT/releases/tag/v11.0)
- **Internal update manifest:** [`latest.json`](latest.json) (`versionCode 11`, `versionName 11.0.0`, `minSdk 26`, dynamic `apkUrl`, non-mandatory).

## What's new in v11.0 (TITAN × OpenCode)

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