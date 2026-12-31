// ------------------------------------------------------------ Catalog → Audio → Voice tuning (2026-12-31): every tuning as a card, yours first, laid
// out like the Catalog's other pages. Pressing a card plays a voice with it in the play area, tuned or as it was.
const TUNE_PAGE = { original: false };
async function tuneLoad() {   // yours may have changed since (made by an agent, restored): drawn again only when they have
  const was = JSON.stringify(VS.mine), d = await fetch("/api/voice-studio/voices").then((x) => x.ok ? x.json() : null).catch(() => null);
  if (!d || JSON.stringify(d.voices) === was) return;
  VS.mine = d.voices; if (onCatalog() && catalogNow() === "voice-tuning") renderVoiceTuning();
}
function renderVoiceTuning() {
  tuneLoad();
  const sk = "tune", tagsOf = (x) => [x.builtin ? "built in" : "yours", ...(x.tags || [])];
  const found = searchedList(sk, tuneAll(), { textOf: (x) => [x.name, x.description, tuneSays(x)], tagsOf, placeholder: "Search tunings…" });
  const pg = pageOf(sk, found.list), bar = pageBar(sk, pg, found.list.length);
  const card = (x) => `<div class="tp-card" data-tune="${esc(x.id)}" tabindex="0" role="button"><div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${PLAY_BTN}<b class="tp-name grow">${esc(x.name)}</b>
        ${kebab(x.builtin ? [["dup", "⧉ Duplicate to change"]] : [["edit", "✎ Edit"], ["dup", "⧉ Duplicate"], ["tags", "🏷 Tags"], ["del", "🗑 Delete", "danger"]])}</div>
        <div class="muted tp-note" data-ct="desc">${esc(x.description || "No description yet.")}</div><div class="muted dl-sound" data-ct="sound">${esc(tuneSays(x))}</div><div class="ct-wrap" data-ct="tags">${tagLine(x)}</div>
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${x.builtin ? "" : "ready"}" data-ct="creator">${x.builtin ? "built in" : "yours"}</span></div>${typeof ctWhen === "function" ? ctWhen(x) : ""}</div></div>`;
  $("#main").innerHTML = `${catalogNav("voice-tuning")}${tplSubNav("voice-tuning")}
    <div class="card">${pageHead("Voice tuning", help("A tuning changes a voice that is already recorded or made: deeper, higher, like a radio, in a cave. Press a card to hear it on a voice on the right. Use one in the Voice studio's Voice tab, or on a voice card under Effects, where every voice it makes gets it. Choosing one copies its settings, so changing a card later changes nothing that already has them. Built-in ones can't be changed: duplicate one to make your own."),
      addButton({ cls: "tune-new", tip: "New voice tuning" }))}</div>
    <div class="tp-layout"><div class="tp-list">${found.bar}<div data-pg-anchor="${sk}"></div>${bar}
    <div class="card-grid tp-grid" data-ct-page="voice-tuning">${pg.items.map(card).join("") || emptyBox()}</div>${bar}</div>
    ${playAreaHtml("Made on this Mac. Only one plays at a time.")}</div>`;
  const main = $("#main");
  $(".tp-play", main).classList.add("dl-area");
  wirePageBars(main, () => renderPage());
  found.wire(() => { delete PG[sk]; renderPage(); });
  $(".tune-new", main).onclick = () => tuneDialog();
  const pa = wirePlayArea(main);
  let speak = false;   // drawn again with a card open: it stays open, and isn't played again
  $$("[data-tune]", main).forEach((el) => {
    const x = tuneOf(el.dataset.tune), copy = () => tuneDialog(x, { copy: true });
    pa.wire(el, "tune:" + x.id, x.name, (st) => tuneStage(st, x, speak), (box, st) => tunePanel(box, st, x));
    el.addEventListener("kebab", (e) => {
      if (e.detail === "edit") tuneDialog(x);
      if (e.detail === "dup") copy();
      if (e.detail === "tags") editTags(x.name, x.tags, (t) => editStep(`Changed the tags of “${x.name}”`, "voice-studio/voices", { id: x.id, tags: t }, { id: x.id, tags: x.tags || [] }, pagePath(), false));
      if (e.detail === "del" && confirm(`Delete “${x.name}”? It moves to Recently deleted (⚙ ▾). Voices that use its settings keep them.`)) call("DELETE", `voice-studio/voices/${encodeURIComponent(x.id)}`).then(() => toast(`Deleted “${x.name}”`)).catch(() => {});
    });
  });
  speak = true;
}
function tuneStage(stage, x, speak) {
  stage.innerHTML = `<div class="dl-said">${tunePlay()}<p class="tune-now"></p></div>`;
  const b = $(".tune-play", stage), say = () => { $(".tune-now", stage).textContent = TUNE_PAGE.original ? "The voice as it was" : tuneSays(x); };
  const hear = () => { say(); return tuneHear(b, TUNE_PAGE.original ? {} : x, tuneSound()); };
  TUNE_PAGE.original = false; say();
  b.onclick = hear; stage._hear = hear; stage._stop = () => listenStop("pick");
  if (speak) hear();
}
function tunePanel(box, stage, x) {
  const s = tuneSound();
  box.innerHTML = `<div class="seg tune-ab" role="group" aria-label="What you hear"><button type="button" class="seg-b" data-by="1" aria-pressed="false">Original</button><button type="button" class="seg-b on" data-by="0" aria-pressed="true">Tuned</button></div>
    <div class="dl-l">Heard on</div><div class="row between" style="gap:8px"><b class="dl-name">${esc(s?.name || "No voice yet")}</b><span class="row" style="gap:6px"><button type="button" class="ghost small tune-sample">Voice sample…</button><button type="button" class="ghost small tune-audio">Library…</button></span></div>
    <p class="muted dl-words">${esc(x.description || "")}</p><button type="button" class="ghost small tune-edit">${x.builtin ? "Duplicate to change" : "Edit"}</button>`;
  const other = async (pick) => { const id = await pick(); if (!id || !box.isConnected) return; TUNE.sound = id; tunePanel(box, stage, x); stage._hear(); };
  $(".tune-sample", box).onclick = () => other(() => pickVoiceSample({ title: "Hear the tunings on", cur: s?.audio }));
  $(".tune-audio", box).onclick = () => other(() => pickAudio({ title: "Hear the tunings on" }));
  $(".tune-edit", box).onclick = () => tuneDialog(x, { copy: x.builtin });
  $(".tune-ab", box).onclick = (e) => { const b = e.target.closest("[data-by]"); if (!b) return; TUNE_PAGE.original = b.dataset.by === "1"; $$("[data-by]", box).forEach((y) => { y.classList.toggle("on", y === b); y.setAttribute("aria-pressed", String(y === b)); }); stage._hear(); };
}
cardFields("voice-tuning", [["desc", "Description"], ["sound", "What it changes"], ["tags", "Tags"], ["creator", "Made by (built in or yours)"], ["created", "Created time", true]]);
addOnTplTab("voice-tuning", { icon: "🎭", label: "Voice tuning", line: "aspects", say: "Make a voice deeper, higher, or like a radio or a cave.", render: renderVoiceTuning });
