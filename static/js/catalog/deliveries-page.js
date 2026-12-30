// ---- Catalog → Audio → Dialogue delivery (2026-12-29, owner: "should they not be in the audio catalog?"; 2026-12-30: "this page is not like
// the other catalog pages, fix that"): the cards at the left with the Catalog's search, Filters, Sort, Contents and ⋮, and the play area at the
// right. Pressing a card speaks a line that way there; under it are its settings to try, and to keep: in the card when it is yours, in a new
// card of yours when it is built in, as Baseline audio does (templates-ui/sound-play-area.js).
const DLV_TRY = { text: "", values: {} };   // text: the line it says; values: a card's name → its settings as changed here, not saved
const DLV_LINE = "I have been waiting for this day for a very long time.";   // what the studio says when no line is written (DeliverySample)
const dlvValues = (x) => { const v = { ...x, ...(DLV_TRY.values[x.name] || {}) }; return Object.fromEntries(["description", ...DLV_SOUND.map(([k]) => k)].map((k) => [k, v[k]])); };
function renderDeliveries() {
  const sk = "dlv", all = dlvSort(S.voice_emotions || {}), tagsOf = (x) => [x.builtin ? "built in" : "yours", ...(x.tags || [])];
  const found = searchedList(sk, [...all.filter((x) => !x.builtin), ...all.filter((x) => x.builtin)], { textOf: (x) => [x.name, x.description, dlvSays(x)], tagsOf, placeholder: "Search deliveries…" });
  const pg = pageOf(sk, found.list), bar = pageBar(sk, pg, found.list.length);
  const card = (x) => `<div class="tp-card" data-dlv="${esc(x.name)}" tabindex="0" role="button"><div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${PLAY_BTN}<b class="tp-name dl-name grow">${esc(x.name)}</b>
        ${kebab(x.builtin ? [["edit", "👁 Open"], ["dup", "⧉ Duplicate to change"]] : [["edit", "✎ Edit"], ["dup", "⧉ Duplicate"], ["tags", "🏷 Tags"], ["del", "🗑 Delete", "danger"]])}</div>
        <div class="muted tp-note" data-ct="desc">${esc(dlvWords(x))}</div><div class="muted dl-sound" data-ct="sound">${esc(dlvSays(x))}</div><div class="ct-wrap" data-ct="tags">${tagLine(x)}</div>
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${x.builtin ? "" : "ready"}" data-ct="creator">${x.builtin ? "built in" : "yours"}</span>${ctWhen(x)}</div></div></div>`;
  $("#main").innerHTML = `${catalogNav("deliveries")}${tplSubNav("deliveries")}
    <div class="card">${pageHead("Dialogue delivery", help("A delivery is a way of saying a line: whisper, angry, mysterious. Pick one for a whole scene or for each line, in the scene's Voice studio. Its description tells a voice model that takes written directions how to act it; for the other models the studio changes the sound itself: speed, pitch, volume, echo and the pause after. Used when the voice is made Expressive. Click a card to hear it and try its settings in the play area on the right. Built-in ones can't be changed: duplicate one to make your own."),
      addButton({ cls: "dl-new", tip: "New dialogue delivery" }))}</div>
    <div class="tp-layout"><div class="tp-list">${found.bar}<div data-pg-anchor="${sk}"></div>${bar}
    <div class="card-grid tp-grid" data-ct-page="deliveries">${pg.items.map(card).join("") || emptyBox()}</div>${bar}</div>
    ${playAreaHtml(dlvTakesWords() ? "Spoken by your voice model. Only one plays at a time." : "Spoken by your voice model, which doesn't read the descriptions yet: only the sound settings are heard for now.")}</div>`;
  const main = $("#main");
  $(".tp-play", main).classList.add("dl-area");
  wirePageBars(main, () => renderPage());
  found.wire(() => { delete PG[sk]; renderPage(); });
  $(".dl-new", main).onclick = () => dlvDialog({});
  const pa = wirePlayArea(main);
  let speak = false;   // drawn again with a card open: it stays open, and isn't spoken again
  $$("[data-dlv]", main).forEach((el) => {
    const x = { ...DLV_PLAIN, ...S.voice_emotions[el.dataset.dlv], name: el.dataset.dlv }, copy = () => dlvDialog({ x: { ...x, id: "", name: "" }, copy: x.name });
    pa.wire(el, "dlv:" + x.name, x.name, (st) => dlvStage(st, x, speak), (box, st) => dlvPlayPanel(box, st, x));
    el.addEventListener("kebab", (e) => {
      if (e.detail === "edit") x.builtin ? copy() : dlvDialog({ x });
      if (e.detail === "dup") copy();
      if (e.detail === "tags") editTags(x.name, x.tags, (t) => editStep(`Changed the tags of “${x.name}”`, "deliveries", { id: x.id, tags: t }, { id: x.id, tags: x.tags || [] }, pagePath(), false));
      if (e.detail === "del" && confirm(`Delete “${x.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `deliveries/${x.id}`).then(() => toast(`Deleted “${x.name}”`)).catch(() => {});
    });
  });
  speak = true;
}
// The play area's stage: the line, and ▶ to hear it.
function dlvStage(stage, x, speak) {
  stage.innerHTML = `<div class="dl-said">${dlvPlay(x.name)}<p>“${esc(DLV_TRY.text || DLV_LINE)}”</p></div>`;
  const b = $(".dl-play", stage), hear = () => dlvHear(b, x.name, dlvValues(x), {}, DLV_TRY.text);
  b.onclick = hear;
  stage._stop = () => listenStop("pick");
  if (speak && (S.local_models || []).some((m) => m.role === "voice")) hear();   // no voice model: its settings open all the same
}
// Under it: the line it says, its settings, and keeping them.
function dlvPlayPanel(box, stage, x) {
  const mine = !x.builtin;
  box.innerHTML = `<div><div class="dl-l">The line it says</div><textarea class="dl-text" rows="2" maxlength="200" placeholder="${esc(DLV_LINE)}" aria-label="The line it says">${esc(DLV_TRY.text)}</textarea>
    ${dlvFields(dlvValues(x))}</div>
    <button type="button" class="ghost small dl-undo">Back to the card's settings</button>
    ${mine ? "" : `<label class="spa-new">Its name <input class="spa-nm" maxlength="30" value="my ${esc(x.name)}"></label>`}
    <button type="button" class="spa-save">${mine ? "Save to this card" : "Save as my own card"}</button>`;
  const changed = () => { const same = !Object.keys(dlvDiffers(dlvRead(box), x)).length; if (same) delete DLV_TRY.values[x.name]; else DLV_TRY.values[x.name] = dlvRead(box); $(".spa-save", box).disabled = same; $(".dl-undo", box).hidden = same; };
  dlvWire(box, changed); changed();
  $(".dl-text", box).oninput = (e) => { DLV_TRY.text = e.target.value.trim(); $(".dl-said p", stage).textContent = `“${DLV_TRY.text || DLV_LINE}”`; };
  $(".dl-undo", box).onclick = () => { delete DLV_TRY.values[x.name]; dlvPlayPanel(box, stage, x); };
  $(".spa-save", box).onclick = async (e) => {
    const name = mine ? x.name : $(".spa-nm", box).value.trim().toLowerCase(); if (!name) { toast("Give the card a name."); return $(".spa-nm", box).focus(); }
    const b = e.currentTarget; b.disabled = true;
    const d = await call("POST", "deliveries", { ...(mine ? { id: x.id } : { tags: x.tags || [] }), name, ...dlvRead(box) }).catch(() => null);
    if (!d) { b.disabled = false; return; }
    delete DLV_TRY.values[x.name]; TP_PLAYING = "dlv:" + name;   // the saved card stays open
    toast(mine ? `“${name}” has these settings now` : `“${name}” is one of your cards now, first in the list`);
    await refresh(true); if (onCatalog() && catalogNow() === "deliveries") renderPage();
  };
}
// The window for one delivery. x: it (none: a new one); copy: the name it starts from.
function dlvDialog({ x = null, copy = "" }) {
  const v = { ...DLV_PLAIN, description: "", ...(x || {}) }, isNew = !x?.id;
  modal(`<h2>${isNew ? copy ? `New delivery, from “${esc(copy)}”` : "A new dialogue delivery" : `Edit “${esc(x.name)}”`}</h2>
    <div class="dl-form">${dlvFields(v)}
      <div class="row" style="gap:8px;margin-top:10px">${dlvPlay(x?.name || copy || "new")}<span class="muted" style="font-size:var(--size-small)">Hear it as it is now, saved or not</span></div></div>
    ${detailsBoard({ name: isNew ? (copy ? `my ${copy}` : "") : x.name, namePlaceholder: "e.g. hopeful", nameMax: 30, tags: (v.tags || []).join(", ") })}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim().toLowerCase();
    if (!name) { toast("Give it a name first"); return false; }
    const d = await call("POST", "deliveries", { ...(isNew ? {} : { id: x.id }), name, tags: String(fd.get("tags") || "").split(",").map((t) => t.trim()).filter(Boolean), ...dlvRead(root) }).catch(() => null);
    if (d) { delete DLV_TRY.values[name]; toast(`Saved “${name}”`); }
    return !!d;
  }, { cls: "wide", onClose: () => listenStop("pick") });
  const root = $("#modal-body");
  wireTagEditors(root); dlvWire(root);
  $(".dl-play", root).onclick = (e) => dlvHear(e.currentTarget, (x?.name || copy || "neutral"), dlvRead(root));
}
