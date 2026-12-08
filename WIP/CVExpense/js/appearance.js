// Appearance: accent colour (synced to account), text size and density (per device).
const root = document.documentElement;
const LS = { get: (k) => { try { return localStorage.getItem(k); } catch { return null; } }, set: (k, v) => { try { localStorage.setItem(k, v); } catch {} } };

export const DEFAULT_ACCENT = "#2a7f7a";
export const ACCENTS = [
  ["#2a7f7a", "Teal"],
  ["#5a6e96", "Slate"],
  ["#5f7d58", "Sage"],
  ["#9a5f45", "Clay"],
  ["#75587f", "Plum"],
  ["#8f7535", "Ochre"],
  ["#94566a", "Rose"],
  ["#4f5560", "Graphite"],
];
export const SIZES = [["0.95", "S"], ["1.1", "M"], ["1.22", "L"], ["1.36", "XL"]];
export const DENSITIES = [["comfortable", "Airy"], ["compact", "Compact"]];

const valid = (c) => /^#[0-9a-f]{6}$/i.test(c || "");
function luminance(hex) {
  const ch = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255).map((v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4));
  return 0.2126 * ch[0] + 0.7152 * ch[1] + 0.0722 * ch[2];
}

export const getAccent = () => (valid(LS.get("cvx:accent")) ? LS.get("cvx:accent") : DEFAULT_ACCENT);
export function applyAccent(hex) {
  hex = valid(hex) ? hex.toLowerCase() : DEFAULT_ACCENT;
  root.style.setProperty("--accent", hex);
  root.style.setProperty("--accent-ink", luminance(hex) > 0.36 ? "#111413" : "#f1f6f5");
  LS.set("cvx:accent", hex);
  return hex;
}

export const getScale = () => (SIZES.some((s) => s[0] === LS.get("cvx:fs")) ? LS.get("cvx:fs") : "1.1");
export function applyScale(v) { root.style.setProperty("--fs", v); LS.set("cvx:fs", v); }

export const getDensity = () => (LS.get("cvx:density") === "compact" ? "compact" : "comfortable");
export function applyDensity(d) { root.dataset.density = d; LS.set("cvx:density", d); }

export function initAppearance() {
  applyAccent(getAccent());
  applyScale(getScale());
  applyDensity(getDensity());
}
