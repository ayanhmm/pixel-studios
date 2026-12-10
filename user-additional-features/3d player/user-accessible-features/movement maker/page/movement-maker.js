// Movement maker, part 3: the form (2026-12-09). On the 3D player's page, 🎞 Make a movement: pick a kind, set its sliders, watch it on
// one of your 3D characters, Save as a movement (a normal 3D movement card); or fit a rigged clip file (.glb) onto the character the
// same way. BoneDry (bonedry-web.js) makes the clip, clip-retarget.js fits it onto our joints. Names start with p3m.

function p3mOpen(opts = {}) {
  const models = p3Models().filter((m) => (m.model_meta?.joints || []).includes("leg-l") && (m.model_meta?.joints || []).includes("arm-l"));
  if (!models.length) {
    const first = "Add a 3D character first (Catalog → Images → Add images → Make a 3D model → Build from skeleton → Build a character): a movement is tried and fitted on one.";
    if (opts.mode !== "import") { modal(`<h2>🎞 Make a movement</h2><div>${first}</div><div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}); return; }
    modal(`<h2>⬆ Import a clip file</h2>${p3mBoneHelp()}<div>${first}</div><div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide" });
    return;
  }
  const kinds = Object.entries(P3B_TYPES);
  modal(`<h2>${opts.mode === "import" ? "⬆ Import a clip file" : opts.mode === "make" ? "🎞 Pixel Studios 3D movements maker" : "🎞 Make a movement"}</h2>
    ${opts.mode === "make" ? `<div class="muted" style="font-size:13px">Based on BoneDry by wrong-nebula (MIT).</div>` : ""}
    <div class="p3m-tabs" role="tablist" ${opts.mode ? "hidden" : ""}><button type="button" class="p3m-tab on" data-tab="make">Make one</button><button type="button" class="p3m-tab" data-tab="import">Import a clip file</button></div>
    <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end;margin:8px 0"><label>Try it on<br><select class="p3m-model">${models.map((m, i) => `<option value="${i}">${esc(m.name || m.id)}</option>`).join("")}</select></label></div>
    <div class="p3m-pane" data-pane="make">
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end"><label>Kind<br><select class="p3m-kind">${kinds.map(([k, t]) => `<option value="${k}">${esc(t.label)}</option>`).join("")}</select></label></div>
      <div class="muted p3m-what" style="font-size:13px;margin:6px 0"></div>
      <div class="p3m-sliders"></div></div>
    <div class="p3m-pane" data-pane="import" hidden>
      ${p3mBoneHelp()}
      <div class="muted" style="font-size:13px;margin-bottom:8px">A <b>.glb</b> with a rig and an animation (made with BoneDry, for example; up to 8 MB and 20 seconds) is fitted onto the character. It is only read: nothing in the file runs. The movement stays in place (the character doesn't travel).</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end"><label>Clip file (.glb)<br><input type="file" class="p3m-file" accept=".glb,model/gltf-binary"></label>
        <label>Plays<br><select class="p3m-once"><option value="">Loops if it comes back to where it began</option><option value="loop">Loops</option><option value="once">Once</option></select></label></div></div>
    <div class="muted p3m-state" style="font-size:12px;margin:8px 0"></div>
    <div class="p3m-view" hidden></div>
    <div class="row p3m-save" hidden style="gap:8px;margin-top:10px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="p3m-name" maxlength="80" style="width:100%"></label>
      <button type="button" class="p3m-go">💾 Save as a movement</button></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c);
  const view = {};   // how the preview is turned, kept from one character to the next
  let stage = null, stageFor = -1, result = null, raf = 0, t0 = 0, mode = "make", values = {}, busy = 0, clip = null, label = "";
  const stop = () => { cancelAnimationFrame(raf); raf = 0; stage?.dispose(); stage = null; stageFor = -1; };
  const watch = new MutationObserver(() => { if (!root.isConnected) { stop(); watch.disconnect(); } }); watch.observe(document.body, { childList: true, subtree: true });
  const say = (t) => { q(".p3m-state").textContent = t; };
  const kindOf = () => P3B_TYPES[q(".p3m-kind").value];
  function sliders() {
    const t = kindOf(); q(".p3m-what").textContent = t.what; values = {};
    const rows = t.params.slice();
    if (t.length) rows.push({ key: "length", label: "Length (seconds)", min: t.length.min, max: t.length.max, step: 0.1, def: t.length.def });
    q(".p3m-sliders").innerHTML = rows.map((p) => p.options
      ? `<label class="p3-row">${esc(p.label)}<select data-k="${p.key}">${p.options.map((o) => `<option${o === p.def ? " selected" : ""}>${esc(o)}</option>`).join("")}</select></label>`
      : `<label class="p3-row">${esc(p.label)}<input type="range" data-k="${p.key}" min="${p.min}" max="${p.max}" step="${p.step}" value="${p.def}"><input type="number" data-n="${p.key}" min="${p.min}" max="${p.max}" step="${p.step}" value="${p.def}"></label>`).join("");
    rows.forEach((p) => { values[p.key] = p.def; });
    q(".p3m-sliders").querySelectorAll("[data-k]").forEach((el) => el.oninput = el.onchange = () => {
      values[el.dataset.k] = el.type === "range" ? Number(el.value) : el.value;
      const n = q(`[data-n="${el.dataset.k}"]`); if (n && el !== n) n.value = el.value;
      if (el.tagName === "SELECT" || el.type === "range") schedule();
    });
    q(".p3m-sliders").querySelectorAll("[data-n]").forEach((el) => el.onchange = () => { const r = q(`[data-k="${el.dataset.n}"]`); r.value = el.value; values[el.dataset.n] = Number(r.value); schedule(); });
  }
  let timer = 0;
  const schedule = () => { clearTimeout(timer); timer = setTimeout(run, 180); };
  async function run() {
    const my = ++busy, m = models[Number(q(".p3m-model").value) || 0];
    let buf, opt = {};
    try {
      if (mode === "make") { say("Making it…"); buf = await p3bMake(q(".p3m-kind").value, values); label = kindOf().label; }
      else {
        const f = q(".p3m-file").files[0]; if (!f) { say(""); return; }
        say("Reading the clip…"); buf = await f.arrayBuffer(); label = f.name.replace(/\.[^.]*$/, "").slice(0, 60);
        const sel = q(".p3m-once").value; opt = { once: sel === "once" ? true : sel === "loop" ? false : undefined };
      }
      if (my !== busy) return;
      if (stageFor !== Number(q(".p3m-model").value)) {
        stop(); const host = q(".p3m-view"); host.hidden = false; host.innerHTML = "";
        stage = await PS3D.stage(host, { buffer: `/user-data/${m.model}`, view: m.model_meta?.view }); stageFor = Number(q(".p3m-model").value);
        PS3D.orbit(host, view, () => stage?.set(view)); stage.set(view);
      }
      if (my !== busy) return;
      if (mode === "make") opt = { once: kindOf().once };
      result = await p3cRetarget(buf, stage, opt);
    } catch (e) { if (my === busy) { result = null; q(".p3m-save").hidden = true; say("✗ " + (e?.message || e)); } return; }
    if (my !== busy || !root.isConnected) return;
    const r = result.report;
    say(`✓ ${r.rig} “${r.clip}”, ${r.seconds} s, ${result.steps.length} parts, ${r.keys} keys; ${result.loops ? "loops" : "plays once"}. Fitting error ${r.worstSolveDeg}°${r.clamped ? "; a turn past 360° was held at 360°" : ""}.`);
    if (!q(".p3m-name").value || q(".p3m-name").dataset.auto === "1") { q(".p3m-name").value = label; q(".p3m-name").dataset.auto = "1"; }
    q(".p3m-save").hidden = false;
    t0 = performance.now(); cancelAnimationFrame(raf);
    const tick = () => { if (!stage) return; stage.set({ moves: result.steps, said: [], still: false, idle: false, blink: false }); stage.seek((performance.now() - t0) / 1000); raf = requestAnimationFrame(tick); };
    tick();
  }
  q(".p3m-name").oninput = () => { q(".p3m-name").dataset.auto = "0"; };
  root.querySelectorAll(".p3m-tab").forEach((b) => b.onclick = () => {
    mode = b.dataset.tab; root.querySelectorAll(".p3m-tab").forEach((x) => x.classList.toggle("on", x === b));
    root.querySelectorAll(".p3m-pane").forEach((p) => { p.hidden = p.dataset.pane !== mode; });
    result = null; q(".p3m-save").hidden = true; cancelAnimationFrame(raf); say("");
    if (mode === "make") run();
  });
  q(".p3m-kind").onchange = () => { sliders(); schedule(); };
  q(".p3m-model").onchange = run; q(".p3m-file").onchange = run; q(".p3m-once").onchange = run;
  q(".p3m-go").onclick = async (e) => {
    const name = q(".p3m-name").value.trim();
    if (!name) { toast("Give the movement a name first."); q(".p3m-name").focus(); return; }
    if (!result) return;
    e.target.disabled = true;
    const r = result.report, from = mode === "make" ? `made with the movement maker (${label}, BoneDry)` : `imported from a ${r.rig} clip (${r.seconds} s)`;
    const d = await call("POST", "movements", { name, description: `3D: ${from}, fitted on a 3D character. Edit its steps like any movement.`, tags: ["3d", "made"], type: "3d", steps: result.steps, when: "always", ...(result.loops ? {} : { once: true }) }).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in Catalog → Templates → Movements (3D)`);
    stop(); MODAL.dirty = false; $("#modal").close(); opts.saved?.(d);
  };
  sliders();
  if (opts.mode === "import") root.querySelector('.p3m-tab[data-tab="import"]').click();
  else run();
}

// (2026-12-10, Ayan) the bone names a clip must use, so a person or an agent can rename theirs: read from the importer's own table
const P3M_BONE_WHAT = { pelvis: "the hips (the root of the body)", head: "the head", thighL: "left upper leg", thighR: "right upper leg", shinL: "left lower leg", shinR: "right lower leg",
  footL: "left foot", footR: "right foot", armL: "left upper arm", armR: "right upper arm", forearmL: "left forearm", forearmR: "right forearm" };
const P3M_MIXAMO = { pelvis: "mixamorig:Hips", head: "mixamorig:Head", thighL: "mixamorig:LeftUpLeg", thighR: "mixamorig:RightUpLeg", shinL: "mixamorig:LeftLeg", shinR: "mixamorig:RightLeg",
  footL: "mixamorig:LeftFoot", footR: "mixamorig:RightFoot", armL: "mixamorig:LeftArm", armR: "mixamorig:RightArm", forearmL: "mixamorig:LeftForeArm", forearmR: "mixamorig:RightForeArm" };
function p3mBoneHelp() {
  const rigs = Object.values(P3C_RIGS), names = rigs[0].bones;
  return `<div class="p3m-bones"><b>Bone names your clip needs</b>
    <div class="muted" style="font-size:13px;margin:4px 0">The file's skeleton must have bones with exactly these names (left and right are the character's own). Other bones may be there too; they're ignored. If yours are named differently, rename them in a 3D program such as Blender, or ask an AI agent to, then import the file.</div>
    <table class="p3m-bonetable"><tr><th>Name it must be</th><th>Which bone</th><th>Called this in Mixamo files</th></tr>
    ${Object.entries(names).map(([k, n]) => `<tr><td><code>${esc(n)}</code></td><td>${esc(P3M_BONE_WHAT[k] || k)}</td><td class="muted"><code>${esc(P3M_MIXAMO[k] || "")}</code></td></tr>`).join("")}</table></div>`;
}

if (typeof ADDONS !== "undefined" && ADDONS["3d-player"]) {
  Object.assign(ADDONS["3d-player"], { makeMovement: p3mOpen, retargetClip: p3cRetarget, makeClip: p3bMake });
  ADDONS["3d-player"].tools.push({ id: "movement-maker", label: "🎞 Make a movement", tip: "Make a 3D movement from sliders (walk, run, jump, roll, sword swing…) or fit a rigged clip file (.glb), watch it on one of your characters and save it as a movement", open: () => p3mOpen({ saved: () => toast("Find it in Catalog → Templates → Movements") }) });
}
