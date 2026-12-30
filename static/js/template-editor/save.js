function renderTemplatePage(key) {
  const fromId = key.startsWith("new~") ? key.slice(4) : key === "new" ? "story-card" : "";
  const t = fromId ? null : tplOf(key);
  if (!fromId && !t) { $("#main").innerHTML = `<div class="empty">That template isn't here any more. <a href="/catalog">Back to the templates</a></div>`; return; }
  const src = t || tplOf(fromId) || TPL().templates[0];
  if (TPED.id !== key || !TPED.st) delete TPED.lyUndo;
  if (TPED.id !== key || !TPED.st) Object.assign(TPED, { id: key, dirty: !!fromId,
    st: { name: t ? t.name : `${src.name} (mine)`, note: src.note || "", instructions_own: src.instructions_own || "", slots: { ...src.slots }, settings: JSON.parse(JSON.stringify(src.settings || {})), needs_own: { ...(src.needs_own || {}) }, cast: src.cast ? JSON.parse(JSON.stringify(src.cast)) : null, sfx: JSON.parse(JSON.stringify(src.sfx || [])), elements: JSON.parse(JSON.stringify(src.elements || [])), bg_motion: [...(src.bg_motion || [])], preview: { ...(src.preview || {}) }, video_style: src.video_style || "", video_style_settings: { ...(src.video_style_settings || {}) } } });
  const st = TPED.st, ro = !!t?.builtin, needs = tplNeeds(st);
  const ed = { mode: "template", id: "tpl", st, ro, ui: TPED, base: t, content: () => tplSample(st), duration: () => tplSampleSecs(st), words: null,
    compEls: () => (S.projects || []).flatMap((p) => (p.elements || []).map((x) => ({ ...x, group: `Project “${p.name}”` }))),
    redraw: () => renderTemplatePage(key), changed: () => dirty() };
  $("#main").innerHTML = `<div class="wm-page tpl-page tpe ${TPED.dirty ? "dirty" : ""}">
    <div class="re-top">
      <a href="${addr("template-editor")}" class="re-back" data-tip="Back to the template editor's overview">←</a>
      <span class="desk-name" data-tip="Where a template is made: one block for each part of a scene">🧩 Templates desk</span>
      <input class="re-title tp-title" maxlength="60" value="${esc(st.name)}" ${ro ? "disabled" : ""} aria-label="Name">
      <span class="badge ${ro ? "" : "ready"}">${ro ? "built in" : t ? "yours" : "new"}</span><span class="grow"></span>
      <span class="muted tp-state" style="font-size:var(--size-small)">${TPED.dirty && !ro ? "not saved yet" : ""}</span>
      ${tplFileButtons()}
      ${ro ? `<button type="button" class="ghost small icon-only tp-dup" data-tip="Duplicate to change: a built-in template can only be looked at; this makes a copy of yours" aria-label="Duplicate to change">⧉</button>` : `
        ${t ? `<button type="button" class="danger small icon-only tp-del" data-tip="Delete it" aria-label="Delete">🗑</button>` : ""}
        <button type="button" class="ghost small icon-only tp-cancel" data-tip="${TPED.dirty ? "Discard changes and close" : "Close"}" aria-label="${TPED.dirty ? "Discard changes" : "Close"}">✕</button><button type="button" class="small icon-only tp-save" data-save data-tip="Save template" aria-label="Save template">💾</button>`}
    </div>
    ${tplEditorGrid(ed)}
    <div class="re-board tpe-board">
      ${tabBar([["needs", "What it needs"], ["note", "Note"], ["instr", "Instructions"], ["preview", "Preview"], ["used", "Used by"]], TPED.btab, { attr: "tpe-tab", cls: "re-btabs", label: "The template" })}
        <div class="re-bpane tpe-pane" data-tpe="needs" ${TPED.btab === "needs" ? "" : "hidden"}>
          <div class="tp-needs-big tp-needs-ed" style="margin-top:8px">
            <label>🧍 Characters</label><select class="tp-need" data-need="characters" ${ro ? "disabled" : ""}><option value="">Auto: ${needs.characters}</option>${Array.from({ length: MAX_CHARS + 1 }, (_, n) => `<option value="${n}" ${st.needs_own?.characters === n ? "selected" : ""}>${n || "None"}</option>`).join("")}</select>
            ${[["place", "🏞 A place picture"], ["text", "T On-screen text"]].map(([k, l]) => `<label>${l}</label><select class="tp-need" data-need="${k}" ${ro ? "disabled" : ""}><option value="">Auto: ${NEED_WORD[needs[k]]}</option>${["required", "optional", "none"].map((v) => `<option value="${v}" ${st.needs_own?.[k] === v ? "selected" : ""}>${NEED_WORD[v]}</option>`).join("")}</select>`).join("")}
            <div class="muted" style="font-size:var(--size-small)">🎙 Narration: optional</div></div>
          <div class="muted" style="font-size:var(--size-small);margin-top:6px">${ro ? "Worked out from its blocks (duplicate it to set your own)." : "Auto: worked out from its blocks, unless you set it here."} Scenes are checked against it, and agents read it.</div></div>
        <div class="re-bpane tpe-pane" data-tpe="note" ${TPED.btab === "note" ? "" : "hidden"}><label>Note <span class="muted" style="font-weight:400">what it's for (shown on its card)</span></label><textarea class="tp-note-in" rows="3" maxlength="300" ${ro ? "disabled" : ""}>${esc(st.note)}</textarea></div>
        <div class="re-bpane tpe-pane" data-tpe="instr" ${TPED.btab === "instr" ? "" : "hidden"}>
          <div class="row between"><label style="margin:0">Its instructions <span class="muted" style="font-weight:400">your words for renderers and AI agents, given before the parts' own</span></label>${ro ? "" : `<button type="button" class="ghost small tp-instr-auto" data-tip="Write them from the template: what it is for, what it needs, the cast, and every part with this template's values. You can change them after.">✨ Write them from the template</button>`}</div>
          <textarea class="tp-instr-own" rows="7" maxlength="6000" ${ro ? "disabled" : ""} placeholder="${ro ? "" : "Empty: only the parts' own instructions (below) are given. ✨ writes a full description you can change."}">${esc(st.instructions_own || "")}</textarea>
          <details class="clip-prompt" style="margin-top:8px"><summary>Each part's own instruction (worked out, always given)</summary><pre class="tp-instr tp-instr-all"></pre></details></div>
        ${tplPreviewPane(st, ro)}
        <div class="re-bpane tpe-pane" data-tpe="used" ${TPED.btab === "used" ? "" : "hidden"}>${t && tpUsedBy(t.id).length ? `<div class="pa-list">${tpUsedBy(t.id).map((p) => `<a class="pa-row" href="/${esc(p.id)}">${avatar(p, 18)} <b>${esc(p.name)}</b><span class="muted" style="font-size:var(--size-small)">${p.template === t.id ? "its default template" : "one of its templates"}</span></a>`).join("")}</div>` : `<div class="muted">${t ? "Not used by a project yet: a project picks the templates it uses on its page → Default settings." : "Save it first."}</div>`}</div>
    </div></div>`;
  $("#main").insertAdjacentHTML("afterbegin", tplEditorTabs("desk"));   // (2026-12-21) the template editor's two tabs (editor-page.js)
  TPLED.last = key;
  const root = $("#main .tpl-page");
  const dirty = () => { if (!TPED.dirty) { TPED.dirty = true; root.classList.add("dirty"); $(".tp-state", root) && ($(".tp-state", root).textContent = "not saved yet"); $(".tp-cancel", root) && ($(".tp-cancel", root).setAttribute("data-tip", "Discard changes and close"), $(".tp-cancel", root).setAttribute("aria-label", "Discard changes")); } $(".tp-instr-all", root).textContent = tplInstr(st.slots, st.settings); };
  $(".tp-instr-all", root).textContent = tplInstr(st.slots, st.settings);
  wireTabBar(root, "tpe-tab", (k) => { TPED.btab = k; }, { panes: [".tpe-board .tpe-pane", "data-tpe"] });
  wireTplEditor(root, ed);
  wireTplFileButtons(root, st);   // (2026-12-21) ⬆ Import and ⬇ Export (import-export.js)
  if (ro) { $(".tp-dup", root).onclick = () => { TPED.id = ""; go("template", "new~" + t.id); }; return; }
  $(".tp-title", root).oninput = (e) => { st.name = e.target.value; dirty(); };
  $(".tp-note-in", root).oninput = (e) => { st.note = e.target.value; dirty(); };
  $(".tp-instr-own", root).oninput = (e) => { st.instructions_own = e.target.value; dirty(); };
  $(".tp-instr-auto", root)?.addEventListener("click", () => {
    const box = $(".tp-instr-own", root);
    if (box.value.trim() && !confirm("Write them again from the template? What's there now is replaced.")) return;
    box.value = st.instructions_own = autoInstructions(st, needs); dirty();
  });
  wireTplPreviewPane(root, st, () => { dirty(); ed.pv?.refresh(); }, ed.redraw);
  $$(".tp-need", root).forEach((sel) => sel.onchange = () => {   // What it needs, set by the owner ("" = from its blocks)
    const k = sel.dataset.need, v = sel.value;
    st.needs_own = { ...(st.needs_own || {}) };
    if (v === "") delete st.needs_own[k]; else st.needs_own[k] = k === "characters" ? Number(v) : v;
    dirty();
  });
  const close = () => { ed.pv?.stop(); Object.assign(TPED, { id: "", st: null, dirty: false }); delete TPED.lyUndo; TPLED.last = ""; go("template-editor"); };
  $(".tp-cancel", root).onclick = () => { if (!TPED.dirty || confirm("Discard your changes to this template?")) close(); };
  $(".tp-del", root)?.addEventListener("click", async () => {
    if (!confirm(`Delete the template “${t.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
    if (await call("DELETE", `templates/${t.id}`).catch(() => null)) { toast(`Deleted “${t.name}”`); close(); }
  });
  $(".tp-save", root).onclick = async () => {
    const body = { name: st.name.trim(), note: st.note.trim(), slots: st.slots, settings: st.settings, needs_own: st.needs_own || {}, cast: st.cast || null, sfx: st.sfx || [], elements: st.elements || [], bg_motion: st.bg_motion || [], preview: st.preview || {}, instructions_own: (st.instructions_own || "").trim(), ...tpeStyleBody(st) };
    if (!body.name) return toast("Give the template a name.");
    const d = await (t ? editStep(`Changed the template “${body.name}”`, "templates", { id: t.id, ...body }, { id: t.id, name: t.name, note: t.note || "", slots: t.slots, settings: t.settings || {}, needs_own: t.needs_own || {}, cast: t.cast || null, sfx: t.sfx || [], elements: t.elements || [], bg_motion: t.bg_motion || [], preview: t.preview || {}, instructions_own: t.instructions_own || "", video_style: t.video_style || null, video_style_settings: t.video_style_settings || null }, "/templates", false)
      : (() => { let nid = ""; return act(`Made the template “${body.name}”`, async () => { const x = await call("POST", "templates", body); nid = x.id; return x; }, () => call("DELETE", `templates/${nid}`), "/templates"); })()).catch(() => null);
    if (!d) return;
    toast(`Template “${body.name}” saved. Projects can now use it.`);
    delete TPED.lyUndo;   // (a delete is saved: its undo is the app's ↶ now)
    close();
  };
}
// ✎ Change the template for this scene only: the same editor as a template's page, in a pop-up, for this scene: its
// parts, cast, layers and SFX, with this scene's own pictures and words. Only what differs from the template is kept.
const STP_OPEN = {};   // clip id → the part its template pop-up opens on (e.g. "layers")
const STP_UI = {};     // clip id → the pop-up's view (which part, which tab), while the page is open
// (2026-12-20, owner: "i want the actual template editor to open in that section") the same editor drawn in the box under
// the clips editor's video (inline: that box) instead of a pop-up. Its draft not saved yet is kept per clip while the
// page is open (it outlives the page being drawn again, and going to another clip and back): clip id → {st, ly, dels, dirty, tid}
const STP_KEEP = {};
function sceneTplDialog(r, c, i, base, keep = null, inline = null) {   // keep: {st, ly, dirty} when it comes back after a chooser
  const t = tplOf(c.template_effective);
  if (!t) return inline ? null : toast("Pick a template for this scene (or the video) first.");
  if (inline && !keep) { const k = STP_KEEP[c.id]; keep = k?.dirty && k.tid === t.id ? k : null; }
  // (2026-12-08) the scene as it is now: its BG and pictures are changed here too (saved at once), so Save and the
  // preview read them fresh instead of as they were when the pop-up opened
  const live = () => { const rr = reelFull(r.id, false) || r; return { rr, cc: (rr.clips || []).find((x) => x.id === c.id) || c }; };
  const ownNow = () => live().cc.images || {};
  const st = keep?.st || sceneDraft(t, c), ly = keep?.ly || JSON.parse(JSON.stringify(c.images?.layers || {}));
  // (2026-12-08, owner) characters and things deleted in Staging → Layers, in order: on Save its own pictures (and their
  // sizes, looks and variants) and its voice pieces' moments follow, as the cast did
  const dels = keep?.dels || [];
  const ov = keep?.ov || {}, overlays = overlayLayers(ov, live);   // its smart overlays' layers (overlay-layers.js)
  const K = inline ? (STP_KEEP[c.id] = { st, ly, dels, ov, dirty: !!keep?.dirty, tid: t.id }) : null;
  const dirty = (on = true) => {   // unsaved changes: the pop-up's, or the box's (its Save and Discard come on; a redraw in the background waits)
    if (!inline) { MODAL.dirty = on; return; }
    K.dirty = on; inline.classList.toggle("dirty", on);
    inline.querySelectorAll(".stp-save, .stp-discard").forEach((b) => { b.disabled = !on; });
  };
  const afterDels = (fn, x) => dels.reduce((v, k) => { const [kd, n] = k.split("."); return fn(v, kd, Number(n)); }, x);
  const imagesAfterDels = (own) => { if (!dels.length) return own; const o = JSON.parse(JSON.stringify(own || {}));
    for (const k of dels) { const [kd, sn] = k.split("."), n = Number(sn);
      if (Array.isArray(o[kd])) o[kd].splice(n, 1);
      if (kd === "things" && Array.isArray(o.thing_sizes)) o.thing_sizes.splice(n, 1);
      if (o.morphs) o.morphs = keysAfterDelete(o.morphs, kd, n);
      if (o.variants) o.variants = Object.fromEntries(Object.entries(keysAfterDelete(o.variants, kd, n)).map(([vk, v]) => [vk, v?.switch ? { ...v, switch: v.switch.map((w) => ({ ...w, when: refAfterDelete(w.when, kd, n) })) } : v])); }
    for (const kd of ["characters", "things", "thing_sizes"]) if (Array.isArray(o[kd]) && !o[kd].length) delete o[kd];
    return o; };
  const voiceAfterDels = (vm) => (vm || []).map((x) => ({ ...x, start: afterDels((w, kd, n) => refAfterDelete(w, kd, n), x.start) }));
  const ui = STP_UI[c.id] || (STP_UI[c.id] = { slot: "background", itab: "block", solo: false, ctab: "", ccomp: "" });
  if (STP_OPEN[c.id]) { const [slot, itab] = STP_OPEN[c.id].split(":"); ui.slot = slot; if (itab) ui.itab = itab; delete STP_OPEN[c.id]; }   // "camera", or "camera:settings"
  if (!keep) delete ui.lyUndo;   // a delete's undo is this draft's only
  const lyClean = () => Object.fromEntries(Object.entries(ly).map(([k, v]) => [k, Object.fromEntries(Object.entries(v).filter(([, x]) => x != null && x !== false))]).filter(([, v]) => Object.keys(v).length));
  const lyChanged = () => !sameJson(lyClean(), ownNow().layers || {});
  const motionOwn = () => sameJson(st.bg_motion || [], t.bg_motion || []) ? undefined : [...(st.bg_motion || [])];   // the scene's own motion on top, when it isn't the template's
  const bgNow = () => { const { motion, ...rest } = live().cc.bg || {}; const m = motionOwn(); return m === undefined ? rest : { ...rest, motion: m }; };
  const sceneNow = () => { const dif = sceneDiff(t, st), cc = live().cc; return { ...cc, overrides: dif.overrides, template_settings: dif.template_settings, cast: dif.cast, sfx: dif.sfx, elements: dif.elements, images: { ...imagesAfterDels(cc.images || {}), layers: lyClean() }, ...(dels.length && cc.voice_more ? { voice_more: voiceAfterDels(cc.voice_more) } : {}), bg: bgNow(), on_screen_text: st.on_screen_text || "", ...captionScene(st, cc) }; };   // (its pictures and voice pieces as they'll be after this draft's deletes)
  const words = String(c.narration || "").split(/\s+/).filter(Boolean).slice(0, 120);
  ui.words = words;   // the cast's ⚡ Actions can start on a word
  ui.varMoments = variantMoments(r, c);   // (2026-12-03) its variant changes, as moments to follow
  ui.marks = c.time_marks || {};   // (2026-12-30) its named marks (time-marks.js): add-ons offer them as moments
  // (2026-12-11) the words as said, timed by the timing model when its voice has been made (a scene's time: the voice
  // starts 0.15 s in), for Suggested sounds; word n is the moment word:n, as the render counts them, so a word the
  // timing model gave no start keeps its place with a null start (dropping it would pin every later sound a word late)
  const spoken = c.voice?.words?.length ? c.voice.words.map((w) => ({ word: String(w.word || w.text || ""), start: w.start != null && Number.isFinite(Number(w.start)) ? Math.round((Number(w.start) + 0.15) * 100) / 100 : null })) : words;
  const ed = { mode: "scene", id: c.id, st, ro: false, ui, base: t, words, spoken, words0: c.on_screen_text || "", scene: () => { const { rr, cc } = live(); return [rr, { ...cc, ...sceneNow() }]; },
    // the video's and project's own pictures (Catalog ids their cards use), for a block's picture settings (2026-12-02)
    ownPics: () => { const seen = new Set(); return cardsOf(r).images.filter((x) => x.library && !seen.has(x.library) && seen.add(x.library)).map((x) => ({ id: x.library, name: x.name })); },
    compEls: () => [...(r.elements || []).map((x) => ({ ...x, group: "This video" })), ...(projectOf(r.project)?.elements || []).map((x) => ({ ...x, group: `The project (${projectOf(r.project)?.name || ""})` }))],
    placeVariants: () => { const bc = c.bg?.same ? bgClipOf(r, c) || c : c, p = bc.images?.place ? picOf(r, bc.images.place) : null; return variantsOf(p?.image); },   // (2026-12-03) its place's variants
    parts: () => sceneParts(overlays.reel(), sceneNow()),
    addOns: () => sceneAddOnSettings(overlays.reel(), live().cc),
    // (2026-12-27) Camera → Video style: empty follows its template, then its video, then its project
    styleAbove: () => { const { rr } = live(); return [t, rr, typeof reelProject === "function" ? reelProject(rr) : null]; }, styleIds: () => [r.id, c.id],   // what add-ons draw in it (its smart overlays, saved at once)
    content: () => { const p = sceneParts(r, sceneNow()); return p && (p.content.place || p.content.text || p.content.narration || p.content.captionText) ? p.content : null; },
    duration: () => sceneParts(r, sceneNow())?.duration || PREVIEW_SECS,
    layers: { read: (key) => isOverlay(key) ? overlays.read(key) : ly[key] || {}, put: (key, f, v) => { if (isOverlay(key)) return overlays.put(key, f, v); ly[key] = { ...(ly[key] || {}) }; if (v == null) delete ly[key][f]; else ly[key][f] = v; if (!Object.keys(ly[key]).length) delete ly[key]; },
      all: lyClean, clear: () => { Object.keys(ly).forEach((k) => delete ly[k]); overlays.unorder(); }, nameOf: (key) => isOverlay(key) ? overlays.name(key) : scenePicName(r, { ...c, images: imagesAfterDels(live().cc.images || {}) }, key),
      del: (key) => {   // (2026-12-08, owner) delete a character or thing from this scene
        if (!confirm(memberDeleteAsk(st, key, ed.layers.nameOf(key).replace(/^\S+ /, "")))) return;
        const [kd, sn] = key.split("."), snap = { ...castSnap(st), ly: JSON.parse(JSON.stringify(ly)), n: dels.length, ctab: ui.ctab, name: ed.layers.nameOf(key).replace(/^\S+ /, "") }, moved = castDelete(st, tplNeeds(st), key);
        const nl = keysAfterDelete(ly, kd, Number(sn)); Object.keys(ly).forEach((k) => delete ly[k]); Object.assign(ly, nl);
        dels.push(key); showingAfterDelete(ui, key);
        ui.lyUndo = { snap, note: `Deleted ${snap.name || memberWord(key)} from this scene${moved ? `; ${moved} moment${moved === 1 ? "" : "s"} now start${moved === 1 ? "s" : ""} at the scene's start` : ""}.` };
        dirty(); draw(); },
      undoNote: () => ui.lyUndo?.note || "",
      undo: () => { const u = ui.lyUndo; if (!u) return; castRestore(st, u.snap); Object.keys(ly).forEach((k) => delete ly[k]); Object.assign(ly, u.snap.ly); dels.length = u.snap.n; ui.ctab = u.snap.ctab; delete ui.lyUndo; draw(); } },
    changed: () => dirty(), redraw: () => draw() };
  const edBody = `<div class="stp-ed tpe"></div>
    <details class="clip-prompt stp-spec-box" style="margin-top:8px"><summary>Instructions for this scene (as saved)</summary><pre class="tp-instr stp-spec"></pre></details>`;
  const allBtn = `<button type="button" class="ghost stp-all" data-tip="Back to the template as it is: every part, the cast, layers and sounds">↺ All as the template</button>`;
  const save = async () => { if (overlays.changed() && !(await overlays.save(`Arranged the smart overlays of ${clipLabel(c, i)} in “${short(r.title)}”`).then(() => true).catch(() => false))) return false;
    Object.keys(ov).forEach((k) => delete ov[k]);
    const cn = live().cc, own = cn.images || {}, dif = sceneDiff(t, st), imgs = { ...imagesAfterDels(own), layers: lyClean() }; if (!Object.keys(imgs.layers).length) delete imgs.layers;
    const styleChanged = !sameJson(tpeStyleBody(st), { video_style: cn.video_style || null, video_style_settings: cn.video_style_settings && Object.keys(cn.video_style_settings).length ? cn.video_style_settings : null }), bgChanged = !sameJson(bgNow(), cn.bg || {}), picsChanged = lyChanged() || dels.length > 0, vmNow = voiceAfterDels(cn.voice_more), vmChanged = dels.length > 0 && !sameJson(vmNow, cn.voice_more || []), textNow = (st.on_screen_text || "").trim() || null, textChanged = textNow !== (cn.on_screen_text || null), capChange = captionChange(st, cn);
    return editStep(`Changed the template in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { overrides: dif.overrides, template_settings: dif.template_settings, cast: dif.cast, sfx: dif.sfx, elements: dif.elements, ...(picsChanged ? { images: imgs } : {}), ...(vmChanged ? { voice_more: vmNow } : {}), ...(bgChanged ? { bg: bgNow() } : {}), ...(styleChanged ? tpeStyleBody(st) : {}), ...(textChanged ? { on_screen_text: textNow } : {}), ...(capChange?.[0] || {}) },
      { overrides: cn.overrides || {}, template_settings: cn.template_settings || {}, cast: cn.cast || null, sfx: cn.sfx ?? null, elements: cn.elements ?? null, ...(picsChanged ? { images: own } : {}), ...(vmChanged ? { voice_more: cn.voice_more || [] } : {}), ...(bgChanged ? { bg: cn.bg || {} } : {}), ...(styleChanged ? { video_style: cn.video_style ?? null, video_style_settings: cn.video_style_settings ?? null } : {}), ...(textChanged ? { on_screen_text: cn.on_screen_text ?? null } : {}), ...(capChange?.[1] || {}) }, pagePath(), false).then(() => { toast("Saved for this scene"); delete ui.lyUndo; return true; }).catch(() => false); };
  if (inline) {
    inline.innerHTML = `<div class="re-tpl-h"><div class="re-tpl-text"><b>🧩 Template editor</b><span class="muted">${esc(clipLabel(c, i))}'s template, for this scene only: it starts as “${esc(t.name)}”.</span></div>
      <span class="row" style="gap:8px"><button type="button" class="ghost small stp-discard" disabled data-tip="Back to this scene as it was saved">Discard changes</button><button type="button" class="ghost small stp-as-tpl" data-tip="Keep this scene's version as a template of its own, to use again">Save as a template</button><button type="button" class="small stp-save" disabled>Save for this scene</button></span></div>
      ${edBody}<div class="row" style="margin-top:10px">${allBtn}</div>`;
    $(".stp-save", inline).onclick = async (e) => {
      e.currentTarget.disabled = true; dirty(false);   // (saved: the page drawn again shows the scene as saved)
      if (await save()) delete STP_KEEP[c.id]; else dirty();
    };
    // (2026-12-30, owner: moved here from the Scene tab's Template row) it is made from the scene as saved, so changes not saved yet are said first
    $(".stp-as-tpl", inline).onclick = () => {
      const { rr, cc } = live();
      if (K.dirty) return toast("Press Save for this scene first: a template is made from the scene as saved.");
      if (!sceneTweaked(cc)) return toast(`Nothing is changed in this scene yet: it looks as “${t.name}” does.`);
      saveSceneTemplate(rr, cc, i, base);
    };
    $(".stp-discard", inline).onclick = () => {
      if (!confirm("Discard your changes to this scene's template?")) return;
      delete STP_KEEP[c.id]; const { rr, cc } = live(); sceneTplDialog(rr, cc, i, base, null, inline);
    };
  } else modal(`<h2>${esc(clipLabel(c, i))}: its template, for this scene only</h2><div class="muted" style="font-size:var(--size-note)">Starts as “${esc(t.name)}”, the same editor as the template's own page. What you change here is for this scene only.</div>
    ${edBody}
    <div class="row between" style="margin-top:14px">${allBtn}<span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" data-save>Save for this scene</button></span></div>`,
  save, { cls: "wide xwide", onClose: () => { ed.pv?.stop(); listenStop("sfx"); AFTER_RENDER.delete(fill); } });
  const m = inline ? null : $("#modal"), root = inline || $("#modal-body"), host = $(".stp-ed", root);
  const draw = () => { ed.pv?.stop(); host.innerHTML = tplEditorGrid(ed); wireTplEditor(host, ed); fill(); };
  // (2026-12-08, owner: the clip editor's BG and Images tabs merged in here) Backdrop → Background and Staging →
  // Element-wise → 🖼 Picture show the scene's own background and pictures, wired as they were (each change saved on the
  // scene at once, stored as before), and drawn again whenever the page is (after such a change).
  function fill() {
    if (!host.isConnected) { AFTER_RENDER.delete(fill); if (inline) { ed.pv?.stop(); listenStop("sfx"); } return; }
    const hb = $('[data-host="bg"]', host), hp = $('[data-host="pics"]', host), hx = $('[data-host="xb"]', host);
    if (!hb && !hp && !hx) return;
    if (hx) {   // (2026-12-19) Blocks → 📊 Smart overlays: the add-on draws them; without it, who to ask (no disappearing features)
      const { rr: xr, cc: xc } = live(), xb = ADDONS["explainer-blocks"];
      if (xb?.panel) xb.panel(hx, xr, xc, i, overlays.moved);
      else if (!hx.querySelector(".xb-missing")) {
        xbMissingCard(hx);
      }
      if (!hb && !hp) return;
    }
    const { rr, cc: cs } = live(), lv = afterDels(keysAfterDelete, cs.images?.layers || {});   // (renumbered past this draft's deletes)
    // (2026-12-08) with a delete not saved yet, the scene's pictures are drawn as they'll be after it and can't be
    // changed (they save at once, by position, so a change now would land on the wrong one) until it's saved
    const cc = dels.length ? { ...cs, images: { ...imagesAfterDels(cs.images || {}), layers: lv } } : cs;
    const lock = (el) => { if (!dels.length || !el) return el; el.inert = true; el.classList.add("stp-locked");
      const n = document.createElement("p"); n.className = "muted stp-lock-note"; n.style.fontSize = "12px"; n.textContent = "🔒 Save this scene first to change its pictures here: a delete isn't saved yet."; return [n, el]; };
    // how one faces, talks and goes on across the cut are set here at once: the pop-up's draft of the layers follows
    new Set([...Object.keys(lv), ...Object.keys(ed.layers.all())]).forEach((k) => ["faces", "talks", "lipsync", "carry"].forEach((f) => ed.layers.put(k, f, lv[k]?.[f] ?? null)));
    const inner = (html) => { const tp = document.createElement("template"); tp.innerHTML = html; const d = tp.content.querySelector("details"); d.querySelector(":scope > summary")?.remove(); return d; };
    const allVars = (d) => d.querySelector(".spv[data-key='all']");
    if (hb) {
      const d = inner(sceneBg(rr, cc)), mo = $(".bg-mo-ed", d)?.parentElement;
      if (mo) { mo.previousElementSibling?.remove(); mo.remove(); }   // Atmosphere is its own tab here
      const eh = [...d.querySelectorAll(":scope > .re-pane-h")].find((x) => /^Elements/.test(x.textContent.trim()));   // and so is Ambient motion
      while (eh?.nextElementSibling) eh.nextElementSibling.remove();
      eh?.remove();
      const va = allVars(inner(scenePictures(rr, cc)));
      hb.replaceChildren(...d.childNodes);
      if (va) hb.append(...[lock(va.parentElement?.classList.contains("sp-box") ? va : va.parentElement || va)].flat());
    }
    if (hp) {
      whoCardsNow(host, ui);
      const who = hp.dataset.who, n = Number(who.slice(1)) + 1;
      if (who[0] === "c") SP_MOREC[cc.id] = Math.max(SP_MOREC[cc.id] || 0, n); else SP_MORE[cc.id] = Math.max(SP_MORE[cc.id] || 0, n);
      (SP_UI[cc.id] ||= { who, tab: {} }).who = who;
      const d = inner(scenePictures(rr, cc)), va = allVars(d);
      $(".sp-who", d)?.closest(".ss-grid")?.remove();   // which one: Element-wise's picture cards; its tabs: Element-wise's one row
      $$(".sp-member > :not(.sp-comp), .sp-nochars", d).forEach((x) => x.remove());
      showPicTab(d, PIC_TABS[who[0]].some(([k]) => k === ui.ccomp) ? ui.ccomp : "pic");
      if (va) (va.parentElement?.classList.contains("sp-box") ? va : va.parentElement || va).remove();   // every picture's variants: under Backdrop
      $$(".sp-member", d).forEach((m) => { m.hidden = m.dataset.who !== who; });   // the others stay (hidden): a picture picked keeps theirs
      if (dels.length) { const box = document.createElement("div"); box.append(...d.childNodes); hp.replaceChildren(...lock(box)); }
      else hp.replaceChildren(...d.childNodes);
    }
    wireClipPictures({ r: rr, c: cs, i, base, el: host });
  }
  AFTER_RENDER.add(fill);
  if (keep?.dirty) dirty(); else if (inline) dirty(false);   // (the box drawn again after Discard: clean)
  // a hosted control that opens a chooser of its own (a picture, a picture's variants) uses this same pop-up window: once
  // it closes, this pop-up comes back as it was, with what wasn't saved yet
  host.addEventListener("click", (e) => {
    if (inline || !e.target.closest(".stp-host [data-pic], .stp-host .sp-var-edit")) return;   // (the box stays on the page under a chooser)
    const back = { st, ly, dirty: MODAL.dirty, dels };
    setTimeout(() => { MODAL.dirty = false; }, 0);   // the chooser itself has nothing to save (this pop-up's changes come back with it)
    m.addEventListener("close", () => setTimeout(() => { if (m.open) return; const { rr, cc } = live(); sceneTplDialog(rr, cc, i, base, back); }, 0), { once: true });
  }, true);
  // (2026-12-20) the inline box outlives one editor: the box's last handler goes, so a click doesn't run every editor drawn here
  if (root._stpAll) root.removeEventListener("click", root._stpAll);
  root._stpAll = (e) => {
    if (!e.target.closest(".stp-all")) return;
    Object.assign(st, sceneDraft(t, { ...c, overrides: {}, template_settings: {}, cast: null, sfx: null, elements: null, bg: {}, video_style: "", video_style_settings: null, on_screen_text: st.on_screen_text }), { captions: st.captions }); ed.layers.clear(); dirty(); draw();
  };
  root.addEventListener("click", root._stpAll);
  $(".stp-spec-box", root).addEventListener("toggle", async (e) => {
    if (!e.target.open) return;
    const d = await fetch(`/api/${base}/template-spec`).then((x) => x.ok ? x.json() : null).catch(() => null);
    $(".stp-spec", root).textContent = typeof d?.instructions === "string" ? d.instructions : "Couldn't load the instructions.";   // (code review 2026-12-08 #46) not "undefined"
  });
  draw();
}

// ＋ Save as a template (2026-12-02, owner): a scene whose template was changed for itself becomes a template of its own,
// named and described, with its tags: its parts and settings, cast (its Layers' places folded in), sounds and
// background elements. It can then be this scene's template (its own changes cleared, as they're in it now) and one
// of this video's templates.
function sceneAsTemplate(c, t) {
  const st = sceneDraft(t, c), ly = c.images?.layers || {};
  let cast = st.cast ? JSON.parse(JSON.stringify(st.cast)) : null;
  const slot = (kind, k) => {   // the cast entry a layer key names, made when it isn't there yet
    cast = cast || {};
    if (kind === "characters") { const cs = cast.characters = Array.isArray(cast.characters) ? cast.characters : []; while (cs.length <= k) cs.push({}); return cs[k]; }
    const th = cast.things = cast.things || {}, it = th.items = Array.isArray(th.items) ? th.items : []; while (it.length <= k) it.push({}); return it[k];
  };
  Object.entries(ly).forEach(([key, v]) => {
    const [kind, n] = key.split("."), k = Number(n);
    if (!["characters", "things"].includes(kind) || !Number.isInteger(k)) return;
    const o = slot(kind, k);
    if (v.x != null) o.x = v.x;
    if (v.y != null) o[kind === "characters" ? "lift" : "y"] = v.y;
    ["size", "turn", "tilt", "rotate", "opacity", "z"].forEach((f) => { if (v[f] != null) o[f] = v[f]; });
  });
  return { slots: st.slots, settings: st.settings, cast, sfx: st.sfx || [], elements: st.elements || [], bg_motion: st.bg_motion || [] };
}
function saveSceneTemplate(r, c, i, base) {
  const t = tplOf(c.template_effective);
  if (!t) return toast("This scene has no template to start from.");
  const taken = new Set(TPL().templates.map((x) => x.name.toLowerCase()));
  let name0 = `${t.name} (custom)`.slice(0, 60);
  for (let n = 2; taken.has(name0.toLowerCase()); n++) name0 = `${t.name} (custom ${n})`.slice(0, 60);
  modal(`<h2>Save as a template</h2>
    <div class="muted" style="font-size:var(--size-note)">${esc(clipLabel(c, i))}'s version of “${esc(t.name)}”: its parts and settings, cast and where each one stands, sounds and background elements, as a template of its own. “${esc(t.name)}” stays as it is.</div>
    <label>Name</label><input name="name" required maxlength="60" value="${esc(name0)}">
    <label>Description <span class="muted" style="font-weight:400">what it's for (optional)</span></label><textarea name="note" rows="3" maxlength="300" placeholder="e.g. Two warriors facing, dust drifting, a horn on the first word">${esc(t.note || "")}</textarea>
    <label>Tags</label>${tagEditor("tags", (t.tags || []).join(", "))}
    <label class="check" style="margin-top:10px"><input type="checkbox" role="switch" name="use" checked> Use it for this scene from now on ${help("The scene's template becomes the new one, and its own changes are cleared (they're in the template now). The new template is added to this video's templates (Setup → Templates).")}</label>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save the template</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim(), note = String(fd.get("note") || "").trim(), tags = String(fd.get("tags") || "").split(",").map((x) => x.trim()).filter(Boolean), use = !!fd.get("use");
    if (!name) { toast("Give it a name."); return false; }
    const body = { from: t.id, name, note, ...sceneAsTemplate(c, t) };
    let made = null;
    const was = { template: c.template ?? null, overrides: c.overrides || {}, template_settings: c.template_settings || {}, cast: c.cast || null, sfx: c.sfx ?? null, elements: c.elements ?? null, bg: c.bg || {} };
    const { motion: _m, ...bgRest } = c.bg || {};
    const tplsWas = r.templates || [];
    const ok = await act(`Saved “${name}” as a template from ${clipLabel(c, i)}`, async () => {
      made = await call("POST", "templates", body);
      let listed = false;
      try {
        if (tags.length) await call("POST", "templates/tags", { id: made.id, tags }).catch(() => null);
        if (use) {
          await call("POST", `reels/${r.id}`, { templates: [...new Set([...tplsWas, made.id])] }); listed = true;
          await call("POST", base, { template: made.id, overrides: {}, template_settings: {}, cast: null, sfx: null, elements: null, bg: bgRest });
        }
      } catch (e) {   // (code review 2026-12-08 #46) a step after it failed: the video's list as it was, the new template into Recently deleted
        if (listed) await call("POST", `reels/${r.id}`, { templates: tplsWas }).catch(() => null);
        await call("DELETE", `templates/${made.id}`).catch(() => null);
        made = null; await refresh(true); throw e;
      }
      await refresh(true);
      return true;
    }, async () => {   // back: the scene as it was, the video's list as it was, the template into Recently deleted
      if (use) { await call("POST", base, was); await call("POST", `reels/${r.id}`, { templates: tplsWas }); }
      if (made) await call("DELETE", `templates/${made.id}`);
      await refresh(true);
    }).catch(() => false);
    if (!ok) return false;
    toast(`“${name}” saved in Catalog → Templates${use ? ", and this scene uses it" : ""}`);
  }, { cls: "wide" });
  wireTagEditors($("#modal-body"));
}

