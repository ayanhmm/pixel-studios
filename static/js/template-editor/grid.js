// ------------------------------------------------------------ The template editor: one component, two places
// A template's own page and one scene's template pop-up (✎ Change the template for this scene only) are the same editor:
// the parts on the left (each part's block, 🎭 Staging: Cast, Layers, Element-wise; 🔊 Sound with its SFX), the screen in the middle, the chosen part on the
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
  if (ui.slot === "character" || ui.slot === "things") { ui.slot = "layout"; ui.stab = "element"; }
  if (ui.slot === "cast") { ui.slot = "layout"; ui.stab ||= "cast"; }
  if (ui.slot === "layers") { ui.slot = "layout"; ui.stab = "layers"; }
  if (ui.slot === "staging") ui.slot = "layout";
  if (ui.slot === "sfx") { ui.slot = "sound"; ui.itab = "sfx"; }   // (2026-12-02) SFX is a tab of 🔈 Sound
  if (!TPL_SLOTS.includes(ui.slot) && ui.slot !== TPE_STYLE) ui.slot = "layout";   // (2026-12-27: the Video style tab is kept too)
  if (!STAGE_TABS.some(([k]) => k === ui.stab)) ui.stab = "cast";
  // (2026-12-27) the Video style tab (template-editor/video-style.js) isn't a part: the parts' panes keep the layout's
  const vstOn = ui.slot === TPE_STYLE, k0 = vstOn ? "layout" : ui.slot, lyOn = ui.stab === "layers", slotOn = true, b0 = blockOf(st.slots[k0]), off = offBlock(k0);
  const own = (k) => (scene ? st.slots[k] !== t.slots[k] || !sameJson(st.settings[k] || {}, t.settings?.[k] || {}) : Object.keys(st.settings[k] || {}).length)
    || (k === "sound" && (scene ? !sameJson(st.sfx || [], t.sfx || []) : !!(st.sfx || []).length));
  const ownBadge = (on) => on ? `<span class="badge ${scene ? "ready" : ""}" data-tip="${scene ? "Changed for this scene" : "Its settings changed for this template"}">${scene ? "this scene" : "own"}</span>` : "";
  // (2026-12-01) headings only; the block it uses (or what it holds) shows on hover
  const part = (k) => { const b = blockOf(st.slots[k]); return `<button type="button" class="tpe-part ${!vstOn && k === k0 ? "on" : ""} ${own(k) ? "own" : ""}" data-part="${k}" aria-pressed="${!vstOn && k === k0}" data-tip="${esc(kindName(k))}: ${esc(b?.name || "?")}${b?.description ? `, ${esc(b.description)}` : ""}${own(k) ? (scene ? " (changed for this scene)" : " (its settings changed for this template)") : ""}${b && !b.builtin ? " (a block of yours)" : ""}">
      <span class="tpe-ic">${KIND_ICON[k]}</span><span class="tpe-txt"><b>${esc(kindName(k))}</b></span></button>`; };
  const castOwn = scene ? !sameJson(st.cast, t.cast) : !!st.cast, lyOwn = scene ? !!Object.keys(ed.layers?.all() || {}).length : castLaid(st.cast), sfxOwn = scene ? !sameJson(st.sfx || [], t.sfx || []) : !!(st.sfx || []).length;
  const blocksOf = TPL().blocks.filter((x) => x.kind === k0);
  // the part's own settings changed (its Settings tab's dot), apart from its SFX
  const slotOwn = (k) => scene ? st.slots[k] !== t.slots[k] || !sameJson(st.settings[k] || {}, t.settings?.[k] || {}) : Object.keys(st.settings[k] || {}).length;
  const itab = (["elements", "motion", "scene"].includes(ui.itab) && k0 !== "background") || (ui.itab === "scene" && !scene) || (ui.itab === "sfx" && k0 !== "sound") ? "block" : ui.itab || "block";
  const where = scene ? "this scene" : "this template";
  // the chosen part's own tabs: [key, label, icon, what it's for, changed?]
  const itabs = [["block", "Block", "▦", "Which block this part uses"], ["settings", `Settings${slotOwn(k0) && k0 !== "background" ? " ·" : ""}`, "⚙", `The block's settings, for ${where} only`, slotOwn(k0)],
    ...(k0 === "background" && scene ? [["scene", "This scene's", "🖼", "This scene's own picture, video or 3D scene"]] : []),
    ...(k0 === "background" ? [["motion", `Motion on top${(st.bg_motion || []).length ? ` · ${st.bg_motion.length}` : ""}`, "❄", "Movement drawn over the picture: snow, light, mist…"], ["elements", `Elements${(st.elements || []).length ? ` · ${st.elements.length}` : ""}`, KIND_ICON.bg_element, "Things moving in the background: birds, a flag, a lamp…"]] : []),
    ...(k0 === "sound" ? [["sfx", `SFX${(st.sfx || []).length ? ` · ${st.sfx.length}` : ""}`]] : []), ["instr", "Instruction", "≡", "What a renderer or an AI model follows for this part"]];
  // (2026-12-26, owner: "the templates editor > backgrounds tab, lets change its layout to left tab + contents box as well") Backgrounds has six
  // tabs: they stand down its side, like Blocks and Staging, and the picked one's contents have a box of their own
  const sided = k0 === "background";
  // (2026-12-24, owner) Staging looks like Blocks above it: its four parts down the side, the picked one in the middle
  const stageTab = STAGE_TABS.find(([k]) => k === ui.stab), stageOwn = { cast: castOwn, layers: lyOwn };
  return `<div class="tpe-wrap"><div class="tpe-grid">
      <aside class="tpe-parts card"><div class="re-pane-h" data-tip="${scene ? "This scene's template, part by part: change any of it for this scene only (the template stays as it is). A part with a dot is changed here." : "A template is one block for each part of a scene. Click a part to choose its block and change its settings on the right, for this template only (the block itself stays as it is). A part with a dot is changed for this template."}">Blocks</div>
        ${TPL_SLOTS.filter((k) => k !== "character" && k !== "things").map(part).join("")}${tpeStylePart(st, vstOn, scene)}</aside>
      <section class="tpe-stage">${lyOn ? `<div class="tp-pv tp-big tpe-ly on"><div class="tp-stage ly-stage" tabindex="0" aria-label="The scene: drag a character or thing to move it"></div></div>
        <div class="row" style="gap:6px;justify-content:center;margin-top:8px"><button type="button" class="ghost small ly-play" data-tip="Play it with these layers">▶ Play</button><span class="muted" style="font-size:var(--size-small)">held when all are in, before anyone leaves${scene ? "" : " · sample pictures"}</span></div>` : `${previewBox("tp-big")}<div class="row" style="gap:6px;justify-content:center;margin-top:8px" role="group" aria-label="What plays">
          <button type="button" class="tog small tpe-solo" aria-pressed="${!ui.solo}" data-solo="">The whole ${scene ? "scene" : "template"}</button><button type="button" class="tog small tpe-solo" aria-pressed="${!!ui.solo}" data-solo="1" >${KIND_ICON[k0]} ${esc(kindName(k0))} only</button></div>
        <div class="re-stage-note">▶ plays it ${scene ? "with this scene's pictures and words" : "with sample pictures; scenes use their own characters and place"}${(st.sfx || []).length ? ", and its sounds" : ""}.</div>`}</section>
      ${sided ? `<div class="tpe-sided"><aside class="tpe-parts card tpe-iside" role="tablist" aria-orientation="vertical" aria-label="${esc(kindName(k0))}"><div class="re-pane-h">${esc(kindName(k0))}</div>${itabs.map(([k, l, icon, tip, own1]) => `<button type="button" class="tpe-part ${k === itab ? "on" : ""} ${own1 ? "own" : ""}" role="tab" aria-selected="${k === itab}" data-itab="${k}" data-tip="${esc(tip)}"><span class="tpe-ic">${icon}</span><span class="tpe-txt"><b>${l}</b></span></button>`).join("")}</aside>` : ""}
      ${vstOn ? tpeStyleInsp() : `<aside class="tpe-insp card">
        <div class="re-pane-h tpe-insp-h">${sided ? insideHead(itabs.find(([k]) => k === itab)) : `${KIND_ICON[k0]} ${esc(kindName(k0))}`}</div>
        <div class="tpe-pane" data-tpe="part">
          ${sided ? "" : tabBar(itabs.map(([k, l]) => [k, l]), itab, { attr: "itab", cls: "imp-tabs tpe-itabs", label: kindName(k0) })}
          <div class="tpe-ip" data-ip="block" ${itab === "block" ? "" : "hidden"}>
          <div class="muted" style="font-size:var(--size-small);margin:6px 0">${esc(kindNote(k0))}</div>
          <div class="tpe-blocks">${blocksOf.map((x) => `<button type="button" class="tpe-blk ${x.id === st.slots[k0] ? "on" : ""}" data-blk="${esc(x.id)}" aria-pressed="${x.id === st.slots[k0]}" ${ro ? "disabled" : ""} data-tip="${esc(x.note || "")}"><b>${esc(x.name)}</b><span class="muted">${x.builtin ? "built in" : "yours"}${x.custom ? " · own movement" : ""}${off && x.id === off.id ? " · off" : ""}${scene && x.id === t.slots[k0] ? " · the template's" : ""}</span></button>`).join("")}</div>
          <div class="row" style="gap:6px;flex-wrap:wrap;margin-top:8px">
            ${!scene && b0 && !b0.builtin ? `<button type="button" class="ghost small tpe-edit-blk" data-tip="Change the block itself (every template that uses it changes)">✎ Edit this block</button>` : ""}
            ${!scene && b0 ? `<button type="button" class="ghost small tpe-own-blk" data-tip="A copy of this block, yours to change: settings and a movement of its own">⧉ Make my own block from it</button>` : ""}
            ${off && !ro && st.slots[k0] !== off.id ? `<button type="button" class="ghost small tpe-off" data-tip="Use “${esc(off.name)}”">Turn this part off${scene ? " in this scene" : ""}</button>` : ""}
            ${scene && own(k0) && !ro ? `<button type="button" class="ghost small tp-reset" data-slot="${k0}">↺ This part as the template</button>` : ""}
            </div>
          </div><div class="tpe-ip" data-ip="settings" ${itab === "settings" ? "" : "hidden"}>
          <div class="muted" style="font-size:var(--size-small);margin:6px 0">${esc(b0?.name || "")}: its settings for ${where} (the block itself stays as it is).</div>
          ${b0 ? blockSettingsFields(b0, st.settings[k0] || {}, `data-ts-${k0}`, ro, ed.ownPics ? ed.ownPics() : null) : ""}
          ${k0 === "camera" && CAM_WHEN.includes(b0?.motion) ? camWhenFields(ed, needs) : ""}
          ${own(k0) && !ro ? `<button type="button" class="ghost small tp-reset" data-slot="${k0}" style="margin-top:8px">↺ ${scene ? "This part as the template" : "The block's own settings"}</button>` : ""}</div>
          ${k0 === "background" && scene ? `<div class="tpe-ip" data-ip="scene" ${itab === "scene" ? "" : "hidden"}><div class="muted" style="font-size:var(--size-small);margin:6px 0">This scene's own background: a picture (its place), a video or a 3D scene, or the scene before's. Saved at once (the rest of this pop-up waits for Save).</div><div class="stp-host" data-nodirty data-host="bg"></div></div>` : ""}
          ${k0 === "background" ? `<div class="tpe-ip" data-ip="motion" ${itab === "motion" ? "" : "hidden"}>${bgMotionPanel(ed)}</div>` : ""}
          ${k0 === "background" ? `<div class="tpe-ip" data-ip="elements" ${itab === "elements" ? "" : "hidden"}>${elementsPanel(ed)}</div>` : ""}
          ${k0 === "sound" ? `<div class="tpe-ip" data-ip="sfx" ${itab === "sfx" ? "" : "hidden"}><div class="muted" style="font-size:var(--size-small);margin:6px 0">Sound effects pinned to moments: when someone comes in, goes out, moves, or on a word.</div>${sfxPanel(ed, needs)}</div>` : ""}
          <div class="tpe-ip" data-ip="instr" ${itab === "instr" ? "" : "hidden"}><div class="muted" style="font-size:var(--size-small);margin:6px 0">What a renderer (or an AI model) follows for this part, with ${where}'s values.</div><pre class="tp-instr tpe-instr-part"></pre></div></div>
      </aside>`}${sided && !vstOn ? "</div>" : ""}
    </div>
    <section class="tpe-staging">
      <aside class="tpe-parts card stage-side" role="tablist" aria-orientation="vertical" aria-label="Staging"><div class="re-pane-h">Staging</div>
        ${STAGE_TABS.map(([k, name, icon, tip]) => `<button type="button" class="tpe-part ${k === ui.stab ? "on" : ""} ${stageOwn[k] ? "own" : ""}" role="tab" aria-selected="${k === ui.stab}" data-stab="${k}" data-tip="${esc(tip)}"><span class="tpe-ic">${icon}</span><span class="tpe-txt"><b>${name}</b></span></button>`).join("")}</aside>
      <div class="stage-main card" role="tabpanel" aria-label="${stageTab[1]}">
      <div class="re-pane-h">${stageTab[2]} ${stageTab[1]} ${help("Who is in a scene made with this template and how each is staged. Cast: how many characters and things. Layers: where each one ends up and which is in front (drag them on the screen), and which of its parts show. Element-wise: one character or thing at a time, how it comes in, moves across and goes out (Motion) and what its body does (Moves).")}
        <span class="muted tpe-needs-line">Needs: ${esc(needsText({ ...needs, ...(Array.isArray(st.cast?.characters) ? { characters: st.cast.characters.length } : {}), ...(st.needs_own || {}) }))}${castOwn || lyOwn ? ` ${ownBadge(true)}` : ""}</span></div>
          ${ui.stab === "cast" ? castPanel(st, ro, needs, ui, scene ? (castOwn ? "↺ The cast as the template" : "") : st.cast ? "↺ The whole cast as its blocks say" : "", "cast")
          : ui.stab === "element" ? castPanel(st, ro, needs, ui, "", "element")
          : ui.stab === "xb" ? xbStagePane(scene)
          : `<div class="muted" style="font-size:var(--size-small);margin:6px 0">Front to back. ${scene ? "" : "Shown with sample pictures. "}A thing its block finds no room for is faded at the bottom: drag it in. ${help(scene ? "Where this scene's characters and things end up, and which is in front: drag one on the screen, or pick it here (arrow keys nudge it; Shift: more). Turn it, size it, make it see-through, hide it in this scene, or hide some of its parts (Visibility). 🗑 deletes a character or thing from this scene (it asks first; the ones after it move up, and what started at its moments starts when the scene starts; ↶ Undo brings it back until you save)." : "Where each character and thing ends up in scenes made with this template, and which is in front. Drag one on the screen (or pick it here and nudge it with the arrow keys; Shift: more). Pick one to set which of its parts show (Visibility). A scene can still change its own (its template pop-up → Staging → Layers). 🗑 deletes a character or thing (it asks first; the ones after it move up, and what started at its moments starts when the scene starts; ↶ Undo brings it back until you save).")}</div><div class="ly-list"></div><div class="ly-fields"></div>
          ${lyOwn && !ro ? `<button type="button" class="ghost small tpl-ly-reset" style="margin-top:8px">↺ All where ${scene ? "the template puts" : "their blocks put"} them</button>` : ""}`}
      </div></section></div>`;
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
// Wires the editor in root (the template's page, or a scene's pop-up). Returns {play}: draws the preview again.
function wireTplEditor(root, ed) {
  const { st, ro, ui } = ed, scene = ed.mode === "scene", t = ed.base, needs = tplNeeds(st), lyOn = ui.stab === "layers";
  // (2026-12-20, owner: play broke "especially after adding explainer blocks") a scene's preview carries what add-ons draw in it
  // (its explainer blocks), and waits for what they read first (a map's outlines), as the scene's own video does
  const settingsNow = () => ({ ...st.settings, ...(st.cast ? { cast: st.cast } : {}), ...((st.elements || []).length ? { elements: st.elements } : {}), bg_motion: st.bg_motion || [], ...(scene && ed.addOns ? ed.addOns() : {}), ...tpeStyleSettings(ed) });
  const pv = lyOn ? { refresh() {}, stop() {} } : wirePreviewBox($(".tp-big", root), () => {
    const c0 = ed.content(), dur = ed.duration?.() || PREVIEW_SECS;
    if (ui.solo && TPL_SLOTS.includes(ui.slot) && blockOf(st.slots[ui.slot])) return [partOnly(st.slots, ui.slot), { [ui.slot]: st.settings[ui.slot] || {}, ...(ui.slot === "layout" ? {} : { layout: st.settings.layout || {} }) }, c0, dur];
    const set = settingsNow();
    return [st.slots, set, c0, dur, st.sfx || [], set.explainers?.length ? sceneAddOnsReady({ settings: set }) : null];
  });
  ed.pv = pv;
  const play = () => { const b = TPL_SLOTS.includes(ui.slot) ? blockOf(st.slots[ui.slot]) : null; if (b && $(".tpe-instr-part", root)) $(".tpe-instr-part", root).textContent = fillInstr(b, { ...Object.fromEntries((b.settings || []).map((x) => [x.key, x.default])), ...(st.settings[ui.slot] || {}) }); pv.refresh(); };
  // (2026-12-02 #27) kept at once; the preview drawn again 200 ms after the last change (a dragged slider rebuilt the scene each step)
  const changed = () => { ed.changed(); clearTimeout(play.t); play.t = setTimeout(play, 200); };
  $$(".tpe-part", root).forEach((b) => b.onclick = () => { ui.slot = b.dataset.part; ed.redraw(); });
  wireTabBar(root, "itab", (k) => { ui.itab = k; const t = $(`.tpe-iside [data-itab="${k}"]`, root); if (t) $(".tpe-insp-h", root).textContent = `${$(".tpe-ic", t).textContent} ${$(".tpe-txt", t).textContent}`; }, { panes: [".tpe-ip", "data-ip"] });
  wireTabBar(root, "stab", (k) => { ui.stab = k; ed.redraw(); });   // (2026-12-08) Staging: Cast, Layers, Element-wise
  $$(".tpe-solo", root).forEach((b) => b.onclick = () => { ui.solo = !!b.dataset.solo; $$(".tpe-solo", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b))); if (!$(".tp-big", root).classList.contains("on")) $(".tp-big .tp-pv-play", root).click(); else pv.refresh(); });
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
  if (ui.slot === TPE_STYLE) wireTpeStyle(root, ed, changed);   // (2026-12-27) its Video style tab
  play();
  if (ro) return { play };
  $(".tpe-edit-blk", root)?.addEventListener("click", () => blockDialog(blockOf(st.slots[ui.slot]), true));
  $(".tpe-own-blk", root)?.addEventListener("click", () => blockDialog(blockOf(st.slots[ui.slot]), false));
  $$(".tpe-blk", root).forEach((b) => b.onclick = () => { if (st.slots[ui.slot] === b.dataset.blk) return; st.slots[ui.slot] = b.dataset.blk; st.settings[ui.slot] = scene && b.dataset.blk === t.slots[ui.slot] ? { ...(t.settings?.[ui.slot] || {}) } : {}; if (!Object.keys(st.settings[ui.slot]).length) delete st.settings[ui.slot]; ed.changed(); ed.redraw(); });
  $(".tpe-off", root)?.addEventListener("click", () => { st.slots[ui.slot] = offBlock(ui.slot).id; delete st.settings[ui.slot]; ed.changed(); ed.redraw(); });
  $(".tpe-grid", root).addEventListener("input", (e) => {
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

// (2026-12-19, owner) Staging → 📊 Explainer blocks: a scene's own blocks (quizzes, timelines, charts, comic panels, maps,
// Manim clips), drawn by the explainer blocks add-on into this box (sceneTplDialog's fill, template-editor/save.js). A
// template's own page has none to set: they belong to each scene.
// without the Explainer blocks add-on: who to ask, in the Staging tab (no disappearing features)
function xbMissingCard(host) {
  host.innerHTML = `<div class="xb-missing card nofold" style="margin:6px 0"><b>Explainer blocks is an add-on that isn't installed here.</b><div class="muted" style="margin-top:4px">${esc(typeof ADDON_ASK === "string" ? ADDON_ASK : "Contact the app administrator to get it.")}</div><button type="button" class="ghost small" style="margin-top:6px">More about it</button></div>`;
  $("button", host).onclick = () => needAddOn("explainer-blocks");
}
function xbStagePane(scene) {
  if (!scene) return `<div class="muted" style="font-size:var(--size-small);margin:8px 0">Explainer blocks belong to each scene, not to a template: open a scene's template editor (the box under its video in the Clips editor) → Staging → 📊 Explainer blocks.</div>`;
  return `<div class="stp-host xb-host" data-nodirty data-host="xb"></div>`;
}
