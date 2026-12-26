// Basic world: the main buildings (2026-12-26). Each draws around 0, 0, 0 with a pen (shapes.js), its door toward the camera (+z). W: {lit (it is dark: windows
// shine), r (the land's next number)}. Names start with wb.

const wbGlass = (W) => (W.lit ? "!#ffd98a" : "#9fc4d6");
const wbWindow = (p, W, x, y, z, ry = 0, w = 0.8, h = 0.9) => p.at(x, y, z, ry, 1, () => { p.box("#f4efe4", 0, -0.08, 0, w + 0.18, h + 0.16, 0.1); p.box(wbGlass(W), 0, 0, 0.04, w, h, 0.08); p.box("#f4efe4", 0, 0, 0.07, 0.07, h, 0.06); p.box("#f4efe4", 0, h / 2 - 0.03, 0.07, w, 0.07, 0.06); });
const wbDoor = (p, x, y, z, colour = "#7c4a2c", w = 1, h = 1.8) => { p.box("#f4efe4", x, y, z, w + 0.24, h + 0.12, 0.12); p.box(colour, x, y, z + 0.06, w, h, 0.1); p.ball("#e2c14f", x + w * 0.34, y + h * 0.48, z + 0.14, 0.06); };
function wbHouse(p, W, o = {}) {
  const { w = 5, d = 4.4, h = 2.7, wall = "#f1e2c4", roof = "#b5503a", trim = "#8a5a3a", door = "#4c7a8a", floors = 1, chimney = true } = o, H = h * floors;
  p.box("#9b948a", 0, -0.6, 0, w + 0.3, 0.85, d + 0.3); p.box(wall, 0, 0.2, 0, w, H, d);
  for (const [x, z] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) p.box(trim, (x * w) / 2, 0.2, (z * d) / 2, 0.22, H, 0.22);
  p.roof(wall, 0, 0.2 + H, 0, w, w * 0.42, d - 0.1); const a = Math.atan2(w * 0.42, w / 2), L = Math.hypot(w * 0.42, w / 2) + 0.55;   // the gable, then two slabs of roof over it
  for (const s of [-1, 1]) p.box(roof, s * (w / 4 + 0.13), 0.2 + H + w * 0.21 - 0.17, 0, L, 0.2, d + 0.9, { rz: -s * a });
  wbDoor(p, 0, 0.2, d / 2, door); p.box("#a59c90", 0, -0.35, d / 2 + 0.55, 1.6, 0.5, 0.8);
  for (let f = 0; f < floors; f++) { for (const x of f ? [-w * 0.3, 0, w * 0.3] : [-w * 0.32, w * 0.32]) wbWindow(p, W, x, 0.2 + f * h + h * 0.36, d / 2 + 0.02); for (const s of [-1, 1]) wbWindow(p, W, (s * w) / 2, 0.2 + f * h + h * 0.36, 0, s * Math.PI / 2); }
  wbWindow(p, W, 0, 0.2 + H + w * 0.1, d / 2, 0, 0.55, 0.6);
  if (chimney) { p.box("#9a5a48", w * 0.27, 0.2 + H + 0.3, -d * 0.2, 0.6, w * 0.42 + 0.3, 0.6); p.box("#6f665e", w * 0.27, 0.5 + H + w * 0.42 + 0.3, -d * 0.2, 0.74, 0.14, 0.74); }
}
const wbTurret = (p, W, x, z, r, h, stone, roof) => { p.cyl(stone, x, -0.6, z, r, h + 0.6, { seg: 12 }); p.cyl(stone, x, h - 0.1, z, r * 1.18, 0.6, { seg: 12 }); if (roof) p.cone(roof, x, h + 0.5, z, r * 1.35, r * 2.1, { seg: 12 }); else for (let i = 0; i < 8; i++) p.box(stone, x + Math.cos(i * 0.785) * r, h + 0.5, z + Math.sin(i * 0.785) * r, 0.4, 0.45, 0.4, { ry: -i * 0.785 }); for (let y = 1.6; y < h - 1; y += 2.4) p.box(wbGlass(W), x, y, z + r * 0.97, 0.26, 0.8, 0.12); };
function wbWallRun(p, stone, x0, x1, z, h) { const w = x1 - x0; p.box(stone, (x0 + x1) / 2, -0.6, z, w, h + 0.6, 0.8); for (let x = x0 + 0.4; x < x1; x += 0.95) p.box(stone, x, h, z, 0.5, 0.42, 0.8); }
function wbCastle(p, W) {
  const s = "#b9b3a6", roof = "#476a94";
  wbWallRun(p, s, -6, -1.4, 3, 3.4); wbWallRun(p, s, 1.4, 6, 3, 3.4); wbWallRun(p, s, -6, 6, -4.5, 3.4); for (const x of [-6, 6]) p.at(x, 0, -0.75, Math.PI / 2, 1, () => wbWallRun(p, s, -3.75, 3.75, 0, 3.4));
  p.box(s, 0, 2.3, 3, 3, 2.4, 1.1); p.box("#5b4030", 0, -0.2, 3, 2, 2.6, 0.3); for (let i = -2; i <= 2; i++) p.box(s, i * 0.65, 4.7, 3, 0.4, 0.4, 1.1);
  for (const [x, z] of [[-6, 3], [6, 3], [-6, -4.5], [6, -4.5]]) wbTurret(p, W, x, z, 1.15, 5.6, s, roof);
  p.box("#c6c0b3", 0, -0.6, -1.9, 5, 7, 4.2); for (let i = 0; i < 6; i++) p.box("#c6c0b3", -2.25 + i * 0.9, 6.4, 0, 0.5, 0.5, 0.4); for (const x of [-1.5, 0, 1.5]) for (const y of [2.6, 4.6]) wbWindow(p, W, x, y, 0.22, 0, 0.5, 1);
  wbTurret(p, W, 0, -2.6, 1.5, 9, "#c6c0b3", roof); p.cyl("#6f5a44", 0, 12.4, -2.6, 0.05, 1.7, { seg: 5 }); p.box("#c8423a", 0.55, 13.3, -2.6, 1.1, 0.6, 0.05);
}
function wbWindmill(p, W) {
  p.cyl("#9b948a", 0, -0.6, 0, 2.5, 1, { seg: 12 }); p.cyl("#f3ead8", 0, 0.2, 0, 2.1, 6.2, { top: 0.68, seg: 12 }); p.cone("#a34a38", 0, 6.4, 0, 1.75, 1.6, { seg: 12 }); wbDoor(p, 0, 0.3, 2.02); wbWindow(p, W, 0, 3.4, 1.72, 0, 0.6, 0.7);
  p.cyl("#5d4330", 0, 5.9, 1.2, 0.16, 1.1, { seg: 7, rx: Math.PI / 2 });
  for (let i = 0; i < 4; i++) { const a = i * 1.571 + 0.4, x = Math.cos(a), y = Math.sin(a); p.box("#6b4d36", x * 1.75, 5.9 + y * 1.75 - 0.06, 2.3, 3.4, 0.12, 0.12, { rz: a }); p.box("#f7f1e3", x * 2.05 - y * 0.36, 5.9 + y * 2.05 + x * 0.36 - 0.34 * Math.abs(x) - 0.03, 2.3, 2.6, 0.66, 0.05, { rz: a }); }
}
function wbLighthouse(p, W) {
  p.cyl("#8f8a82", 0, -0.8, 0, 2.6, 1.4, { seg: 12, top: 0.9 }); for (let i = 0; i < 5; i++) p.cyl(i % 2 ? "#d2473c" : "#f7f4ec", 0, 0.6 + i * 1.9, 0, 1.65 - i * 0.14, 1.9, { seg: 14, top: 0.915 });
  p.cyl("#5a5f66", 0, 10.1, 0, 1.45, 0.22, { seg: 14 }); p.cyl(W.lit ? "!#fff0b8" : "#bfe0ea", 0, 10.3, 0, 0.78, 1.3, { seg: 10 }); for (let i = 0; i < 8; i++) p.box("#5a5f66", Math.cos(i * 0.785) * 1.35, 10.3, Math.sin(i * 0.785) * 1.35, 0.06, 0.7, 0.06); p.cone("#d2473c", 0, 11.6, 0, 1.15, 1, { seg: 12 }); wbDoor(p, 0, 0.6, 1.62, "#3f5f7a"); for (const y of [4, 7.6]) wbWindow(p, W, 0, y, 1.4, 0, 0.5, 0.7);
}
function wbTemple(p) {
  const s = "#e9e1cf"; for (let i = 0; i < 3; i++) p.box(s, 0, -0.5 + i * 0.35, 0, 9 - i * 0.7, 0.75, 6.6 - i * 0.7);
  p.box("#d8cdb5", 0, 0.9, -0.4, 5.2, 3.7, 3.4); p.box("#5a4636", 0, 0.95, 1.32, 1.4, 2.6, 0.1);
  for (let i = 0; i < 6; i++) for (const z of [2.2, -2.2]) { const x = -3.4 + i * 1.36; p.cyl(s, x, 0.9, z, 0.3, 3.7, { seg: 10, top: 0.86 }); p.box(s, x, 4.45, z, 0.8, 0.2, 0.8); p.box(s, x, 0.9, z, 0.78, 0.2, 0.78); }
  p.box(s, 0, 4.6, 0, 8.2, 0.55, 5.6); p.roof("#d9a05a", 0, 5.15, 0, 8.6, 1.7, 5.8);
}
function wbTower(p, W, o = {}) { const { w = 4, d = 4, floors = 6, wall = "#b8c4cf", glass = "#6f9fc0" } = o, h = floors * 1.5; p.box("#8e8e8e", 0, -0.6, 0, w + 0.4, 0.8, d + 0.4); p.box(wall, 0, 0.2, 0, w, h, d); for (let f = 0; f < floors; f++) { const on = (i) => W.lit && wdHash(f, i, Math.round(w * 10 + d)) > 0.35 ? "!#ffd98a" : glass; const n = Math.round(w / 1.1); for (let i = 0; i < n; i++) for (const s of [1, -1]) { p.box(on(i), -w / 2 + ((i + 0.5) * w) / n, 0.65 + f * 1.5, (s * d) / 2, (w / n) * 0.68, 0.85, 0.08); p.box(on(i + 9), (s * w) / 2, 0.65 + f * 1.5, -d / 2 + ((i + 0.5) * d) / n, 0.08, 0.85, (d / n) * 0.68); } } p.box("#7f868c", 0, h + 0.2, 0, w + 0.2, 0.3, d + 0.2); p.box("#9aa2a8", w * 0.2, h + 0.5, 0, 1, 0.7, 1); }
const wbTentOf = (p, c, c2) => { p.roof(c, 0, -0.05, 0, 2.7, 1.9, 3); p.box("#3d342c", 0, -0.02, 1.49, 0.75, 1.15, 0.06); p.cyl("#8a6b48", 0, 0, 1.55, 0.05, 2.2, { seg: 5 }); p.box(c2, 0, 1.86, 0, 0.2, 0.1, 3.1); };
const wbFire = (p) => { for (let i = 0; i < 7; i++) p.ball("#8b867f", Math.cos(i * 0.9) * 0.62, 0.05, Math.sin(i * 0.9) * 0.62, 0.2, { rough: 0.4, seed: i }); for (let i = 0; i < 3; i++) p.cyl("#6b4a30", 0, 0.05, 0, 0.09, 0.75, { seg: 6, ry: i * 2.1, rz: 0.7 }); p.cone("!#ff8a2a", 0, 0.1, 0, 0.34, 0.95, { seg: 7 }); p.cone("!#ffd552", 0, 0.12, 0.06, 0.2, 0.6, { seg: 7 }); };
const wbStall = (p, c, goods) => { for (const x of [-1.2, 1.2]) for (const z of [-0.8, 0.8]) p.cyl("#7b5a3b", x, -0.2, z, 0.07, 2.4, { seg: 6 }); p.box("#a87a4c", 0, 0, 0.5, 2.6, 0.95, 0.9); for (let i = 0; i < 6; i++) p.box(i % 2 ? "#f8f3e6" : c, -1.25 + i * 0.5, 2.1, 0.1, 0.5, 0.09, 2.3, { rx: 0.2 }); for (let i = 0; i < 7; i++) p.ball(goods, -1 + i * 0.33, 1.05, 0.45 + (i % 2) * 0.24, 0.16); };
const wbFountain = (p) => { p.cyl("#c9c3b7", 0, -0.3, 0, 1.9, 0.9, { seg: 14 }); p.cyl("#6db6d8", 0, 0.5, 0, 1.65, 0.14, { seg: 14 }); p.cyl("#c9c3b7", 0, 0.3, 0, 0.3, 1.7, { seg: 9 }); p.cyl("#c9c3b7", 0, 1.8, 0, 0.5, 0.35, { seg: 12, top: 1.6 }); p.cyl("#8fd0ea", 0, 2.1, 0, 0.7, 0.1, { seg: 12 }); p.cone("#b8e4f4", 0, 2.15, 0, 0.18, 0.8, { seg: 7 }); };
const wbField = (p, crop) => { p.box("#7a5636", 0, -0.3, 0, 6, 0.42, 4); for (let i = 0; i < 9; i++) for (let j = 0; j < 5; j++) { const x = -2.6 + i * 0.65, z = -1.5 + j * 0.75; crop === "pumpkin" ? (i + j) % 2 && p.ball("#e58a2c", x, 0.3, z, 0.26, { sy: 0.8 }) : p.cone(j % 2 ? "#dcbf55" : "#cfae48", x, 0.1, z, 0.16, 1.1, { seg: 5 }); } };
const wbStones = (p, r, n, h) => { for (let i = 0; i < n; i++) { const a = (i / n) * 6.283; p.box("#a29d94", Math.cos(a) * r, -0.4, Math.sin(a) * r, 1.05, h, 0.6, { ry: -a + 1.571, rz: (wdHash(i, 4, 2) - 0.5) * 0.12 }); if (i % 2) p.box("#a9a49b", Math.cos(a + 3.1416 / n) * r * 0.97, h - 0.4, Math.sin(a + 3.1416 / n) * r * 0.97, (6.283 * r) / n + 0.7, 0.5, 0.65, { ry: -a - 3.1416 / n + 1.571 }); } };

