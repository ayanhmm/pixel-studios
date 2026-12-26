// A project's creation style: one style per header (or none), saved at once.
function projectStyles(p) {
  const picks = p.styles || {}, all = S.styles || [], n = Object.keys(picks).length;
  return `<div class="row between"><div class="row" style="gap:6px"><h3>Creation style</h3>${help("Pick one of your styles under each header: AI agents keep to them when they write this project's scripts and make its videos (they read them in user-data/work/project-instructions/<project id>.md). Leave a header on None to let the agent choose. Write and change styles in User's instructions → Creation style.")}</div>
      <span class="row" style="gap:8px"><span class="muted" style="font-size:var(--size-small)">${n} of ${stHeaders().length} picked</span><a href="${addr("instructions", "styles")}" class="small pst-all">Your styles ↗</a></span></div>
    <div class="pst-grid">${stHeaders().map((h) => { const xs = all.filter((x) => x.header === h), cur = xs.find((x) => x.id === picks[h]);
      return `<div class="pst-row" data-header="${esc(h)}"><label>${ST_ICON[h] || "📁"} ${esc(h)}</label>
        <span class="row" style="gap:6px"><select class="pst-pick" ${xs.length ? "" : "disabled"}><option value="">${xs.length ? "None: the agent chooses" : "No styles yet"}</option>${xs.map((x) => `<option value="${esc(x.id)}" ${cur?.id === x.id ? "selected" : ""}>${esc(x.title)}</option>`).join("")}</select>
          <button type="button" class="mini-btn pst-new" data-tip="Write a new ${esc(h)} style" aria-label="New style">＋</button></span>
        ${cur ? `<div class="muted pst-text">${esc(short(cur.text, 220))}</div>` : ""}</div>`; }).join("")}</div>`;
}
// Components → Audio (a project's page): the sounds from Catalog → Audios this project uses (music, effects,
// voiceovers), to listen to here; Default settings → Sound offers them first for its music in turn. Agents see them too.
function projectAudios(p) {
  const list = (p.audios || []).map((id) => audioOf(id)).filter(Boolean);
  return `<div id="proj-auds"><div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small pa-add" data-tip="Add one of your sounds (Catalog → Audios) to this project">＋ From your audio</button>
      <span class="muted" style="font-size:var(--size-small)">Sounds this project uses. Default settings → Sound lists them first.</span></div>
    ${list.length ? `<div class="pa-list">${list.map((a) => { const [ic, kn] = audKind(a); return `<div class="pa-row" data-aud="${esc(a.id)}"><button type="button" class="ghost small icon-only pa-play" aria-label="Play" data-tip="Play">▶</button>
      <span class="grow"><b>${esc(a.name)}</b> <span class="muted" style="font-size:var(--size-small)">${ic} ${kn} · ${secs(a.duration)} s${a.license ? ` · ${esc(licenceCode(a))}` : ""}</span></span>
      <button type="button" class="mini-btn pa-del" aria-label="Take it off this project" data-tip="Take it off this project (it stays in Catalog → Audios)">${ICON.cross}</button></div>`; }).join("")}</div>`
      : `<div class="empty" style="margin-top:8px">No sounds yet: press ＋ From your audio.</div>`}</div>`;
}
// Components → BG Elements (2026-12-01; a project's page and a video's): its own ready background elements, each a picture
// with an action, its settings and a name (and movements for a rigged picture), as cards like the other Components:
// ＋ New element and ✎ open a pop-up (name, picture, action and its settings, a live preview); saving it saves them. A
// video also shows its project's. Scenes add them in their BG tab or their ✎ template pop-up (a copy).
function celCard(x, k, editable, rid = "") {
  const im = imageOf(x.image), b = blockOf(x.element), n = Number(x.settings?.count ?? (b?.settings || []).find((s) => s.key === "count")?.default ?? 1);
  return `<div class="cel-card" data-k="${k}">
    <div class="cel-thumb">${im ? `<img src="/${esc(im.url)}" alt="">` : `<span title="No picture yet">?</span>`}</div>
    <div class="cel-info"><b>${esc(x.name || b?.name || "Element")}</b>
      <span class="muted">${KIND_ICON.bg_element} ${esc(b?.name || "?")}${n > 1 ? ` · ×${n}` : ""}</span>
      <span class="muted">${im ? esc(im.name) : `<span class="err">no picture yet</span>`}${(x.moves || []).length ? " · parts move" : ""}</span></div>
    ${editable ? `<div class="cel-btns">${rid ? toProjBtn(rid, "elements", k, x.name || blockOf(x.element)?.name || "Element") : ""}<button type="button" class="ghost small icon-only cel-ed" data-tip="Change it" aria-label="Change it">✎</button><button type="button" class="ghost small icon-only cel-dup" data-tip="A copy of it (then change the copy's picture: crows and sparrows)" aria-label="Copy it">⧉</button><button type="button" class="mini-btn cel-del" data-tip="Delete it (scenes that already use a copy keep theirs)" aria-label="Delete it">${ICON.cross}</button></div>` : ""}</div>`;
}
function compElements(owner, kind) {
  const els = owner.elements || [], proj = kind === "reels" ? projectOf(owner.project) : null, pels = proj?.elements || [];
  return `<details class="pd-sec" id="${kind === "reels" ? "cmp-els" : "pj-els"}"><summary>BG Elements<span class="ep-hint">${els.length || "none yet"}</span></summary>
    <div class="cel" data-cel="${esc(owner.id)}">
      <div class="row" style="gap:6px;margin-top:6px;flex-wrap:wrap"><button type="button" class="ghost small cel-new" ${els.length >= MAX_COMP_ELEMENTS ? "disabled" : ""}>＋ New element</button>
        <span class="muted" style="font-size:var(--size-small)">Things moving in the background (birds, stars, the sun). Scenes add them in their template pop-up → Backgrounds → Elements. ${help("Each is a picture with an action from Catalog → Template blocks → BG elements, its settings and a name. They aren't shown by themselves: a scene adds one in its ✎ template pop-up → Backgrounds → Elements (a scene made at a site: its BG tab). For different pictures in one sky (a crow and a sparrow), ⧉ copy one and change the copy's picture.")}</span></div>
      ${els.length ? `<div class="cel-cards">${els.map((x, k) => celCard(x, k, true, kind === "reels" ? owner.id : "")).join("")}</div>` : `<div class="empty" style="margin-top:8px">No elements yet: press ＋ New element.</div>`}
      ${pels.length ? `<div class="re-pane-h" style="margin-top:14px">From the project <span class="muted" style="font-weight:normal">(change them on its page → Components → BG Elements)</span></div><div class="cel-cards">${pels.map((x, k) => celCard(x, k, false)).join("")}</div>` : ""}
    </div></details>`;
}
function wireCompElements(owner, kind) {
  const box = $(`.cel[data-cel="${CSS.escape(owner.id)}"]`);
  if (!box) return;
  const was = owner.elements || [], who = kind === "reels" ? owner.title : owner.name;
  const save = (now, what) => {
    KEEP_OPEN.add(kind === "reels" ? "cmp-els" : "pj-els");
    return (kind === "reels" ? editStep(what, `reels/${owner.id}`, { elements: now }, { elements: was }, pagePath(), false)
      : editStep(what, "projects", { id: owner.id, elements: now }, { id: owner.id, elements: was }, location.pathname, false)).then(() => true).catch(() => false);
  };
  const copy = (x) => JSON.parse(JSON.stringify(x));
  $(".cel-new", box)?.addEventListener("click", () => celDialog(null, (e) => save([...was, e], `Added the element “${e.name}” to “${short(who)}”`)));
  $$(".cel-card", box).forEach((card) => {
    const k = Number(card.dataset.k), x = was[k];
    if (!x || !$(".cel-ed", card)) return;
    $(".cel-ed", card).onclick = () => celDialog(x, (e) => save(was.map((y, j) => j === k ? e : y), `Changed the element “${e.name}”`));
    $(".cel-dup", card).onclick = () => { if (was.length >= MAX_COMP_ELEMENTS) return toast(`At most ${MAX_COMP_ELEMENTS}`); save([...was.slice(0, k + 1), { ...copy(x), name: `${x.name} (copy)` }, ...was.slice(k + 1)], `Copied the element “${x.name}”`); };
    $(".cel-del", card).onclick = () => save(was.filter((_, j) => j !== k), `Deleted the element “${x.name}”`);
  });
}
// The pop-up for one ready element: its name, picture (search your images), action and settings, and its parts'
// movements when the picture is rigged; the preview on the right plays it as it changes. onSave(element) → true to close.
function celDialog(x, onSave) {
  const blocks = TPL().blocks.filter((b) => b.kind === "bg_element");
  if (!blocks.length) return toast("There are no BG elements actions (Catalog → Template blocks → BG elements).");
  const e = x ? JSON.parse(JSON.stringify(x)) : { name: blocks[0].name, element: blocks[0].id };
  const ui = { eltab: 0, elq: "", pics: !e.image };
  const ed = { mode: "comp", st: { elements: [e] }, ui, ro: false, base: {} };
  modal(`<h2>${x ? `Change “${esc(x.name || "")}”` : "A new element"}</h2>
    <div class="cel-dlg"><div class="cel-form"></div>
      <div class="cel-side"><div class="tp-stage cel-stage"></div><div class="muted" style="font-size:var(--size-tiny);margin-top:6px;text-align:center">On a sample scene${e.image ? "" : " (a sample picture until it has one)"}</div></div></div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${x ? "Save" : "Add it"}</button></div>`,
  async () => {
    const out = { ...e, name: (e.name || "").trim() || blockOf(e.element)?.name || "Element" };
    return (await onSave(out)) ? true : false;
  }, { cls: "wide" });
  const root = $("#modal-body"), form = $(".cel-form", root), stage = $(".cel-stage", root);
  let t = 0;
  const play = () => { clearTimeout(t); t = setTimeout(() => { if (!stage.isConnected) return; const b = blockOf(e.element); if (!b) return; const { name, note, ...el } = e; tplPreview(stage, elementSolo(b)[0], { elements: [el] }, true); }, 200); };
  const draw = () => { form.innerHTML = celForm(e, ui); };
  ed.changed = () => { MODAL.dirty = true; play(); };
  ed.redraw = () => { draw(); wireElements(form, ed, ed.changed); play(); };   // its insides drawn again, and wired again
  draw();
  wireElements(form, ed, ed.changed);
  form.addEventListener("toggle", (ev) => { if (ev.target.matches?.(".cel-pics")) ui.pics = ev.target.open; }, true);
  play();
}
function celForm(e, ui) {
  const blocks = TPL().blocks.filter((b) => b.kind === "bg_element"), b = blockOf(e.element), im = imageOf(e.image);
  const pics = (S.images || []).filter((x) => !x.hidden && wordsMatch(ui.elq, [x.name, ...(x.tags || [])].join(" "))).slice(0, 48);
  return `<div class="el-box">
    <div class="ss-grid"><label>Name</label><input class="el-name" maxlength="80" value="${esc(e.name || "")}" placeholder="e.g. Crows, Night stars"></div>
    <div class="re-pane-h" style="margin-top:12px">Picture</div>
    <div class="row" style="gap:10px;align-items:center;margin:6px 0">${im ? `<img src="/${esc(im.url)}" alt="" class="el-now">` : `<span class="el-now el-none">?</span>`}
      <span class="grow"><b>${esc(im?.name || "No picture yet")}</b><br><span class="muted" style="font-size:var(--size-small)">${im ? (im.transparent === false ? "It has a background, so it shows as a box: one without a background looks better." : (im.rig || []).length ? "Rigged: its parts can move (below)." : "") : "Pick one below. Without one, scenes leave it out."}</span></span>
      ${im ? `<button type="button" class="ghost small el-nopic">No picture</button>` : ""}</div>
    <details class="cel-pics" ${ui.pics ? "open" : ""}><summary>${im ? "Choose another picture" : "Choose a picture"}</summary>
      <input type="search" class="el-q" placeholder="Search your images (-word leaves out)…" value="${esc(ui.elq || "")}" style="margin-top:6px">
      <div class="el-pics">${pics.map((x) => `<button type="button" class="el-pic ${x.id === e.image ? "on" : ""}" data-elpic="${esc(x.id)}" data-tip="${esc(x.name)}"><img src="/${esc(x.url)}" alt=""></button>`).join("") || nothingLine()}</div></details>
    <div class="re-pane-h" style="margin-top:12px">What it does</div>
    <div class="tpe-blocks cel-acts">${blocks.map((x) => `<button type="button" class="tpe-blk el-blk ${x.id === e.element ? "on" : ""}" data-elb="${esc(x.id)}" aria-pressed="${x.id === e.element}" data-tip="${esc(x.note || "")}"><b>${esc(x.name)}</b><span class="muted">${x.builtin ? "built in" : "yours"}</span></button>`).join("")}</div>
    ${b ? `<div class="re-pane-h" style="margin-top:12px">${esc(b.name)}: its settings</div>${blockSettingsFields(b, e.settings || {}, "data-els", false)}
      ${e.settings && Object.keys(e.settings).length ? `<button type="button" class="ghost small el-sreset" style="margin-top:8px">↺ The action's own settings</button>` : ""}` : ""}
    ${elementMovesHtml(e, im, false)}</div>`;
}
function wireProjectAudios(p) {
  const box = $("#proj-auds");
  if (!box) return;
  const save = (ids, what) => editStep(what, "projects", { id: p.id, audios: ids }, { id: p.id, audios: p.audios || [] }, location.pathname, false).catch(() => {});
  $(".pa-add", box).onclick = async () => {
    const id = await pickAudio({ title: `Add a sound to ${p.name}` });
    if (!id || (p.audios || []).includes(id)) return;
    KEEP_OPEN.add("pj-auds");
    save([...(p.audios || []), id], `Added a sound to “${p.name}”`);
  };
  $$(".pa-row", box).forEach((row) => {
    const a = audioOf(row.dataset.aud);
    $(".pa-del", row).onclick = () => { KEEP_OPEN.add("pj-auds"); save((p.audios || []).filter((x) => x !== a.id), `Took “${a.name}” off “${p.name}”`); };
    $(".pa-play", row).onclick = (e) => playToggle(a.id, audUrl(a), { btn: e.currentTarget, group: $$(".pa-play", box) });
  });
}
// A project's voices (2026-11-30): named voices, each a voice model with its own voice, style, speed and language, as
// cards. A scene picks one (its Voice tab), or "the same as the scene before"; without a pick, the ★ default speaks.
// Saved at once (apart from the Default settings' Save).
// (2026-12-02, owner) A video has the same cards in its Setup → Voice: its own voices, offered to its scenes first, with
// its project's listed below them. o = {kind: "reels", project} for a video.
const PV_EDIT = {}, PV_BASE = {};   // the cards being edited, and the voices they were copied from
