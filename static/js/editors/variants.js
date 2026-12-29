// ---- Variants (2026-12-03): versions of one picture (an outfit, lamp on/off, day/night, without its background).
// An image's variant by id: {id, name, url, moves (its own, else the image's), default?}, or null.
function variantOf(im, vid) {
  if (!im || !vid) return null;
  if (vid === im.variant_id || vid === "default") return { id: im.variant_id || "default", name: im.variant_name || "Default", url: "/" + im.url, moves: im.moves, default: true, description: im.variant_description || "", tags: im.variant_tags || [] };
  const v = (im.variants || []).find((x) => x.id === vid);
  return v ? { ...v, url: "/" + v.url, moves: v.moves || im.moves, own: !!v.moves } : null;
}
// (2026-12-03, owner) Which way a picture looks: faces "left" | "right" | "as drawn" (the default), from the scene's
// layer, else its cast member; a picture drawn looking left (its drawn_facing) is mirrored to face right. Nothing is
// turned by its place in the cast any more (the second character used to be).
const FACES = [["", "As drawn"], ["left", "Left"], ["right", "Right"]];
const facesMirror = (faces, drawn) => faces === "left" ? drawn !== "left" : faces === "right" && drawn === "left";
// (2026-12-03) A variant by its name (any case), or null.
const variantByName = (im, name) => variantsOf(im).find((v) => v.name.toLowerCase() === String(name || "").toLowerCase()) || null;
const VAR_STYLES = [["cut", "Cut"], ["fade", "Fade"], ["flash", "Flash"]];
// The seconds a change's moment comes at in a scene, roughly (for "which change was last"): its words, start, end.
function roughMoment(c, when, offset) {
  const words = c.voice?.words || [], d = sceneSecs(c), off = Number(offset) || 0;
  const t = when === "start" ? 0 : when === "end" ? d : when === "word:first" ? words[0]?.start : when === "word:last" ? words.at(-1)?.start : /^word:\d+$/.test(when) ? words[Number(when.slice(5))]?.start : d / 2;
  return (Number.isFinite(t) ? t : d / 2) + off;
}
// (2026-12-03, owner) Variants carry across cuts: a picture (the same card) the scene before also shows starts this
// scene as that one ended it (its last change, else what it showed, else what it carried in). "" = none.
function carriedVariant(r, c, id, depth = 0) {
  const prev = id && depth < 30 ? sceneAt(r, c, -1) : null;
  if (!prev) return "";
  const pi = prev.images || {}, key = pi.place === id ? "place" : (pi.characters || []).includes(id) ? `characters.${pi.characters.indexOf(id)}` : (pi.things || []).includes(id) ? `things.${pi.things.indexOf(id)}` : "";
  if (!key) return "";
  const im = picOf(r, id)?.image, sel = pi.variants?.[key] || {};
  const sw = [...(sel.switch || []), ...(pi.variants?.all?.switch || []).map((w) => ({ ...w, to: variantByName(im, w.to)?.id })).filter((w) => w.to)]
    .map((w) => ({ ...w, t: roughMoment(prev, w.when, w.offset) })).sort((a, b) => a.t - b.t);
  return sw.at(-1)?.to || sel.use || carriedVariant(r, prev, id, depth + 1);
}
// The moments a scene's variant changes come at, for sounds, the camera and actions to follow: [[when, label]]
function variantMoments(r, c) {
  const vs = c.images?.variants || {}, out = [];
  const slot = (key) => key === "place" ? "The place" : key.startsWith("characters.") ? `Character ${Number(key.split(".")[1]) + 1}` : `Thing ${Number(key.split(".")[1]) + 1}`;
  Object.entries(vs).forEach(([key, sel]) => (sel?.switch || []).forEach((w, k) => {
    if (key === "all") return out.push([`variant:all.${k}`, `Everything changes to “${w.to}”`]);
    const id = key === "place" ? c.images?.place : (c.images?.[key.split(".")[0]] || [])[Number(key.split(".")[1])];
    out.push([`variant:${key}.${k}`, `${slot(key)} changes to “${variantOf(picOf(r, id)?.image, w.to)?.name || "?"}”`]);
  }));
  return out;
}
// Every variant of an image, its default first ([] when it has none besides its default).
const variantsOf = (im) => im && (im.variants || []).length ? [variantOf(im, im.variant_id || "default"), ...im.variants.map((v) => variantOf(im, v.id))] : [];
// A scene's picture shown as one variant (vid; none: as its card shows it): {url, moves, tags}. A card's picture is
// a copy of its own variant (its default when it has none).
function slotPicOf(r, id, vid) {
  const p = picOf(r, id);
  if (!p) return null;
  const im = p.image, cardV = p.card?.variant || "";
  const base = { url: p.url, moves: (cardV && variantOf(im, cardV)?.moves) || im?.moves, tags: im?.tags, model: (cardV && variantOf(im, cardV)?.model) || im?.model, ...(im?.scene3d && !cardV ? { scene3d: im.scene3d } : {}) };
  if (!vid || !im || vid === cardV) return base;
  const v = variantOf(im, vid);
  if (!v || (v.default && !cardV)) return base;
  return { url: v.url, moves: v.moves, tags: im.tags, model: v.default ? im.model : v.model };
}
// A scene's background video, by a video card's id or a Catalog id: {name, video (null when the card has none yet), card?}
function vidRefOf(r, id) {   // (2026-12-01) only the video's or its project's own: a video card, or a Catalog video one of them uses
  if (!id) return null;
  const c = vcardById(r, id);
  if (c) return { name: c.name, video: vidOf(c.video) || null, card: c };
  const via = cardsOf(r).videos.find((x) => x.video === id), v = via ? vidOf(id) : null;
  return v ? { name: v.name, video: v, card: via } : null;
}
// Pick one of the video's or project's picture cards for a scene (the kind asked for first). Resolves its id, "" for
// "None", or null. "Without its background" makes the card use its picture's copy without one.
function pickCard(r, { title = "Choose a card", kind = "", noneLabel = "" } = {}) {
  const own = r.images || [], common = reelProject(r)?.images || [];
  const sorted = (xs) => [...xs.filter((x) => x.kind === kind), ...xs.filter((x) => x.kind !== kind)];
  const card = (x, from) => `<button type="button" class="ip-card pc-card" data-pc="${esc(x.id)}" data-tip="${esc(`${x.name} (${x.kind}, ${from})${x.notes ? ": " + x.notes : ""}`)}">${storyPic(x) ? `<img src="${esc(storyPic(x))}" alt="" loading="lazy">` : `<span class="pc-none">${storyIcon(x)}<small>${x.gen ? "✨ generated at Compile" : "no picture yet"}</small></span>`}<span class="ip-name">${esc(x.name)}</span></button>`;
  return pickDialog({ title, key: "pc",
    body: () => `
      <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><span class="muted" style="font-size:var(--size-small)">This video's and its project's cards: add more (and generate their pictures) in Components → Images or on the project's page.</span><span class="grow"></span>
        <label class="check" style="margin:0" data-tip="Use its picture without its background (a prop): the card is switched to the copy without one, made now if needed"><input type="checkbox" role="switch" id="pc-nobg" ${kind === "thing" || kind === "character" ? "checked" : ""}> Without its background</label>
        ${noneLabel ? `<button type="button" class="ghost small" id="pc-none" data-pk-none>${esc(noneLabel)}</button>` : ""}</div>
      ${own.length ? `<div class="im-sec">This video's</div><div class="ip-grid">${sorted(own).map((x) => card(x, "this video")).join("")}</div>` : ""}
      ${common.length ? `<div class="im-sec">The project's</div><div class="ip-grid">${sorted(common).map((x) => card(x, "the project")).join("")}</div>` : ""}
      ${own.length || common.length ? "" : `<div class="empty">No cards yet: add characters, places and things in Components → Images (or on the project's page), then pick them here.</div>`}`,
    foot: `<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`,
    pick: (id, e, ctx) => {
      const x = cardById(r, id), lib = x && mediaOf("images", x.library);
      if (!$("#pc-nobg").checked || !lib || lib.transparent === true || lib.kind !== "picture") return ctx.finish(id);
      ctx.later(async () => {   // its picture without its background: made (if needed) once this pop-up has closed, then the card uses it
        const cut = await noBgOf(lib.id);
        if (cut && cut !== lib.id && pickParts(cut).variant !== x.variant) {   // the card shows its variant without a background
          const path = (r.images || []).some((y) => y.id === x.id) ? `reels/${r.id}/images` : `projects/${reelProject(r)?.id}/images`;
          await call("POST", `${path}/${x.id}/image?${fromImageQ(cut)}`, {}).catch(() => null);
        }
        return cut ? id : null;
      });
    } });
}
// ✨ on a card: its generate settings in a pop-up. path: reels/<rid>/images, projects/<pid>/videos…; medium image | video.
const localOf = (role, medium) => (S.local_models || []).filter((m) => m.role === role && (!medium || (m.media?.length ? m.media : ["image"]).includes(medium)));
function genFields(s, medium, prop) {
  const gens = (S.generators || []).filter((g) => g.medium === medium && (prop || !g.things_only)), scorers = localOf("score", medium), cutters = localOf("cutout", "image");
  const opt = (list, v) => list.map((x) => `<option value="${esc(x.id)}" ${x.id === v ? "selected" : ""}>${esc(x.name)}${x.kind === "model" ? " (on this Mac)" : ""}</option>`).join("");
  return `<label>Prompt <span class="muted" style="font-weight:400">what to get; it becomes the file's description</span></label><textarea class="gen-prompt" rows="2" maxlength="500">${esc(s.prompt || "")}</textarea>
    <div class="gen-grid">
      <div><label>Get it with</label><select class="gen-via" data-about="gen-via-about"><option value="">Choose…</option>${opt(gens, s.via)}</select></div>
      <div><label>Tries ${help("How many to try when one doesn't pass its score (or its background can't be removed): a search tries its next result, a model on this Mac makes another. 2 to start, at most 5.")}</label><input type="number" class="gen-tries" min="1" max="5" value="${s.tries || 2}" style="width:70px"></div>
      <div><label>If none passes</label><select class="gen-fail"><option value="last" ${s.on_fail !== "fail" ? "selected" : ""}>Use the last one</option><option value="fail" ${s.on_fail === "fail" ? "selected" : ""}>Stop the compile</option></select></div></div>
    <div class="gen-opts">${genOptions(s.via, s.options)}</div>
    <div class="gen-via-about">${s.via ? connInfo(s.via) : ""}</div>
    <label class="check" style="margin-top:8px"><input type="checkbox" role="switch" class="gen-score-on" ${s.score ? "checked" : ""} ${scorers.length ? "" : "disabled"}> Score it, and keep it only at or above
      <input type="number" class="gen-thr" step="any" value="${s.score?.threshold ?? 0.25}" style="width:80px"> with <select class="gen-scorer" style="width:auto" data-about="gen-scorer-about">${opt(scorers, s.score?.via)}</select></label>
    <div class="gen-scorer-about">${s.score?.via ? connInfo(s.score.via) : ""}</div>
    ${scorers.length ? "" : `<div class="muted" style="font-size:var(--size-small)">Scoring needs a scorer on this Mac for ${medium === "video" ? "videos" : "pictures"} (Connections → ${medium === "video" ? "Video" : "Image"} based → Scoring → Locally hosted).</div>`}
    ${prop ? `<label class="check" style="margin-top:6px"><input type="checkbox" role="switch" class="gen-cut-on" ${s.cutout ? "checked" : ""} ${cutters.length ? "" : "disabled"}> Remove its background with <select class="gen-cutter" style="width:auto" data-about="gen-cutter-about">${opt(cutters, s.cutout?.via)}</select></label><div class="gen-cutter-about">${s.cutout?.via ? connInfo(s.cutout.via) : ""}</div>
      <label class="check" style="margin-left:24px"><input type="checkbox" role="switch" class="gen-cut-clean" ${s.cutout?.clean ? "checked" : ""} ${cutters.length ? "" : "disabled"}> Clean after removal</label>` : ""}`;
}
// A source's own options (as its search pop-up has them: Commons' kind of file, shape, licence, quality…), from /state.
function genOptions(via, vals = {}) {
  const defs = (S.generators || []).find((g) => g.id === via)?.options || [];
  if (!defs.length) return "";
  const v = (d) => vals?.[d.key] ?? d.default ?? "";
  return `<div class="gen-opt-grid">${defs.map((d) => d.type === "check"
    ? `<label class="check gen-opt-check" ${d.tip ? `data-tip="${esc(d.tip)}"` : ""}><input type="checkbox" role="switch" data-opt="${esc(d.key)}" ${v(d) === true ? "checked" : ""}> ${esc(d.label)}</label>`
    : `<div ${d.tip ? `data-tip="${esc(d.tip)}"` : ""}><label>${esc(d.label)}</label>${d.type === "select"
      ? `<select data-opt="${esc(d.key)}">${d.choices.map(([k, l]) => `<option value="${esc(k)}" ${String(v(d)) === String(k) ? "selected" : ""}>${esc(l)}</option>`).join("")}</select>`
      : `<input type="number" data-opt="${esc(d.key)}" min="0" step="any" value="${esc(v(d))}" style="width:110px">`}</div>`).join("")}</div>`;
}
function readGen(box) {
  const s = { prompt: $(".gen-prompt", box).value.trim(), via: $(".gen-via", box).value, tries: Math.max(1, Math.min(5, Number($(".gen-tries", box).value) || 2)), on_fail: $(".gen-fail", box).value };
  const opts = {};
  $$("[data-opt]", box).forEach((f) => { opts[f.dataset.opt] = f.type === "checkbox" ? f.checked : f.value.trim(); });
  if (Object.keys(opts).length) s.options = opts;
  if ($(".gen-score-on", box).checked && $(".gen-scorer", box).value) s.score = { via: $(".gen-scorer", box).value, threshold: Number($(".gen-thr", box).value) || 0 };
  if ($(".gen-cut-on", box)?.checked && $(".gen-cutter", box).value) s.cutout = { via: $(".gen-cutter", box).value, ...($(".gen-cut-clean", box)?.checked ? { clean: true } : {}) };   // (2026-12-29) clean only when switched on
  return s;
}
function cardGenDialog(path, x, medium) {
  const prop = medium === "image" && ["character", "thing"].includes(x.kind), res = x.gen?.result;
  const made = res && (medium === "video" ? vidOf(res.id) : mediaOf("images", res.id));
  modal(`<h2>✨ Generate “${esc(x.name)}”</h2>
    <div class="muted" style="font-size:var(--size-note)">Its ${medium === "video" ? "video" : "picture"} from a prompt: searched or made, ${prop ? "cut out, " : ""}scored if you like, then linked to this card, so every scene that names it uses it. Compile makes it only when the card has no ${medium === "video" ? "video" : "picture"} (one you picked or uploaded yourself is kept), or when these settings changed since it made the current one.</div>
    <div class="gen-ed">${genFields(x.gen || { prompt: [x.name, x.notes].filter(Boolean).join(", ") }, medium, prop)}
      ${res ? `<div class="gen-res ${x.gen_due ? "due" : ""}">${x.gen_due ? "Settings changed since: made again at the next Compile (or Generate now). " : ""}Last made ${esc(fmtDate(res.at))}: <b>${esc(made?.name || "(removed)")}</b>${res.passed === false ? " (none passed: the last one kept)" : ""}${(res.attempts || []).length ? ` · tries: ${res.attempts.map((a) => `${esc(short(a.name || "?", 24))}${a.score != null ? ` ${+Number(a.score).toFixed(3)}` : ""}${a.ok ? " ✓" : " ✕"}${a.note ? ` (${esc(a.note)})` : ""}`).join(", ")}` : ""}</div>` : ""}
      <span class="muted gen-note" style="font-size:var(--size-small);display:block;margin-top:6px"></span></div>
    <div class="row between" style="margin-top:14px"><span>${x.gen ? `<button type="button" class="ghost small gen-off">✕ Don't generate</button>` : ""}</span>
      <span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="ghost gen-save">Save</button><button type="button" class="gen-now">Save &amp; generate now</button></span></div>`, () => {});
  const root = $("#modal-body"), box = $(".gen-ed", root), note = $(".gen-note", root);
  box.addEventListener("change", (e) => {
    const sel = e.target.closest("[data-about]");
    if (!sel) return;
    $(`.${sel.dataset.about}`, box).innerHTML = sel.value ? connInfo(sel.value) : "";
    if (sel.classList.contains("gen-via")) $(".gen-opts", box).innerHTML = genOptions(sel.value, sel.value === x.gen?.via ? x.gen?.options : {});   // that source's own options
  });
  const fail = (e) => { note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); return null; };
  const save = async () => {
    const s = readGen(box);
    if (!s.prompt || !s.via) return fail({ message: "Write a prompt and choose what gets it" });
    note.classList.toggle("err", false);
    return editStep(`Changed how “${x.name}” is generated`, path, { id: x.id, gen: s }, { id: x.id, gen: x.gen || null }, pagePath(), false).then(() => true).catch(fail);
  };
  $(".gen-save", root).onclick = async () => { if (await save()) { MODAL.dirty = false; $("#modal").close(); toast("Saved: it's made at the next Compile (or press Generate now)"); } };
  $(".gen-now", root).onclick = async (e) => {
    const b = e.currentTarget;
    if (!(await save())) return;
    b.disabled = true; note.textContent = "Getting it, trying each in turn…";
    const d = await call("POST", `${path}/${x.id}/generate`, {}).catch(fail);
    b.disabled = false;
    if (!d) return;
    MODAL.dirty = false; $("#modal").close();
    toast(`“${x.name}” now has ${d.name}${d.passed ? "" : " (none passed its score: the last one kept)"}`);
  };
  $(".gen-off", root)?.addEventListener("click", () => editStep(`Stopped generating “${x.name}”`, path, { id: x.id, gen: null }, { id: x.id, gen: x.gen }, pagePath(), false).then(() => { MODAL.dirty = false; $("#modal").close(); }).catch(() => {}));
}
// The Compiling page's two parts: what's compiling now, and what stopped with an error (where, and why).
let COMPILING_TAB = "ongoing";
function failedList() {
  const f = BUILDS.failed || [];
  if (!f.length) return `<div class="empty">Nothing has failed since the studio started.</div>`;
  return f.map((x) => { const p = projectOf(x.project); return `<div class="cq-job failed">${avatar(p, 32)}
    <div class="grow"><div class="row" style="gap:8px"><a href="/${esc(x.project || "")}/${esc(x.video)}"><b>${esc(x.title || x.video)}</b></a><span class="badge error">failed</span>${x.stuck ? `<span class="badge waiting" data-tip="Nothing moved for too long, so the studio stopped it by itself">stuck</span>` : ""}<span class="muted" style="font-size:var(--size-small)">${x.at ? esc(fmtDate(x.at)) : ""}</span></div>
      ${x.step ? `<div style="font-size:var(--size-note);margin-top:4px">Stopped at: <b>${esc(x.step)}</b></div>` : ""}
      <div class="muted err" style="font-size:var(--size-small);margin-top:2px">${esc(x.error || "No reason was given.")}</div></div>
    <span class="row" style="gap:6px"><a class="ghost-btn small" href="/${esc(x.project || "")}/${esc(x.video)}">Open</a><button type="button" class="ghost small cq-forget" data-cq="${esc(x.video)}" data-tip="Take it off this list">✕</button></span></div>`; }).join("");
}
document.addEventListener("click", async (e) => {   // ✕ on a failed compile, and the two parts' tabs
  const f = e.target.closest(".cq-forget");
  if (f) { f.disabled = true; await call("DELETE", `builds/failed/${f.dataset.cq}`).catch(() => null); buildsPoll(); return; }
  const t = e.target.closest("[data-cqtab]");
  if (t) { COMPILING_TAB = t.dataset.cqtab; renderCompiling(); }
});
