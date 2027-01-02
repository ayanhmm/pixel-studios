// ---- Catalog → Audio → Sound cues (2027-01-02, owner: "sound-triggers.json becomes a card kind, sound cues … built like Dialogue
// delivery"). A sound cue is the words in a scene (English and Hindi) that suggest a sound effect, the Library's effects it fits (by their
// name, other names or tags) and the level it plays at. The studio's are cards in configs/catalog/sound-cues/ and can only be copied;
// a copy takes the place of its original until it is deleted. A Library sound's own trigger words (✎ Edit) win over every cue.
// The list comes from GET sound-cues when the page is drawn, not in every poll; after a save or a delete it is asked for again.
const SC = { list: null, at: 0, asking: false };
async function scLoad() {
  if (SC.asking) return; SC.asking = true;
  const d = await call("GET", "sound-cues").catch(() => null);
  SC.asking = false; SC.at = Date.now();
  const was = JSON.stringify(SC.list); SC.list = d?.cues || SC.list || [];
  if (was !== JSON.stringify(SC.list) && onCatalog() && catalogNow() === "sound-cues") renderPage();
}
const scWords = (w) => (w || []).join(", ");
const scLevel = (x) => `Plays at ${Math.round(Number(x.volume) || 0)}%`;
const scAudio = (id) => (S.audio || []).find((a) => a.id === id);
const scPlay = (a) => `<button type="button" class="au-play sc-play" data-aud="${esc(a.id)}" data-tip="Hear “${esc(a.name)}”" aria-label="Hear ${esc(a.name)}">▶</button>`;
const scFit = (a) => `<span class="row sc-fit" style="gap:4px">${scAudio(a.id)?.url ? scPlay(a) : ""}<span>${esc(a.name)}</span></span>`;
function scFits(x, most = 3) {
  const f = x.fits || [];
  if (!f.length) return `<span class="muted">No sound in your Library fits it yet.</span>`;
  return `${f.slice(0, most).map(scFit).join("")}${f.length > most ? `<span class="muted">and ${f.length - most} more</span>` : ""}`;
}
function scWirePlays(root) {
  $$(".sc-play", root).forEach((b) => { b.onclick = (e) => { e.stopPropagation(); const a = scAudio(b.dataset.aud); if (a) playToggle("sc:" + a.id, audUrl(a), { btn: b, group: $$(".sc-play, .au-play"), tag: "pick" }); }; });
}
function renderSoundCues() {
  if (!SC.list || Date.now() - SC.at > 30000) scLoad();
  const sk = "scue", all = SC.list || [], tagsOf = (x) => [x.builtin ? "built in" : "yours", ...(x.tags || [])];
  const found = searchedList(sk, all, { textOf: (x) => [x.name, x.description, ...(x.en || []), ...(x.hi || []), ...(x.match || []), ...(x.fits || []).map((a) => a.name)], tagsOf, placeholder: "Search sound cues…" });
  const pg = pageOf(sk, found.list), bar = pageBar(sk, pg, found.list.length);
  const card = (x) => `<div class="tp-card" data-scue="${esc(x.id)}" tabindex="0" role="button"><div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start"><b class="tp-name grow">${esc(x.name)}</b>
        ${kebab(x.builtin ? [["edit", "👁 Open"], ["dup", "⧉ Copy to change"]] : [["edit", "✎ Edit"], ["dup", "⧉ Duplicate"], ["tags", "🏷 Tags"], ["del", "🗑 Delete", "danger"]])}</div>
        <div class="muted tp-note" data-ct="desc">${esc(x.description || "No description yet.")}</div>
        <div class="sc-words" data-ct="words"><div><span class="muted">English:</span> ${esc(scWords(x.en))}</div><div><span class="muted">Hindi:</span> ${esc(scWords(x.hi))}</div></div>
        <div class="sc-fits" data-ct="fits">${scFits(x)}</div><div class="ct-wrap" data-ct="tags">${tagLine(x)}</div>
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge" data-ct="level">${esc(scLevel(x))}</span><span class="badge ${x.builtin ? "" : "ready"}" data-ct="creator">${x.builtin ? "built in" : x.replaces ? "your copy" : "yours"}</span>${ctWhen(x)}</div></div></div>`;
  $("#main").innerHTML = `${catalogNav("sound-cues")}${tplSubNav("sound-cues")}
    <div class="card">${pageHead("Sound cues", help("library.sound-cues"), addButton({ cls: "sc-new", tip: "New sound cue" }))}</div>
    <div class="tp-layout"><div class="tp-list">${found.bar}<div data-pg-anchor="${sk}"></div>${bar}
    <div class="card-grid tp-grid" data-ct-page="sound-cues">${SC.list ? pg.items.map(card).join("") || emptyBox() : `<p class="muted">Getting the sound cues…</p>`}</div>${bar}</div>
    ${playAreaHtml("The sounds in your Library this cue fits. Only one plays at a time.")}</div>`;
  const main = $("#main");
  $(".tp-play", main).classList.add("dl-area");
  wirePageBars(main, () => renderPage());
  found.wire(() => { delete PG[sk]; renderPage(); });
  $(".sc-new", main).onclick = () => scDialog({});
  scWirePlays(main);
  const pa = wirePlayArea(main);
  $$("[data-scue]", main).forEach((el) => {
    const x = all.find((c) => c.id === el.dataset.scue); if (!x) return;
    const copy = () => scDialog({ x: { ...x, id: "", name: `my ${x.name}`.slice(0, 40) }, copyOf: x });
    pa.wire(el, "scue:" + x.id, x.name, (st) => scStage(st, x), (box) => scPanel(box, x, copy));
    el.addEventListener("kebab", (e) => {
      if (e.detail === "edit") x.builtin ? scDialog({ x, look: true, copy }) : scDialog({ x });
      if (e.detail === "dup") x.builtin ? copy() : scDialog({ x: { ...x, id: "", name: `${x.name} 2`.slice(0, 40), replaces: "" } });
      if (e.detail === "tags") editTags(x.name, x.tags, (t) => call("POST", "sound-cues", { id: x.id, tags: t.split(",").map((s) => s.trim()).filter(Boolean) }).then(() => { SC.list = null; renderPage(); }));
      if (e.detail === "del" && confirm(`Delete “${x.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.${x.replaces ? " The studio's own cue it stands in for is used again." : ""}`))
        call("DELETE", `sound-cues/${encodeURIComponent(x.id)}`).then(() => { toast(`Deleted “${x.name}”`); SC.list = null; renderPage(); }).catch(() => {});
    });
  });
}
// The play area's stage: every sound of the Library this cue fits, each with ▶.
function scStage(stage, x) {
  stage.innerHTML = `<div class="sc-stage"><p class="muted">${esc(scLevel(x))} of the sound's own volume.</p><div class="sc-fits">${scFits(x, 50)}</div></div>`;
  scWirePlays(stage);
  stage._stop = () => listenStop("pick");
}
// Under it: the words that bring it, and changing or copying it.
function scPanel(box, x, copy) {
  box.innerHTML = `<div><div class="dl-l">Said in English</div><p>${esc(scWords(x.en)) || "—"}</p><div class="dl-l">Said in Hindi</div><p>${esc(scWords(x.hi)) || "—"}</p>
    <div class="dl-l">Sounds it fits, by their name, other names or tags</div><p>${esc(scWords(x.match)) || "—"}</p></div>
    <button type="button" class="spa-save">${x.builtin ? "Copy to change" : "Edit"}</button>`;
  $(".spa-save", box).onclick = () => x.builtin ? copy() : scDialog({ x });
}
// The window for one cue. x: it (none: a new one); copyOf: the studio's cue it starts from; look: a built-in, shown and not changed.
function scDialog({ x = null, copyOf = null, look = false, copy = null }) {
  const v = { volume: 12, en: [], hi: [], match: [], tags: [], description: "", ...(x || {}) }, isNew = !x?.id;
  const box = (k, label, ph) => `<label class="dl-l">${label}<textarea class="sc-${k}" rows="2" maxlength="3000" ${look ? "readonly" : ""} placeholder="${esc(ph)}" aria-label="${esc(label)}">${esc(scWords(v[k]))}</textarea></label>`;
  modal(`<h2>${look ? esc(x.name) : isNew ? copyOf ? `Your copy of “${esc(copyOf.name)}”` : "A new sound cue" : `Edit “${esc(x.name)}”`}</h2>
    ${copyOf ? `<p class="muted">Your copy is used in place of the studio's “${esc(copyOf.name)}” until you delete it.</p>` : ""}
    <div class="sc-form">${box("en", "Words said in English", "conch, blew the conch")}${box("hi", "Words said in Hindi (in Devanagari, Roman letters, or both)", "शंख, shankh")}
      ${box("match", "Sounds it fits: words in a Library sound's name, other names or tags", "conch, shankh")}
      <label class="dl-l">Level <input type="number" class="sc-volume" min="1" max="100" step="1" value="${esc(String(v.volume))}" ${look ? "readonly" : ""} aria-label="Level, in percent"> %</label>
      <label class="dl-l">What it is for<textarea class="sc-description" rows="2" maxlength="300" ${look ? "readonly" : ""} aria-label="What it is for">${esc(v.description || "")}</textarea></label></div>
    ${look ? "" : detailsBoard({ name: v.name || "", namePlaceholder: "e.g. Temple bells", nameMax: 40, tags: (v.tags || []).join(", ") })}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>${look ? "Close" : "Cancel"}</button>${look ? `<button value="cancel" class="sc-copy" formnovalidate>Copy to change</button>` : `<button value="save">Save</button>`}</div>`,
  async (fd) => {
    if (look) return true;
    const name = String(fd.get("name") || "").trim();
    if (!name) { toast("Give it a name first"); return false; }
    const words = (k) => $(".sc-" + k, root).value.split(/[,\n]/).map((w) => w.trim()).filter(Boolean);
    const body = { ...(isNew ? copyOf ? { replaces: copyOf.id } : {} : { id: x.id }), name, description: $(".sc-description", root).value.trim(), volume: Number($(".sc-volume", root).value),
      en: words("en"), hi: words("hi"), match: words("match"), tags: String(fd.get("tags") || "").split(",").map((t) => t.trim()).filter(Boolean) };
    const d = await call("POST", "sound-cues", body).catch(() => null);
    if (d) { toast(`Saved “${name}”`); SC.list = null; renderPage(); }
    return !!d;
  }, { cls: "wide" });
  const root = $("#modal-body");
  if (!look) wireTagEditors(root);
  const c = $(".sc-copy", root); if (c && copy) c.onclick = () => setTimeout(copy, 0);
}
