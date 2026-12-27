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
const svgWhenSelect = (cur = "always") => `<select name="when" aria-label="When it plays">${optionList(SVG_MOVE_WHEN, cur)}</select>`;
// ---- (2026-12-26, owner: the look of these windows "can still be improved") the same three parts in each: what the movement is made of on the
// left, a character doing it on the right as you change it, and its name, tags and Save in the Details section at the bottom.
const svgMoveSide = `<div class="sg-side"><div class="tp-stage sg-stage" aria-label="A character doing the movement"></div><div class="muted sg-say" style="font-size:var(--size-small);text-align:center"></div></div>`;
const SVG_MOVE_TAGS = ["2d", "movement", "drawn"];   // always given, and shown in Details (2026-12-27)
const svgMoveDetails = (own = [], save = "Save movement") => detailsBoard({ name: "", namePlaceholder: "e.g. Slow wave", tags: "", own: [...SVG_MOVE_TAGS, ...own], about: "", aboutHint: "what it does (optional)", note: "Saved with your movements (Catalog → Movements): any drawn character with these parts can do it.",
  buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">${save}</button>` });
// Plays get()'s steps ([] = standing still, with say under it) on a jointed sample character, a moment after the last change
function svgMovePreview(root, get) {
  const stage = $(".sg-stage", root), note = $(".sg-say", root), svg = characterSvg({ jointed: true, elbow: 4, knee: 2 });
  let timer = 0;
  const play = () => {
    if (!stage.isConnected || !$("#modal").open) return;
    const { steps, when = "always", say = "" } = get();
    note.textContent = say;
    playMoves(stage, { svg, tags: ["character"] }, steps.length ? { custom: [{ steps, when }] } : {}, when === "talking" ? "talk" : "still", "");
  };
  $("#modal").addEventListener("close", () => stage._stop?.(), { once: true });
  return () => { clearTimeout(timer); timer = setTimeout(play, 250); };
}
// what Details says, checked: null (and a word about it) when it has no name
function svgMoveNamed(root) {
  const d = detailsOf(root);
  if (!d.name) { toast("Give the movement a name (in Details)."); $(".dt-name", root).focus(); return null; }
  return { name: d.name, tags: d.tags.join(", "), about: d.about };
}
const svgSecondsOk = (n) => (n >= 0.1 && n <= 20) || (toast("The length is 0.1 to 20 seconds."), false);

// With sliders: the parts that move, each with its start, middle and end, the length, and whether it loops.
const SVG_MOVE_GROUPS = [["Arms", ["arm-l", "forearm-l", "arm-r", "forearm-r"]], ["Legs", ["leg-l", "shin-l", "leg-r", "shin-r"]], ["Head and whole body", ["head", "whole-x", "whole-y"]]];
function svgSkeletonMoveDialog() {
  const pos = (k, l, lo, hi, field) => `<div class="svgm-p"><span>${l}</span><span><input type="number" class="svgm-${k}" min="${lo}" max="${hi}" step="1" value="0" aria-label="${l}"> ${field === "deg" ? "°" : "%"}</span><input type="range" data-for="${k}" min="${lo}" max="${hi}" step="1" value="0" aria-label="${l}"></div>`;
  const row = ([id, label, field, [lo, hi]]) => `<div class="svgm-row" data-part="${id}"><label class="check"><input type="checkbox" class="svgm-on"> ${esc(label)}</label>
      <div class="svgm-pos">${pos("start", "Start", lo, hi, field)}${pos("middle", "Middle", lo, hi, field)}${pos("end", "End", lo, hi, field)}</div></div>`;
  modal(`<h2>Make a movement with sliders ${help("Switch on the parts that move and say where each is at the start, in the middle and at the end. The character on the right does it as you change it.")}</h2>
    <div class="sg-two"><div>
      <div class="sg-set"><label>Plays ${svgWhenSelect()}</label><label>Takes <input type="number" name="seconds" min="0.1" max="20" step="0.1" value="1.2"> seconds</label><label class="check"><input type="checkbox" role="switch" name="loop" checked> Goes round and round</label></div>
      ${SVG_MOVE_GROUPS.map(([g, ids]) => `<div class="svgm-group"><h4>${g}</h4><div class="svgm-rows">${ids.map((id) => row(SVG_MOVE_JOINTS.find((j) => j[0] === id))).join("")}</div></div>`).join("")}</div>
      ${svgMoveSide}</div>
    ${svgMoveDetails()}`,
  async () => {
    const root = $("#modal-body"), rows = rowsNow(root), bad = rows.find((r) => r.bad);
    if (!svgSecondsOk(Number($("[name=seconds]", root).value))) return false;
    if (bad) { toast(`${bad.label}: its positions are ${bad.lo} to ${bad.hi}.`); return false; }
    if (!rows.length) { toast("Switch on at least one part that moves."); return false; }
    const d = svgMoveNamed(root); if (!d) return false;
    return saveSvgMovement({ name: d.name, tags: d.tags, when: $("[name=when]", root).value, steps: steps(root, rows), description: d.about || "Built from a skeleton with sliders." });
  }, { cls: "wide xwide" });
  const rowsNow = (root) => $$(".svgm-row", root).filter((r) => $(".svgm-on", r).checked).map((r) => {
    const [, label, field, [lo, hi]] = SVG_MOVE_JOINTS.find(([id]) => id === r.dataset.part), v = ["start", "middle", "end"].map((k) => Number($(`.svgm-${k}`, r).value));
    return { part: r.dataset.part.startsWith("whole") ? "whole" : r.dataset.part, field, start: v[0], middle: v[1], end: v[2], label, lo, hi, bad: v.some((x) => !Number.isFinite(x) || x < lo || x > hi) };
  });
  const steps = (root, rows) => svgSkeletonSteps(rows, Number($("[name=seconds]", root).value), $("[name=loop]", root).checked);
  const root = $("#modal-body"), loopBox = $("[name=loop]", root);
  wireTagEditors(root);
  const show = svgMovePreview(root, () => { const rows = rowsNow(root).filter((r) => !r.bad), s = Number($("[name=seconds]", root).value);
    return { steps: rows.length && s >= 0.1 && s <= 20 ? steps(root, rows) : [], when: $("[name=when]", root).value, say: rows.length ? "" : "Switch on a part to see it move." }; });
  $$(".svgm-row", root).forEach((r) => {
    const box = (k) => $(`.svgm-${k}`, r), slide = (k) => $(`[data-for="${k}"]`, r), on = $(".svgm-on", r);
    const same = () => ["start", "middle", "end"].forEach((k) => { slide(k).value = box(k).value; });
    const sync = () => { box("end").disabled = slide("end").disabled = loopBox.checked; if (loopBox.checked) box("end").value = box("start").value; same(); };   // a loop: the end follows the start
    ["start", "middle", "end"].forEach((k) => { slide(k).addEventListener("input", () => { box(k).value = slide(k).value; sync(); }); box(k).addEventListener("input", sync); });
    on.addEventListener("change", () => { r.classList.toggle("on", on.checked);
      if (on.checked && ["start", "middle", "end"].every((k) => Number(box(k).value) === 0)) { const [lo, hi] = SVG_MOVE_JOINTS.find(([id]) => id === r.dataset.part)[3]; box("middle").value = Math.round((r.dataset.part.endsWith("-r") ? lo : hi) / 3); sync(); } });   // a first bend, so it is seen moving at once
    loopBox.addEventListener("change", sync); sync();
  });
  $(".sg-two", root).addEventListener("input", show); $(".sg-two", root).addEventListener("change", show); show();
}

// From poses: the ready poses (Catalog → Templates → Poses, and your own) in order; the movement goes from one to the next.
function svgPoseMoveDialog() {
  let poses = [], picks = [];
  const poseOfId = (id) => poses.find((x) => x.id === id), seconds = () => Number($("[name=seconds]", $("#modal-body")).value);
  const steps = (s) => { const times = svgPoseTimes(picks.length); return svgPoseSteps(picks.map((id, i) => ({ at: times[i], joints: poseOfId(id)?.joints || [] })), s); };
  modal(`<h2>Make a movement from poses ${help("Press poses in the order they should happen. The movement goes smoothly from one to the next, spread evenly over its length.")}</h2>
    <div class="sg-two"><div>
      <div class="sg-set"><label>Plays ${svgWhenSelect()}</label><label>Takes <input type="number" name="seconds" min="0.1" max="20" step="0.1" value="1.5"> seconds</label></div>
      <h3 class="sg-h">The order <span class="muted svgm-count"></span></h3><div class="svgm-seq"></div>
      <h3 class="sg-h" style="margin-top:16px">Poses to pick from ${fromCatalog("poses")}</h3><div class="svgm-pool"><span class="muted">Loading the poses…</span></div></div>
      ${svgMoveSide}</div>
    ${svgMoveDetails(["from poses"])}`,
  async () => {
    const root = $("#modal-body");
    if (picks.length < 2) { toast("Pick at least two poses."); return false; }
    if (!svgSecondsOk(seconds())) return false;
    const d = svgMoveNamed(root); if (!d) return false;
    return saveSvgMovement({ name: d.name, tags: d.tags, when: $("[name=when]", root).value, steps: steps(seconds()), description: d.about || `From the poses ${picks.map((id) => poseOfId(id)?.name || id).join(", then ")}.` });
  }, { cls: "wide xwide" });
  const root = $("#modal-body");
  wireTagEditors(root);
  const show = svgMovePreview(root, () => { const s = seconds(), ok = picks.length > 1 && s >= 0.1 && s <= 20; return { steps: ok ? steps(s) : [], when: $("[name=when]", root).value, say: ok ? "" : "Pick two poses to see it move." }; });
  const draw = () => {
    $(".svgm-seq", root).innerHTML = picks.map((id, i) => `<span class="svgm-pick"><b>${i + 1}</b> ${esc(poseOfId(id)?.name || id)} <button type="button" class="ghost small svgm-rm" data-i="${i}" aria-label="Take it out">×</button></span>`).join(`<span class="muted" aria-hidden="true">→</span>`) || `<span class="muted">Nothing yet: press the poses below, first to last.</span>`;
    $$(".svgm-rm", root).forEach((b) => b.onclick = () => { picks.splice(Number(b.dataset.i), 1); MODAL.dirty = true; draw(); });
    $(".svgm-count", root).textContent = picks.length < 2 ? "Pick at least two poses." : `${picks.length} poses, evenly spread over the length.`;
    show();
  };
  $(".sg-set", root).addEventListener("input", show); draw();
  (async () => {
    const got = S.poses || await call("GET", "poses").catch(() => []);
    if (!root.isConnected) return;
    poses = (Array.isArray(got) ? got : got?.poses || []).filter((x) => (x.type || "rigged-2d") === "rigged-2d");   // (a 3D pose's joints aren't a drawing's)
    $(".svgm-pool", root).innerHTML = poses.length ? poses.map((x) => `<button type="button" class="svgm-pose" data-id="${esc(x.id)}"><b>${esc(x.name)}</b><small class="muted">${esc(short(x.description || "", 70))}</small></button>`).join("") : `<span class="muted">No poses yet.</span>`;
    $$(".svgm-pose", root).forEach((b) => b.onclick = () => { picks.push(b.dataset.id); MODAL.dirty = true; draw(); });
  })();
}

// Import a movement file: a .json with a name and its steps (what's inside is checked by the studio when it saves).
const SVG_MOVE_EXAMPLE = `{
  "name": "Wave hello",
  "tags": ["wave"],
  "when": "always",
  "steps": [
    { "part": "arm-r", "kind": "keys", "duration": 1.4,
      "keys": [{ "at": 0, "deg": 0 }, { "at": 0.5, "deg": -120 }, { "at": 1, "deg": 0 }] }
  ]
}`;
function svgImportMoveDialog() {
  let move = null;
  modal(`<h2>Import a movement file ${help("A movement saved as a .json file, by another studio, an AI agent or by hand. The studio checks every step when it saves.")}</h2>
    <div class="sg-two"><div>
      <label class="sg-drop"><b>Choose a movement file</b><span>or drop it here (.json)</span><input type="file" name="file" accept=".json,application/json" hidden></label>
      <div class="svgm-preview muted" role="status" style="font-size:var(--size-small);margin-top:10px"></div>
      <details class="sg-ex"><summary>What such a file looks like</summary><pre>${esc(SVG_MOVE_EXAMPLE)}</pre></details></div>
      ${svgMoveSide}</div>
    ${svgMoveDetails([], "Import movement")}`,
  async () => {
    if (!move) { toast("Choose a movement file first."); return false; }
    const root = $("#modal-body"), d = svgMoveNamed(root); if (!d) return false;
    return saveSvgMovement({ name: d.name, description: d.about, tags: detailsOf(root).tags, when: move.when || "always", steps: move.steps });
  }, { cls: "wide xwide" });
  const root = $("#modal-body"), drop = $(".sg-drop", root), say = (t) => { $(".svgm-preview", root).textContent = t; };
  wireTagEditors(root);
  const show = svgMovePreview(root, () => ({ steps: move?.steps || [], when: move?.when, say: move ? "" : "The movement plays here." })); show();
  const take = async (file) => {
    if (!file) return;
    move = null; show();
    let b; try { b = JSON.parse(await file.text()); } catch { return say("That file isn't JSON."); }
    if (!b || typeof b !== "object" || !Array.isArray(b.steps) || !b.steps.length) return say("A movement file needs a list of steps.");
    move = b; MODAL.dirty = true;
    say(`${file.name}: ${b.steps.length} step${b.steps.length === 1 ? "" : "s"} on ${b.steps.map((x) => x?.part).filter(Boolean).join(", ") || "no parts"}.`);
    // its own name, tags and description go into Details, to keep or change
    $(".dt-board", root).outerHTML = detailsBoard({ name: String(b.name || "").slice(0, 80), namePlaceholder: "e.g. Slow wave", tags: (Array.isArray(b.tags) ? b.tags : []).join(", "), own: SVG_MOVE_TAGS, about: String(b.description || ""), aboutHint: "what it does (optional)", buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">Import movement</button>` });
    wireTagEditors($(".dt-board", root)); show();
  };
  $("[name=file]", root).addEventListener("change", (e) => take(e.target.files?.[0]));
  sgDrop(drop, take);
}
// a file dropped on el
function sgDrop(el, take) {
  el.addEventListener("dragover", (e) => { e.preventDefault(); el.classList.add("over"); });
  el.addEventListener("dragleave", () => el.classList.remove("over"));
  el.addEventListener("drop", (e) => { const f = e.dataTransfer?.files?.[0]; el.classList.remove("over"); if (f) { e.preventDefault(); take(f); } });
}
