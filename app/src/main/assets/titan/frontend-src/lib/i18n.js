import { useSyncExternalStore } from "react";
// Languages are discovered at runtime: drop <code>.json into ../i18 and reload.
const EN = { code: "en", name: "English", english: "English", dir: "ltr" };
export let LANGS = [EN];
const DICT = { en: {} };
const META = { en: EN };
let patterns = [];
const root = document.documentElement;
let lang = "en";
const esc = s => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
const compile = dict => Object.keys(dict).filter(k => k.includes("{0}"))
  .map(k => [new RegExp("^" + k.split("{0}").map(esc).join("(.+?)") + "$", "s"), k]);

export async function refreshLanguages() {
  try {
    const list = await (await fetch("/i18/index.json", { cache: "no-store" })).json();
    LANGS = list.some(l => l.code === "en") ? list : [EN, ...list];
  } catch {}
  return LANGS;
}

export async function loadLanguage(code) {
  try {
    const r = await fetch(`/i18/${encodeURIComponent(code)}.json`, { cache: "no-store" });
    if (!r.ok) return code === "en";
    const data = await r.json();
    DICT[code] = data.strings;
    META[code] = data._meta;
    return true;
  } catch { return code === "en"; }
}

export const currentMeta = () => META[lang];

export async function initLanguage() {
  let saved = "en";
  try { saved = localStorage.getItem("ps_lang") || "en"; } catch {}
  await refreshLanguages();
  if (saved !== "en" && await loadLanguage(saved)) { lang = saved; patterns = compile(DICT[lang]); }
  paint();
}

export function tr(text) {
  if (lang === "en" || typeof text !== "string") return text;
  const key = text.trim();
  if (!key) return text;
  const dict = DICT[lang];
  let out = Object.hasOwn(dict, key) ? dict[key] : null;
  if (out === null) {
    for (const [rx, k] of patterns) {
      const m = key.match(rx);
      if (m) { out = dict[k].replace("{0}", () => m[1]); break; }
    }
  }
  return out === null ? text : text.replace(key, () => out);
}

const paint = () => { root.lang = lang; root.dir = META[lang].dir; };
const subs = new Set();
const sub = f => { subs.add(f); return () => subs.delete(f); };
export const useLang = () => useSyncExternalStore(sub, () => lang);

export function setLang(code) {
  if (!DICT[code] || code === lang) return;
  lang = code;
  patterns = compile(DICT[code]);
  try { localStorage.setItem("ps_lang", code); } catch {}
  paint();
  subs.forEach(f => f());
}
