// Movement maker, part 2: BoneDry (MIT, https://github.com/wrong-nebula/bonedry, npm "bonedry-3d" 0.2.0, GitHub commit
// 8a24102c8b73fbead8049dce04d2fbd9a69c8183, folder npm/) run in the page as WebAssembly, and the kinds of movement it makes
// with the sliders of each. The wasm is wasm/bonedry.wasm in this add-on's folder, unchanged. The calls into it follow BoneDry's own
// lib/runtime.mjs (the same exports: bonedry_session_new, bonedry_alloc, bonedry_call_json, …), written here for a page, not Node.
// A person never types a script: each kind's script is made from its sliders, every number clamped to the slider's range first.
// Names start with p3b.

const P3B_WASM = "/addons/movement-maker/wasm/bonedry.wasm";

/** The BoneDry engine from the wasm bytes (a page fetches them; a test reads the file). */
async function p3bEngine(bytes) {
  const { instance } = await WebAssembly.instantiate(bytes, {});
  const ex = instance.exports, sid = ex.bonedry_session_new(), enc = new TextEncoder(), dec = new TextDecoder("utf-8");
  const put = (b) => { const ptr = ex.bonedry_alloc(b.length); new Uint8Array(ex.memory.buffer, ptr, b.length).set(b); return { ptr, len: b.length }; };
  return {
    /** One JSON request in, {resp, artifacts: [{path, bytes}]} out. */
    call(req) {
      const r = put(enc.encode(JSON.stringify(req)));
      const n = ex.bonedry_call_json(sid, r.ptr, r.len);
      ex.bonedry_dealloc(r.ptr, r.len);
      const resp = JSON.parse(dec.decode(new Uint8Array(ex.memory.buffer, ex.bonedry_response_ptr(sid), n)));
      const artifacts = [];
      for (let i = 0; i < ex.bonedry_artifact_count(sid); i++) {
        const path = dec.decode(new Uint8Array(ex.memory.buffer, ex.bonedry_artifact_path_ptr(sid, i), ex.bonedry_artifact_path_len(sid, i)));
        const d = ex.bonedry_artifact_data_ptr(sid, i), l = ex.bonedry_artifact_data_len(sid, i);
        artifacts.push({ path, bytes: new Uint8Array(ex.memory.buffer.slice(d, d + l)) });
      }
      return { resp, artifacts };
    },
  };
}
let p3bLoading = null;
const p3bPageEngine = () => (p3bLoading ||= fetch(P3B_WASM).then((r) => { if (!r.ok) throw new Error("BoneDry's wasm file couldn't be loaded (" + r.status + ")"); return r.arrayBuffer(); }).then((b) => p3bEngine(b)).catch((e) => { p3bLoading = null; throw e; }));

// the directions BoneDry takes as a vector (its world is Z up, metres)
const P3B_DIRS = { forward: "(1,0,0)", back: "(-1,0,0)", left: "(0,1,0)", right: "(0,-1,0)" };
/** The kinds of movement: BoneDry's own operation and its parameters as sliders {key, label, min, max, step, def} or choices {key, label, options, def}.
 *  length: the slider for how long a one-shot lasts (cycles set their own length). once: plays once (else it loops). */
