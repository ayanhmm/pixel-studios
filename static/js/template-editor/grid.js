// ------------------------------------------------------------ The template editor: one component, two places
// A template's own page and one scene's template pop-up (✎ Change the template for this scene only) are the same editor:
// the parts on the left (each part's block, Camera with Transitions and Video style, 🔊 Sound with its SFX, 📊 Explainer blocks; 🎭 Staging below: Layouts, Cast, Layers, Element-wise), the screen in the middle, the chosen part on the
// right. ed = {mode: "template" | "scene", st: the draft {slots, settings, cast, sfx, needs_own…}, base: the template (a
// scene's), ro, ui: its own view state {slot, itab, solo, ctab, ccomp}, content(): pictures and words to show (null: sample
// pictures), words: a scene's spoken words, layers: a scene's own layers {read, put, changed}, redraw(), changed()}.
const tplNeeds = (st) => { const l = blockOf(st.slots.layout), b = blockOf(st.slots.background), x = blockOf(st.slots.big_text); const textOnly = !!l?.needs?.text;
  return { characters: l?.needs?.characters ?? 0, place: b?.needs?.place === false ? "none" : textOnly ? "optional" : "required", text: x?.motion === "none" ? "none" : textOnly ? "required" : "optional" }; };
const sameJson = (a, b) => JSON.stringify(a ?? null) === JSON.stringify(b ?? null);
// a scene's draft: its template with the scene's own parts, settings, cast and SFX on top
function sceneDraft(t, c) {
  const ov = c.overrides || {}, ts = c.template_settings || {};
  return { slots: { ...t.slots, ...ov }, settings: Object.fromEntries(TPL_SLOTS.map((k) => [k, ov[k] ? { ...(ts[k] || {}) } : { ...(t.settings?.[k] || {}), ...(ts[k] || {}) }]).filter(([, v]) => Object.keys(v).length)),
    cast: JSON.parse(JSON.stringify(castWithLayers(c.cast, t.cast) || null)), sfx: JSON.parse(JSON.stringify(c.sfx ?? t.sfx ?? [])), elements: JSON.parse(JSON.stringify(c.elements ?? t.elements ?? [])), needs_own: { ...(t.needs_own || {}) },
    bg_motion: [...(Array.isArray(c.bg?.motion) ? c.bg.motion : c.bg?.motion ? [c.bg.motion] : t.bg_motion || [])],
    video_style: c.video_style || "", video_style_settings: { ...(c.video_style_settings || {}) } };   // (2026-12-27) the scene's own video style, else its template's (template-editor/video-style.js)
}
// … and back: only what differs from its template is kept on the scene
function sceneDiff(t, st) {
  // the cast's text and caption places are the template's (a scene moves its own in its Layers, kept in images.layers)
  const noL = (x) => { if (!x) return null; const { layers, ...rest } = x; return Object.keys(rest).length ? rest : null; };
  const overrides = {}, template_settings = {};
  TPL_SLOTS.forEach((k) => {
    const cur = st.settings[k] || {};
    if (st.slots[k] !== t.slots[k]) { overrides[k] = st.slots[k]; if (Object.keys(cur).length) template_settings[k] = { ...cur }; return; }
    const base = t.settings?.[k] || {}, b = blockOf(st.slots[k]), d = {};
    Object.entries(cur).forEach(([key, v]) => { if (v !== base[key]) d[key] = v; });
    Object.keys(base).forEach((key) => { if (!(key in cur)) d[key] = (b?.settings || []).find((x) => x.key === key)?.default; });   // set back to the block's own
    if (Object.keys(d).length) template_settings[k] = d;
  });
  return { overrides, template_settings, cast: sameJson(noL(st.cast), noL(t.cast)) ? null : noL(st.cast), sfx: sameJson(st.sfx || [], t.sfx || []) ? null : st.sfx || [], elements: sameJson(st.elements || [], t.elements || []) ? null : st.elements || [] };
}
const insideHead = (t) => (t ? `${t[2]} ${esc(t[1])}` : "");   // the contents box's heading: the tab it shows
function tplEditorGrid(ed) {
  const { st, ro, ui } = ed, scene = ed.mode === "scene", t = ed.base, needs = tplNeeds(st);
  ui.isScene = scene;
  // the scene pop-up knows each cast member's picture: its Visibility lists that picture's own parts (2026-12-01)
  ui.picRig = (kind, i) => { const c0 = ed.content?.(), u = kind === "char" ? c0?.chars?.[i] : c0?.things?.[i], url = typeof u === "string" ? u : u?.url;
    const im = url && (S.images || []).find((y) => url === "/" + y.url || url.endsWith("/" + y.url)); return im?.rig?.length ? im.rig : null; };
  ui.picShown = (kind, i) => { const key = `${kind === "char" ? "characters" : "things"}.${i}`, c0 = ed.content?.(), u = (kind === "char" ? c0?.chars : c0?.things)?.[i], url = typeof u === "string" ? u : u?.url;
    return url ? { url, name: (ed.layers?.nameOf?.(key) || "").replace(/^\S+ /, "") } : null; };   // a scene's picture and its name, for Element-wise's cards
  ui.picType = (kind, i) => { const c0 = ed.content?.(), u = kind === "char" ? c0?.chars?.[i] : c0?.things?.[i], url = typeof u === "string" ? u : u?.url;
    if (!url) return "";   // no picture known (a template): both types are offered
    const im = (S.images || []).find((y) => url === "/" + y.url || url.endsWith("/" + y.url));
    return URL_MODEL[url] || im?.model ? "3d" : im ? pictureType(im) || "none" : /\.svg(\?|$)/i.test(url) ? "rigged-2d" : ""; };
  // (2026-12-08, owner) Cast and Layers are one part, 🎭 Staging, with three tabs: Cast (how many), Layers (where each
  // ends up, in front or behind, which parts show), Element-wise (one at a time: its Motion and Moves). Old names lead there.
  // (2026-12-24, owner) Staging is no longer a part in the list: its section is always shown under the three panes. Old names lead to its tabs, down its side.
  // (2026-12-27, owner: "move the layouts choice from the blocks tab to the staging tab and explainer blocks choice from
  // staging to blocks") Layouts is Staging's first tab, Explainer blocks the last of Blocks; the old places lead to the new ones
  const old = { character: "element", things: "element", cast: ui.stab || "cast", layers: "layers", staging: ui.stab, layout: "layout" };
  if (ui.slot in old) { ui.stab = old[ui.slot]; ui.slot = "background"; }
  if (ui.stab === "xb") { ui.slot = TPE_XB; ui.stab = "cast"; }
  if (ui.slot === "sfx") { ui.slot = "sound"; ui.itab = "sfx"; }   // (2026-12-02) SFX is a tab of 🔈 Sound
  if (!TPL_SLOTS.includes(ui.slot) && ui.slot !== TPE_STYLE && ui.slot !== TPE_XB) ui.slot = "background";
  if (!STAGE_TABS.some(([k]) => k === ui.stab)) ui.stab = "layout";
  // (2026-12-27, owner: "video style, transitions options inside the camera option") Camera's side menu holds its own tabs, then
  // Transitions and Video style (template-editor/video-style.js), which isn't a part: ui.slot says which of the three is open
  const vstOn = ui.slot === TPE_STYLE, xbOn = ui.slot === TPE_XB, k0 = vstOn ? "camera" : xbOn ? "background" : ui.slot, menu = xbOn ? TPE_XB : CAMERA_GROUP.includes(ui.slot) ? "camera" : k0, lyOn = ui.stab === "layers";
  const own = (k) => partOwn(ed, k), menuOwn = (k) => own(k) || (k === "camera" && (own("transition") || tpeStyleOwn(st)));
  const ownBadge = (on) => on ? `<span class="badge ${scene ? "ready" : ""}" data-tip="${scene ? "Changed for this scene" : "Its settings changed for this template"}">${scene ? "this scene" : "own"}</span>` : "";
  // (2026-12-01) headings only; the block it uses (or what it holds) shows on hover
  const part = (k) => { const b = blockOf(st.slots[k]); return `<button type="button" class="tpe-part ${k === menu ? "on" : ""} ${menuOwn(k) ? "own" : ""}" data-part="${k}" aria-pressed="${k === menu}" data-tip="${esc(kindName(k))}: ${esc(b?.name || "?")}${b?.description ? `, ${esc(b.description)}` : ""}${k === "camera" ? " (with Transitions and Video style)" : ""}${menuOwn(k) ? (scene ? " (changed for this scene)" : " (its settings changed for this template)") : ""}${b && !b.builtin ? " (a block of yours)" : ""}">
      <span class="tpe-ic">${KIND_ICON[k]}</span><span class="tpe-txt"><b>${esc(kindName(k))}</b></span></button>`; };
  const castOwn = scene ? !sameJson(st.cast, t.cast) : !!st.cast, lyOwn = scene ? !!Object.keys(ed.layers?.all() || {}).length : castLaid(st.cast), sfxOwn = scene ? !sameJson(st.sfx || [], t.sfx || []) : !!(st.sfx || []).length;
  const itab = (["elements", "motion", "scene"].includes(ui.itab) && k0 !== "background") || (ui.itab === "scene" && !scene) || (ui.itab === "sfx" && k0 !== "sound") ? "block" : ui.itab || "block";
  // the chosen part's own tabs: [key, label, icon, what it's for, changed?]
  const itabs = [["block", "Block", "▦", "Which block this part uses"], settingsTab(ed, k0),
    ...(k0 === "background" && scene ? [["scene", "This scene's", "🖼", "This scene's own picture, video or 3D scene"]] : []),
    ...(k0 === "background" ? [["motion", `Motion on top${(st.bg_motion || []).length ? ` · ${st.bg_motion.length}` : ""}`, "❄", "Movement drawn over the picture: snow, light, mist…"], ["elements", `Elements${(st.elements || []).length ? ` · ${st.elements.length}` : ""}`, KIND_ICON.bg_element, "Things moving in the background: birds, a flag, a lamp…"]] : []),
    ...(k0 === "sound" ? [["sfx", `SFX${(st.sfx || []).length ? ` · ${st.sfx.length}` : ""}`]] : []), ["instr", "Instruction", "≡", "What a renderer or an AI model follows for this part"]];
  // (2026-12-26, owner: "the templates editor > backgrounds tab, lets change its layout to left tab + contents box as well") Backgrounds has six
  // tabs: they stand down its side, like Blocks and Staging, and the picked one's contents have a box of their own
  // (2026-12-27, owner: "change the camera option to side menu based layout like backgrounds tab") and so do Camera's
  const camOn = menu === "camera", sided = !xbOn && (k0 === "background" || camOn);
  const side = !camOn ? itabs.map((x) => [`data-itab="${x[0]}"`, x[0] === itab, x]) : (() => {
    const cam = (x) => [k0 === "camera" && !vstOn ? `data-itab="${x[0]}"` : `data-part="camera" data-cam="${x[0]}"`, k0 === "camera" && !vstOn && x[0] === itab, x];
    const b = blockOf(st.slots.transition);
    return [cam(["block", "Block", "▦", "Which block this part uses"]), cam(settingsTab(ed, "camera", true)),
      [`data-part="transition"`, k0 === "transition", ["", esc(kindName("transition")), KIND_ICON.transition, `How this scene goes into the next${b ? `: ${b.name}` : ""}`, own("transition")]],
      [`data-part="${TPE_STYLE}"`, vstOn, ["", "Video style", lineIcon("filmstrip", 18), tpeStyleTip(st, scene), tpeStyleOwn(st)]],
      cam(["instr", "Instruction", "≡", "What a renderer or an AI model follows for this part"])];
  })(), sideName = camOn ? "camera" : k0;
  // (2026-12-24, owner) Staging looks like Blocks above it: its four parts down the side, the picked one in the middle
  const stageTab = STAGE_TABS.find(([k]) => k === ui.stab), stageOwn = { layout: own("layout"), cast: castOwn, layers: lyOwn };
  return `<div class="tpe-wrap"><div class="tpe-grid">
      <aside class="tpe-parts card"><div class="re-pane-h" data-tip="${scene ? "This scene's template, part by part: change any of it for this scene only (the template stays as it is). A part with a dot is changed here." : "A template is one block for each part of a scene. Click a part to choose its block and change its settings on the right, for this template only (the block itself stays as it is). A part with a dot is changed for this template."}">Blocks</div>
        ${TPL_SLOTS.filter((k) => !["layout", "character", "things", "transition"].includes(k)).map(part).join("")}
        <button type="button" class="tpe-part ${xbOn ? "on" : ""}" data-part="${TPE_XB}" aria-pressed="${xbOn}" data-tip="A scene's quizzes, timelines, charts, maps and Manim clips"><span class="tpe-ic">📊</span><span class="tpe-txt"><b>Explainer blocks</b></span></button></aside>
      <section class="tpe-stage">${lyOn ? `<div class="tp-pv tp-big tpe-ly on"><div class="tp-stage ly-stage" tabindex="0" aria-label="The scene: drag a character or thing to move it"></div></div>
        <div class="row" style="gap:6px;justify-content:center;margin-top:8px"><button type="button" class="ghost small ly-play" data-tip="Play it with these layers">▶ Play</button><span class="muted" style="font-size:var(--size-small)">held when all are in, before anyone leaves${scene ? "" : " · sample pictures"}</span></div>` : `${previewBox("tp-big")}<div class="row" style="gap:6px;justify-content:center;margin-top:8px" role="group" aria-label="What plays">
          ${soloOnes(ui).map((k) => `<button type="button" class="tog small tpe-solo" aria-pressed="${soloPart(ui) === k}" data-solo="${k}">${k ? `${KIND_ICON[k]} ${esc(kindName(k))} only` : `The whole ${scene ? "scene" : "template"}`}</button>`).join("")}</div>
        <div class="re-stage-note">▶ plays it ${scene ? "with this scene's pictures and words" : "with sample pictures; scenes use their own characters and place"}${(st.sfx || []).length ? ", and its sounds" : ""}.</div>`}</section>
      ${sided ? `<div class="tpe-sided"><aside class="tpe-parts card tpe-iside" role="tablist" aria-orientation="vertical" aria-label="${esc(kindName(sideName))}"><div class="re-pane-h">${esc(kindName(sideName))}</div>${side.map(([at, on, [, l, icon, tip, own1]]) => `<button type="button" class="tpe-part ${on ? "on" : ""} ${own1 ? "own" : ""}" role="tab" aria-selected="${on}" ${at} data-tip="${esc(tip)}"><span class="tpe-ic">${icon}</span><span class="tpe-txt"><b>${l}</b></span></button>`).join("")}</aside>` : ""}
      ${vstOn ? tpeStyleInsp() : xbOn ? `<aside class="tpe-insp card"><div class="re-pane-h tpe-insp-h">📊 Explainer blocks</div><div class="tpe-pane">${xbStagePane(scene)}</div></aside>` : `<aside class="tpe-insp card">
        <div class="re-pane-h tpe-insp-h">${sided && k0 !== "transition" ? insideHead(itabs.find(([k]) => k === itab)) : `${KIND_ICON[k0]} ${esc(kindName(k0))}`}</div>
        <div class="tpe-pane" data-tpe="part" data-for="${k0}">
          ${sided && k0 !== "transition" ? "" : tabBar(itabs.map(([k, l]) => [k, l]), itab, { attr: "itab", cls: "imp-tabs tpe-itabs", label: kindName(k0) })}
          ${partPanes(ed, k0, itab, needs)}
          ${k0 === "background" && scene ? `<div class="tpe-ip" data-ip="scene" ${itab === "scene" ? "" : "hidden"}><div class="muted" style="font-size:var(--size-small);margin:6px 0">This scene's own background: a picture (its place), a video or a 3D scene, or the scene before's. Saved at once (the rest of this pop-up waits for Save).</div><div class="stp-host" data-nodirty data-host="bg"></div></div>` : ""}
          ${k0 === "background" ? `<div class="tpe-ip" data-ip="motion" ${itab === "motion" ? "" : "hidden"}>${bgMotionPanel(ed)}</div>` : ""}
          ${k0 === "background" ? `<div class="tpe-ip" data-ip="elements" ${itab === "elements" ? "" : "hidden"}>${elementsPanel(ed)}</div>` : ""}
          ${k0 === "sound" ? `<div class="tpe-ip" data-ip="sfx" ${itab === "sfx" ? "" : "hidden"}><div class="muted" style="font-size:var(--size-small);margin:6px 0">Sound effects pinned to moments: when someone comes in, goes out, moves, or on a word.</div>${sfxPanel(ed, needs)}</div>` : ""}</div>
      </aside>`}${sided ? "</div>" : ""}
    </div>
    <section class="tpe-staging">
      <aside class="tpe-parts card stage-side" role="tablist" aria-orientation="vertical" aria-label="Staging"><div class="re-pane-h">Staging</div>
        ${STAGE_TABS.map(([k, name, icon, tip]) => `<button type="button" class="tpe-part ${k === ui.stab ? "on" : ""} ${stageOwn[k] ? "own" : ""}" role="tab" aria-selected="${k === ui.stab}" data-stab="${k}" data-tip="${esc(tip)}"><span class="tpe-ic">${icon}</span><span class="tpe-txt"><b>${name}</b></span></button>`).join("")}</aside>
      <div class="stage-main card" role="tabpanel" aria-label="${stageTab[1]}">
      <div class="re-pane-h">${stageTab[2]} ${stageTab[1]} ${help("Who is in a scene made with this template and how each is staged. Layouts: which layout the scene uses. Cast: how many characters and things. Layers: where each one ends up and which is in front (drag them on the screen), and which of its parts show. Element-wise: one character or thing at a time, how it comes in, moves across and goes out (Motion) and what its body does (Moves).")}
        <span class="muted tpe-needs-line">Needs: ${esc(needsText({ ...needs, ...(Array.isArray(st.cast?.characters) ? { characters: st.cast.characters.length } : {}), ...(st.needs_own || {}) }))}${castOwn || lyOwn ? ` ${ownBadge(true)}` : ""}</span></div>
          ${ui.stab === "layout" ? layoutPane(ed, needs) : ui.stab === "cast" ? castPanel(st, ro, needs, ui, scene ? (castOwn ? "↺ The cast as the template" : "") : st.cast ? "↺ The whole cast as its blocks say" : "", "cast")
          : ui.stab === "element" ? castPanel(st, ro, needs, ui, "", "element")
          : `<div class="muted" style="font-size:var(--size-small);margin:6px 0">Front to back. ${scene ? "" : "Shown with sample pictures. "}A thing its block finds no room for is faded at the bottom: drag it in. ${help(scene ? "Where this scene's characters and things end up, and which is in front: drag one on the screen, or pick it here (arrow keys nudge it; Shift: more). Turn it, size it, make it see-through, hide it in this scene, or hide some of its parts (Visibility). 🗑 deletes a character or thing from this scene (it asks first; the ones after it move up, and what started at its moments starts when the scene starts; ↶ Undo brings it back until you save)." : "Where each character and thing ends up in scenes made with this template, and which is in front. Drag one on the screen (or pick it here and nudge it with the arrow keys; Shift: more). Pick one to set which of its parts show (Visibility). A scene can still change its own (its template pop-up → Staging → Layers). 🗑 deletes a character or thing (it asks first; the ones after it move up, and what started at its moments starts when the scene starts; ↶ Undo brings it back until you save).")}</div><div class="ly-list"></div><div class="ly-fields"></div>
          ${lyOwn && !ro ? `<button type="button" class="ghost small tpl-ly-reset" style="margin-top:8px">↺ All where ${scene ? "the template puts" : "their blocks put"} them</button>` : ""}`}
      </div></section></div>`;
}
// Wires the editor in root (the template's page, or a scene's pop-up). Returns {play}: draws the preview again.
function wireTplEditor(root, ed) {
  const { st, ro, ui } = ed, scene = ed.mode === "scene", t = ed.base, needs = tplNeeds(st), lyOn = ui.stab === "layers";
  // (2026-12-20, owner: play broke "especially after adding explainer blocks") a scene's preview carries what add-ons draw in it
  // (its explainer blocks), and waits for what they read first (a map's outlines), as the scene's own video does
  const settingsNow = () => ({ ...st.settings, ...(st.cast ? { cast: st.cast } : {}), ...((st.elements || []).length ? { elements: st.elements } : {}), bg_motion: st.bg_motion || [], ...(scene && ed.addOns ? ed.addOns() : {}), ...tpeStyleSettings(ed) });
  const pv = lyOn ? { refresh() {}, stop() {} } : wirePreviewBox($(".tp-big", root), () => {
    const c0 = ed.content(), dur = ed.duration?.() || PREVIEW_SECS;
    const only = soloPart(ui);
    if (only && blockOf(st.slots[only])) return [partOnly(st.slots, only), { [only]: st.settings[only] || {}, ...(only === "layout" ? {} : { layout: st.settings.layout || {} }) }, c0, dur];
    const set = settingsNow();
    return [st.slots, set, c0, dur, st.sfx || [], set.explainers?.length ? sceneAddOnsReady({ settings: set }) : null];
  });
  ed.pv = pv;
  const forPart = (el) => el.closest("[data-for]").dataset.for;   // which part a box is for: Blocks' open one, or Staging's Layouts
  const play = () => {
    $$(".tpe-instr-part", root).forEach((x) => { const k = forPart(x), b = blockOf(st.slots[k]); if (b) x.textContent = fillInstr(b, { ...Object.fromEntries((b.settings || []).map((y) => [y.key, y.default])), ...(st.settings[k] || {}) }); });
    pv.refresh();
  };
  // (2026-12-02 #27) kept at once; the preview drawn again 200 ms after the last change (a dragged slider rebuilt the scene each step)
  const changed = () => { ed.changed(); clearTimeout(play.t); play.t = setTimeout(play, 200); };
  $$(".tpe-part", root).forEach((b) => b.onclick = () => { if (b.dataset.cam || b.dataset.part === "transition") ui.itab = b.dataset.cam || "block"; ui.slot = b.dataset.part; ed.redraw(); });
  wireTabBar(root, "itab", (k) => { ui.itab = k; const t = $(`.tpe-iside [data-itab="${k}"]`, root); if (t) $(".tpe-insp-h", root).textContent = `${$(".tpe-ic", t).textContent} ${$(".tpe-txt", t).textContent}`; }, { panes: [".tpe-ip", "data-ip"], panesIn: $(".tpe-insp", root) });
  wireTabBar(root, "ltab", (k) => { ui.ltab = k; }, { panes: [".tpe-ip", "data-ip"], panesIn: $(".stage-main", root) });
  wireTabBar(root, "stab", (k) => { ui.stab = k; ed.redraw(); });   // (2026-12-08) Staging: Layouts, Cast, Layers, Element-wise
  $$(".tpe-solo", root).forEach((b) => b.onclick = () => { ui.solo = b.dataset.solo; $$(".tpe-solo", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b))); if (!$(".tp-big", root).classList.contains("on")) $(".tp-big .tp-pv-play", root).click(); else pv.refresh(); });
  wireCastPanel(root, st, ro, needs, changed, ed.redraw, ui, scene ? () => { st.cast = JSON.parse(JSON.stringify(t.cast || null)); } : () => { st.cast = null; });
  if (lyOn) {
    if (scene) {
      const lyEd = layerEditor($(".tpe-wrap", root), { id: ed.id, hide: true, parts: () => { const p = ed.parts(); return p && { ...p, content: { ...p.content, showAll: true } }; },
        read: ed.layers.read, put: (key, f, v) => { ed.layers.put(key, f, v); ed.changed(); }, nameOf: ed.layers.nameOf, range: lyRange, del: ed.layers.del, undo: ed.layers.undo, undoNote: ed.layers.undoNote,
        after: (key, box) => visRow(box, key, st, ro, needs, ui, () => { ed.changed(); lyEd?.redraw(false); }) });
      $(".tpl-ly-reset", root)?.addEventListener("click", () => { ed.layers.clear(); ed.changed(); ed.redraw(); });
    } else wireTplLayers(root, st, ro, needs, ed.changed, ed.redraw, ui);
  }
  if (ui.slot === "sound") wireSfx(root, ed, needs, changed);   // its SFX tab (2026-12-02)
  if (ui.slot === "background") { wireElements(root, ed, changed); wireBgMotionPanel(root, ed, changed); }
  if (ui.slot === TPE_STYLE) wireTpeStyle(root, ed, changed);   // (2026-12-27) Camera → Video style
  play();
  if (ro) return { play };
  $$(".tpe-edit-blk", root).forEach((b) => b.onclick = () => blockDialog(blockOf(st.slots[forPart(b)]), true));
  $$(".tpe-own-blk", root).forEach((b) => b.onclick = () => blockDialog(blockOf(st.slots[forPart(b)]), false));
  $$(".tpe-blk[data-blk]", root).forEach((b) => b.onclick = () => {
    const k = forPart(b), id = b.dataset.blk;
    if (st.slots[k] === id) return;
    st.slots[k] = id; st.settings[k] = scene && id === t.slots[k] ? { ...(t.settings?.[k] || {}) } : {};
    if (!Object.keys(st.settings[k]).length) delete st.settings[k];
    ed.changed(); ed.redraw();
  });
  $$(".tpe-off", root).forEach((b) => b.onclick = () => { const k = forPart(b); st.slots[k] = offBlock(k).id; delete st.settings[k]; ed.changed(); ed.redraw(); });
  $(".tpe-wrap", root).addEventListener("input", (e) => {
    const k = TPL_SLOTS.find((x) => e.target.hasAttribute(`data-ts-${x}`));
    if (!k) return;
    const b = blockOf(st.slots[k]), s = b.settings.find((x) => x.key === e.target.getAttribute(`data-ts-${k}`));
    const v = s.type === "number" ? Number(e.target.value) : e.target.value;
    (st.settings[k] ||= {})[s.key] = v;
    if (v === s.default && !(scene && st.slots[k] === t.slots[k] && t.settings?.[k]?.[s.key] != null)) { delete st.settings[k][s.key]; if (!Object.keys(st.settings[k]).length) delete st.settings[k]; }   // (a scene keeps a default that differs from its template's)
    const sv = e.target.parentElement.querySelector(".bs-v"); if (sv) sv.textContent = v + (s.unit ? " " + s.unit : "");
    changed();
  });
  $(".cam-when", root)?.addEventListener("change", (e) => {   // the camera starts at a moment (a scene keeps "" when its template has one)
    const c0 = st.settings.camera ||= {}, w = e.target.value;
    if (w) c0.when = w; else if (scene && t.settings?.camera?.when) c0.when = ""; else { delete c0.when; delete c0.offset; }
    const off = $(".cam-off", root); if (off) off.disabled = !w;
    if (!Object.keys(c0).length) delete st.settings.camera;
    changed();
  });
  $(".cam-off", root)?.addEventListener("input", (e) => {
    const c0 = st.settings.camera ||= {}, n = Number(e.target.value);
    if (e.target.value === "" || !Number.isFinite(n) || (n === 0 && !(scene && t.settings?.camera?.offset))) delete c0.offset; else c0.offset = Math.max(-5, Math.min(30, n));
    if (!Object.keys(c0).length) delete st.settings.camera;
    changed();
  });
  $$(".tp-reset", root).forEach((b) => b.onclick = () => { const k = b.dataset.slot;
    if (scene) { st.slots[k] = t.slots[k]; st.settings[k] = { ...(t.settings?.[k] || {}) }; if (!Object.keys(st.settings[k]).length) delete st.settings[k]; } else delete st.settings[k];
    ed.changed(); ed.redraw(); });
  return { play };
}
