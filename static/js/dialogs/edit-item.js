// ------------------------------------------------------------ ✎ Edit: one pop-up for a picture, a sound or a video
// Library → Images, Audios and Videos: each card has one ✎ Edit button. (2026-12-26, owner: "improve the ui of library > edit item pop up
// for all 3 types") One layout for the three: the thing itself on the left, big enough to judge (a sound and a video play there), with its
// facts; a side menu beside it (About, and what this kind can have: Variants, Movements, Background, Alerts, Accuracy); and the Details
// section at the bottom, always there with Save, whichever part is open. Where something came from is in its source tags (several, picked or
// added), not its own tags; aliases are other names to find it by (a search it was saved from adds one by itself).
const MEDIA_KINDS = { images: ["picture", () => S.images || []], audio: ["sound", () => S.audio || []], videos: ["video", () => S.videos || []] };
const mediaOf = (kind, id) => MEDIA_KINDS[kind][1]().find((x) => x.id === id);
const SOURCE_NAMES = { commons: "Wikimedia Commons", openverse: "Openverse", "crema-d": "CREMA-D", nasa: "NASA", lottiefiles: "LottieFiles", upload: "Uploaded", code: "SVG code", thumbnail: "Kept thumbnail", "background removal": "Background removal", "3d characters": "3D characters builder", "3d model": "Imported 3D model", "voice studio": "Voice studio" };
const sourceName = (x) => SOURCE_NAMES[x.source] || x.source || "";
const mediaText = (x) => [x.name, x.description, ...(x.aliases || []), sourceName(x), ...srcTagsOf(x), x.credit, x.creator, ...(x.tags || [])].filter(Boolean).join(" ");   // what a search looks through
// (2026-12-26) An add-on adds its own part with editTabs(kind, item) → [{key, icon, label, wide (it takes the whole width), open(host, leave),
// close()}]: open runs when its tab is pressed (never before, so a 3D place costs nothing until asked for), close when the pop-up goes.
const addonEditTabs = (kind, x) => Object.values(ADDONS).flatMap((a) => a.editTabs?.(kind, x) || []);
// (2026-12-30, owner: no disappearing features) a song's Beats tab comes from the Audio bridge; without it the tab stays and says who to ask.
const missingEditTabs = (kind, x) => (kind === "audio" && (x.kind || "music") === "music" && !addOn("audio-bridge") ? [{ key: "beats", icon: "music", label: "Beats",
  open: (host) => { host.innerHTML = `<p class="muted">Finding a song's beats needs the Audio bridge, which isn't connected.</p><button type="button" class="small">Who to ask</button>`; host.querySelector("button").onclick = () => needAddOn("audio-bridge"); } }] : []);
// (2026-12-30, owner: off the sound's card, a folded section in its Details instead) a sound in the voice studio or the Equaliser: always saved as a new one
const studioFold = (x) => `<details class="ep-sec me-studio"><summary>Edit the sound<span class="ep-hint">voice studio, equaliser</span></summary><div class="ep-body">
    <p class="muted">${x.studio ? "Opens again with its takes and settings" : "Trim, clean, pitch and effects"}. Saved as a new voiceover, and this one stays.</p>
    <button type="button" class="small me-studio-go">Open the voice studio</button>
    <p class="muted">Its tone only: rumble, mud, presence, air. Saved as a new ${x.kind === "music" ? "piece of music" : x.kind === "effect" ? "sound effect" : "voiceover"}, and this one stays.</p>
    <button type="button" class="small me-eq-go">Open the Equaliser</button></div></details>`;
