# Third-party sources bundled in HEROESGPT PROJECT OMEGA v10.0

HEROESGPT bundles source snapshots for inspection and interoperability. The
application name, original Agent Heroes implementation and new NEXUS/OMEGA UI remain
HEROESGPT work. Upstream files are not relicensed by this project.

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
