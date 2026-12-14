// 🎞 Make an SVG movement (2026-12-11, owner: "like Make a 3D movement, a Make an SVG movement option"): a movement for a
// drawn, rigged character, made three ways from the Make an SVG menu: from a skeleton with sliders, from ready poses in
// order, or from a movement file (.json). It's saved with the studio's own movements route (POST /movements, rigged-2d),
// which checks every step; these pop-ups only build the steps. Its helpers below are pure, so the page checks use them.

const SVG_MOVE_JOINTS = [   // the drawn skeleton's parts a movement can turn: [id, what it is, the key field, limits]
  ["arm-l", "Arm, left", "deg", [-120, 120]], ["forearm-l", "Forearm, left (elbow)", "deg", [-150, 150]],
  ["arm-r", "Arm, right", "deg", [-120, 120]], ["forearm-r", "Forearm, right (elbow)", "deg", [-150, 150]],
  ["leg-l", "Leg, left", "deg", [-90, 90]], ["shin-l", "Shin, left (knee)", "deg", [-90, 90]],
  ["leg-r", "Leg, right", "deg", [-90, 90]], ["shin-r", "Shin, right (knee)", "deg", [-90, 90]],
  ["head", "Head", "deg", [-30, 30]], ["whole-x", "Whole picture: sideways", "x", [-30, 30]], ["whole-y", "Whole picture: up and down", "y", [-30, 30]]];
const SVG_MOVE_WHEN = [["always", "Always"], ["talking", "While it talks"], ["still", "When it's still"]];

// Skeleton rows → steps. rows: [{part, field, start, middle, end}] for the parts switched on; a loop ends where it started.
function svgSkeletonSteps(rows, seconds, loop) {
  return rows.map((r) => ({ part: r.part, kind: "keys", duration: seconds, keys: [
    { at: 0, [r.field]: r.start }, { at: 0.5, [r.field]: r.middle }, { at: 1, [r.field]: loop ? r.start : r.end }] }));
}
// Poses → steps. poses: [{at, joints}] in order, at rising from 0 to 1; each part gets a key per pose (0 where a pose
// doesn't set it), with the fields the poses set for it (deg, x, y only).
function svgPoseSteps(poses, seconds) {
  const parts = new Map();
  poses.forEach((p) => (p.joints || []).forEach((j) => {
    const set = parts.get(j.part) || new Set();
    ["deg", "x", "y"].forEach((f) => { if (typeof j[f] === "number") set.add(f); });
    parts.set(j.part, set);
  }));
  return [...parts].map(([part, fields]) => ({ part, kind: "keys", duration: seconds, keys: poses.map((p) => {
    const j = (p.joints || []).find((x) => x.part === part) || {};
    const k = { at: p.at };
    fields.forEach((f) => { k[f] = typeof j[f] === "number" ? j[f] : 0; });
    return k;
  }) }));
}
// Evenly spread times for n poses in order: 0 … 1.
const svgPoseTimes = (n) => Array.from({ length: n }, (_, i) => (n <= 1 ? 0 : +(i / (n - 1)).toFixed(4)));

// Saves a built movement with the studio's own route, and puts it in the page's list. Returns false when it didn't save.
async function saveSvgMovement(body) {
  const d = await call("POST", "movements", { ...body, type: "rigged-2d" }).catch(() => null);
  if (!d) return false;
  S.movements = [d, ...(S.movements || []).filter((m) => m.id !== d.id)];
  toast(`Saved “${d.name}”`);
  return true;
}
const svgWhenSelect = () => `<select name="when">${SVG_MOVE_WHEN.map(([k, l]) => `<option value="${k}">${l}</option>`).join("")}</select>`;