function openInStudio(x) {
  needAddOn("voice-studio")?.open({ title: `“${short(x.name, 50)}” (a new voiceover; this one stays)`, script: "", target: null, name: `${short(x.name, 60)} (edited)`, start: [{ audio: x.id }], saved: () => refresh(true) });
}
const openInEqualiser = (x) => needAddOn("voice-studio")?.eq({ audio: x.id, start: x.equalised?.id, saved: () => refresh(true) });
// The tab Edit opens on, per kind, so a second Edit opens where you were.
const ME_TAB = {};
function mediaEdit(kind, id, tab) {
  const x = mediaOf(kind, id);
  if (!x) return;
  const what = MEDIA_KINDS[kind][0], img = kind === "images";
  const canCut = img && !x.parent && x.kind === "picture" && !x.scene3d, canVar = img && x.kind !== "lottie";
  const canMove = img && ((x.rig || []).length || x.model), score = accValue({ accuracy: x.accuracy || [] }, "");
  const extra = [...addonEditTabs(kind, x), ...missingEditTabs(kind, x)], wide = (k) => k === "moves" || !!extra.find((t) => t.key === k)?.wide;
  const tabs = [["about", what === "sound" ? "sound" : what === "video" ? "clip" : "photo", "About"], ...(canVar ? [["variants", "duplicate", "Variants"]] : []),
    ...(canMove ? [["moves", "movement", "Movements"]] : []), ...(canCut ? [["cutout", "scissors", "Background"]] : []), ...extra.map((t) => [t.key, t.icon, t.label]), ["alerts", "warn", "Alerts"], ["score", "target", "Accuracy", score == null ? 0 : score]];
  let on = tab || ME_TAB[kind] || "about";
  if (!tabs.some(([k]) => k === on)) on = "about";
  const pane = (k, html, cls = "") => `<div class="me-pane ${cls}" data-mp="${k}" ${on === k ? "" : "hidden"}>${html}</div>`;
  const field = (label, html, hint = "") => `<div class="me-f"><label>${label}${hint ? ` <span class="muted me-hint">${hint}</span>` : ""}</label>${html}</div>`;
  const maker = makerOf(x), makers = [maker ? `<button type="button" class="small me-maker" data-tip="${esc(maker.tip)}">${maker.label}</button>` : "",
    x.model && addOn("3d-player") ? `<button type="button" class="ghost small me-view3d" data-id="${esc(x.id)}" data-tip="The side this 3D model is seen from, and whether it turns">View angle</button>` : ""].join("");
  const al = alertsCopy(x.alerts), alWas = JSON.stringify(alertsSaved(al));   // (2026-12-29) its alerts have a tab of their own
  const about = `<div class="me-fields">
      ${kind === "audio" ? field("Kind", `<select name="kind">${optionList([["music", "Music"], ["effect", "Sound effect"], ["voice", "Voiceover"]], x.kind || "music")}</select>`) + field("Note", `<input name="note" maxlength="200" value="${esc(x.note || "")}" placeholder="e.g. licence: Pixabay, no credit needed">`) : ""}
      ${img ? field(`Drawn looking ${help("Which way the picture itself looks (its face, its front). A scene's faces left or right then means what it says: one drawn looking left is mirrored to look right. Not said: right.")}`, `<select name="drawn_facing"><option value="" ${!x.drawn_facing ? "selected" : ""}>Not said (right)</option><option value="right" ${x.drawn_facing === "right" ? "selected" : ""}>Right</option><option value="left" ${x.drawn_facing === "left" ? "selected" : ""}>Left</option></select>`) : ""}
      ${x.model && addOn("3d-player")?.previewField ? `<div class="me-f me-wide">${addOn("3d-player").previewField(x)}</div>` : ""}
      ${field("Aliases", `<textarea name="aliases" rows="3" placeholder="e.g. horseshoe magnet">${esc((x.aliases || []).join("\n"))}</textarea>`, "other names for it, one per line")}
      ${field("Where it came from", tagEditor("sources", srcTagsOf(x).join(", "), { known: "sources", max: 40, placeholder: "Add a source, then Enter…", label: "Add a source tag" }), "pick or add, several are fine")}
      ${kind === "audio" ? `<div class="me-f me-wide"><label>Trigger words ${help("For a sound effect: words that, said in a scene (English or Hindi, in either script), make it a Suggested sound at that word in the scene's Sound effects. One per line, or separated by commas. Left empty, it uses the built-in words for what its name, aliases and tags say.")}</label><textarea name="triggers" rows="3" placeholder="${esc((x.built_in_triggers || []).length ? `Built-in: ${x.built_in_triggers.slice(0, 12).join(", ")}${x.built_in_triggers.length > 12 ? "…" : ""}` : "e.g. conch\nशंख\nshankh")}">${esc((x.triggers || []).join("\n"))}</textarea></div>` : ""}
      <label class="check me-hide"><input type="checkbox" role="switch" name="hidden" ${x.hidden ? "checked" : ""}><span>Hide it<small class="muted">${x.parent ? `A copy without its background: picked through “${esc(mediaOf("images", x.parent)?.name || "its picture")}”.` : "Left out of lists and pickers. What already uses it keeps it."}</small></span></label></div>`;
  // a 3D world keeps its recipe at the end of its description: the box shows the words only, and saving puts the recipe back
  const all = x.description || "", from = all.search(/\n?\[3D recipe\] \{/), words = from < 0 ? all : all.slice(0, from), recipe = from < 0 ? "" : all.slice(from);
  modal(`<h2>${esc(x.name)}</h2><div class="me-grid ${wide(on) ? "solo" : ""}">
      <div class="me-side">${mediaStage(kind, x)}${makers ? `<div class="row me-makers">${makers}</div>` : ""}${mediaFacts(kind, x)}</div>
      <div class="mk-sided me-sided">${tabBar(tabs.map(([k, ic, l]) => [k, sideTab(ic, l) + (k === "alerts" && (x.warnings || []).length ? `<i class="al-dot" aria-label="it has some"></i>` : "")]), on, { attr: "me", cls: "mk-side", label: "Edit", navAttrs: `data-head="${{ picture: "Picture", sound: "Sound", video: "Video" }[what]}"` })}
        <div class="me-panes">${pane("about", about)}${canVar ? pane("variants", variantsPanel(x)) : ""}${canMove ? pane("moves", movesForPanel(x)) : ""}${canCut ? pane("cutout", cutoutPanel(x)) : ""}${extra.map((t) => pane(t.key, `<div class="me-addon" data-nodirty></div>`)).join("")}${pane("alerts", "")}${pane("score", scorePanel(kind, x))}</div></div></div>
    ${detailsBoard({ name: x.name, tags: (x.tags || []).join(", "), about: words, aboutHint: "what it shows; an accuracy score reads it too", extra: kind === "audio" ? studioFold(x) : "",
      note: `<button type="button" class="ghost danger me-del">Delete</button>`, buttons: `<button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" data-save>Save</button>` })}`,
  async (fd) => {
    const body = { name: String(fd.get("name") || "").trim() || x.name, description: String(fd.get("description") || "") + recipe, sources: String(fd.get("sources") || ""),
      aliases: String(fd.get("aliases") || "").split("\n").map((t) => t.trim()).filter(Boolean), tags: String(fd.get("tags") || ""), hidden: fd.get("hidden") === "on",
      ...(kind === "audio" ? { kind: String(fd.get("kind")), note: String(fd.get("note") || ""), triggers: String(fd.get("triggers") || "").split(/[\n,]/).map((t) => t.trim()).filter(Boolean) } : {}), ...(img ? { drawn_facing: String(fd.get("drawn_facing") || "") } : {}) };
    const was = { ...(img ? { drawn_facing: x.drawn_facing || "" } : {}), name: x.name, description: x.description || "", sources: srcTagsOf(x), aliases: x.aliases || [], tags: x.tags || [], hidden: !!x.hidden, ...(kind === "audio" ? { kind: x.kind || "music", note: x.note || "", triggers: x.triggers || [] } : {}) };
    const typed = $(".al-new", root)?.value.trim();   // written but Add not pressed: kept too
    if (typed && al.own.length < 20) al.own.push({ id: `a-${Date.now().toString(36)}`, text: typed });
    const alNow = alertsSaved(al);
    if (JSON.stringify(alNow) !== alWas) { body.alerts = alNow; was.alerts = x.alerts || null; }
    return editStep(`Changed the ${what} “${x.name}”`, `${kind}/${id}`, body, was, location.pathname, false).then(() => preview?.save(x.id)).then(() => true).catch(() => false);
  }, { cls: "wide xwide", onClose: () => extra.forEach((t) => t.close?.()) });
  const root = $("#modal-body"), m = $("#modal");
  wireTagEditors(root); wireMediaStage(root, kind, x);
  const preview = x.model ? addOn("3d-player")?.previewWire?.(root, { x }) : null;   // (2026-12-26) a 3D thing's own picture for its card
  const openExtra = (k) => { const t = extra.find((y) => y.key === k), host = t && $(`.me-pane[data-mp="${k}"] .me-addon`, root); if (host && !host.childElementCount) t.open(host, () => $('[data-me="about"]', root)?.click()); };
  wireTabBar(root, "me", (k) => { on = k; if (!extra.some((t) => t.key === k)) ME_TAB[kind] = k; $(".me-grid", root).classList.toggle("solo", wide(k)); openExtra(k); }, { panes: [".me-pane", "data-mp"] });
  if ($(".mv-box, .p3mv", root)) wireMovesFor($(".me-pane[data-mp=moves]", root), x);
  openExtra(on);
  wireItemAlerts($(".me-pane[data-mp=alerts]", root), x, al, what);
  if (canVar) wireVariantsPanel($(".me-pane[data-mp=variants]", root), x, root);
  $(".me-credit", root)?.addEventListener("click", () => copyToast(x.credit, "Credit copied"));
  // (2026-12-12, owner) 3D characters get an Edit like drawings: both open their maker from here. The maker
  // takes the place of this pop-up, so changes not saved here are asked about first, not dropped without a word
  const leave = (to = "the maker") => !MODAL.dirty || confirm(`Your changes here aren't saved. Open ${to} and leave them?`);
  $(".me-maker", root)?.addEventListener("click", () => { if (!leave()) return; MODAL.dirty = false; m.close(); setTimeout(maker.open, 0); });
  [[".me-studio-go", "the voice studio", openInStudio], [".me-eq-go", "the Equaliser", openInEqualiser]].forEach(([sel, name, open]) => $(sel, root)?.addEventListener("click", () => {
    if (!addOn("voice-studio")) return needAddOn("voice-studio");
    if (!leave(name)) return;
    MODAL.dirty = false; m.close(); setTimeout(() => open(x), 0);
  }));
  $(".me-del", root).onclick = async () => {
    if (!confirm(`Delete “${x.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
    const r = await fetch(`/api/${kind}/${id}`, { method: "DELETE" }), d = await r.json().catch(() => ({}));
    if (r.status === 409 && confirm(d.error)) await call("DELETE", `${kind}/${id}?force=1`).catch(() => {});
    else if (!r.ok && r.status !== 409) return showError(d.error || "Couldn't delete it");
    await refresh(true);
    MODAL.dirty = false; m.close();
  };
  if (canCut) wireCutoutPanel($(".me-pane[data-mp=cutout]", root), x, () => {});
  wireScorePanel($(".me-pane[data-mp=score]", root), kind, x);
}

// ---- Edit → Variants (2026-12-03, owner): versions of this picture as cards: its default (★, named), and the others
// (an outfit, lamp on/off, day/night, without its background), each a file of its own. ★ makes another the default. A
// variant of a rigged picture may lack some of its parts (2026-12-29): its card says which movements won't play.
const warned = (d, msg) => d?.warning ? `${msg}. ⚠ ${d.warning}` : msg;   // (2026-12-29) what a save's answer warns about, after its message
const VARIANT_IDEAS = { character: ["Royal outfit", "Battle armour", "Disguise", "Young", "Old", "Hurt", "Wet"], thing: ["On", "Off", "Lit", "Broken", "Decorated", "Open", "Closed"],
  place: ["Day", "Night", "Rain", "Snow", "Ruined", "Festive", "Dawn"] };
const variantKind = (x) => x?.character_spec ? "character" : deskModeOf(x) === "scene" ? "place" : deskModeOf(x) === "character" ? "character" : "thing";
function variantsPanel(x) {
  const all = variantsOf(x).length ? variantsOf(x) : [variantOf(x, x.variant_id || "default")], ideas = VARIANT_IDEAS[variantKind(x)].filter((n) => !all.some((v) => v.name.toLowerCase() === n.toLowerCase()));
  const card = (v) => { const own = (x.variants || []).find((y) => y.id === v.id) || {}, miss = own.missing_text || "";
    return `<div class="vr-card ${v.default ? "on" : ""}" data-v="${esc(v.id)}"><div class="vr-pic"><img src="${esc(v.url)}" alt="" loading="lazy"></div>
      <input class="vr-name" maxlength="40" value="${esc(v.name)}" aria-label="Its name" data-tip="Its name: what scenes, cards and scripts call it">
      <textarea class="vr-desc" rows="2" maxlength="1000" aria-label="What's different about it" placeholder="What's different: e.g. gold crown, red cape" data-tip="Its description: what's different about this version (agents read it to pick one)">${esc(v.description || "")}</textarea>
      <input class="vr-tags" maxlength="200" value="${esc((v.tags || []).join(", "))}" aria-label="Its tags" placeholder="Tags: e.g. night, armour" data-tip="Its own tags, comma separated (agents can find a variant by them)">
      <div class="vr-badges">${v.default ? `<span class="badge ready">★ Default</span>` : ""}${own.cutout_by ? `<span class="badge">✂ no background</span>` : ""}${own.moves ? `<span class="badge">🎞 its own movements</span>` : ""}</div>${miss ? `<div class="vr-warn">⚠ ${esc(miss)}</div>` : ""}
      <div class="row vr-acts" style="gap:4px;flex-wrap:wrap">${v.default ? "" : `<button type="button" class="ghost small vr-def" data-tip="Make this the default: how “${esc(x.name)}” is shown unless a card or scene picks another">Make default</button>`}
        ${makerOf(x, v) ? `<button type="button" class="ghost small vr-edit" data-tip="${esc(makerOf(x, v).tip)}">Edit</button>` : ""}
        ${/\.svg$/i.test(v.url) && deskable(x) && v.default ? addOn("drawing-desk")?.deskTools(x) || "" : ""}
        ${((own.rig || []).length || own.model) && !v.default ? `<button type="button" class="ghost small vr-moves" data-tip="Its movements (it plays the picture's unless it needs its own)">Movements</button>` : ""}
        ${v.default ? "" : `<button type="button" class="ghost small danger vr-del" data-tip="Delete this variant (to Recently deleted)">Delete</button>`}</div></div>`; };
  return `<div class="muted" style="font-size:var(--size-note);margin:8px 0">Versions of “${esc(x.name)}”: ${variantKind(x) === "character" ? "an outfit, armour, a disguise, younger or older" : variantKind(x) === "place" ? "day or night, rain, ruined" : "on or off, broken, decorated"}. The ★ default is how it's shown; a card or a scene can show another, or change to one at a moment (a scene's Images → 🎭 Variant). ${(x.rig || []).length ? "It has moving parts: a variant can leave some out (a lying pose with no hand to be seen, a photo), and its card then says which movements won't play on it." : ""} ${help("Scripts and agents name a variant by its name: a card's \"variant\" and a scene's images.variants (see the video format).")}</div>
    <div class="vr-grid" data-nodirty>${all.map(card).join("")}
      <div class="vr-card vr-new"><b>＋ New variant</b><input class="vr-newname" maxlength="40" placeholder="Its name, e.g. ${esc(ideas[0] || "Night")}" aria-label="The new variant's name">
        ${ideas.length ? `<div class="vr-ideas">${ideas.slice(0, 5).map((n) => `<button type="button" class="tog small vr-idea">${esc(n)}</button>`).join("")}</div>` : ""}
        <div class="row" style="gap:4px;flex-wrap:wrap">${x.model && makerOf(x) ? `<button type="button" class="small vr-build" data-tip="Starts as a copy of the default in the workshop it was made in: change what is different, then save it">🧍 Build it</button>` : ""}${deskable(x) ? `<button type="button" class="small vr-draw" data-tip="Starts as a copy of the default on the drawing desk: change the outfit, the colours, turn the lamp off…">🎨 Draw it</button>` : ""}
          <label class="ghost-btn small" data-tip="${x.model ? "A 3D model (.glb) from your Mac" : `A picture from your Mac${(x.rig || []).length ? ": an SVG with the same part names keeps its movements, a photo stands still" : ""}`}">⬆ Upload<input type="file" class="vr-file" accept="${x.model ? ".glb,.gltf" : "image/*,.svg"}" hidden></label>
          ${x.kind === "picture" && !x.model ? `<button type="button" class="ghost small vr-cut" data-tip="Without its background: the Background part">✂ No background</button>` : ""}</div></div></div>`;
}
function wireVariantsPanel(pane, x, root) {
  if (!pane) return;
  addOn("drawing-desk")?.wireDeskPanel(pane, x, (msg) => again(msg));   // 🙂, 🎭 and ↶ on the default's card; again is defined below
  const url = (vid) => `images/${x.id}/variants/${encodeURIComponent(vid)}`;
  const again = async (msg) => { await refresh(true); const nx = mediaOf("images", x.id); if (!nx) return; Object.assign(x, nx); pane.innerHTML = variantsPanel(x); wireVariantsPanel(pane, x, root); const tb = $('[data-me="variants"]', root); if (tb) tb.innerHTML = sideTab("duplicate", "Variants", (x.variants || []).length ? x.variants.length + 1 : 0); if (msg) toast(msg); };
  const newName = () => { const n = $(".vr-newname", pane).value.trim(); if (!n) { toast("Give the new variant a name first."); $(".vr-newname", pane).focus(); } return n; };
  pane.addEventListener("change", async (e) => {
    const c = e.target.closest(".vr-card[data-v]");
    if (c && e.target.matches(".vr-desc, .vr-tags")) {   // (2026-12-03) its own description and tags
      const desc = e.target.matches(".vr-desc"), body = desc ? { description: e.target.value.trim() } : { tags: e.target.value };
      const d = await call("POST", url(c.dataset.v), body).catch(() => null);
      if (d) again(desc ? "Description saved" : "Tags saved");
      return;
    }
    if (e.target.matches(".vr-name") && c) {
      const v = variantOf(x, c.dataset.v), n = e.target.value.trim();
      if (!n || n === v?.name) { e.target.value = v?.name || ""; return; }
      const d = await call("POST", url(c.dataset.v), { name: n }).catch(() => null);
      if (d) again(`Renamed to “${n}”`); else e.target.value = v?.name || "";
    }
    if (e.target.matches(".vr-file")) {
      const f = e.target.files[0], n = $(".vr-newname", pane).value.trim() || f?.name.replace(/\.[^.]*$/, "");
      if (!f) return;
      if (x.model) { const pl = needAddOn("3d-player"); if (pl && await pl.import(f, n, { id: x.id, variant: "new" }).catch(() => null)) again(`Added the variant “${n}”`); e.target.value = ""; return; }
      const d = await upload(`images/${x.id}/variants/upload?name=${encodeURIComponent(n)}`, f).catch(() => null);
      e.target.value = "";
      if (d) again(warned(d, `Added the variant “${n}”`));
    }
  });
  pane.addEventListener("keydown", (e) => { if (e.key === "Enter" && e.target.matches("input")) { e.preventDefault(); e.target.blur(); } });   // Enter keeps the name (it doesn't close the pop-up)
  pane.addEventListener("click", async (e) => {
    const b = e.target.closest("button"), c = e.target.closest(".vr-card[data-v]");
    if (!b) return;
    if (b.matches(".vr-idea")) { $(".vr-newname", pane).value = b.textContent; return; }
    if (b.matches(".vr-cut")) return $('[data-me="cutout"]', root)?.click();
    if (b.matches(".vr-build, .vr-draw")) { const n = newName(); if (!n) return;
      if ((x.variants || []).some((v) => v.name.toLowerCase() === n.toLowerCase()) || (x.variant_name || "Default").toLowerCase() === n.toLowerCase()) return toast(`“${n}” is already a variant of “${x.name}”.`);
      MODAL.dirty = false; $("#modal").close(); return setTimeout(() => makerOf(x, { id: "new", name: n })?.open(), 0); }
    if (!c) return;
    const v = variantOf(x, c.dataset.v);
    if (b.matches(".vr-def")) { const d = await call("POST", `${url(c.dataset.v)}/default`).catch(() => null); if (d) again(warned(d, `“${v.name}” is the default now`)); }
    if (b.matches(".vr-del")) { if (!confirm(`Delete the variant “${v.name}” of “${x.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it. Scenes and cards that show it show the default instead.`)) return;
      const d = await call("DELETE", url(c.dataset.v)).catch(() => null); if (d) again(`Deleted “${v.name}”`); }
    if (b.matches(".vr-edit")) { const mk = makerOf(x, v); MODAL.dirty = false; $("#modal").close(); return setTimeout(() => mk?.open(), 0); }
    if (b.matches(".vr-moves")) { const tb = $('[data-me="moves"]', root); MV_FOR[x.id] = v.id; if (tb) { const mp = $(".me-pane[data-mp=moves]", root); if (mp && !$(`.mv-forsel option[value="${CSS.escape(v.id)}"]`, mp)) { mp.innerHTML = movesForPanel(x); wireMovesFor(mp, x); }   /* added in this window */ tb.click(); const sel = $(".mv-forsel", root); if (sel) { sel.value = v.id; sel.dispatchEvent(new Event("change")); } } }
  });
}
// Movements for the picture (every variant plays them) or for one variant of its own (only when it needs it, 2026-12-03)
const MV_FOR = {};
function movesForPanel(x) {
  if (x.model && !addOn("3d-player")) return `<div class="muted" style="font-size:var(--size-note);margin:8px 0">The 3D player (an add-on) isn't installed. ${ADDON_ASK}</div>`;
  const vs = (x.variants || []).filter((v) => (v.rig || []).length || v.model);   // (a photo has no parts to move)
  if (!vs.length) return movesPanel(x);
  const cur = MV_FOR[x.id] || "";
  return `<div class="row mv-for" style="gap:8px;margin:6px 0" data-nodirty><label style="margin:0">For</label><select class="mv-forsel" style="width:auto">
      <option value="">Every variant (the picture's movements)</option>${vs.map((v) => `<option value="${esc(v.id)}" ${v.id === cur ? "selected" : ""}>“${esc(v.name)}” only${v.moves ? " (its own)" : " (plays the picture's)"}</option>`).join("")}</select>${help("A variant plays the picture's movements, so you set them once. Give one its own only when it needs them (armour that's stiffer, a lamp that flickers when lit): saved here, they're that variant's alone. ↺ Use the picture's movements gives that up.")}</div>
    <div class="mv-host">${movesPanel(movesTarget(x, cur))}</div>`;
}
function movesTarget(x, vid) {
  const v = vid ? (x.variants || []).find((y) => y.id === vid) : null;
  return v ? { ...x, id: `${x.id}~${v.id}`, name: `${x.name} – ${v.name}`, rig: v.rig || (v.model || x.model ? x.rig : []), url: v.url, moves: v.moves || x.moves, model: v.model || x.model, model_meta: v.model_meta || x.model_meta, _variant: v } : x;
}
function wireMovesFor(pane, x) {
  if (!pane || (x.model && !addOn("3d-player"))) return;
  const wire = () => {
    const vid = $(".mv-forsel", pane)?.value || "", t = movesTarget(x, vid);
    if (!t._variant) return wireMovesPanel(pane, x);
    if (!t._variant.moves) $(".mv-host", pane).insertAdjacentHTML("afterbegin", `<div class="muted" style="font-size:var(--size-small);margin-bottom:6px">“${esc(t._variant.name)}” plays the picture's movements. Change them here only if it needs its own: Save movements keeps them for it alone.</div>`);
    wireMovesPanel(pane, t, { resetLabel: "↺ Use the picture's movements", save: (mv) => call("POST", `images/${x.id}/variants/${t._variant.id}`, { moves: (mv.custom || []).length || Object.keys(mv.moves || {}).length || mv.pose ? mv : null }).then(async (d) => { await refresh(true); return d; }) });
  };
  $(".mv-forsel", pane)?.addEventListener("change", (e) => { MV_FOR[x.id] = e.target.value; $(".mv-stage", pane)?._stop?.(); $(".mv-host", pane).innerHTML = movesPanel(movesTarget(x, e.target.value)); wire(); });
  wire();
}

// (2026-12-03) the drawing desk is an add-on: which pictures it can open stays here (Edit image's tabs, variants)
const deskable = (x) => x?.kind === "svg" && /^media\/images\/library\/.+\.svg$/i.test(x.file || "") && !x.lottie;
