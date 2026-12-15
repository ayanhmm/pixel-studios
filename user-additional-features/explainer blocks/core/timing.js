// ---- Explainer blocks: timing (2026-12-13, the owner). A scene is drawn as HTML and CSS with no scripts, and the renderer
// asks for any frame on its own, so every movement of a block is an @keyframes timed from the scene's start: the same
// time always gives the same frame. Times are seconds from the scene's start; a block's moments come from the scene's
// own (its start, its words…) as ctx.at gives them.

const xbClamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
// a number for CSS: fixed decimals, never "-0" or "1e-7"
const xbNum = (x, d = 3) => { const v = Math.round((Number(x) || 0) * 10 ** d) / 10 ** d; return Object.is(v, -0) ? "0" : String(v); };
// An @keyframes of this scene, named after it (two scenes on one page never mix); the same name and body twice: once.
function xbKeyframes(ctx, name, body) {
  const nm = `${ctx.id}-xb-${name}`, rule = `@keyframes ${nm}{${body}}`;
  if (!ctx.kf.includes(rule)) ctx.kf.push(rule);
  return nm;
}
// Values over the whole scene: keys [{t (s), css, ease? (the CSS timing on the way to the next key)}]. Held at the first
// before it and at the last after it. Returns the animation to put in a style.
function xbKeys(ctx, name, keys) {
  const D = Math.max(0.01, ctx.D), ks = keys.filter((k) => Number.isFinite(k.t)).map((k) => ({ ...k, t: xbClamp(k.t, 0, D) })).sort((a, b) => a.t - b.t);
  if (!ks.length) return "";
  const pct = (t) => xbNum((t / D) * 100, 3);
  const body = [`0%{${ks[0].css}${ks[0].t > 0 ? ";animation-timing-function:step-end" : ks[0].ease ? `;animation-timing-function:${ks[0].ease}` : ""}}`,
    ...ks.map((k) => `${pct(k.t)}%{${k.css}${k.ease ? `;animation-timing-function:${k.ease}` : ""}}`), `100%{${ks.at(-1).css}}`];
  return `${xbKeyframes(ctx, name, body.join(""))} ${D.toFixed(3)}s linear 0s 1 both`;
}
// Seen only from t0 to t1 (s): a step, no fade.
const xbShown = (ctx, name, t0, t1 = Infinity) => xbKeys(ctx, name, [{ t: 0, css: "opacity:0", ease: "step-end" }, { t: t0, css: "opacity:1", ease: "step-end" }, ...(Number.isFinite(t1) ? [{ t: t1, css: "opacity:0" }] : [])]);
// From one look to another between t0 and t0 + dur.
const xbTween = (ctx, name, from, to, t0, dur, ease = "cubic-bezier(.2,.8,.3,1)") => xbKeys(ctx, name, [{ t: t0, css: from, ease }, { t: t0 + Math.max(0.01, dur), css: to }]);
// Times for n things, one after another from a to b (s), at most `most` apart.
const xbSpread = (n, a, b, most = 1.2) => { if (n <= 0) return []; if (n === 1) return [a]; const step = Math.min(most, Math.max(0.15, (b - a) / (n - 1))); return Array.from({ length: n }, (_, k) => a + k * step); };
// A part's own moment (its when and offset, as a sound effect's), else d.
const xbWhen = (ctx, o, d) => { if (!o?.when) return d; const t = ctx.at(o.when, o.offset); return Number.isFinite(t) ? t : d; };
// An easing out of 0–1 (for counted numbers): fast, then settling.
const xbEaseOut = (p) => 1 - (1 - xbClamp(p)) ** 3;