// Build from skeleton: the parts that move, each with start, middle and end (sliders), the length, and whether it loops.
function svgSkeletonMoveDialog() {
  const row = ([id, label, field, [lo, hi]]) => `<div class="row svgm-row" data-part="${id}" style="gap:6px;align-items:center;flex-wrap:wrap">
      <label class="check" style="margin:0;min-width:200px"><input type="checkbox" class="svgm-on"> ${esc(label)}</label>
      ${["start", "middle", "end"].map((k) => `<input type="number" class="svgm-${k}" min="${lo}" max="${hi}" step="1" value="0" style="width:72px" data-tip="${k} (${field === "deg" ? "degrees" : "% of the picture"}, ${lo} to ${hi})">`).join("")}</div>`;
  modal(`<h2>🦴 Build a movement from a skeleton</h2>
    <div class="bk-ed"><div>
      <label>Name</label><input name="name" maxlength="80" required placeholder="e.g. Sword cut, slow wave">
      <label>Tags <span class="muted" style="font-weight:400">(type any tag and press Enter)</span></label>${tagEditor("tags", "movement, drawn")}
      <div class="row" style="gap:12px;flex-wrap:wrap;align-items:flex-end"><div><label>When</label>${svgWhenSelect()}</div>
        <div><label>Length (seconds)</label><input type="number" name="seconds" min="0.1" max="20" step="0.1" value="1.2" style="width:90px"></div>
        <label class="check" style="margin:0"><input type="checkbox" name="loop" checked> Loops (the end is the start)</label></div>
      <label>Parts that move: the three positions of each, start, middle and end</label>
      <div class="svgm-rows">${SVG_MOVE_JOINTS.map(row).join("")}</div>
    </div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save movement</button></div>`,
  async () => {
    const root = $("#modal-body"), name = String($("[name=name]", root).value || "").trim();
    if (!name) { toast("Give the movement a name."); return false; }
    const seconds = Number($("[name=seconds]", root).value), loop = $("[name=loop]", root).checked;
    if (!(seconds >= 0.1 && seconds <= 20)) { toast("The length is 0.1 to 20 seconds."); return false; }
    const rows = [];
    for (const r of $$(".svgm-row", root)) {
      if (!$(".svgm-on", r).checked) continue;
      const def = SVG_MOVE_JOINTS.find(([id]) => id === r.dataset.part), [, , field, [lo, hi]] = def;
      const v = ["start", "middle", "end"].map((k) => Number($(`.svgm-${k}`, r).value));
      if (v.some((x) => !Number.isFinite(x) || x < lo || x > hi)) { toast(`${def[1]}: its positions are ${lo} to ${hi}.`); return false; }
      const part = r.dataset.part.startsWith("whole") ? "whole" : r.dataset.part;
      rows.push({ part, field, start: v[0], middle: v[1], end: v[2] });
    }
    if (!rows.length) { toast("Switch on at least one part that moves."); return false; }
    return saveSvgMovement({ name, tags: $("[name=tags]", root)?.value || "movement, drawn", when: $("[name=when]", root).value, steps: svgSkeletonSteps(rows, seconds, loop), description: "Built from a skeleton with sliders." });
  }, { cls: "wide" });
  const root = $("#modal-body");
  wireTagEditors(root);
  $$(".svgm-row", root).forEach((r) => {   // a loop: the end follows the start
    const end = $(".svgm-end", r), start = $(".svgm-start", r), loopBox = $("[name=loop]", root);
    const sync = () => { if (loopBox.checked) { end.value = start.value; end.disabled = true; } else end.disabled = false; };
    start.addEventListener("input", sync); loopBox.addEventListener("change", sync); sync();
  });
}

