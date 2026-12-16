function renderTemplates() {
  const kindOpen = BLOCK_KINDS.includes(view.reelId) ? view.reelId : "";
  const tab = kindOpen ? "motion" : TP_TABS.includes(view.reelId) || TPL_ADDON_TABS[view.reelId] ? view.reelId : "templates";
  if (TPL_ADDON_TABS[tab]) return TPL_ADDON_TABS[tab].render();   // (an add-on's tab: the motion effects')
  if (tab === "audios" || tab === "images" || tab === "videos") return renderTemplateMedia(tab);
  if (tab === "explainers") return renderExplainerTab();
  if (tab === "movements") return renderMovements();
  if (tab === "poses") return renderPoses();
  if (tab === "aspects") return renderAspects();
  if (renderTemplates.tab !== tab) TP_PLAYING = "";   // another tab: nothing carries on
  renderTemplates.tab = tab;
  if (kindOpen) MI_KIND = kindOpen;
  if (!BLOCK_KINDS.includes(MI_KIND)) MI_KIND = TPL_SLOTS[0];
  const sk = tab === "templates" ? "tp-templates" : "mi-" + MI_KIND, tagsOf = tab === "templates" ? tplTagsOf : blkTagsOf;
  const here = tab === "templates" ? TPL().templates : TPL().blocks.filter((b) => b.kind === MI_KIND);
  const tf = tagFilter(sk, [...here.filter((x) => !x.builtin), ...here.filter((x) => x.builtin)], tagsOf);   // yours first
  const list = tf.list.filter((x) => matches(sk, [x.name, x.note, ...tagsOf(x)].join(" ")));
  const playBtn = `<span class="tp-card-play" aria-hidden="true">▶</span>`;   // shows ▶, or ⏹ while it plays
  const tplCard = (t) => `<div class="tp-card" data-tpl="${esc(t.id)}" tabindex="0" role="button">
      <div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${playBtn}<b class="tp-name grow">${esc(t.name)}</b>
        ${kebab(t.builtin ? [["open", "👁 Open"], ["dup", "⧉ Duplicate"], ["tags", "🏷 Tags"]] : [["open", "✎ Edit"], ["dup", "⧉ Duplicate"], ["tags", "🏷 Tags"], ["del", "🗑 Delete", "danger"]])}</div>
        <div class="muted tp-note">${esc(t.note || "")}</div>${tagLine(t)}
        <div class="tp-needs">Needs: ${esc(needsText(t.needs))}</div>
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${t.builtin ? "" : "ready"}">${t.builtin ? "built in" : "yours"}</span>${tpUsedBy(t.id).length ? `<span class="badge">${tpUsedBy(t.id).length} project${tpUsedBy(t.id).length === 1 ? "" : "s"}</span>` : ""}</div></div></div>`;
  const blkCard = (b) => `<div class="tp-card" data-blk="${esc(b.id)}" tabindex="0" role="button">
      <div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${playBtn}<b class="tp-name grow">${esc(b.name)}</b>
        ${kebab(b.builtin ? [["edit", "👁 Open"], ["dup", "⧉ Duplicate to change"], ["tags", "🏷 Tags"]] : [["edit", "✎ Edit"], ["dup", "⧉ Duplicate"], ["tags", "🏷 Tags"], ["del", "🗑 Delete", "danger"]])}</div>
        <div class="muted tp-note">${esc(b.note || "")}</div>${tagLine(b)}
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${b.builtin ? "" : "ready"}">${b.builtin ? "built in" : `yours · like ${esc(blockOf(b.base)?.name || b.base)}`}</span></div></div></div>`;
  const card = tab === "templates" ? tplCard : blkCard;
  const pg = pageOf(sk, list), bar = pageBar(sk, pg, list.length);
  const grid = `<div data-pg-anchor="${esc(sk)}"></div>${bar}<div class="card-grid tp-grid">${pg.items.map(card).join("") || emptyBox()}</div>${bar}`;
  // Template blocks: a tab along the top for each kind of block
  const tplSub = tplSubNav(tab);
  const miTabs = tab === "motion" ? `<nav class="re-tabs sub-nav mi-nav" aria-label="Kinds of block">${BLOCK_KINDS.map((k) => `<a href="${addr("templates", k)}" class="re-tab ${k === MI_KIND ? "on" : ""}" ${k === MI_KIND ? 'aria-current="page"' : ""} data-tip="${esc(kindNote(k))}"><span class="mi-ic">${KIND_ICON[k]}</span> ${esc(kindName(k))} <span class="muted">${TPL().blocks.filter((b) => b.kind === k).length}</span></a>`).join("")}</nav>` : "";
  $("#main").innerHTML = `
    ${catalogNav(tab)}
    ${tplSub}
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>${tab === "templates" ? "Templates" : "Template blocks"}</h2>
      ${help(tab === "templates" ? "A template is how a scene made by the studio looks and moves: one block from each folder of Template blocks (layout, background, characters, big text, captions, camera, transition, sound), with its own settings. Every project can use any of them: a project picks the ones it uses and its default; a video and a scene can choose another; a scene can change one part. The pictures come from the scene's characters, places and things. Click a card to play it in the play area on the right; its ⋮ opens it to see or change it. Built-in templates can't be changed: duplicate one to make it yours."
        : "The building blocks of templates: how the picture is laid out, how the background, characters, big text and captions move, the camera, the transition to the next scene, and the sound. One folder per kind. Blocks are styles and moves, never pictures. Built-in ones can't be changed: duplicate one to make your own, with its own settings. Click a card to play it in a sample scene, in the play area on the right; its ⋮ opens it.")}</div>
      ${tab === "templates" ? `<button type="button" class="icon-only" id="tp-new" data-tip="New template (starts as a copy of Story card)" aria-label="New template">＋</button>` : `<button type="button" class="icon-only" id="blk-new" data-tip="A new ${esc(kindName(MI_KIND).replace(/s$/, "").toLowerCase())} block of your own" aria-label="New block">＋</button>`}</div></div>
    ${miTabs}
    <div class="tp-layout"><div class="tp-list"><div class="row tp-search">${tab === "motion" ? `<span class="muted" style="font-size:12px">${esc(kindNote(MI_KIND))}</span>` : ""}<span class="grow"></span>${searchBox(sk, tab === "templates" ? "Search templates…" : `Search ${kindName(MI_KIND)}…`)}</div>
    ${tf.html}${grid}</div>
    <div class="tp-play card" role="region" aria-label="Play area"><div class="row between" style="gap:6px"><b class="tp-play-name">Play area</b>
      <button type="button" class="ghost small tp-play-stop" hidden data-tip="Stop it">⏹ Stop</button></div>
      <div class="tp-pv tp-play-pv"><div class="tp-stage"></div><span class="tp-pv-note">Press ▶ on a card to play it here</span></div>
      <div class="muted tp-play-note" style="font-size:12px">With sample pictures. Only one plays at a time.</div></div></div>`;
  wirePageBars($("#main"), () => renderPage());
  wireSearch(sk, () => { delete PG[sk]; renderPage(); });
  wireTagFilter(sk, () => { delete PG[sk]; renderPage(); });
  $("#tp-new")?.addEventListener("click", () => go("template", "new"));
  $("#blk-new")?.addEventListener("click", () => newBlockDialog(MI_KIND));
  // the play area: one stage on the right; ▶ on a card plays that card there (again: stops it). It carries on after the
  // page is drawn again (TP_PLAYING), and stops when another page is opened.
  const pa = $(".tp-play"), paStage = $(".tp-stage", pa), paStop = () => {
    paStage._stop?.(); paStage.innerHTML = ""; $(".tp-play-pv", pa).classList.remove("on"); $(".tp-play-stop", pa).hidden = true;
    $(".tp-play-name", pa).textContent = "Play area"; $$(".tp-card.playing").forEach((c) => { c.classList.remove("playing"); $(".tp-card-play", c).textContent = "▶"; });
    TP_PLAYING = "";
  };
  const paPlay = (el, name, get) => {
    paStop();
    const [slots, settings] = get();
    tplPreview(paStage, slots, settings, true);
    $(".tp-play-pv", pa).classList.add("on"); $(".tp-play-stop", pa).hidden = false; $(".tp-play-name", pa).textContent = "▶ " + name;
    el.classList.add("playing"); $(".tp-card-play", el).textContent = "⏹";
    TP_PLAYING = el.dataset.tpl ? "tpl:" + el.dataset.tpl : "blk:" + el.dataset.blk;
  };
  $(".tp-play-stop", pa).onclick = paStop;
  const wirePlay = (el, name, get) => {   // clicking the card (not its ⋮) plays it in the play area; again stops it
    const toggle = () => { hideTip(); if (el.classList.contains("playing")) paStop(); else paPlay(el, name, get); };
    el.onclick = (e) => { if (!e.target.closest(".kebab")) toggle(); };
    el.onkeydown = (e) => { if (e.target === el && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); toggle(); } };
    if (TP_PLAYING === (el.dataset.tpl ? "tpl:" + el.dataset.tpl : "blk:" + el.dataset.blk)) paPlay(el, name, get);
  };
  $$("[data-tpl]").forEach((el) => {
    const t = tplOf(el.dataset.tpl);
    wirePlay(el, t.name, () => [t.slots, t.settings]);
    const open = () => go("template", t.id);
    el.addEventListener("kebab", (e) => {
      if (e.detail === "open") open();
      if (e.detail === "dup") { TPED.id = ""; go("template", "new~" + t.id); }
      if (e.detail === "tags") editTags(t.name, t.tags, (x) => editStep(`Changed the tags of “${t.name}”`, "templates/tags", { id: t.id, tags: x }, { id: t.id, tags: t.tags || [] }, pagePath(), false));
      if (e.detail === "del" && confirm(`Delete the template “${t.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `templates/${t.id}`).then(() => toast(`Deleted “${t.name}”`)).catch(() => {});
    });
  });
  $$("[data-blk]").forEach((el) => {
    const b = blockOf(el.dataset.blk);
    wirePlay(el, b.name, () => b.kind === "bg_element" ? elementSolo(b) : [soloSlots(b), {}]);
    el.addEventListener("kebab", (e) => {
      if (e.detail === "edit") blockDialog(b, !b.builtin);
      if (e.detail === "dup") blockDialog(b, false);
      if (e.detail === "tags") editTags(b.name, b.tags, (x) => editStep(`Changed the tags of “${b.name}”`, "templates/tags", { id: b.id, tags: x }, { id: b.id, tags: b.tags || [] }, pagePath(), false));
      if (e.detail === "del" && confirm(`Delete the block “${b.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `templates/blocks/${b.id}`).then(() => toast(`Deleted “${b.name}”`)).catch(() => {});
    });
  });
}
// The fields for a block's settings (numbers with sliders, colours, choices, fonts); values = what's set now.
// pics: the pictures a picture setting may name ({id, name}); a scene's editor passes only its video's and project's own
// (code review 2026-12-02 #21: the server refuses others there); elsewhere every Catalog picture
function blockSettingsFields(b, values = {}, attr = "data-bs", disabled = false, pics = null) {
  if (!(b.settings || []).length) return `<div class="muted" style="font-size:12px">This block has no settings.</div>`;
  // (2026-12-12) settings an add-on adds to the block (its "addon": the motion effects' Letter by letter…) come under its name
  return `<div class="ss-grid">${b.settings.map((s, i) => {
    const v = values[s.key] ?? s.default, a = `${attr}="${esc(s.key)}" ${disabled ? "disabled" : ""}`;
    const head = s.addon && s.addon !== b.settings[i - 1]?.addon ? `<div class="bs-addon muted" role="heading" aria-level="4" style="grid-column:1/-1;font-size:12px;font-weight:600;margin-top:8px">${esc(s.addon)}</div>` : "";
    const input = s.type === "number" ? `<span class="row" style="gap:8px"><input type="range" ${a} min="${esc(s.min)}" max="${esc(s.max)}" step="${esc(s.step)}" value="${esc(v)}" style="flex:1"><span class="bs-v">${esc(v)}${esc(s.unit ? " " + s.unit : "")}</span></span>`
      : s.type === "colour" ? `<input type="color" ${a} value="${esc(v)}" style="width:52px;height:30px;padding:2px">`
      : s.type === "select" ? `<select ${a}>${s.options.map((o) => `<option ${o === v ? "selected" : ""}>${esc(o)}</option>`).join("")}</select>`
      : s.type === "image" ? `<select ${a}><option value="">The scene's place</option>${(pics || S.images || []).map((x) => `<option value="${esc(x.id)}" ${x.id === v ? "selected" : ""}>${esc(x.name)}</option>`).join("")}${v && pics && !pics.some((x) => x.id === v) ? `<option value="${esc(v)}" selected>${esc(imageOf(v)?.name || v)} (not this video's: pick another)</option>` : ""}</select>`
      : s.type === "audio" ? `<select ${a}><option value="">Picked by the mood</option>${(S.audio || []).filter((x) => x.kind !== "voice").map((x) => `<option value="${esc(x.id)}" ${x.id === v ? "selected" : ""}>${x.kind === "effect" ? "🔊" : "🎵"} ${esc(x.name)}${x.license ? ` (${esc(licenceCode(x))})` : ""}</option>`).join("")}</select>`
      : s.type === "font" ? `<select ${a}>${(S.watermark_fonts || []).map((f) => `<option value="${esc(f.id)}" ${f.id === v ? "selected" : ""} style="font-family:'${esc(f.css)}';font-weight:${f.weight}">${esc(f.name)}</option>`).join("")}</select>` : "";
    return `${head}<label>${esc(s.label)}</label>${input}`;
  }).join("")}</div>`;
}
const readBlockFields = (root, b, attr = "bs") => Object.fromEntries((b.settings || []).map((s) => { const f = root.querySelector(`[data-${attr}="${CSS.escape(s.key)}"]`); return [s.key, s.type === "number" ? Number(f.value) : f.value]; }));
// A block of your own can have a movement of its own (2026-11-30): CSS keyframes on its layer (the background, each
// character, each thing, the big text, the camera, or the scene's end for a transition), on top of what it does already.
const CUSTOM_KINDS = ["background", "character", "things", "big_text", "camera", "transition"];
const CU_PRESETS = { rise: ["Rise in", "from{opacity:0;translate:0 12%}to{opacity:1;translate:0 0}"], pop: ["Pop", "0%{scale:0}70%{scale:1.15}100%{scale:1}"],
  swing: ["Swing", "0%,100%{rotate:-4deg}50%{rotate:4deg}"], float: ["Float", "0%,100%{translate:0 0}50%{translate:0 -3%}"], pulse: ["Pulse", "0%,100%{scale:1}50%{scale:1.06}"],
  spinin: ["Spin in", "from{rotate:-180deg;scale:0}to{rotate:0deg;scale:1}"], blurin: ["Blur in", "from{filter:blur(12px);opacity:0}to{filter:blur(0);opacity:1}"], fadeout: ["Fade out", "from{opacity:1}to{opacity:0}"],
  zoomout: ["Zoom out", "from{scale:1.2}to{scale:1}"], shake: ["Shake", "0%,100%{translate:0 0}25%{translate:1% 0}75%{translate:-1% 0}"] };
function customFields(c) {
  return `<div class="cu-box ${c ? "on" : ""}"><label class="check" style="margin-top:12px"><input type="checkbox" class="cu-on" ${c ? "checked" : ""}> <b style="font-size:13px">A movement of its own</b> <span class="muted" style="font-weight:400">on top of what it does</span></label>
    <div class="cu-fields"><div class="row" style="gap:4px;flex-wrap:wrap;margin:6px 0">${Object.entries(CU_PRESETS).map(([k, [l]]) => `<button type="button" class="ghost small" data-cu-preset="${k}">${esc(l)}</button>`).join("")}</div>
      <label>Keyframes <span class="muted" style="font-weight:400">CSS, changing only transform, translate, rotate, scale, opacity and filter</span></label><textarea class="cu-kf" rows="3" maxlength="3000" spellcheck="false" placeholder="from{opacity:0;translate:0 10%}to{opacity:1;translate:0 0}">${esc(c?.keyframes || "")}</textarea>
      <div class="ss-grid"><label>Lasts</label><span class="row" style="gap:6px"><input type="number" class="cu-dur" min="0.1" max="60" step="0.1" value="${c?.duration ?? 1}" style="width:80px"> s</span>
        <label>Starts</label><span class="row" style="gap:6px"><select class="cu-at" style="width:auto"><option value="start" ${c?.at !== "end" ? "selected" : ""}>after</option><option value="end" ${c?.at === "end" ? "selected" : ""}>to end with the scene</option></select><input type="number" class="cu-delay" min="0" max="60" step="0.1" value="${c?.delay ?? 0}" style="width:70px"> s</span>
        <label>Easing</label><select class="cu-ease">${["ease-in-out", "ease", "ease-in", "ease-out", "linear"].map((x) => `<option ${(c?.easing || "ease-in-out") === x ? "selected" : ""}>${x}</option>`).join("")}</select>
        <label>Repeats</label><label class="check" style="margin:0"><input type="checkbox" class="cu-loop" ${c?.loop ? "checked" : ""}> Loops all through the scene</label></div></div></div>`;
}
function readCustom(root) {
  const box = $(".cu-box", root);
  if (!box || !$(".cu-on", box).checked || !$(".cu-kf", box).value.trim()) return null;
  return { keyframes: $(".cu-kf", box).value.trim().toLowerCase(), duration: Math.min(60, Math.max(0.1, Number($(".cu-dur", box).value) || 1)), ...(Number($(".cu-delay", box).value) > 0 ? { delay: Number($(".cu-delay", box).value) } : {}),
    easing: $(".cu-ease", box).value, ...($(".cu-loop", box).checked ? { loop: true } : {}), ...($(".cu-at", box).value === "end" ? { at: "end" } : {}) };
}
// ＋ on Template blocks: a new block of your own, of this kind, starting from one of the blocks there.
function newBlockDialog(kind) {
  const list = TPL().blocks.filter((b) => b.kind === kind);
  modal(`<h2>A new ${esc(kindName(kind).replace(/s$/, "").toLowerCase())} block</h2><div class="muted" style="font-size:13px">It starts from one of these and is yours to change: its name, note, settings${CUSTOM_KINDS.includes(kind) ? " and a movement of its own" : ""}.</div>
    <div class="nb-list">${list.map((b) => `<button type="button" class="mv-card" data-nb="${esc(b.id)}"><b>${esc(b.name)}</b><span class="muted">${esc(b.note || "")}</span><span class="badge ${b.builtin ? "" : "ready"}">${b.builtin ? "built in" : "yours"}</span></button>`).join("")}</div>
    <div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button></div>`, () => {});
  $$("[data-nb]", $("#modal-body")).forEach((x) => x.onclick = () => blockDialog(blockOf(x.dataset.nb), false));
}
// Make your own block (a copy) or change one of yours: name, note, settings, with the preview playing beside them.
function blockDialog(b, editing) {
  const m = $("#modal");
  modal(`<h2>${editing ? `Edit “${esc(b.name)}”` : `New ${esc(kindName(b.kind).replace(/s$/, "").toLowerCase())} block, from “${esc(b.name)}”`}</h2>
    <div class="bk-ed"><div>
      <label>Name</label><input name="name" maxlength="60" required value="${esc(editing ? b.name : b.name + " (mine)")}">
      <label>Note</label><input name="note" maxlength="200" value="${esc(b.note || "")}">
      <div style="margin-top:10px"><b style="font-size:13px">Settings</b> <span class="muted" style="font-size:12px">(templates can still change them for themselves)</span></div>
      ${blockSettingsFields(b)}
      ${CUSTOM_KINDS.includes(b.kind) ? customFields(b.custom) : ""}</div>
      <div>${previewBox("tp-mid")}<details class="clip-prompt" style="margin-top:8px"><summary>Instruction</summary><pre class="tp-instr bk-instr"></pre></details></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${editing ? "Save" : "Make my block"}</button></div>`,
  async (fd) => {
    const body = { name: String(fd.get("name") || "").trim(), note: String(fd.get("note") || "").trim(), values: readBlockFields($("#modal-body"), b), ...(CUSTOM_KINDS.includes(b.kind) ? { custom: readCustom($("#modal-body")) } : {}) };
    const d = await call("POST", "templates/blocks", editing ? { id: b.id, ...body } : { from: b.id, ...body }).catch(() => null);
    if (!d) return false;
    toast(editing ? "Saved" : `“${d.name}” is in Template blocks → ${kindName(b.kind)}, first in the folder`);
  }, { cls: "wide", onClose: () => { $("#modal-body .tp-stage")?._stop?.(); delete DRAFT_BLOCKS["draft-block"]; } });
  const root = $("#modal-body");
  const draft = () => { DRAFT_BLOCKS["draft-block"] = { ...b, id: "draft-block", custom: CUSTOM_KINDS.includes(b.kind) ? readCustom(root) : null }; return { ...soloSlots(b), [b.kind]: "draft-block" }; };   // played as it is now, before it's saved
  const pv = wirePreviewBox($(".tp-pv", root), () => b.kind === "bg_element" ? (draft(), elementSolo({ ...b, id: "draft-block" }, readBlockFields(root, b))) : [draft(), { [b.kind]: readBlockFields(root, b) }]);
  const play = () => { $(".bk-instr", root).textContent = fillInstr(b, readBlockFields(root, b)); pv.refresh(); };
  root.addEventListener("input", (e) => { if (e.target.matches("[data-bs]")) { const sv = e.target.parentElement.querySelector(".bs-v"); if (sv) sv.textContent = e.target.value + (sv.textContent.match(/\s.*$/)?.[0] || ""); clearTimeout(play.t); play.t = setTimeout(play, 200); }
    if (e.target.closest(".cu-box")) { clearTimeout(play.t); play.t = setTimeout(play, 500); } });
  root.addEventListener("change", (e) => { if (e.target.matches("[data-bs]") || e.target.closest(".cu-box")) play(); });
  root.addEventListener("click", (e) => { const p = e.target.closest("[data-cu-preset]"); if (!p) return; const box = $(".cu-box", root); $(".cu-on", box).checked = true; $(".cu-kf", box).value = CU_PRESETS[p.dataset.cuPreset][1]; box.classList.add("on"); play(); });
  $(".cu-on", root)?.addEventListener("change", (e) => $(".cu-box", root).classList.toggle("on", e.target.checked));
  play();
}

// (2026-12-13, the owner) Catalog → Templates → Explainer blocks: the explainer blocks add-on's list of blocks (quiz, timeline,
// chart, comic panels, map, Manim clips); without the add-on the tab stays and says who to ask for it.
function renderExplainerTab() {
  const a = ADDONS["explainer-blocks"];
  if (a?.catalog) return a.catalog($("#main"));
  const i = ADDON_INFO["explainer-blocks"];
  $("#main").innerHTML = `${catalogNav("explainers")}${tplSubNav("explainers")}<div class="card"><h2>Explainer blocks</h2><div class="muted" style="font-size:13px;margin-top:6px">${esc(i.name)} is an add-on: ${esc(i.what)}. ${(S.addons || []).some((x) => x.id === "explainer-blocks") ? "It's loading…" : `It isn't installed. ${ADDON_ASK}`}</div></div>`;
}
