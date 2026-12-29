// ＋ Add (Catalog → Images, Audios, Videos): one pop-up, a tab for each way to add: upload files, make an SVG (images),
// and each free source (Wikimedia Commons, Openverse, LottieFiles). It opens on the tab used last.
// (2026-12-25, owner) What is made rather than brought in is the Workshop's: those tabs ("go-…", shown with ↗) are links to its pages, not pop-ups.
const ADD_TABS = { images: [["upload", "Upload files"], ["free", "Online libraries"], ["go-svg", "Make an SVG ↗"], ["go-model3d", "Make a 3D model ↗"]],
  audio: [["upload", "Upload files"], ["free", "Online libraries"], ["go-sound", "Workshop ↗"]], videos: [["upload", "Upload files"], ["free", "Online libraries"], ["go-film", "Film editor ↗"]] };
// (2026-12-26, owner) all four lead to the Workshop's page of all tools, at the heading of what they make
const wsAllAt = (group) => () => { WS.scrollTo = group; go("workshop"); };
const ADD_GO = { "go-svg": wsAllAt("Pictures"), "go-model3d": wsAllAt("3D player"), "go-film": wsAllAt("Video"), "go-sound": wsAllAt("Sound") };
function addGo(key) { $("#modal").close(); ADD_GO[key]?.(); }
// (2026-12-03, owner) the online libraries (open APIs) are one tab: a card each, then that library's search. Each library
// is an add-on in user-additional-features/open apis/; its page part lists what it offers in ADDONS[id].libraries:
// [{kind: images | audio | videos, key, order, icon, name, what, box(), wire()}].
const libraries = (kind) => Object.values(ADDONS).flatMap((a) => a.libraries || []).filter((l) => l.kind === kind).sort((a, b) => a.order - b.order);
const ADD_ON = {}, ADD_LIB = {};   // the tab last open, and the library last open in Online libraries (per kind)
const MORE_APIS = "If you want to add internally pre-installed open APIs, contact the administrator.";   // (2026-12-03, owner) the + beside the ?
function freeLibCards(kind) {
  const libs = libraries(kind);
  return `<div class="row" style="gap:8px;align-items:flex-start"><div class="muted grow" style="font-size:var(--size-note)">Free files from open libraries on the web: pick one to search it, then save what you like into your ${kind === "audio" ? "audio" : kind}. Check each file's licence before posting.</div>
      ${help("Each card is a free online library (an open API: no account or key). Search it, then save what you like into your files, with its licence and credit kept beside it.")}${helpMore(MORE_APIS)}</div>
    ${libs.length ? `<div class="choices lib-choices">${libs.map((l) => `<button type="button" class="choice lib-choice" data-freelib="${esc(l.key)}"><span class="lib-ic" aria-hidden="true">${l.icon}</span><b>${esc(l.name)}</b><span class="muted">${esc(l.what)}</span></button>`).join("")}</div>` : emptyBox("No online libraries yet.")}`;
}
const addNav = (kind, on) => tabBar(ADD_TABS[kind].map(([k, l]) => [k, esc(l)]), on, { attr: "addtab", cls: "imp-tabs add-tabs", label: "Ways to add" });
function addUploadBox(kind) {
  const tag = kind === "images" ? userTag(TAGF.img, IMG_AUTO) : kind === "videos" ? userTag(TAGF.vid, ["video", "uploaded", "wikimedia commons", "nasa"]) : "";
  return `<div class="card add-up"><label class="add-drop">${kind === "images" ? "Choose pictures or SVG files" : kind === "audio" ? "Choose audio files (MP3, M4A, WAV, AAC, OGG or FLAC)" : "Choose video files (MP4, MOV, WebM)"}…
      <input type="file" class="add-file" multiple hidden accept="${kind === "images" ? "image/*,.heic,.heif,.svg" : kind === "audio" ? ".mp3,.m4a,.wav,.aac,.ogg,.flac,audio/*" : "video/mp4,video/quicktime,video/webm,.m4v"}"></label>
    ${kind === "audio" ? `<div class="row" style="gap:8px;margin-top:10px"><span class="muted" style="font-size:var(--size-small)">They are</span><select class="add-akind" style="width:auto" aria-label="What these audio files are"><option value="music">Music</option><option value="effect">Sound effects</option><option value="voice">Voiceovers</option></select></div>` : ""}
    ${kind === "videos" ? `<div class="row" style="gap:8px;margin-top:10px;flex-wrap:wrap"><span class="muted" style="font-size:var(--size-small)">They come in at</span>${qualitySelect("vq-q", VQ.quality, "Its short side at most this. A background that's darkened or blurred needs only 480 or 720, and takes far less space.")}${spanFields("vq")}
      ${help("Videos are kept without sound (backgrounds play muted) as MP4, at the quality chosen here. Lower is smaller on disk and quicker to render. Only the part you keep (From, keep … s) is saved.")}</div>` : ""}
    ${tag ? `<div class="muted" style="font-size:var(--size-small);margin-top:8px">They're tagged “${esc(tag)}” (the tags you're filtering by).</div>` : ""}
    ${kind === "images" ? `<label class="add-drop add-3d" style="margin-top:10px">Choose 3D models (.glb files)…<input type="file" class="add-3d-file" accept=".glb,.gltf,model/gltf-binary" multiple hidden></label>` : ""}
    <div class="muted add-note" style="font-size:var(--size-small);margin-top:8px"></div></div>`;
}
// (2026-12-10, owner) Make a 3D model: cards inside cards. A card with "kids" opens its own cards (← Back goes up); a card with
// "run" opens a maker, which gets a ← Back to the cards it came from. "needs": the add-ons the maker is in; with one missing the
// card still shows, and says who to ask for it.
const m3dPlayer = () => ADDONS["3d-player"];
const m3dProp = (key, how) => [
  { k: "sculta", ic: "🧊", t: "Sculta", d: (how === "draw" ? "Add shapes one at a time; a shape can also be cut out of the others." : "Goblets, cogwheels, arched windows, vases: shapes with real hollows, set up with sliders.") + " Based on Sculta.",
    needs: ["3d-player", "sculta-prop-maker"], run: () => (how === "draw" ? m3dPlayer().drawProp({ engine: "sculta" }) : m3dPlayer().makeProp({ engine: "sculta" })) },
  { k: "builtin", ic: "🧱", t: "Pixel Studios 3D props maker", d: how === "draw" ? "Add shapes one at a time, move, resize and colour them." : "Swords, shields, wheels, pillars, thrones, crowns, lamps: set up with sliders.",
    needs: ["3d-player", "prop-maker"], run: () => (how === "draw" ? m3dPlayer().drawProp({ engine: "builtin" }) : m3dPlayer().makeProp({ engine: "builtin" })) }];
