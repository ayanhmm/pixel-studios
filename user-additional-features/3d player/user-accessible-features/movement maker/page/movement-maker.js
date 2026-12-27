// Movement maker, part 3: the form (2026-12-09). On the 3D player's page, 🎞 Make a movement: pick a kind, set its sliders, watch it on
// one of your 3D characters, Save as a movement (a normal 3D movement card); or fit a rigged clip file (.glb) onto the character the
// same way. Two sorts of kind: BoneDry's (bonedry-web.js makes a clip, clip-retarget.js fits it onto our joints) and, since
// 2026-12-11, the ones that write their keys themselves (gesture-kinds.js, pose-yourself.js). Names start with p3m.

/** The kinds as the menu groups them. */
const P3M_GROUPS = [["Getting around", ["walk", "run", "crouch", "jump", "dodge", "turn", "sit"]], ["Hands and arms", ["raise", "wave", "point", "clap", "shrug", "reach"]],
  ["Head and body", ["nod", "bow", "idle"]], ["Fighting", ["sword", "hit"]], ["Your own", ["pose"]]];
const p3mKind = (k) => P3G_KINDS[k] || P3B_TYPES[k];
const p3mMenu = () => P3M_GROUPS.map(([g, list]) => `<optgroup label="${esc(g)}">${list.map((k) => `<option value="${k}">${esc(p3mKind(k).label)}</option>`).join("")}</optgroup>`).join("");

/** The tags a movement made here always has (2026-12-27): 3D, a 3D movement, made (or fitted from a clip file), and what it is. */
function p3mTags(mode, kind = "walk") {
  const group = P3M_GROUPS.find(([, list]) => list.includes(kind))?.[0];
  return ["3d", "3d movement", "made", mode === "import" ? "clip" : { "Hands and arms": "gesture", "Head and body": "gesture", Fighting: "fight" }[group] || kind];
}

