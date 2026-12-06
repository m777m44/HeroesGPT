# HEROESGPT v10 — NEXUS integration map

This document records what “comprehensive Sanuu7/AndroidHarness integration”
means in HEROESGPT v10. It is intentionally explicit about what executes in the
app, what is exposed as source, and what remains research metadata.

## Integrated product surfaces

* **NEXUS Models** — a searchable live fabric over bundled keyless routes,
  anonymous Kilo/Pollinations/LLM7/OVH endpoints and official Puter entries.
  Model cards expose context, reasoning/vision/tool capabilities, provider and
  route. “TEST CONNECTION” performs a real network request; “USE” activates
  the selected model in the separate Chat/Programming experience.
* **Harness Hub** — nine upstream repositories, capability modules linked to
  the AndroidHarness repowiki, runnable research/code/security/team workflows,
  source-backed local GGUF model recipes, and runnable AndroidHarness source
  demos (rich-text HTML and editor JavaScript) read from the compressed vault.
* **Sanuu7 Source Vault** — the complete repository snapshots are stored in a
single XZ-compressed tar inside the APK. Files are read directly from that
  archive, with path, size, save, copy and source preview; Python files can be
  sent to the existing guarded script runner.
* **Agent Heroes** — the ten specialist agents and automatic handoffs remain.
  The Harness workflow layer can launch a whole-team product brief or focused
  chat/code tasks without replacing the team surface.
* **Identity** — new dark cyan/violet NEXUS visual system, launcher icon and
  motion while retaining the HEROESGPT name.

## Repository index

The manifest indexes all nine repositories listed in
[THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md): AndroidHarness,
AndroidHarnessCLI, 9router, AH-GPU-Runtime, lindroid, WoodyCut,
proxy-checker-pro, archzshutils and ahdiscordbetatestbuilds.

## Honest runtime boundary

Bundling a repository is not the same as porting its native runtime to Android.
The app executes its existing Java chat, provider, agent, attachment, history
and workflow systems, and it opens/runs compatible source content through the
existing source/script tools. The archive preserves the rest verbatim for
inspection and future ports. GGUF/llama.cpp/Vulkan/Lindroid components are not
falsely presented as already embedded native inference engines.

## Validation artifacts

`.nexus-smoke/checks.txt` records
emulator checks for NEXUS home, live model catalog, a real model response,
one-click activation, Harness Hub, archived-source opening, and running the
original AndroidHarness rich-text HTML from `sanu7-bundle.tar.xz` in the
in-app preview. `.ci-screens/`
holds the continuing Agent Heroes/Chat/Programming/Puter/history smoke
artifacts. Cloud workflow logs are the source of truth for APK signing.
