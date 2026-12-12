// Page checks: nothing teleports (2026-12-11). Movements that start, end, overlap and come round away from rest are
// played on a drawn character, a drawn thing, a 3D character and a 3D prop; every 1/60 s the pose may only move a little.
import { base } from "./helpers.js";

const STEP = 1 / 60, MOST = 18;   // degrees in one step (the fastest movement here, and a blend, stay well under)
const keys = (part, duration, list, more = {}) => ({ part, kind: "keys", duration, keys: list.map(([at, deg]) => ({ at, deg })), ...more });
const apart = (a, b) => Math.abs(((a - b) % 360 + 540) % 360 - 180);
// the biggest one-step change of each track of samples: {name: [degrees, at what time]}
function jumps(samples) {
  const worst = {};
  for (let i = 1; i < samples.length; i++) for (const [k, v] of Object.entries(samples[i])) {
    if (k === "t") continue;
    const d = apart(v, samples[i - 1][k]);
    if (!worst[k] || d > worst[k][0]) worst[k] = [Math.round(d), Math.round(samples[i].t * 100) / 100];
  }
  return worst;
}
const tooBig = (worst) => Object.entries(worst).filter(([, [d]]) => d > MOST).map(([k, [d, t]]) => `${k} jumps ${d}° at ${t} s`);

// ---- drawn: the scene as it's rendered, seeked to each moment
const RIG = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 200">${["arm-l", "arm-r", "head", "leg-l", "leg-r", "tail"].map((p, i) => `<g id="ps-${p}"><rect x="${10 + i * 12}" y="40" width="8" height="40"/></g>`).join("")}</svg>`;
const DRAWN = [
  { steps: [keys("arm-l", 2, [[0, 90], [0.5, 120], [1, 90]])] },                               // starts away from rest
  { steps: [keys("arm-l", 1, [[0, 0], [0.5, 70], [1, 0]])], from: 2, to: 4 },                  // … and a second one over it
  { steps: [keys("arm-r", 1, [[0, -80], [0.5, -30], [1, -80]])], from: 1.5, to: 3.5 },         // starts and ends away from rest
  { steps: [keys("head", 1, [[0, 0], [1, 75]], { once: true })], from: 2.2, to: 2.2 },         // once, ending away from rest
  { steps: [keys("leg-l", 0.8, [[0, 0], [1, 60]])] },                                          // a loop whose ends differ
  { steps: [keys("leg-r", 2, [[0, 0], [0.5, 90], [1, 90]], { hold: true })], from: 1.2, to: 3 },   // held
];
function drawnSamples(D = 6) {
  const t = base(), pic = { url: "data:,", svg: RIG, tags: [], moves: { custom: DRAWN, moves: {} } };
  const thing = { url: "data:,t", svg: RIG, tags: [], moves: { moves: {} } };
  const settings = { ...t.settings, cast: { characters: [{ x: 50 }], things: { items: [{ x: 20, y: 30 }] } }, things: { ...(t.settings.things || {}), move: "sway", amount: 24 } };
  const { html } = sceneDoc({ ...t.slots, things: "things-corners" }, settings, { place: "", chars: [pic], things: [thing], text: "", narration: "" }, { duration: D });
  const host = document.createElement("div");
  host.style.cssText = "position:fixed;left:0;top:0;width:360px;height:640px;opacity:0";
  host.innerHTML = html;
  document.body.append(host);
  try {
    const anims = host.getAnimations({ subtree: true });
    anims.forEach((a) => a.pause());
    const angle = (el) => {   // rotate (the movements) and a transform's turn (the idle loops) together
      const c = getComputedStyle(el), r = parseFloat(c.rotate) || 0;
      const m = c.transform.startsWith("matrix(") ? c.transform.slice(7).split(",").map(Number) : [1, 0];
      return r + Math.atan2(m[1], m[0]) * 180 / Math.PI;
    };
    const watch = Object.fromEntries(["arm-l", "arm-r", "head", "leg-l", "leg-r"].map((p) => [p, host.querySelector(`.c0 .p-${p}`)]));
    const tail = host.querySelector(".t0 .p-tail"), sway = host.querySelector(".t0 .rig");
    const out = [];
    for (let n = 0; n * STEP < D - 0.01; n++) {
      const at = n * STEP;
      anims.forEach((a) => { a.currentTime = at * 1000; });
      out.push({ t: at, ...Object.fromEntries(Object.entries(watch).map(([k, el]) => [k, angle(el)])), "thing's tail": angle(tail), "thing's sway": angle(sway) });
    }
    return out;
  } finally { host.remove(); }
}

