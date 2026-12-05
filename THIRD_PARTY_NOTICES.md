# Third-party sources bundled in HEROESGPT NEXUS v10

HEROESGPT bundles source snapshots for inspection and interoperability. The
application name, original Agent Heroes implementation and new NEXUS UI remain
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
