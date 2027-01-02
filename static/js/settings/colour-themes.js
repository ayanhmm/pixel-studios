// ---- Site Settings → Appearance → Colours (2026-12-30, owner's spec part D): the studio's own colours as a theme.
// A theme is three colours for each side, light and dark: main (buttons and links), background and text. The rest of the site's
// tokens (shell/themes-and-basics.css) are worked out from them; "More colours" may set panels, lines, quiet text and a second colour.
// Default writes no token at all, so the studio looks exactly as it did. Success, warning and error stay green, amber and red:
// they are only made lighter or darker until they read on the new background. A video's own colours never change.
// Kept in prefs (with Light or dark): prefs.colours = {pick, own: [themes]}, and prefs.colourVars = {dark, light}: the worked-out tokens,
// which the small script in index.html and intro.html puts on the page before it is first drawn (it checks them the same way: ctSafe).
const CT_HEX = /^#[0-9a-f]{6}$/i;
const CT_VALUE = /^(#[0-9a-f]{6}|rgba\(\d{1,3}, \d{1,3}, \d{1,3}, (0|1|0?\.\d{1,3})\)|linear-gradient\(180deg, #[0-9a-f]{6}, #[0-9a-f]{6}\))$/i;
const CT_KEY = /^--[a-z][a-z0-9-]{0,23}$/;
const CT_MORE = ["panel", "line", "muted", "two"];   // "More colours"
// the ready themes: [id, name, {dark, light}] (Default has no colours: it is the studio as it always was). (2027-01-02) The others
// are in configs/lists/colour-themes.json, read when the page opens (/lists.js); one with a wrong colour is left out (the server
// names it in the log: config/ColourThemes.java).
const CT_SIDES = ["dark", "light"], CT_THREE = ["main", "bg", "text"];
const ctWhole = (t) => t && typeof t.id === "string" && /^[a-z0-9-]{1,40}$/.test(t.id) && t.id !== "default" && typeof t.name === "string" && t.name.trim()
  && CT_SIDES.every((k) => CT_THREE.every((c) => CT_HEX.test(String(t[k]?.[c] ?? ""))));
const CT_READY = [["default", "Default", null], ...(LISTS_NOW()["colour-themes"]?.themes || []).filter(ctWhole)
  .map((t) => [t.id, t.name, Object.fromEntries(CT_SIDES.map((k) => [k, Object.fromEntries(CT_THREE.map((c) => [c, t[k][c]]))]))])];
// the meaning colours of Default, each side: they keep their hue on any background (a wrong one is left as the styles have it)
const CT_MEANING = Object.fromEntries(CT_SIDES.map((k) => [k, Object.fromEntries(Object.entries(LISTS_NOW()["colour-themes"]?.meaning?.[k] || {})
  .filter(([n, v]) => ["ok", "warn", "bad"].includes(n) && CT_HEX.test(String(v))))]));

// ---- colour sums ----
const ctRgb = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
const ctHex = (c) => "#" + c.map((v) => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, "0")).join("");
const ctMix = (a, b, t) => { const x = ctRgb(a), y = ctRgb(b); return ctHex(x.map((v, i) => v + (y[i] - v) * t)); };   // t of b in a
const ctRgba = (h, a) => `rgba(${ctRgb(h).join(", ")}, ${a})`;
function ctLum(h) { return ctRgb(h).map((v) => { v /= 255; return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; }).reduce((s, v, i) => s + v * [0.2126, 0.7152, 0.0722][i], 0); }
function ctContrast(a, b) { const x = ctLum(a), y = ctLum(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); }
function ctHsl(h) {
  const [r, g, b] = ctRgb(h).map((v) => v / 255), mx = Math.max(r, g, b), mn = Math.min(r, g, b), l = (mx + mn) / 2, d = mx - mn;
  if (!d) return [0, 0, l];
  const s = d / (1 - Math.abs(2 * l - 1)), hue = mx === r ? ((g - b) / d) % 6 : mx === g ? (b - r) / d + 2 : (r - g) / d + 4;
  return [(hue * 60 + 360) % 360, s, l];
}
function ctFromHsl([hh, s, l]) {
  const c = (1 - Math.abs(2 * l - 1)) * s, x = c * (1 - Math.abs(((hh / 60) % 2) - 1)), m = l - c / 2;
  const [r, g, b] = hh < 60 ? [c, x, 0] : hh < 120 ? [x, c, 0] : hh < 180 ? [0, c, x] : hh < 240 ? [0, x, c] : hh < 300 ? [x, 0, c] : [c, 0, x];
  return ctHex([r, g, b].map((v) => (v + m) * 255));
}
/** The colour nearest to fg, in the same hue, that reads on bg at `need`:1 (lighter on a dark background, darker on a light one). */
function ctReadable(fg, bg, need) {
  if (ctContrast(fg, bg) >= need) return fg;
  const [hh, s, l0] = ctHsl(fg), up = ctLum(bg) < 0.18, end = up ? 1 : 0;
  let lo = l0, hi = end, best = ctFromHsl([hh, s, end]);
  for (let i = 0; i < 24; i++) { const mid = (lo + hi) / 2, c = ctFromHsl([hh, s, mid]); if (ctContrast(c, bg) >= need) { best = c; hi = mid; } else lo = mid; }
  return ctContrast(best, bg) >= need ? best : up ? "#ffffff" : "#000000";
}
const ctTurn = (h, deg) => { const [hh, s, l] = ctHsl(h); return ctFromHsl([(hh + deg + 360) % 360, s, l]); };