// how far across (%) a character on a looping path is, every 1/60 s, and which way it faces
function pathSamples(points, D = 6) {
  const t = base(), pic = { url: "data:,", svg: RIG, tags: [], moves: { moves: {} } };
  const settings = { ...t.settings, cast: { characters: [{ x: 50, path: { points, duration: 2, mode: "loop", face: true } }] } };
  const { html } = sceneDoc(t.slots, settings, { place: "", chars: [pic], things: [], text: "", narration: "" }, { duration: D });
  const host = document.createElement("div");
  host.style.cssText = "position:fixed;left:0;top:0;width:360px;height:640px;opacity:0";
  host.innerHTML = html;
  document.body.append(host);
  try {
    const anims = host.getAnimations({ subtree: true }), box = host.querySelector(".c0");
    anims.forEach((a) => a.pause());
    const out = [];
    for (let n = 0; n * STEP < D - 0.01; n++) {
      anims.forEach((a) => { a.currentTime = n * STEP * 1000; });
      out.push({ t: n * STEP, x: parseFloat(box.style.left && getComputedStyle(box).left) / box.offsetParent.clientWidth * 100, faces: parseFloat(getComputedStyle(box).scale) || 1 });
    }
    return out;
  } finally { host.remove(); }
}

// ---- 3D: a few bones (or a prop with a named part) as a .glb made here
function tinyGlb(nodes, joints) {
  const pos = new Float32Array([-0.3, 0, 0, 0.3, 0, 0, 0, 1.8, 0.1]);
  const json = { asset: { version: "2.0" }, scene: 0, scenes: [{ nodes: [0, nodes.length] }], nodes: [...nodes, { name: "skin", mesh: 0 }],
    ...(joints ? { skins: [{ joints }] } : {}),
    meshes: [{ primitives: [{ attributes: { POSITION: 0 } }] }],
    accessors: [{ bufferView: 0, componentType: 5126, count: 3, type: "VEC3", min: [-0.3, 0, 0], max: [0.3, 1.8, 0.1] }],
    bufferViews: [{ buffer: 0, byteOffset: 0, byteLength: 36 }], buffers: [{ byteLength: 36 }] };
  let text = JSON.stringify(json);
  while (text.length % 4) text += " ";
  const j = new TextEncoder().encode(text), all = new Uint8Array(12 + 8 + j.length + 8 + 36), v = new DataView(all.buffer);
  v.setUint32(0, 0x46546c67, true); v.setUint32(4, 2, true); v.setUint32(8, all.length, true);
  v.setUint32(12, j.length, true); v.setUint32(16, 0x4e4f534a, true); all.set(j, 20);
  v.setUint32(20 + j.length, 36, true); v.setUint32(24 + j.length, 0x004e4942, true); all.set(new Uint8Array(pos.buffer), 28 + j.length);
  return all.buffer;
}
const BONES = ["hips", "head", "upperarm01.L", "upperarm01.R", "upperleg01.L", "upperleg01.R", "lowerarm01.L"];
const body = () => tinyGlb(BONES.map((name, i) => i ? { name, translation: [0, 1, 0] } : { name, children: [1, 2, 3, 4, 5, 6] }), BONES.map((_, i) => i));
const prop = () => tinyGlb([{ name: "lid", mesh: 0, extras: { psPart: "lid" } }]);
const D3 = (a, b, c) => [   // a, b, c: the parts moved
  keys(a, 2, [[0, 90], [0.5, 120], [1, 90]], { start: 1 }),                       // starts away from rest
  keys(a, 1, [[0, 0], [0.5, 80], [1, 0]], { start: 2, end: 3.4 }),                // over it, and cut in the middle of a turn
  keys(b, 1, [[0, 0], [0.3, 70], [1, 0]], { start: 1, delay: 0.5, once: true }),  // waits, then once
  keys(b, 0.8, [[0, 0], [1, 60]], { start: 2.6, end: 4.9 }),                      // a loop whose ends differ
  keys(c, 1, [[0, 0], [0.5, 90], [1, 90]], { start: 1, end: 2, hold: true }),     // held
  { part: "whole", kind: "spin", duration: 1.5, start: 3, end: 4.9 },             // a spin stopped part way round
];
async function samples3d(glb, moves, parts) {
  const host = document.createElement("div");
  host.style.cssText = "position:fixed;left:-2000px;top:0;width:200px;height:300px";
  document.body.append(host);
  let stage = null;
  try {
    stage = await PS3D.stage(host, { buffer: glb });
    stage.set({ moves, idle: false, blink: false });
    const found = Object.fromEntries(Object.entries(parts).map(([k, find]) => [k, find(stage)]));
    const turned = (q) => 2 * Math.atan2(q.z, q.w) * 180 / Math.PI;   // about the z line (a key's deg)
    const read = (at) => {
      stage.seek(at);
      const q = stage.root.getWorldQuaternion(new stage.info.THREE.Quaternion());
      return { t: at, ...Object.fromEntries(Object.entries(found).map(([k, o]) => [k, turned(o.quaternion)])), "the whole": 2 * Math.atan2(q.y, q.w) * 180 / Math.PI };
    };
    const out = [];
    for (let n = 0; n * STEP < 6; n++) out.push(read(n * STEP));
    return { out, read };
  } finally { stage?.dispose(); host.remove(); }
}

