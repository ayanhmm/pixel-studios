// ---- Motion effects → Motion paths (2026-12-12): something travels along a curve and turns to face the way it
// goes. Two places use it:
//  - big text: it flies in along a path (an arc, a wave, a loop, a swoop, a zigzag, a spiral) and lands in its place,
//    turned along the curve on the way and upright when it lands;
//  - a cast member's path (Staging → Cast → path): "Smooth curve" goes through its points as one curve instead of
//    straight stretches, and "Turns along the way" turns it with the curve (the studio draws the path; this gives the
//    points along it).
// The point along the curve is found by its length, so it moves at an even pace before the easing; everything is baked
// into keyframes, so a frame depends only on its time. Ideas from Anime.js's motion path (MIT); no code of it is used.

const MFX_ASPECT = { x: 9, y: 16 };   // a scene's frame (9:16, as the things' sizes take it) for headings in % of it
// Big text's paths, in cqmin (a share of the frame's shorter side, so a turn is true on any frame), y down, ending
// where the text stands (0, 0). straight: no smoothing.
const MFX_TEXT_PATHS = {
  "Arc": { pts: [[-70, 40], [-40, -22], [0, 0]] },
  "Wave": { pts: [[-90, 0], [-67, -14], [-45, 12], [-22, -12], [0, 0]] },
  "Loop": { pts: [[-75, 25], [-35, 12], [-12, -18], [-32, -34], [-50, -12], [-24, 6], [0, 0]] },
  "Swoop in": { pts: [[10, -95], [45, -40], [12, 12], [0, 0]] },
  "Zigzag": { pts: [[-60, -40], [-45, 0], [-30, -30], [-15, 0], [-8, -14], [0, 0]], straight: true },
  "Spiral in": { pts: Array.from({ length: 25 }, (_, i) => { const k = 1 - i / 24, a = Math.PI * 3 * k; return [55 * k * Math.cos(a), 55 * k * Math.sin(a)]; }) },
};
const mfxTextPathPts = (name) => { const P = MFX_TEXT_PATHS[name], pts = P.pts.map(([x, y]) => ({ x, y })); return P.straight ? pts : mfxSmooth(pts, 14); };

(globalThis.mfxRegister || ((e) => (globalThis.MFX_WAITING ||= []).push(e)))({   // (see core/registry.js)
  id: "motion-paths", pic: "path", name: "Motion paths", order: 40, parts: ["big_text", "cast"],
  looks: Object.keys(MFX_TEXT_PATHS).map((n) => ({ name: n, settings: { fx_path: n } })),
  anims(ctx, part, info) {
    const name = mfxVal(ctx, part, "fx_path", "None");
    if (part !== "big_text" || !mfxPick(MFX_TEXT_PATHS, name)) return [];
    const time = mfxNumOf(ctx, part, "fx_path_time", 1.6), turn = mfxVal(ctx, part, "fx_path_turn", "Turns with it") !== "Stays upright";
    const pts = mfxTextPathPts(name), ease = mfxEase("Smooth");
    const frame = (p) => {
      const at = mfxAlong(pts, ease(p)), straighten = mfxClamp((p - 0.7) / 0.3), tilt = turn ? mfxUpright(at.angle) : 0;   // (never upside down, never flipped over)
      return `translate:${mfxNum(at.x, 2)}cqmin ${mfxNum(at.y, 2)}cqmin;rotate:${mfxNum(tilt * (1 - mfxEase("Gentle")(straighten)), 1)}deg`;
    };
    // named …_add: added to what the text already has (its place in Layers, its own movement) instead of replacing it
    return [mfxAnim(mfxKeyframes(ctx, `mp-${name}-${turn ? "t" : "u"}`.replace(/[^a-z0-9-]/gi, "").toLowerCase() + "_add", mfxBake(frame, 40)), time, info.start)];
  },
  // A cast member's path as one smooth curve: samples [{at (% of the cycle), x, y (as the path's points), angle}],
  // keeping the studio's timing (at(k): the % when it reaches point k). o: {yUp (y counts up from the bottom), face}.
  // The angles are one continuous turn (never the long way round between two samples). A path that comes back to
  // where it started (over and over) ends facing the way it starts, give or take whole turns, so its next time round
  // goes on without a jump. Two points: a straight line, still turned along it.
  castPath(path, route, at, o = {}) {
    if (path?.curve !== "smooth" || route.length < 2) return null;
    const per = 12, out = [];
    const smooth = route.length < 3 ? Array.from({ length: per + 1 }, (_, j) => ({ x: route[0].x + (route[1].x - route[0].x) * j / per, y: route[0].y + (route[1].y - route[0].y) * j / per })) : mfxSmooth(route, per);
    for (let k = 0; k < route.length - 1; k++) {
      const seg = smooth.slice(k * per, (k + 1) * per + 1);
      for (let j = 0; j < (k === route.length - 2 ? per + 1 : per); j++) {
        const p = mfxAlong(seg, j / per, { sx: MFX_ASPECT.x, sy: o.yUp ? -MFX_ASPECT.y : MFX_ASPECT.y });
        out.push({ at: at(k) + (at(k + 1) - at(k)) * (j / per), x: p.x, y: p.y, angle: o.face ? mfxUpright(p.angle) : p.angle });   // (mirrored when it goes left: a tilt, never upside down)
      }
    }
    const turns = mfxUnwrap(out.map((p) => p.angle)), first = route[0], last = route[route.length - 1];
    if (!o.face && out.length > 2 && first.x === last.x && first.y === last.y) turns[turns.length - 1] = turns[0] + 360 * Math.round((turns[turns.length - 2] - turns[0]) / 360);   // (the seam: back to its first heading)
    return out.map((p, i) => ({ ...p, angle: o.face ? p.angle : turns[i] }));
  },
});
