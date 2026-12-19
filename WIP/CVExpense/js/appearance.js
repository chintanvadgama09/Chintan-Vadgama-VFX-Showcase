// Appearance: accent colour (synced to account), text size and density (per device).
const root = document.documentElement;
const LS = { get: (k) => { try { return localStorage.getItem(k); } catch { return null; } }, set: (k, v) => { try { localStorage.setItem(k, v); } catch {} } };

export const DEFAULT_ACCENT = "#ff6a2b";
export const ACCENTS = [
  ["#ff6a2b", "Ember"],
  ["#f2b02e", "Amber"],
  ["#4cc38a", "Mint"],
  ["#22b8ae", "Teal"],
  ["#4a9eff", "Sky"],
  ["#8b7dff", "Iris"],
  ["#f2618e", "Rose"],
];
// Presets from the first version of the app, mapped to their current equivalents.
const LEGACY = { "#2a7f7a": "#22b8ae", "#5a6e96": "#4a9eff", "#5f7d58": "#4cc38a", "#9a5f45": "#ff6a2b", "#75587f": "#8b7dff", "#8f7535": "#f2b02e", "#94566a": "#f2618e" };
export const SIZES = [["0.95", "S"], ["1.1", "M"], ["1.22", "L"], ["1.36", "XL"]];
export const DENSITIES = [["comfortable", "Airy"], ["compact", "Compact"]];

const valid = (c) => /^#[0-9a-f]{6}$/i.test(c || "");
function luminance(hex) {
  const ch = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255).map((v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4));
  return 0.2126 * ch[0] + 0.7152 * ch[1] + 0.0722 * ch[2];
}

// The old build stored its teal default on every device, so an old teal here means "never chosen".
const saved = LS.get("cvx:accent");
let current = !valid(saved) || saved === "#2a7f7a" ? DEFAULT_ACCENT : LEGACY[saved] || saved;
export const getAccent = () => current;
export function applyAccent(hex) {
  hex = valid(hex) ? hex.toLowerCase() : DEFAULT_ACCENT;
  hex = current = LEGACY[hex] || hex;
  root.style.setProperty("--accent", hex);
  root.style.setProperty("--accent-ink", luminance(hex) > 0.2 ? "#120d0a" : "#ffffff");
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
