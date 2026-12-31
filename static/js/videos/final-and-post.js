function finalInfo(r) {
  const cp = COMPILE.rid === r.id && COMPILE.p ? compileBox(COMPILE.p) : "";
  if (cp && (BUSY_BUILD(COMPILE.p.state) || !r.final)) return cp;
  return cp + finalInfoBody(r);
}
// (2026-12-08, owner) 🎞 Post production: the film editor (an add-on) on this video; what the Final video is (the edit or the compiled one)
function postInfo(r) {
  const p = r.post;
  if (!p?.file) return "";   // (2026-12-24, owner) the 🎞 Post production button is gone: the film editor is the box under the Final video
  return `<div class="row" style="margin-top:10px;gap:8px;flex-wrap:wrap"><span class="badge">${p.use ? "✂ The edited one (post production)" : "The compiled one"}</span>
      ${p.use && r.final_compiled?.file ? `<button type="button" class="ghost small re-post-use" data-edited="0" data-tip="Make the compiled video (without the post-production edits) the Final video again; the edit is kept">↩ Use the compiled one</button>`
        : !p.use ? `<button type="button" class="ghost small re-post-use" data-edited="1" data-tip="Make the last post-production export the Final video">Use the edited one</button>` : ""}</div>
    ${p.stale ? `<div class="muted" style="font-size:var(--size-small)">${p.use ? "The edit changed since its export: export again from the film editor under the video." : "Compiled again since the edit was exported: export again from the film editor under the video to use it."}</div>` : ""}`;
}
// (2026-12-31, owner) the video's two folders, which were icons above the timeline. Compiled: its folder opens with the finished file picked
const finalFolders = (r) => `<div class="row" style="margin-top:12px;gap:6px"><button type="button" class="ghost small" id="${r.final ? "reveal" : "open-reel"}" data-tip="Open this video's folder in Finder">Video folder</button>
      <button type="button" class="ghost small" id="open-dl" data-tip="Open this video's downloads folder in Finder">Downloads folder</button></div>`;
