// ------------------------------------------------------------ ✎ Edit: one pop-up for a picture, a sound or a video
// Catalog → Images, Audios and Videos: each card has one ✎ Edit button. Its pop-up has tabs along the top: Details
// (name, description, source, aliases, tags; for audio its kind and note; licence and credit; Delete), Remove background
// (pictures) and Accuracy score. Where something came from is in its source tags (2026-12-17: several, picked or
// added, in general names), not its own tags; aliases are other names to find it
// by (a search it was saved from adds one by itself).
const MEDIA_KINDS = { images: ["picture", () => S.images || []], audio: ["sound", () => S.audio || []], videos: ["video", () => S.videos || []] };
const mediaOf = (kind, id) => MEDIA_KINDS[kind][1]().find((x) => x.id === id);
const SOURCE_NAMES = { commons: "Wikimedia Commons", openverse: "Openverse", lottiefiles: "LottieFiles", upload: "Uploaded", code: "SVG code", thumbnail: "Kept thumbnail", "background removal": "Background removal", "3d characters": "3D characters builder", "3d model": "Imported 3D model", "voice studio": "Voice studio" };
const sourceName = (x) => SOURCE_NAMES[x.source] || x.source || "";
const mediaText = (x) => [x.name, x.description, ...(x.aliases || []), sourceName(x), ...srcTagsOf(x), x.credit, x.creator, ...(x.tags || [])].filter(Boolean).join(" ");   // what a search looks through
// The tab Edit opens on, per kind, so a second Edit opens where you were.
const ME_TAB = {};
function mediaEdit(kind, id, tab) {
  const x = mediaOf(kind, id);
  if (!x) return;
  const what = MEDIA_KINDS[kind][0], img = kind === "images";
  const canCut = img && !x.parent && x.kind === "picture", canDraw = img && deskable(x), canVar = img && x.kind !== "lottie";
  const tabs = [["details", "Details"], ...(canVar ? [["variants", `Variants${(x.variants || []).length ? ` (${x.variants.length + 1})` : ""}`]] : []), ...(img && ((x.rig || []).length || x.model) ? [["moves", "Movements"]] : []), ...(canCut ? [["cutout", "Remove background"]] : []), ["score", "Accuracy score"]];
  let on = tab || ME_TAB[kind] || "details";
  if (!tabs.some(([k]) => k === on)) on = "details";
  const pic = img ? `<img class="me-pic ${x.kind === "svg" ? "is-svg" : ""}" src="/${esc(x.url)}" alt="">` : kind === "videos" && x.poster_url ? `<img class="me-pic" src="${esc(vidPoster(x))}" alt="">` : "";
  const info = [kind === "audio" ? `${audKind(x)[0]} ${audKind(x)[1]} · ${secs(x.duration)} s` : "", kind === "videos" ? `${secs(x.duration)} s · ${vqName(x.quality)} · ${fmtBytes(x.size)}` : "",
    x.license ? `Licence: ${esc(x.license_name || String(x.license).toUpperCase())}` : "", x.parent ? `No background, cut from “${esc(mediaOf("images", x.parent)?.name || "its picture")}”` : ""].filter(Boolean);
  modal(`<div class="me-head">${pic}<div><h2 style="margin:0">${esc(x.name)}</h2><div class="muted" style="font-size:12px">${info.join(" · ") || esc(what)}</div></div></div>
    ${tabBar(tabs, on, { attr: "me", cls: "imp-tabs", label: "Edit" })}
    <div class="me-pane" data-mp="details" ${on === "details" ? "" : "hidden"}>${img ? imgWarnBox(x) : ""}
      <label>Name</label><input name="name" maxlength="80" required value="${esc(x.name)}">
      <label>Description <span class="muted" style="font-weight:400">what it shows; sent with it for an accuracy score</span></label><textarea name="description" rows="3" maxlength="2000" placeholder="e.g. A red horseshoe magnet with N and S on its ends, drawn in a bold glossy style">${esc(x.description || "")}</textarea>
      <div class="me-two"><div><label>Source tags <span class="muted" style="font-weight:400">where it came from; pick or add, several are fine</span></label>${tagEditor("sources", srcTagsOf(x).join(", "), { known: "sources", max: 40, placeholder: "Add a source, then Enter…", label: "Add a source tag" })}${x.landing ? `<a href="${safeHref(x.landing)}" target="_blank" rel="noopener" class="small">Its page ↗</a>` : ""}</div>
        ${kind === "audio" ? `<div><label>Kind</label><select name="kind">${[["music", "🎵 Music"], ["effect", "🔊 Sound effect"], ["voice", "🎙 Voiceover"]].map(([k, l]) => `<option value="${k}" ${(x.kind || "music") === k ? "selected" : ""}>${l}</option>`).join("")}</select></div>` : ""}</div>
      <label>Aliases <span class="muted" style="font-weight:400">other names to find it by, one per line (what it was searched as is added by itself)</span></label><textarea name="aliases" rows="2" placeholder="e.g. horseshoe magnet">${esc((x.aliases || []).join("\n"))}</textarea>
      <label>Tags</label>${tagEditor("tags", (x.tags || []).join(", "))}
      ${img ? `<label>Drawn looking ${help("Which way the picture itself looks (its face, its front). A scene's faces left or right then means what it says: one drawn looking left is mirrored to look right. Not said: right.")}</label><select name="drawn_facing" style="width:auto"><option value="" ${!x.drawn_facing ? "selected" : ""}>Not said (right)</option><option value="right" ${x.drawn_facing === "right" ? "selected" : ""}>Right</option><option value="left" ${x.drawn_facing === "left" ? "selected" : ""}>Left</option></select>` : ""}
      ${x.model && addOn("3d-player")?.previewField ? `<div style="margin-top:10px">${addOn("3d-player").previewField(x)}</div>` : ""}
      ${(x.model && x.character_spec) || (x.model && addOn("3d-player")) || deskable(x) ? `<div class="row" style="gap:6px;margin-top:10px;flex-wrap:wrap">${x.model && x.character_spec ? `<button type="button" class="small me-edit3d" data-tip="Change this 3D character (body, face, clothes, pieces, ornaments) in the Pixel Studios 3D character maker">🧍 Edit character</button>` : ""}${deskable(x) ? `<button type="button" class="small me-desk" data-tip="Change this drawing on the drawing desk">🎨 Edit drawing</button>` : ""}${x.model && addOn("3d-player") ? `<button type="button" class="ghost small me-view3d" data-id="${esc(x.id)}" data-tip="The side this 3D model is seen from, and whether it turns">🧊 View angle</button>` : ""}</div>` : ""}
      <label class="check" style="margin-top:10px" data-tip="Hidden: left out of lists and pickers (Show hidden shows it). What already uses it keeps it."><input type="checkbox" name="hidden" ${x.hidden ? "checked" : ""}> Hidden${x.parent ? ` <span class="muted" style="font-weight:400">(a copy without its background: picked through “${esc(mediaOf("images", x.parent)?.name || "its picture")}”)</span>` : ""}</label>
      ${kind === "audio" ? `<label>Trigger words ${help("For a sound effect: words that, said in a scene (English or Hindi, in either script), make it a Suggested sound at that word in the scene's Sound effects. One per line, or separated by commas. Left empty, it uses the built-in words for what its name, aliases and tags say.")}</label><textarea name="triggers" rows="2" placeholder="${esc((x.built_in_triggers || []).length ? `Built-in: ${x.built_in_triggers.slice(0, 12).join(", ")}${x.built_in_triggers.length > 12 ? "…" : ""}` : "e.g. conch\nशंख\nshankh")}">${esc((x.triggers || []).join("\n"))}</textarea>` : ""}
      ${kind === "audio" ? `<label>Note</label><input name="note" maxlength="200" value="${esc(x.note || "")}" placeholder="e.g. licence: Pixabay, no credit needed">` : ""}
      ${x.credit ? `<label>Credit line</label><div class="row" style="gap:8px;align-items:flex-start"><div class="muted grow" style="font-size:12px">${esc(x.credit)}</div><button type="button" class="ghost small me-credit">Copy</button></div>` : ""}
      <div class="row between" style="margin-top:16px"><button type="button" class="ghost danger me-del">Delete</button><span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" data-save>Save</button></span></div>
    </div>
    ${canVar ? `<div class="me-pane" data-mp="variants" ${on === "variants" ? "" : "hidden"}>${variantsPanel(x)}</div>` : ""}
    ${img && ((x.rig || []).length || x.model) ? `<div class="me-pane" data-mp="moves" ${on === "moves" ? "" : "hidden"}>${movesForPanel(x)}</div>` : ""}
    ${canCut ? `<div class="me-pane" data-mp="cutout" ${on === "cutout" ? "" : "hidden"}>${cutoutPanel(x)}</div>` : ""}
    <div class="me-pane" data-mp="score" ${on === "score" ? "" : "hidden"}>${scorePanel(kind, x)}</div>`,
  async (fd) => {
    const body = { name: String(fd.get("name") || "").trim() || x.name, description: String(fd.get("description") || ""), sources: String(fd.get("sources") || ""),
      aliases: String(fd.get("aliases") || "").split("\n").map((t) => t.trim()).filter(Boolean), tags: String(fd.get("tags") || ""), hidden: fd.get("hidden") === "on",
      ...(kind === "audio" ? { kind: String(fd.get("kind")), note: String(fd.get("note") || ""), triggers: String(fd.get("triggers") || "").split(/[\n,]/).map((t) => t.trim()).filter(Boolean) } : {}), ...(img ? { drawn_facing: String(fd.get("drawn_facing") || "") } : {}) };
    const was = { ...(img ? { drawn_facing: x.drawn_facing || "" } : {}), name: x.name, description: x.description || "", sources: srcTagsOf(x), aliases: x.aliases || [], tags: x.tags || [], hidden: !!x.hidden, ...(kind === "audio" ? { kind: x.kind || "music", note: x.note || "", triggers: x.triggers || [] } : {}) };
    return editStep(`Changed the ${what} “${x.name}”`, `${kind}/${id}`, body, was, location.pathname, false).then(() => preview?.save(x.id)).then(() => true).catch(() => false);
  }, { cls: "wide" });
  const root = $("#modal-body"), m = $("#modal");
  wireTagEditors(root);
  const preview = x.model ? addOn("3d-player")?.previewWire?.(root, { x }) : null;   // (2026-12-26) a 3D thing's own picture for its card
  wireTabBar(root, "me", (k) => { on = ME_TAB[kind] = k; }, { panes: [".me-pane", "data-mp"] });
  if ($(".mv-box, .p3mv", root)) wireMovesFor($(".me-pane[data-mp=moves]", root), x);
  if (canVar) wireVariantsPanel($(".me-pane[data-mp=variants]", root), x, root);
  $(".me-credit", root)?.addEventListener("click", () => copyToast(x.credit, "Credit copied"));
  // (2026-12-12, owner) 3D characters get an Edit like drawings: both open their maker from the Details tab. The maker
  // takes the place of this pop-up, so changes not saved here are asked about first, not dropped without a word
  const leave = () => !MODAL.dirty || confirm("Your changes here aren't saved. Open the maker and leave them?");
  $(".me-edit3d", root)?.addEventListener("click", () => { const mk = needAddOn("3d-characters"); if (!mk || !leave()) return; MODAL.dirty = false; m.close(); setTimeout(() => mk.build({ image: x }), 0); });
  $(".me-desk", root)?.addEventListener("click", () => { const desk = needAddOn("drawing-desk"); if (!desk || !leave()) return; MODAL.dirty = false; m.close(); setTimeout(() => desk.drawBoard(deskModeOf(x), { edit: x }), 0); });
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
// (an outfit, lamp on/off, day/night, without its background), each a file of its own. ★ makes another the default; a
// rigged picture's variants keep its parts, so its movements work on every one (a variant may have its own: Movements).
const VARIANT_IDEAS = { character: ["Royal outfit", "Battle armour", "Disguise", "Young", "Old", "Hurt", "Wet"], thing: ["On", "Off", "Lit", "Broken", "Decorated", "Open", "Closed"],
  place: ["Day", "Night", "Rain", "Snow", "Ruined", "Festive", "Dawn"] };
const variantKind = (x) => x?.character_spec ? "character" : deskModeOf(x) === "scene" ? "place" : deskModeOf(x) === "character" ? "character" : "thing";
function variantsPanel(x) {
  const all = variantsOf(x).length ? variantsOf(x) : [variantOf(x, x.variant_id || "default")], ideas = VARIANT_IDEAS[variantKind(x)].filter((n) => !all.some((v) => v.name.toLowerCase() === n.toLowerCase()));
  const card = (v) => { const own = (x.variants || []).find((y) => y.id === v.id) || {}, miss = own.missing || [];
    return `<div class="vr-card ${v.default ? "on" : ""}" data-v="${esc(v.id)}"><div class="vr-pic"><img src="${esc(v.url)}" alt="" loading="lazy"></div>
      <input class="vr-name" maxlength="40" value="${esc(v.name)}" aria-label="Its name" data-tip="Its name: what scenes, cards and scripts call it">
      <textarea class="vr-desc" rows="2" maxlength="1000" aria-label="What's different about it" placeholder="What's different: e.g. gold crown, red cape" data-tip="Its description: what's different about this version (agents read it to pick one)">${esc(v.description || "")}</textarea>
      <input class="vr-tags" maxlength="200" value="${esc((v.tags || []).join(", "))}" aria-label="Its tags" placeholder="Tags: e.g. night, armour" data-tip="Its own tags, comma separated (agents can find a variant by them)">
      <div class="vr-badges">${v.default ? `<span class="badge ready">★ Default</span>` : ""}${own.cutout_by ? `<span class="badge">✂ no background</span>` : ""}${own.moves ? `<span class="badge">🎞 its own movements</span>` : ""}${miss.length ? `<span class="badge error" data-tip="The default has parts this one lacks: ${esc(miss.join(", "))}. Add them on the desk so its movements work.">⚠ lacks ${miss.length} part${miss.length > 1 ? "s" : ""}</span>` : ""}</div>
      <div class="row vr-acts" style="gap:4px">${v.default ? "" : `<button type="button" class="ghost small vr-def" data-tip="Make this the default: how “${esc(x.name)}” is shown unless a card or scene picks another">★</button>`}
        ${/\.svg$/i.test(v.url) && deskable(x) ? `<button type="button" class="ghost small vr-desk" data-tip="Change this drawing on the drawing desk">🎨</button>${v.default ? addOn("drawing-desk")?.deskTools(x) || "" : ""}` : ""}
        ${x.model && (v.default ? x.character_spec : own.character_spec) ? `<button type="button" class="ghost small vr-3d" data-tip="Open it in the Pixel Studios 3D character maker">🧍</button>` : ""}
        ${((x.rig || []).length || x.model) && !v.default ? `<button type="button" class="ghost small vr-moves" data-tip="Its movements (it plays the picture's unless it needs its own)">🎞</button>` : ""}
        ${v.default ? "" : `<button type="button" class="ghost small danger vr-del" data-tip="Delete this variant (to Recently deleted)">🗑</button>`}</div></div>`; };
  return `<div class="muted" style="font-size:13px;margin:8px 0">Versions of “${esc(x.name)}”: ${variantKind(x) === "character" ? "an outfit, armour, a disguise, younger or older" : variantKind(x) === "place" ? "day or night, rain, ruined" : "on or off, broken, decorated"}. The ★ default is how it's shown; a card or a scene can show another, or change to one at a moment (a scene's Images → 🎭 Variant). ${(x.rig || []).length ? "It's rigged: each variant is an SVG with at least its parts, so its movements work on all of them." : ""} ${help("Scripts and agents name a variant by its name: a card's \"variant\" and a scene's images.variants (see the video format).")}</div>
    <div class="vr-grid" data-nodirty>${all.map(card).join("")}
      <div class="vr-card vr-new"><b>＋ New variant</b><input class="vr-newname" maxlength="40" placeholder="Its name, e.g. ${esc(ideas[0] || "Night")}" aria-label="The new variant's name">
        ${ideas.length ? `<div class="vr-ideas">${ideas.slice(0, 5).map((n) => `<button type="button" class="tog small vr-idea">${esc(n)}</button>`).join("")}</div>` : ""}
        <div class="row" style="gap:4px;flex-wrap:wrap">${x.model && x.character_spec ? `<button type="button" class="small vr-build" data-tip="Starts as a copy of the default in the Pixel Studios 3D character maker: change the clothes, the hair, the age…">🧍 Build it</button>` : ""}${deskable(x) ? `<button type="button" class="small vr-draw" data-tip="Starts as a copy of the default on the drawing desk: change the outfit, the colours, turn the lamp off…">🎨 Draw it</button>` : ""}
          <label class="ghost-btn small" data-tip="${x.model ? "A 3D model (.glb) from your Mac" : `A picture from your Mac${(x.rig || []).length ? " (an SVG with the same parts)" : ""}`}">⬆ Upload<input type="file" class="vr-file" accept="${x.model ? ".glb,.gltf" : (x.rig || []).length ? ".svg,image/svg+xml" : "image/*,.svg"}" hidden></label>
          ${x.kind === "picture" && !x.model ? `<button type="button" class="ghost small vr-cut" data-tip="Without its background: the Remove background tab">✂ No background</button>` : ""}</div></div></div>`;
}
function wireVariantsPanel(pane, x, root) {
  if (!pane) return;
  addOn("drawing-desk")?.wireDeskPanel(pane, x, (msg) => again(msg));   // 🙂, 🎭 and ↶ on the default's card; again is defined below
  const url = (vid) => `images/${x.id}/variants/${encodeURIComponent(vid)}`;
  const again = async (msg) => { await refresh(true); const nx = mediaOf("images", x.id); if (!nx) return; Object.assign(x, nx); pane.innerHTML = variantsPanel(x); wireVariantsPanel(pane, x, root); const tb = $('[data-me="variants"]', root); if (tb) tb.textContent = `Variants${(x.variants || []).length ? ` (${x.variants.length + 1})` : ""}`; if (msg) toast(msg); };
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
      if (d) again(`Added the variant “${n}”`);
    }
  });
  pane.addEventListener("keydown", (e) => { if (e.key === "Enter" && e.target.matches("input")) { e.preventDefault(); e.target.blur(); } });   // Enter keeps the name (it doesn't close the pop-up)
  pane.addEventListener("click", async (e) => {
    const b = e.target.closest("button"), c = e.target.closest(".vr-card[data-v]");
    if (!b) return;
    if (b.matches(".vr-idea")) { $(".vr-newname", pane).value = b.textContent; return; }
    if (b.matches(".vr-cut")) return $('[data-me="cutout"]', root)?.click();
    if (b.matches(".vr-build")) { const n = newName(); if (!n) return;
      if ((x.variants || []).some((v) => v.name.toLowerCase() === n.toLowerCase()) || (x.variant_name || "Default").toLowerCase() === n.toLowerCase()) return toast(`“${n}” is already a variant of “${x.name}”.`);
      const mk = needAddOn("3d-characters"); if (!mk) return; MODAL.dirty = false; $("#modal").close(); return setTimeout(() => mk.build({ image: x, variant: { id: "new", name: n } }), 0); }
    if (b.matches(".vr-draw")) { const n = newName(); if (!n) return;
      if ((x.variants || []).some((v) => v.name.toLowerCase() === n.toLowerCase()) || (x.variant_name || "Default").toLowerCase() === n.toLowerCase()) return toast(`“${n}” is already a variant of “${x.name}”.`);
      const desk = needAddOn("drawing-desk"); if (!desk) return;
      MODAL.dirty = false; $("#modal").close(); return setTimeout(() => desk.drawBoard(deskModeOf(x), { edit: { ...x, name: n }, variant: { image: x.id, id: "", name: n, of: x.name } }), 0); }
    if (!c) return;
    const v = variantOf(x, c.dataset.v);
    if (b.matches(".vr-def")) { const d = await call("POST", `${url(c.dataset.v)}/default`).catch(() => null); if (d) again(`“${v.name}” is the default now`); }
    if (b.matches(".vr-del")) { if (!confirm(`Delete the variant “${v.name}” of “${x.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it. Scenes and cards that show it show the default instead.`)) return;
      const d = await call("DELETE", url(c.dataset.v)).catch(() => null); if (d) again(`Deleted “${v.name}”`); }
    if (b.matches(".vr-3d")) { const mk = needAddOn("3d-characters"); if (!mk) return; MODAL.dirty = false; $("#modal").close(); return setTimeout(() => mk.build({ image: x, variant: v.default ? null : { id: v.id, name: v.name } }), 0); }
    if (b.matches(".vr-desk")) { const desk = needAddOn("drawing-desk"); if (!desk) return; MODAL.dirty = false; $("#modal").close();
      setTimeout(() => desk.drawBoard(deskModeOf(x), v.default ? { edit: x } : { edit: { ...x, url: v.url.replace(/^\//, ""), name: v.name, moves: v.moves }, variant: { image: x.id, id: v.id, name: v.name, of: x.name } }), 0); }
    if (b.matches(".vr-moves")) { const tb = $('[data-me="moves"]', root); MV_FOR[x.id] = v.id; if (tb) { tb.click(); const sel = $(".mv-forsel", root); if (sel) { sel.value = v.id; sel.dispatchEvent(new Event("change")); } } }
  });
}
// Movements for the picture (every variant plays them) or for one variant of its own (only when it needs it, 2026-12-03)
const MV_FOR = {};
function movesForPanel(x) {
  if (x.model && !addOn("3d-player")) return `<div class="muted" style="font-size:13px;margin:8px 0">The 3D player (an add-on) isn't installed. ${ADDON_ASK}</div>`;
  const vs = x.variants || [];
  if (!vs.length) return movesPanel(x);
  const cur = MV_FOR[x.id] || "";
  return `<div class="row mv-for" style="gap:8px;margin:6px 0" data-nodirty><label style="margin:0">For</label><select class="mv-forsel" style="width:auto">
      <option value="">Every variant (the picture's movements)</option>${vs.map((v) => `<option value="${esc(v.id)}" ${v.id === cur ? "selected" : ""}>“${esc(v.name)}” only${v.moves ? " (its own)" : " (plays the picture's)"}</option>`).join("")}</select>${help("A variant plays the picture's movements, so you set them once. Give one its own only when it needs them (armour that's stiffer, a lamp that flickers when lit): saved here, they're that variant's alone. ↺ Use the picture's movements gives that up.")}</div>
    <div class="mv-host">${movesPanel(movesTarget(x, cur))}</div>`;
}
function movesTarget(x, vid) {
  const v = vid ? (x.variants || []).find((y) => y.id === vid) : null;
  return v ? { ...x, id: `${x.id}~${v.id}`, name: `${x.name} – ${v.name}`, rig: v.rig || x.rig, url: v.url, moves: v.moves || x.moves, model: v.model || x.model, model_meta: v.model_meta || x.model_meta, _variant: v } : x;
}
function wireMovesFor(pane, x) {
  if (!pane || (x.model && !addOn("3d-player"))) return;
  const wire = () => {
    const vid = $(".mv-forsel", pane)?.value || "", t = movesTarget(x, vid);
    if (!t._variant) return wireMovesPanel(pane, x);
    if (!t._variant.moves) $(".mv-host", pane).insertAdjacentHTML("afterbegin", `<div class="muted" style="font-size:12px;margin-bottom:6px">“${esc(t._variant.name)}” plays the picture's movements. Change them here only if it needs its own: Save movements keeps them for it alone.</div>`);
    wireMovesPanel(pane, t, { resetLabel: "↺ Use the picture's movements", save: (mv) => call("POST", `images/${x.id}/variants/${t._variant.id}`, { moves: (mv.custom || []).length || Object.keys(mv.moves || {}).length || mv.pose ? mv : null }).then(async (d) => { await refresh(true); return d; }) });
  };
  $(".mv-forsel", pane)?.addEventListener("change", (e) => { MV_FOR[x.id] = e.target.value; $(".mv-stage", pane)?._stop?.(); $(".mv-host", pane).innerHTML = movesPanel(movesTarget(x, e.target.value)); wire(); });
  wire();
}

// (2026-12-03) the drawing desk is an add-on: which pictures it can open stays here (Edit image's tabs, variants)
const deskable = (x) => x?.kind === "svg" && /^media\/images\/library\/.+\.svg$/i.test(x.file || "") && !x.lottie;
