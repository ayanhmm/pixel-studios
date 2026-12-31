// (code review 2026-12-08 #39) cards with no edits of their own follow the voices as they are now (an agent may have
// added some): the copy is taken again; cards with edits are kept
function pvCards(p) {
  const now = JSON.stringify(p.voices || []);
  if (!PV_EDIT[p.id] || (JSON.stringify(PV_EDIT[p.id]) === PV_BASE[p.id] && now !== PV_BASE[p.id])) { PV_EDIT[p.id] = JSON.parse(now); PV_BASE[p.id] = now; }
  return PV_EDIT[p.id];
}
function projectVoices(p, o = {}) {
  const isV = o.kind === "reels", proj = isV ? o.project : p, pm = isV ? (p.voice_model || proj?.voice_model || "") : p.voice_model, whose = isV ? "the video" : "the project";
  const vs = pvCards(p), models = (S.local_models || []).filter((x) => x.role === "voice");
  const langs = RO().languages || [];
  // (2026-12-02) the model a card really speaks with: its own, else the project's, else the first voice model (as its
  // Model menu says); its Voice is a menu of that model's voices (it was a typed box whose hints were often empty)
  const modelOf = (v) => models.find((x) => x.id === v.model) || models.find((x) => x.id === pm) || models[0];
  const card = (v, i) => { const m = modelOf(v), mv = m?.voices || [];
    return `<div class="pv-card ${v.default ? "def" : ""}" data-pv="${i}"><div class="row between"><input class="pv-name" maxlength="40" value="${esc(v.name || "")}" placeholder="Name, e.g. Narrator, Kid, Guruji" aria-label="Name">
        <span class="row" style="gap:4px"><button type="button" class="ghost small icon-only pv-def" aria-pressed="${!!v.default}" data-tip="${v.default ? "The default: scenes without a pick speak with it" : "Make it the default"}">${v.default ? "★" : "☆"}</button><button type="button" class="mini-btn pv-del" aria-label="Remove this voice" data-tip="Remove this voice">${ICON.cross}</button></span></div>
      <div class="ss-grid"><label>Model</label><select class="pv-model"><option value="">As ${whose} (${esc(models.find((x) => x.id === pm)?.name || models[0]?.name || "none")})</option>${optionList(models, v.model)}</select>
        <label>Voice</label><select class="pv-voice"><option value="">The model's first${mv[0] ? ` (${esc(mv[0])})` : ""}</option>${mv.map((x) => `<option value="${esc(x)}" ${v.voice === x ? "selected" : ""}>${esc(x)}</option>`).join("")}${v.voice && !mv.includes(v.voice) ? `<option value="${esc(v.voice)}" selected>${esc(v.voice)} (not one of ${esc(m?.name || "this model")}'s)</option>` : ""}</select>
        <label>Made</label><select class="pv-style"><option value="">As ${whose}</option><option value="plain" ${v.style === "plain" ? "selected" : ""}>Plain</option><option value="expressive" ${v.style === "expressive" ? "selected" : ""}>Expressive</option></select>
        <label>Speed</label><span class="row" style="gap:6px"><input type="number" class="pv-speed" min="0.5" max="2" step="0.05" value="${v.speed ?? ""}" placeholder="1" style="width:80px"> ×</span>
        <label>Language</label><select class="pv-lang"><option value="">As ${whose}</option>${optionList(langs, v.language)}</select>${actingRows(v, m)}</div>
      <input class="pv-note" aria-label="About this voice (optional)" maxlength="200" value="${esc(v.note || "")}" placeholder="Who it is, how it sounds (optional; agents read it)">
      <button type="button" class="ghost small pv-fx" data-tip="The voice studio's cleaning and voice settings (clean it, pitch, bass, echo, autotune…), put on every voice this card makes, right after it's made">🎛 Effects: ${esc(fxSummary(v.effects))}</button></div>`; };
  const fromProj = isV ? (proj?.voices || []) : [];
  return `<div class="pv-box" data-pvo="${esc(p.id)}"><div class="row between" style="margin-top:12px"><b style="font-size:var(--size-note)">Voices of this ${isV ? "video" : "project"}</b>${help(isV
      ? "This video's own named voices: each one a voice model with its own voice, way of speaking, speed and language. Its scenes pick one in their Voice tab, from these and the project's (below); a scene without a pick speaks with this video's ★ default, else the project's. Without any voices here or on the project, the settings above are used."
      : "Named voices: each one a voice model with its own voice, way of speaking, speed and language. A scene picks one in its Voice tab (or the same as the scene before); scenes without a pick speak with the ★ default. Without any voices here, the settings above are used.")}</div>
    <div class="pv-grid">${vs.map(card).join("")}${vs.length >= 12 ? "" : `<button type="button" class="pv-card pv-add" ${models.length ? "" : `disabled data-tip="Add a voice model in Connections → Audio based first"`}>＋ A voice</button>`}</div>${vs.length >= 12 ? `<div class="muted" style="font-size:var(--size-small)">12 voices is the most a ${isV ? "video" : "project"} keeps.</div>` : ""}
    ${isV ? `<div class="re-pane-h" style="margin-top:12px">From the project <span class="muted" style="font-weight:normal">(change them on its page → Default settings → Voice)</span></div>
      ${fromProj.length ? `<div class="pv-grid pv-ro">${fromProj.map((v) => { const m = modelOf(v); return `<div class="pv-card ${v.default && !vs.some((x) => x.default) ? "def" : ""}"><b>${v.default ? "★ " : ""}${esc(v.name)}</b><span class="muted" style="font-size:var(--size-small)">${esc([m?.name, v.voice || (m?.voices || [])[0], v.style, v.speed ? `${v.speed}×` : "", v.language ? langName(v.language) : ""].filter(Boolean).join(" · "))}</span>${v.note ? `<span class="muted" style="font-size:var(--size-small)">${esc(v.note)}</span>` : ""}</div>`; }).join("")}</div>`
        : `<div class="muted" style="font-size:var(--size-small)">The project has no voices of its own.</div>`}` : ""}
    <div class="row" style="gap:8px;margin-top:6px"><button type="button" class="small pv-save" disabled>Save voices</button><span class="muted pv-state" style="font-size:var(--size-small)"></span></div></div>`;
}
// (2026-12-29) a voice card's description and voice sample: shown only when its model uses them (its "acting" in
// pixel-host.json). The sample is audio from the Library, used only with the owner's own voice or with permission,
// and sent only to the voice model on this Mac.
function actingRows(v, m) {
  const a = m?.acting || {}, vsm = vsmOf(v.sample), au = v.sample && !vsm ? (S.audio || []).find((x) => x.id === v.sample) : null;
  return (a.voice_description ? `<label>Description ${help("This model makes a voice from words: who speaks and how they sound, like “A warm, slow old woman's voice”. Every line of this voice uses the same description, so it stays one person.")}</label><textarea class="pv-desc" rows="2" maxlength="300" placeholder="${esc(vsm?.description ? `As the voice sample: ${vsm.description}` : "Who speaks and how they sound")}">${esc(v.description || "")}</textarea>` : "")
    // (2026-12-31, owner) a voice of the Catalog (Audio → Voice samples): copied by a model that copies, its description read by one that makes a voice from words
    + (a.voice_sample || a.voice_description ? `<label>Voice sample ${help(`A person's voice from Catalog → Audio → Voice samples. ${a.voice_sample ? "This model copies the voice from its recording (up to 30 seconds), and uses the variant of a line's delivery when it has one. Your own sound from the Library works too: only your own voice, or one you have permission to use. It is sent only to the voice model on this Mac." : "This model can't copy a recording: it is given the sample's description, unless you write one above."}`)}</label>
      <span class="row" style="gap:6px;flex-wrap:wrap"><button type="button" class="ghost small pv-vsm">${vsm ? esc(vsm.name) : VSM_ID.test(v.sample || "") ? "Not in the Catalog any more" : "Choose a voice…"}</button>${a.voice_sample ? `<button type="button" class="ghost small pv-sample">${au ? esc(au.name) : v.sample && !VSM_ID.test(v.sample) ? "Not in the Library any more" : "From the Library…"}</button>` : ""}${v.sample ? `<button type="button" class="mini-btn pv-sample-x" data-tip="Take the sample away" aria-label="Take the sample away">${ICON.cross}</button>` : ""}</span>
      ${a.voice_sample && v.sample && !VSM_ID.test(v.sample) ? `<span></span><label class="check" style="margin:0"><input type="checkbox" class="pv-sample-ok" ${v.sample_ok ? "checked" : ""}> It's my own voice, or I have permission to use it</label>` : ""}` : "");
}
// (2026-12-02, owner) a voice card's studio effects, in a few words: the voice studio's own words when it's installed
// (2026-12-03: an add-on); without it they're kept on the card but not put on its voices, and the card says so
const fxSummary = (fx) => !fx ? "none" : addOn("voice-studio")?.summary ? addOn("voice-studio").summary(fx) : "set, not applied (the voice studio isn't installed)";
function wireProjectVoices(p, o = {}) {
  const sel = `.pv-box[data-pvo="${CSS.escape(p.id)}"]`, box = $(sel);
  if (!box) return;
  const isV = o.kind === "reels", pm = isV ? (p.voice_model || o.project?.voice_model || "") : p.voice_model;
  const vs = PV_EDIT[p.id], redraw = () => { box.outerHTML = projectVoices(p, o); wireProjectVoices(p, o); dirty(); };
  const dirty = () => { const b = $(`${sel} .pv-save`); if (b) b.disabled = JSON.stringify(PV_EDIT[p.id]) === JSON.stringify(p.voices || []); };
  ["input", "change"].forEach((ev) => box.addEventListener(ev, (e) => {
    e.stopPropagation();   // not the Default settings' own Save
    const c = e.target.closest("[data-pv]");
    if (!c) return;
    const v = vs[Number(c.dataset.pv)], t = e.target, put = (k, val) => { if (val === "" || val == null) delete v[k]; else v[k] = val; };
    if (t.matches(".pv-name")) v.name = t.value;
    if (t.matches(".pv-model")) {
      put("model", t.value);
      if (ev !== "change") return;
      const models = (S.local_models || []).filter((x) => x.role === "voice"), nm = models.find((x) => x.id === v.model) || models.find((x) => x.id === pm) || models[0];
      if (v.voice && !(nm?.voices || []).includes(v.voice)) delete v.voice;   // that model has no such voice
      return redraw();
    }
    if (t.matches(".pv-voice")) put("voice", t.value.trim());
    if (t.matches(".pv-style")) put("style", t.value);
    if (t.matches(".pv-speed")) put("speed", t.value === "" ? "" : Number(t.value));
    if (t.matches(".pv-lang")) put("language", t.value);
    if (t.matches(".pv-note")) put("note", t.value.trim());
    if (t.matches(".pv-desc")) put("description", t.value.trim());
    if (t.matches(".pv-sample-ok")) put("sample_ok", t.checked || "");
    dirty();
  }));
  box.addEventListener("click", async (e) => {
    const c = e.target.closest("[data-pv]");
    if (e.target.closest(".pv-add")) { if (vs.length >= 12) return;   // (2026-12-02 #30) the studio keeps at most 12
      vs.push({ name: `Voice ${vs.length + 1}`, ...(vs.length ? {} : { default: true }) }); return redraw(); }
    if (e.target.closest(".pv-fx") && c) {   // its studio effects, in a pop-up; kept with Save voices
      const i = Number(c.dataset.pv);
      const studio = needAddOn("voice-studio");   // (2026-12-03) an add-on
      if (!studio) return;
      return studio.effectsDialog(vs[i], (fx) => {
        if (fx) vs[i].effects = fx; else delete vs[i].effects;
        setTimeout(() => {   // after the pop-up closes (the page may have been drawn again meanwhile): the box as it is now
          const now = $(`.pv-box[data-pvo="${CSS.escape(p.id)}"]`); if (!now) return;
          now.outerHTML = projectVoices(p, o); wireProjectVoices(p, o);
          const b = $(`.pv-box[data-pvo="${CSS.escape(p.id)}"] .pv-save`); if (b) b.disabled = JSON.stringify(PV_EDIT[p.id]) === JSON.stringify(p.voices || []);
        });
      });
    }
    if (e.target.closest(".pv-sample") && c) {   // (2026-12-29) a voice sample from the Library
      const id = await pickAudio({ title: "Choose a voice sample (your own voice, or one you may use)" });
      if (id) { vs[Number(c.dataset.pv)].sample = id; return redraw(); }
      return;
    }
    if (e.target.closest(".pv-vsm") && c) {   // (2026-12-31) a voice of the Catalog
      const x = vs[Number(c.dataset.pv)], id = await pickVoiceSample({ cur: x.sample });
      if (id) { x.sample = id; delete x.sample_ok; return redraw(); }
      return;
    }
    if (e.target.closest(".pv-sample-x") && c) { delete vs[Number(c.dataset.pv)].sample; delete vs[Number(c.dataset.pv)].sample_ok; return redraw(); }
    if (e.target.closest(".pv-del") && c) { vs.splice(Number(c.dataset.pv), 1); if (vs.length && !vs.some((x) => x.default)) vs[0].default = true; return redraw(); }
    if (e.target.closest(".pv-def") && c) { vs.forEach((x, k) => { if (k === Number(c.dataset.pv)) x.default = true; else delete x.default; }); return redraw(); }
    if (e.target.closest(".pv-save")) {
      if (vs.some((x) => !String(x.name || "").trim())) return toast("Give every voice a name.");
      const d = await (isV ? editStep(`Changed the voices of “${short(p.title)}”`, `reels/${p.id}`, { voices: vs }, { voices: p.voices || [] }, location.pathname, false)
        : editStep(`Changed the voices of “${p.name}”`, "projects", { id: p.id, voices: vs }, { id: p.id, voices: p.voices || [] }, location.pathname, false)).catch(() => null);
      if (!d) return;
      delete PV_EDIT[p.id]; delete PV_BASE[p.id]; toast("Voices saved");
    }
  });
  dirty();   // (code review 2026-12-08 #39) edits kept from before this drawing can still be saved
}
// A project's own user instructions (its page → Prompts tab; called User instructions until 2026-12-19): like Concepts → User's instructions, for this
// project only. Agents read them with yours (user-data/work/project-instructions/<id>.md beside user-instructions.md).
let PUI_TAB = "own";   // a project's User instructions: its own instructions, or its creation style
function projectInstructions(p) {
  if (!agentsOn()) return `<h3>Prompts for this project</h3>${noAgentNote()}`;
  const tabs = tabBar([["own", "🧭 Instructions"], ["style", "🎨 Creation style"]], PUI_TAB, { attr: "puitab", cls: "imp-tabs pui-tabs", label: "Prompts" });
  return tabs + `<div class="pui-pane" data-pp="own" ${PUI_TAB === "own" ? "" : "hidden"}>${projectOwnInstructions(p)}</div><div class="pui-pane" data-pp="style" ${PUI_TAB === "style" ? "" : "hidden"}>${projectStyles(p)}</div>`;
}
function projectOwnInstructions(p) {
  const mine = (S.instructions || []).filter((x) => x.project === p.id), on = mine.filter((x) => x.enabled).length;
  const card = (x) => libCardHtml(LIBS.instructions, x, { project: true });
  return `<div class="row between"><div class="row" style="gap:6px"><h3>Prompts for this project</h3>${help("Rules for AI agents that apply to this project only, on top of your own (Concepts → User's instructions). Where the two differ, this project's rule wins for this project. Agents read them from user-data/work/project-instructions/<project id>.md, next to user-instructions.md.")}</div>
      <span class="row" style="gap:8px"><span class="muted" style="font-size:var(--size-small)">${on} of ${mine.length} on</span><a href="${addr("instructions")}" class="small pui-all">Your own instructions ↗</a><button type="button" class="icon-only pui-new" data-tip="New instruction for this project" aria-label="New instruction">＋</button></span></div>
    <div class="muted" style="font-size:var(--size-note);margin-top:4px">For example “Narration in English only for this project”, “Always use the Presenter template”, or “Kids audience: no scary images”.</div>
    ${mine.length ? `<div class="card-grid script-grid" style="margin-top:10px">${mine.map(card).join("")}</div>` : `<div class="empty">None yet: press <b>＋</b> to write one.</div>`}`;
}
function wireProjectInstructions(p) {
  const pane = $("#proj-ui");
  if (!pane || !agentsOn()) return;
  $(".pui-new", pane).onclick = () => instructionDialog(null, "", p.id);
  $(".pui-all", pane).onclick = (e) => { e.preventDefault(); go("instructions"); };
  wireTabBar(pane, "puitab", (k) => { PUI_TAB = k; }, { panes: [".pui-pane", "data-pp"] });
  $(".pst-all", pane).onclick = (e) => { e.preventDefault(); go("instructions", "styles"); };
  $$(".pst-row", pane).forEach((row) => {
    const h = row.dataset.header;
    $(".pst-pick", row).onchange = (e) => { const was = { ...(p.styles || {}) }, now = { ...was }; if (e.target.value) now[h] = e.target.value; else delete now[h];
      editStep(`Changed the ${h} style of “${p.name}”`, "projects", { id: p.id, styles: now }, { id: p.id, styles: was }, location.pathname, false).catch(() => {}); };
    $(".pst-new", row).onclick = () => styleDialog(null, h);
  });
  $$(".lib-card", pane).forEach((el) => wireLibCard(LIBS.instructions, el, (S.instructions || []).find((y) => y.id === el.dataset.lc), location.pathname));
}