const P3B_TYPES = {
  walk: { label: "Walk", op: "walk_cycle", once: false, what: "A walk cycle with the stride and speed you set.",
    params: [{ key: "stride", label: "Stride (how long each step is)", min: 0.3, max: 1.4, step: 0.05, def: 0.9 }, { key: "speed", label: "Speed", min: 0.4, max: 2.5, step: 0.1, def: 1.2 }] },
  run: { label: "Run", op: "run_cycle", once: false, what: "A running stride, arms pumping.",
    params: [{ key: "speed", label: "Speed", min: 1.5, max: 6, step: 0.1, def: 3.2 }, { key: "stride", label: "Stride", min: 0.6, max: 2, step: 0.05, def: 1.25 }] },
  jump: { label: "Jump", op: "jump_arc", once: true, length: { min: 0.5, max: 2, def: 1 }, what: "Crouch, spring up and land. It plays in place: the character doesn't travel.",
    params: [{ key: "height", label: "Height (m)", min: 0.2, max: 1.2, step: 0.05, def: 0.65 }, { key: "forward", label: "Forward lean (m)", min: 0, max: 1.5, step: 0.05, def: 0.6 }] },
  dodge: { label: "Dodge roll", op: "dodge_roll", once: true, length: { min: 0.6, max: 2, def: 1 }, what: "A roll along the floor and up again. Tumbles roughly: look at it before using it.",
    params: [{ key: "distance", label: "Distance (m)", min: 0.5, max: 2.5, step: 0.05, def: 1.35 }, { key: "dir", label: "Direction", options: Object.keys(P3B_DIRS), def: "forward" }] },
  crouch: { label: "Crouch walk", op: "crouch_walk", once: false, what: "A low, careful walk: sneaking.",
    params: [{ key: "speed", label: "Speed", min: 0.4, max: 2, step: 0.1, def: 0.9 }] },
  sword: { label: "Sword swing", op: "swing_attack", once: true, length: { min: 0.5, max: 1.6, def: 0.9 }, what: "An arm winds back and swings through: for a held sword or a blow.",
    params: [{ key: "arm", label: "Arm", options: ["right", "left"], def: "right" }, { key: "radius", label: "Reach (m)", min: 0.1, max: 0.6, step: 0.02, def: 0.24 }] },
  hit: { label: "Hit reaction", op: "hit_react", once: true, length: { min: 0.5, max: 1.5, def: 0.8 }, what: "Knocked by a blow, then recovers.",
    params: [{ key: "strength", label: "Strength", min: 0.2, max: 2.5, step: 0.1, def: 1 }, { key: "dir", label: "From", options: Object.keys(P3B_DIRS), def: "back" }] },
  idle: { label: "Idle breathing", op: "idle_breathe", once: false, length: { min: 2, max: 6, def: 3 }, what: "A slow breath: standing and alive (gentle).",
    params: [{ key: "amp", label: "How much", min: 0.3, max: 3, step: 0.1, def: 1 }] },
};
const p3bNum = (v, min, max, def) => { const n = Number(v); return Number.isFinite(n) ? Math.max(min, Math.min(max, n)) : def; };
const p3bFix = (n) => String(Math.round(n * 1000) / 1000);

/** The BoneDry script of a kind with the values (missing or wrong ones take the default; numbers are held to the slider's range); throws for an unknown kind. */
function p3bScript(type, values = {}) {
  const t = P3B_TYPES[type];
  if (!t) throw new Error("Unknown kind of movement: " + String(type).slice(0, 30));
  const args = t.params.map((p) => {
    const v = values[p.key];
    if (p.options) { const o = p.options.includes(v) ? v : p.def; return `${p.key}=${p.key === "dir" ? P3B_DIRS[o] : `"${o}"`}`; }
    return `${p.key}=${p3bFix(p3bNum(v, p.min, p.max, p.def))}`;
  });
  if (type === "sword") args.push("damage=30");
  const len = t.length ? p3bNum(values.length, t.length.min, t.length.max, t.length.def) : 1;
  return `rig = biped_rig("hero", res=16, mode="cor")\nclip = rig | animate(name="${type}", duration=${p3bFix(len)}, fps=30, loop=${t.once ? "false" : "true"}) | ${t.op}(${args.join(", ")})`;
}

/** The movement as a .glb (an ArrayBuffer) made by BoneDry from the sliders' values; engine: from p3bEngine (the page's own when left out). */
async function p3bMake(type, values, engine) {
  const eng = engine || (await p3bPageEngine());
  const { resp, artifacts } = eng.call({ cmd: "eval", code: p3bScript(type, values), strict: true, out: ["clip.glb"] });
  if (!resp.ok) throw new Error("BoneDry couldn't make that: " + String(resp.error || "unknown error").slice(0, 160));
  const a = artifacts.find((x) => x.path.endsWith(".glb"));
  if (!a) throw new Error("BoneDry made no clip.");
  return a.bytes.buffer.slice(a.bytes.byteOffset, a.bytes.byteOffset + a.bytes.byteLength);
}
