# Nanbeige, Ideogram 4.6 dev, and OLs: integration audit

This is a work-in-progress, not a claim of end-to-end integration or legal advice.
Do not merge/release on the strength of these catalog entries alone.

## Verified sources and constraints

* [Nanbeige 4.3 3B GGUF](https://huggingface.co/Nanbeige/Nanbeige4.3-3B-GGUF):
  official Q4_K_M, Q6_K, Q8_0 and BF16 GGUF files, model-card license
  Apache-2.0, `nanbeige` architecture. The model card recommends compatible
  llama.cpp or Ollama, and lists 524,288 as the model's maximum context, not a
  promise that a phone can allocate that context. It identifies its languages
  as English and Chinese; Arabic quality has not been tested here.
* [Ideogram 4.6 dev](https://huggingface.co/ideogram-ai/Ideogram-4.6-dev):
  reference images and text-to-image are supported. The weights are gated.
  [Official implementation](https://github.com/ideogram-oss/ideogram4.6) is
  Apache-2.0, but weights use a separate **Ideogram 4.6 Non-Commercial** license.
  Its model card says some commercial use is allowed below US$1M total annual
  revenue including affiliates; **offering the model as an API or hosting service
  is not covered and needs a separate agreement**, regardless of that threshold.
  Its license also addresses generated outputs. Consult the actual license and
  legal counsel before distribution or use; this summary does not replace it.
* [FanuonAI OLs](https://huggingface.co/fanuonai/OLs): a numeric intervention
  model, not a text model. Ps-NC-1.0 restricts the covered model and code to
  non-commercial use absent separate written permission. The model card and
  processor specify `[B,16,8]`, `[B,16,4]`, `[B,16,16]` inputs and no implicit
  normalization; relation rows are normalized in the training generator.
  The reported accuracy is on synthetic data, not project-file changes.

## OLs code review and model safety

The files `model.py`, `config.py`, `processor.py` were read from the official
repository (API revision `4fe3b02a387df51bd35c437088ffb24783d72953`). At the
reviewed contents, the architecture uses PyTorch/Transformers layers and the
processor validates/converts tensors; no network or shell operations were seen
in those files. This is a limited static review, not a security guarantee, and
review of `main` does not authorize executing later revisions. Do not use
`trust_remote_code=True` on mutable `main`; verify and pin every file, review
all transitive dependencies, and assess the non-commercial license first.

There is no validated mapping of project metrics and operations to the model's
synthetic training feature semantics or scales. Consequently `impact_logits`
and `uncertainty` cannot honestly be presented as project risk, and must not
control, block, or reorder real edits until independently validated against
representative labeled project changes. An experimental numeric output is not a
safety assessment.

## Implemented in this branch

* Three official Nanbeige GGUFs are discoverable in Buddy's local-model download
  list. They are pinned to the official weight upload revision; the downloaded
  bytes are checked against publisher LFS size, SHA-256, and GGUF magic before
  being moved into place. SHA-256 is checked during downloading, not rescanned
  whenever the UI opens. The listing's "Downloaded" state checks size/header,
  and **does not mean a runtime is installed or running**.
* An Ollama model ID is listed in NEXUS for a separately installed and running
  Ollama server. It does not install Ollama or import the downloaded GGUF into
  Ollama. Existing routing/fallback behavior has not been validated as
  offline-only. A downloaded GGUF is in Android app-private `files/models/`;
  the current PRoot only binds `/workspace`, not that directory, and its process
  is configured with `--kill-on-exit`. A persistent local server, secure model
  bind, process lifecycle and model integration are still required.
* Tests cover GGUF header, size, digest mismatch and the pre-existing JVM suites.
  They do not download multi-gigabyte model files, run inference, or establish
  Android compatibility of any model runtime.

## Open before acceptance

1. Install/run a pinned compatible `llama.cpp` on real Android/PRoot or JNI,
   map downloaded model storage safely, manage the local-only server lifecycle,
   and explicitly prevent cloud fallback in a local-only mode. Verify Arabic,
   English, streaming, thinking, XML/JSON tool calls, cancel and memory budgets.
2. Provide a documented, authenticated, configurable image backend with explicit
   upload consent, multi-image editing and bounded dimensions. Test against an
   actual authorized deployment; confirm license/hosting rights and gated access.
   Do not send the user's HF token to arbitrary configured hosts.
3. Complete dependency/code review and pinned local OLs runtime; verify shapes,
   CPU feasibility and uncertainty. Keep risk estimation experimental until
   task-specific validation. Implement notices/consent for restricted use.
4. Complete conversation concurrency/isolation, current failed smoke tests, the
   A/B emulator scenario, and signed release validation. No zero-defect or
   numerical self-score claim is supported by the available evidence.
