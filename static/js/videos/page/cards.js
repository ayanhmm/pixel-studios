// Wires a cardsPanel: ＋ Add (undoable), and on each card its name and notes (undoable steps), its own buttons and ✕.
// path: reels/<rid>/images, projects/<pid>/videos…; whose: "the project “…”" or the video's title, for the history.
function wireCards(kind, box, path, items, whose) {
  if (!box) return;
  const K = CARD_KINDS[kind];
  $(`.${K.add}-go`, box).onclick = () => {
    const name = $(`.${K.add}-name`, box).value.trim();
    if (!name) return toast("Give it a name.");
    const [label, body] = K.added(box, name, whose);
    let id = "";
    act(label, async () => { const x = await call("POST", path, body); id = x.id; }, () => call("DELETE", `${path}/${id}`)).catch(() => {});
  };
  $(`.${K.add}-cat`, box)?.addEventListener("click", () => addFromCatalog(kind, box, path, whose));
  $$(`[data-${K.attr}]`, box).forEach((card) => {
    const x = items.find((y) => y.id === card.getAttribute(`data-${K.attr}`));
    const save = (k, v, label) => editStep(label, path, { id: x.id, [k]: v }, { id: x.id, [k]: K.undoBlank ? x[k] ?? "" : x[k] }, pagePath(), false).catch(() => {});
    $(`.${K.p}-name`, card).onchange = (e) => save("name", e.target.value, K.renamed(x, whose));
    $(`.${K.p}-notes`, card).onchange = (e) => save("notes", e.target.value, `Changed the description of “${x.name}”`);
    $(`.${K.p}-del`, card).onclick = () => K.remove(x, path);
    K.wire(card, x, path, save);
  });
}
// An image card's own parts: its kind, its picture (one of your images, uploaded, made on an image website, or ✨ generated).
function wireImageCard(card, x, path, save) {
  const sp = `${path}/${x.id}`;
  $(".sc-kind", card).onchange = (e) => save("kind", e.target.value, `Changed what “${x.name}” is`);
  $(".sc-from", card)?.addEventListener("click", async () => {
    const id = await pickImage({ title: `A picture of “${x.name}”`, kind: x.kind });
    if (id) call("POST", `${sp}/image?${fromImageQ(id)}`, {}).then(() => toast(`“${x.name}” has its picture`)).catch(() => {});
  });
  $(".sc-var", card)?.addEventListener("change", (e) => {   // (2026-12-03) the card shows another variant of its picture
    const im = mediaOf("images", x.library), v = variantOf(im, e.target.value);
    call("POST", `${sp}/image?from_image=${encodeURIComponent(x.library)}${v && !v.default ? `&variant=${encodeURIComponent(v.id)}` : ""}`, {}).then(() => toast(`“${x.name}” shows “${v?.name}”`)).catch(() => {});
  });
  onFiles($(".sc-file", card), async ([f]) => { if (f) await upload(`${sp}/image`, f).catch(() => {}); });
  $(".sc-cancel", card)?.addEventListener("click", () => call("POST", `${sp}/cancel`).catch(() => {}));
  $(".sc-gen", card)?.addEventListener("click", () => cardGenDialog(path, x, "image"));
  $(".sc-make", card)?.addEventListener("click", () => {
    const sites = pageSites("images");
    modal(`<h2>Make a picture of “${esc(x.name)}”</h2>
      <div class="muted">The prompt (from its name and description) is copied and the site opens. Make the picture there and download it: the next picture downloaded from that site is used.</div>
      <label>Site</label><select name="site">${byPlace(sites, (s) => `<option value="${esc(s.id)}">${esc(s.name)}${limitOf(s) ? ` (${esc(limitText(s))})` : ""}</option>`)}</select>
      <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Copy prompt &amp; open the site</button></div>`,
    async (fd) => {
      const s = siteOf(fd.get("site"));
      if (!okAtLimit(s)) return false;
      const d = await call("POST", `${sp}/await`, { site: s.id }).catch(() => null);
      if (!d) return false;
      await copyToast(d.prompt, `Prompt copied: paste it into ${s.name}, then download the picture`, "Couldn't copy the prompt");
      openSite(s);
    });
  });
}

// ------------------------------------------------------------ Resources → Templates: blocks and the templates made of them
// A block is a style and motion preset of one kind (layout, background, characters, big text, captions, camera,
// transition, sound); a template picks one per slot and may set their settings for itself. Built-in ones are part of the
// app (templates/); yours are copies in user-data/catalog/. The previews below play them with sample pictures.
const TPL = () => S.templates || { kinds: [], blocks: [], templates: [] };
const TPL_SLOTS = ["layout", "background", "character", "things", "big_text", "captions", "camera", "transition", "sound"];
const DRAFT_BLOCKS = {};   // a block being made or changed, played in its preview before it's saved
const blockOf = (id) => DRAFT_BLOCKS[id] || TPL().blocks.find((b) => b.id === id);
const tplOf = (id) => TPL().templates.find((t) => t.id === id);
const kindName = (k) => (TPL().kinds.find(([x]) => x === k) || [k, k])[1];
const kindNote = (k) => (TPL().kinds.find(([x]) => x === k) || [])[2] || "";
const KIND_ICON = { layout: "▦", background: "🏞", character: "🧍", things: "◆", big_text: "T", captions: "💬", camera: "🎥", transition: "⇄", sound: "♪", bg_element: "🕊" };
const BLOCK_KINDS = [...TPL_SLOTS.slice(0, 2), "bg_element", ...TPL_SLOTS.slice(2)];   // Template blocks' tabs: BG elements beside Backgrounds (not a slot)
const needsText = (n) => !n ? "" : [n.characters ? `${n.characters} character${n.characters === 1 ? "" : "s"}` : "no characters", n.place === "required" ? "a place picture" : n.place === "optional" ? "a place picture (optional)" : "",
  n.text === "required" ? "on-screen text" : n.text === "optional" ? "on-screen text (optional)" : ""].filter(Boolean).join(" · ");
