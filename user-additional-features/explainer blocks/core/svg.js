// ---- Explainer blocks: drawing helpers (2026-12-13, the owner). Every block is drawn in a box of its own whose size is its
// width (container-type:inline-size), so text sizes are in cqw of the box and a block looks the same at any size.

// The looks a block can take: its panel and its text.
const XB_THEMES = {
  dark: { panel: "rgba(14,16,22,.86)", text: "#ffffff", soft: "rgba(255,255,255,.72)", line: "rgba(255,255,255,.28)" },
  light: { panel: "rgba(255,255,255,.92)", text: "#15171c", soft: "rgba(21,23,28,.68)", line: "rgba(21,23,28,.22)" },
  none: { panel: "transparent", text: "#ffffff", soft: "rgba(255,255,255,.8)", line: "rgba(255,255,255,.35)" },
};
const XB_THEME_NAMES = Object.keys(XB_THEMES);
const xbColour = (v, d) => (/^#[0-9a-f]{6}$/i.test(String(v || "")) ? v : d);
const xbTheme = (look = {}) => ({ ...(XB_THEMES[look.theme] || XB_THEMES.dark), accent: xbColour(look.accent, "#ffc83d") });
const xbE = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
// A number as people read it (grouping, its decimals), with what goes before and after it.
function xbFormat(v, o = {}) {
  const d = Math.max(0, Math.min(3, Math.round(Number(o.decimals) || 0)));
  let s;
  try { s = Number(v).toLocaleString(o.grouping === "indian" ? "en-IN" : "en-US", { minimumFractionDigits: d, maximumFractionDigits: d }); } catch { s = Number(v).toFixed(d); }
  return `${o.prefix || ""}${s}${o.suffix || ""}`;
}
// A line through points (x, y in the box's units) as an SVG path: drawn on with stroke-dashoffset (pathLength 1).
const xbPathD = (pts) => pts.map((p, k) => `${k ? "L" : "M"}${xbNum(p.x, 2)} ${xbNum(p.y, 2)}`).join(" ");
// How far along a line each point is (0–1), to draw it on point by point.
function xbAlong(pts) {
  const seg = pts.slice(1).map((p, k) => Math.hypot(p.x - pts[k].x, p.y - pts[k].y)), total = seg.reduce((a, b) => a + b, 0) || 1;
  let s = 0; return [0, ...seg.map((d) => (s += d) / total)];
}
// A line drawn on as times pass: at times[k] it has reached point k.
const xbDrawOn = (ctx, name, pts, times, ease = "ease-in-out") => { const f = xbAlong(pts); return xbKeys(ctx, name, times.map((t, k) => ({ t, css: `stroke-dashoffset:${xbNum(1 - f[k], 4)}`, ease }))); };
