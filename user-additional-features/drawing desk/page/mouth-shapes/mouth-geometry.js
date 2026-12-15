// The nine lip-sync mouth shapes of Rhubarb's scheme (A to H, and X at rest) drawn from one mouth (2026-12-16, owner:
// "auto generate all mouth shapes in the drawing desk"). Pure functions, no page and no network: the board gives them
// what it measured of the character's mouth, they give back SVG markup, so node can test them (test/frontend).
//
//   describe(sources)  the mouth as a descriptor {cx, cy, w, ink, sw, inside, tongue, teeth, outline, rest} or null
//   shapes(desc)       the nine shapes: [{letter, layer, name, hint, svg}], svg = what goes inside the layer's group
//   frame(desc)        a viewBox string that shows a mouth of this size with room around it (for a small preview)
//
// A source is one drawn mouth layer: {role: "closed" | "open" | "other", box: {x, y, w, h}, paints: [{fill, stroke,
// strokeWidth, area}]}; its box and widths are in the board's units. Colours are as the browser reports them.
const DC_MOUTH = (() => {
  const LETTERS = ["a", "b", "c", "d", "e", "f", "g", "h", "x"];
  const NAMES = { a: ["A: lips together", "M, B, P"], b: ["B: teeth together", "K, S, T, EE"], c: ["C: open", "EH, AE"], d: ["D: wide open", "AA"], e: ["E: slightly round", "AO, ER"],
    f: ["F: puckered", "OO, W"], g: ["G: teeth on the lower lip", "F, V"], h: ["H: tongue up", "L"], x: ["X: at rest", "between words"] };
  const DEFAULT = { cx: 100, cy: 121, w: 22, ink: "#2b1d14", sw: 3, inside: "#5e1a1a", tongue: "#e46a6a", teeth: "#ffffff", outline: false, rest: false };
  const num = (v) => String(Math.round(v * 100) / 100);

  // a colour as #rrggbb, or null for none / transparent / anything not a colour
  const hex = (c) => {
    if (c == null) return null;
    const s = String(c).trim().toLowerCase();
    if (!s || s === "none" || s === "transparent" || s === "currentcolor") return null;
    let m = /^#([0-9a-f]{3})$/.exec(s); if (m) return "#" + [...m[1]].map((x) => x + x).join("");
    if ((m = /^#([0-9a-f]{6})/.exec(s))) return "#" + m[1];
    if ((m = /^rgba?\(\s*([\d.]+)[ ,]+([\d.]+)[ ,]+([\d.]+)(?:[ ,/]+([\d.]+%?))?\s*\)$/.exec(s))) {
      const a = m[4] == null ? 1 : m[4].endsWith("%") ? parseFloat(m[4]) / 100 : parseFloat(m[4]);
      return a === 0 ? null : "#" + [m[1], m[2], m[3]].map((x) => Math.max(0, Math.min(255, Math.round(parseFloat(x)))).toString(16).padStart(2, "0")).join("");
    }
    return { white: "#ffffff", black: "#000000", red: "#ff0000", pink: "#ffc0cb" }[s] || null;
  };
  const rgb = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
  const luma = (h) => { const [r, g, b] = rgb(h); return (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255; };
  const mix = (h, o, t) => { const a = rgb(h), b = rgb(o); return "#" + a.map((v, i) => Math.round(v + (b[i] - v) * t).toString(16).padStart(2, "0")).join(""); };
  const pinkish = (h) => { const [r, g, b] = rgb(h); return r > g + 30 && r > b + 10 && luma(h) > 0.3; };

  const describe = (sources) => {
    const src = (sources || []).filter((s) => s?.box && (s.box.w > 0 || s.box.h > 0));
    if (!src.length) return null;
    const by = (role) => src.find((s) => s.role === role), first = by("closed") || by("other") || src[0];
    const open = by("open") || by("other") || (first.role === "closed" ? null : first);
    const x0 = Math.min(...src.map((s) => s.box.x)), x1 = Math.max(...src.map((s) => s.box.x + s.box.w));
    const y0 = Math.min(...src.map((s) => s.box.y)), y1 = Math.max(...src.map((s) => s.box.y + s.box.h));
    const d = { ...DEFAULT, cx: (x0 + x1) / 2, cy: (y0 + y1) / 2, w: Math.max(8, Math.min(100, first.box.w >= 4 ? first.box.w : x1 - x0)), rest: first.role === "closed" };
    const paints = (s) => (s?.paints || []).map((p) => ({ fill: hex(p.fill), stroke: p.strokeWidth > 0 ? hex(p.stroke) : null, sw: Number(p.strokeWidth) || 0, area: Number(p.area) || 0 }));
    // its line: the first stroke found (the closed mouth's first), else the darkest fill
    const all = [first, ...src.filter((s) => s !== first)].flatMap(paints), stroked = all.find((p) => p.stroke);
    if (stroked) { d.ink = stroked.stroke; d.sw = Math.round(stroked.sw * 10) / 10; }
    else { d.sw = 0; const dark = all.filter((p) => p.fill).sort((p, q) => luma(p.fill) - luma(q.fill))[0]; if (dark) d.ink = dark.fill; }
    // what's inside an open mouth: its biggest dark fill; the tongue is the pink one; teeth the near-white one
    const fills = paints(open).filter((p) => p.fill).sort((p, q) => q.area - p.area), flat = fills.map((p) => p.fill);
    // one plain fill only (a lip colour): the inside is a darker, the tongue a lighter version of it
    const base = flat.find((c) => luma(c) < 0.85), dark = flat.find((c) => luma(c) < 0.55 && !pinkish(c));
    d.inside = dark || (base ? mix(base, "#000000", 0.5) : DEFAULT.inside);
    d.tongue = flat.find((c) => pinkish(c) && c !== d.inside && c !== base) || (!dark && base ? mix(base, "#ffffff", 0.4) : DEFAULT.tongue);
    d.teeth = flat.find((c) => luma(c) > 0.9) || DEFAULT.teeth;
    d.outline = paints(open).some((p) => p.stroke) && d.sw > 0;
    return d;
  };

  // the shapes are written for a mouth 22 wide (the house head's) around (0, 0) and scaled by the real width; stroke
  // widths, colours and the middle are the character's own
  const shapes = (desc) => {
    const d = { ...DEFAULT, ...desc }, u = d.w / 22, lw = d.sw > 0 ? d.sw : Math.max(2, Math.round(2.6 * u * 10) / 10), thin = Math.max(1, Math.round(lw * 5) / 10), bw = Math.max(1.2, Math.round(lw * 7) / 10);
    const P = (s) => s.replace(/(-?[\d.]+)[ ,]+(-?[\d.]+)/g, (_, x, y) => `${num(d.cx + x * u)} ${num(d.cy + y * u)}`);
    const path = (s, a) => `<path d="${P(s)}" ${a}/>`, ell = (x, y, rx, ry, a) => `<ellipse cx="${num(d.cx + x * u)}" cy="${num(d.cy + y * u)}" rx="${num(rx * u)}" ry="${num(ry * u)}" ${a}/>`;
    const line = `fill="none" stroke="${d.ink}" stroke-width="${lw}" stroke-linecap="round" stroke-linejoin="round"`;
    const rim = d.outline ? ` stroke="${d.ink}" stroke-width="${d.sw}" stroke-linejoin="round"` : "";
    const fill = (c) => `fill="${c}"${rim}`, bare = (c) => `fill="${c}"`;
    const m = {
      a: path("M-10 0.5 Q0 1.8 10 0.5", line),
      b: path("M-10 0 Q-5 -4.4 0 -4.4 Q5 -4.4 10 0 Q5 4.6 0 4.6 Q-5 4.6 -10 0Z", `fill="${d.teeth}" stroke="${d.ink}" stroke-width="${bw}" stroke-linejoin="round"`) + path("M-9.4 0.1 L9.4 0.1", `fill="none" stroke="${d.ink}" stroke-width="${Math.max(0.8, bw / 2)}" stroke-linecap="round"`),
      c: path("M-9.5 -2 Q-5 -5.4 0 -5.4 Q5 -5.4 9.5 -2 Q8.5 6.2 0 7.4 Q-8.5 6.2 -9.5 -2Z", fill(d.inside)) + ell(0, 4.4, 4.8, 2.3, bare(d.tongue)),
      d: path("M-10.5 -3 Q-5 -7.4 0 -7.4 Q5 -7.4 10.5 -3 Q10 9.5 0 13.4 Q-10 9.5 -10.5 -3Z", fill(d.inside)) + path("M-8.4 -3.8 Q0 -6.6 8.4 -3.8 L8 -1.2 Q0 -3.6 -8 -1.2Z", bare(d.teeth)) + ell(0, 8.8, 5.2, 2.8, bare(d.tongue)),
      e: path("M-7 -1 Q-7 -5.8 0 -5.8 Q7 -5.8 7 -1 Q7 6.2 0 6.8 Q-7 6.2 -7 -1Z", fill(d.inside)) + ell(0, 4, 3.4, 1.7, bare(d.tongue)),
      f: ell(0, 0.4, 5.6, 5.4, line) + ell(0, 0.4, 2.7, 3.1, bare(d.inside)),
      g: path("M-9 -1.5 Q0 -4.2 9 -1.5 Q8 3.4 0 4 Q-8 3.4 -9 -1.5Z", fill(d.inside)) + path("M-6.6 -2.9 Q0 -4.4 6.6 -2.9 L6.2 1.2 Q0 2.4 -6.2 1.2Z", bare(d.teeth)) + path("M-8.6 1.2 Q0 7.2 8.6 1.2", line),
      h: path("M-9 -2 Q-5 -5.2 0 -5.2 Q5 -5.2 9 -2 Q8 5.8 0 6.8 Q-8 5.8 -9 -2Z", fill(d.inside)) + path("M-7 -3.8 Q0 -5.8 7 -3.8 L6.6 -1.6 Q0 -3.4 -6.6 -1.6Z", bare(d.teeth)) + path("M-4.8 4.8 Q-5.6 0 -2 -0.8 Q0 -1.3 2 -0.8 Q5.6 0 4.8 4.8 Q0 6.2 -4.8 4.8Z", bare(d.tongue)),
      x: path("M-10 -1.5 Q0 5.6 10 -1.5", line),
    };
    return LETTERS.map((k) => ({ letter: k.toUpperCase(), layer: `mouth-${k}`, name: NAMES[k][0], hint: NAMES[k][1], svg: m[k] }));
  };

  const frame = (desc) => { const d = { ...DEFAULT, ...desc }, w = d.w * 1.8, h = w * 0.7; return `${num(d.cx - w / 2)} ${num(d.cy - h / 2)} ${num(w)} ${num(h)}`; };

  return { LETTERS, NAMES, DEFAULT, hex, luma, describe, shapes, frame };
})();
if (typeof module !== "undefined" && module.exports) module.exports = DC_MOUTH;
