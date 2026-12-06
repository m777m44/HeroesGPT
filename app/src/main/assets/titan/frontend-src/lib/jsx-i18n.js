// Wraps React's JSX runtime so every interface string is translated at render time.
// Chat content is rendered as HTML or marked dir="auto" / translate="no" and is left alone.
import * as R from "react/jsx-runtime";
import { tr } from "./i18n";

const ATTRS = ["title", "placeholder", "aria-label", "alt", "label", "hint"];
const child = c => typeof c === "string" ? tr(c) : Array.isArray(c) ? c.map(child) : c;

function localize(type, props) {
  if (!props || props.translate === "no") return props;
  const userContent = props.dir === "auto"; // translate its placeholder, never its content
  let out = props;
  const set = (k, v) => { if (v !== props[k]) { if (out === props) out = { ...props }; out[k] = v; } };
  if (typeof type === "string") {
    if (!userContent && "children" in props && type !== "textarea" && type !== "style") {
      const c = props.children;
      if (typeof c === "string") set("children", tr(c));
      else if (Array.isArray(c) && c.some(x => typeof x === "string")) set("children", c.map(child));
    }
    // an empty dir="auto" field has no text to infer from, so it takes the UI direction (placeholder, caret)
    if ((type === "input" || type === "textarea") && props.dir === "auto" && typeof props.value === "string" && !props.value) set("dir", document.documentElement.dir === "rtl" ? "rtl" : "ltr");
    for (const a of ATTRS) if (!(userContent && a === "title") && typeof props[a] === "string") set(a, tr(props[a]));
  }
  return out;
}
export const Fragment = R.Fragment;
export const jsx = (type, props, key) => R.jsx(type, localize(type, props), key);
export const jsxs = (type, props, key) => R.jsxs(type, localize(type, props), key);
