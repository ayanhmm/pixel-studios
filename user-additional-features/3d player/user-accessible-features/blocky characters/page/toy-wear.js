// Toy-style characters: hair, hats and things on the back (2026-12-26), as real 3D pieces on the head and the body. Our own designs. Names start with ty.

const TY_HAIR = [["none", "No hair"], ["short", "Short"], ["spiky", "Spiky"], ["swept", "Swept fringe"], ["bob", "Bob"], ["long", "Long"], ["ponytail", "Ponytail"], ["buns", "Two buns"], ["curly", "Curly"], ["mohawk", "Mohawk"]];
const TY_HATS = [["none", "No hat"], ["cap", "Cap"], ["beanie", "Woolly hat"], ["tophat", "Top hat"], ["wizard", "Wizard hat"], ["crown", "Crown"], ["headband", "Headband"], ["headphones", "Headphones"], ["bow", "Bow"]];
const TY_BACKS = [["none", "Nothing"], ["backpack", "Backpack"], ["cape", "Cape"]];
const TY_COVERS = ["cap", "beanie", "tophat", "wizard"];   // hats that cover the top of the hair

/** A shell of hair round the head: edge(deg) is how far down it reaches there (deg: 0 the front, ±180 the back). */
function tyShell(M, edge, { grow = 0.55, locks = 0.25, w, swatch, n = 32 }) {
  const o = tyRoundOutline(1, n), wave = (i) => (i % 2 ? 1 : 0), R = (i) => TY_R + grow + locks * wave(i), top = 32 + grow;
  const row = (y, r) => o.map((p, i) => { const k = i === n ? 0 : i; return [p.x * r(k), typeof y === "function" ? y(p.deg > 180 ? p.deg - 360 : p.deg, k) : y, p.z * r(k)]; });
  const low = (deg, i) => edge(deg) - 0.5 * wave(i);
  tySurface(M, [row(low, () => TY_R - 0.3), row(low, (i) => R(i)), row((d, i) => Math.max(low(d, i), 30.3) * 0.5 + low(d, i) * 0.5, (i) => R(i)), row((d, i) => Math.max(low(d, i) + 0.05, 30.7), (i) => R(i)), row(31.7, (i) => R(i) - 0.45), row(top - 0.1, (i) => R(i) - 1.5), row(top + 0.15, () => 1.6), row(top + 0.2, () => 0)], () => swatch, w, true);
}
const tyEdge = (front, side, back) => (deg) => { const a = Math.abs(deg); return a < 48 ? front : a < 62 ? front + (side - front) * (a - 48) / 14 : a < 112 ? side : a < 128 ? side + (back - side) * (a - 112) / 16 : back; };
/** A place on the hair: deg round the head, high 0 (its middle) to 1 (the top). */
const tyOnHead = (deg, high, r = TY_R + 0.5) => { const a = high * Math.PI / 2, f = Math.cos(a), d = deg * TY_RAD; return [Math.sin(d) * f * r, 28.4 + Math.sin(a) * 4.1, Math.cos(d) * f * r]; };