// ---- a side's tokens from its colours ----
/** {main, bg, text, more?} of one side → the tokens it sets. light: the light side? Nothing here reads the page. */
function ctTokens(c, light) {
  const m = c.more || {}, { main, bg, text } = c, grad = (a, b) => `linear-gradient(180deg, ${a}, ${b})`;
  const panel = m.panel || (light ? ctMix(bg, "#ffffff", 0.75) : ctMix(bg, text, 0.05)), panel2 = light ? ctMix(bg, text, 0.07) : ctMix(bg, text, 0.1);
  const line = m.line || ctMix(bg, text, light ? 0.15 : 0.17);
  const muted = m.muted || ctReadable(ctReadable(ctMix(text, bg, 0.4), bg, 4.5), panel2, 4.5);
  const dark = ctMix(bg, "#000000", 0.6), onAccent = ctContrast("#ffffff", main) >= ctContrast(dark, main) ? "#ffffff" : light ? "#ffffff" : "#0b0d12";
  const t = { "--bg": bg, "--panel": panel, "--panel2": panel2, "--line": line, "--text": text, "--muted": muted, "--accent": main, "--on-accent": onAccent,
    "--crop-bg": ctMix(main, bg, 0.7), "--glow3": ctRgba(main, light ? ".05" : ".07"), "--topbar": ctRgba(bg, light ? ".85" : ".82"),
    "--accent-two": m.two || ctTurn(main, 35), "--accent-wash": ctRgba(main, ".06"),
    "--paper": light ? ctMix(bg, "#fffdf6", 0.85) : ctMix(bg, "#fdf6e3", 0.06), "--desk-paper": light ? ctMix(panel, "#fffdf8", 0.5) : panel,
    "--sec-1": grad(light ? ctMix(bg, "#ffffff", 0.5) : ctMix(bg, text, 0.035), light ? bg : ctMix(bg, text, 0.02)),
    "--sec-2": grad(panel, light ? ctMix(panel, bg, 0.4) : ctMix(bg, text, 0.045)), "--sec-3": grad(ctMix(bg, text, light ? 0 : 0.1), ctMix(bg, text, light ? 0 : 0.08)),
    "--sec-table": ctMix(bg, text, light ? 0.05 : 0.015), "--sec-line": ctMix(bg, text, light ? 0.25 : 0.27) };
  if (light) t["--sec-3"] = grad("#ffffff", "#ffffff");
  for (const [k, v] of Object.entries(CT_MEANING[light ? "light" : "dark"])) {   // green, amber and red, readable on this background
    const c3 = ctReadable(ctReadable(v, bg, 3), panel, 3), soft = ctMix(bg, c3, light ? 0.16 : 0.2);
    Object.assign(t, { [`--${k}`]: c3, [`--${k}-bg`]: soft, [`--${k}-ink`]: ctReadable(c3, soft, 4.5) });
  }
  t["--bad-line"] = ctMix(bg, t["--bad"], light ? 0.35 : 0.3);
  return t;
}
/** What reads badly on a side: [{what, key (the colour to change), fg, bg, need, ratio}] (4.5:1 for text, 3:1 for large text and edges). */
function ctChecks(c, light) {
  const t = ctTokens(c, light), out = [];
  const pair = (what, key, fg, bg, need) => { const ratio = ctContrast(fg, bg); if (ratio < need) out.push({ what, key, fg, bg, need, ratio: Math.round(ratio * 10) / 10 }); };
  pair("Text on the background", "text", t["--text"], t["--bg"], 4.5);
  pair("Text on a panel", "text", t["--text"], t["--panel"], 4.5);
  pair("Text on a card on a panel", "text", t["--text"], t["--panel2"], 4.5);
  pair("Quiet text on the background", "muted", t["--muted"], t["--bg"], 4.5);
  pair("Quiet text on a panel", "muted", t["--muted"], t["--panel"], 4.5);
  pair("The main colour on the background (links, edges, big words)", "main", t["--accent"], t["--bg"], 3);
  pair("Words on a button in the main colour", "main", t["--on-accent"], t["--accent"], 4.5);
  return out;
}
/** The nearest readable colour for a check: a changed copy of the side's colours (light: the light side?). */
function ctFix(c, check, light) {
  const out = { ...c, more: { ...(c.more || {}) } };
  if (check.key === "main") {   // the main colour must read on the background (3:1) and carry its button's words (4.5:1)
    const fits = (x) => ctContrast(x, c.bg) >= 3 && ctContrast(ctTokens({ ...out, main: x }, light)["--on-accent"], x) >= 4.5;
    let m = ctReadable(c.main, c.bg, 3);
    const [hh, s] = ctHsl(m);
    for (let l = ctHsl(m)[2], i = 0; i < 100 && !fits(m); i++) { l = Math.max(0, Math.min(1, l + (light ? -0.01 : 0.01))); m = ctFromHsl([hh, s, l]); }
    out.main = m;
  } else if (check.key === "muted") out.more.muted = ctReadable(ctReadable(check.fg, check.bg, check.need), c.bg, 4.5);
  else out.text = ctReadable(ctReadable(c.text, check.bg, check.need), c.bg, 4.5);
  if (!Object.keys(out.more).length) delete out.more;
  return out;
}

