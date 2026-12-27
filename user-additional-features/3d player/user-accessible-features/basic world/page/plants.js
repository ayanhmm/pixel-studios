// Basic world: the trees (2026-12-26). Each draws one tree around 0, 0, 0 with a pen (shapes.js); r() gives the next number 0..1 of the land, so no two are the same.
// Names start with wb.

const wbCrown = (p, colour, x, y, z, s, r, o = {}) => p.ball(colour, x, y, z, s, { sy: 0.9, rough: 0.35, seed: Math.floor(r() * 90), under: 0.35, detail: 1, ...o });
function wbLeafy(p, r, trunk, leaves, h = 2.2, s = 1.5) {   // a trunk and a crown of three or four soft balls
  const c = leaves[Math.floor(r() * leaves.length)];
  p.cyl(trunk, 0, -0.3, 0, 0.24, h + 0.9, { top: 0.6, seg: 7 });
  wbCrown(p, c, 0, h + s * 0.75, 0, s, r);
  for (let i = 0; i < 3; i++) { const a = r() * 6.28; wbCrown(p, leaves[Math.floor(r() * leaves.length)], Math.cos(a) * s * 0.62, h + s * (0.35 + r() * 0.8), Math.sin(a) * s * 0.62, s * (0.55 + r() * 0.2), r); }
}
function wbPine(p, r, green, snow) {
  const h = 4.2 + r() * 2.6, w = 1.25 + r() * 0.4, n = 4;
  p.cyl("#6b4a30", 0, -0.3, 0, 0.22, 1.5, { seg: 7 });
  for (let i = 0; i < n; i++) { const k = i / n, y = 0.9 + k * h * 0.78, rr = w * (1 - k * 0.68), hh = h * 0.36; p.cone(green, 0, y, 0, rr, hh, { seg: 9, ry: r() * 3 }); if (snow) p.cone("#f4f8ff", 0, y + hh * 0.42, 0, rr * 0.62, hh * 0.62, { seg: 9, ry: r() * 3 }); }
}
const WB_TREES = {
  round: (p, r) => wbLeafy(p, r, "#7a5638", ["#4e9a3d", "#5fab48", "#438a38"], 1.8 + r() * 0.8, 1.35 + r() * 0.4),
  tall: (p, r) => wbLeafy(p, r, "#6a4a31", ["#3f7f38", "#4b8f3f"], 3.2 + r(), 1.5 + r() * 0.3),
  amber: (p, r) => wbLeafy(p, r, "#6e4b32", ["#e09a2e", "#eab03c", "#d9822b"], 1.9 + r() * 0.8, 1.4 + r() * 0.4),
  russet: (p, r) => wbLeafy(p, r, "#5f4330", ["#c4502c", "#b23f2a", "#d8662f"], 2 + r() * 0.8, 1.4 + r() * 0.4),
  blossom: (p, r) => wbLeafy(p, r, "#6d4b40", ["#f6b3cb", "#fbc9da", "#ee9dbb"], 1.7 + r() * 0.6, 1.45 + r() * 0.4),
  birch: (p, r) => { const h = 3 + r() * 1.4; wbLeafy(p, r, "#ece7da", ["#86b84a", "#98c659", "#a9cf62"], h, 1.1 + r() * 0.25); for (let i = 0; i < 4; i++) p.box("#3c3a36", 0, 0.5 + i * h * 0.24, 0.2, 0.2, 0.07, 0.06, { ry: r() * 6 }); },
  pine: (p, r) => wbPine(p, r, ["#2f6b41", "#37784a", "#2a5f3b"][Math.floor(r() * 3)]),
  snowpine: (p, r) => wbPine(p, r, ["#3a6b57", "#457a64"][Math.floor(r() * 2)], true),
  palm: (p, r) => {
    const h = 3.6 + r() * 1.6, lean = 0.12 + r() * 0.2, n = 6; let x = 0;
    for (let i = 0; i < n; i++) { p.cyl(i % 2 ? "#9a7650" : "#a98459", x, (i * h) / n - 0.1, 0, 0.2 - i * 0.012, h / n + 0.12, { seg: 7, top: 0.85, rz: -lean * (i / n) }); x += lean * (h / n) * (i / n) * 1.4; }
    for (let i = 0; i < 8; i++) { const a = (i / 8) * 6.28 + r() * 0.3, out = 0.75; for (const [d, dy, len, tilt] of [[0.55, 0.12, 1.2, 0.05], [1.5, -0.12, 1.1, -0.55]]) p.box(i % 2 ? "#4d9c46" : "#5cae4f", x + Math.cos(a) * d, h + dy, -Math.sin(a) * d, len, 0.06, 0.42 * out, { ry: a, rz: tilt }); }
    for (let i = 0; i < 3; i++) p.ball("#6b4a2d", x + Math.cos(i * 2.1) * 0.22, h - 0.12, Math.sin(i * 2.1) * 0.22, 0.15);
  },
  cactus: (p, r) => { const h = 1.7 + r() * 1.6, c = "#4f8f4a"; p.cyl(c, 0, -0.2, 0, 0.3, h, { seg: 9 }); p.ball(c, 0, h - 0.2, 0, 0.3); const arm = (s, y, l) => { p.cyl(c, 0, y, 0, 0.17, 0.75, { seg: 8, rz: -s * 1.57 }); p.cyl(c, s * 0.72, y - 0.08, 0, 0.17, l, { seg: 8 }); p.ball(c, s * 0.72, y - 0.08 + l, 0, 0.17); }; if (r() < 0.8) arm(1, h * 0.42, 0.8); if (r() < 0.6) arm(-1, h * 0.55, 0.6); },
  acacia: (p, r) => { const h = 2.7 + r() * 0.8; p.cyl("#7b5b3e", 0, -0.3, 0, 0.2, h + 0.4, { top: 0.6, seg: 7, rz: 0.08 }); for (const s of [1, -1]) p.cyl("#7b5b3e", 0, h * 0.62, 0, 0.1, 1.4, { seg: 6, rz: -s * 0.85 }); for (let i = 0; i < 4; i++) wbCrown(p, ["#8f9c3f", "#7d8e3a"][i % 2], (i - 1.5) * 0.95, h + 0.25 + r() * 0.3, (r() - 0.5) * 1.2, 1.15, r, { sy: 0.36 }); },
  dead: (p, r) => { const c = "#4d423d", h = 2.2 + r() * 1.4; p.cyl(c, 0, -0.3, 0, 0.2, h, { top: 0.5, seg: 6 }); for (let i = 0; i < 5; i++) p.cyl(c, 0, h * (0.45 + i * 0.1), 0, 0.07, 0.9 + r() * 0.6, { top: 0.4, seg: 5, ry: i * 2.2 + r(), rz: 0.8 + r() * 0.4 }); },
};
/** Which of a land's trees grows here, by how often each grows there (2026-12-28: its kind, so it can also be grown from its recipe, branching-plants.js). */
function wbTreeKind(B, r) { const all = B.trees.reduce((a, [, n]) => a + n, 0); let k = r() * all; for (const [id, n] of B.trees) { k -= n; if (k <= 0) return id; } return B.trees[0][0]; }
