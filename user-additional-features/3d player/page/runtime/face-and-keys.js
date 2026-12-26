// 3D runtime: face shapes, a movement's keys and kinds, and how a model is framed.
(function () {
  "use strict";
  const PS3D = window.PS3D;
  // ---- face shapes (morph targets) ------------------------------------------------------------------------------------
  const FACE = {   // part → name patterns of morph targets
    mouth: /jawopen|mouthopen|mouth_open|viseme_aa|^aa$|^a$|vrc\.v_aa|mouthopen/i,
    round: /mouthpucker|mouthfunnel|viseme_o$|viseme_u$|^oh$|^ou$|^o$|^u$|vrc\.v_oh|vrc\.v_ou/i,   // (2026-12-11) lips rounded, for lip sync
    blink: /eyeblink|blink|eyesclosed|eyes_closed|eyeclosed/i,
    smile: /mouthsmile|smile|happy|joy/i,
    angry: /angry|browdown|anger/i,
    surprised: /surpris|browup|browinnerup|wide/i,
    worried: /worried|sad|browsad/i,
  };
  const faceShapes = (root) => {
    const found = { all: [], units: {} };
    root.traverse((o) => {
      if (!o.isMesh || !o.morphTargetDictionary) return;
      for (const [name, idx] of Object.entries(o.morphTargetDictionary)) {
        if (name.startsWith("f-")) { (found.units[name] ||= []).push({ mesh: o, idx, name }); continue; }   // one small face shape on its own
        for (const [k, re] of Object.entries(FACE)) if (re.test(name)) (found[k] ||= []).push({ mesh: o, idx, name });
      }
      found.all.push(o);
    });
    return found;
  };

  // a face movement's positions ("show" steps, as on drawn faces) → the face shape that does it
  const SHOW = { smile: "smile", grin: "smile", laugh: "smile", happy: "smile", angry: "angry", shout: "mouth", open: "mouth", surprised: "surprised", wide: "surprised", raised: "surprised", worried: "worried", frown: "worried", closed: "blink", narrow: "blink" };

  // (2026-12-03) soft parts: the chest, the seat and the hips, moved only on a character known to be grown up: one built by
  // 3D characters with an age of 25 or more (written inside its .glb; 25 because the builder's body is still partly its child shape below that). On a child, or a model of unknown age, neither these
  // parts nor anything else of a movement that uses them plays.
  PS3D.GROWN = /^(breast-[lr]|seat-[lr]|pelvis|cigarette)$/;   // (cigarette: a small thing drawn, see smoke below)
  // (code review 2026-12-08 #46) where a cigarette key puts it (deg rounded, as it's drawn: 2.5 to 2.99 is thrown), and the key it's thrown at
  PS3D.cigWhere = (k) => Math.round(Number(k?.deg) || 0);
  PS3D.cigThrown = (keys) => keys.find((k) => PS3D.cigWhere(k) >= 3);
  PS3D.grownUp = (extras) => { const m = extras?.pixelstudios; return !!m && m.maker === "3d-characters" && Number(m.spec?.sliders?.age ?? 25) >= 25; };

  // a seeded hash: the same "random" at the same time, every render
  const hash = (n) => { const v = Math.sin(n * 127.1 + 311.7) * 43758.5453; return v - Math.floor(v); };
  // (code review 2026-12-08 #34) keys play as on a drawn character (app.js keysFrames): a first key after 0 starts from
  // rest, a last before 1 goes back to the first; each key's own ease takes it to the next, with the same seven curves
  const CURVES = { ease: [0.25, 0.1, 0.25, 1], in: [0.42, 0, 1, 1], out: [0, 0, 0.58, 1], "in-out": [0.42, 0, 0.58, 1], snap: [0.7, 0, 0.2, 1], back: [0.3, 1.6, 0.5, 1] };
  const curve = (name, x) => {   // a CSS cubic-bezier at x (0–1); "linear" is straight; anything else is in-out, as drawn
    if (name === "linear") return x;
    const [x1, y1, x2, y2] = CURVES[name] || CURVES["in-out"], b = (p1, p2, t) => 3 * (1 - t) * (1 - t) * t * p1 + 3 * (1 - t) * t * t * p2 + t * t * t;
    let lo = 0, hi = 1, t = x;
    for (let i = 0; i < 40; i++) { t = (lo + hi) / 2; if (b(x1, x2, t) < x) lo = t; else hi = t; }
    return b(y1, y2, t);
  };
  PS3D.curve = curve;
  const keyAt = (keys, u, field, hold = false) => {   // the value of a movement's key list at u (0 to 1); a key that doesn't say it is 0
    const ks = [...keys].filter((k) => Number.isFinite(Number(k.at))).sort((a, b) => a.at - b.at), of = (k) => Number(k[field]) || 0;
    if (!ks.length) return 0;
    if (ks[0].at > 0) ks.unshift({ at: 0 });
    if (ks.at(-1).at < 1) ks.push({ ...(hold ? ks.at(-1) : ks[0]), at: 1 });   // (2026-12-09) held: stays at its last key
    if (u <= ks[0].at) return of(ks[0]);
    for (let i = 1; i < ks.length; i++) if (u <= ks[i].at) {
      const a = ks[i - 1], b = ks[i], f = (u - a.at) / Math.max(1e-6, b.at - a.at);
      return of(a) + (of(b) - of(a)) * curve(a.ease, f);
    }
    return of(ks.at(-1));
  };
  PS3D.keyAt = keyAt;

  // (2026-12-11) smooth switches, as on a drawn character (static/js/scene-render/blend.js): a movement that starts, ends
  // or comes round away from rest would make the model jump. What it is away by is taken off and let back in over
  // BLEND_SECS, so its own motion is untouched, one that starts and ends at rest is exactly as before, and any time can
  // be asked for on its own (nothing is remembered between frames).
  PS3D.BLEND_SECS = 0.25;
  const ANGLES = ["deg", "swing", "twist", "spin"], FIELDS = [...ANGLES, "across", "up", "scale"];
  const smooth = (x) => { const c = Math.max(0, Math.min(1, x)); return c * c * (3 - 2 * c); };
  const part = (v, f) => f === "scale" ? (v.scale || 1) - 1 : v[f] || 0;
  const away = (v, f) => ANGLES.includes(f) ? part(v, f) - 360 * Math.round(part(v, f) / 360) : part(v, f);   // an angle the short way
  /** One movement step's values at time t, blended; null while it isn't playing. s: {start, delay, lag (its phase in
   *  seconds), dur, end (Infinity: goes on), loop (false: once, or held), fresh}; at(p): its values at p (0 to 1) of a
   *  time round. → {v, p} */
  PS3D.blend = (t, s, at) => {
    const first = s.start + s.delay + s.lag;   // when its first time round begins
    // as drawn: one that goes on for ever starts a time round early when it lags, so it's already in step
    const begin = Math.max(s.start, s.loop && s.end === Infinity && s.lag ? first - s.dur : first);
    if (t < begin - 1e-9 || t > s.end) return null;
    const r = Math.min(PS3D.BLEND_SECS, (s.end - begin) / 3), turn = Math.min(PS3D.BLEND_SECS, s.dur / 3);
    const ends = {};   // its values as a time round begins and ends
    const edge = (p) => (ends[p] ||= at(p));
    const sample = (time, leaving = false) => {   // as it is at `time` (leaving: at a loop's seam, the round that's ending)
      const raw = (time - first) / s.dur, n = Math.floor(raw + (leaving ? -1e-7 : 1e-7));
      const p = s.loop ? Math.max(0, Math.min(1, raw - n)) : Math.max(0, Math.min(1, raw)), v = at(p), out = {};
      for (const f of FIELDS) out[f] = part(v, f);
      const since = (raw - n) * s.dur;
      if (s.loop && since < turn && first + n * s.dur > begin + 1e-6) {   // just come round: glide from where the last round ended
        const jump = {};
        for (const f of FIELDS) jump[f] = part(edge(1), f) - part(edge(0), f);
        for (const f of FIELDS) out[f] += away(f === "scale" ? { scale: 1 + jump.scale } : jump, f) * (1 - smooth(since / turn));
      }
      return { out, p };
    };
    const now = sample(t, t >= s.end - 1e-9), v = now.out;
    const off = (time, k, leaving) => { const e = sample(time, leaving).out; for (const f of FIELDS) v[f] -= away({ ...e, scale: 1 + e.scale }, f) * k; };
    const inK = (begin > 0.02 || (s.fresh && begin > -0.02)) && t < begin + r ? 1 - smooth((t - begin) / r) : 0;
    const outK = s.end !== Infinity && t > s.end - r ? smooth((t - (s.end - r)) / r) : 0;
    if (inK) off(begin, inK, false);
    if (outK) off(s.end, outK, true);
    return { v: { ...v, scale: 1 + v.scale }, p: now.p };
  };

  // the kinds a movement step can have, as a value at time t: [turn in degrees, move across (% of the height), move up, scale, spin]
  const KINDS = {
    swing: (a, p) => ({ deg: 12 * a * Math.sin(p * 2 * Math.PI), dur: 1.2 }),
    nod: (a, p) => ({ deg: a * (p < 0.3 ? 8 * Math.sin(p / 0.3 * Math.PI / 2) : p < 0.6 ? 8 - 11 * (p - 0.3) / 0.3 : -3 + 3 * (p - 0.6) / 0.4), dur: 1.4 }),
    bob: (a, p) => ({ up: 4 * a * Math.sin(p * Math.PI), dur: 1.6 }),
    pulse: (a, p) => ({ scale: 1 + 0.08 * Math.abs(a) * Math.sin(p * Math.PI), dur: 1.2 }),
    spin: (a, p) => ({ spin: (a < 0 ? -360 : 360) * p, dur: 3 }),
    shake: (a, p) => ({ across: 2 * a * (p < 0.25 ? p / 0.25 : p < 0.75 ? 1 - (p - 0.25) / 0.25 : -1 + (p - 0.75) / 0.25), dur: 0.3 }),
  };

  // ---- one model on one canvas ------------------------------------------------------------------------------------------
  /** Where the camera looks: the model's box (at rest) with a little room; the same for the poster, so the picture and the canvas agree. */
  PS3D.framing = (box, prop = false) => {
    const bw = box.max.x - box.min.x, h = Math.max(box.max.y - box.min.y, prop ? bw * 0.35 : 0, 1e-4) * 1.06, cx = (box.max.x + box.min.x) / 2, cy = (box.max.y + box.min.y) / 2;
    const w = Math.max(h * (prop ? 0.35 : 0.6), bw * 1.12);   // a thing may be wide or flat; a body keeps room beside it
    return { cx, cy, w, h, aspect: w / h, depth: (box.max.z - box.min.z) + (box.max.y - box.min.y) };
  };

  /** Load a model and put it on a canvas inside host. host: the element that holds the canvas (position relative or absolute).
   *  opts: {buffer: ArrayBuffer | url, srcs?, onlyPose?: true}. Returns {seek(t), set({moves, said, clip, expression, still}), poster(w), info, dispose()}. */
  // (code review 2026-12-08 #36) a model's file, fetched once for the previews that redraw it (the last few kept; a
  // model made again has a new address); a failed fetch isn't kept

  // how open and how round the lips are for each of lip sync's nine mouth shapes (Rhubarb's A to H, X at rest)
  const LIP_OPEN = { A: 0, B: 0.12, C: 0.45, D: 0.85, E: 0.5, F: 0.25, G: 0.1, H: 0.35, X: 0 }, LIP_ROUND = { E: 0.45, F: 1 };

  PS3D.parts = { faceShapes, SHOW, hash, keyAt, KINDS, LIP_OPEN, LIP_ROUND };   // for model.js and the 3D scenes (page/stages/)
})();
