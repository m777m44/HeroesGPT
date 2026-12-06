# Titan & OpenCode Zen / Mobile Integration (HEROESGPT v11.0)

This document summarizes how **dark-ps/Titan** (snapshot `ab4916f`) and **OpenCode Zen / Mobile** are integrated natively into the HEROESGPT Android application.

## 1. Bundled Titan Assets & Source Vault

- `app/src/main/assets/titan/static/{app.js, app.css, titan-logo.svg, fonts/, animations/}` — prebuilt upstream React UI, icons, fonts, and 10 Telegram `.tgs` animations synced verbatim to `dark-ps/Titan@ab4916f`.
- `app/src/main/assets/titan/i18/` — 23 locales including Arabic (`ar`), Persian (`fa`), and Urdu (`ur`) RTL layouts.
- `app/src/main/assets/titan/skills-index.json` — 1,002 Markdown skills (including `website-builder.md` indexed under YAML name `product-experience-builder`).
- `app/src/main/assets/titan/mcp-catalog.json` — 10 upstream MCP catalog definitions.
- `app/src/main/assets/repos/titan-bundle.tar.xz` — full compressed repository snapshot (1,194 files, 14,664,309 bytes uncompressed), indexed in `app/src/main/assets/repos/index.json` and browsable in the in-app Source Vault.

> Upstream `webui/frontend/src/App.jsx` imports absent `./Viewer` and `./lib/back`, so HEROESGPT ships the verified upstream prebuilt `webui/static/app.js` and `webui/static/app.css`.

## 2. Native Android Architecture

| Component | Role |
|---|---|
| `TitanActivity.java` | Full-screen WebView host bound to loopback `TitanServer`, `TitanNative` bridge (chunked MediaStore Blob & `data:` downloads, dynamic dark/light status/navigation bar sync, `exitToConsole`), `RECORD_AUDIO` runtime permission, file chooser, SPA `history.back()`. |
| `TitanServer.java` | Loopback-only (`127.0.0.1`) HTTP + SSE backend implementing Titan's full `/api/*` contract, `HttpOnly; SameSite=Strict` 400-day `titan_session` cookie, IP login backoff (HTTP 429), password-change session revocation, `/api/file/raw?dl=1`, live `/api/mcp-live`, `curl` `/api/builder/{start,register}`, `PTB2` backup & restore, and 16-step streaming `TitanRun` loop. |
| `TitanTools.java` | 19 native Android tools (`read`, `write`, `replace`, `list`, `delete`, `move`, `grep`, `titan.workspace.search`, `shell`, `sandbox` Runlet, `web_search` DDG/Wiki/GitHub, `web_fetch`, `github_search`, `github_repo`, `huggingface_search`, `upload_catbox`, `environment`, `titan.skill.search`, `titan.skill.read`), streamable HTTP/SSE MCP client (`MCP-Protocol-Version: 2025-06-18`), and `curl` parser. |
| `TitanStore.java` & `Scrypt.java` | Persistent app-private store (`files/titan/db.json`) with AES-256-GCM at-rest secret encryption (`enc:v1:` via `files/titan/master.key`), daily rotating encrypted backups (keeps 7), RFC 7914 `scrypt` password hashing (`N=4096, r=8, p=1` + transparent PBKDF2 migration), and upstream-compatible `PTB2` backups (`"PTB2" + salt(16) + nonce(12) + AES-256-GCM(scrypt(pass, salt, 32768, 8, 1, 32), zlib(json, 6), aad="PTB2"+salt)`). |
| `CloudflareChat.java` | TLS WebSocket client for `wss://playground.ai.cloudflare.com` using corrected `{"state":{...},"type":"cf_agent_state"}` envelope, `@cf/` & `@hf/` model IDs, model re-assertion on 6-frame drain, `onText`/`onThinking` streaming callbacks, and cancellation via `Api.CANCEL`. |
| `Api.java` | Unified HTTP/SSE client with `DeltaListener`/`chatDeltas`, `cloudflare` / `anthropic` / `qwen_guest` / `openai` / `simple` routing, OpenCode Zen `/chat/completions` & `/responses` (`muse-spark*`), `Bearer public` / `Bearer unused` defaults, `x-opencode-*` session headers, `reasoning_content` streaming, and Arabic `FreeUsageLimitError` guidance. |
| `NexusCatalog.java` & `NexusActivity.java` | Free model fabric keeping `kilo-auto/free` first, adding OpenCode Zen / Mobile (`opencode.ai/zen/v1` + `models.dev/api.json` enrichment), Titan Cloudflare Playground, Pollinations, LLM7, OVHcloud, Qwen Guest, Puter, OpenRouter `:free` (live filtered `FREE KEY`), Groq, Cerebras, Google Gemini, GitHub Models, NVIDIA NIM, Hugging Face Router, Z.ai, self-hosted OpenCode Server (`:4096`), and Ollama tags, with filter chips and per-provider quick key storage. |

## 3. Honest Platform Boundaries

- `stdio` MCP servers (`npx` / `uvx`), Playwright headless Chromium, and desktop Python `llama-cpp-python` do not ship inside an unprivileged Android APK; they are reported transparently while HTTP/SSE MCP servers and local Ollama / OpenCode Server endpoints work natively.
- Unauthenticated OpenCode Zen requests share public rate limits and may return `429 FreeUsageLimitError`; users can optionally add `OPENCODE_API_KEY` from `opencode.ai/auth`.

## 4. Licensing

`dark-ps/Titan` uses a dual license preserved verbatim inside `titan-bundle.tar.xz`:
- Outside `webui/`: **Apache License 2.0**
- Inside `webui/`: **DarkPs NonCommercial License 1.0**
