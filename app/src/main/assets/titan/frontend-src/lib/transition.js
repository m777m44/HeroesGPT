// Full-screen loading veil (language / font switch): fade in, play the loading .tgs (360 spin) once, apply, fade out.
import { flushSync } from "react-dom";
import { загрузить, кадр } from "./lottie";
import { setLang, loadLanguage } from "./i18n";
import { setFont } from "./look";

let busy = false;
const wait = ms => new Promise(r => setTimeout(r, ms));

async function veil(prepare, apply) {
  if (busy) return;
  busy = true;
  const loading = prepare(); // runs while the veil plays
  let ready = false;
  const reduce = matchMedia("(prefers-reduced-motion: reduce)").matches;
  const theme = document.documentElement.dataset.theme === "dark" ? "dark" : "light";
  const v = document.createElement("div");
  v.className = "lang-veil";
  const canvas = v.appendChild(document.createElement("canvas"));
  document.body.appendChild(v);
  try {
    const data = await Promise.race([загрузить(`/animations/loading/${theme}.tgs`), wait(2500).then(() => null)]).catch(() => null);
    const size = Math.round(canvas.getBoundingClientRect().width * Math.min(devicePixelRatio || 1, 2));
    canvas.width = canvas.height = size;
    const ctx = canvas.getContext("2d");
    if (data) кадр(ctx, data, data.ip, size, size);
    await v.animate({ opacity: [0, 1] }, { duration: reduce ? 1 : 320, easing: "ease", fill: "forwards" }).finished;
    ready = await loading;
    if (ready) flushSync(apply);
    const fonts = document.fonts?.ready?.catch(() => {}) || Promise.resolve();
    if (data && !reduce) {
      const frames = data.op - data.ip, ms = frames / data.fr * 1000;
      await new Promise(done => {
        const t0 = performance.now();
        const step = now => {
          const f = Math.min(frames - 1, Math.max(0, (now - t0) / 1000 * data.fr));
          кадр(ctx, data, data.ip + f, size, size);
          if (now - t0 < ms) requestAnimationFrame(step); else done();
        };
        requestAnimationFrame(step);
        setTimeout(done, ms + 600); // background tabs pause animation frames
      });
    } else await wait(250);
    await Promise.race([fonts, wait(1500)]);
    await v.animate({ opacity: [1, 0] }, { duration: reduce ? 1 : 360, easing: "ease", fill: "forwards" }).finished;
  } finally {
    if (ready) apply();
    v.remove();
    busy = false;
  }
}

export const switchLanguage = code => veil(() => loadLanguage(code), () => setLang(code));

export function switchFont(font) {
  const cur = document.documentElement.dataset.font;
  if (cur === font) return;
  return veil(async () => {
    // make sure the web fonts are ready before the switch so nothing flashes
    if (font === "default") await Promise.race([Promise.all([...document.fonts].filter(f => f.style === "normal").map(f => f.load().catch(() => {}))), wait(1500)]);
    return true;
  }, () => setFont(font));
}
