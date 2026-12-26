// The 3D player's page: every 3D thing as a card with its preview picture (2026-12-26, owner: the overview shows pictures; a thing is only drawn in 3D when it
// is opened). ▶ Open in 3D plays it in its card: turn it, try movements, its own animation; opening another closes the one before, so the page never holds
// more than one 3D view. The 3D worlds made in Basic art are listed too. Names start with p3.

// ⬆ Import a 3D model (2026-12-19): its own window (a section of the page), with the file chooser; what it brings in is listed on the page
function p3ImportDialog() {
  modal(`<h2>⬆ Import a 3D model</h2>
    <div class="muted" style="font-size:var(--size-note);margin-bottom:10px">${esc(P3_HELP)}</div>
    <label>3D files (.glb or .gltf: one file with the body, its bones and its look)<input type="file" name="glb" class="p3-file" accept=".glb,.gltf,model/gltf-binary" multiple></label>
    <div class="row window-buttons"><button type="button" class="ghost" value="cancel" formnovalidate>Cancel</button><button>⬆ Import</button></div>`,
  async (f) => {
    const files = f.getAll("glb").filter((x) => x && x.size);
    if (!files.length) { showError("Pick a .glb file first."); return false; }
    for (const x of files) await p3Import(x);
    refresh(true);
  }, { nodirty: true });
}
// What the page's "?" says (it was the line under the page's buttons, owner 2026-12-19)
const P3_HELP = "3D characters and things (.glb) play in scenes like drawn ones (🧊 View angle chooses the side they're seen from): placed, sized and timed the same way, and moved by the same movements when the player knows their skeleton (head, arms, forearms, legs, shins). Each is also a picture in Library → Images (its poster).";

const P3_OPEN = { id: "", close: () => {} };   // the card that is open in 3D
/** What it can do, in a video maker's words. */
const p3Facts = (m) => { const i = m.model_meta || {}, clips = (i.clips || []).length, has = (s) => (i.shapes || []).includes(s), own = clips ? " It has its own animation." : "";
  if (!i.bones) return "A thing: it moves as a whole." + own;
  if (!(i.joints || []).length) return "Its skeleton isn't one the player knows, so only its own animation plays.";
  const can = ["walks, waves and moves its arms and legs", has("mouth") ? "talks" : "", has("blink") ? "blinks" : ""].filter(Boolean);
  return `A character: it ${can.length > 1 ? can.slice(0, -1).join(", ") + " and " + can.at(-1) : can[0]}.${own}`; };
