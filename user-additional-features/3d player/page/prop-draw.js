// The 3D player's "Draw a prop" (2026-12-10, owner: draw from scratch): add basic shapes one at a time, move, resize, turn and colour
// them with a live preview, then save it as a 3D thing, or as a recipe that shows up under Build a prop with a Size slider.
// An engine (ADDONS["3d-player"].propEngines) that can do this offers fromShapes(shapes, name) → a recipe and save(recipe) → the
// kept recipe; holes: true when it can cut a shape out of the others. This file knows nothing of how an engine builds.
// A shape: {shape: box|cylinder|cone|ball|ring, x, y, z (its middle, metres; y is up), w, h, d (its size), rx, ry, rz (degrees),
// color: #rrggbb, finish: matte|shiny|metal|glow, hole, part (an optional name: shapes with the same name make one part that
// movements can turn), pivot (where that part turns around: "" its middle, or top|bottom|left|right: a hinge)}. Names start with p3d.

const P3D_SHAPES = { box: ["⬛", "Box", { w: 0.4, h: 0.4, d: 0.4 }], cylinder: ["🛢", "Cylinder", { w: 0.3, h: 0.6, d: 0.3 }], cone: ["🔺", "Cone", { w: 0.4, h: 0.5, d: 0.4 }],
  ball: ["⚪", "Ball", { w: 0.35, h: 0.35, d: 0.35 }], ring: ["⭕", "Ring", { w: 0.5, h: 0.5, d: 0.08 }] };
const P3D_FINISH = { matte: "Matte", shiny: "Shiny", metal: "Metal", glow: "Glowing" };
const P3D_COLORS = ["#b8862f", "#8a8f99", "#7a4a2b", "#b03a2e", "#2e5aa8", "#3d7a46", "#e8e2d0", "#2b2b30"];
const P3D_MAX = 30;
const P3D_PIVOTS = [["", "Its middle"], ["top", "Its top edge"], ["bottom", "Its bottom edge"], ["left", "Its left edge"], ["right", "Its right edge"]];
const P3D_RESERVED = /^(body|whole|belt|collar|scarf|cigarette|mouth|mouth-open|f-.*)$/;   // words movements already use for something else
/** A typed part name as movements write it: lower-case words joined by - ("Left Door" → "left-door"); "" when there's nothing usable. */
function p3dPartName(text) {
  const s = String(text || "").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^[-0-9]+|-+$/g, "").slice(0, 31);
  return !s ? "" : P3D_RESERVED.test(s) ? (s + "-part").slice(0, 31) : s;
}
const P3D_FIELDS = [["x", "Left / right", -1.5, 1.5], ["y", "Up / down", 0, 3], ["z", "Back / front", -1.5, 1.5], ["w", "Width", 0.02, 2], ["h", "Height", 0.02, 2], ["d", "Depth", 0.02, 2],
  ["rx", "Tip forward", -180, 180], ["ry", "Spin", -180, 180], ["rz", "Tip sideways", -180, 180]];