// ---- keeping and loading ----
/** A theme as kept, checked: {id, name, dark, light} or null. A damaged one is left out (its pick falls back to Default). */
function ctThemeOk(x) {
  if (!x || typeof x !== "object" || typeof x.id !== "string" || !/^[a-z0-9-]{1,40}$/.test(x.id) || typeof x.name !== "string") return null;
  const side = (s) => {
    if (!s || !["main", "bg", "text"].every((k) => CT_HEX.test(s[k] || ""))) return null;
    const more = Object.fromEntries(CT_MORE.filter((k) => CT_HEX.test(s.more?.[k] || "")).map((k) => [k, s.more[k].toLowerCase()]));
    return { main: s.main.toLowerCase(), bg: s.bg.toLowerCase(), text: s.text.toLowerCase(), ...(Object.keys(more).length ? { more } : {}) };
  };
  const dark = side(x.dark), light = side(x.light);
  return dark && light ? { id: x.id, name: x.name.trim().slice(0, 40) || "My colours", dark, light } : null;
}
function ctState() {
  const c = prefs.colours && typeof prefs.colours === "object" ? prefs.colours : {};
  const own = (Array.isArray(c.own) ? c.own : []).map(ctThemeOk).filter(Boolean).slice(0, 30);
  const pick = typeof c.pick === "string" && (CT_READY.some(([id]) => id === c.pick) || own.some((t) => t.id === c.pick)) ? c.pick : "default";
  return { pick, own };
}
/** A theme's colours by id: {dark, light}, or null for Default (or one that isn't there). */
function ctColoursOf(id, st = ctState()) { return CT_READY.find(([x]) => x === id)?.[2] || st.own.find((t) => t.id === id) || null; }
/** The tokens kept for the page's first paint, only the ones that pass (ctSafe): {dark, light} or null. */
const ctSafe = (side) => Object.fromEntries(Object.entries(side && typeof side === "object" ? side : {}).filter(([k, v]) => CT_KEY.test(k) && typeof v === "string" && CT_VALUE.test(v)).slice(0, 80));
/** The style that puts a theme on the page: the dark side on :root, the light one where the light theme shows (picked, or Auto on a light Mac). */
function ctCss(vars) {
  if (!vars) return "";
  const list = (s) => Object.entries(ctSafe(s)).map(([k, v]) => `${k}: ${v};`).join(" ");
  const d = list(vars.dark), l = list(vars.light);
  return d && l ? `:root { ${d} }\n:root[data-theme="light"] { ${l} }\n@media (prefers-color-scheme: light) { :root:not([data-theme="dark"]) { ${l} } }` : "";
}
/** Puts the picked theme on the page (and keeps its tokens for the next first paint). Canvases hear "colours-changed" and draw again. */
function ctApply() {
  const st = ctState(), c = ctColoursOf(st.pick, st);
  const vars = c ? { dark: ctTokens(c.dark, false), light: ctTokens(c.light, true) } : null;
  if (vars) prefs.colourVars = vars; else delete prefs.colourVars;
  ctPaint(vars);
}
function ctPaint(vars) {
  const css = ctCss(vars); let el = document.getElementById("colour-theme");
  if (!css) el?.remove();
  else { if (!el) { el = document.createElement("style"); el.id = "colour-theme"; document.head.appendChild(el); } el.textContent = css; }
  document.dispatchEvent(new Event("colours-changed"));
}
// at start: a damaged theme falls back to Default, and the tokens are worked out again (the first paint used the kept ones);
// light or dark, and the Mac's own switch, also tell canvases to draw again
(() => {
  const before = JSON.stringify([prefs.colours, prefs.colourVars]);
  if (prefs.colours !== undefined) prefs.colours = ctState();
  ctApply();
  if (JSON.stringify([prefs.colours, prefs.colourVars]) !== before) savePrefs();
  // a canvas drawn in the site's colours keeps how to draw itself again as canvas.redrawColours (the audio bridge's strip and beat tool,
  // the voice studio's takes and equaliser): each on screen is drawn again, a frame later, once the new colours apply
  document.addEventListener("colours-changed", () => requestAnimationFrame(() => document.querySelectorAll("canvas").forEach((cv) => { try { cv.redrawColours?.(); } catch { /* a canvas that went away */ } })));
  try { matchMedia("(prefers-color-scheme: light)").addEventListener("change", () => document.dispatchEvent(new Event("colours-changed"))); } catch { /* an old browser */ }
})();