// From poses: the ready poses (Catalog → Templates → Poses, and your own) in order; the movement goes from one to the next.
function svgPoseMoveDialog() {
  let poses = [], picks = [];
  const sequence = () => picks.length
    ? picks.map((id, i) => { const p = poses.find((x) => x.id === id); return `<span class="svgm-pick"><b>${i + 1}.</b> ${esc(p?.name || id)} <button type="button" class="ghost small svgm-rm" data-i="${i}" aria-label="Remove">×</button></span>`; }).join(" → ")
    : `<span class="muted">Click poses below, in the order they should happen.</span>`;
  const draw = () => {
    const root = $("#modal-body");
    $(".svgm-seq", root).innerHTML = sequence();
    $$(".svgm-rm", root).forEach((b) => b.onclick = () => { picks.splice(Number(b.dataset.i), 1); draw(); });
    $(".svgm-count", root).textContent = picks.length < 2 ? "Pick at least two poses." : `${picks.length} poses, evenly spread over the length.`;
  };
  modal(`<h2>🧍 Make a movement from poses</h2>
    <div class="bk-ed"><div>
      <label>Name</label><input name="name" maxlength="80" required placeholder="e.g. Raise and lower the sword">
      <label>Tags <span class="muted" style="font-weight:400">(type any tag and press Enter)</span></label>${tagEditor("tags", "movement, drawn, from poses")}
      <div class="row" style="gap:12px;flex-wrap:wrap;align-items:flex-end"><div><label>When</label>${svgWhenSelect()}</div>
        <div><label>Length (seconds)</label><input type="number" name="seconds" min="0.1" max="20" step="0.1" value="1.5" style="width:90px"></div></div>
      <label>Order of poses</label><div class="svgm-seq" style="margin:4px 0 6px"></div><div class="muted svgm-count" style="font-size:12px"></div>
      <label>Poses to pick from</label><div class="svgm-pool" style="display:flex;flex-wrap:wrap;gap:6px"><span class="muted">Loading the poses…</span></div>
    </div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save movement</button></div>`,
  async () => {
    const root = $("#modal-body"), name = String($("[name=name]", root).value || "").trim();
    if (!name) { toast("Give the movement a name."); return false; }
    if (picks.length < 2) { toast("Pick at least two poses."); return false; }
    const seconds = Number($("[name=seconds]", root).value);
    if (!(seconds >= 0.1 && seconds <= 20)) { toast("The length is 0.1 to 20 seconds."); return false; }
    const times = svgPoseTimes(picks.length);
    const steps = svgPoseSteps(picks.map((id, i) => ({ at: times[i], joints: poses.find((x) => x.id === id)?.joints || [] })), seconds);
    return saveSvgMovement({ name, tags: $("[name=tags]", root)?.value || "movement, drawn", when: $("[name=when]", root).value, steps, description: `From the poses ${picks.map((id) => poses.find((x) => x.id === id)?.name || id).join(", then ")}.` });
  }, { cls: "wide" });
  const root = $("#modal-body");
  wireTagEditors(root);
  (async () => {
    poses = S.poses || (await call("GET", "poses").catch(() => [])) || [];
    $(".svgm-pool", root).innerHTML = poses.length ? poses.map((p) => `<button type="button" class="ghost small svgm-pose" data-id="${esc(p.id)}" data-tip="${esc(p.description || "")}">${esc(p.name)}</button>`).join("") : `<span class="muted">No poses yet.</span>`;
    $$(".svgm-pose", root).forEach((b) => b.onclick = () => { picks.push(b.dataset.id); draw(); });
    draw();
  })();
}

// Import a movement file: a .json with a name and its steps (what's inside is checked by the studio when it saves).
function svgImportMoveDialog() {
  let file = null;
  modal(`<h2>⬆ Import a movement file</h2>
    <div class="bk-ed"><div>
      <label>Movement file (.json)</label><input type="file" name="file" accept=".json,application/json">
      <div class="muted" style="font-size:12px;margin:6px 0">A movement file is JSON, for example: <code>{"name": "Wave hello", "description": "…", "tags": ["wave"], "when": "always", "steps": [{"part": "arm-r", "kind": "keys", "duration": 1.4, "keys": [{"at": 0, "deg": 0}, {"at": 0.5, "deg": -120}, {"at": 1, "deg": 0}]}]}</code>. The studio checks every step when it saves.</div>
      <div class="svgm-preview muted" style="font-size:12px">Choose a file to see what it holds.</div>
    </div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Import movement</button></div>`,
  async () => {
    if (!file) { toast("Choose a movement file first."); return false; }
    let body;
    try { body = JSON.parse(await file.text()); } catch { toast("That file isn't JSON."); return false; }
    if (!body || typeof body !== "object" || !Array.isArray(body.steps) || !String(body.name || "").trim()) { toast("A movement file needs a name and a list of steps."); return false; }
    return saveSvgMovement({ name: String(body.name).trim(), description: body.description || "", tags: Array.isArray(body.tags) ? body.tags : [], when: body.when || "always", steps: body.steps });
  }, { cls: "wide" });
  const root = $("#modal-body"), input = $("[name=file]", root);
  input.addEventListener("change", async () => {
    file = input.files?.[0] || null;
    if (!file) return;
    let parts = "";
    try { const b = JSON.parse(await file.text()); parts = (b.steps || []).map((s) => s.part).filter(Boolean).join(", "); $(".svgm-preview", root).textContent = `${b.name || "(no name)"}: ${(b.steps || []).length} step(s) on ${parts || "no parts"}.`; }
    catch { $(".svgm-preview", root).textContent = "That file isn't JSON."; }
  });
}