/** The places to start from: [name, half width, half depth of the flat ground, draw(pen, W), others: [half width, half depth, dx, dz, turn, draw]…, no path]. */
const WB_CENTRES = {
  house: ["House", 3.4, 3, (p, W) => wbHouse(p, W)],
  village: ["Village", 3.4, 3, (p, W) => wbHouse(p, W, { floors: 2, roof: "#8f4a3a" }), [[3, 2.8, -10, 2.5, 0.35, (p, W) => wbHouse(p, W, { w: 4.2, d: 4, wall: "#dcebf0", roof: "#4d6f8c", door: "#a8483a" })], [3, 2.8, 10, 2, -0.35, (p, W) => wbHouse(p, W, { w: 4.4, d: 4, wall: "#f6d9b8", roof: "#5f7a4a", door: "#7c4a2c" })], [3, 2.8, -7, -7, 0, (p, W) => wbHouse(p, W, { w: 4, d: 3.8, wall: "#efe6d4", roof: "#a86a3a" })], [2, 2, -5.6, 7.5, 0, (p) => wbFountain(p)]]],
  city: ["City", 3.2, 3, (p, W) => wbTower(p, W, { floors: 10, w: 4.6, d: 4.4 }), [[2.6, 2.6, -8, 1, 0, (p, W) => wbTower(p, W, { floors: 6, wall: "#c98f6c" })], [2.6, 2.6, 8, 0.5, 0, (p, W) => wbTower(p, W, { floors: 7, wall: "#d8d2c4", glass: "#5d8a9a" })], [2.6, 2.6, -4.6, -6, 0, (p, W) => wbTower(p, W, { floors: 13, w: 3.6, wall: "#8fa3b5" })], [2.6, 2.6, 5.4, -6.5, 0, (p, W) => wbTower(p, W, { floors: 9, wall: "#a9b8a8" })]]],
  castle: ["Castle", 7.6, 6, wbCastle],
  tower: ["Watch tower", 2.6, 2.6, (p, W) => { wbTurret(p, W, 0, 0, 1.8, 9, "#b3aa9a", "#7a4a3c"); wbDoor(p, 0, 0, 1.76); }],
  windmill: ["Windmill", 3, 3, wbWindmill, [[3, 2.8, -9, 1.5, 0.3, (p, W) => wbHouse(p, W, { w: 4, d: 3.8, roof: "#c9a04c" })], [3.2, 2.2, 8.5, 3.5, 0, (p) => wbField(p, "wheat")]]],
  farm: ["Farm", 4, 3.6, (p, W) => wbHouse(p, W, { w: 6.4, d: 5.4, h: 3.2, wall: "#b8443a", roof: "#5d5a57", trim: "#f3ece0", door: "#f3ece0", chimney: false }), [[3.2, 2.2, -9.5, 4.5, 0, (p) => wbField(p, "wheat")], [3.2, 2.2, 9.5, 4.5, 0, (p) => wbField(p, "pumpkin")]]],
  lighthouse: ["Lighthouse", 3, 3, wbLighthouse, [[3, 2.8, -7.5, 1.5, 0.2, (p, W) => wbHouse(p, W, { w: 4, d: 3.6, wall: "#f7f4ec", roof: "#3f6f9a" })]]],
  temple: ["Temple", 5, 3.8, wbTemple],
  pyramid: ["Pyramid", 6.4, 6.4, (p) => { for (let i = 0; i < 9; i++) p.box(i % 2 ? "#dfbd7c" : "#e6c788", 0, -0.6 + i * 0.95, 0, 12 - i * 1.3, 1.05, 12 - i * 1.3); p.box("#5a4430", 0, 0.2, 5.6, 1.4, 1.7, 1); p.box("#e6c788", 0, 1.8, 5.75, 2.2, 0.5, 1.2); }],
  market: ["Market", 2.2, 2, (p) => wbStall(p, "#c8423a", "#e59a35"), [[2.2, 2, -5.5, 1, 0.3, (p) => wbStall(p, "#3f7fb0", "#b5cf4e")], [2.2, 2, 5.5, 1, -0.3, (p) => wbStall(p, "#4f9a55", "#d8504a")], [2.4, 2.4, -7.5, 7, 0, (p) => wbFountain(p)]], true],
  camp: ["Camp", 2.4, 2.4, (p) => wbTentOf(p, "#d0663c", "#f3e3c2"), [[2.2, 2.2, -5, 1.5, 0.6, (p) => wbTentOf(p, "#4d8a6a", "#f3e3c2")], [2.2, 2.2, 5, 1.5, -0.6, (p) => wbTentOf(p, "#4a78a8", "#f3e3c2")], [1.2, 1.2, 0, 5, 0, (p) => wbFire(p)]], true],
  stones: ["Stone circle", 6, 6, (p) => { wbStones(p, 5, 10, 3.8); p.box("#97928a", 0, -0.2, 0, 2.4, 0.9, 1.3); }, [], true],
  none: ["Open land", 0, 0, null, [], true],
};