function tyHair(M, style, { w, swatch, covered }) {
  if (style === "none") return;
  const o = { w, swatch, grow: covered ? 0.35 : 0.55, locks: covered ? 0.15 : 0.25 }, shell = (f, s, b, more) => tyShell(M, tyEdge(f, s, b), { ...o, ...more }), cone = (a, b, r0, r1, more) => tyCone(M, a, b, r0, r1, { w, swatch, ...more });
  const out = (p, by, up = 0) => { const c = [0, 28.6, 0], d = tyUnit(tySub(p, c)); return [p[0] + d[0] * by, p[1] + d[1] * by + up, p[2] + d[2] * by]; };
  if (style === "mohawk") { if (covered) return; for (let i = 0; i < 8; i++) { const t = (i / 7) * 150 - 42, a = t * TY_RAD, p = [0, 28 + Math.cos(a) * 4, -Math.sin(a) * 4.1]; cone(p, out(p, 2.6 - Math.abs(i - 3) * 0.22, 0.5), 1.15, 0.25, { sides: 4 }); } return; }
  if (style === "bob") return shell(30.5, 25.2, 24.6);
  if (style === "long") return shell(30.5, 24.7, 15.5);
  shell(30.6, 28.3, 26.4, style === "curly" ? { grow: 0.35 } : {});
  if (style === "ponytail") { cone([0, 29.6, -4.4], [0, 29.4, -6.2], 0.75, 0.95, { sides: 6 }); cone([0, 29.9, -6], [0, 25.5, -7.6], 1.35, 1.2, { sides: 6 }); cone([0, 25.6, -7.5], [0, 20.8, -6.8], 1.2, 0.2, { sides: 6 }); return; }
  if (covered) return;
  if (style === "spiky") for (const [high, count, by] of [[0.32, 9, 1.7], [0.62, 8, 2.1], [0.92, 3, 2]]) for (let i = 0; i < count; i++) { const deg = 360 * (i + high) / count; if (high < 0.5 && Math.abs(((deg + 180) % 360) - 180) < 48) continue; const p = tyOnHead(deg, high); cone(out(p, -0.9), out(p, by, 0.9), 1.45, 0.08, { sides: 4 }); }
  if (style === "swept") for (let i = 0; i < 5; i++) { const x = -3.2 + i * 1.45; cone([x - 0.5, 32.3, 3.1], [x + 1.6, 30.2 - 0.12 * i, 4.55 - Math.abs(x + 1) * 0.22], 1.15, 0.35, { sides: 5, squash: 0.8 }); }
  if (style === "buns") for (const s of [-1, 1]) tyBall(M, [s * 3.3, 33.3, -0.6], 1.9, { w, swatch, flat: true, n: 10 });
  if (style === "curly") for (const [high, count, r] of [[0.12, 11, 1.25], [0.45, 10, 1.35], [0.75, 6, 1.4], [1, 1, 1.5]]) for (let i = 0; i < count; i++) { const deg = 360 * (i + (high > 0.4 ? 0.5 : 0)) / count, front = Math.abs(((deg + 180) % 360) - 180) < 55; if (front && high < 0.4) continue; tyBall(M, tyOnHead(deg, high, TY_R + 0.2), r, { w, swatch, flat: true, n: 8 }); }
}

