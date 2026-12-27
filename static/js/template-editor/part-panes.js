// ------------------------------------------------------------ The template editor: what one part's box holds (2026-12-27)
// Each part of a template (a layout, a background, a camera…) has the same three contents: which block it uses, that
// block's settings, and the instruction it gives. They're shown in the box beside Blocks, and for the layout in
// Staging → Layouts, so both can be open at once: data-for on the box says which part it is for (grid.js wires them).
const TPE_XB = "explainer_blocks";   // Blocks → Explainer blocks: not a part of the template, a scene's own
const CAMERA_GROUP = ["camera", "transition", TPE_STYLE];   // what stands in Camera's side menu
// changed here: for a scene, other than its template; for a template, other than its block
const settingsOwn = ({ st, mode, base: t }, k) => mode === "scene" ? st.slots[k] !== t.slots[k] || !sameJson(st.settings[k] || {}, t.settings?.[k] || {}) : Object.keys(st.settings[k] || {}).length > 0;
const partOwn = (ed, k) => settingsOwn(ed, k) || (k === "sound" && (ed.mode === "scene" ? !sameJson(ed.st.sfx || [], ed.base.sfx || []) : !!(ed.st.sfx || []).length));
// a part's Settings tab: [key, label, icon, what it's for, changed?]; in a side menu the change shows as a dot, in a row as " ·"
const settingsTab = (ed, k, side = k === "background" || k === "camera") => ["settings", `Settings${settingsOwn(ed, k) && !side ? " ·" : ""}`, "⚙", `The block's settings, for ${ed.mode === "scene" ? "this scene" : "this template"} only`, settingsOwn(ed, k)];
// What can play alone: the part open in Blocks, and the layout while Staging shows Layouts ("" = the whole)
const soloOnes = (ui) => ["", ...new Set([...(TPL_SLOTS.includes(ui.slot) ? [ui.slot] : []), ...(ui.stab === "layout" ? ["layout"] : [])])];
const soloPart = (ui) => !ui.solo ? "" : soloOnes(ui).includes(ui.solo) ? ui.solo : ui.solo !== "layout" && TPL_SLOTS.includes(ui.slot) ? ui.slot : "";   // (playing one part alone goes on with the next part opened)
// Block, Settings and Instruction of part k, `open` the one shown
function partPanes(ed, k, open, needs) {
  const { st, ro } = ed, scene = ed.mode === "scene", t = ed.base, b0 = blockOf(st.slots[k]), off = offBlock(k), own = partOwn(ed, k), where = scene ? "this scene" : "this template";
  const note = (x) => `<div class="muted" style="font-size:var(--size-small);margin:6px 0">${x}</div>`, pane = (key, html) => `<div class="tpe-ip" data-ip="${key}" ${open === key ? "" : "hidden"}>${html}</div>`;
  return pane("block", `${note(esc(kindNote(k)))}
      <div class="tpe-blocks">${TPL().blocks.filter((x) => x.kind === k).map((x) => `<button type="button" class="tpe-blk ${x.id === st.slots[k] ? "on" : ""}" data-blk="${esc(x.id)}" aria-pressed="${x.id === st.slots[k]}" ${ro ? "disabled" : ""} data-tip="${esc(x.note || "")}"><b>${esc(x.name)}</b><span class="muted">${x.builtin ? "built in" : "yours"}${x.custom ? " · own movement" : ""}${off && x.id === off.id ? " · off" : ""}${scene && x.id === t.slots[k] ? " · the template's" : ""}</span></button>`).join("")}</div>
      <div class="row" style="gap:6px;flex-wrap:wrap;margin-top:8px">
        ${!scene && b0 && !b0.builtin ? `<button type="button" class="ghost small tpe-edit-blk" data-tip="Change the block itself (every template that uses it changes)">✎ Edit this block</button>` : ""}
        ${!scene && b0 ? `<button type="button" class="ghost small tpe-own-blk" data-tip="A copy of this block, yours to change: settings and a movement of its own">⧉ Make my own block from it</button>` : ""}
        ${off && !ro && st.slots[k] !== off.id ? `<button type="button" class="ghost small tpe-off" data-tip="Use “${esc(off.name)}”">Turn this part off${scene ? " in this scene" : ""}</button>` : ""}
        ${scene && own && !ro ? `<button type="button" class="ghost small tp-reset" data-slot="${k}">↺ This part as the template</button>` : ""}
      </div>`)
    + pane("settings", `${note(`${esc(b0?.name || "")}: its settings for ${where} (the block itself stays as it is).`)}
      ${b0 ? blockSettingsFields(b0, st.settings[k] || {}, `data-ts-${k}`, ro, ed.ownPics ? ed.ownPics() : null) : ""}
      ${k === "camera" && CAM_WHEN.includes(b0?.motion) ? camWhenFields(ed, needs) : ""}
      ${own && !ro ? `<button type="button" class="ghost small tp-reset" data-slot="${k}" style="margin-top:8px">↺ ${scene ? "This part as the template" : "The block's own settings"}</button>` : ""}`)
    + pane("instr", `${note(`What a renderer (or an AI model) follows for this part, with ${where}'s values.`)}<pre class="tp-instr tpe-instr-part"></pre>`);
}
// Staging → Layouts: the layout part, with its own row of tabs
function layoutPane(ed, needs) {
  const open = ["settings", "instr"].includes(ed.ui.ltab) ? ed.ui.ltab : "block";
  return `<div data-for="layout">${tabBar([["block", "Block"], settingsTab(ed, "layout").slice(0, 2), ["instr", "Instruction"]], open, { attr: "ltab", cls: "imp-tabs tpe-itabs", label: kindName("layout") })}${partPanes(ed, "layout", open, needs)}</div>`;
}
// A moving camera's start (2026-12-01): at its seconds, or at a moment of the scene (the moments sounds and actions use)
// plus seconds after it.
function camWhenFields(ed, needs) {
  const v = ed.st.settings.camera || {}, w = v.when || "", d = ed.ro ? "disabled" : "", groups = sfxMoments(ed.st, needs, ed.words || ed.ui?.words || [], ed.ui?.varMoments || []);
  const known = new Set(groups.flatMap(([, xs]) => xs.map(([k]) => k)));
  return `<div class="ss-grid" style="margin-top:8px"><label>Starts ${help("At its seconds (Delay above), or at a moment of the scene: a word, a character's action (its hit is a little after it starts: add seconds), a path's end… It then follows the real voice, so it lands on the word even when the voice is slower or faster than guessed. If the moment isn't in the scene (no word 7, an action taken out), it uses its seconds and the scene's page says so.")}</label>
    <select class="cam-when" ${d} aria-label="When the camera starts"><option value="" ${w ? "" : "selected"}>At its seconds</option>${w && !known.has(w) ? `<option value="${esc(w)}" selected>${esc(w)}</option>` : ""}${groups.map(([g, xs]) => `<optgroup label="${esc(g)}">${optionList(xs, w)}</optgroup>`).join("")}</select>
    <label>After the moment</label><span class="row" style="gap:6px"><input type="number" class="cam-off" min="-5" max="30" step="0.05" value="${v.offset ?? ""}" placeholder="0" ${w ? "" : "disabled"} ${d} style="width:90px" title="Seconds after that moment (before it: negative)"> s</span></div>`;
}

// (2026-12-19, owner; under Blocks since 2026-12-27) Blocks → 📊 Explainer blocks: a scene's own blocks (quizzes, timelines, charts, comic panels, maps,
// Manim clips), drawn by the explainer blocks add-on into this box (sceneTplDialog's fill, template-editor/save.js). A
// template's own page has none to set: they belong to each scene.
// without the Explainer blocks add-on: who to ask, in its box (no disappearing features)
function xbMissingCard(host) {
  host.innerHTML = `<div class="xb-missing card nofold" style="margin:6px 0"><b>Explainer blocks is an add-on that isn't installed here.</b><div class="muted" style="margin-top:4px">${esc(typeof ADDON_ASK === "string" ? ADDON_ASK : "Contact the app administrator to get it.")}</div><button type="button" class="ghost small" style="margin-top:6px">More about it</button></div>`;
  $("button", host).onclick = () => needAddOn("explainer-blocks");
}
function xbStagePane(scene) {
  if (!scene) return `<div class="muted" style="font-size:var(--size-small);margin:8px 0">Explainer blocks belong to each scene, not to a template: open a scene's template editor (the box under its video in the Clips editor) → Blocks → 📊 Explainer blocks.</div>`;
  return `<div class="stp-host xb-host" data-nodirty data-host="xb"></div>`;
}
