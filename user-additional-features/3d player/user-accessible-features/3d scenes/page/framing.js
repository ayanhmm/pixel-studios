// 3D scenes: ready ways to look (2026-12-26). A close-up or a full body of somebody is worked out from where they stand and which way they face, with
// a clear line to them, so nobody has to fly the camera there. The desk's buttons and Auto-pilot's shots use the same ones. Names start with sc3.
const SC3_FRAMES = { close: "Close-up", half: "Half body", full: "Full body", far: "From afar", behind: "Over the shoulder" };
/** The camera that frames a cast member at a moment: {pos, look, fov}, or null when they aren't there. */
function sc3Frame(stage, id, kind, t = 0) {
  const at = stage.whereIs(id, t), plan = stage.plans.get(id); if (!at || !plan) return null;
  const h = stage.tall(id), [away, lookAt, up] = { close: [1.25, 0.8, 0.9], half: [2, 0.66, 0.85], full: [3.1, 0.52, 0.8], far: [7, 0.6, 1.9], behind: [1.9, 1, 1.25] }[kind] || [2, 0.66, 0.85], facing = plan.facing(t);
  const clear = (a, d) => { for (let i = 1; i <= 8; i++) if (!stage.ground.free(at[0] + Math.sin(a) * d * i / 8, at[2] + Math.cos(a) * d * i / 8)) return i === 1 ? 0 : (i - 1) / 8; return 1; };
  const round = kind === "behind" ? [160, 200, 140, 220, 180] : [22, -22, 45, -45, 0, 70, -70, 100, -100, 140, -140, 180];
  let best = null;   // the first side with nothing in the way; when every side has something, the one with the most room, from closer
  for (const deg of round) { const a = facing + deg * Math.PI / 180, room = clear(a, away * h); if (!best || room > best.room) best = { a, room }; if (room === 1) break; }
  const d = away * h * Math.max(0.35, best.room), look = kind === "behind" ? [at[0] + Math.sin(facing) * h * 3, at[1] + h * 0.8, at[2] + Math.cos(facing) * h * 3] : [at[0], at[1] + h * lookAt, at[2]];
  return st3CamOf({ pos: [at[0] + Math.sin(best.a) * d, at[1] + h * up, at[2] + Math.cos(best.a) * d], look, fov: 45 });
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