function finalInfoBody(r) {
  if (!r.final) return `<div class="re-sec muted">Not built yet. Press <b>Compile</b> once your clips are ready: they join in the order on the board.${postInfo(r)}${finalFolders(r)}</div>`;
  return `<div class="re-sec"><div class="row re-final-head"><h3 class="re-h grow">Final video</h3><button type="button" class="ghost small" id="fin-sheet" data-tip="Four moments of every scene, side by side">Overview sheet</button></div>
    <div class="muted">${esc(r.final_duration)} s · ${r.final_format === "landscape" ? "1920×1080" : "1080×1920"} · ${r.post?.use && r.final === r.post.file ? `edited ${esc(fmtDate(r.final_built))}` : `built ${esc(fmtDate(r.final_built))}`}</div>
    ${postInfo(r)}
    ${noMarkNote(r)}
    ${(r.final_versions || []).length || (r.versions_missing || []).length ? `<h4 class="re-h4" style="margin-top:12px">Other versions</h4>${r.post?.use && r.final === r.post.file ? `<div class="muted" style="font-size:var(--size-small)">These are compiled: the post-production edits are only in the main Final video.</div>` : ""}
      ${(r.final_versions || []).map((v) => `<div class="row" style="margin-top:4px;gap:8px"><b>${esc(v.name)}</b><span class="badge">${esc(SHAPES[v.shape]?.[0] || (v.shape === "custom" ? "custom size" : v.shape))}</span>
        <a href="/${esc(v.file)}?b=${esc(v.built)}" target="_blank" rel="noopener">Open ↗</a>
        ${exportSpeedSel("small")}<button class="ghost small icon-only" data-export="${esc(v.id)}" data-tip="Export a copy to user-data/work/exports/ (shown in Finder), at the speed beside it" aria-label="Export">⬇</button></div>`).join("")}
      ${(r.versions_missing || []).length ? `<div class="muted" style="font-size:var(--size-small);margin-top:4px">Not made yet: ${esc(r.versions_missing.join(", "))}. Press <b>Rebuild</b> to make ${r.versions_missing.length === 1 ? "it" : "them"}.</div>` : ""}` : ""}
    <div class="row" style="margin-top:12px;gap:6px">${exportSpeedSel()}<button class="ghost icon-only" data-export="final" data-tip="Export a copy without posting it: saved to user-data/work/exports/ and shown in Finder, at the speed beside it" aria-label="Export a copy">⬇</button></div>
    ${finalFolders(r)}</div>`;
}
function publishInfo(r) {
  const byHand = `<div class="re-sec pub-hand"><h3 class="re-h">Posted by hand</h3>${r.posted
    ? `<div class="row" style="gap:8px;flex-wrap:wrap"><span class="badge posted">✓ Marked as posted</span><span class="muted" style="font-size:var(--size-small)">${esc(fmtDate(r.posted.at))}${r.posted.where ? ` · ${esc(r.posted.where)}` : ""}</span>${r.posted.url ? `<a href="${safeHref(r.posted.url)}" target="_blank" rel="noopener" style="font-size:var(--size-small)">View ↗</a>` : ""}
        <button type="button" class="ghost small pub-unmark">Mark as not posted</button></div>`
    : `<div class="row" style="gap:8px;flex-wrap:wrap"><span class="muted" style="font-size:var(--size-small)">Posted it yourself (another app, account or site)? Mark it, so lists and filters count it as posted.</span><button type="button" class="ghost small pub-mark">Mark as posted…</button></div>`}</div>`;
  if (!r.final) return `<div class="re-sec muted">${pubThere() ? "Build the video first; then it can be posted from the dashboards." : NO_PUBLISH}</div>${byHand}`;
  return `${byHand}<div class="re-sec"><h3 class="re-h">Publish</h3>${noMarkNote(r)}${pubThere() ? "" : noPublish()}${PLATFORMS().map((pl) =>
    platformPage(pl) ? publishing().videoRows(r, pl) : pubThere(pl) ? "" : recordRows(r, pl)).join("")}</div>`;
}
// A video's row for one account: what's recorded there, and marking it by hand (no add-on needed). extra: the add-on's
// buttons; note: a line under it.
function postRow(r, pl, acc, x, extra = "", note = "") {
  return `<div class="row" style="margin-top:6px">${platformIcon(pl, 16)} <b>${esc(accLabel(pl, acc))}</b>${stateBadge(x.state)}
      ${extra}
      ${x.state === "posted" ? `<button class="ghost small" data-mark="0" data-pl="${pl}" data-acc="${esc(acc)}" data-tip="${x.manual ? "It was marked by hand" : "Only if it's gone from there"}">Mark as not posted</button>` : ["uploading", "scheduled"].includes(x.state) ? "" : `<button class="ghost small" data-mark="1" data-pl="${pl}" data-acc="${esc(acc)}" data-tip="Posted it there yourself? Mark it as posted">Mark as posted</button>`}
      ${x.permalink || x.url ? `<a href="${safeHref(x.permalink || x.url)}" target="_blank" rel="noopener" style="font-size:var(--size-small)">View ↗</a>` : ""}</div>
      ${note}`;
}
// A platform whose add-on isn't there: its accounts here as recorded, with why one failed.
function recordRows(r, pl) {
  return `<div class="row" style="margin-top:6px">${platformIcon(pl, 16)} <b>${PLAT[pl].name}</b>${pubThere() ? ` <span class="muted" style="font-size:var(--size-small)">${NO_PUBLISH}</span>` : ""}</div>`
    + recsOf(r, pl).map(([acc, x]) => postRow(r, pl, acc, x, "", x.error && x.state !== "posted" ? `<div class="err" style="font-size:var(--size-small)">${esc(x.error)}</div>` : "")).join("");
}
// A video's or project's images (characters, places and things): a picture each (uploaded, or made on an image site), a name and notes.
// A project keeps common ones (its page → Images); every video shows those (to tick on its clips) and has its own.
const storyPic = (x) => x.file ? "/" + x.file : x.image ? "/user-data/" + x.image : "";
const storyIcon = (x) => x.kind === "place" ? "📍" : x.kind === "thing" ? "◆" : "👤";
// Image cards and video cards are drawn and wired by one panel (cardsPanel / wireCards); CARD_KINDS says how each
// differs: its classes (p: the prefix of its parts), texts, picture, extra fields and buttons, and how it's removed.
const CARD_KINDS = {
  images: { p: "sc", sec: "story-ed", attr: "story", cls: "story-card", add: "sa", notesRows: 3, notesHint: "What it looks like, to keep it the same", undoBlank: false,
    title: (o) => o.project ? "Common to every video in this project" : "Characters, places &amp; things",
    help: (o) => o.project
      ? "Characters, places and things used in many videos of this project. Every video here can tick them on its clips, next to its own. Give each a picture and a short description of how it looks; 🎨 makes the picture on an image website."
      : "Keep how they look the same in every clip: give each a picture and a short description (hair, clothes, colours, the look of a place). Pick them on a clip (its ✎ template pop-up → Staging → Element-wise → Picture, and Backdrop → Background for a place; a clip made at a site: its Images and BG tabs) and their descriptions go into its prompt. 🎨 makes the picture on an image website from Connections: the prompt is copied, the site opens, and the next picture you download from it is used.",
    chip: (x) => `<span class="story-chip" data-tip="${esc(x.notes || x.name)}">${storyPic(x) ? `<img src="${esc(storyPic(x))}" alt="">` : storyIcon(x)} ${esc(x.name)}</span>`,
    pic: (x) => x.waiting ? `<span class="sc-wait">⏳ waiting for ${esc(siteOf(x.waiting.site)?.name || "the site")}<button type="button" class="ghost small sc-cancel">Stop</button></span>`
      : storyPic(x) ? `<img src="${esc(storyPic(x))}" alt="">` : `<span class="sc-none">${storyIcon(x)}${x.gen ? "<small>✨ generated at Compile</small>" : ""}</span>`,
    name: (x, nameIn) => `<div class="row" style="gap:4px">${nameIn}<select class="sc-kind" aria-label="Kind">${["character", "place", "thing"].map((k) => `<option ${k === x.kind ? "selected" : ""}>${k}</option>`).join("")}</select></div>`,
    buttons: (x) => `${(() => { const im = x.library && mediaOf("images", x.library), vs = variantsOf(im); return vs.length ? `<select class="sc-var" aria-label="Its variant" data-tip="Which version of “${esc(im.name)}” this card shows (every scene, unless a scene picks another)">${vs.map((v) => `<option value="${esc(v.id)}" ${(x.variant || im.variant_id || "default") === v.id ? "selected" : ""}>🎭 ${esc(v.name)}</option>`).join("")}</select>` : ""; })()}
        <label class="ghost-btn small icon-only" data-tip="Upload its picture from your Mac" aria-label="Upload">📁<input type="file" class="sc-file" accept="image/*,.heic,.svg" hidden></label>
        ${(S.images || []).length ? `<button type="button" class="ghost small icon-only sc-from" data-tip="Choose one of your images (ones tagged “${esc(x.kind)}” first). A rigged SVG character talks, blinks and moves." aria-label="Choose one of your images">🖼</button>` : ""}
        ${pageSites("images").length ? `<button type="button" class="ghost small icon-only sc-make" data-tip="Make its picture on an image website: its description is copied and the site opens" aria-label="Make on an image website">🎨</button>` : ""}
        <button type="button" class="ghost small icon-only sc-gen ${x.gen ? "on" : ""}" data-tip="${x.gen ? `Generated from “${esc(short(x.gen.prompt, 60))}”: change it or generate now` : "Generate its picture from a prompt (searched or made, scored, its background removed): Compile makes it when it has none"}" aria-label="Generate">✨</button>`,
    delTip: "Remove it",
    addCard: `<div class="story-card story-add"><select class="sa-kind"><option value="character">👤 Character</option><option value="place">📍 Place</option><option value="thing">◆ Thing</option></select>
        <input class="sa-name" maxlength="60" placeholder="Name"><button type="button" class="small sa-go">Add</button>
        <button type="button" class="ghost small sa-cat" data-tip="Pick one of your Catalog → Images: the card gets its name, description and picture, so you needn't describe it again">Add from catalog</button></div>`,
    added: (box, name, whose) => [`Added “${name}” to the images of ${whose}`, { kind: $(".sa-kind", box).value, name, notes: "" }],
    renamed: (x, whose) => `Renamed “${x.name}” in the images of ${whose}`,
    // an image card moves to Recently deleted (the server keeps it there)
    remove: (x, path) => confirm(`Remove “${x.name}” from these images? It and its picture move to Recently deleted (⚙ ▾), where you can restore them; scenes that name it stop naming it.`) && call("DELETE", `${path}/${x.id}`).then(() => toast("Moved to Recently deleted")).catch(() => {}),
    wire: (card, x, path, save) => wireImageCard(card, x, path, save) },
  videos: { p: "vc", sec: "vcards", attr: "vcard", cls: "story-card vcard", add: "va", notesRows: 2, notesHint: "What it shows", undoBlank: true,
    title: (o) => o.project ? "Videos for every video in this project" : "Videos",
    help: () => "Videos its scenes can play behind them (a scene's background → Video names a card: its template pop-up → Backdrop → Background). Each card has a name and a description, and its video: one from Catalog → Videos (🎬), or generated from a prompt (✨: a search such as Wikimedia Commons videos, kept small and short). A scene can name a card before it has its video: Compile generates it first.",
    chip: (x) => `<span class="story-chip">🎞 ${esc(x.name)}${vidOf(x.video) ? "" : " (no video yet)"}</span>`,
    pic: (x) => { const v = vidOf(x.video); return v && vidPoster(v) ? `<img src="${esc(vidPoster(v))}" alt="">` : `<span class="sc-none">🎞<small>${x.gen ? "✨ generated at Compile" : "no video yet"}</small></span>`; },
    name: (x, nameIn) => nameIn,
    buttons: () => `<button type="button" class="ghost small icon-only vc-pick" data-tip="Link one of your videos (Catalog → Videos)" aria-label="Link a video">🎬</button>
        <button type="button" class="ghost small icon-only vc-gen" data-tip="Generate its video from a prompt" aria-label="Generate">✨</button>`,
    delTip: "Remove the card (its video stays in the Catalog)",
    addCard: `<div class="story-card story-add"><input class="va-name" maxlength="60" placeholder="Name, e.g. Clouds over the sea"><button type="button" class="small va-go">Add</button>
        <button type="button" class="ghost small va-cat" data-tip="Pick one of your Catalog → Videos: the card gets its name, description and video, so you needn't describe it again">Add from catalog</button>
        <span class="muted" style="font-size:var(--size-tiny)">or 🎬 link a video, or ✨ generate one, after adding</span></div>`,
    added: (box, name, whose) => [`Added the video card “${name}” to ${whose}`, { name }],
    renamed: (x) => `Renamed the video card “${x.name}”`,
    // a video card is taken off at once, and Undo puts it back
    // (code review 2026-12-08 #9) undo restores the Recently deleted item the remove made: the same card, back in the scenes that showed it
    remove: (x, path) => { let bin = null; return confirm(`Remove the card “${x.name}”? Its video stays in Catalog → Videos; scenes that name it lose their background video.`) && act(`Removed the video card “${x.name}”`,
      async () => { const d = await call("DELETE", `${path}/${x.id}`); bin = d?.bin || null; return d; },
      async () => { if (!bin) throw new Error("it isn't in Recently deleted any more"); const d = await call("POST", "bin/restore", { ids: [bin] }); if (d.failed?.length) throw new Error(d.failed[0].error); }).catch(() => {}); },
    wire: (card, x, path, save) => {
      $(".vc-pick", card).onclick = async () => {
        const v = await pickVideo(`A video for “${x.name}”`, x.video || "");
        if (v != null && v !== (x.video || "")) save("video", v, `Linked a video to “${x.name}”`);
      };
      $(".vc-gen", card).onclick = () => cardGenDialog(path, x, "video");
    } },
};
// (2026-12-08, owner) ⇪ Add to project on each of a video's own cards (images, videos, BG elements): the card moves to the
// project's Components and leaves the video's; this video's scenes go on using it. When the project has one of that name,
// a pop-up asks: use the project's (this video's scenes switch to it) or keep both (the moved one becomes "Name (2)").
const toProjBtn = (rid, kind, key, name, icon = true) => `<button type="button" class="ghost small ${icon ? "icon-only " : ""}card-to-proj" data-rid="${esc(rid)}" data-kind="${kind}" data-key="${esc(String(key))}" data-name="${esc(name || "")}" data-tip="Add to project: it moves to the project's Components (every video in the project can use it) and leaves this video's. This video's scenes keep using it." aria-label="Add to project">${icon ? "⇪" : "⇪ Add to project"}</button>`;
function clashChoice(name, kind) {
  const what = { images: "an image card", videos: "a video card", elements: "a BG element" }[kind] || "a card";
  return new Promise((resolve) => {
    let got = null;
    modal(`<h2>The project already has “${esc(name)}”</h2><div class="muted" style="font-size:var(--size-note);margin-bottom:12px">The project has ${what} of the same name. What should happen to this video's one?</div>
      <div class="row" style="gap:8px;flex-wrap:wrap;justify-content:flex-end"><button type="submit" class="ghost" value="cancel">Cancel</button>
        <button type="submit" class="ghost" value="both" data-tip="Both go to the project's; this one becomes “${esc(name)} (2)”">Keep both</button>
        <button type="submit" value="use" data-tip="This video's scenes use the project's “${esc(name)}”; this video's goes to Recently deleted">Use the project's</button></div>`,
      (fd) => { got = $("#modal-body").dataset.submitter || null; }, { nodirty: true, onClose: () => resolve(got) });
  });
}
async function toProject(rid, kind, key) {
  const body = { kind, ...(kind === "elements" ? { index: Number(key) } : { id: key }) };
  const send = async (b) => { const res = await fetch(`/api/reels/${encodeURIComponent(rid)}/to-project`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b) }).catch(() => null);
    return res ? [res.status, await res.json().catch(() => ({}))] : [0, { error: "Pixel Studios didn't answer, so that wasn't done." }]; };
  let [st, d] = await send(body);
  if (st === 409 && d.clash) {
    const pick = await clashChoice(d.name, kind);
    if (pick !== "use" && pick !== "both") return;
    [st, d] = await send({ ...body, clash: pick });
  }
  if (st !== 200) return showError(d.error || `Something went wrong (error ${st}).`, { method: "POST", path: `reels/${rid}/to-project`, status: st, answer: JSON.stringify(d) });
  KEEP_OPEN.add({ images: "cmp-story", videos: "cmp-vid", elements: "cmp-els" }[kind]);
  await refresh(true);
  toast(d.used ? `This video's scenes now use the project's “${d.used}”` : `“${d.name}” is now the project's`);
}
document.addEventListener("click", (e) => { const b = e.target.closest?.(".card-to-proj"); if (b) toProject(b.dataset.rid, b.dataset.kind, b.dataset.key); });
