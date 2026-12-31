// ---- Catalog → Audio → Voice samples: its page (cards at the left, the play area at the right, as the other Catalog pages) and the window
// that adds or changes one. voice-samples.js has the cards' words and the picker, voice-sample-recording.js the recording and its trimming.
function renderVoiceSamples() {
  const sk = "vsm", tagsOf = (x) => [...(x.language ? [langName(x.language)] : []), ...(x.tags || [])];
  const found = searchedList(sk, vsmAll(), { textOf: (x) => [x.name, x.description, x.said, ...(x.variants || []).map((v) => v.delivery)], tagsOf, placeholder: "Search voices…" });
  const pg = pageOf(sk, found.list), bar = pageBar(sk, pg, found.list.length);
  const card = (x) => `<div class="tp-card" data-vsm="${esc(x.id)}" tabindex="0" role="button"><div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${PLAY_BTN}<b class="tp-name grow">${esc(x.name)}</b>
        ${kebab([["edit", "✎ Edit"], ["tags", "🏷 Tags"], ["del", "🗑 Delete", "danger"]])}</div>
        <div class="muted tp-note" data-ct="desc">${esc(x.description || "No description yet.")}</div><div class="ct-wrap" data-ct="tags">${tagLine(x)}</div>
        ${x.variants?.length ? `<div class="muted dl-sound" data-ct="variants">${esc(vsmVariants(x))}</div>` : ""}
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge" data-ct="length">${esc(vsmLength(x))}</span>${ctWhen(x)}</div></div></div>`;
  $("#main").innerHTML = `${catalogNav("voice-samples")}${tplSubNav("voice-samples")}
    <div class="card">${pageHead("Voice samples", help("A voice sample is one person's voice: who speaks and how they sound, with a short recording. Pick one on a voice card (Default settings → Voice, or a video's Setup → Voice). A voice model that copies a voice uses the recording; one that makes a voice from words uses the description. Variants are the same person in one dialogue delivery each, such as whisper: a line said that way uses that recording. Use only your own voice, or one you have permission to use."),
      addButton({ cls: "vsm-new", tip: "New voice sample" }))}</div>
    <div class="tp-layout"><div class="tp-list">${found.bar}<div data-pg-anchor="${sk}"></div>${bar}
    <div class="card-grid tp-grid" data-ct-page="voice-samples">${pg.items.map(card).join("") || emptyBox()}</div>${bar}</div>
    ${playAreaHtml("The recordings as they are kept. Only one plays at a time.")}</div>`;
  const main = $("#main");
  $(".tp-play", main).classList.add("dl-area", "vsm-area");
  wirePageBars(main, () => renderPage());
  found.wire(() => { delete PG[sk]; renderPage(); });
  $(".vsm-new", main).onclick = () => vsmDialog();
  const pa = wirePlayArea(main);
  let speak = false;   // drawn again with a card open: it stays open, and isn't played again
  $$("[data-vsm]", main).forEach((el) => {
    const x = vsmOf(el.dataset.vsm);
    pa.wire(el, "vsm:" + x.id, x.name, (st) => vsmStage(st, x, speak), (box) => vsmPanel(box, x));
    el.addEventListener("kebab", (e) => {
      if (e.detail === "edit") vsmDialog(x);
      if (e.detail === "tags") editTags(x.name, x.tags, (t) => editStep(`Changed the tags of “${x.name}”`, "voice-samples", { id: x.id, tags: t }, { id: x.id, tags: x.tags || [] }, pagePath(), false));
      if (e.detail === "del" && confirm(`Delete “${x.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `voice-samples/${x.id}`).then(() => toast(`Deleted “${x.name}”`)).catch(() => {});
    });
  });
  speak = true;
}
// The play area: the main recording with what it says, then its variants, each with its own ▶.
function vsmStage(stage, x, speak) {
  const area = stage.closest(".tp-play");
  stage.innerHTML = `<div class="dl-said">${vsmPlay(x)}<p>${x.said ? `“${esc(x.said)}”` : esc(x.name)}</p></div>`;
  const b = $(".vsm-play", stage);
  b.onclick = () => vsmHear(b, area);
  stage._stop = () => listenStop("pick");
  if (speak) vsmHear(b, area);
}
function vsmPanel(box, x) {
  box.innerHTML = `<div class="dl-l">Who speaks and how they sound</div><p class="muted dl-words">${esc(x.description || "No description yet.")}</p>
    ${x.variants?.length ? `<div class="dl-l">Variants</div>${x.variants.map((v) => `<div class="row vsm-variant">${vsmPlay(x, v)}<b class="dl-name">${esc(v.delivery)}</b><span class="muted">${secs(v.duration)} s</span></div>`).join("")}` : ""}
    <button type="button" class="ghost small vsm-edit">${x.variants?.length ? "Edit" : "Edit, or add variants"}</button>`;
  $$(".vsm-play", box).forEach((b) => { b.onclick = () => vsmHear(b, box.closest(".tp-play")); });
  $(".vsm-edit", box).onclick = () => vsmDialog(x);
}
// The window for one sample. x: it (none: a new one).
function vsmDialog(x = null) {
  const main = x ? { url: audUrl(x), duration: x.duration, said: x.said || "" } : { said: "" };
  const variants = (x?.variants || []).map((v) => ({ id: v.id, delivery: v.delivery, url: audUrl(v), duration: v.duration, said: v.said || "" }));
  const sent = (r) => ({ ...(r.id ? { id: r.id } : {}), ...(r.audio ? { audio: r.audio, from: r.from, to: r.to } : {}), said: r.said || "" });
  modal(`<h2>${x ? `Edit “${esc(x.name)}”` : "New voice sample"}</h2>
    <div class="vsm-form"><div class="dl-l">The recording ${help("One person speaking clearly, without music or noise. 5 to 15 seconds work best; 30 is the most. The studio keeps its own copy of the part you choose.")}</div><div class="vsm-main"></div>
      <label class="dl-l" for="vsm-said">What it says ${help("The exact words, when you know them. Some voice models copy a voice better when they have them.")}</label><textarea id="vsm-said" class="vsm-said" rows="2" maxlength="600" placeholder="The words in the recording (optional)">${esc(main.said)}</textarea>
      <div class="row" style="gap:8px"><label for="vsm-lang">Language</label><select id="vsm-lang" class="vsm-lang" style="width:auto"><option value="">Not said</option>${optionList(RO().languages || [], x?.language || "")}</select></div>
      <label class="check"><input type="checkbox" class="vsm-ok" ${x?.sample_ok ? "checked" : ""}> It's my own voice, or I have permission to use it</label>
      <details class="vsm-more"><summary>Variants</summary><p class="muted dl-words">The same person in one dialogue delivery each, such as whisper or angry. A line said that way uses its recording.</p><div class="vsm-list"></div><button type="button" class="ghost small vsm-add">＋ Add a variant</button></details></div>
    ${detailsBoard({ name: x?.name || "", namePlaceholder: "e.g. Grandfather", nameMax: 60, about: x?.description || "", aboutLabel: "Who speaks and how they sound", aboutHint: "age, pitch, accent and manner, like: an old man with a low, husky voice, slow and kind", aboutMax: 300, tags: (x?.tags || []).join(", ") })}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim(), stop = (say) => { toast(say); return false; };
    if (!main.url) return stop("Choose the recording first");
    if (!name) return stop("Give it a name first");
    if (!$(".vsm-ok", root).checked) return stop("Tick that it's your own voice, or that you may use it");
    const missing = variants.find((v) => !v.url); if (missing) return stop(`Choose the recording for “${missing.delivery}”, or take it away`);
    main.said = $(".vsm-said", root).value.trim();
    const { id: _, ...rec } = sent(main);
    const d = await call("POST", "voice-samples", { ...(x ? { id: x.id } : {}), name, description: String(fd.get("description") || "").trim(), tags: String(fd.get("tags") || "").split(",").map((t) => t.trim()).filter(Boolean),
      language: $(".vsm-lang", root).value, sample_ok: true, ...rec, variants: variants.map((v) => ({ ...sent(v), delivery: v.delivery })) }).catch(() => null);
    if (d) { TP_PLAYING = ""; toast(`Saved “${name}”`); }
    return !!d;
  }, { cls: "wide", onClose: () => listenStop("pick") });
  const root = $("#modal-body");
  wireTagEditors(root);
  const drawMain = () => { const box = $(".vsm-main", root); box.innerHTML = vsmRecording(main, "main"); vsmWireRecording(box, main, () => { const s = $(".vsm-said", root); if (!s.value.trim() && main.said) s.value = main.said; drawMain(); }); };
  const drawList = () => {
    const list = $(".vsm-list", root);
    list.innerHTML = variants.map((v, i) => `<div class="vsm-item" data-i="${i}"><div class="row between"><button type="button" class="ghost small vsm-dlv"><b class="dl-name">${esc(v.delivery)}</b> ▾</button><button type="button" class="mini-btn vsm-x" data-tip="Take it away" aria-label="Take ${esc(v.delivery)} away">${ICON.cross}</button></div>${vsmRecording(v, i)}</div>`).join("");
    $$(".vsm-item", list).forEach((el, i) => {
      vsmWireRecording(el, variants[i], drawList);
      $(".vsm-x", el).onclick = () => { listenStop("pick"); variants.splice(i, 1); drawList(); };
      $(".vsm-dlv", el).onclick = async () => { const n = await free(variants[i].delivery); if (n) { variants[i].delivery = n; drawList(); } };
    });
  };
  const free = async (cur = "") => { const n = await pickDelivery({ title: "Which dialogue delivery?", over: true, cur: cur || "whisper" }); if (!n || n === cur) return null; if (variants.some((v) => v.delivery === n)) { toast(`“${n}” is there already`); return null; } return n; };
  $(".vsm-add", root).onclick = async () => { const n = await free(); if (n) { variants.push({ delivery: n, said: "" }); drawList(); } };
  drawMain(); drawList();
}
