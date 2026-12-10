// ps3d.js: the 3D player's runtime (2026-12-03). A plain script with no link to the studio's page (app.js): the studio's page
// loads it for previews, and the studio's renderer gets a copy inside each scene that has a 3D character
// (server/Player3dAddOn.java puts it there). It plays a .glb as a see-through canvas on top of the picture's poster:
//
//   * every frame is a pure function of the time t (seek(t)): the same t gives the same picture, so renders are repeatable;
//   * three.js (MIT, vendor/) is read from text and run from blob: addresses, so the same code works from the studio's
//     server, from a scene's own HTML, and without a network;
//   * a model's own animation clips play; known skeletons (MakeHuman, Mixamo, Ready Player Me, VRM, plain names) are mapped
//     to the studio's jointed part names (head, arm-l, forearm-r, leg-l, shin-r…), so a movement card's steps
//     {part, kind, amount, speed, keys…} move the 3D character the way they move a drawn one (keys may also carry
//     swing (forward/back) and twist (about the bone's own length), which a flat drawing has no use for);
//   * face shapes (morph targets: mouth open, blink, smile…) give talking, blinking and expressions.
(function () {
  "use strict";
  const PS3D = (window.PS3D = window.PS3D || {});
  PS3D.version = 1;

  // ---- three.js from text (no import map, no network) -------------------------------------------------------------
  let LIB = null;
  PS3D.lib = (srcs) => LIB || (LIB = (async () => {
    const blob = (s) => URL.createObjectURL(new Blob([s], { type: "text/javascript" }));
    const three = blob(srcs.three);
    const bgu = blob(srcs.bgu.replace(/from 'three'/g, `from '${three}'`));
    const gltf = blob(srcs.gltf.replace(/from 'three'/g, `from '${three}'`).replace("'./BufferGeometryUtils.js'", `'${bgu}'`));
    const THREE = await import(three);
    const { GLTFLoader } = await import(gltf);
    return { THREE, GLTFLoader };
  })());
  /** The three sources fetched from the studio's server (the studio's page). */
  PS3D.fetchSrcs = async (base = "/addons/3d-player/page/vendor/") => {
    const get = (n) => fetch(base + n).then((r) => { if (!r.ok) throw new Error(n + " " + r.status); return r.text(); });
    const [three, gltf, bgu] = await Promise.all([get("three.module.js"), get("GLTFLoader.js"), get("BufferGeometryUtils.js")]);
    return { three, gltf, bgu };
  };

  // ---- the studio's jointed part names, found in a skeleton's bone names ------------------------------------------------
  const sideOf = (n) => /(^|[^a-z])(l|left)([^a-z]|$)/.test(n) || /left/.test(n) ? "l" : /(^|[^a-z])(r|right)([^a-z]|$)/.test(n) || /right/.test(n) ? "r" : "";
  const ROLES = [   // first match wins; the last digit of a MakeHuman bone (upperarm01…) picks its first piece only
    ["head", /(^|[^a-z])head($|[^a-z])|^head\d*$|headtop|^head_|^head$/],
    ["neck", /neck/],
    ["forearm", /lowerarm0?1?(?!\d)|forearm|fore_arm|lower_arm|lowerarm_|arm_lower|^arm2|elbow/],
    ["arm", /upperarm0?1?(?!\d)|upper_arm|arm_upper|^uparm|(^|left|right|[._-])arm($|[._-]|0?1?(?!\d)[._-])/],
    ["shoulder", /shoulder|clavicle/],   // only an upper arm in a skeleton that has nothing better (see below)
    ["shin", /lowerleg0?1?(?!\d)|shin|calf|lower_leg|^leg_lower|^leg2|knee|(left|right)leg$/],
    ["leg", /upperleg0?1?(?!\d)|upleg|thigh|upper_leg|^leg(?!_lower)|^leg[._]|upperleg/],
    ["hand", /hand|wrist/],
    ["foot", /foot|ankle/],
    ["spine", /spine|chest|torso|upperchest/],
    ["hips", /hips|pelvis|root$/],
  ];
  /** {head, neck, arm-l, arm-r, forearm-l, …, spine, hips} → THREE.Bone (the first bone of each; fingers and twist bones are left alone). */
  PS3D.mapSkeleton = (bones) => {
    const out = {}, seen = [];
    for (const b of bones) {
      // the name as the file has it: the loader drops dots ("wrist.L" → "wristL"), and then the side can't be read
      const raw = String(b.userData?.name || b.name || "").toLowerCase().replace(/^mixamorig:?/, "").replace(/^(def|deform|ctrl)[-_.:]?/, "");
      if (/finger|thumb|index|middle|ring|pinky|little|toe|twist|roll|metacarpal|ik|pole|eye|jaw|tongue|teeth|breast|nipple|genital/.test(raw) && !/^head/.test(raw)) continue;
      const role = ROLES.find(([, re]) => re.test(raw));
      if (!role) continue;
      const r = role[0], paired = ["arm", "forearm", "shoulder", "leg", "shin", "hand", "foot"].includes(r);
      let key = r;
      // as in the studio's drawn characters, "-l" is the one on the LEFT OF THE SCREEN (facing us): the body's own right
      if (paired) { const s = sideOf(raw); if (!s) continue; key = `${r}-${s === "l" ? "r" : "l"}`; }
      if (!out[key]) { out[key] = b; seen.push(key); }
    }
    for (const s of ["l", "r"]) { if (!out[`arm-${s}`] && out[`shoulder-${s}`] && !/clavicle/i.test(out[`shoulder-${s}`].userData?.name || out[`shoulder-${s}`].name)) out[`arm-${s}`] = out[`shoulder-${s}`]; delete out[`shoulder-${s}`]; }
    return out;
  };

  // ---- fingers and toes: each a chain of bones that curls together (MakeHuman finger2-1.L…, Mixamo LeftHandIndex1…) -----------
  const DIGITS = ["thumb", "index", "middle", "ring", "pinky"];
  /** {"index-l": [bones, root first], …, "toe1-r": [...]} by the screen's side, as the joints are. */
  PS3D.mapChains = (bones) => {
    const found = {};
    const put = (key, order, b) => (found[key] ||= []).push([order, b]);
    for (const b of bones) {
      const n = String(b.userData?.name || b.name || "");
      let m = /^finger([1-5])-([1-4])\.?([LR])$/.exec(n);
      if (m) { put(`${DIGITS[m[1] - 1]}-${m[3] === "L" ? "r" : "l"}`, +m[2], b); continue; }
      m = /^toe([1-5])-([1-4])\.?([LR])$/.exec(n);
      if (m) { put(`toe${m[1]}-${m[3] === "L" ? "r" : "l"}`, +m[2], b); continue; }
      m = /(Left|Right)Hand(Thumb|Index|Middle|Ring|Pinky)([1-3])$/.exec(n);
      if (m) { put(`${m[2].toLowerCase()}-${m[1] === "Left" ? "r" : "l"}`, +m[3], b); continue; }
      m = /(Left|Right)ToeBase$/.exec(n);
      if (m) put(`toe1-${m[1] === "Left" ? "r" : "l"}`, 1, b);
    }
    return Object.fromEntries(Object.entries(found).map(([k, v]) => [k, v.sort((a, b) => a[0] - b[0]).map((x) => x[1])]));
  };
  /** The parts that move several chains at once: fingers-l (all five), toes-l (all toes). */
  PS3D.groups = (chains) => {
    const out = {};
    for (const s of ["l", "r"]) {
      const f = DIGITS.map((d) => `${d}-${s}`).filter((k) => chains[k]), t = [1, 2, 3, 4, 5].map((i) => `toe${i}-${s}`).filter((k) => chains[k]);
      if (f.length) out[`fingers-${s}`] = f;
      if (t.length) out[`toes-${s}`] = t;
    }
    return out;
  };

  // ---- face shapes (morph targets) ------------------------------------------------------------------------------------
  const FACE = {   // part → name patterns of morph targets
    mouth: /jawopen|mouthopen|mouth_open|viseme_aa|^aa$|^a$|vrc\.v_aa|mouthopen/i,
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
    // it turns about its own middle. view: {turn, tilt (degrees), spin (seconds for a turn, 0: none)}
    const box0 = new THREE.Box3().setFromObject(root, true), mid = box0.getCenter(new THREE.Vector3()), ext = box0.getSize(new THREE.Vector3());
    const mover = new THREE.Group(), stand = new THREE.Group(), pivot = new THREE.Group();
    pivot.position.copy(mid).negate(); pivot.add(root); stand.position.y = mid.y; stand.add(pivot); mover.position.set(mid.x, 0, mid.z); mover.add(stand); scene.add(mover);
    const prop = !!opts.view && !Object.keys(joints).length && !Object.keys(chains).length;   // a thing, not a body (only models saved with a view: older posters keep their framing)
    const view = { turn: 0, tilt: 0, spin: 0 };
    let byHand = 0;   // turned by hand (PS3D.orbit): about the model's own up line, so a tipped view doesn't roll over
    const angle = (t) => stand.rotation.set(view.tilt * Math.PI / 180, (view.turn + byHand + (view.spin > 0 ? 360 * t / view.spin : 0)) * Math.PI / 180, 0, "XYZ");
    const cam = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.01, 100);
    let fr, camZ = 0;
    const reframe = (v) => {
      for (const k of ["turn", "tilt", "spin"]) view[k] = Number(v?.[k]) || 0;
      mover.position.set(mid.x, 0, mid.z); mover.rotation.set(0, 0, 0); mover.scale.set(1, 1, 1); byHand = 0; angle(0); mover.updateMatrixWorld(true);
      let box;
      if (view.spin > 0) {   // a turntable: wide and tall enough for every side of it
        const r = Math.hypot(ext.x, ext.z) / 2, a = Math.abs(view.tilt) * Math.PI / 180, up = ext.y / 2 * Math.cos(a) + r * Math.sin(a);
        box = new THREE.Box3(new THREE.Vector3(mid.x - r, mid.y - up, mid.z - r), new THREE.Vector3(mid.x + r, mid.y + up, mid.z + r));
      } else box = view.turn || view.tilt ? new THREE.Box3().setFromObject(mover, true) : box0;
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
    host.appendChild(canvas);
    const renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true, preserveDrawingBuffer: true });
    renderer.setClearColor(0x000000, 0);
    const mixer = gltf.animations.length ? new THREE.AnimationMixer(root) : null;
    const face = faceShapes(root);
    const clipsByName = Object.fromEntries(gltf.animations.map((c) => [c.name, c]));
    const state = { moves: [], said: [], clip: opts.clip || "", expression: "", still: !!opts.still, idle: true, blink: true, yaw: 0, lift: 0, zoom: 1 };
    let size = [0, 0];
    // opts.room: in a scene (and the Movements preview) the canvas reaches beyond the picture's box, so raised arms, a long
    // stride or a jump aren't cut off; the body stays exactly where the poster has it.
    const ROOM = opts.room ? { x: 0.45, top: 0.3, bottom: 0.08 } : { x: 0, top: 0, bottom: 0 };
    const frame = (room) => { cam.left = -fr.w * (0.5 + room.x); cam.right = fr.w * (0.5 + room.x); cam.top = fr.h * (0.5 + room.top); cam.bottom = -fr.h * (0.5 + room.bottom); };
    const fit = () => {
      const W = host.offsetWidth || 256, H = host.offsetHeight || W / fr.aspect;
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

    // (2026-12-04) a cigarette, the one thing the player draws itself (part "cigarette", grown-ups only). A keys step whose
    // deg says where it is from that key on: 0 nowhere, 1 in the mouth, 2 between the fingers of the hand on the screen's
    // right, 3 thrown: it leaves the fingers from where they are then, tumbles to the screen's right and lies on the ground.
    let cig = null;
    const thrown = new Map();   // when it left → from where
    const cigarette = () => {
      if (cig) return cig;
      const h = ext.y, len = 0.058 * h, r = 0.0036 * h, g = new THREE.Group();
      const piece = (from, to, colour, glow) => { const m = new THREE.Mesh(new THREE.CylinderGeometry(r, r, (to - from) * len, 10), new THREE.MeshStandardMaterial({ color: colour, emissive: glow || 0x000000, roughness: 0.8 })); m.position.y = ((from + to) / 2 - 0.5) * len; g.add(m); };
      piece(0, 0.32, 0xd08a3e); piece(0.32, 0.93, 0xf4f1ea); piece(0.93, 1, 0x8a2a10, 0xc2410c);   // filter, paper, lit end
      g.userData.len = len; scene.add(g);
      return (cig = g);
    };
    const Y = new THREE.Vector3(0, 1, 0);
    const smoke = (t, s) => {
      const keys = [...s.st.keys].sort((a, b) => a.at - b.at), at = keys.filter((k) => k.at <= s.p + 1e-9).at(-1), where = PS3D.cigWhere(at);
      if (where < 1) return;
      const g = cigarette(), len = g.userData.len, place = (end, dir) => { g.quaternion.setFromUnitVectors(Y, dir.clone().normalize()); g.position.copy(end).addScaledVector(dir.clone().normalize(), len / 2); g.visible = true; };
      scene.updateMatrixWorld(true);
      const turned = mover.getWorldQuaternion(new THREE.Quaternion());
      if (where === 1 && joints.head) {
        const q = joints.head.getWorldQuaternion(new THREE.Quaternion()).multiply(headRest.clone().invert());
        place(joints.head.getWorldPosition(new THREE.Vector3()).add(new THREE.Vector3(0.004, -0.012, 0.071).multiplyScalar(ext.y).applyQuaternion(q)), new THREE.Vector3(0.45, -0.25, 1).applyQuaternion(q));
      } else if (where === 2) {
        const a = chains["index-r"]?.[1], b = chains["middle-r"]?.[1], hand = joints["hand-r"];
        if (!(a && b) && !hand) return;
        const p = a && b ? a.getWorldPosition(new THREE.Vector3()).lerp(b.getWorldPosition(new THREE.Vector3()), 0.5) : hand.getWorldPosition(new THREE.Vector3());
        const dir = new THREE.Vector3(-0.35, 0.15, 1).applyQuaternion(turned);
        place(p.addScaledVector(dir.clone().normalize(), -len * 0.35), dir);
      } else if (where >= 3) {
        const from = PS3D.cigThrown(keys).at, left = s.begin + from * s.dur, e = Math.max(0, s.st.once ? t - left : (s.p - from) * s.dur);
        if (!thrown.has(left)) {
          thrown.set(left, null);
          pose(left - 0.002); thrown.set(left, g.visible ? g.position.clone() : null); pose(t);
          return;
        }
        const o = thrown.get(left);
        if (!o) return;
        const h = ext.y, vx = 0.24 * h, vy = 0.42 * h, vz = 0.12 * h, fall = 2.6 * h, floor = box0.min.y + 0.006 * h;
        const down = (vy + Math.sqrt(vy * vy + 2 * fall * Math.max(0, o.y - floor))) / fall, u = Math.min(e, down);   // when it reaches the ground
        g.position.set(o.x + vx * u, o.y + vy * u - fall * u * u / 2, o.z + vz * u);
        g.rotation.set(0, 0, e < down ? Math.PI / 2 - 17 * u : Math.PI / 2); g.visible = true;
      }
    };

    // (2026-12-04) what the hands take hold of. "belt": a belt drawn round the waist (to the outline of what is worn there),
    // each side riding up and down with the hand on that side. "collar": the clothes' own collar, pulled towards each hand
    // that is near it. A keys step of the part with deg 1 turns it on.
    let belt = null, collar = null;
    const clothes = []; root.traverse((o) => { if (o.isSkinnedMesh) clothes.push(o); });
    const restWorld = () => clothes.map((m) => { const n = m.geometry.attributes.position.count, out = []; const v = new THREE.Vector3(); for (let i = 0; i < n; i++) { m.getVertexPosition(i, v); out.push(v.clone().applyMatrix4(m.matrixWorld)); } return out; });
    const backToRest = () => { for (const b of bones) { const r = rest.get(b); b.quaternion.copy(r.q); b.position.copy(r.p); b.scale.copy(r.s); } mover.position.set(mid.x, 0, mid.z); mover.rotation.set(0, 0, 0); mover.scale.set(1, 1, 1); angle(0); scene.updateMatrixWorld(true); };
    const pinch = (side) => { const b = chains[`thumb-${side}`]?.[1] || chains[`index-${side}`]?.[0] || joints[`hand-${side}`]; return b?.getWorldPosition(new THREE.Vector3()); };
    const makeBelt = () => {
      const waist = joints.hips || joints.spine; if (!waist) return null;
      const h = ext.y, c = (joints.spine || waist).getWorldPosition(new THREE.Vector3()), y = c.y + 0.02 * h, N = 48, radius = Array(N).fill(0);
      for (const pts of restWorld()) for (const p of pts) if (Math.abs(p.y - y) < 0.02 * h && Math.abs(p.x - mid.x) < 0.115 * h) { const a = Math.round((Math.atan2(p.x - mid.x, p.z - mid.z) / (2 * Math.PI) + 1) * N) % N; radius[a] = Math.max(radius[a], Math.hypot(p.x - mid.x, p.z - mid.z)); }
      if (radius.filter(Boolean).length < N / 3) return null;
      const near = (i) => { for (let d = 0; d < N; d++) { const r = radius[(i + d) % N] || radius[(i - d + N) % N]; if (r) return r; } return 0; };
      const round = radius.map((_, i) => (near((i + N - 1) % N) + 2 * near(i) + near((i + 1) % N)) / 4 + 0.007 * h), centre = new THREE.Vector3(mid.x, y, mid.z);
      const verts = [], tris = [];
      round.forEach((r, i) => { const a = (i / N) * 2 * Math.PI; for (const up of [-0.014, 0.014]) verts.push(r * Math.sin(a), up * h, r * Math.cos(a)); const j = (i + 1) % N; tris.push(2 * i, 2 * j, 2 * i + 1, 2 * j, 2 * j + 1, 2 * i + 1); });
      const geo = new THREE.BufferGeometry(); geo.setAttribute("position", new THREE.Float32BufferAttribute(verts, 3)); geo.setIndex(tris); geo.computeVertexNormals();
      const g = new THREE.Group(); g.position.copy(centre);
      g.add(new THREE.Mesh(geo, new THREE.MeshStandardMaterial({ color: 0x3a2416, roughness: 0.65, side: THREE.DoubleSide })));
      const buckle = (w, tall, colour, out) => { const m = new THREE.Mesh(new THREE.BoxGeometry(w * h, tall * h, 0.008 * h), new THREE.MeshStandardMaterial({ color: colour, roughness: 0.35, metalness: 0.5 })); m.position.set(0, 0, round[0] + out * h); g.add(m); };
      buckle(0.056, 0.04, 0xd9a520, 0.002); buckle(0.032, 0.02, 0x3a2416, 0.004);
      scene.add(g); scene.updateMatrixWorld(true); waist.attach(g);
      const up = waist.getWorldQuaternion(new THREE.Quaternion()), size = waist.getWorldScale(new THREE.Vector3()).y || 1;
      return { g, y, width: 0.17 * h, p: g.position.clone(), q: g.quaternion.clone(), up, size, waist, rest: waist.getWorldPosition(new THREE.Vector3()).y };
    };
    const makeCollar = () => {
      const chest = joints.neck || joints.head; if (!chest) return null;
      const h = ext.y, n = chest.getWorldPosition(new THREE.Vector3()), all = restWorld(), worn = clothes.map((m, i) => ({ m, pts: all[i] })).filter((x) => !/body|hair|brow|lash|eye|teeth|tongue/i.test(x.m.name));
      const sides = [];
      for (const [side, sx] of [["l", -1], ["r", 1]]) {
        const at = new THREE.Vector3(n.x + sx * 0.04 * h, n.y - 0.045 * h, -Infinity);
        for (const w of worn) for (const p of w.pts) if (Math.hypot(p.x - at.x, p.y - at.y) < 0.028 * h && p.z > at.z) at.z = p.z;
        if (!Number.isFinite(at.z)) continue;
        const held = [];
        for (const w of worn) w.pts.forEach((p, i) => { const d = p.distanceTo(at) / (0.085 * h); if (d < 1) held.push({ m: w.m, i, w: (1 - d * d) ** 2 }); });
        const bone = joints.spine || chest;
        sides.push({ side, held, bone, local: bone.worldToLocal(at.clone()) });
      }
      const was = new Map(clothes.map((m) => [m, m.geometry.attributes.position.array.slice()]));
      return { sides, was, moved: false };
    };
    const dress = (wear) => {
      if (collar?.moved) { for (const [m, a] of collar.was) { m.geometry.attributes.position.array.set(a); m.geometry.attributes.position.needsUpdate = true; } collar.moved = false; }
      if (belt) belt.g.visible = false;
      if (!wear.belt && !wear.collar) return;
      scene.updateMatrixWorld(true);
      const h = ext.y;
      if (wear.belt && belt) {
        const lift = (side) => { const p = pinch(side); return p ? Math.max(-0.022 * h, Math.min(0.045 * h, (p.y - belt.y - (belt.waist.getWorldPosition(new THREE.Vector3()).y - belt.rest)) * 0.75)) : 0; };
        const l = lift("l"), r = lift("r"), down = belt.up.clone().invert();
        belt.g.position.copy(belt.p).add(new THREE.Vector3(0, (l + r) / 2, 0).applyQuaternion(down).divideScalar(belt.size));
        belt.g.quaternion.copy(down).multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 0, 1), Math.atan2(r - l, belt.width))).multiply(belt.up).multiply(belt.q);
        belt.g.visible = true;
      }
      if (wear.collar && collar) {
        const back = mover.getWorldQuaternion(new THREE.Quaternion()).invert();
        for (const s of collar.sides) {
          const p = pinch(s.side); if (!p) continue;
          const at = s.bone.localToWorld(s.local.clone()), pull = p.clone().sub(at), far = pull.length();
          const take = Math.max(0, Math.min(1, (0.16 * h - far) / (0.06 * h)));   // only a hand that has hold of it
          if (!take) continue;
          pull.setLength(Math.min(far, 0.075 * h) * take).applyQuaternion(back);
          for (const v of s.held) { const a = v.m.geometry.attributes.position, m = v.m.matrixWorld.elements, k = v.w / (Math.hypot(m[0], m[1], m[2]) || 1); a.setXYZ(v.i, a.getX(v.i) + pull.x * k, a.getY(v.i) + pull.y * k, a.getZ(v.i) + pull.z * k); a.needsUpdate = true; }
          collar.moved = true;
        }
      }
    };
    const ready = (part) => {   // made the first time a movement asks, from the model as it stands at rest
      if (part === "belt" ? belt !== null : collar !== null) return;
      backToRest();
      if (part === "belt") belt = makeBelt() || false; else collar = makeCollar() || false;
    };

    // (2026-12-04) a checked scarf (part "scarf"). A keys step whose deg says how it is worn from that key on: 1 round the neck,
    // ends hanging; 2 an end in each hand; 3 drawn across the face between the hands; 4 wound round the face and head, the ends
    // going back to the hands; 5 wound, the ends let fall.
    let scarf = null;
    const makeScarf = () => {
      const head = joints.head, neck = joints.neck || joints.head; if (!head) return null;
      const h = ext.y, H0 = head.getWorldPosition(new THREE.Vector3()), N0 = neck.getWorldPosition(new THREE.Vector3()), all = restWorld();
      const skin = all.filter((_, i) => !/hair|brow|lash|eye|teeth|tongue/i.test(clothes[i].name)).flat();
      const draw = document.createElement("canvas"); draw.width = draw.height = 64;
      const g2 = draw.getContext("2d"); g2.fillStyle = "#e9e4da"; g2.fillRect(0, 0, 64, 64); g2.fillStyle = "rgba(25,25,28,.85)";
      for (let i = 0; i < 64; i += 16) { g2.fillRect(i, 0, 6, 64); g2.fillRect(0, i, 64, 6); }
      const tex = new THREE.CanvasTexture(draw); tex.wrapS = tex.wrapT = THREE.RepeatWrapping; tex.colorSpace = THREE.SRGBColorSpace;
      const cloth = new THREE.MeshStandardMaterial({ map: tex, roughness: 0.95, side: THREE.DoubleSide });
      const strip = (rows, cols, at, uAcross, vDown) => {   // a sheet through the points at(row, col)
        const pos = [], uv = [], tris = [];
        for (let r = 0; r <= rows; r++) for (let c = 0; c <= cols; c++) { const p = at(r, c); pos.push(p.x, p.y, p.z); uv.push((c / cols) * uAcross, (r / rows) * vDown); }
        for (let r = 0; r < rows; r++) for (let c = 0; c < cols; c++) { const a = r * (cols + 1) + c, b = a + cols + 1; tris.push(a, b, a + 1, b, b + 1, a + 1); }
        const geo = new THREE.BufferGeometry(); geo.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3)); geo.setAttribute("uv", new THREE.Float32BufferAttribute(uv, 2)); geo.setIndex(tris); geo.computeVertexNormals();
        return geo;
      };
      // the wound part: rows from under the eyes to the neck, each to the outline of the face and head there
      const N = 40, rows = 6, top = H0.y + 0.004 * h, bottom = H0.y - 0.052 * h, cz = H0.z;
      const outline = (y) => { const rad = Array(N).fill(0); for (const p of skin) if (Math.abs(p.y - y) < 0.008 * h && Math.abs(p.x - H0.x) < 0.075 * h) { const a = Math.round((Math.atan2(p.x - H0.x, p.z - cz) / (2 * Math.PI) + 1) * N) % N; rad[a] = Math.max(rad[a], Math.hypot(p.x - H0.x, p.z - cz)); }
        const near = (i) => { for (let d = 0; d < N; d++) { const r = rad[(i + d) % N] || rad[(i - d + N) % N]; if (r) return r; } return 0.04 * h; };
        return rad.map((_, i) => Math.max(near(i), (near((i + N - 1) % N) + near((i + 1) % N)) / 2) + 0.007 * h); };
      const rings = Array.from({ length: rows + 1 }, (_, r) => outline(top + (bottom - top) * r / rows));
      const centre = new THREE.Vector3(H0.x, (top + bottom) / 2, cz);
      const wound = new THREE.Mesh(strip(rows, N, (r, c) => { const a = (c / N) * 2 * Math.PI, rad = rings[r][c % N]; return new THREE.Vector3(rad * Math.sin(a), top + (bottom - top) * r / rows - centre.y, rad * Math.cos(a)); }, 10, 1.4), cloth);
      wound.position.copy(centre); scene.add(wound); scene.updateMatrixWorld(true); head.attach(wound);
      const front = (x, y) => { let z = N0.z; for (const p of skin) if (Math.hypot(p.x - x, p.y - y) < 0.025 * h && p.z > z) z = p.z; return new THREE.Vector3(x, y, z + 0.012 * h); };
      const stick = (bone, p) => { const local = bone.worldToLocal(p.clone()); return () => bone.localToWorld(local.clone()); };
      const mid3 = rings[3], chest = joints.spine || neck;
      const at = {
        mouth: stick(head, new THREE.Vector3(H0.x, centre.y, cz + mid3[0] + 0.006 * h)),
        sideL: stick(head, new THREE.Vector3(H0.x - mid3[30] - 0.008 * h, centre.y, cz)), sideR: stick(head, new THREE.Vector3(H0.x + mid3[10] + 0.008 * h, centre.y, cz)),
        back: stick(head, new THREE.Vector3(H0.x, centre.y, cz - mid3[20] - 0.01 * h)),
        neckL: stick(neck, new THREE.Vector3(N0.x - 0.042 * h, N0.y - 0.004 * h, N0.z + 0.012 * h)), neckR: stick(neck, new THREE.Vector3(N0.x + 0.042 * h, N0.y - 0.004 * h, N0.z + 0.012 * h)),
        nape: stick(neck, new THREE.Vector3(N0.x, N0.y + 0.006 * h, N0.z - 0.045 * h)),
        endL: stick(chest, front(N0.x - 0.04 * h, N0.y - 0.17 * h)), endR: stick(chest, front(N0.x + 0.04 * h, N0.y - 0.17 * h)),
        foldL: stick(chest, front(N0.x - 0.045 * h, N0.y - 0.055 * h)), foldR: stick(chest, front(N0.x + 0.045 * h, N0.y - 0.055 * h)),
      };
      const bands = [0, 1].map(() => { const m = new THREE.Mesh(new THREE.BufferGeometry(), cloth); m.frustumCulled = false; scene.add(m); return m; });
      const lay = (m, points) => {   // a band of cloth through these points
        if (!points) { m.visible = false; return; }
        const curve = new THREE.CatmullRomCurve3(points, false, "centripetal"), S = 40, pts = curve.getPoints(S), wide = 0.034 * h;
        const geo = strip(1, S, (r, c) => { const d = curve.getTangent(c / S), side = new THREE.Vector3(0, 1, 0).sub(d.clone().multiplyScalar(d.y)); if (side.lengthSq() < 0.05) side.set(1, 0, 0); return pts[c].clone().add(side.normalize().multiplyScalar((r - 0.5) * wide)); }, Math.max(4, curve.getLength() / (0.035 * h)), 1);
        m.geometry.dispose(); m.geometry = geo; m.visible = true;
      };
      return { wound, bands, lay, at };
    };
    const wrap = (s) => {
      if (scarf) { scarf.wound.visible = false; for (const m of scarf.bands) m.visible = false; }
      if (!s || !scarf) return;
      const keys = [...s.st.keys].sort((a, b) => a.at - b.at), how = Math.round(Number(keys.filter((k) => k.at <= s.p + 1e-9).at(-1)?.deg) || 0);
      if (how < 1) return;
      scene.updateMatrixWorld(true);
      const at = scarf.at, p = (n) => at[n](), l = pinch("l") || p("endL"), r = pinch("r") || p("endR"), drop = (v) => v.clone().add(new THREE.Vector3(0, -0.07 * ext.y, 0));
      scarf.wound.visible = how >= 4;
      const hanging = [p("endL"), p("foldL"), p("neckL"), p("nape"), p("neckR"), p("foldR"), p("endR")];
      if (how === 1 || how === 5) scarf.lay(scarf.bands[0], hanging);
      else if (how === 2) scarf.lay(scarf.bands[0], [drop(l), l, p("neckL"), p("nape"), p("neckR"), r, drop(r)]);
      else if (how === 3) { scarf.lay(scarf.bands[0], [drop(l), l, p("mouth"), r, drop(r)]); scarf.lay(scarf.bands[1], [p("neckL"), p("nape"), p("neckR")]); }
      else { scarf.lay(scarf.bands[0], [p("sideL"), l, drop(l)]); scarf.lay(scarf.bands[1], [p("sideR"), r, drop(r)]); }
    };

    const pose = (t) => {
      for (const m of state.moves) if (m.part === "scarf" && scarf === null) { backToRest(); scarf = makeScarf() || false; }
      for (const m of state.moves) if (m.part === "belt" || m.part === "collar") ready(m.part);
      for (const b of bones) { const r = rest.get(b); b.quaternion.copy(r.q); b.position.copy(r.p); b.scale.copy(r.s); }
      root.position.set(0, 0, 0); root.rotation.set(0, 0, 0); root.scale.set(1, 1, 1);
      if (mixer) {
        const name = state.clip || gltf.animations[0].name, clip = clipsByName[name] || gltf.animations[0];
        mixer.stopAllAction();
        const act = mixer.clipAction(clip); act.play();
        mixer.setTime(clip.duration > 0 ? t % clip.duration : 0);
      }
      resetMorphs();
      if (cig) cig.visible = false;
      let burning = null;
      const wear = {};
      let scarfed = null;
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
        if (t < start || (st.end != null && t > Number(st.end))) continue;
        if (st.kind === "show") {   // a face position: held while it plays (once: for its duration)
          const from = start + (Number(st.delay) || 0), len = (Number(st.duration) || 1.5) / speed;
          if (t >= from && (!st.once || t < from + len)) setMorph(String(st.part).startsWith("f-") ? face.units[st.part] : face[SHOW[st.position]], 1);
          continue;
        }
        if ((st.grown || PS3D.GROWN.test(String(st.part))) && !grown) continue;
        if (st.otherwise && grown) continue;
        const k = KINDS[st.kind], keyed = st.kind === "keys" && Array.isArray(st.keys) && st.keys.length;
        if (!k && !keyed) continue;
        const dur = (keyed ? Number(st.duration) || 1.2 : Number(st.duration) || k(a, 0).dur) / speed;
        let p = (((t - start - (Number(st.delay) || 0)) / dur) - (Number(st.phase) || 0));
        p = (st.once || st.hold) && p >= 1 ? 1 : p - Math.floor(p);   // (hold: a turn to an angle that stays)
        const v = keyed ? { deg: keyAt(st.keys, p, "deg", st.hold) * a, swing: keyAt(st.keys, p, "swing", st.hold) * a, twist: keyAt(st.keys, p, "twist", st.hold) * a, across: keyAt(st.keys, p, "x") * a, up: -keyAt(st.keys, p, "y") * Number(st.amount ?? 1) } : k(a, p);   // (#34: x mirrored and scaled, y scaled, as drawn)
        const part = String(st.part || "");
        if (part === "belt" || part === "collar") { if ((v.deg || 0) >= 0.5) wear[part] = true; continue; }
        if (part === "scarf") { if (keyed) scarfed = { st, p }; continue; }
        if (part === "cigarette") { if (keyed) burning = { st, p, dur, begin: start + (Number(st.delay) || 0) }; continue; }
        if (part.startsWith("f-")) { setMorph(face.units[part], keyed ? Math.abs(v.deg || 0) / 100 : Math.min(1, Math.abs(a)) * Math.sin(p * Math.PI)); continue; }   // a face shape: how much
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
        else if (part === "mouth" || part === "mouth-open") setMorph(face.mouth, Math.abs(v.deg || v.scale - 1 || 0) / 10);
      }
      soften(push, X, Z);
      // talking: the mouth opens and shuts while a word is said (a seeded rhythm, about 7 openings a second)
      for (const w of state.said) if (t >= w.start && t <= w.end) {
        const n = Math.floor((t - w.start) * 7), f = ((t - w.start) * 7) % 1;
        setMorph(face.mouth, (0.25 + 0.75 * hash(n + Math.round(w.start * 100))) * Math.sin(f * Math.PI));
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
      dress(wear);
      wrap(scarfed);
      if (burning) smoke(t, burning);
    };
    // How much smaller it must be drawn so that, turned or looked at from higher by hand, it still fits its frame.
    const fitsFrame = (lift) => {
      if (!lift && !byHand) return 1;
      const turned = new THREE.Quaternion().setFromEuler(new THREE.Euler(view.tilt * Math.PI / 180, (view.turn + byHand) * Math.PI / 180, 0, "XYZ"));
      const back = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(1, 0, 0), lift);
      let x = 0, y = 0;
      for (let i = 0; i < 8; i++) {   // the corners of the model's box, as the camera sees them
        const p = new THREE.Vector3((i & 1 ? 0.5 : -0.5) * ext.x, (i & 2 ? 0.5 : -0.5) * ext.y, (i & 4 ? 0.5 : -0.5) * ext.z).applyQuaternion(turned).applyQuaternion(back);
        x = Math.max(x, Math.abs(p.x)); y = Math.max(y, Math.abs(p.y));
      }
      return Math.min(1, fr.w / 2 / (x || 1e-6), fr.h / 2 / (y || 1e-6));
    };
    // The camera for a zoom and a pan, looking from `lift` degrees above the model's middle (minus: from below). The model stays
    // upright, so movements look the same from any height.
    const aim = (z, panX, panY, lift) => {
      const a = Math.max(-90, Math.min(90, lift)) * Math.PI / 180;
      const x = fr.cx + panX * fr.h, y = fr.cy + (z - 1) / z * fr.h * 0.47 + panY * fr.h;   // zoomed in: towards the head, moved by hand
      const q = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(1, 0, 0), -a);
      cam.position.set(x - mid.x, y - mid.y, camZ - mid.z).applyQuaternion(q).add(mid); cam.quaternion.copy(q);
      cam.zoom = z * fitsFrame(a); cam.updateProjectionMatrix();
    };
    const api = {
      info: { bones: bones.length, joints: [...Object.keys(joints), ...Object.keys(groups), ...Object.keys(chains), ...Object.keys(named)], units: Object.keys(face.units), clips: gltf.animations.map((c) => ({ name: c.name, seconds: c.duration })), shapes: Object.keys(face).filter((k) => k !== "all" && k !== "units"), aspect: fr.aspect, height: ext.y, THREE },
      joints, root, scene, camera: cam, renderer, canvas,
      set(o) { Object.assign(state, o); thrown.clear(); },
      setView(v) { return reframe(v); },   // another angle: its new proportions
      seek(t) { fit(); pose(Number(t) || 0); aim(Number(state.zoom) || 1, Number(state.panX) || 0, Number(state.panY) || 0, Number(state.lift) || 0); renderer.render(scene, cam); },   // (panX/panY, yaw, lift: PS3D.orbit)
      /** A PNG of it at time t (a poster), w pixels wide at the model's own proportions. */
      poster(w = 512, t = 0) {
        const h = Math.round(w / fr.aspect);
        const was = size.slice(); renderer.setSize(w, h, false); const yaw = state.yaw; state.yaw = 0; pose(t); state.yaw = yaw; frame({ x: 0, top: 0, bottom: 0 }); aim(1, 0, 0, 0); renderer.render(scene, cam);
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

  // ---- turning it by hand: drag across to turn it, up or down to see it from above or below, Shift-drag (or right-drag) to ----
  // move it anywhere, scroll to come closer, double-click to face the front again; or set the two angles with the sliders.
  // (2026-12-08, Ayan: "also allow to drag and reposition ... so that when we zoom in, we can see the body part we want to".
  // 2026-12-10: "we can only rotate along the middle axis, unable to see the top views - add that", and set both angles.)
  /** el: what is dragged. view: {yaw, lift, zoom, panX, panY} (kept by the caller, so it lasts when the model is made again;
   *  yaw: turned, degrees; lift: seen from above (minus: below); panX/panY: how far the camera moved, in the model's heights).
   *  changed(): draw. The two sliders go after el, or after opts.after (when el sits in a frame that would cut them off), or into
   *  opts.bar; opts.bar false: none. A ? in el's corner says how to turn and move it. Returns a function that shows the
   *  view's angles on the sliders again, for a caller that changes them itself. */
  PS3D.PAN_MAX = { x: 0.3, y: 0.5 };   // in the model's heights: far enough to bring its feet, head or a hand to the middle, never off the view
  const wrap = (d) => ((d + 180) % 360 + 360) % 360 - 180;
  PS3D.orbit = (el, view, changed = () => {}, opts = {}) => {
    view.yaw ||= 0; view.lift ||= 0; view.zoom ||= 1; view.panX ||= 0; view.panY ||= 0;
    el.style.cursor = "grab"; el.style.touchAction = "none"; el.style.pointerEvents = "auto";
    const clamp = (v, k = "y") => Math.max(-PS3D.PAN_MAX[k], Math.min(PS3D.PAN_MAX[k], v));
    const high = (v) => Math.max(-90, Math.min(90, v));
    const anchor = opts.after || el;
    anchor._psBar?.remove();
    el.querySelector(":scope > .ps3d-help")?.remove();
    if (typeof help === "function") {   // (the studio's own ? button)
      if (getComputedStyle(el).position === "static") el.style.position = "relative";
      el.insertAdjacentHTML("beforeend", help(PS3D.ORBIT_HELP));
      el.lastElementChild.classList.add("ps3d-help");
    }
    let bar = null;
    const sync = () => { for (const i of bar?.querySelectorAll("input") || []) { const v = Math.round(i.dataset.k === "yaw" ? wrap(view.yaw) : view.lift); i.value = v; i.nextElementSibling.textContent = `${v}°`; } };
    const draw = () => { sync(); changed(); };
    if (opts.bar !== false) {
      bar = anchor._psBar = document.createElement("div");
      bar.className = "ps3d-angles";
      bar.innerHTML = [["yaw", "Horizontal", 180], ["lift", "Vertical", 90]].map(([k, l, m]) => `<label>${l}<input type="range" data-k="${k}" min="${-m}" max="${m}" step="1" aria-label="View angle, ${l.toLowerCase()}"><output></output></label>`).join("");
      bar.oninput = (e) => { e.stopPropagation(); view[e.target.dataset.k] = Number(e.target.value); draw(); };   // looking round isn't an edit
      bar.onchange = (e) => e.stopPropagation();
      if (opts.bar) opts.bar.append(bar); else anchor.after(bar);
      sync();
    }
    let from = null;
    el.onpointerdown = (e) => {
      if (e.target.closest?.(".ps3d-help")) return;   // the ? is clicked, not dragged
      from = { x: e.clientX, y: e.clientY, yaw: view.yaw, lift: view.lift, panX: view.panX, panY: view.panY, free: e.shiftKey || e.button === 2 || e.button === 1, moved: false };
      el.setPointerCapture(e.pointerId); el.style.cursor = from.free ? "move" : "grabbing"; e.preventDefault();
    };
    el.onpointermove = (e) => {
      if (!from) return;
      const dx = e.clientX - from.x, dy = e.clientY - from.y, per = 1 / Math.max(60, el.clientHeight || 300) / (view.zoom || 1);   // the model's heights a pixel is
      if (from.free) { view.panX = clamp(from.panX - dx * per, "x"); view.panY = clamp(from.panY + dy * per); draw(); return; }
      if (!from.moved && Math.hypot(dx, dy) <= 4) return;   // a click isn't a turn
      from.moved = true;
      view.yaw = from.yaw + dx * 0.9; view.lift = high(from.lift + dy * 0.6);
      draw();
    };
    el.onpointerup = el.onpointercancel = () => { from = null; el.style.cursor = "grab"; };
    el.oncontextmenu = (e) => e.preventDefault();   // right-drag moves it
    // Two fingers on a trackpad move it, a pinch comes closer (Chrome sends it as a wheel with Ctrl, Safari as a gesture), and so
    // does a mouse's wheel (which turns in whole notches of 120).
    const zoomTo = (z) => { view.zoom = Math.max(1, Math.min(3.5, z)); draw(); };
    el.onwheel = (e) => {
      e.preventDefault();
      if (e.ctrlKey) return zoomTo(view.zoom * Math.exp(-e.deltaY * 0.01));
      if (!e.deltaX && e.wheelDeltaY && Math.abs(e.wheelDeltaY) % 120 === 0) return zoomTo(view.zoom * (e.deltaY < 0 ? 1.1 : 1 / 1.1));
      const per = 1 / Math.max(60, el.clientHeight || 300) / (view.zoom || 1);
      view.panX = clamp(view.panX + e.deltaX * per, "x"); view.panY = clamp(view.panY - e.deltaY * per);
      draw();
    };
    let pinch = 1;
    el.ongesturestart = (e) => { e.preventDefault(); pinch = view.zoom; };
    el.ongesturechange = (e) => { e.preventDefault(); zoomTo(pinch * e.scale); };
    el.ondblclick = (e) => {
      if (e.target.closest?.(".ps3d-help")) return; view.yaw = 0; view.lift = 0; view.zoom = 1; view.panX = 0; view.panY = 0; draw(); };
    return sync;
  };
  PS3D.ORBIT_HELP = "Rotate: drag with one finger (across turns it, up or down shows it from above or below). Move: swipe with two fingers, or hold Shift and drag with one. Zoom: pinch, or a mouse's scroll wheel. Double-click: as it was.";

  /** A box over a scene's poster that takes the poster's own look: how it is turned, filtered and animated. */
  const over = (img) => {
    const host = document.createElement("div");
    host.style.cssText = img.style.cssText;
    const placed = img.style.position === "absolute" && img.style.width;   // a thing's picture, placed so its drawing fills its box: the model goes exactly there
    Object.assign(host.style, { position: "absolute", ...(placed ? {} : { left: "0", top: "0", width: "100%", height: "100%" }), pointerEvents: "none", transformOrigin: img.style.transformOrigin || "50% 50%" });
    if (img.closest(".th")) host.style.filter = getComputedStyle(img).filter;
    img.after(host);
    return host;
  };

  // ---- previews in the studio's page: every <img data-ps3d="…glb"> gets a canvas over it ---------------------------------------
  const MOUNTED = new WeakMap();
  /** Put a live model over each picture of root that names one (data-ps3d = the .glb's address; data-ps3d-moves, data-ps3d-said = JSON). */
  PS3D.mountAll = async (root = document) => {
    for (const img of root.querySelectorAll("img[data-ps3d]")) {
      if (MOUNTED.has(img)) continue;
      const rec = { t0: performance.now() };
      MOUNTED.set(img, rec);
      try {
        if (getComputedStyle(img.parentElement).position === "static") img.parentElement.style.position = "relative";
        const host = over(img);
        const o = JSON.parse(img.dataset.ps3dOpts || "{}"), stage = await PS3D.stage(host, { buffer: img.dataset.ps3d, room: true, view: o.view });
        stage.set({ ...o, moves: JSON.parse(img.dataset.ps3dMoves || "[]"), said: JSON.parse(img.dataset.ps3dSaid || "[]") });
        rec.stage = stage; img.style.visibility = "hidden";
        const tick = () => { if (!img.isConnected) { stage.dispose(); return; } stage.seek((performance.now() - rec.t0) / 1000); requestAnimationFrame(tick); };
        requestAnimationFrame(tick);
      } catch (e) { MOUNTED.delete(img); console.warn("3D player:", e); }
    }
  };

  // ---- inside a scene that is being rendered: the studio's renderer drives it with hf-seek ------------------------------------
  /** Called from a scene's own script: sources and models are inside the page (base64). */
  PS3D.boot = (srcs64, models64) => {
    const dec = (b) => { const s = atob(b), u = new Uint8Array(s.length); for (let i = 0; i < s.length; i++) u[i] = s.charCodeAt(i); return u; };
    const open = async (b) => new Uint8Array(await new Response(new Blob([dec(b)]).stream().pipeThrough(new DecompressionStream("gzip"))).arrayBuffer());   // (squeezed, to fit the renderer)
    const txt = async (b) => new TextDecoder().decode(await open(b));
    const stages = [];
    const ready = (async () => {
      const srcs = { three: await txt(srcs64.three), gltf: await txt(srcs64.gltf), bgu: await txt(srcs64.bgu) };
      for (const img of document.querySelectorAll("img[data-ps3d]")) {
        const b64 = models64[img.dataset.ps3d];
        if (!b64) continue;
        const host = over(img);
        const o = JSON.parse(img.dataset.ps3dOpts || "{}"), u = await open(b64), stage = await PS3D.stage(host, { buffer: u.buffer, srcs, room: true, view: o.view });
        stage.set({ ...o, moves: JSON.parse(img.dataset.ps3dMoves || "[]"), said: JSON.parse(img.dataset.ps3dSaid || "[]") });
        img.style.visibility = "hidden"; stages.push(stage);
      }
    })();
    (window.__hf = window.__hf || {}).buildReady = window.__hf.buildReady || {};
    window.__hf.buildReady.ps3d = ready;
    let last = 0;
    window.addEventListener("hf-seek", (e) => { last = e.detail.time; for (const s of stages) s.seek(last); });
    ready.then(() => { for (const s of stages) s.seek(last); });
  };
})();