function p3mOpen(opts = {}) {
  const models = p3Models().filter((m) => (m.model_meta?.joints || []).includes("leg-l") && (m.model_meta?.joints || []).includes("arm-l"));
  if (!models.length) {
    const first = "Add a 3D character first (Library → Images → Add images → Make a 3D model → Build from skeleton → Build a character): a movement is tried and fitted on one.";
    if (opts.mode !== "import") { modal(`<h2>🎞 Make a movement</h2><div>${first}</div><div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}); return; }
    modal(`<h2>⬆ Import a clip file</h2>${p3mBoneHelp()}<div>${first}</div><div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide" });
    return;
  }
  modal(`<h2>${opts.mode === "import" ? "⬆ Import a clip file" : opts.mode === "make" ? "🎞 Pixel Studios 3D movements maker" : "🎞 Make a movement"}</h2>
    ${opts.mode === "make" ? `<div class="muted" style="font-size:var(--size-note)">Walking, running, jumping and fighting are based on BoneDry by wrong-nebula (MIT).</div>` : ""}
    <div class="p3m-tabs" role="tablist" ${opts.mode ? "hidden" : ""}><button type="button" class="p3m-tab on" data-tab="make">Make one</button><button type="button" class="p3m-tab" data-tab="import">Import a clip file</button></div>
    <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end;margin:8px 0"><label>Try it on<br><select class="p3m-model">${models.map((m, i) => `<option value="${i}">${esc(m.name || m.id)}</option>`).join("")}</select></label></div>
    <div class="p3m-pane" data-pane="make">
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end"><label>Kind<br><select class="p3m-kind">${p3mMenu()}</select></label></div>
      <div class="muted p3m-what" style="font-size:var(--size-note);margin:6px 0"></div>
      <div class="p3m-pose"></div>
      <div class="p3m-sliders"></div></div>
    <div class="p3m-pane" data-pane="import" hidden>
      ${p3mBoneHelp()}
      <div class="muted" style="font-size:var(--size-note);margin-bottom:8px">A <b>.glb</b> with a rig and an animation (made with BoneDry, for example; up to 8 MB and 20 seconds) is fitted onto the character. It is only read: nothing in the file runs. The movement stays in place (the character doesn't travel).</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end"><label>Clip file (.glb)<br><input type="file" class="p3m-file" accept=".glb,model/gltf-binary"></label>
        <label>Plays<br><select class="p3m-once"><option value="">Loops if it comes back to where it began</option><option value="loop">Loops</option><option value="once">Once</option></select></label></div></div>
    <div class="muted p3m-state" style="font-size:var(--size-small);margin:8px 0"></div>
    <div class="p3m-view" hidden></div>
    ${detailsBoard({ name: "", nameCls: "p3m-name", tags: "", own: p3mTags(opts.mode), about: "", buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="p3m-go" disabled data-tip="Keeps it with your 3D movements: scenes and templates can use it">💾 Save as a movement</button>` })}`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c);
  wireTagEditors(root);
  const preview = p3MovePreview(root, q(".p3m-view")), named = suggestName(q(".p3m-name"));
  let result = null, mode = "make", values = {}, busy = 0, clip = null, label = "";
  const say = (t) => { q(".p3m-state").textContent = t; };
  const kindOf = () => p3mKind(q(".p3m-kind").value), modelNow = () => models[Number(q(".p3m-model").value) || 0];
  function sliders() {
    const t = kindOf(); q(".p3m-what").textContent = t.what;
    const rows = t.params.slice();
    if (t.length) rows.push({ key: "length", label: "Length (seconds)", min: t.length.min, max: t.length.max, step: 0.1, def: t.length.def });
    values = heldValues(rows); q(".p3m-sliders").innerHTML = settingRows(rows);
    q(".p3m-pose").innerHTML = "";
    q(".p3m-view").classList.toggle("p3m-stays", q(".p3m-kind").value === "pose");   // its many sliders: the preview stays in sight
    if (q(".p3m-kind").value === "pose") p3pForm(q(".p3m-pose"), values, p3Parts(modelNow()), () => schedule());
    wireSettingRows(q(".p3m-sliders"), values, schedule);
  }
  let timer = 0;
  const schedule = () => { clearTimeout(timer); timer = setTimeout(run, 180); };
  async function run() {
    detailsOwn(root, p3mTags(mode, q(".p3m-kind").value));
    const my = ++busy, m = modelNow(), type = q(".p3m-kind").value, own = mode === "make" && !!P3G_KINDS[type];
    let buf, opt = {};
    try {
      if (own) label = kindOf().label;
      else if (mode === "make") { say("Making it…"); buf = await p3bMake(type, values); label = kindOf().label; }
      else {
        const f = q(".p3m-file").files[0]; if (!f) { say(""); return; }
        say("Reading the clip…"); buf = await f.arrayBuffer(); label = f.name.replace(/\.[^.]*$/, "").slice(0, 60);
        const sel = q(".p3m-once").value; opt = { once: sel === "once" ? true : sel === "loop" ? false : undefined };
      }
      if (my !== busy) return;
      await preview.show(m);
      if (my !== busy) return;
      if (own) result = p3gMake(type, values, p3Parts(m));
      else {
        if (mode === "make") opt = { once: kindOf().once };
        result = await p3cRetarget(buf, preview.stage(), opt);
      }
    } catch (e) {
      if (my !== busy) return;
      result = null; q(".p3m-go").disabled = true; preview.rest();
      const stage = preview.stage(); stage?.set({ moves: [], said: [], idle: false, blink: false }); stage?.seek(0);
      say(own && e?.message === kindOf().nothing ? e.message : "✗ " + (e?.message || e));
      return;
    }
    if (my !== busy || !root.isConnected) return;
    const r = result.report;
    say(!r ? `✓ ${label}, ${result.seconds} s, ${result.steps.length} part${result.steps.length === 1 ? "" : "s"}; ${result.loops ? "loops" : result.held ? "plays once and stays there" : "plays once"}.`
      : `✓ ${r.rig} “${r.clip}”, ${r.seconds} s, ${result.steps.length} parts, ${r.keys} keys; ${result.loops ? "loops" : "plays once"}. Fitting error ${r.worstSolveDeg}°${r.clamped ? "; a turn past 360° was held at 360°" : ""}.`);
    named(label);
    q(".p3m-go").disabled = false;
    preview.play({ ...result, always: !!r });
  }
  root.querySelectorAll(".p3m-tab").forEach((b) => b.onclick = () => {
    mode = b.dataset.tab; q(".p3m-view").classList.toggle("p3m-stays", mode === "make" && q(".p3m-kind").value === "pose"); root.querySelectorAll(".p3m-tab").forEach((x) => x.classList.toggle("on", x === b));
    root.querySelectorAll(".p3m-pane").forEach((p) => { p.hidden = p.dataset.pane !== mode; });
    result = null; q(".p3m-go").disabled = true; preview.rest(); say("");
    if (mode === "make") run();
  });
  q(".p3m-kind").onchange = () => { sliders(); schedule(); };
  q(".p3m-model").onchange = run; q(".p3m-file").onchange = run; q(".p3m-once").onchange = run;
  q(".p3m-go").onclick = async (e) => {
    const name = q(".p3m-name").value.trim();
    if (!name) { toast("Give the movement a name first."); q(".p3m-name").focus(); return; }
    if (!result) return;
    e.target.disabled = true;
    const r = result.report, det = detailsOf(root), from = mode !== "make" ? `imported from a ${r.rig} clip (${r.seconds} s)` : `made with the movement maker (${label}${r ? ", BoneDry" : ""})`;
    const d = await call("POST", "movements", { name, description: det.about || `3D: ${from}${r ? ", fitted on a 3D character" : ""}. Edit its steps like any movement.`, tags: [...new Set([...p3mTags(mode, q(".p3m-kind").value), ...det.tags])].slice(0, 12), type: "3d", steps: result.steps, when: "always", ...(result.loops ? {} : { once: true }) }).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in Catalog → Templates → Movements (3D)`);
    preview.stop(); MODAL.dirty = false; $("#modal").close(); opts.saved?.(d);
  };
  sliders();
  if (opts.mode === "import") root.querySelector('.p3m-tab[data-tab="import"]').click();
  else run();
}

