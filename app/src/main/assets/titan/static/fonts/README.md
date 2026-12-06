# Fonts (self-hosted)

Everything here is served from `/fonts/<file>`; nothing is loaded from the internet.
Put the files below in this folder (exact names), then run `node build.mjs`. A missing file just falls back to the next font in the stack.

| File to add | Family | Used for | Download |
|---|---|---|---|
| `Inter-Regular.woff2`, `Inter-Medium.woff2`, `Inter-SemiBold.woff2` | Inter | UI text | https://github.com/rsms/inter/releases (or https://fonts.google.com/specimen/Inter) |
| `SourceSerif4-Variable.woff2`, `SourceSerif4-Italic-Variable.woff2` | Source Serif 4 | titles + message text | https://fonts.google.com/specimen/Source+Serif+4 · https://github.com/adobe-fonts/source-serif |
| `JetBrainsMono-Regular.woff2`, `JetBrainsMono-Bold.woff2` | JetBrains Mono | code | https://www.jetbrains.com/lp/mono/ · https://github.com/JetBrains/JetBrainsMono |
| `NotoSansArabic-Variable.woff2` | Noto Sans Arabic | Arabic UI text | https://fonts.google.com/noto/specimen/Noto+Sans+Arabic |
| `NotoNaskhArabic-Variable.woff2` | Noto Naskh Arabic | Arabic message text | https://fonts.google.com/noto/specimen/Noto+Naskh+Arabic |

Original stack also named `Styrene B` and `Tiempos Text` (commercial, Commercial Type / Klim: https://commercialtype.com/catalog/styrene · https://klim.co.nz/retail-fonts/tiempos-text/). They are not bundled; Inter and Source Serif 4 replace them.

Bundled fallbacks (subset to Latin + Arabic): `Lora-*.woff`, `DejaVuSans*.woff`, `DejaVuSansMono*.woff`. All the woff2 files in the table are already in this folder.
TTF/OTF from the sites above can be converted to woff2 with `pyftsubset font.ttf --flavor=woff2 --output-file=font.woff2 --unicodes='*'` (needs `brotli`).
