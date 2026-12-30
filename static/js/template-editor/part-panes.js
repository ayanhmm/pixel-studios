// ------------------------------------------------------------ The template editor: what one part's box holds (2026-12-27)
// Each part of a template (a layout, a background, a camera…) has the same three contents: which block it uses, that
// block's settings, and the instruction it gives. They're shown in the box beside Blocks, and for the layout in
// Staging → Layouts, so both can be open at once: data-for on the box says which part it is for (grid.js wires them).
const TPE_XB = "explainer_blocks";   // Blocks → Smart overlays: not a part of the template, a scene's own
// the parts that stand in another part's side menu (2026-12-27, owner: "merge big text and captions option into a single side tab, named text")
const MENU_OF = { transition: "camera", [TPE_STYLE]: "camera", captions: "big_text" };
// changed here: for a scene, other than its template; for a template, other than its block
const settingsOwn = ({ st, mode, base: t }, k) => mode === "scene" ? st.slots[k] !== t.slots[k] || !sameJson(st.settings[k] || {}, t.settings?.[k] || {}) : Object.keys(st.settings[k] || {}).length > 0;
const partOwn = (ed, k) => settingsOwn(ed, k) || (k === "sound" && (ed.mode === "scene" ? !sameJson(ed.st.sfx || [], ed.base.sfx || []) : !!(ed.st.sfx || []).length));
// a part's Settings tab: [key, label, icon, what it's for, changed?]; a change shows as " ·"
const settingsTab = (ed, k) => ["settings", `Settings${settingsOwn(ed, k) ? " ·" : ""}`];
// (2026-12-27, owner) an entry of Blocks that holds several parts has a name of its own; each part inside is named as in the Catalog (kindName)
const menuName = (k) => ({ background: "Backdrop", big_text: "Text", camera: "Camera" })[k] || kindName(k);
// (2026-12-27, owner: "merge the blocks, settings, instructions side menu into a single option", Camera's 'Cam tracker' and Backdrop's
// 'Kinetics') the side menu of Camera and of Backdrop: ["slot:tab it opens", name, icon, what it's for, changed?]; null: a part without one
function tpeSide(ed, menu) {
  const { st } = ed, scene = ed.mode === "scene", b = blockOf(st.slots.transition);
  if (menu === "camera") return [["camera:block", kindName("camera"), KIND_ICON.camera, "How the camera moves: its block, the block's settings and its instruction", partOwn(ed, "camera")],
    ["transition:block", esc(kindName("transition")), KIND_ICON.transition, `How this scene goes into the next${b ? `: ${b.name}` : ""}`, partOwn(ed, "transition")],
    [TPE_STYLE + ":", "Video style", lineIcon("filmstrip", 18), tpeStyleTip(st, scene), tpeStyleOwn(st)]];
  if (menu === "big_text") return [[scene ? "big_text:words" : "big_text:block", kindName("big_text"), KIND_ICON.big_text, "The scene's big words: what they say, their block, its settings and its instruction", partOwn(ed, "big_text") || (scene && (st.on_screen_text || "") !== (ed.words0 ?? st.on_screen_text ?? ""))],
    [scene ? "captions:words" : "captions:block", kindName("captions"), KIND_ICON.captions, "The words shown as they're spoken: what they say, their block, its settings and its instruction", partOwn(ed, "captions") || (scene && !!captionWords(st))]];
  if (menu !== "background") return null;
  return [["background:block", kindName("background"), "▦", "How the background moves: its block, the block's settings and its instruction", partOwn(ed, "background")],
    ...(scene ? [["background:scene", "Background", "🖼", "This scene's own picture, video or 3D scene"]] : []),
    ["background:motion", "Atmosphere", "❄", "Movement drawn over the picture: snow, light, mist…"],
    ["background:elements", kindName("bg_element"), KIND_ICON.bg_element, "Things moving in the background: birds, a flag, a lamp…"]];
}
// What can play alone: the part open in Blocks, and the layout while Staging shows Layouts ("" = the whole)
const soloOnes = (ui) => ["", ...new Set([...(TPL_SLOTS.includes(ui.slot) ? [ui.slot] : []), ...(ui.stab === "layout" ? ["layout"] : [])])];
const soloPart = (ui) => !ui.solo ? "" : soloOnes(ui).includes(ui.solo) ? ui.solo : ui.solo !== "layout" && TPL_SLOTS.includes(ui.slot) ? ui.slot : "";   // (playing one part alone goes on with the next part opened)
// Block, Settings and Instruction of part k, `open` the one shown
function partPanes(ed, k, open, needs) {
  const { st, ro } = ed, scene = ed.mode === "scene", t = ed.base, b0 = blockOf(st.slots[k]), off = offBlock(k), own = partOwn(ed, k), where = scene ? "this scene" : "this template";
  const note = (x) => `<div class="muted" style="font-size:var(--size-small);margin:6px 0">${x}</div>`, pane = (key, html) => `<div class="tpe-ip" data-ip="${key}" ${open === key ? "" : "hidden"}>${html}</div>`;
  return (k === "big_text" && scene ? pane("words", wordingPane(ed)) : k === "captions" && scene ? pane("words", captionWordingPane(ed)) : "") + pane("block", `${note(`${esc(kindNote(k))} ${fromCatalog(k, { card: st.slots[k] })}`)}
      <div class="tpe-blocks">${TPL().blocks.filter((x) => x.kind === k).map((x) => `<button type="button" class="tpe-blk ${x.id === st.slots[k] ? "on" : ""}" data-blk="${esc(x.id)}" aria-pressed="${x.id === st.slots[k]}" ${ro ? "disabled" : ""} data-tip="${esc(x.note || "")}"><b>${esc(x.name)}</b><span class="muted">${x.builtin ? "built in" : "yours"}${x.custom ? " · own movement" : ""}${off && x.id === off.id ? " · off" : ""}${scene && x.id === t.slots[k] ? " · the template's" : ""}</span></button>`).join("")}</div>
      <div class="row" style="gap:6px;flex-wrap:wrap;margin-top:8px">
        ${!scene && b0 && !b0.builtin ? `<button type="button" class="ghost small tpe-edit-blk" data-tip="Change the block itself (every template that uses it changes)">✎ Edit this block</button>` : ""}
        ${!scene && b0 ? `<button type="button" class="ghost small tpe-own-blk" data-tip="A copy of this block, yours to change: settings and a movement of its own">⧉ Make my own block from it</button>` : ""}
        ${off && !ro && st.slots[k] !== off.id ? `<button type="button" class="ghost small tpe-off" data-tip="Use “${esc(off.name)}”">Turn this part off${scene ? " in this scene" : ""}</button>` : ""}
        ${scene && own && !ro ? `<button type="button" class="ghost small tp-reset" data-slot="${k}">↺ This part as the template</button>` : ""}
      </div>`)
    + pane("settings", `${note(`${esc(b0?.name || "")}: its settings for ${where} (the block itself stays as it is).`)}
      ${b0 ? blockSettingsFields(b0, st.settings[k] || {}, `data-ts-${k}`, ro, ed.ownPics ? ed.ownPics() : null) : ""}
      ${k === "sound" ? trackHeard(ed, b0, st.settings[k] || {}) : ""}
      ${k === "camera" && CAM_WHEN.includes(b0?.motion) ? camWhenFields(ed, needs) : ""}
      ${own && !ro ? `<button type="button" class="ghost small tp-reset" data-slot="${k}" style="margin-top:8px">↺ ${scene ? "This part as the template" : "The block's own settings"}</button>` : ""}`)
    + pane("instr", `${note(`What a renderer (or an AI model) follows for this part, with ${where}'s values.`)}<pre class="tp-instr tpe-instr-part"></pre>`);
}
// (2026-12-27, owner: the Scene tab's On-screen text, moved here) Text → Title text → Wording: what a scene's big words say. Part of the
// draft like the rest of the editor: it plays as you type and is kept with Save for this scene.
function wordingPane({ st, ro }) {
  const off = blockOf(st.slots.big_text)?.motion === "none";
  return `<div class="muted" style="font-size:var(--size-small);margin:6px 0">The words shown big in this scene. Empty: none.</div>
    <input class="tpe-wording" maxlength="300" value="${esc(st.on_screen_text || "")}" placeholder="Big words to show, if any" aria-label="Wording" ${ro ? "disabled" : ""}>
    ${off ? `<div class="tp-check" style="margin-top:8px">⚠ This scene's Title text block shows nothing: pick another one in Block to see these words.</div>` : ""}`;
}
// the "?" beside a part's name at the top of its box, where the name alone doesn't say enough
const PART_HELP = { [TPE_XB]: "Quizzes, timelines, charts, comic panels, maps and Manim clips drawn over this scene, up to 3. Each comes in at a moment of the scene: its start, a word… Which is in front: Staging → Layers.", captions: "Captions are the words of the scene shown on the video as they're spoken, a few at a time, usually near the bottom. Title text is different: big words that stand on their own. Wording says what they say (the narration, or words of your own), Block picks how they move (word by word, karaoke, subtitles), and Settings holds their font, size, colour and place. Setup → Subtitles turns them off for the whole video." };
// Two tabs, Block and Instruction, over what has no block of its own to set up here (Background, Atmosphere, Ambient motion, Video style,
// Smart overlays). part: which instruction it is (instructions.js)
function withInstruction(ed, part, label, html) {
  const open = ed.ui.instr ? "instr" : "block", pane = (k, x) => `<div class="tpe-ap" data-ap="${k}" ${open === k ? "" : "hidden"}>${x}</div>`;
  return tabBar([["block", "Block"], ["instr", "Instruction"]], open, { attr: "atab", cls: "imp-tabs tpe-itabs", label })
    + pane("block", html) + pane("instr", `<div class="muted" style="font-size:var(--size-small);margin:6px 0">What a renderer (or an AI model) follows for this part, with ${ed.mode === "scene" ? "this scene" : "this template"}'s values.</div><pre class="tp-instr tpe-instr-part" data-part-of="${part}"></pre>`);
}
// Staging → Layouts: the layout part, with its own row of tabs
function layoutPane(ed, needs) {
  const open = ["settings", "instr"].includes(ed.ui.ltab) ? ed.ui.ltab : "block";
  return `<div data-for="layout">${tabBar([["block", "Block"], settingsTab(ed, "layout"), ["instr", "Instruction"]], open, { attr: "ltab", cls: "imp-tabs tpe-itabs", label: kindName("layout") })}${partPanes(ed, "layout", open, needs)}</div>`;
}
// A moving camera's start (2026-12-01): at its seconds, or at a moment of the scene (the moments sounds and actions use)
// plus seconds after it.
function camWhenFields(ed, needs) {
  const v = ed.st.settings.camera || {}, w = v.when || "", d = ed.ro ? "disabled" : "", groups = sfxMoments(ed.st, needs, ed.words || ed.ui?.words || [], ed.ui?.varMoments || [], ed.ui?.marks);
  const known = new Set(groups.flatMap(([, xs]) => xs.map(([k]) => k)));
  return `<div class="ss-grid" style="margin-top:8px"><label>Starts ${help("At its seconds (Delay above), or at a moment of the scene: a word, a character's action (its hit is a little after it starts: add seconds), a path's end… It then follows the real voice, so it lands on the word even when the voice is slower or faster than guessed. If the moment isn't in the scene (no word 7, an action taken out), it uses its seconds and the scene's page says so.")}</label>
    <select class="cam-when" ${d} aria-label="When the camera starts"><option value="" ${w ? "" : "selected"}>At its seconds</option>${w && !known.has(w) ? `<option value="${esc(w)}" selected>${esc(w)}</option>` : ""}${groups.map(([g, xs]) => `<optgroup label="${esc(g)}">${optionList(xs, w)}</optgroup>`).join("")}</select>
    <label>After the moment</label><span class="row" style="gap:6px"><input type="number" class="cam-off" min="-5" max="30" step="0.05" value="${v.offset ?? ""}" placeholder="0" ${w ? "" : "disabled"} ${d} style="width:90px" title="Seconds after that moment (before it: negative)"> s</span></div>`;
}

// (2026-12-19, owner; under Blocks since 2026-12-27) Blocks → 📊 Smart overlays: a scene's own blocks (quizzes, timelines, charts, comic panels, maps,
// Manim clips), drawn by the smart overlays add-on into this box (sceneTplDialog's fill, template-editor/save.js). A
// template's own page has none to set: they belong to each scene.
// without the Smart overlays add-on: who to ask, in its box (no disappearing features)
function xbMissingCard(host) {
  host.innerHTML = `<div class="xb-missing card nofold" style="margin:6px 0"><b>Smart overlays is an add-on that isn't installed here.</b><div class="muted" style="margin-top:4px">${esc(typeof ADDON_ASK === "string" ? ADDON_ASK : "Contact the app administrator to get it.")}</div><button type="button" class="ghost small" style="margin-top:6px">More about it</button></div>`;
  $("button", host).onclick = () => needAddOn("explainer-blocks");
}
function xbStagePane(scene) {
  if (!scene) return `<div class="muted" style="font-size:var(--size-small);margin:8px 0">Smart overlays belong to each scene, not to a template: open a scene's template editor (the box under its video in the Clips editor) → Blocks → 📊 Smart overlays.</div>`;
  return `<div class="stp-host xb-host" data-nodirty data-host="xb"></div>`;
}
