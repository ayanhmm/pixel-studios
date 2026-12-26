// 3D scenes: ready ways to look (2026-12-26). A close-up or a full body of somebody is worked out from where they stand and which way they face, with
// a clear line to them, so nobody has to fly the camera there. The desk's buttons and Auto-pilot's shots use the same ones. Names start with sc3.
const SC3_FRAMES = { close: "Close-up", half: "Half body", full: "Full body", far: "From afar", behind: "Over the shoulder", low: "From below", top: "From above", eyes: "Through their eyes", all: "Everyone" };
/** The camera that frames a cast member at a moment: {pos, look, fov}, or null when they aren't there. */
function sc3Frame(stage, id, kind, t = 0) {
  const foot = stage.whereIs(id, t), plan = stage.planOf(id); if (!foot || !plan) return null; if (kind === "all") return sc3Everyone(stage, t);
  const h = stage.tall(id), at = [foot[0], foot[1] - stage.low(id, t), foot[2]], dir = plan.facing(t);   // (somebody who sits has their head lower)
  if (kind === "eyes") return st3CamOf({ pos: [at[0] + Math.sin(dir) * h * 0.14, at[1] + h * 0.9, at[2] + Math.cos(dir) * h * 0.14], look: [at[0] + Math.sin(dir) * 8, at[1] + h * 0.8, at[2] + Math.cos(dir) * 8], fov: 60 });
  const [away, lookAt, up] = { close: [1.25, 0.8, 0.9], half: [2, 0.66, 0.85], full: [3.1, 0.52, 0.8], far: [7, 0.6, 1.9], behind: [1.9, 1, 1.25], low: [1.9, 0.72, 0.16], top: [1.7, 0.4, 2.6] }[kind] || [2, 0.66, 0.85], facing = plan.facing(t);
  const clear = (a, d) => { for (let i = 1; i <= 8; i++) if (!stage.ground.free(at[0] + Math.sin(a) * d * i / 8, at[2] + Math.cos(a) * d * i / 8)) return i === 1 ? 0 : (i - 1) / 8; return 1; };
  const round = kind === "behind" ? [160, 200, 140, 220, 180] : [22, -22, 45, -45, 0, 70, -70, 100, -100, 140, -140, 180];
  let best = null;   // the first side with nothing in the way; when every side has something, the one with the most room, from closer
  for (const deg of round) { const a = facing + deg * Math.PI / 180, room = clear(a, away * h); if (!best || room > best.room) best = { a, room }; if (room === 1) break; }
  const d = away * h * Math.max(0.35, best.room), look = kind === "behind" ? [at[0] + Math.sin(facing) * h * 3, at[1] + h * 0.8, at[2] + Math.cos(facing) * h * 3] : [at[0], at[1] + h * lookAt, at[2]];
  return st3CamOf({ pos: [at[0] + Math.sin(best.a) * d, at[1] + h * up, at[2] + Math.cos(best.a) * d], look, fov: 45 });
}
/** The camera that has the whole cast in the picture, from the front of the land. */
function sc3Everyone(stage, t = 0) {
  const all = stage.cast.map((a) => stage.whereIs(a.id, t)), h = Math.max(1, ...stage.cast.map((a) => a.tall)), mid = [0, 1, 2].map((i) => (Math.min(...all.map((p) => p[i])) + Math.max(...all.map((p) => p[i]))) / 2), wide = Math.max(...all.map((p) => Math.hypot(p[0] - mid[0], p[2] - mid[2]))) * 2 + h * 1.1, shape = Math.min(1, stage.S.aspect), far = Math.max(h * 2.4, wide / 2 / (Math.tan(0.39) * shape)), n = stage.ground.size;
  const room = (a) => { for (let i = 1; i <= 10; i++) if (!stage.ground.free(mid[0] + Math.sin(a) * far * i / 10, mid[2] + Math.cos(a) * far * i / 10)) return i / 10; return 1; }, a = [0, 0.4, -0.4, 0.8, -0.8].map((x) => ({ x, r: room(x) })).sort((p, q) => q.r - p.r || Math.abs(p.x) - Math.abs(q.x))[0].x;
  const pos = [mid[0] + Math.sin(a) * far, mid[2] + Math.cos(a) * far].map((v) => Math.max(0.5, Math.min(n - 0.5, v))), near = Math.hypot(pos[0] - mid[0], pos[1] - mid[2]);   // (it stays on the land, and looks wider when there is no room to step back)
  return st3CamOf({ pos: [pos[0], mid[1] + h * 0.75 + near * 0.08, pos[1]], look: [mid[0], mid[1] + h * 0.55, mid[2]], fov: Math.min(80, Math.max(45, Math.atan(Math.tan(0.39) * far / Math.max(1, near)) * 360 / Math.PI)) });
}
/** The camera now, moved a little closer (by: 0.8 = a fifth nearer), for a slow push in. */
const sc3Nearer = (cam, by = 0.8) => ({ ...cam, pos: cam.look.map((v, i) => st3Round(v + (cam.pos[i] - v) * by)) });
/** Three shots to start from: the whole place, the first of the cast walking or standing, then a close-up. */
function sc3ThreeShots(stage, who) {
  const wide = (who && sc3Frame(stage, who, "far", 0)) || st3CamOf(wdCamera(stage.S.w, "front", 1)), shots = [{ secs: 2.5, from: wide, to: sc3Nearer(wide, 0.82), ease: "smooth" }];
  if (!who) return shots;
  const half = sc3Frame(stage, who, "full", 2.5), close = sc3Frame(stage, who, "close", 6);
  if (half) shots.push({ secs: 3.5, from: half, ease: "smooth", follow: { who, how: "along", at: stage.whereIs(who, 2.5) } });
  if (close) shots.push({ secs: 3, from: close, to: sc3Nearer(close, 0.88), ease: "smooth", follow: { who, how: "along", at: stage.whereIs(who, 6) } });
  return shots;
}
