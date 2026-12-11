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

  PS3D.parts = { faceShapes, SHOW, hash, keyAt, KINDS };   // for model.js
})();
