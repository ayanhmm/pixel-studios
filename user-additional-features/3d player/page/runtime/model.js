// 3D runtime: one model on a canvas: load it, pose it at a time t, draw it.
(function () {
  "use strict";
  const PS3D = window.PS3D;
  const { faceShapes, SHOW, hash, keyAt, KINDS, LIP_OPEN, LIP_ROUND } = PS3D.parts;

  const MODELS = new Map();
  PS3D.fetchModel = (url) => {
    if (!MODELS.has(url)) {
      MODELS.set(url, fetch(url).then((r) => { if (!r.ok) throw new Error(`the model answered ${r.status}`); return r.arrayBuffer(); }).catch((e) => { MODELS.delete(url); throw e; }));
      while (MODELS.size > 6) MODELS.delete(MODELS.keys().next().value);
    }
    return MODELS.get(url);
  };
  PS3D.stage = async (host, opts) => {
    const { THREE, GLTFLoader } = await PS3D.lib(opts.srcs || (await PS3D.fetchSrcs()));
    const buffer = opts.buffer instanceof ArrayBuffer ? opts.buffer : await PS3D.fetchModel(opts.buffer);
    const gltf = await new Promise((ok, no) => new GLTFLoader().parse(buffer, "", ok, no));
    const root = gltf.scene, scene = new THREE.Scene();
    scene.add(root);
    scene.add(new THREE.HemisphereLight(0xffffff, 0x6f6660, 1.15));
    const key = new THREE.DirectionalLight(0xfff1de, 1.9); key.position.set(0.9, 1.3, 1.6); scene.add(key);
    const rim = new THREE.DirectionalLight(0xbfd4ff, 0.9); rim.position.set(-1, 0.6, -1); scene.add(rim);
    root.updateMatrixWorld(true);
    const bones = []; root.traverse((o) => { if (o.isBone) bones.push(o); });
    const grown = PS3D.grownUp(gltf.parser.json.extras), soft = {};   // the soft parts' bones, by the screen's side
    if (grown) for (const b of bones) { const m = /^(breast|pelvis)\.?([LR])$/.exec(String(b.userData?.name || b.name)); if (m) soft[`${m[1] === "breast" ? "breast" : "seat"}-${m[2] === "L" ? "r" : "l"}`] = b; }
    // (2026-12-10) a drawn prop's named parts (nodes the prop makers tag psPart): each name's shapes become one part that movements
    // can turn, about its middle, or about an edge when the part says so (psPivot: a hinge)
    const named = {}, tagged = {};
    root.traverse((o) => { const n = o.userData?.psPart; if (typeof n === "string" && /^[a-z][a-z0-9-]{0,30}$/.test(n)) (tagged[n] ||= []).push(o); });
    for (const [n, list] of Object.entries(tagged)) {
      const box = new THREE.Box3(); for (const o of list) box.expandByObject(o);
      const at = box.getCenter(new THREE.Vector3()), edge = list.map((o) => o.userData.psPivot).find(Boolean);
      if (edge === "top") at.y = box.max.y; else if (edge === "bottom") at.y = box.min.y; else if (edge === "left") at.x = box.min.x; else if (edge === "right") at.x = box.max.x;
      const g = new THREE.Group(); g.position.copy(at); root.add(g); g.updateMatrixWorld(true);
      for (const o of list) g.attach(o);
      named[n] = g;
    }
    root.updateMatrixWorld(true);
    const movable = [...bones, ...Object.values(named)];
    const rest = new Map(movable.map((b) => [b, { q: b.quaternion.clone(), p: b.position.clone(), s: b.scale.clone() }]));
    const joints = PS3D.mapSkeleton(bones);
    const headRest = joints.head ? joints.head.getWorldQuaternion(new THREE.Quaternion()) : null;
    const parentQ = new Map(movable.map((b) => { const q = new THREE.Quaternion(); if (b.parent) b.parent.getWorldQuaternion(q); return [b, q]; }));   // at rest
    // fingers and toes: the line each segment curls about, worked out from how the hand and foot stand at rest
    const chains = PS3D.mapChains(bones), groups = PS3D.groups(chains), curlAt = {};
    const at = (b) => b.getWorldPosition(new THREE.Vector3());
    for (const [key, chain] of Object.entries(chains)) {
      const side = key.slice(-1), first = at(chain[0]);
      const tip = chain[1] ? at(chain[1]) : chain[0].children[0] ? at(chain[0].children[0]) : first.clone().add(new THREE.Vector3(0, 0, 1));
      const dir = tip.clone().sub(first).normalize();
      let into;   // the way it bends: toes down; fingers towards the palm; the thumb across it
      if (key.startsWith("toe")) into = new THREE.Vector3(0, -1, 0);
      else {
        const wrist = joints[`hand-${side}`], idx = chains[`index-${side}`], pink = chains[`pinky-${side}`], thumb = chains[`thumb-${side}`];
        if (!wrist || !idx || !pink) into = new THREE.Vector3(side === "l" ? 1 : -1, 0, 0);
        else {
          const w = at(wrist), n = at(idx[0]).sub(w).cross(at(pink[0]).sub(w)).normalize();
          if (thumb && at(thumb[1] || thumb[0]).sub(w).dot(n) < 0) n.negate();
          into = key.startsWith("thumb") ? at(pink[0]).sub(first).normalize().addScaledVector(n, 0.4) : n;
        }
      }
      const axis = dir.clone().cross(into);
      curlAt[key] = axis.lengthSq() > 1e-8 ? axis.normalize() : new THREE.Vector3(1, 0, 0);
    }
    // how it is looked at: mover (what movements move) > stand (the chosen angle, and its turntable) > pivot > the model;
    // it turns about its own middle. view: {turn, tilt, roll (degrees; roll: leaned over to the right), spin (seconds for a turn, 0: none)}
    const box0 = new THREE.Box3().setFromObject(root, true), mid = box0.getCenter(new THREE.Vector3()), ext = box0.getSize(new THREE.Vector3());
    const mover = new THREE.Group(), stand = new THREE.Group(), pivot = new THREE.Group();
    pivot.position.copy(mid).negate(); pivot.add(root); stand.position.y = mid.y; stand.add(pivot); mover.position.set(mid.x, 0, mid.z); mover.add(stand); scene.add(mover);
    const prop = !!opts.view && !Object.keys(joints).length && !Object.keys(chains).length;   // a thing, not a body (only models saved with a view: older posters keep their framing)
    const view = { turn: 0, tilt: 0, roll: 0, spin: 0 };
    let byHand = 0;   // turned by hand (PS3D.orbit): about the model's own up line, so a tipped view doesn't roll over
    const angle = (t) => stand.rotation.set(view.tilt * Math.PI / 180, (view.turn + byHand + (view.spin > 0 ? 360 * t / view.spin : 0)) * Math.PI / 180, -view.roll * Math.PI / 180, "ZXY");   // turned, then tipped, then leaned over
    const cam = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.01, 100);
    let fr, camZ = 0;
    const reframe = (v) => {
      for (const k of ["turn", "tilt", "roll", "spin"]) view[k] = Number(v?.[k]) || 0;
      mover.position.set(mid.x, 0, mid.z); mover.rotation.set(0, 0, 0); mover.scale.set(1, 1, 1); byHand = 0; angle(0); mover.updateMatrixWorld(true);
      let box;
      if (view.spin > 0) {   // a turntable: wide and tall enough for every side of it
        const r = Math.hypot(ext.x, ext.z) / 2, a = Math.abs(view.tilt) * Math.PI / 180, up = ext.y / 2 * Math.cos(a) + r * Math.sin(a);
        const c = Math.abs(Math.cos(view.roll * Math.PI / 180)), s = Math.abs(Math.sin(view.roll * Math.PI / 180)), wide = r * c + up * s, tall = up * c + r * s;   // leaned over: its sides reach up
        box = new THREE.Box3(new THREE.Vector3(mid.x - wide, mid.y - tall, mid.z - r), new THREE.Vector3(mid.x + wide, mid.y + tall, mid.z + r));
      } else box = view.turn || view.tilt || view.roll ? new THREE.Box3().setFromObject(mover, true) : box0;
      fr = PS3D.framing(box, prop);
      camZ = box.max.z + fr.depth * 2 + 1; cam.far = fr.depth * 10 + 10; cam.position.set(fr.cx, fr.cy, camZ); cam.quaternion.identity();
      return fr.aspect;
    };
    reframe(opts.view);
    const canvas = document.createElement("canvas");
    let disposed = false;
    canvas.setAttribute("data-ps3d-canvas", "");
    // placed in its box exactly as the poster is (contained, standing on the bottom), never stretched to the box's shape
    canvas.style.cssText = "position:absolute;inset:0;width:100%;height:100%;pointer-events:none;display:block;object-fit:contain;object-position:bottom";
    if (!opts.room && prop) canvas.style.objectPosition = "center";   // (a thing isn't standing on anything: in the middle, as a scene shows it)
    host.appendChild(canvas);
    const renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true, preserveDrawingBuffer: true });
    renderer.setClearColor(0x000000, 0);
    // (2026-12-27) a model made of something (the Surface section, worlds/world-surface.js) is dressed as it says; with that code missing it shows as saved
    if (root.userData?.psSurface && typeof wdDress === "function") { try { await wdDress(THREE, root, root.userData.psSurface, { renderer }); } catch (e) { console.warn("a model's surface couldn't be shown", e); } }
    const mixer = gltf.animations.length ? new THREE.AnimationMixer(root) : null;
    const face = faceShapes(root);
    const clipsByName = Object.fromEntries(gltf.animations.map((c) => [c.name, c]));
    const state = { moves: [], said: [], clip: opts.clip || "", expression: "", still: !!opts.still, idle: true, blink: true, yaw: 0, lift: 0, roll: 0, zoom: 1 };
    let size = [0, 0];
    // opts.room: in a scene (and the Movements preview) the canvas reaches beyond the picture's box, so raised arms, a long
    // stride or a jump aren't cut off; the body stays exactly where the poster has it.
    const ROOM = opts.room ? { x: 0.45, top: 0.3, bottom: 0.08 } : { x: 0, top: 0, bottom: 0 };
    // opts.fill (2026-12-26, owner: "in 3d words editor, the preview box is faulty"): a maker's preview uses the whole box, the model in
    // its middle, so something wide and low isn't put on the bottom edge and nothing is cut off when it is turned. seen: what the camera shows.
    let seen = { w: 1, h: 1 };
    const thing = !Object.keys(joints).length;   // (a body is looked at from its head down when closer, a thing in its middle)
    const frame = (room) => { cam.left = -fr.w * (0.5 + room.x); cam.right = fr.w * (0.5 + room.x); cam.top = fr.h * (0.5 + room.top); cam.bottom = -fr.h * (0.5 + room.bottom); };
    const fit = () => {
      const W = host.offsetWidth || 256, H = host.offsetHeight || W / fr.aspect;
      if (opts.fill) {
        const u = Math.max(fr.w / W, fr.h / H), k = Math.min(1, 2048 / Math.max(W, H)), w = Math.max(2, Math.round(W * k)), h = Math.max(2, Math.round(H * k));   // u: the model's own units a pixel is
        seen = { w: W * u, h: H * u };
        if (w !== size[0] || h !== size[1]) { size = [w, h]; renderer.setPixelRatio(1); renderer.setSize(w, h, false); }
        cam.left = -seen.w / 2; cam.right = seen.w / 2; cam.top = seen.h / 2; cam.bottom = -seen.h / 2;
        return;
      }
      seen = { w: fr.w, h: fr.h };
      const bh = Math.max(2, Math.min(H, W / fr.aspect)), bw = bh * fr.aspect;   // the poster's own place in the box: contained, on its bottom (a thing: in its middle)
      const foot = state.center ? (H + bh) / 2 : H;
      if (opts.room) Object.assign(canvas.style, { inset: "auto", left: `${(W - bw) / 2 - ROOM.x * bw}px`, top: `${foot - bh * (1 + ROOM.top)}px`, width: `${bw * (1 + 2 * ROOM.x)}px`, height: `${bh * (1 + ROOM.top + ROOM.bottom)}px`, objectFit: "fill", maxWidth: "none" });
      const k = Math.min(1, 2048 / Math.max(bh * (1 + ROOM.top + ROOM.bottom), bw * (1 + 2 * ROOM.x)));
      const w = Math.max(2, Math.round(bw * (1 + 2 * ROOM.x) * k)), h = Math.max(2, Math.round(bh * (1 + ROOM.top + ROOM.bottom) * k));
      if (w !== size[0] || h !== size[1]) { size = [w, h]; renderer.setPixelRatio(1); renderer.setSize(w, h, false); }
      frame(ROOM);
    };
    // morph targets: a name's weight from several shapes at once
    const setMorph = (list, v) => { for (const s of list || []) s.mesh.morphTargetInfluences[s.idx] = Math.max(0, Math.min(1, v)); };
    // two movements on one face shape: the stronger shows (the later one's start doesn't wipe the earlier's)
    const raiseMorph = (list, v) => { for (const s of list || []) s.mesh.morphTargetInfluences[s.idx] = Math.max(s.mesh.morphTargetInfluences[s.idx], Math.max(0, Math.min(1, v))); };
    // (2026-12-11, owner) lip sync: how open and how round the lips are for each of the nine mouth shapes (Rhubarb's A to
    // H, X at rest), eased into over 60 ms from the shape before; round uses a pucker shape, else the studio's f-mouth-pursing
    // (2026-12-12, owner: lip sync on by default) with lip sync, a model with no mouth-open face shape opens its jaw bone
    // instead, if it has one, so its mouth still moves with the sounds. The hinge is worked out from the jaw bone itself
    // (across the line from its joint to its tip, the way that moves the tip down, or forward for a jaw that points down),
    // so a rig whose bones point another way still opens its jaw downwards. Without lip sync nothing changes: the old
    // open-and-shut flap uses the mouth-open shape only.
    const jaw = bones.find((b) => /jaw/i.test(b.name) && !/end|tip|_end$/i.test(b.name)), jawHinge = jaw ? p3JawHinge(THREE, jaw) : null;
    const openMouth = (v) => { if (face.mouth?.length) setMorph(face.mouth, v); else if (jawHinge && v > 0) turnBone(jaw, jawHinge, 14 * Math.min(1, v)); };
    const lipShape = (dt, cues) => {
      let k = 0;
      for (let j = 0; j < cues.length; j++) if ((Number(cues[j].at) || 0) <= dt) k = j;
      const cur = cues[k].shape, was = k > 0 ? cues[k - 1].shape : "X", f = Math.min(1, (dt - (Number(cues[k].at) || 0)) / 0.06);
      const mix = (m) => (m[was] || 0) + ((m[cur] || 0) - (m[was] || 0)) * f;
      openMouth(mix(LIP_OPEN));
      raiseMorph(face.round || face.units["f-mouth-pursing"], mix(LIP_ROUND));   // raised, so a pursing movement stays
    };
    const resetMorphs = () => { for (const m of face.all) if (m.morphTargetInfluences) m.morphTargetInfluences.fill(0); };
    const curl = (part, deg) => { for (const key of groups[part] || (chains[part] ? [part] : [])) for (const b of chains[key]) turnBone(b, curlAt[key], deg * (key.startsWith("thumb") ? 0.6 : 0.95)); };
    const turnBone = (bone, axisWorld, deg) => {   // turn a bone about a world axis at its own joint, on top of how it stands now
      if (!bone || !deg) return;
      const ax = axisWorld.clone().applyQuaternion(parentQ.get(bone).clone().invert());
      bone.quaternion.premultiply(new THREE.Quaternion().setFromAxisAngle(ax, deg * Math.PI / 180));
    };

    // a soft part's bone is slid up or down and tipped; what hangs from a seat bone (the leg) is put back where it was, so
    // only the flesh moves and the feet stay on the ground
    const slide = (bone, up, out = 0) => { const s = new THREE.Vector3(); bone.parent?.getWorldScale(s); bone.position.add(new THREE.Vector3(0, up, out).multiplyScalar(fr.h / 100 / (s.y || 1)).applyQuaternion(parentQ.get(bone).clone().invert())); };
    const soften = (push, X, Z) => {
      for (const side of ["l", "r"]) {
        const chest = soft[`breast-${side}`], c = push[`breast-${side}`];
        if (chest && c) { slide(chest, c.up, Math.max(0, c.up) * 0.3);   // (rising, it swells forward too: a plain shirt shows it)
          turnBone(chest, X, c.swing); turnBone(chest, Z, -c.deg); }
        const seat = soft[`seat-${side}`], q = push[`seat-${side}`], h = push.pelvis;
        if (!seat || (!q && !h)) continue;
        const was = { p: seat.position.clone(), q: seat.quaternion.clone() };
        slide(seat, (q?.up || 0) + (h?.up || 0)); turnBone(seat, X, (q?.swing || 0) + (h?.swing || 0)); turnBone(seat, Z, -((q?.deg || 0) + (h?.deg || 0)));
        const undo = seat.quaternion.clone().invert();
        for (const leg of seat.children.filter((x) => x.isBone)) {
          const at = leg.position.clone().applyQuaternion(was.q).add(was.p).sub(seat.position).applyQuaternion(undo);
          leg.quaternion.premultiply(undo.clone().multiply(was.q)); leg.position.copy(at);
        }
      }
    };

    const things = PS3D.wearables({ THREE, scene, mover, root, bones, rest, joints, headRest, chains, ext, box0, mid, angle, pose: (t) => pose(t) });


    const pose = (t) => {
      things.prepare(state.moves);
      for (const b of movable) { const r = rest.get(b); b.quaternion.copy(r.q); b.position.copy(r.p); b.scale.copy(r.s); }   // (a prop's named parts too: left as they were, each frame turned them further)
      root.position.set(0, 0, 0); root.rotation.set(0, 0, 0); root.scale.set(1, 1, 1);
      if (mixer) {
        const name = state.clip || gltf.animations[0].name, clip = clipsByName[name] || gltf.animations[0];
        mixer.stopAllAction();
        const act = mixer.clipAction(clip); act.play();
        mixer.setTime(clip.duration > 0 ? t % clip.duration : 0);
      }
      resetMorphs();
      things.hideCigarette();
      let burning = null;
      const wear = {};
      let scarfed = null, leafy = null;
      let up = 0, across = 0, scale = 1, spin = 0;
      const Z = new THREE.Vector3(0, 0, 1), X = new THREE.Vector3(1, 0, 0);
      const turn = turnBone;
      let pitch = 0, roll = 0;   // tipped forward or back (swing), over to a side (twist, 2026-12-09)
      const push = {};   // soft part → {up (% of the height), swing, deg}, summed over the steps
      const twist = (bone, deg) => { if (bone && deg) bone.quaternion.multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 1, 0), deg * Math.PI / 180)); };
      // the idle breathing and a slow head, like a drawn character's idle loops
      if (!state.still && state.idle !== false) {
        const bp = (t / 3.4) % 1;
        if (joints.spine) turn(joints.spine, Z, 0.6 * Math.sin(bp * 2 * Math.PI));
        if (joints.head) turn(joints.head, Z, 2 * Math.sin(t / 3.2 * 2 * Math.PI));
      }
      if (!state.still && state.blink !== false) {   // blinks every 3.4 s
        const bt = (t % 3.4) / 3.4;
        setMorph(face.blink, bt > 0.94 && bt < 1 ? Math.sin((bt - 0.94) / 0.06 * Math.PI) : 0);
      }
      // the movement steps: {part, kind, amount, speed, delay, phase, mirror, keys, duration, deg, swing, twist}
      for (const m of state.moves) {
        const st = m, a = Number(st.amount ?? 1) * (st.mirror ? -1 : 1), speed = Number(st.speed || 1);
        const start = Number(st.start) || 0;
        if (st.kind === "show") {   // a face position: held while it plays (once: for its duration); a switch, not blended
          if (t < start || (st.end != null && t > Number(st.end))) continue;
          const from = start + (Number(st.delay) || 0), len = (Number(st.duration) || 1.5) / speed;
          if (t >= from && (!st.once || t < from + len)) raiseMorph(String(st.part).startsWith("f-") ? face.units[st.part] : face[SHOW[st.position]], 1);
          continue;
        }
        if ((st.grown || PS3D.GROWN.test(String(st.part))) && !grown) continue;
        if (st.otherwise && grown) continue;
        const k = KINDS[st.kind], keyed = st.kind === "keys" && Array.isArray(st.keys) && st.keys.length;
        if (!k && !keyed) continue;
        const dur = (keyed ? Number(st.duration) || 1.2 : Number(st.duration) || k(a, 0).dur) / speed;
        const part = String(st.part || ""), face_ = part.startsWith("f-");
        const at = (p) => keyed ? { deg: keyAt(st.keys, p, "deg", st.hold) * a, swing: keyAt(st.keys, p, "swing", st.hold) * a, twist: keyAt(st.keys, p, "twist", st.hold) * a, across: keyAt(st.keys, p, "x") * a, up: -keyAt(st.keys, p, "y") * Number(st.amount ?? 1) }   // (#34: x mirrored and scaled, y scaled, as drawn)
          : face_ ? { deg: 100 * Math.min(1, Math.abs(a)) * Math.sin(p * Math.PI) } : k(a, p);
        // when it plays, and its values with the way in and out blended (face-and-keys.js). hold: a turn to an angle that
        // stays, also after its time, as drawn
        const now = PS3D.blend(t, { start, delay: Number(st.delay) || 0, lag: ((Number(st.phase) || 0) % 1) * dur, dur,
          end: st.end == null || st.hold ? Infinity : Number(st.end), loop: !(st.once || st.hold), fresh: !!st.fresh }, at);
        if (!now) continue;
        const { v, p } = now;
        if (part === "belt" || part === "collar") { if ((at(p).deg || 0) >= 0.5) wear[part] = true; continue; }   // (on or off: not blended)
        if (part === "scarf") { if (keyed) scarfed = { st, p }; continue; }
        if (part === "worn-leaves") { if (keyed) leafy = { st, p }; continue; }   // (2026-12-29)
        if (part === "cigarette") { if (keyed) burning = { st, p, dur, begin: start + (Number(st.delay) || 0) }; continue; }
        if (face_) { raiseMorph(face.units[part], Math.abs(v.deg || 0) / 100); continue; }   // a face shape: how much
        if ((part === "body" || part === "whole") && st.axis && (keyed || st.kind === "spin")) {   // (2026-12-09) a turn about an axis: round, forward (tips forward or back), sideways (over to a side)
          const turnBy = (v.deg || 0) + (v.spin || 0);
          if (st.axis === "forward") pitch += turnBy; else if (st.axis === "sideways") roll += turnBy; else spin += turnBy;
          pitch += v.swing || 0; roll += v.twist || 0; up += v.up || 0; across += v.across || 0; scale *= v.scale || 1; continue;
        }
        if (part === "body") { spin += (v.deg || 0) + (v.spin || 0); pitch += v.swing || 0; roll += v.twist || 0; up += v.up || 0; across += v.across || 0; scale *= v.scale || 1; continue; }   // the whole character turned round (deg) or tipped (swing)
        if (PS3D.GROWN.test(part)) { const q = (push[part] ||= { up: 0, swing: 0, deg: 0 }); q.up += v.up || 0; q.swing += v.swing || 0; q.deg += (v.deg || 0) + (v.spin || 0); continue; }
        if (groups[part] || chains[part]) { curl(part, (v.deg || 0) + (v.swing || 0)); continue; }
        if (part === "whole") { up += v.up || 0; across += v.across || 0; scale *= v.scale || 1; spin += v.spin || 0; if (v.deg) spin += v.deg; continue; }
        const bone = joints[part] || named[part];
        if (bone) { turn(bone, Z, -(v.deg || 0) - (v.spin || 0)); turn(bone, X, v.swing || 0); twist(bone, v.twist || 0); }
        else if (part === "mouth" || part === "mouth-open") raiseMorph(face.mouth, Math.abs(v.deg || v.scale - 1 || 0) / 10);
      }
      soften(push, X, Z);
      // talking: the mouth opens and shuts while a word is said (a seeded rhythm, about 7 openings a second)
      for (const w of state.said) if (t >= w.start && t <= w.end) {
        if (Array.isArray(w.mouth) && w.mouth.length) lipShape(t - w.start, w.mouth);   // (2026-12-11, owner) lip sync: the shape of each sound
        else { const n = Math.floor((t - w.start) * 7), f = ((t - w.start) * 7) % 1;
          setMorph(face.mouth, (0.25 + 0.75 * hash(n + Math.round(w.start * 100))) * Math.sin(f * Math.PI)); }
        // (2026-12-03) a slow, soft nod with the words, not a 7-a-second shake: the models have no mouth shapes to show syllables
        if (joints.head) turn(joints.head, X, -1.5 * (0.5 - 0.5 * Math.cos(2 * Math.PI * 2.4 * (t - w.start))) * (0.5 + 0.5 * hash(Math.floor((t - w.start) * 2))));
      }
      // an expression a movement shows: its face shape at full
      if (state.expression) setMorph(face.units[state.expression] || face[state.expression], 1);
      byHand = Number(state.yaw) || 0;
      angle(t);
      mover.position.set(mid.x + across / 100 * fr.h, up / 100 * fr.h, mid.z);
      mover.scale.setScalar(scale);
      mover.rotation.order = "YXZ"; mover.rotation.x = pitch * Math.PI / 180; mover.rotation.z = -roll * Math.PI / 180;   // + tips it over to the right, as a drawn picture's turn
      mover.rotation.y = spin * Math.PI / 180;
      things.dress(wear);
      things.wrap(scarfed);
      things.blow(leafy, t);
      if (burning) things.smoke(t, burning);
    };
    // How much smaller it must be drawn so that, turned or looked at from higher by hand, it still fits its frame.
    const fitsFrame = (lift, roll = 0) => {
      if (!lift && !byHand && !roll) return 1;
      const turned = new THREE.Quaternion().setFromEuler(new THREE.Euler(view.tilt * Math.PI / 180, (view.turn + byHand) * Math.PI / 180, -view.roll * Math.PI / 180, "ZXY"));
      const back = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 0, 1), -roll).multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(1, 0, 0), lift));
      let x = 0, y = 0;
      for (let i = 0; i < 8; i++) {   // the corners of the model's box, as the camera sees them
        const p = new THREE.Vector3((i & 1 ? 0.5 : -0.5) * ext.x, (i & 2 ? 0.5 : -0.5) * ext.y, (i & 4 ? 0.5 : -0.5) * ext.z).applyQuaternion(turned).applyQuaternion(back);
        x = Math.max(x, Math.abs(p.x)); y = Math.max(y, Math.abs(p.y));
      }
      const room = opts.fill ? 0.94 : 1;   // (a little air at the edges of a preview box)
      return Math.min(1, room * seen.w / 2 / (x || 1e-6), room * seen.h / 2 / (y || 1e-6));
    };
    // The camera for a zoom and a pan, leaned over by `roll` degrees, looking from `lift` degrees above the model's middle (minus: from below). The model stays
    // upright, so movements look the same from any height.
    const aim = (z, panX, panY, lift, roll = 0) => {
      const a = Math.max(-90, Math.min(90, lift)) * Math.PI / 180;
      const r = roll * Math.PI / 180, x = fr.cx + panX * fr.h, y = fr.cy + (opts.fill && thing ? 0 : (z - 1) / z * fr.h * 0.47) + panY * fr.h;   // zoomed in: towards the head, moved by hand
      const q = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(1, 0, 0), -a).multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 0, 1), r));   // (the camera leans left: the model leans right)
      cam.position.set(x - mid.x, y - mid.y, camZ - mid.z).applyQuaternion(q).add(mid); cam.quaternion.copy(q);
      cam.zoom = z * fitsFrame(a, r); cam.updateProjectionMatrix();
    };
    const api = {
      info: { bones: bones.length, joints: [...Object.keys(joints), ...Object.keys(groups), ...Object.keys(chains), ...Object.keys(named)], units: Object.keys(face.units), clips: gltf.animations.map((c) => ({ name: c.name, seconds: c.duration })), shapes: Object.keys(face).filter((k) => k !== "all" && k !== "units"), aspect: fr.aspect, height: ext.y, THREE },
      joints, root, scene, camera: cam, renderer, canvas,
      set(o) { Object.assign(state, o); things.forget(); },
      setView(v) { return reframe(v); },   // another angle: its new proportions
      seek(t) { fit(); pose(Number(t) || 0); aim(Number(state.zoom) || 1, Number(state.panX) || 0, Number(state.panY) || 0, Number(state.lift) || 0, Number(state.roll) || 0); renderer.render(scene, cam); },   // (panX/panY, yaw, lift, roll: PS3D.orbit)
      /** A PNG of it at time t (a poster), w pixels wide at the model's own proportions. */
      poster(w = 512, t = 0) {
        const h = Math.round(w / fr.aspect);
        const was = size.slice(); renderer.setSize(w, h, false); const yaw = state.yaw; state.yaw = 0; pose(t); state.yaw = yaw; seen = { w: fr.w, h: fr.h }; frame({ x: 0, top: 0, bottom: 0 }); aim(1, 0, 0, 0); renderer.render(scene, cam);
        const url = canvas.toDataURL("image/png");
        renderer.setSize(was[0] || w, was[1] || h, false);
        return url;
      },
      // (code review 2026-12-08 #36) its graphics context let go at once (Chrome keeps about 16), with its shapes and textures
      dispose() {
        if (disposed) return;
        disposed = true;
        try {
          scene.traverse((o) => {
            o.geometry?.dispose?.();
            for (const m of [].concat(o.material || [])) { for (const v of Object.values(m)) if (v?.isTexture) v.dispose(); m.dispose?.(); }
          });
          renderer.dispose(); renderer.forceContextLoss();
        } catch { /* gone */ }
        canvas.remove();
      },
    };
    api.seek(0);
    return api;
  };

  // (2026-12-12) The axis a jaw bone opens about, in world space: across the line from its joint to its tip (its first child
  // bone, else its own +Y, where three.js bones point), signed so that turning by a positive angle moves the tip down, or
  // forward (+Z) when the jaw itself points down. Null when the bone has no length to go by. THREE: the loaded three.js.
  function p3JawHinge(THREE, jaw) {
    jaw.updateWorldMatrix(true, true);
    const at = new THREE.Vector3().setFromMatrixPosition(jaw.matrixWorld), kid = jaw.children.find((c) => c.isBone);
    const tip = kid ? new THREE.Vector3().setFromMatrixPosition(kid.matrixWorld) : new THREE.Vector3(0, 1, 0).applyQuaternion(jaw.getWorldQuaternion(new THREE.Quaternion())).add(at);
    const dir = tip.sub(at);
    if (dir.lengthSq() < 1e-12) return null;
    dir.normalize();
    const flat = Math.abs(dir.y) < 0.8, hinge = new THREE.Vector3().crossVectors(dir, flat ? new THREE.Vector3(0, 1, 0) : new THREE.Vector3(0, 0, 1)).normalize();
    const moved = dir.clone().applyAxisAngle(hinge, 0.2);
    if (flat ? moved.y > dir.y : moved.z < dir.z) hinge.negate();
    return hinge;
  }
  PS3D.jawHinge = p3JawHinge;   // for the runtime test
})();