function p3Page(main) {
  const was = P3_OPEN.id; P3_OPEN.close();   // the page drawn again (something changed elsewhere): the open one opens again below
  const worlds = ADDONS["basic-world"], isWorld = (m) => !m.model, ms = (S.images || []).filter((x) => x.model || (worlds && (x.tags || []).includes("3d world")));
  const joints = (m) => (m.model_meta?.joints || []).length > 0;
  // (2026-12-22, a look on the owner's Mac) a tall model (a bow) is no more than 260 px high, so one card doesn't make its row 900 px tall
  const world = (m) => `<div class="ws-card card p3-card" data-id="${esc(m.id)}"><div class="p3-pic" data-ct="preview"><img src="/${esc(m.url)}" alt="" loading="lazy"></div>
      <b class="ws-name" data-tip="${esc(m.name)}">${esc(m.name)}</b><div class="muted" data-ct="details" style="font-size:var(--size-note)">A 3D world</div>
      <div class="row ws-acts" data-ct="actions" style="gap:6px;flex-wrap:wrap"><button type="button" class="small p3-walk">🧊 Walk around it</button><button type="button" class="ghost small p3-again">↻ Build another like this</button></div>${ctWhen(m)}</div>`;
  const card = (m) => isWorld(m) ? world(m) : `<div class="ws-card card p3-card" data-id="${esc(m.id)}">
      <div class="p3-pic" data-ct="preview"><img src="/${esc(m.preview_url || m.url)}" alt="" loading="lazy"></div>
      <div class="p3-view" hidden style="position:relative;width:min(100%, 220px, calc(260px * ${esc(String(m.model_meta?.aspect || 0.6))}));margin:0 auto;aspect-ratio:${esc(String(m.model_meta?.aspect || 0.6))};border-radius:var(--round-box)"></div>
      <b class="ws-name" data-tip="${esc(m.name)}">${esc(m.name)}</b>
      <div class="muted p3-info" data-ct="details" style="font-size:var(--size-note)">${esc(p3Facts(m))}</div>
      <div class="row ws-acts" data-ct="actions" style="gap:6px;flex-wrap:wrap"><button type="button" class="small p3-live" aria-expanded="false" data-tip="Draw it in 3D here: turn it and try its moves">▶ Open in 3D</button>
        ${m.character_spec && ADDONS["3d-characters"] ? `<button type="button" class="ghost small p3-edit" data-tip="Change it in the 3D character maker">✎ Edit</button>` : ""}<button type="button" class="ghost small p3-view-btn" data-tip="The side scenes see it from, and the preview picture its card shows">🧊 View angle and preview</button></div>
      <div class="row p3-tries" hidden style="gap:6px;flex-wrap:wrap"><select class="p3-clip" style="width:auto" aria-label="Its own animation"></select>
        ${P3_TEST_MOVES.map((t, k) => `<button type="button" class="ghost small p3-try" data-k="${k}">${esc(t.name)}</button>`).join("")}<button type="button" class="ghost small p3-talk">Talk</button><button type="button" class="ghost small p3-stop">Still</button></div>${ctWhen(m)}</div>`;
  const list = workshopCards("3d-player", ms, { card, wide: true, fields: [["preview", "Its preview picture"], ["angles", "Horizontal and vertical angle sliders (when it is open in 3D)"], ["details", "Skeleton and face shapes"], ["actions", "Buttons (open in 3D, view angle, edit)"]],
    filters: { all: ["All", () => true], people: ["With a skeleton (characters)", (m) => !isWorld(m) && joints(m)], things: ["Things (no skeleton the player knows)", (m) => !isWorld(m) && !joints(m)], ...(worlds ? { worlds: ["Worlds", isWorld] } : {}) },
    empty: "No 3D models yet: ⬆ Import a 3D model.", placeholder: "Search your 3D art…" });
  main.innerHTML = `<div class="row tb-toolbar p3-bar">
      <button type="button" class="ghost p3-import" data-tip="A 3D character from your Mac: a .glb file (one file with the body, its bones and its look)">⬆ Import a 3D model</button>
      <span class="p3-tools">${P3_TOOLS.map((t) => `<button type="button" class="ghost p3-tool" data-tool="${esc(t.id)}" data-tip="${esc(t.tip || "")}">${esc(t.label)}</button>`).join("")}<button type="button" class="ghost p3-tool" data-tool="prop" data-tip="Make a simple 3D prop (a sword, a wheel, a throne…) from sliders and save it as a 3D thing">🧱 Make a prop</button></span></div>
    <div class="card">${list.html}</div>`;
  list.wire();
  const of = (b) => ms.find((x) => x.id === b.closest(".p3-card").dataset.id), on = (sel, fn) => $$(sel, main).forEach((b) => { b.onclick = () => fn(of(b), b.closest(".p3-card"), b); });
  $$(".p3-tool", main).forEach((b) => b.onclick = () => (b.dataset.tool === "prop" ? p3PropMaker() : P3_TOOLS.find((t) => t.id === b.dataset.tool)?.open()));
  $(".p3-import", main).onclick = () => p3ImportDialog();
  on(".p3-edit", (m) => ADDONS["3d-characters"].build({ image: m }));   // (2026-12-25) the character maker is a tab of this page
  on(".p3-view-btn", (m) => p3ViewDialog(m));
  on(".p3-walk", (m) => worlds.walk({ image: m }));
  on(".p3-again", (m) => worlds.again(m));
  on(".p3-live", (m, card, b) => { const open = b.getAttribute("aria-expanded") === "true"; P3_OPEN.close(); if (!open) p3OpenCard(m, card, b); });
  if (was) $$(".p3-card", main).find((c) => c.dataset.id === was)?.querySelector(".p3-live")?.click();
}
/** One card's model, live in its place. */
async function p3OpenCard(m, card, button) {
  const view = $(".p3-view", card), pic = $(".p3-pic", card), tries = $(".p3-tries", card), info = $(".p3-info", card); let stage = null, live = true;
  P3_OPEN.id = m.id;
  P3_OPEN.close = () => { live = false; P3_OPEN.id = ""; P3_OPEN.close = () => {}; stage?.dispose(); view._psBar?.remove(); view.innerHTML = ""; view.hidden = tries.hidden = true; pic.hidden = false; button.textContent = "▶ Open in 3D"; button.setAttribute("aria-expanded", "false"); };
  const mine = P3_OPEN.close;
  button.textContent = "■ Close 3D"; button.setAttribute("aria-expanded", "true"); pic.hidden = true; view.hidden = false; info.textContent = "Loading…";
  try {
    stage = await PS3D.stage(view, { buffer: `/user-data/${m.model}`, view: m.model_meta?.view });
    if (!live || !card.isConnected) { stage.dispose(); if (live) mine(); return; }
    const turned = {}; PS3D.orbit(view, turned, () => stage.set(turned), { bar: info.parentElement });
    const i = stage.info, sel = $(".p3-clip", card); tries.hidden = false; info.textContent = p3Facts(m);
    sel.innerHTML = `<option value="">${i.clips.length ? "Its own animation…" : "No animation of its own"}</option>${i.clips.map((c) => `<option value="${esc(c.name)}">${esc(c.name || "clip")} (${c.seconds.toFixed(1)} s)</option>`).join("")}`;
    let t0 = performance.now();
    const play = (o) => { stage.set({ moves: o.moves || [], said: o.said || [], still: false }); t0 = performance.now(); };
    sel.onchange = () => { stage.set({ clip: sel.value }); t0 = performance.now(); };
    $$(".p3-try", card).forEach((b) => b.onclick = () => play({ moves: P3_TEST_MOVES[b.dataset.k].moves }));
    $(".p3-talk", card).onclick = () => play({ said: [{ start: 0, end: 600 }] }); $(".p3-stop", card).onclick = () => play({});
    const tick = () => { if (!live) return; if (!card.isConnected) { mine(); return; } stage.seek((performance.now() - t0) / 1000); requestAnimationFrame(tick); };
    requestAnimationFrame(tick);
  } catch (e) { info.textContent = "This model couldn't be shown: " + String(e?.message || e).slice(0, 200); }
}