const SAMPLE = { place: "/template-samples/place.svg", chars: ["/template-samples/character-a.svg", "/template-samples/character-b.svg"],
  things: ["/template-samples/thing-bird.svg", "/template-samples/thing-lotus.svg", "/template-samples/thing-pot.svg"],
  text: "The flute that stopped time", narration: "When the flute played, all of Vrindavan stood still to listen." };
const tpUsedBy = (id) => S.projects.filter((p) => p.template === id || (p.templates || []).includes(id));

// The menu along the top of Resources → Catalog (it was called Templates): templates, each kind of block, and your own audio and pictures.
const tpTabs = (tab) => TP_TABS.filter((k) => !["motion", "explainers", "movements", "poses", "aspects"].includes(k)).map((k) => `<a href="${addr("templates", k)}" class="pt-tab ${k === tab || (k === "templates" && ["motion", "explainers", "movements", "poses", "aspects"].includes(tab)) ? "on" : ""}">${k === "templates" ? "▤ Templates" : k === "motion" ? "🎞 Template blocks" : k === "audios" ? "🎵 Audios" : k === "videos" ? "📹 Videos" : "🖼 Images"}
  <span class="pt-n">${k === "templates" ? TPL().templates.length : k === "motion" ? TPL().blocks.length : k === "audios" ? (S.audio || []).length : k === "videos" ? (S.videos || []).length : (S.images || []).length}</span></a>`).join("");
const catalogNav = (tab) => { CAT_TAB = tab; return LIBRARY_TABS.includes(tab) ? `<div class="group-head">${appIcon("images", 22)} Library</div>` : `<div class="group-head">${appIcon("templates", 22)} Catalog</div>`; };   // (2026-12-17) the pages of Catalog are in the rail's Catalog menu now (js/ui/rail-flyout.js); this only says which one is showing
// Catalog → Audios / Images: the same files as Catalog → Audios / Images (one library), with adding,
// and Openverse for audio. Sound blocks pick a track from here; background blocks a picture.
function renderTemplateMedia(tab) {
  const audio = tab === "audios";
  if (tab === "videos") {
    $("#main").innerHTML = `
    ${catalogNav(tab)}
    <div class="card"><div class="row" style="gap:6px"><h2>Videos</h2>
      ${help("Short videos to play behind a scene (a scene's background → Video): uploaded, or free ones from Online libraries. Each is kept at the quality you choose, without sound, only the part you keep. A project or video picks the ones it uses (the project's Default settings → Videos, a video's Components → Videos); a scene offers only those.")}</div></div>
    ${videoLibrary()}`;
    wireVideoLibrary(); foldCards(); lazyMedia();
    return;
  }
  $("#main").innerHTML = `
    ${catalogNav(tab)}
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>${audio ? "Audios" : "Images"}</h2>
      ${help(audio ? "Your music, sound effects and voiceovers (the sites and models that make audio are in Connections → Audio). A template's Sound block can play one of them (its Track setting); otherwise one is picked by its mood. Find free ones with Openverse below."
        : "Your pictures: the same as Catalog → Images (adding one here adds it there too). A template's background block can show one of them (its Picture setting) instead of the scene's place, e.g. a logo backdrop for a title card.")}</div>
      <a href="${addr(audio ? "audio" : "images")}" class="small">Open in Connections → ${audio ? "Audio" : "Images"}</a></div></div>
    ${audio ? audioLibrary() : imageLibrary()}`;
  if (audio) wireAudioLibrary(); else wireImageLibrary();
  foldCards(); lazyMedia();
}

// Add from catalog (2026-12-15), under a cards panel's Add: pick an item of the Catalog and the card is made already filled in
// (name, description as its notes, kind, and its picture or video linked to the Catalog item): the server fills the blanks
// (POST …/images {from_image, variant?} or …/videos {from_video}). A name typed in the Name box is kept. One undo step.
async function addFromCatalog(kind, box, path, whose) {
  const K = CARD_KINDS[kind], typed = $(`.${K.add}-name`, box).value.trim();
  let body, what;
  if (kind === "images") {
    const sel = $(".sa-kind", box).value, got = await pickImage({ title: `Add a ${sel} from the catalog`, kind: sel }), pk = pickParts(got), im = pk.id && imageOf(pk.id);
    if (!im) return;
    const tagged = (im.tags || []).includes(sel), knows = ["character", "place", "thing"].some((k) => (im.tags || []).includes(k)) || (im.rig || []).length;
    body = { from_image: pk.id, ...(pk.variant ? { variant: pk.variant } : {}), ...(typed ? { name: typed } : {}), ...(tagged || !knows ? { kind: sel } : {}) };
    what = typed || im.name;
  } else {
    const id = await pickVideo("Add a video card from the catalog"), v = id && vidOf(id);
    if (!v) return;
    body = { from_video: id, ...(typed ? { name: typed } : {}) };
    what = typed || v.name;
  }
  let made = "";
  act(`Added “${short(what)}” from the catalog to ${whose}`, async () => { made = (await call("POST", path, body)).id; }, () => call("DELETE", `${path}/${made}`))
    .then(() => toast(`“${short(what)}” added from the catalog: change it in its card if that's wrong`)).catch(() => {});
}
