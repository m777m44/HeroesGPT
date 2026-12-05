# HeroesGPT · Agent Heroes 🦸

Native Android AI workspace with a reference-matched dark interface, a collaborative
specialist team, separate **Chat** and **Programming** sections, permanent local
history, and keyless/legal AI provider routing.

## Download

- **Latest signed APK:** https://github.com/m777m44/HeroesGPT/raw/main/apk/HeroesGPT.apk
- **v9.2 APK:** https://github.com/m777m44/HeroesGPT/raw/main/apk/HeroesGPT-v9.2.apk
- **Releases:** https://github.com/m777m44/HeroesGPT/releases

The app checks `latest.json` on launch and offers internal updates automatically.

## Agent Heroes

`New · Agent Heroes` creates and runs a complete ten-agent pipeline:

| Agent | Specialty |
| --- | --- |
| 🪄 Nova | Requirements engineering |
| 🧭 Atlas | Research and analysis |
| 🗺️ Sage | Architecture and planning |
| 🎨 Pixel | UI/UX design |
| 🏗️ Forge | Software implementation |
| 🧪 Circuit | Testing and QA |
| 🔧 Patch | Fixes and hardening |
| 🚀 Rocket | Build and deployment |
| ✍️ Quill | Technical documentation |
| 💡 Nexus | Final team delivery |

Every agent receives the user goal and the previous handoffs, works inside its own
role, and automatically passes the result to the next specialist. No manual
continuation is needed. Provider failures are retried and routed to another free
service.

## Keyless, legal AI access

Agent Heroes does **not** ask users for API keys and does not use paid balances.

- **Native keyless rotation:** Qwen guest, Pollinations anonymous GPT-OSS, LLM7
  anonymous, and OVHcloud anonymous GPT-OSS.
- **Puter.js keyless connection:** users sign in through the official Puter flow and
  use their own free allowance for GPT, GLM, Qwen, Gemini, Claude and other models.
  HeroesGPT never sees or stores the password.
- **Official website sign-in:** Qwen, Z.ai and other providers open their official
  websites when native keyless API access is not available.

The built-in provider directory also documents why Arena AI, VibeFree, MonkeyCode
and FLLM are not presented as keyless APIs: some are web-only, require an account,
or require paid API credit. The app does not fake or proxy those services.

## Workspace features

- Separate **Chat** and **Programming** workspaces with their own prompts and history.
- Permanent auto-saved conversations, restored with their complete messages.
- Sidebar history with a three-dot menu for **Archive**, **Rename**, and **Delete**.
  Nothing is deleted automatically.
- Up to **300 attachments** per message, with multi-select support.
- Local file inspection up to **1 GB per file**, including type, size, binary/text
  detection, and a safe text preview.
- Streaming responses, provider retry/failover, stop/regenerate, skills, model
  selection, attachments, code file cards, and workspace previews.
- Animated dark UI, team pipeline states, history transitions, and internal update
  prompts.

## Build

```bash
gradle clean assembleDebug
gradle clean assembleRelease   # signed with keystore/heroes.jks
```

GitHub Actions builds debug APKs on feature branches, produces signed APKs for the
`apk/` directory, and publishes tagged releases.
