// The 3D player's "🧱 Make a prop" form (2026-12-09): the one place a prop is made, whichever way it is built. The ways are the
// engines that the add-ons inside the 3D player register in ADDONS["3d-player"].propEngines (the Prop maker's own generator, the
// optional Sculta prop maker): {id, label, recipes (a list, or a function that gives one), build(recipe, values) → a .glb as an
// ArrayBuffer}. With two engines the form lets you choose; with one it doesn't; with none the button says ADDON_ASK. This file knows
// nothing of how an engine builds. A recipe's sliders are {key, label, type: number|choice|color, min, max, step, def | options}.
// Names start with p3q.

async function p3PropMaker(opts = {}) {
  const engines = (ADDONS["3d-player"].propEngines || []).filter((e) => !opts.engine || e.id === opts.engine);
  if (!engines.length) { toast(ADDON_ASK); return; }
  const lists = {};
  const recipesOf = async (e) => (lists[e.id] ||= typeof e.recipes === "function" ? await e.recipes() : e.recipes);
  try { await recipesOf(engines[0]); } catch (e) { showError("The props couldn't be loaded: " + String(e?.message || e).slice(0, 160)); return; }
  modal(`<h2>🧱 ${opts.engine ? esc(engines[0].label) : "Make a prop"}</h2>
    <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end">
      ${engines.length > 1 ? `<label>Made with<br><select class="p3q-engine">${engines.map((e) => `<option value="${esc(e.id)}">${esc(e.label)}</option>`).join("")}</select></label>` : ""}
      <label>Prop<br><select class="p3q-recipe"></select></label></div>
    <div class="muted p3q-credit" style="font-size:12px;margin-top:4px"></div>
    <div class="muted p3q-what" style="font-size:13px;margin:6px 0"></div>
    <div class="row" style="gap:18px;flex-wrap:wrap;align-items:flex-start">
      <div class="p3q-controls" style="flex:1;min-width:260px"></div>
      <div style="flex:1;min-width:260px"><div class="p3q-view" hidden></div><div class="muted p3q-state" style="font-size:12px;margin-top:6px"></div></div></div>
    <div class="row p3q-save" style="gap:8px;margin-top:10px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="p3q-name" maxlength="80" style="width:100%"></label>
      <button type="button" class="p3q-go" disabled>💾 Save as a 3D thing</button></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c);
  let engine = engines[0], recipe = null, values = {}, glb = null, stage = null, busy = 0, timer = 0, view = {};
  const dispose = () => { stage?.dispose(); stage = null; };
  const watch = new MutationObserver(() => { if (!root.isConnected) { dispose(); watch.disconnect(); } }); watch.observe(document.body, { childList: true, subtree: true });
  const say = (t) => { q(".p3q-state").textContent = t; };
  async function pickEngine() {
    engine = engines.find((e) => e.id === (q(".p3q-engine")?.value || engines[0].id)) || engines[0];
    q(".p3q-credit").textContent = engine.credit || "";
    let list; try { list = await recipesOf(engine); } catch (e) { say("✗ " + (e?.message || e)); return; }
    q(".p3q-recipe").innerHTML = list.map((r, i) => `<option value="${i}">${esc(r.name)}</option>`).join("");
    pickRecipe();
  }
  function pickRecipe() {
    recipe = (lists[engine.id] || [])[Number(q(".p3q-recipe").value) || 0]; if (!recipe) return;
    q(".p3q-what").textContent = recipe.what || ""; values = {};
    q(".p3q-controls").innerHTML = (recipe.params || []).map((p) => {
      values[p.key] = p.def;
      if (p.type === "choice") return `<label class="p3-row">${esc(p.label)}<select data-k="${esc(p.key)}">${p.options.map((o) => `<option${o === p.def ? " selected" : ""}>${esc(o)}</option>`).join("")}</select></label>`;
      if (p.type === "color") return `<label class="p3-row">${esc(p.label)}<input type="color" data-k="${esc(p.key)}" value="${esc(p.def)}"></label>`;
      return `<label class="p3-row">${esc(p.label)}<input type="range" data-k="${esc(p.key)}" min="${p.min}" max="${p.max}" step="${p.step}" value="${p.def}"><input type="number" data-n="${esc(p.key)}" min="${p.min}" max="${p.max}" step="${p.step}" value="${p.def}"></label>`;
    }).join("");
    q(".p3q-controls").querySelectorAll("[data-k]").forEach((el) => el.oninput = el.onchange = () => {
      values[el.dataset.k] = el.type === "range" ? Number(el.value) : el.value;
      const n = q(`[data-n="${el.dataset.k}"]`); if (n && el !== n) n.value = el.value;
      schedule();
    });
    q(".p3q-controls").querySelectorAll("[data-n]").forEach((el) => el.onchange = () => { const r = q(`[data-k="${el.dataset.n}"]`); r.value = el.value; values[el.dataset.n] = Number(r.value); schedule(); });
    if (!q(".p3q-name").value || q(".p3q-name").dataset.auto !== "0") { q(".p3q-name").value = recipe.name; q(".p3q-name").dataset.auto = "1"; }
    schedule(0);
  }
  const schedule = (ms = 220) => { clearTimeout(timer); timer = setTimeout(build, ms); };
  async function build() {
    const my = ++busy;
    say("Making it…"); q(".p3q-go").disabled = true;
    try {
      const g = await engine.build(recipe, { ...values });
      if (my !== busy || !root.isConnected) return;
      glb = g;
      dispose(); const host = q(".p3q-view"); host.hidden = false; host.innerHTML = "";
      stage = await PS3D.stage(host, { buffer: g, still: true });
      if (my !== busy || !root.isConnected) { dispose(); return; }
      PS3D.orbit(host, view, () => { stage?.set(view); stage?.seek(0); });
      stage.set(view); stage.seek(0);
      say(`✓ ${(g.byteLength / 1024).toFixed(0)} KB, drag to turn it (? shows the rest).`);
      q(".p3q-go").disabled = false;
    } catch (e) { if (my === busy) { glb = null; say("✗ " + (e?.message || e)); } }
  }
  q(".p3q-name").oninput = () => { q(".p3q-name").dataset.auto = "0"; };
  q(".p3q-engine")?.addEventListener("change", pickEngine);
  q(".p3q-recipe").onchange = pickRecipe;
  q(".p3q-go").onclick = async (e) => {
    const name = q(".p3q-name").value.trim();
    if (!name) { toast("Give the prop a name first."); q(".p3q-name").focus(); return; }
    if (!glb) return;
    e.target.disabled = true;
    const im = await p3Import(new File([glb], name.replace(/[^\w -]+/g, "") + ".glb", { type: "model/gltf-binary" }), name);
    if (!im) { e.target.disabled = false; return; }
    dispose(); MODAL.dirty = false; $("#modal").close(); refresh?.(true);
  };
  await pickEngine();
}
