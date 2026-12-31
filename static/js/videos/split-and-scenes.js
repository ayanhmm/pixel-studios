// A video's or project's cards of one kind (CARD_KINDS): header with help, the project's ones as chips (on a video's
// page), then a card each (picture, ✨ generated badge, name, notes, its buttons, ✕) and one to add another.
// opts: id (the box's), project (the project's own page), common (the project's cards, on a video's page), projectId.
function cardsPanel(kind, items, opts = {}) {
  const K = CARD_KINDS[kind], common = opts.common || [];
  return `<div class="re-sec ${K.sec}" ${opts.id ? `id="${opts.id}"` : ""}>
    <div class="row" style="gap:6px"><h3 class="re-h">${K.title(opts)}</h3>${help(K.help(opts))}</div>
    ${common.length ? `<div class="muted" style="font-size:var(--size-small);margin-top:6px">From the project (change them on <a href="/${esc(opts.projectId)}">the project's page</a>):</div>
      <div class="story-common">${common.map(K.chip).join("")}</div>
      <div class="muted" style="font-size:var(--size-small);margin-top:8px">This video's own:</div>` : ""}
    <div class="story-grid">${items.map((x) => `<div class="${K.cls}" data-${K.attr}="${esc(x.id)}">
      <div class="sc-pic">${K.pic(x)}${x.gen ? `<span class="badge sc-genb ${x.gen_due ? "waiting" : "ready"}" data-tip="${esc(`Generated from: ${x.gen.prompt}`)}">✨ ${x.gen_due ? "to generate" : "in use"}</span>` : ""}${kind === "images" ? `<span class="sc-qb">${cardQueueBadge(x, opts)}</span>` : ""}</div>
      ${K.name(x, `<input class="${K.p}-name" maxlength="60" value="${esc(x.name)}" aria-label="Name">`)}
      <textarea class="${K.p}-notes" rows="${K.notesRows}" maxlength="1000" placeholder="${K.notesHint}">${esc(x.notes || "")}</textarea>
      <div class="row" style="gap:4px">${K.buttons(x)}${opts.reelId ? toProjBtn(opts.reelId, kind, x.id, x.name) : ""}
        <span class="grow"></span><button type="button" class="mini-btn ${K.p}-del" data-tip="${K.delTip}" aria-label="Remove">${ICON.cross}</button></div></div>`).join("")}
      ${K.addCard}</div></div>`;
}
// ＋ From your images: one of your images (Catalog → Images) becomes one of a video's or project's images, filled in from it
// (2026-12-15: its name, description as notes, kind from its tags, and its picture: the server does it, as Add from catalog).
// path: reels/<rid>/images or projects/<pid>/images.
async function addFromImages(path, whose) {
  const got = await pickImage({ title: `Add one of your images to ${whose}` }), pk = pickParts(got);
  const im = pk.id && imageOf(pk.id);
  if (!im) return;
  let sid = "";
  act(`Added “${short(im.name)}” to ${whose}`, async () => { sid = (await call("POST", path, { from_image: pk.id, ...(pk.variant ? { variant: pk.variant } : {}) })).id; },
    () => call("DELETE", `${path}/${sid}`)).then(() => toast(`“${im.name}” added: change it in its card if that's wrong`)).catch(() => {});
}
function splitPoint(t) {   // the sentence break nearest the middle, else the space nearest it
  const mid = t.length / 2, cuts = [...t.matchAll(/[.!?;]\s+|\n+|,\s+then\s+/g)].map((m) => m.index + m[0].length);
  const pool = cuts.length ? cuts : [...t.matchAll(/\s+/g)].map((m) => m.index);
  return pool.length ? pool.reduce((a, b) => Math.abs(b - mid) < Math.abs(a - mid) ? b : a) : t.length;
}
// The script in parts (blank lines, else sentences), one clip each: added as new clips, or used as the ideas of the clips
// there (more are added if needed). Edit where it splits: a line with only --- between parts.
function scriptParts(t) {
  const paras = t.split(/\n\s*\n/).map((x) => x.trim()).filter(Boolean);
  return paras.length > 1 ? paras : (t.match(/[^.!?\n]+[.!?]*/g) || []).map((x) => x.trim()).filter(Boolean);
}
function splitScript(r) {
  const t = (r.script ?? "").trim();
  if (!t) return toast("Write the script first.");
  // (2026-12-31) with scenes there, the script is those scenes already: only headings that aren't a scene yet are offered
  const hs = scriptHeads(t), ls = t.split("\n"), block = (h, i) => ls.slice(h.line, hs[i + 1]?.line ?? ls.length).join("\n").split(/^\s*(?:#+\s|(?:notes?|sources?|credits?)\s*(?::|$))/im)[0].trim();
  const parts = r.clips.length ? hs.flatMap((h, i) => (r.script_scenes?.[i] ? [] : [block(h, i)])) : hs.length ? hs.map(block) : scriptParts(t), filled = r.clips.filter((c) => (c.prompt || "").trim()).length;
  modal(`<h2>Split the script into clips</h2>
    <div class="row" style="gap:6px"><span class="muted">Each part becomes one clip: its Visual, On-screen and VO lines go where they belong, and a part without them is the clip's idea. Put a line with only <b>---</b> where you want a split.</span>
      ${help("It starts split at blank lines (or, with one paragraph, at each sentence). Move or add --- lines to change it. The script then says what the clips say.")}</div>
    <textarea name="parts" rows="12" class="split-parts" placeholder="Every scene of the script is a clip already. Write or paste more here.">${esc(parts.join("\n---\n"))}</textarea>
    <div class="muted split-count" style="font-size:var(--size-small)"></div>
    <div style="display:grid;gap:4px;margin-top:8px">
      <label class="check" style="margin:0"><input type="radio" name="how" value="add" checked> Add them as new clips after the ${r.clips.length} there</label>
      <label class="check" style="margin:0"><input type="radio" name="how" value="use" ${r.clips.length ? "" : "disabled"}> Use them as the ideas of the clips there, in order${filled ? ` (replaces ${filled} idea${filled === 1 ? "" : "s"})` : ""}; more are added if needed</label></div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Split</button></div>`,
  async (fd) => {
    const list = String(fd.get("parts") || "").split(/^\s*---\s*$/m).map((x) => x.trim()).filter(Boolean), use = fd.get("how") === "use";
    if (!list.length) { toast("Nothing to split."); return false; }
    const was = r.script ?? "", KEPT = ["prompt", "name", "narration", "on_screen_text", "lines", "emotion", "intensity", "direction"], added = [];
    const old = r.clips.map((c) => ({ id: c.id, ...Object.fromEntries(KEPT.map((k) => [k, c[k] ?? (k === "prompt" || k === "name" ? "" : null)])) }));
    await act(`Split the script of “${short(r.title)}” into ${list.length} clip${list.length === 1 ? "" : "s"}`, async () => {
      const done = await call("POST", `reels/${r.id}/script-split`, { parts: list, how: use ? "use" : "add" });
      added.push(...done.split_into.filter((id) => !old.some((c) => c.id === id)));
      RE.sel = use ? old[0]?.id || added[0] : added[0]; RE.btab = "scenes";
    }, async () => {
      for (const id of added.splice(0)) await call("DELETE", `reels/${r.id}/clips/${id}`);
      if (use) for (const { id, ...c } of old.slice(0, list.length)) await call("POST", `reels/${r.id}/clips/${id}`, c);
      await call("POST", `reels/${r.id}`, { script: was, scenes_win: true });
    }).catch(() => {});
  });
  const box = $("#modal-body .split-parts"), cnt = () => { const n = box.value.split(/^\s*---\s*$/m).map((x) => x.trim()).filter(Boolean).length; $("#modal-body .split-count").textContent = `${n} part${n === 1 ? "" : "s"} → ${n} clip${n === 1 ? "" : "s"}`; };
  box.oninput = cnt; cnt();
}
// A copy of a scene right after it: everything that says what it shows (not its video, crop or trims).
// (2026-12-08) the server copies every field that says what it shows (ClipCopies.NOT_COPIED lists what it leaves out)
function duplicateClip(r, c, i) {
  let nid = "";
  act(`Duplicated ${clipLabel(c, i)} of “${short(r.title)}”`, async () => {
    nid = (await call("POST", `reels/${r.id}/clips/${c.id}/duplicate`)).id;
    RE.sel = nid;
  }, () => call("DELETE", `reels/${r.id}/clips/${nid}`)).catch(() => {});
}
function splitClip(r, c, i) {
  const t = c.prompt || "", at = splitPoint(t);
  modal(`<h2>Split “${esc(clipLabel(c, i))}” into 2 clips</h2>
    <div class="row" style="gap:6px"><span class="muted">Change where it splits by moving text between the boxes.</span>${help("The first box stays in this clip; the second becomes a new clip right after it. Its video (if any) stays with the first clip; make the second one on the site. The characters ticked for this scene are ticked on both.")}</div>
    <label>${clippingView ? "Moment" : "Idea"}: first clip</label><textarea name="a" rows="4">${esc(t.slice(0, at).trim())}</textarea>
    <input name="na" value="${esc(c.description || "")}" placeholder="Note for the first clip">
    <label>${clippingView ? "Moment" : "Idea"}: second clip (new)</label><textarea name="b" rows="4">${esc(t.slice(at).trim())}</textarea>
    <input name="nb" value="" placeholder="Note for the second clip">
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Split</button></div>`,
  async (fd) => {
    const a = String(fd.get("a") || "").trim(), b = String(fd.get("b") || "").trim();
    if (!b) { toast("Put the second clip's idea in the second box."); return false; }
    const base = `reels/${r.id}/clips/${c.id}`, order = r.clips.map((x) => x.id);
    let nid = "";
    await act(`Split clip ${i + 1} of “${short(r.title)}” in two`, async () => {
      await call("POST", base, { prompt: a, description: String(fd.get("na") || "") });
      const n = await call("POST", `reels/${r.id}/clips`, { prompt: b });
      nid = n.id;
      await call("POST", `reels/${r.id}/clips/${nid}`, { description: String(fd.get("nb") || ""), ...((c.image_refs || []).length ? { image_refs: c.image_refs } : {}) });
      const o = [...order]; o.splice(i + 1, 0, nid);
      await call("POST", `reels/${r.id}/order`, { clip_ids: o });
      RE.sel = nid;
    }, async () => {
      await call("DELETE", `reels/${r.id}/clips/${nid}`);
      await call("POST", base, { prompt: c.prompt || "", description: c.description || "" });
    }).catch(() => {});
  });
}

// Draws one scene from its template, pictures and words (sceneParts → sceneDoc) and has this Mac's renderer make it into
// the clip's video. Null when it has no template or the renderer failed (it says why).
// What a scene is drawn from, as a short signature: its template's blocks, their settings, its pictures and their
// morphs, its words and subtitles, and its length. Kept with its render; Compile makes a scene again when it differs.
function sceneSig(parts) {
  const pm = svgPlace(parts.content.place).length ? movesOf(parts.content.place) : null;
  const text = JSON.stringify({ blocks: Object.fromEntries(Object.entries(parts.slots).map(([k, v]) => [k, blockOf(v) || v])), settings: { ...parts.settings, sfx: undefined }, content: parts.content, duration: parts.duration, ...((pm?.custom || []).length ? { placeMoves: pm } : {}) });   // (its sounds are mixed in at the build: they don't change the picture)
  return sigOf(text);
}
function sigOf(text) {
  let h1 = 0x811c9dc5, h2 = 0;
  for (let k = 0; k < text.length; k++) { const ch = text.charCodeAt(k); h1 = Math.imul(h1 ^ ch, 16777619) >>> 0; h2 = (h2 * 31 + ch) >>> 0; }
  return h1.toString(36) + h2.toString(36);
}
// (2026-12-24) The scene names its movements and poses by id, so changing one's steps left its scenes counted as made, and
// Compile kept the old drawing. Their steps have a signature of their own, kept beside it; a scene made before this has
// none and still counts as made (no old video is made again because of it).
function movesSig(parts) {
  const text = JSON.stringify([parts.settings, parts.content, [...(parts.content.chars || []), ...(parts.content.things || [])].map(movesOf)]);
  const used = [...(S.movements || []), ...(S.poses || [])].filter((m) => !m.builtin && text.includes(`"${m.id}"`)).map((m) => [m.id, m.steps, m.variants, m.joints, m.when, m.once]);
  return used.length ? sigOf(JSON.stringify(used.sort((a, b) => a[0] < b[0] ? -1 : 1))) : "";
}
const movesCurrent = (c, parts) => c.rendered.moves_sig == null || c.rendered.moves_sig === (movesSig(parts) || "none");
// Made, and made from what the scene is now (else Compile makes it again).
// (without the watermarks add-on a scene made with them drawn in still counts as made: it would only lose them)
const sceneCurrent = (r, c) => { const parts = sceneParts(r, c); if (!parts || !c.file || c.file_missing || !c.rendered?.sig) return false; if (!movesCurrent(c, parts)) return false; const now = sceneSig(parts); return c.rendered.sig === now || !installed("watermarks") && c.rendered.sig_plain === now; };   // (its video gone: made again, 2026-12-01)
async function renderScene(r, c, i) {
  const parts = sceneParts(r, c);
  if (!parts) return null;
  await fitsReady(parts.content.things);
  await sceneAddOnsReady(parts);   // (2026-12-13) what add-ons draw needs loaded first (an explainer map's outlines)
  await svgChars([...elementSvgs(parts.settings), ...svgPlace(parts.content.place), ...(parts.content.switchUrls || []), ...(parts.content.viewChars || []).flatMap((v) => Object.values(v || {}))]);   // rigged background elements and a moving place: their SVGs, so their parts move (and variants switched to)
  const doc = sceneDoc(parts.slots, parts.settings, { ...parts.content, chars: await svgChars(parts.content.chars), things: await svgChars(parts.content.things || []) }, { duration: parts.duration });
  const html = await withLottie(doc.html), duration = doc.duration;
  const ahead = BUILDS.jobs.filter((j) => j.state === "building" || (j.state === "queued" && j.kind === "scene")).length;   // (2026-12-03) it waits its turn in the build queue, ahead of waiting videos
  toast(ahead ? `${clipLabel(c, i)} waits its turn in the build queue (${ahead} ahead, see Compiling), then takes about ${Math.ceil(duration * 4 + 10)} s…` : `Making ${clipLabel(c, i)} on this Mac: about ${Math.ceil(duration * 4 + 10)} s…`);
  setTimeout(buildsPoll, 400);   // it shows in ⏳ and Compiling while it waits and is made
  const drawn = parts.content.marks ? { watermarks_drawn: true, sig_plain: sceneSig({ ...parts, content: { ...parts.content, marks: undefined } }) } : {};
  const out = await call("POST", `reels/${r.id}/clips/${c.id}/render`, { html, duration, sig: sceneSig(parts), moves_sig: movesSig(parts) || "none", ...drawn }).catch(() => null);
  buildsPoll();
  return out;
}
// Making all scenes (for AI agents, through a link; no button): every scene of a video that the studio makes itself (made "from a template"), in order: its voice
// first (when it has words to speak, a voice model is in Connections, and it has no voice yet), then the scene; then
// Build if asked. The same as pressing 🎙 Make the voice and ▶ Generate on this Mac on each one, so any person or agent
// gets the same result. Scenes made on a site, left out, or already made are skipped (again: made anew).
// A link runs it too: /<project id>/<video id>?make=all (&build=1 to build after, &again=1 to remake, &voices=0 for no voices).
// While it runs <body data-make-all="running">; then "done", and window.pixelStudios.lastMakeAll holds the report.
const MAKE_ALL = { busy: "", step: "" };
async function makeAllScenes(rid, opts = {}) {
  if (MAKE_ALL.busy) { toast("Already making scenes: wait for it to finish."); return null; }
  MAKE_ALL.busy = rid; document.body.dataset.makeAll = "running";
  const report = { video: rid, generated: [], made: [], voiced: [], skipped: [], failed: [], built: false };
  try {
    const fresh = async () => { const res = await fetch(`/api/reels/${encodeURIComponent(rid)}`); if (!res.ok) throw new Error("no such video"); const x = await res.json(); keep(REELS_FULL, rid, x); return x; };   // the video as it is now (not waiting on a load already under way)
    let r = await fresh();
    if (!r) throw new Error("no such video");
    if ((r.gen_due || []).length) {   // the cards its scenes need, generated first (as Compile does); a failure stops here
      const res = await generateDue(rid, r.gen_due, (n, all, g) => { MAKE_ALL.step = `generating “${g.name}” (${n + 1} of ${all})`; render(); toast(`Generating “${g.name}”…`); });
      report.generated = res.done;
      if (res.failed) { report.failed.push(`generating “${res.failed.name}”: ${res.failed.why}`); throw Object.assign(new Error("stopped"), { quiet: true }); }
      r = await fresh();
    }
    const site = siteOf(reelProject(r)?.site), silent = scenesSilent(r), canSpeak = !silent && (S.local_models || []).some((x) => x.role === "voice");
    for (let i = 0; i < r.clips.length; i++) {
      if (i) r = await fresh();   // (2026-12-24) a scene changed while the ones before it were being made is made as it is now
      let c = r.clips[i];
      if (!c) break;
      const label = clipLabel(c, i);
      if (c.edit?.skip) { report.skipped.push(`${label}: left out`); continue; }
      if (!clipMaker(c, site).here) { report.skipped.push(`${label}: made on a site`); continue; }
      // (code review 2026-12-02 #18) a scene with words and no voice yet isn't "already made" when a voice model can speak it (as at Compile)
      const needsFirstVoice = opts.voices !== false && canSpeak && !c.voice && (String(c.narration || "").trim() || (c.lines || []).length);
      if (c.rendered && c.file && !opts.again && sceneCurrent(r, c) && (silent || (!c.voice_remake && !c.voice_missing)) && !needsFirstVoice) { report.skipped.push(`${label}: already made`); continue; }
      MAKE_ALL.step = `${label} (${i + 1} of ${r.clips.length})`; render();
      if (opts.voices !== false && canSpeak && (String(c.narration || "").trim() || (c.lines || []).length) && (!c.voice || c.voice_remake || c.voice_missing || opts.again)) {
        toast(`Making the voice of ${label}…`);
        const v = await call("POST", `reels/${rid}/clips/${c.id}/voice`, {}).catch(() => null);
        if (v) report.voiced.push(label); else report.failed.push(`${label}: its voice`);
        r = await fresh(); c = r.clips.find((x) => x.id === c.id);   // its length now follows the voice
      }
      if (!sceneParts(r, c)) { report.skipped.push(`${label}: no template`); continue; }
      const d = await renderScene(r, c, i);
      if (d) report.made.push(label); else report.failed.push(`${label}: rendering`);
    }
    if (opts.build && !report.failed.length) {   // build only when nothing failed
      MAKE_ALL.step = "building"; render();
      for (let k = 0; k < 60; k++) {   // a just-made scene is still being read for a moment: Build waits for that (up to 2 min)
        const now = await fresh();
        if (!now.clips.some((x) => x.rendering || x.status === "processing")) break;
        await new Promise((ok) => setTimeout(ok, 2000));
      }
      await sendSfxTimes(await fresh());   // each scene's SFX, at their moments
      report.built = !!(await call("POST", `reels/${rid}/build?wait=1`).catch(() => null));   // waits its turn in the build queue
    }
  } catch (e) { if (!e.quiet) report.failed.push(String(e.message || e)); }
  finally { MAKE_ALL.busy = ""; MAKE_ALL.step = ""; document.body.dataset.makeAll = "done"; (window.pixelStudios ||= {}).lastMakeAll = report; refresh(true); render(); }
  toast(`${report.generated.length ? `Generated ${report.generated.length} card${report.generated.length === 1 ? "" : "s"} · ` : ""}Made ${report.made.length} scene${report.made.length === 1 ? "" : "s"}${report.voiced.length ? `, ${report.voiced.length} voice${report.voiced.length === 1 ? "" : "s"}` : ""}${report.skipped.length ? ` · ${report.skipped.length} skipped` : ""}${report.failed.length ? ` · ${report.failed.length} failed: ${report.failed.join("; ")}` : ""}${report.built ? " · built" : ""}`);
  return report;
}
(window.pixelStudios ||= {}).makeAllScenes = makeAllScenes;
// A scene's voice played with its clip's video in the editor: in step on play, pause, seek and speed changes. Only one.
const VOICE_SYNC = { video: null, audio: null, stop() { dropMedia(this.audio); this.audio = null; this.video = null; clearTimeout(this.wait); } };
function voiceWith(v, c) {
  // the same video keeps its voice, unless the voice was made again meanwhile (2026-12-02: the old recording kept playing)
  if (VOICE_SYNC.video === v && VOICE_SYNC.audio && VOICE_SYNC.file === c.voice.file) return VOICE_SYNC.sync();
  VOICE_SYNC.stop();
  const a = new Audio(imgUrl(c.voice.file));
  VOICE_SYNC.file = c.voice.file;
  const from = Math.max(0, Number(c.edit?.start) || 0) + 0.15;   // where in the clip's own video the voice starts
  VOICE_SYNC.video = v; VOICE_SYNC.audio = a;
  const sync = VOICE_SYNC.sync = () => {
    clearTimeout(VOICE_SYNC.wait);
    if (VOICE_SYNC.audio !== a) return;
    const t = v.currentTime - from;
    if (v.paused || v.ended || t >= (Number(c.voice.duration) || a.duration || 1e9)) { a.pause(); return; }
    a.playbackRate = v.playbackRate;
    if (t < 0) { a.pause(); a.currentTime = 0; VOICE_SYNC.wait = setTimeout(sync, -t * 1000 / (v.playbackRate || 1)); return; }
    if (Math.abs(a.currentTime - t) > 0.12) a.currentTime = t;
    a.play().catch(() => {});
  };
  ["play", "pause", "seeked", "ratechange", "ended"].forEach((ev) => v.addEventListener(ev, sync));
  v.addEventListener("timeupdate", () => { if (!v.paused && VOICE_SYNC.audio === a && Math.abs(a.currentTime - (v.currentTime - from)) > 0.25 && v.currentTime >= from) sync(); });
  v.addEventListener("emptied", () => { if (VOICE_SYNC.video === v) VOICE_SYNC.stop(); });
  sync();
}