function p3PropDraw(opts = {}) {
  const engine = (ADDONS["3d-player"].propEngines || []).find((e) => (!opts.engine || e.id === opts.engine) && e.fromShapes);
  if (!engine) { toast(ADDON_ASK); return; }
  const shapes = [];
  let sel = -1, glb = null, stage = null, busy = 0, timer = 0;
  const view = {};
  modal(`<h2>✏️ Draw a prop <span class="muted" style="font-weight:400;font-size:14px">with ${esc(engine.label)}</span></h2>
    ${engine.credit ? `<div class="muted" style="font-size:12px;margin-bottom:6px">${esc(engine.credit)}</div>` : ""}
    <div class="row p3d-add" style="gap:6px;flex-wrap:wrap">${Object.entries(P3D_SHAPES).map(([k, [ic, t]]) => `<button type="button" class="ghost small" data-add="${k}">${ic} Add a ${t.toLowerCase()}</button>`).join("")}</div>
    <div class="row" style="gap:18px;flex-wrap:wrap;align-items:flex-start;margin-top:8px">
      <div style="flex:1;min-width:280px"><div class="p3d-list" role="list"></div><div class="p3d-edit"></div></div>
      <div style="flex:1;min-width:260px"><div class="p3q-view p3d-view" hidden></div><div class="muted p3d-state" style="font-size:12px;margin-top:6px"></div></div></div>
    <div class="row" style="gap:8px;margin-top:10px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="p3d-name" maxlength="40" style="width:100%" placeholder="e.g. Water pot"></label>
      <button type="button" class="ghost p3d-recipe" disabled data-tip="It appears under Build a prop, with a Size slider">📋 Save as a recipe to use again</button>
      <button type="button" class="p3d-go" disabled>💾 Save as a 3D thing</button></div>`, () => true, { cls: "wide xwide" });
  const root = $("#modal-body"), q = (c) => root.querySelector(c);
  const dispose = () => { stage?.dispose(); stage = null; };
  const watch = new MutationObserver(() => { if (!root.isConnected) { dispose(); watch.disconnect(); } }); watch.observe(document.body, { childList: true, subtree: true });
  const say = (t) => { q(".p3d-state").textContent = t; };
  const enable = (on) => { q(".p3d-go").disabled = !on; q(".p3d-recipe").disabled = !on; };
  const name = () => q(".p3d-name").value.trim();

  function list() {
    q(".p3d-list").innerHTML = shapes.map((s, i) => `<button type="button" role="listitem" class="ghost small p3d-item${i === sel ? " on" : ""}" data-i="${i}"><span class="p3d-dot" style="background:${esc(s.color)}"></span>${s.part ? esc(s.part) : `${P3D_SHAPES[s.shape][1]} ${i + 1}`}${s.hole ? " (cut out)" : ""}</button>`).join("");
    root.querySelectorAll(".p3d-item").forEach((b) => b.onclick = () => { sel = Number(b.dataset.i); list(); edit(); });
  }
  function edit() {
    const s = shapes[sel], box = q(".p3d-edit");
    if (!s) { box.innerHTML = `<div class="muted" style="font-size:13px;margin-top:8px">Add a shape above to start. Then move, resize and colour it here.</div>`; return; }
    box.innerHTML = `<label class="p3-row">Part name<input type="text" class="p3d-part" maxlength="31" value="${esc(s.part || "")}" placeholder="e.g. lid, handle (optional)"></label>
      <div class="muted" style="font-size:12px;margin:-2px 0 8px">A named part can be moved by a movement later. Shapes with the same name move together.</div>
      ${s.part ? `<label class="p3-row">Turns around<select class="p3d-pivot">${P3D_PIVOTS.map(([k, l]) => `<option value="${k}"${k === (s.pivot || "") ? " selected" : ""}>${l}</option>`).join("")}</select></label>
      <div class="muted" style="font-size:12px;margin:-2px 0 8px">An edge works like a hinge. A door: left edge, then use “twist” in the movement. A lid: left or right edge, then “turn”.</div>` : ""}
      ${P3D_FIELDS.map(([k, label, lo, hi]) => { const step = k[0] === "r" ? 5 : 0.01; return `<label class="p3-row">${label}<input type="range" data-k="${k}" min="${lo}" max="${hi}" step="${step}" value="${s[k]}"><input type="number" data-n="${k}" min="${lo}" max="${hi}" step="${step}" value="${s[k]}"></label>`; }).join("")}
      <label class="p3-row">Colour<input type="color" data-k="color" value="${esc(s.color)}"></label>
      <label class="p3-row">Finish<select data-k="finish">${Object.entries(P3D_FINISH).map(([k, l]) => `<option value="${k}"${k === s.finish ? " selected" : ""}>${l}</option>`).join("")}</select></label>
      ${engine.holes ? `<label class="check"><input type="checkbox" data-k="hole"${s.hole ? " checked" : ""}> Cut this shape out of the others (a hole, a window, a hollow)</label>` : ""}
      <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small p3d-copy">⧉ Duplicate</button><button type="button" class="ghost small p3d-del">🗑 Remove this shape</button></div>`;
    box.querySelectorAll("[data-k]").forEach((el) => el.oninput = el.onchange = () => {
      const k = el.dataset.k;
      s[k] = el.type === "checkbox" ? el.checked : el.type === "range" ? Number(el.value) : el.value;
      const n = box.querySelector(`[data-n="${k}"]`); if (n) n.value = el.value;
      if (k === "color" || k === "hole") list();
      MODAL.dirty = true; schedule();
    });
    box.querySelectorAll("[data-n]").forEach((el) => el.onchange = () => { const r = box.querySelector(`[data-k="${el.dataset.n}"]`); r.value = el.value; el.value = r.value; s[el.dataset.n] = Number(r.value); MODAL.dirty = true; schedule(); });
    box.querySelector(".p3d-part").onchange = (e) => {   // a shape joining a part takes where that part turns
      s.part = p3dPartName(e.target.value);
      s.pivot = s.part ? shapes.find((x) => x !== s && x.part === s.part)?.pivot ?? s.pivot ?? "" : "";
      MODAL.dirty = true; list(); edit(); schedule();
    };
    box.querySelector(".p3d-pivot")?.addEventListener("change", (e) => { for (const x of shapes) if (x.part === s.part) x.pivot = e.target.value; MODAL.dirty = true; schedule(); });
    box.querySelector(".p3d-copy").onclick = () => { if (shapes.length >= P3D_MAX) { toast(`A drawing holds ${P3D_MAX} shapes.`); return; } shapes.splice(sel + 1, 0, { ...s, x: Math.min(1.5, Math.round((s.x + 0.15) * 100) / 100) }); sel++; changed(); };
    box.querySelector(".p3d-del").onclick = () => { shapes.splice(sel, 1); sel = Math.min(sel, shapes.length - 1); changed(); };
  }
  const changed = () => { MODAL.dirty = true; list(); edit(); schedule(0); };
  const schedule = (ms = 200) => { clearTimeout(timer); timer = setTimeout(build, ms); };
  async function build() {
    const my = ++busy;
    enable(false);
    if (!shapes.some((s) => !s.hole)) { glb = null; dispose(); q(".p3d-view").hidden = true; q(".p3d-view")._psBar?.remove(); say(shapes.length ? "Add at least one shape that isn't cut out." : ""); return; }
    say("Making it…");
    try {
      const g = await engine.build(engine.fromShapes(shapes, name() || "Prop"), {});
      if (my !== busy || !root.isConnected) return;
      glb = g;
      dispose(); const host = q(".p3d-view"); host.hidden = false; host.innerHTML = "";
      stage = await PS3D.stage(host, { buffer: g, still: true });
      if (my !== busy || !root.isConnected) { dispose(); return; }
      PS3D.orbit(host, view, () => { stage?.set(view); stage?.seek(0); });
      stage.set(view); stage.seek(0);
      say(`✓ ${shapes.length} shape${shapes.length === 1 ? "" : "s"}. Drag the preview to turn it (? shows the rest).`);
      enable(true);
    } catch (e) { if (my === busy) { glb = null; say("✗ " + (e?.message || e)); } }
  }
  root.querySelectorAll("[data-add]").forEach((b) => b.onclick = () => {
    if (shapes.length >= P3D_MAX) { toast(`A drawing holds ${P3D_MAX} shapes.`); return; }
    const k = b.dataset.add, size = P3D_SHAPES[k][2];
    shapes.push({ shape: k, x: 0, y: Math.round(size.h * 50) / 100, z: 0, ...size, rx: 0, ry: 0, rz: 0, color: P3D_COLORS[shapes.length % P3D_COLORS.length], finish: "matte", hole: false, part: "", pivot: "" });
    sel = shapes.length - 1; changed();
  });
  const named = () => { if (name()) return true; toast("Give the prop a name first."); q(".p3d-name").focus(); return false; };
  q(".p3d-go").onclick = async (e) => {
    if (!named() || !glb) return;
    e.target.disabled = true;
    const im = await p3Import(new File([glb], name().replace(/[^\w -]+/g, "") + ".glb", { type: "model/gltf-binary" }), name());
    if (!im) { e.target.disabled = false; return; }
    toast(`“${name()}” is in Catalog → Images`);
    MODAL.dirty = false; dispose(); $("#modal").close(); refresh?.(true);
  };
  q(".p3d-recipe").onclick = async (e) => {
    if (!named() || !glb) return;
    e.target.disabled = true;
    try { await engine.save(engine.fromShapes(shapes, name())); toast(`“${name()}” is now under Build a prop → ${engine.label}`); MODAL.dirty = false; }
    catch (err) { showError("The recipe couldn't be saved: " + String(err?.message || err).slice(0, 200)); }
    e.target.disabled = false;
  };
  edit();
}

/** Keeps a recipe with an add-on's own recipes (its POST route); gives the kept recipe, or throws what the studio said. */
async function p3dSaveRecipe(route, recipe) {
  const r = await fetch(route, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ recipe }) });
  const d = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(d.error || `The studio said ${r.status}`);
  return d.recipe;
}
