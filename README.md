# HEROESGPT · PROJECT OMEGA 10.0

**HEROESGPT** is an Arabic-first Android AI workspace. v10.0 makes
**Sanuu7/AndroidHarness** the central agent runtime and connects eight additional
source-backed systems to one executable tool fabric. The v9.2 feature baseline is
retained: Agent Heroes, separate Chat and Programming, permanent history,
voice, multi-model routing, offline Ollama endpoints, on-device Android support,
all themes, attachments, Puter, sources, services and internal updates.

## Download

- **Signed production APK:** [HeroesGPT-v10.0.apk](https://github.com/m777m44/HeroesGPT/releases/download/v10.0/HeroesGPT-v10.0.apk)
- **Release:** [v10.0](https://github.com/m777m44/HeroesGPT/releases/tag/v10.0)
- **Internal update manifest:** [`latest.json`](latest.json) (`versionCode 10`, `versionName 10.0.0`, `minSdk 26`, non-mandatory).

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