function tyHat(M, hat, { w, hat: colour, trim }) {
  if (hat === "none") return;
  const round = (r, rings, swatch, more) => tyColumn(M, { outline: tyRoundOutline(r), rings, w, swatch, ...more }), R = TY_R + 0.95;
  if (hat === "cap") { round(R, [[30.3, 0], [31.5, 0.05], [32.7, 0.5], [33.6, 1.4], [34.2, 2.7], [34.5, 4.4]].map(([y, i]) => ({ y, in: i })), colour);
    tyColumn(M, { outline: tyRoundOutline(3.9, 28, 3.6), rings: tyRings(30.25, 30.75, 0.2, [], 2), cz: 5.3, w, swatch: trim }); tyBall(M, [0, 34.5, 0], 0.5, { w, swatch: trim }); }
  if (hat === "beanie") { round(R - 0.1, [{ y: 30.6, in: 0 }, ...tyRings(28, 34.6, 3.2).filter((r) => r.y > 31)], colour); round(R + 0.25, tyRings(30.2, 31.9, 0.4), trim); tyBall(M, [0, 35.1, 0], 1.25, { w, swatch: trim, flat: true, n: 9 }); }
  if (hat === "tophat") { round(R + 1.9, tyRings(30.6, 31.2, 0.25, [], 2), colour); round(R - 0.3, tyRings(30.9, 37.6, 0.35), colour); round(R - 0.18, [{ y: 31.2, in: 0 }, { y: 32.5, in: 0 }], trim, { open: true }); }
  if (hat === "wizard") { round(R + 2.3, tyRings(30.6, 31.1, 0.22, [], 2), colour); round(R - 0.18, [{ y: 31.1, in: 0 }, { y: 32.3, in: 0.12 }], trim, { open: true });
    const rows = [[31, R - 0.3, 0], [33.5, 3.9, 0], [36, 2.6, -0.3], [38.2, 1.5, -1.1], [39.6, 0.7, -2.3], [40, 0, -3.2]].map(([y, r, z]) => tyRoundOutline(1).map((o) => [o.x * r, y, o.z * r + z])); tySurface(M, rows, () => colour, w); }
  if (hat === "crown") { round(R - 0.1, [{ y: 30.8, in: 0 }, { y: 32.7, in: -0.15 }], colour, { open: true }); for (let i = 0; i < 8; i++) { const a = i * 45 * TY_RAD, p = (y, r) => [Math.sin(a) * r, y, Math.cos(a) * r]; tyCone(M, p(32.4, R - 0.05), p(34.6, R + 0.15), 1.35, 0.1, { sides: 4, w, swatch: colour, squash: 0.35 }); tyBall(M, p(34.7, R + 0.15), 0.35, { w, swatch: trim, n: 8 }); tyBall(M, p(31.7, R + 0.02), 0.38, { w, swatch: trim, n: 8 }); } }
  if (hat === "headband") round(TY_R + 0.92, tyRings(30.35, 31.5, 0.2, [], 2), colour);
  if (hat === "headphones") { const arc = [...Array(9).keys()].map((i) => { const a = (-90 + i * 22.5) * TY_RAD; return [Math.sin(a) * 5.35, 28.6 + Math.cos(a) * 4.7, 0]; }); for (let i = 0; i < 8; i++) tyCone(M, arc[i], arc[i + 1], 0.42, 0.42, { sides: 8, w, swatch: colour, flat: false });
    for (const s of [-1, 1]) { tyBall(M, [s * 5.15, 28.3, 0], 1.75, { w, swatch: colour, stretch: [0.5, 1, 1] }); tyBall(M, [s * 5.7, 28.3, 0], 1.05, { w, swatch: trim, stretch: [0.45, 1, 1] }); } }
  if (hat === "bow") { for (const s of [-1, 1]) tyCone(M, [1.9, 33.3, 1.2], [1.9 + s * 2.6, 33.5 + s * 0.5, 1.2], 0.35, 1.55, { sides: 4, w, swatch: colour, squash: 0.55 }); tyBall(M, [1.9, 33.3, 1.2], 0.7, { w, swatch: trim, n: 10 }); }
}

function tyBack(M, back, { w, colour, trim, half }) {   // half: half the body's width
  if (back === "backpack") {
    const box = (hx, hz, r, y0, y1, cx, cz, swatch) => tyColumn(M, { outline: tyBoxOutline(hx, hz, r), rings: tyRings(y0, y1, r, [], 3), cx, cz, w, swatch });
    box(3.9, 1.7, 0.9, 14.6, 23.4, 0, -4.6, colour); box(2.7, 0.7, 0.45, 15.3, 19, 0, -6.5, trim); box(1, 0.35, 0.3, 23, 24.2, 0, -4.4, trim);
    for (const s of [-1, 1]) { box(0.6, 0.17, 0.12, 15.6, 24.15, s * (half - 2.3), 3.1, colour); box(0.6, 3.2, 0.12, 24, 24.3, s * (half - 2.3), 0, colour); }
  }
  if (back === "cape") {
    const rows = [[3.4, half + 1.6, -6.3], [10, half + 0.9, -5], [17, half + 0.1, -3.9], [23.4, half - 0.7, -3.3], [24.25, half - 1, -2.6]], n = 10;
    const sheet = (off, turn) => rows.map(([y, x, z]) => [...Array(n + 1).keys()].map((i) => { const t = (turn ? -1 : 1) * (1 - 2 * i / n); return [x * t, y, z - off - 0.35 * Math.cos(t * Math.PI * 2.5) * (1 - y / 26)]; }));
    tySurface(M, sheet(0.12, false), () => colour, w); tySurface(M, sheet(-0.02, true), () => trim, w);
    tyColumn(M, { outline: tyBoxOutline(half - 0.6, 3.3, 0.8), rings: tyRings(23.7, 24.35, 0.25, [], 2), w, swatch: colour });
  }
}