// (2026-12-10, owner) the bone names a clip must use, so a person or an agent can rename theirs: read from the importer's own table
const P3M_BONE_WHAT = { pelvis: "the hips (the root of the body)", head: "the head", thighL: "left upper leg", thighR: "right upper leg", shinL: "left lower leg", shinR: "right lower leg",
  footL: "left foot", footR: "right foot", armL: "left upper arm", armR: "right upper arm", forearmL: "left forearm", forearmR: "right forearm" };
const P3M_MIXAMO = { pelvis: "mixamorig:Hips", head: "mixamorig:Head", thighL: "mixamorig:LeftUpLeg", thighR: "mixamorig:RightUpLeg", shinL: "mixamorig:LeftLeg", shinR: "mixamorig:RightLeg",
  footL: "mixamorig:LeftFoot", footR: "mixamorig:RightFoot", armL: "mixamorig:LeftArm", armR: "mixamorig:RightArm", forearmL: "mixamorig:LeftForeArm", forearmR: "mixamorig:RightForeArm" };
function p3mBoneHelp() {
  const rigs = Object.values(P3C_RIGS), names = rigs[0].bones;
  return `<div class="p3m-bones"><b>Bone names your clip needs</b>
    <div class="muted" style="font-size:var(--size-note);margin:4px 0">The file's skeleton must have bones with exactly these names (left and right are the character's own). Other bones may be there too; they're ignored. If yours are named differently, rename them in a 3D program such as Blender, or ask an AI agent to, then import the file.</div>
    <table class="p3m-bonetable"><tr><th>Name it must be</th><th>Which bone</th><th>Called this in Mixamo files</th></tr>
    ${Object.entries(names).map(([k, n]) => `<tr><td><code>${esc(n)}</code></td><td>${esc(P3M_BONE_WHAT[k] || k)}</td><td class="muted"><code>${esc(P3M_MIXAMO[k] || "")}</code></td></tr>`).join("")}</table></div>`;
}

if (typeof ADDONS !== "undefined" && ADDONS["3d-player"]) {
  Object.assign(ADDONS["3d-player"], { makeMovement: p3mOpen, retargetClip: p3cRetarget, makeClip: p3bMake, makeSteps: p3gMake, stepKinds: P3G_KINDS, clipKinds: P3B_TYPES });
  ADDONS["3d-player"].tools.push({ id: "movement-maker", label: "🎞 Make a movement", tip: "Make a 3D movement from sliders (walk, wave, point, clap, sit, pose it yourself…) or fit a rigged clip file (.glb), watch it on one of your characters and save it as a movement", open: () => p3mOpen({ saved: () => toast("Find it in Catalog → Templates → Movements") }) });
}