export default async function (check) {
  await check("a drawn character and a drawn thing never jump when movements start, end, overlap or come round (2026-12-11)", () => {
    const s = drawnSamples(), bad = tooBig(jumps(s));
    const at = (t, k) => s.reduce((a, x) => Math.abs(x.t - t) < Math.abs(a.t - t) ? x : a)[k];
    // in the middle of a movement nothing is changed; a held one stays; two on one part add up
    const mid = at(2, "arm-r"), held = at(5.5, "leg-r");
    if (apart(mid, -30) > 1) bad.push(`arm-r half way through its movement is at ${mid}, not -30`);
    if (apart(held, 90) > 1) bad.push(`the held leg is at ${held}`);
    if (!s.some((x) => apart(x["arm-l"], 0) > 150)) bad.push("the two arm movements don't add up");
    return !bad.length || bad.join("; ");
  });

  await check("a path that goes over and over glides back to its start instead of jumping (2026-12-11)", () => {
    const s = pathSamples([{ x: 40, y: 0 }, { x: 55, y: 0 }, { x: 70, y: 0 }]);
    const far = s.slice(1).map((v, i) => Math.abs(v.x - s[i].x)), most = Math.max(...far), reach = Math.max(...s.map((v) => v.x));
    if (most > 2) return `it jumps ${most.toFixed(0)}% of the frame at ${s[far.indexOf(most) + 1].t.toFixed(2)} s`;
    if (reach < 69) return `it only gets to ${reach.toFixed(0)}%, not the last point`;
    return s.some((v) => v.faces < 0) || "it doesn't turn round to go back";
  });

  await check("a character in a short scene finishes coming in before it starts going out (2026-12-11)", () => {
    const t = base(), settings = { ...t.settings, cast: { characters: [{ x: 50, enter: { style: "from-left", duration: 0.8 }, exit: { style: "fall", at: 1, duration: 0.9 } }] } };
    const { html } = sceneDoc(t.slots, settings, { place: "", chars: [{ url: "data:,", svg: RIG, tags: [], moves: { moves: {} } }], things: [], text: "", narration: "" }, { duration: 2 });
    const [, long, at] = html.match(/-enc0 ([\d.]+)s .*? ([\d.]+)s 1 /) || [], out = html.match(/-exc0 [\d.]+s [^,;]*? ([\d.]+)s 1 /)?.[1];
    return out != null && Number(out) >= Number(long) + Number(at) - 0.001 || `in from ${at} s for ${long} s, out from ${out} s`;
  });

  await check("a 3D character and a 3D prop never jump when movements start, end, overlap or come round (2026-12-11)", async () => {
    if (!ADDONS["3d-player"]) return true;
    const bone = (n) => (stage) => stage.joints[n];
    const man = await samples3d(body(), D3("arm-l", "head", "leg-l"), { arm: bone("arm-l"), head: bone("head"), leg: bone("leg-l") });
    const lids = D3("lid", "lid", "lid").slice(0, 2).concat(D3("lid", "lid", "lid")[5]);
    const thing = await samples3d(prop(), lids, { lid: (stage) => stage.root.children.find((o) => o.children.some((c) => c.userData?.psPart === "lid")) });
    const bad = [...tooBig(jumps(man.out)).map((x) => "character: " + x), ...tooBig(jumps(thing.out)).map((x) => "prop: " + x)];
    return !bad.length || bad.join("; ");
  });

  await check("blending leaves a movement's own motion as it was (2026-12-11)", async () => {
    if (!ADDONS["3d-player"]) return true;
    const moves = [keys("arm-l", 2, [[0, 30], [0.5, 100], [1, 30]], { start: 1, end: 7 }), keys("head", 1, [[0, 0], [0.1, 60], [1, 0]], { start: 2, once: true }),
      keys("leg-l", 1, [[0, 0], [0.5, 90], [1, 90]], { start: 1, end: 2, hold: true })];
    const { out } = await samples3d(body(), moves, { arm: (s) => s.joints["arm-l"], head: (s) => s.joints.head, leg: (s) => s.joints["leg-l"] });
    const at = (t) => out[Math.round(t / STEP)];
    // the arm's top (-deg on a model), the quick start of a movement that begins at rest, the held leg long after its time
    const got = { top: Math.round(at(2).arm), later: Math.round(at(4).arm), quick: Math.round(at(2.1).head), held: Math.round(at(5).leg), over: Math.round(at(0.5).arm) };
    return JSON.stringify(got) === JSON.stringify({ top: -100, later: -100, quick: -60, held: -90, over: 0 }) || JSON.stringify(got);
  });
}