const M3D = [
  { k: "skeleton", ic: "🦴", t: "Build from skeleton", d: "Start from something ready-made and shape it with sliders.", kids: [
    { k: "prop", ic: "🧱", t: "Build a prop", d: "A thing for your scenes: a sword, a throne, a goblet…", kids: [...m3dProp("prop", "build"), { k: "blocky", ic: "🌳", t: "Blocky props", d: "Trees, a house, a well, a chest, a torch, a fence, a boat, a campfire: blocky-world style, our own shapes.", needs: ["3d-player", "blocky-world"], run: () => ADDONS["blocky-world"].props() }] },
    { k: "character", ic: "🧍", t: "Build a character", d: "A 3D person who talks, blinks, waves and walks.", kids: [
      { k: "maker", ic: "🧍", t: "Pixel Studios 3D character maker", d: "A 3D person: body, face, skin, eyes, hair, clothes and pieces. Based on MakeHuman's body data.", needs: ["3d-player", "3d-characters"], run: () => ADDONS["3d-characters"].build() },
      { k: "blocky", ic: "🧱", t: "Blocky character maker", d: "A pixel-style person, four-legged animal or stalker, or a smooth toy-style person with drawn faces, hair, hats and clothes.", needs: ["3d-player", "blocky-characters"], run: () => ADDONS["blocky-characters"].build() }] }] },
  { k: "world", ic: "🌄", t: "Build a 3D world", d: "A land to use behind a scene, and to walk around in 3D.", kids: [
    { k: "basic", ic: "🌄", t: "World maker", d: "Smooth lands: a meadow, a beach, mountains, with a house, a village, a castle or a city.", needs: ["3d-player", "basic-world"], run: () => ADDONS["basic-world"].build() },
    { k: "blocky", ic: "🌍", t: "Blocky world maker", d: "Lands made of blocks, in a blocky-world style of our own.", needs: ["3d-player", "blocky-world"], run: () => ADDONS["blocky-world"].build() }] },
  { k: "scratch", ic: "✏️", t: "Draw from scratch", d: "Put your own thing together from basic shapes.", kids: [
    { k: "prop", ic: "🧱", t: "Draw a prop", d: "Boxes, cylinders, cones, balls and rings, placed and coloured by you. Save it as a 3D thing, or as a recipe to use again.", kids: m3dProp("prop", "draw") }] },
  { k: "movement", ic: "🎞", t: "Make a 3D movement", d: "How a 3D character moves: a walk, a jump, a sword swing…", kids: [
    { k: "skeleton", ic: "🦴", t: "Build from skeleton", d: "Pick a kind of movement and set it up with sliders.", kids: [
      { k: "maker", ic: "🎞", t: "Pixel Studios 3D movements maker", d: "Wave, point, clap, sit, bow, turn, raise a hand, walk, run, jump and more, or pose it yourself. Walking and fighting: Based on BoneDry.", needs: ["3d-player", "movement-maker"], run: () => m3dPlayer().makeMovement({ mode: "make" }) }] },
    { k: "import", ic: "⬆", t: "Import a clip file", d: "A .glb animation from your Mac, fitted onto your 3D character.", needs: ["3d-player", "movement-maker"], run: () => m3dPlayer().makeMovement({ mode: "import" }) }] },
];
function model3dDialog(path = []) {
  let list = M3D, here = null;
  for (const k of path) { here = list.find((n) => n.k === k); list = here.kids; }
  const btn = (n) => `<button type="button" class="choice nsv-choice" data-m3d="${n.k}"><span class="nsv-ic">${n.ic}</span><b>${esc(n.t)}</b><span class="muted">${esc(n.d)}</span></button>`;
  modal(`${addNav("images", "model3d")}<h2>${here ? `${here.ic} ${esc(here.t)}` : "Make a 3D model"}</h2>
    <div class="choices nsv-choices">${list.map(btn).join("")}</div>
    ${here ? "" : `<div class="muted" style="font-size:var(--size-small);margin-top:10px">3D is drawn with three.js.</div>`}
    <div class="row" style="margin-top:16px;justify-content:${here ? "space-between" : "flex-end"}">${here ? `<button type="button" class="ghost m3d-back">← Back</button>` : ""}<button value="cancel" class="ghost" formnovalidate>Cancel</button></div>`, () => {});
  const root = $("#modal-body");
  $$("[data-addtab]", root).forEach((b) => b.onclick = () => { if (b.dataset.addtab.startsWith("go-")) addGo(b.dataset.addtab); else if (b.dataset.addtab !== "model3d") addDialog("images", b.dataset.addtab); });
  $(".m3d-back", root)?.addEventListener("click", () => model3dDialog(path.slice(0, -1)));
  $$("[data-m3d]", root).forEach((b) => b.onclick = () => {
    const n = list.find((x) => x.k === b.dataset.m3d);
    if (n.kids) return model3dDialog([...path, n.k]);
    const missing = (n.needs || []).find((id) => !installed(id));
    openWithBack(() => model3dDialog(path), () => (missing ? needAddOn(missing) : n.run()));
  });
}
// A card that opens another pop-up: the new one gets a ← Back to where the card was (modal() puts it in).
function openWithBack(back, open) {
  $("#modal").close();
  setTimeout(() => { MODAL.nextBack = { back, at: Date.now() }; open(); }, 0);
}
function addDialog(kind, tab) {
  let on = tab || ADD_ON[kind] || "upload";
  if (libraries(kind).some((l) => l.key === on)) { ADD_LIB[kind] = on; on = "free"; }   // a library asked for by its own name
  if (!ADD_TABS[kind].some(([k]) => k === on) || on.startsWith("go-")) on = "upload";
  ADD_ON[kind] = on;
  const wireNav = () => $$("[data-addtab]", $("#modal-body")).forEach((b) => b.onclick = () => { if (b.dataset.addtab.startsWith("go-")) addGo(b.dataset.addtab); else if (b.dataset.addtab !== on) addDialog(kind, b.dataset.addtab); });
  if (on === "studio") {   // (2026-12-02) 🎙 record a voiceover in the voice studio, kept in Catalog → Audios
    ADD_ON[kind] = "upload";
    return openWithBack(() => addDialog(kind, "upload"), () => needAddOn("voice-studio")?.open({ title: "a voiceover for Catalog → Audios", script: "", target: null, name: "My voiceover", saved: () => refresh(true) }));
  }
  if (on === "music") {   // (2026-12-09) 🎼 a music bed made on this Mac by the voice studio, kept in Catalog → Audios
    ADD_ON[kind] = "upload";
    return openWithBack(() => addDialog(kind, "upload"), () => needAddOn("voice-studio")?.music({ saved: () => refresh(true) }));
  }
  if (on === "sfx") {   // (2026-12-09) 🔊 a sound effect built from a recipe in the voice studio, kept in Catalog → Audios
    ADD_ON[kind] = "upload";
    return openWithBack(() => addDialog(kind, "upload"), () => needAddOn("voice-studio")?.sfx({ saved: () => refresh(true) }));
  }
  if (on === "svg") {   // its own pop-up (with its own tabs), with these tabs above
    needAddOn("drawing-desk")?.newSvgDialog();
    $("#modal-body").insertAdjacentHTML("afterbegin", addNav(kind, on));
    wireNav();
    return;
  }
  if (on === "model3d") return model3dDialog();   // (2026-12-03, owner) Make a 3D model: its own pop-up of cards, with these tabs above
  const src = on === "free" ? libraries(kind).find((l) => l.key === ADD_LIB[kind]) : null;
  const body = on === "free" ? (src ? `<div class="row" style="gap:8px;margin-bottom:8px"><button type="button" class="ghost small lib-back">← All libraries</button><b>${esc(src.name)}</b></div>${src.box()}` : freeLibCards(kind)) : addUploadBox(kind);
  modal(`<h2>Add ${kind === "audio" ? "audio" : kind}</h2>${addNav(kind, on)}${body}<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide src-pop", nodirty: true });
  const m = $("#modal"), root = $("#modal-body");
  wireNav();
  if (on === "free") {
    $$("[data-freelib]", root).forEach((b) => b.onclick = () => { ADD_LIB[kind] = b.dataset.freelib; addDialog(kind, "free"); });   // (not data-lib: that marks a box that gets ＃ Insert)
    $(".lib-back", root)?.addEventListener("click", () => { ADD_LIB[kind] = ""; addDialog(kind, "free"); });
    src?.wire();
    return;
  }
  $(".vq-q", root)?.addEventListener("change", (e) => { VQ.quality = e.target.value; });
  $(".add-3d", root)?.addEventListener("click", (e) => { if (!addOn("3d-player")) { e.preventDefault(); needAddOn("3d-player"); } });   // (2026-12-03) 3D models: the 3D player add-on
  onFiles($(".add-3d-file", root), async (files) => {
    const note = $(".add-note", root), pl = addOn("3d-player");
    for (const f of files) { note.textContent = `Adding ${f.name}…`; await pl.import(f).catch(() => {}); }
    note.textContent = files.length ? `Added ${files.length} 3D model${files.length === 1 ? "" : "s"}.` : "";
  });
  onFiles($(".add-file", root), async (files) => {
    const note = $(".add-note", root), span = kind === "videos" ? readSpan(root, "vq") : null, warned = [];
    for (const f of files) {
      const name = f.name.replace(/\.[^.]*$/, "");
      note.textContent = kind === "videos" ? `Adding ${f.name} at ${vqName(VQ.quality)} (converting can take a minute)…` : `Adding ${f.name}…`;
      const path = kind === "images" ? `images/upload?name=${encodeURIComponent(name)}${userTag(TAGF.img, IMG_AUTO) ? `&tags=${encodeURIComponent(userTag(TAGF.img, IMG_AUTO))}` : ""}`
        : kind === "audio" ? `audio/upload?kind=${$(".add-akind", root).value}&name=${encodeURIComponent(name)}`
        : `videos/upload?${new URLSearchParams({ name, quality: VQ.quality, ...span, ...(userTag(TAGF.vid, ["video", "uploaded", "wikimedia commons", "nasa"]) ? { tags: userTag(TAGF.vid, ["video", "uploaded", "wikimedia commons", "nasa"]) } : {}) })}`;
      const got = await upload(path, f).catch(() => null);
      if (got?.warnings?.length) warned.push(`“${got.name}”: ${got.warnings.map((w) => w.kind.toLowerCase()).join(", ")}`);   // (2026-12-18) e.g. a rigged picture with no eyes
    }
    note.textContent = files.length ? `Added ${files.length} file${files.length === 1 ? "" : "s"}.${warned.length ? ` ⚠ ${warned.join("; ")} (its ⚠ on the card says more).` : ""}` : "";
    toast(`Added to your ${kind === "audio" ? "audio" : kind}`);
  });
}
// What a word search reads of a picture (the studio reads the same: catalog/MediaFindText.java).
const imgSearchText = (x) => [mediaText(x), ...imgTagsOf(x)].join(" ");
function imageLibrary() {
  const tab = imgTab(), shelf = imgShelfNow(), every = libraryImages().filter((x) => inImgTab(tab, x) && (!shelf || imgShelf(x) === shelf[0])), hiddenN = every.filter((x) => x.hidden).length, shownHid = SHOW_HIDDEN ? every : every.filter((x) => !x.hidden), faultyN = shownHid.filter(imgFaulty).length, all = prefs.imgHideFaulty ? shownHid.filter((x) => !imgFaulty(x)) : shownHid, tf = tagFilter("img", all, imgTagsOf), af = accFilter("img", tf.list);
  const shown = sortList("img", byMeaning("img", af.list) || byWords("img", af.list, imgSearchText));   // (2026-12-28) words: asked of the studio
  const item = (x) => `<figure class="img-item ${x.kind === "svg" ? "is-svg" : ""} ${x.hidden ? "is-hidden" : ""} ${x.transparent && x.kind === "picture" ? "is-bare" : ""}" data-img="${esc(x.id)}" ${x.lottie_url ? `data-anim="/${esc(x.lottie_url)}"` : ""}><img data-src="/${esc(x.preview_url || x.url)}" alt="" data-ct="preview">
      <figcaption><span class="im-nm" data-tip="${esc(x.name)}">${esc(x.name)}</span>${meaningBadge("img", x.id)}<span class="ct-wrap" data-ct="accuracy">${accBadge(af.valOf(x))}</span>
        <button type="button" class="ghost small im-edit" data-tip="Edit: details, remove background, accuracy score" aria-label="Edit ${esc(x.name)}">✎ Edit</button>${imgWarnBadge(x)}
        ${(x.variants || []).length ? `<span class="badge" data-ct="variants" data-tip="Its variants: ${esc([x.variant_name || "Default", ...x.variants.map((v) => v.name)].join(", "))} (✎ → Variants)">🎭 ${x.variants.length + 1} variants</span>` : ""}
        ${x.hidden ? (x.parent ? `<span class="badge im-hid" data-tip="Hidden: a copy without its background, made from “${esc(mediaOf("images", x.parent)?.name || "another picture")}”. Lists show only the main picture.">hidden · no background</span>` : `<span class="badge im-hid">hidden</span>`) : ""}
        <span class="im-tagline" data-ct="tags">${(x.tags || []).map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("") || `<span class="muted">no tags of yours</span>`}</span>
        <span class="muted im-src" data-ct="source" ${x.model ? `data-tip="A 3D model: it plays in scenes with the 3D player; without it only this poster shows"` : x.rig ? `data-tip="🦴 = rigged: its parts (head, eyes, mouth, arms, legs) are named, so scenes can move them"` : ""}>${x.model ? (addOn("3d-player") ? `🧊 ${esc(sourceName(x).toLowerCase())}` : "⚠ 3D model: the 3D player isn't installed, so only its poster shows") : x.rig ? `🦴 rigged: ${esc(rigSummary(x.rig))}` : x.kind === "lottie" ? `<span data-tip="${esc(x.credit || "")}">▶ animation · LottieFiles</span>${blankNote(x)}` : x.kind === "svg" ? (x.source === "code" ? "SVG code" : "SVG file") : x.parent ? `no background · ${esc(x.tags?.[1] || "removed here")}` : esc(srcTagsOf(x).join(", ") || "uploaded")}</span>${ctWhen(x)}</figcaption></figure>`;
  const pg = pageOf("img", shown), bar = pageBar("img", pg, shown.length);
  return `<div class="card nofold" id="img-lib">${imgTabsBar()}<div class="row between" style="margin-top:10px"><h3>${tab ? esc(tab.name) : "Your images"}</h3><span class="muted" style="font-size:var(--size-small)" data-tip="${esc(`${all.length} image${all.length === 1 ? "" : "s"}${tab ? ` · ${imgTabText(tab)}` : ""}`)}">${resultsCount(shown.length)}</span></div>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><button type="button" class="small" id="im-add" data-tip="Upload pictures or SVG files, make an SVG, or find free ones (Wikimedia Commons, Openverse, LottieFiles)">＋ Add images</button>
      <span class="grow"></span><label class="check" style="margin:0" data-tip="Also show the hidden pictures: copies without their background, made from another picture"><input type="checkbox" role="switch" id="im-hidden" ${SHOW_HIDDEN ? "checked" : ""}> Show hidden${hiddenN ? ` (${hiddenN})` : ""}</label><label class="check im-faulty" style="margin:0" data-fx-icon="warn"><input type="checkbox" role="switch" id="im-faulty" ${prefs.imgHideFaulty ? "checked" : ""}> Hide faulty${faultyN && !prefs.imgHideFaulty ? ` (${faultyN})` : ""}${help(IMG_FAULTY_HELP)}</label>${searchBox("img", "Search names, descriptions, aliases, tags…")}${meaningToggle("img")}${sortSelect("img", all)}</div>
    <span class="muted" id="im-note" style="font-size:var(--size-small)"></span>${meaningNote("img")}${wordsNote("img")}
    ${tf.html}${af.html}
    <div data-pg-anchor="img"></div>${bar}<div class="img-grid" data-ct-page="images">${pg.items.map(item).join("") || emptyBox(all.length ? NOTHING : shelf?.[0] === "surface" ? "No surfaces yet: press ＋ Create → Online libraries → ambientCG to save one. You then find it under Made of on 3D things." : shelf ? `Nothing here yet. ${shelf[2]}.` : "No images yet: press ＋ to add some, make an SVG, or find free ones in Online libraries.")}</div>${bar}</div>`;
}
// (2026-12-19, owner) Filters → Hide faulty: leaves out the pictures that have a warning (⚠ on their card); kept in prefs.imgHideFaulty
const imgFaulty = (x) => (x.warnings || []).length > 0;
const IMG_FAULTY_HELP = "Hides the images that have warnings (⚠ on their card): a rigged character with no eyes or mouth, a variant missing parts, a picture whose file is gone. Turn it off to see them again.";
// (2026-12-18) a picture's warnings (the studio works them out: a rigged picture with no eyes, no mouth…), as ⚠ on its card
const imgWarnBadge = (x) => (x.warnings || []).length ? `<span class="badge im-warn" data-ct="warnings" data-tip="${esc(x.warnings.map((w) => `${w.kind}: ${w.text}`).join("\n"))}" aria-label="${x.warnings.length} warning${x.warnings.length === 1 ? "" : "s"}">⚠ ${x.warnings.length}</span>` : "";
// The same in its ✎ Edit, above its details
const imgWarnBox = (x) => (x.warnings || []).length ? `<div class="im-warn-box"><b>⚠ ${x.warnings.length === 1 ? "A warning" : `${x.warnings.length} warnings`} about this picture</b><ul class="cp-problems">${x.warnings.map((w) => `<li><b>${esc(w.kind)}:</b> ${esc(w.text)}</li>`).join("")}</ul></div>` : "";
