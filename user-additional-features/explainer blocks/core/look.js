// ---- Smart overlays: every part's colour and size (2026-12-28, owner: "in all smart overlays, allow changing colors of all
// elements via the look option - and aswell as change dimentions wherever possible too"). A block says what it has:
//   colours(d, th, got) → [[key, name, its usual colour]]     got(key, usual): what is chosen for another part, so parts can follow one
//   sizes(d, chosen colours) → [[key, name, least, most, usual = 100, unit = "%"]]
// and asks for them while it draws: b.col(key), b.sz(key) (1 = its usual size), b.cq(n, key) (n cqw at that size), b.raw(key).
// A scene keeps only what was changed: look: {theme, accent, colours: {key: "#rrggbb"}, sizes: {key: number}}. With nothing
// changed a block is drawn exactly as before. server/validation/OverlayLook.java checks the same names.

const xbRgb = (css) => { const h = /^#([0-9a-f]{6})$/i.exec(css || ""); if (h) return [0, 2, 4].map((k) => parseInt(h[1].slice(k, k + 2), 16)); const m = /rgba?\(([^)]+)\)/.exec(css || ""); return m ? m[1].split(",").slice(0, 3).map(Number) : null; };
const xbAlpha = (css) => { if (!css || css === "transparent") return 0; const m = /rgba\([^)]*,\s*([\d.]+)\)/.exec(css); return m ? Number(m[1]) : 1; };
/** A colour as a colour box shows it (one that lets the panel through: as it looks on the panel). */
function xbHex(css, over = "#0e1016") {
  const c = xbRgb(css), o = xbRgb(over) || [14, 16, 22], a = c ? xbAlpha(css) : 0;
  return "#" + [0, 1, 2].map((k) => Math.round((c ? c[k] : 0) * a + o[k] * (1 - a)).toString(16).padStart(2, "0")).join("");
}
const xbPlainPanel = (theme) => (XB_THEMES[theme] || XB_THEMES.dark).panel;
/** A block's look ready to draw with or to list in its settings. */
function xbLook(blk, d, look = {}) {
  const chosen = look.colours || {}, given = look.sizes || {}, th = xbTheme(look), got = (k, usual) => xbColour(chosen[k], usual), own = blk.panel !== false;
  const usualSolid = Math.round(xbAlpha(th.panel) * 100) || (xbColour(chosen.panel) ? 86 : 0);
  const sizes = [...(own ? [["solid", "How solid the panel is", 0, 100, usualSolid], ["corners", "Round corners", 0, 300], ["padding", "Space inside", 30, 200]] : []), ...(blk.sizes?.(d, chosen) || [])];
  const sizeOf = (k) => sizes.find(([x]) => x === k), usualOf = (k) => sizeOf(k)?.[4] ?? 100;
  const raw = (k) => { const s = sizeOf(k), v = Number(given[k]); return s && given[k] != null && Number.isFinite(v) ? xbClamp(v, s[2], s[3]) : usualOf(k); };
  if (own && (xbColour(chosen.panel) || given.solid != null)) { const a = raw("solid") / 100; th.panel = a ? `rgba(${(xbRgb(xbColour(chosen.panel, th.panel)) || [14, 16, 22]).join(",")},${xbNum(a, 2)})` : "transparent"; }
  const colours = [...(own ? [["panel", "Panel", xbPlainPanel(look.theme)]] : []), ...(blk.colours?.(d, th, got) || [])];
  const col = (k) => (k === "panel" ? th.panel : got(k, colours.find(([x]) => x === k)?.[2]));
  const sz = (k) => raw(k) / (usualOf(k) || 100);
  return { th, colours, sizes, col, raw, sz, cq: (n, k) => `${xbNum(n * sz(k), 3)}cqw`, changed: (k) => !!xbColour(chosen[k]), given: (k) => given[k] != null };
}
