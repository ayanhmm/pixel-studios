// 🎞 Film editor: an add-on of Pixel Studios (2026-12-08, asked by Ayan). Loaded by the studio's page after app.js when
// this folder is in Pixel Studios/user-additional-features/ (it uses the page's helpers: call, $, esc, toast, showError…).
// On its own (start.sh) it's the same page, showing only /addon/film-editor: projects of any files from the Mac.
// Post production for a studio video: its Final video → 🎞 Post production. A timeline like most video editors: the
// preview at the top, the files (bin) on the left, the selected piece's settings on the right, and the tracks below
// (video tracks above, sound tracks under them). Every piece can be trimmed (drag its edges), split (S), moved (drag; a
// voice can run on past its scene's cut into the next), faded (drag the dots at its top corners), sped up or slowed down,
// and turned up or down; a scene's own sound can be detached to move or trim it on its own (J and L cuts). Ayan's
// choices: edits are a separate edit list (the scenes never change), exporting makes the edited video the Final video
// (the compiled one is kept), and on its own it edits any files. The server exports with ffmpeg (FilmEditor.java).
const FE = { ctx: null, doc: null, scenes: {}, urls: {}, catalog: {}, space: "", notes: [], post: null, compiled: null, saved: false,
  hist: [], fut: [], sel: new Set(), t: 0, playing: false, zoom: 60, snap: true, saveT: 0, saving: false, dirty: false, root: null,
  els: new Map(), raf: 0, clip: null, binTab: "scenes", busy: "", menu: null };
const FE_FPS = 30, FE_FRAME = 1 / 30;
const FE_TRACK_H = { video: 58, audio: 46 };
// (2026-12-08, Ayan's track functions) a track's height (size small | big) and colour label
const FE_TRACK_SIZES = { video: { small: 36, big: 96 }, audio: { small: 30, big: 80 } };
const feTrackH = (t) => FE_TRACK_SIZES[t.kind][t.size] || FE_TRACK_H[t.kind];
const FE_COLORS = { red: "#e0524f", orange: "#e8913a", yellow: "#e6c84a", green: "#4fb86a", teal: "#3fb3ad", blue: "#4f86e0", purple: "#9a6ae0", pink: "#e06aa8" };
const feRound = (x) => Math.round(x * 1000) / 1000;
// minutes:seconds.hundredths
const feTime = (t) => { const cs = Math.round(Math.max(0, t) * 100), m = Math.floor(cs / 6000), s = Math.floor(cs / 100) % 60; return `${m}:${String(s).padStart(2, "0")}.${String(cs % 100).padStart(2, "0")}`; };
const feUrl = (u) => !u ? "" : "/" + String(u).replace(/^\//, "").split("/").map(encodeURIComponent).join("/");
const feId = () => "it-" + Math.random().toString(16).slice(2, 10);
const feTrack = (id) => FE.doc.tracks.find((t) => t.id === id);
const feItem = (id) => FE.doc.items.find((x) => x.id === id);
const feEnd = (x) => x.at + x.len;
const feTotal = () => Math.max(0, ...FE.doc.items.filter((x) => !x.missing).map(feEnd));
const feSpeed = (x) => (x.speed >= 0.25 && x.speed <= 4 ? x.speed : 1);

// ---- what a piece is made of
// What its source is: "picture" (video tracks only), "sound" (sound tracks only) or "video" (either; on a sound track, its sound)
function feWhat(src) {
  if (src.scene || src.video) return "video";
  if (src.audio) return "sound";
  if (src.image || src.frame) return "picture";
  const m = FE.doc.media.find((x) => x.id === src.media);
  return m?.kind === "audio" ? "sound" : m?.kind === "image" ? "picture" : "video";
}
function feSrcInfo(src) {   // {url, len (its whole length; Infinity for a picture), sound, name}
  if (src.scene) { const s = FE.scenes[src.scene]; return { url: feUrl(s?.url), len: s?.len || 0, sound: !!s?.sound, name: s?.name || "Scene" }; }
  if (src.audio) { const a = (typeof audioOf === "function" && audioOf(src.audio)) || FE.catalog["audio:" + src.audio]; return { url: feUrl(a?.url || (a?.file && "user-data/" + a.file)), len: a?.duration || 0, sound: true, name: a?.name || "Sound" }; }
  if (src.image) { const a = (typeof mediaOf === "function" && mediaOf("images", src.image)) || FE.catalog["image:" + src.image]; return { url: feUrl(a?.url || (a?.file && "user-data/" + a.file)), len: Infinity, sound: false, name: a?.name || "Picture" }; }
  if (src.video) { const a = (typeof mediaOf === "function" && mediaOf("videos", src.video)) || FE.catalog["video:" + src.video]; return { url: feUrl(a?.url || (a?.file && "user-data/" + a.file)), len: a?.duration || 0, sound: true, name: a?.name || "Video" }; }
  if (src.frame) return { url: feUrl(`user-data/film-editor/${FE.space}/frames/${src.frame}`), len: Infinity, sound: false, name: "Still" };
  const m = FE.doc.media.find((x) => x.id === src.media);
  return { url: feUrl(FE.urls[src.media]), len: m?.kind === "image" ? Infinity : m?.duration || 0, sound: !!m?.sound, name: m?.name || "File" };
}
const feFits = (src, track) => { const w = feWhat(src); return w === "video" || (w === "picture") === (track.kind === "video"); };

// ---- opening and closing
async function feGet(path) {
  const r = await fetch("/api/" + path);
  const d = await r.json().catch(() => ({}));
  if (!r.ok) { showError(d.error || `Something went wrong (error ${r.status}).`, { method: "GET", path, status: r.status }); throw new Error(d.error); }
  return d;
}
async function feSend(method, path, body) {   // like call(), without redrawing the whole studio after each save
  let r;
  try { r = await fetch("/api/" + path, { method, headers: { "Content-Type": "application/json" }, body: body === undefined ? undefined : JSON.stringify(body) }); }
  catch (e) { showError("Pixel Studios didn't answer, so that wasn't done. Is it still running?", { method, path, status: "no answer", answer: String(e?.message || e) }); throw e; }
  const raw = await r.text().catch(() => ""), d = (() => { try { return JSON.parse(raw); } catch { return {}; } })();
  // (2026-12-08, Ayan: "cannot save") the bare "Not found" of a route the running studio doesn't have yet: it was started
  // before the update that added it (the page is read from disk, so it's already new)
  const why = r.status === 404 && d.error === "Not found" ? "The running Pixel Studios doesn't have this yet: it was started before the update that added it. Restart Pixel Studios, then try again." : d.error;
  if (!r.ok) { showError(why || `Something went wrong (error ${r.status}).`, { method, path, status: r.status, answer: raw }); throw new Error(why); }
  return d;
}
const fePath = () => FE.ctx.reel ? `film-editor/reel/${FE.ctx.reel}` : `film-editor/projects/${FE.ctx.project}`;
const feProgKey = () => FE.ctx.reel ? `reel:${FE.ctx.reel}` : `project:${FE.ctx.project}`;

// opts: {reel} (a studio video) or {project} (one of its own)
async function filmEditor(opts) {
  if (FE.root) { await feClose(); if (FE.root) return; }   // (still open: its unsaved changes were kept)
  FE.ctx = opts;
  if (FE.clipFrom !== feProgKey()) FE.clip = null;   // (code review 2026-12-08 #16) a copy from another editor's files can't be pasted here
  FE.root = Object.assign(document.createElement("div"), { className: "fe", id: "fe" });
  FE.root.setAttribute("role", "dialog");
  FE.root.setAttribute("aria-label", "Film editor");
  FE.root.innerHTML = `<div class="fe-loading"><div>🎞 Opening the film editor…</div><div class="muted fe-load-now"></div><div class="fe-bar"><i style="width:0"></i></div></div>`;
  document.body.append(FE.root);
  document.documentElement.classList.add("fe-open");
  const poll = opts.reel ? setInterval(async () => { const p = await fetch(`/api/film-editor/progress/reel:${opts.reel}`).then((r) => r.json()).catch(() => null);
    if (p?.now && FE.root) { $(".fe-load-now", FE.root).textContent = p.now; $(".fe-bar i", FE.root).style.width = `${p.percent || 0}%`; } }, 500) : 0;
  let d;
  try { d = await feGet(fePath()); }
  catch { clearInterval(poll); feClose(); return; }
  clearInterval(poll);
  FE.doc = d.doc; FE.doc.media ||= []; FE.doc.items ||= [];
  FE.scenes = Object.fromEntries((d.scenes || []).map((s) => [s.id, s]));
  FE.urls = d.media_urls || {}; FE.catalog = d.catalog || {}; FE.space = d.space || ""; FE.notes = d.notes || [];
  FE.post = d.post || null; FE.compiled = d.final_compiled || null; FE.saved = !!d.saved;
  FE.voices = d.voices || []; FE.saves = d.saves || [];   // (2026-12-08) every voice of the video (the bin's 🎙 Voices); the saved versions
  FE.hist = []; FE.fut = []; FE.sel = new Set(); FE.t = 0; FE.playing = false; FE.dirty = false;
  FE.solo = new Set();   // (2026-12-08) 🎧 soloed tracks: only for listening here, not saved or exported
  FE.binTab = opts.reel ? "scenes" : "files";
  const w = Math.max(600, innerWidth - 120), tot = feTotal();
  FE.zoom = tot > 0 ? Math.max(8, Math.min(200, w / tot)) : 60;
  feLayout();
  addEventListener("keydown", feKey, true);
  addEventListener("beforeunload", feUnload);
}
function feUnload(e) { if (FE.dirty) { feSave(); e.preventDefault(); } }
async function feClose() {
  if (!FE.root) return;
  const root = FE.root;
  // (code review 2026-12-08 #14) wait for a save that's still sending, then send what changed meanwhile; if it still
  // couldn't be saved, ask before closing (closing used to drop those edits)
  for (let n = 0; n < 2 && (FE.saving || FE.dirty); n++) {
    while (FE.saving) await new Promise((r) => setTimeout(r, 100));
    if (FE.dirty) await feSave();
  }
  if (FE.root !== root) return;
  if (FE.dirty && !confirm("Your last changes couldn't be saved. Close anyway and lose them?")) return;
  FE.dirty = false; clearTimeout(FE.saveT);
  fePause();
  for (const el of FE.els.values()) feDropEl(el);
  FE.els.clear();
  FE.root.remove(); FE.root = null;
  document.documentElement.classList.remove("fe-open");
  removeEventListener("keydown", feKey, true);
  removeEventListener("beforeunload", feUnload);
  feMenuClose();
  refresh(true);
}

// ---- changes, undo, saving
function feChange(label, fn, { draw = true } = {}) {
  FE.hist.push({ label, doc: JSON.stringify(FE.doc) });
  if (FE.hist.length > 150) FE.hist.shift();
  FE.fut = [];
  fn();
  feDirty();
  if (draw) feDraw();
}
function feDirty() { FE.dirty = true; clearTimeout(FE.saveT); FE.saveT = setTimeout(feSave, 700); feSaveState(); }
function feUndo(redo = false) {
  const from = redo ? FE.fut : FE.hist, to = redo ? FE.hist : FE.fut;
  const s = from.pop();
  if (!s) return toast(redo ? "Nothing to redo" : "Nothing to undo");
  to.push({ label: s.label, doc: JSON.stringify(FE.doc) });
  FE.doc = JSON.parse(s.doc);
  FE.sel = new Set([...FE.sel].filter((id) => feItem(id)));
  feDirty(); feDraw();
  toast(`${redo ? "Redone" : "Undone"}: ${s.label}`);
}
async function feSave() {
  clearTimeout(FE.saveT);
  if (!FE.dirty || !FE.root) return;
  if (FE.saving) { FE.saveT = setTimeout(feSave, 400); return; }
  FE.saving = true; FE.dirty = false; feSaveState();
  try { await feSend("POST", fePath(), { doc: FE.doc }); FE.saved = true; if (FE.post?.use) FE.post.stale = true; }
  catch { FE.dirty = true; }
  finally { FE.saving = false; feSaveState(); }
}
function feSaveState() {
  const el = FE.root && $(".fe-saved", FE.root);
  if (el) el.textContent = FE.saving ? "Saving…" : FE.dirty ? "Not saved yet" : "✓ Saved";
  const u = FE.root && $(".fe-undo", FE.root), r = FE.root && $(".fe-redo", FE.root);
  if (u) { u.disabled = !FE.hist.length; u.dataset.tip = FE.hist.length ? `Undo: ${FE.hist.at(-1).label} (⌘Z)` : "Nothing to undo (⌘Z)"; }
  if (r) { r.disabled = !FE.fut.length; r.dataset.tip = FE.fut.length ? `Redo: ${FE.fut.at(-1).label} (⇧⌘Z)` : "Nothing to redo (⇧⌘Z)"; }
}

// ---- the layout
function feLayout() {
  const d = FE.doc, ratio = `${d.w} / ${d.h}`;
  FE.root.innerHTML = `<div class="fe-top">
      <button type="button" class="ghost small icon-only fe-close" data-tip="Close the film editor (it's saved as you go)" aria-label="Close">✕</button>
      <span class="desk-name">🎞 Film editor</span><b class="fe-name">${esc(d.name || "")}</b>
      <span class="fe-saved muted">✓ Saved</span>
      <button type="button" class="ghost small icon-only fe-undo" aria-label="Undo">↶</button><button type="button" class="ghost small icon-only fe-redo" aria-label="Redo">↷</button>
      <span class="fe-sep"></span>
      <button type="button" class="ghost small fe-split" data-tip="Split at the playhead (S or ⌘B): the selected pieces, or every piece under the playhead when none is selected">✂ Split</button>
      <button type="button" class="ghost small fe-del" data-tip="Delete the selected pieces (Delete). ⇧Delete closes the gap they leave">🗑 Delete</button>
      <button type="button" class="tog small fe-snap" aria-pressed="${FE.snap}" data-tip="Snap (N): pieces stick to the playhead and to other pieces' edges. Hold ⌘ while dragging to move freely">🧲 Snap</button>
      <span class="grow"></span>
      <button type="button" class="ghost small icon-only fe-keys" data-tip="Keyboard shortcuts" aria-label="Keyboard shortcuts">⌨</button>
      ${FE.ctx.reel ? `<button type="button" class="ghost small fe-reset" data-tip="Forget these edits and lay the video out again as Compile joins it (asks first)">↺ Start over</button>` : ""}
      ${FE.ctx.reel ? `<button type="button" class="ghost fe-savev" data-tip="Save the edit as a video of its own, kept as a version (the video's timeline → Post production video). The Final video doesn't change">💾 Save</button>` : ""}
      <button type="button" class="fe-export" data-tip="${FE.ctx.reel ? "Export the edited video with ffmpeg: it becomes this video's Final video (the compiled one is kept, to switch back)" : "Export the video as an mp4 (into this project's exports folder, shown in Finder)"}">⬇ Export</button>
    </div>
    <div class="fe-mid">
      <aside class="fe-bin"></aside>
      <section class="fe-view">
        <div class="fe-screen-wrap"><div class="fe-screen" style="aspect-ratio:${ratio}"></div></div>
        <div class="fe-transport">
          <button type="button" class="ghost small icon-only fe-start" data-tip="To the start (Home)" aria-label="To the start">⏮</button>
          <button type="button" class="ghost small icon-only fe-prevcut" data-tip="Previous cut (↑)" aria-label="Previous cut">⇤</button>
          <button type="button" class="fe-play icon-only" data-tip="Play / pause (Space)" aria-label="Play">▶</button>
          <button type="button" class="ghost small icon-only fe-nextcut" data-tip="Next cut (↓)" aria-label="Next cut">⇥</button>
          <button type="button" class="ghost small icon-only fe-endb" data-tip="To the end (End)" aria-label="To the end">⏭</button>
          <span class="fe-clock"><b class="fe-now">0:00.00</b> <span class="muted">/ <span class="fe-tot">0:00.00</span></span></span>
        </div>
      </section>
      <aside class="fe-insp"></aside>
    </div>
    <div class="fe-tl">
      <div class="fe-tl-tools"><span class="muted" style="font-size:12px">Tracks</span><span class="grow"></span>
        <button type="button" class="ghost small icon-only fe-zout" data-tip="Zoom out (−)" aria-label="Zoom out">－</button>
        <input type="range" class="fe-zoom" min="0" max="100" aria-label="Zoom" data-tip="Zoom (⌘ + scroll over the tracks zooms where the pointer is)">
        <button type="button" class="ghost small icon-only fe-zin" data-tip="Zoom in (+)" aria-label="Zoom in">＋</button>
        <button type="button" class="ghost small fe-fit" data-tip="Fit the whole video in view (⇧Z)">⤢ Fit</button></div>
      <div class="fe-tl-body">
        <div class="fe-heads"><div class="fe-head-ruler"></div><div class="fe-head-list"></div>
          <div class="fe-addtr"><button type="button" class="ghost small fe-addv" data-tip="Add a video track (on top)">＋ Video</button><button type="button" class="ghost small fe-adda" data-tip="Add a sound track">＋ Sound</button></div></div>
        <div class="fe-scroll"><div class="fe-canvas"><div class="fe-ruler"></div><div class="fe-lanes"></div><div class="fe-playhead"><i></i></div><div class="fe-snapline" hidden></div></div></div>
      </div>
    </div>`;
  const r = FE.root;
  $(".fe-close", r).onclick = feClose;
  $(".fe-undo", r).onclick = () => feUndo();
  $(".fe-redo", r).onclick = () => feUndo(true);
  $(".fe-split", r).onclick = feSplit;
  $(".fe-del", r).onclick = () => feDelete(false);
  $(".fe-snap", r).onclick = () => { FE.snap = !FE.snap; $(".fe-snap", r).setAttribute("aria-pressed", FE.snap); };
  $(".fe-keys", r).onclick = feKeysHelp;
  $(".fe-reset", r)?.addEventListener("click", feReset);
  $(".fe-export", r).onclick = feExport;
  $(".fe-savev", r)?.addEventListener("click", feSaveVersion);
  $(".fe-play", r).onclick = () => (FE.playing ? fePause() : fePlay());
  $(".fe-start", r).onclick = () => feSeek(0);
  $(".fe-endb", r).onclick = () => feSeek(feTotal());
  $(".fe-prevcut", r).onclick = () => feCut(-1);
  $(".fe-nextcut", r).onclick = () => feCut(1);
  $(".fe-zin", r).onclick = () => feZoomBy(1.4);
  $(".fe-zout", r).onclick = () => feZoomBy(1 / 1.4);
  $(".fe-fit", r).onclick = feFit;
  $(".fe-zoom", r).oninput = (e) => feSetZoom(2 * Math.pow(250, e.target.value / 100), null);
  $(".fe-addv", r).onclick = () => feAddTrack("video");
  $(".fe-adda", r).onclick = () => feAddTrack("audio");
  const sc = $(".fe-scroll", r);
  sc.addEventListener("wheel", (e) => { if (e.ctrlKey || e.metaKey) { e.preventDefault(); const b = sc.getBoundingClientRect(); feSetZoom(FE.zoom * Math.exp(-e.deltaY * 0.01), e.clientX - b.left); } }, { passive: false });
  sc.addEventListener("scroll", () => { $(".fe-head-list", r).scrollTop = sc.scrollTop; });
  // (2026-12-08) the header list scrolls by itself to show a button that gets focus: the lanes follow, so they stay side by side
  $(".fe-head-list", r).addEventListener("scroll", (e) => { if (Math.abs(sc.scrollTop - e.target.scrollTop) > 0.5) { sc.scrollTop = e.target.scrollTop; if (Math.abs(sc.scrollTop - e.target.scrollTop) > 0.5) e.target.scrollTop = sc.scrollTop; } });
  sc.addEventListener("pointerdown", feLanePointer);
  sc.addEventListener("contextmenu", feContext);
  sc.addEventListener("dragover", (e) => { if (e.dataTransfer.types.includes("text/fe-src")) { e.preventDefault(); e.dataTransfer.dropEffect = "copy"; } });
  sc.addEventListener("drop", feDrop);
  $(".fe-ruler", r).addEventListener("pointerdown", feRulerPointer);
  feBin(); feDraw(); feSaveState(); feSync(true);   // the first frame shows at once
  if (FE.notes.length) toast(FE.notes[0]);
}

// ---- drawing the timeline
function feDraw() {
  if (!FE.root) return;
  const d = FE.doc, r = FE.root, tot = feTotal(), z = FE.zoom;
  const width = Math.max(($(".fe-scroll", r).clientWidth || 800) - 4, (tot + 10) * z);
  $(".fe-canvas", r).style.width = `${width}px`;
  $(".fe-tot", r).textContent = feTime(tot);
  // the ruler: a tick every step seconds, labelled every few
  const step = [0.1, 0.2, 0.5, 1, 2, 5, 10, 15, 30, 60, 120].find((s) => s * z >= 12) || 300, every = [1, 2, 5, 10].find((k) => step * k * z >= 70) || 10;
  let ticks = "";
  for (let i = 0, t = 0; t * z <= width; i++, t = i * step) ticks += `<i class="${i % every ? "" : "big"}" style="left:${t * z}px">${i % every ? "" : `<span>${feTime(t).replace(/\.00$/, "")}</span>`}</i>`;
  $(".fe-ruler", r).innerHTML = ticks;
  $(".fe-head-list", r).innerHTML = d.tracks.map((t) => `<div class="fe-head ${t.kind} ${t.size || ""}" data-track="${esc(t.id)}" style="height:${feTrackH(t)}px${t.color ? `;--tc:${FE_COLORS[t.color]}` : ""}" ${t.color ? `data-color="${esc(t.color)}"` : ""} data-tip="Drag it up or down to move the track; right-click or ⋯ for more">
      <span class="fe-trow1"><span class="fe-tgrip" aria-hidden="true" data-tip="Drag to move the track up or down">⠿</span><input class="fe-tname" value="${esc(t.name || "")}" maxlength="40" aria-label="Track name">${feTrackBadges(t)}</span>
      <span class="row fe-tbtns">${t.kind === "video" ? `<button type="button" class="tog tiny fe-th" data-k="hide" aria-pressed="${!!t.hide}" data-tip="${t.hide ? "Hidden: show this track" : "Hide this track (its pictures aren't drawn)"}" aria-label="Hide">👁</button>` : `<button type="button" class="tog tiny fe-th" data-k="duck" aria-pressed="${!!t.duck}" data-tip="${t.duck ? "Ducked: it goes quieter while anything else sounds (voices, sound effects). Click to stop" : "Duck: make this track go quieter while voices and other sounds play (for music)"}" aria-label="Duck">⤵</button>`}
        <button type="button" class="tog tiny fe-th" data-k="mute" aria-pressed="${!!t.mute}" data-tip="${t.mute ? "Muted: turn its sound back on" : "Mute this track's sound"}" aria-label="Mute">🔇</button>
        <button type="button" class="tog tiny fe-solo" aria-pressed="${FE.solo.has(t.id)}" data-tip="${FE.solo.has(t.id) ? "Soloed: only soloed tracks are heard here. Click to stop" : "Solo: hear only this track (and other soloed ones) while you play here; the export isn't changed"}" aria-label="Solo">🎧</button>
        <button type="button" class="tog tiny fe-th" data-k="lock" aria-pressed="${!!t.lock}" data-tip="${t.lock ? "Locked: its pieces can't be changed. Click to unlock" : "Lock this track, so nothing on it changes by mistake"}" aria-label="Lock">🔒</button>
        <button type="button" class="ghost tiny icon-only fe-tmenu" data-tip="More for this track: volume${t.kind === "video" ? ", opacity" : ""}, colour, height, move, duplicate, select, sync lock, delete" aria-label="More for this track">⋯</button>
        ${d.items.some((x) => x.track === t.id) || d.tracks.filter((y) => y.kind === t.kind).length < 2 ? "" : `<button type="button" class="ghost tiny icon-only fe-tdel" data-tip="Remove this empty track" aria-label="Remove track">✕</button>`}</span></div>`).join("");
  $$(".fe-head", r).forEach((h) => {
    const t = feTrack(h.dataset.track);
    $(".fe-tname", h).onchange = (e) => feChange(`Renamed a track to “${e.target.value}”`, () => { t.name = e.target.value.trim().slice(0, 40); }, { draw: false });
    $$(".fe-th", h).forEach((b) => b.onclick = () => feChange(`${t[b.dataset.k] ? "Turned off" : "Turned on"} ${b.dataset.k} on “${t.name}”`, () => { if (t[b.dataset.k]) delete t[b.dataset.k]; else t[b.dataset.k] = true; }));
    $(".fe-tdel", h)?.addEventListener("click", () => feChange(`Removed the track “${t.name}”`, () => { d.tracks = d.tracks.filter((x) => x !== t); }));
    $(".fe-solo", h).onclick = () => { if (FE.solo.has(t.id)) FE.solo.delete(t.id); else FE.solo.add(t.id); feDraw(); feSync(false); };
    $(".fe-tmenu", h).onclick = (e) => { const b = e.currentTarget.getBoundingClientRect(); feTrackMenu(t, b.right, b.top); };
    h.addEventListener("contextmenu", (e) => { e.preventDefault(); feTrackMenu(t, e.clientX, e.clientY); });
    h.addEventListener("pointerdown", (e) => feTrackDrag(e, t, h));
  });
  $(".fe-lanes", r).innerHTML = d.tracks.map((t) => `<div class="fe-lane ${t.kind} ${t.size || ""} ${t.lock ? "locked" : ""} ${t.hide || t.mute ? "off" : ""}" data-track="${esc(t.id)}" style="height:${feTrackH(t)}px${t.color ? `;--tc:${FE_COLORS[t.color]}` : ""}" ${t.color ? `data-color="${esc(t.color)}"` : ""}>${d.items.filter((x) => x.track === t.id).map(feItemHtml).join("")}</div>`).join("");
  feArt();
  feHead();
  feInsp();
  feHandles();
  feSaveState();
  const zs = $(".fe-zoom", r); if (zs) zs.value = String(Math.round(100 * Math.log(FE.zoom / 2) / Math.log(250)));
  if (!FE.playing && FE.els) feSync(false);   // (2026-12-08) the frame shown follows a change while paused (an undo of a track's opacity, say)
}
function feItemHtml(x) {
  const z = FE.zoom, info = feSrcInfo(x.src), what = feWhat(x.src), sp = feSpeed(x), t = feTrack(x.track);
  const role = x.src.scene ? (t.kind === "audio" ? "clipsound" : "scene") : what === "picture" ? "picture" : x.role || (what === "sound" ? "sound" : "video");
  const fi = Math.min(x.fade_in || 0, x.len / 2) * z, fo = Math.min(x.fade_out || 0, x.len / 2) * z;
  const badges = [sp !== 1 ? `${+sp.toFixed(2)}×` : "", x.mute ? "🔇" : "", x.loop ? "🔁" : "", x.group ? "🔗" : "", x.changed ? "⚠" : "", x.missing ? "⛔" : "", (x.volume ?? 100) !== 100 ? `${Math.round(x.volume)}%` : ""].filter(Boolean).join(" ");
  const art = t.kind === "audio" || what === "sound" ? "wave" : "thumb";
  // the source drawn across its whole length, shifted so the part in use lines up with the piece
  const full = Number.isFinite(info.len) && info.len > 0 ? info.len / sp * z : 0, off = (x.in || 0) / sp * z;
  // (code review 2026-12-08 #43) a piece takes focus (Tab), and Enter or Space selects it (⇧: adds it)
  return `<div class="fe-item ${role} ${FE.sel.has(x.id) ? "sel" : ""} ${x.missing ? "missing" : ""}" data-id="${esc(x.id)}" style="left:${x.at * z}px;width:${Math.max(2, x.len * z)}px"
      tabindex="0" role="button" aria-pressed="${FE.sel.has(x.id)}" aria-label="${esc(`${x.name || info.name}, ${feTime(x.at)} to ${feTime(feEnd(x))}`)}"
      data-tip="${esc(`${x.name || info.name}: ${feTime(x.at)} to ${feTime(feEnd(x))} (${+x.len.toFixed(2)} s)${x.changed ? ". Its scene changed since you edited it" : ""}${x.missing ? ". Its scene isn't in the video any more: it's left out" : ""}`)}">
    <div class="fe-art ${art}" data-src="${esc(info.url)}" ${full ? `style="left:${-off}px;width:${full}px"` : ""}></div>
    ${fi ? `<svg class="fe-fade in" style="width:${fi}px" viewBox="0 0 10 10" preserveAspectRatio="none"><path d="M0 10 L10 0 L0 0 Z"/></svg>` : ""}
    ${fo ? `<svg class="fe-fade out" style="width:${fo}px" viewBox="0 0 10 10" preserveAspectRatio="none"><path d="M0 0 L10 0 L10 10 Z"/></svg>` : ""}
    <span class="fe-label">${esc(x.name || info.name)}${badges ? ` <small>${esc(badges)}</small>` : ""}</span>
    <i class="fe-h l" data-h="l"></i><i class="fe-h r" data-h="r"></i><i class="fe-fd l" data-h="fi" style="left:${fi}px"></i><i class="fe-fd r" data-h="fo" style="right:${fo}px"></i></div>`;
}
function feHead() {   // the playhead and the clock
  if (!FE.root) return;
  $(".fe-playhead", FE.root).style.left = `${FE.t * FE.zoom}px`;
  $(".fe-now", FE.root).textContent = feTime(FE.t);
}

// waveforms and filmstrips: worked out once per file, drawn as a picture stretched over the piece
const FE_ART = new Map();   // "wave|url" / "thumb|url" → data URL, or a promise of one, or "" (none)
function feArt() {
  $$(".fe-art", FE.root).forEach((el) => {
    const key = `${el.classList.contains("wave") ? "wave" : "thumb"}|${el.dataset.src}`, v = FE_ART.get(key);
    if (typeof v === "string") { if (v) el.style.backgroundImage = `url("${v}")`; return; }
    if (!v && el.dataset.src) FE_ART.set(key, (key.startsWith("wave") ? feWave(el.dataset.src) : feThumb(el.dataset.src)).then((u) => { FE_ART.set(key, u || ""); if (FE.root) feArt(); }).catch(() => FE_ART.set(key, "")));
  });
}
let FE_AC = null;
async function feWave(url) {
  const buf = await fetch(url).then((r) => (r.ok && Number(r.headers.get("content-length") || 0) < 80e6 ? r.arrayBuffer() : null));
  if (!buf) return "";
  FE_AC ||= new (window.AudioContext || window.webkitAudioContext)();
  const a = await FE_AC.decodeAudioData(buf), ch = a.getChannelData(0), n = 1200, per = Math.max(1, Math.floor(ch.length / n));
  const c = Object.assign(document.createElement("canvas"), { width: n, height: 60 }), g = c.getContext("2d");
  g.fillStyle = "rgba(255,255,255,.55)";
  for (let i = 0; i < n; i++) { let m = 0; for (let j = i * per, e = Math.min(ch.length, j + per); j < e; j += 8) m = Math.max(m, Math.abs(ch[j])); const h = Math.max(1, m * 58); g.fillRect(i, 30 - h / 2, 1, h); }
  return c.toDataURL();
}
function feThumb(url) {
  return new Promise((ok) => {
    if (/\.(png|jpe?g|webp)$/i.test(url)) return ok(url);
    const v = Object.assign(document.createElement("video"), { muted: true, preload: "auto", src: url });
    const done = (u) => { dropMedia(v); ok(u); };
    v.onloadeddata = () => { v.currentTime = Math.min(0.5, (v.duration || 1) / 2); };
    v.onseeked = () => { const h = 56, w = Math.max(1, Math.round(h * v.videoWidth / (v.videoHeight || 1))); const c = Object.assign(document.createElement("canvas"), { width: w, height: h }); c.getContext("2d").drawImage(v, 0, 0, w, h); done(c.toDataURL("image/jpeg", 0.7)); };
    v.onerror = () => done("");
    setTimeout(() => done(""), 8000);
  });
}

// ---- zoom and scrolling
function feSetZoom(z, anchorX) {
  const sc = $(".fe-scroll", FE.root), ax = anchorX ?? (FE.t * FE.zoom - sc.scrollLeft), at = (sc.scrollLeft + ax) / FE.zoom;   // the time under the pointer (or the playhead) stays put
  FE.zoom = Math.max(2, Math.min(500, z));
  feDraw();
  sc.scrollLeft = Math.max(0, at * FE.zoom - ax);
}
const feZoomBy = (k) => feSetZoom(FE.zoom * k, null);
function feFit() { const sc = $(".fe-scroll", FE.root); FE.zoom = Math.max(2, Math.min(500, (sc.clientWidth - 40) / Math.max(1, feTotal()))); feDraw(); sc.scrollLeft = 0; }

// ---- the bin: scenes, your Catalog's sounds, pictures and videos, files brought in
function feBin() {
  const b = $(".fe-bin", FE.root);
  const tabs = [...(FE.ctx.reel ? [["scenes", "🎬 Scenes"], ["voices", "🎙 Voices"]] : []), ["files", "📁 Files"], ["audio", "🔊 Sounds"], ["images", "🖼 Pictures"], ["videos", "🎞 Videos"]];
  const rows = (list) => list.length ? list.map((x) => `<div class="fe-bitem" draggable="true" data-src="${esc(JSON.stringify(x.src))}" data-tip="${esc(x.tip || "Drag it onto a track, or press ＋ to add it at the playhead")}">
      <span class="fe-bname">${esc(x.icon)} ${esc(x.name)}</span><span class="muted">${x.len ? `${+Number(x.len).toFixed(1)} s` : ""}</span>
      <button type="button" class="ghost tiny icon-only fe-badd" aria-label="Add at the playhead" data-tip="Add at the playhead">＋</button></div>`).join("") : `<div class="muted" style="font-size:12px;padding:8px">Nothing here yet.</div>`;
  const q = (FE.binQ || "").toLowerCase(), hit = (n) => !q || String(n).toLowerCase().includes(q);
  let body = "";
  if (FE.binTab === "scenes") body = rows(Object.values(FE.scenes).filter((s) => hit(s.name)).map((s) => ({ src: { scene: s.id }, name: s.name, len: s.len, icon: "🎬",
    tip: `${FE.doc.items.some((x) => x.src.scene === s.id) ? "On the timeline. " : "Not on the timeline yet. "}Drag it onto a track, or ＋ to add it at the playhead` })));
  else if (FE.binTab === "voices") body = rows(FE.voices.filter((v) => hit(`${v.scene} ${v.name}`)).map((v) => ({ src: { audio: v.audio }, name: `${v.scene} · ${v.name}`, len: v.len, icon: v.outside ? "⚠ 🎙" : "🎙",
    tip: `${FE.doc.items.some((x) => x.src.audio === v.audio) ? "On the timeline. " : "Not on the timeline. "}${v.outside === "after" ? `It starts ${(+v.at).toFixed(1)} s into its scene, after the scene's ${(+v.scene_len).toFixed(1)} s end (the voice before it is longer than the scene), so Compile leaves it out: drag it where you want it, or make the scene longer. ` : v.outside ? "It starts in a part of its scene that's trimmed off, so Compile leaves it out: drag it where you want it. " : ""}Every voice of the video: each scene's own and the pieces after it. Drag it onto a sound track, or ＋ to add it at the playhead` })));
  else if (FE.binTab === "files") body = `<label class="ghost-btn small fe-bring" data-tip="Bring in videos, sounds and pictures from your Mac (kept with this ${FE.ctx.reel ? "video's edit" : "project"})">📁 Bring in files<input type="file" multiple accept="video/*,audio/*,image/png,image/jpeg,image/webp" hidden></label>`
    + rows(FE.doc.media.filter((m) => hit(m.name)).map((m) => ({ src: { media: m.id }, name: m.name, len: m.duration, icon: m.kind === "audio" ? "🔊" : m.kind === "image" ? "🖼" : "🎞" })));
  else if (FE.binTab === "audio") body = rows((S.audio || []).filter((a) => hit(a.name)).slice(0, 300).map((a) => ({ src: { audio: a.id }, name: a.name, len: a.duration, icon: (a.tags || []).includes("music") ? "🎵" : "🔊" })));
  else if (FE.binTab === "images") body = rows((S.images || []).filter((a) => hit(a.name)).slice(0, 300).map((a) => ({ src: { image: a.id }, name: a.name, icon: "🖼" })));
  else body = rows((S.videos || []).filter((a) => hit(a.name)).slice(0, 300).map((a) => ({ src: { video: a.id }, name: a.name, len: a.duration, icon: "🎞" })));
  b.innerHTML = `<div class="fe-btabs" role="tablist">${tabs.map(([k, l]) => `<button type="button" role="tab" class="tog small" data-bt="${k}" aria-pressed="${FE.binTab === k}" aria-selected="${FE.binTab === k}">${l}</button>`).join("")}</div>
    <input class="fe-bq" placeholder="Search" value="${esc(FE.binQ || "")}" aria-label="Search the files">
    <div class="fe-blist">${body}</div>`;
  $$("[data-bt]", b).forEach((x) => x.onclick = () => { FE.binTab = x.dataset.bt; feBin(); });
  $(".fe-bq", b).oninput = (e) => { FE.binQ = e.target.value; const pos = e.target.selectionStart; feBin(); const i = $(".fe-bq", b); i.focus(); i.setSelectionRange(pos, pos); };
  $$(".fe-bitem", b).forEach((el) => {
    el.ondragstart = (e) => { e.dataTransfer.setData("text/fe-src", el.dataset.src); e.dataTransfer.effectAllowed = "copy"; };
    $(".fe-badd", el).onclick = () => feAddSrc(JSON.parse(el.dataset.src), FE.t, null);
  });
  onFiles($(".fe-bring input", b), feBring);
}
async function feBring(files) {
  for (const f of files) {
    const q = FE.ctx.reel ? `reel=${encodeURIComponent(FE.ctx.reel)}` : `project=${encodeURIComponent(FE.ctx.project)}`;
    toast(`Bringing in “${f.name}”…`);
    let d;
    try {
      const r = await fetch(`/api/film-editor/media?${q}`, { method: "POST", body: f, headers: { "X-Filename": encodeURIComponent(f.name) } });
      d = await r.json().catch(() => ({}));
      if (!r.ok) { showError(d.error || "That file couldn't be brought in.", { method: "POST", path: "film-editor/media", status: r.status }); continue; }
    } catch { showError("Pixel Studios didn't answer, so that wasn't done.", {}); continue; }
    FE.urls[d.media.id] = d.url;
    feChange(`Brought in “${d.media.name}”`, () => FE.doc.media.push(d.media), { draw: false });
  }
  feBin();
}
// a source added at a time: on the given track, else the first one it fits that's free there (else the first it fits)
function feAddSrc(src, at, trackId) {
  const info = feSrcInfo(src), what = feWhat(src);
  const len = Number.isFinite(info.len) && info.len > 0 ? info.len : 3;
  const fits = FE.doc.tracks.filter((t) => !t.lock && feFits(src, t) && (what !== "video" || t.kind === "video"));
  const free = (t) => !feClash(t.id, at, len, new Set());
  const asked = trackId && feTrack(trackId);
  if (asked && (asked.lock || !feFits(src, asked))) return toast(asked.lock ? "That track is locked (🔒 on its left)" : what === "picture" ? "A picture goes on a video track" : "A sound goes on a sound track");
  const t = asked || fits.find(free) || fits[0];
  if (!t) return toast(what === "picture" ? "Add a video track for it first" : "Add a sound track for it first");
  const x = { id: feId(), track: t.id, src, name: info.name, at: feRound(Math.max(0, at)), in: 0, len: feRound(len), speed: 1, volume: 100, fade_in: 0, fade_out: 0, src_len: Number.isFinite(info.len) ? info.len : undefined };
  if (what === "picture") x.fit = "fit";
  let made = 0;
  feChange(`Added “${info.name}”`, () => {
    FE.doc.items.push(x); FE.sel = new Set([x.id]);
    const room = fePushAside([x], x);   // (2026-12-08) where other pieces are, they make room
    if (room) made = room.length;
    else x.at = feRound(Math.max(0, x.at + (feFreeShift([{ track: t.id, at: x.at, len: x.len }], 0, new Set([x.id])) ?? 0)));   // a locked track in the way: the nearest gap
  });
  if (made) toast(`Made room: ${made} piece${made === 1 ? "" : "s"} moved later. ⌘Z puts them back.`);
}
function feDrop(e) {
  const raw = e.dataTransfer.getData("text/fe-src");
  if (!raw) return;
  e.preventDefault();
  const lane = e.target.closest(".fe-lane"), b = $(".fe-canvas", FE.root).getBoundingClientRect();
  feAddSrc(JSON.parse(raw), Math.max(0, (e.clientX - b.left) / FE.zoom), lane?.dataset.track);
}

// ---- the inspector: the selected piece, or the video's own settings
function feInsp() {
  const el = $(".fe-insp", FE.root), sel = [...FE.sel].map(feItem).filter(Boolean);
  if (sel.length === 1) {
    const x = sel[0], info = feSrcInfo(x.src), what = feWhat(x.src), t = feTrack(x.track), sp = feSpeed(x);
    const tracks = FE.doc.tracks.filter((y) => feFits(x.src, y));
    el.innerHTML = `<h3 class="fe-ih">${esc(x.name || info.name)}</h3>
      ${x.changed ? `<div class="warn-note">⚠ Its scene changed since you edited it: it kept its place and trims where they still fit.</div>` : ""}${x.missing ? `<div class="err">This scene isn't in the video any more: it's left out of the export.</div>` : ""}
      <label>Name<input class="fe-f" data-k="name" maxlength="80" value="${esc(x.name || "")}"></label>
      <label>Track<select class="fe-f" data-k="track">${tracks.map((y) => `<option value="${esc(y.id)}" ${y.id === x.track ? "selected" : ""}>${y.kind === "video" ? "🎞" : "🔊"} ${esc(y.name)}</option>`).join("")}</select></label>
      <div class="fe-row2"><label>Starts at (s)<input class="fe-f" data-k="at" type="number" step="0.01" min="0" value="${+x.at.toFixed(3)}"></label>
        <label>Length (s)<input class="fe-f" data-k="len" type="number" step="0.01" min="0.04" value="${+x.len.toFixed(3)}"></label></div>
      ${what === "picture" ? "" : `<div class="fe-row2"><label>From (s into it)<input class="fe-f" data-k="in" type="number" step="0.01" min="0" value="${+(x.in || 0).toFixed(3)}"></label>
        <label>Speed<select class="fe-f" data-k="speed">${[0.25, 0.5, 0.75, 1, 1.25, 1.5, 2, 3, 4].concat([sp]).filter((v, i, a) => a.indexOf(v) === i).sort((a, b) => a - b).map((v) => `<option value="${v}" ${v === sp ? "selected" : ""}>${v}×</option>`).join("")}</select></label></div>`}
      ${what === "picture" && t.kind === "audio" ? "" : (what !== "picture" && (info.sound || what === "sound")) ? `<label>Volume <span class="muted fe-vv">${Math.round(x.volume ?? 100)} %</span><input class="fe-f" data-k="volume" type="range" min="0" max="200" step="1" value="${x.volume ?? 100}"></label>` : ""}
      <div class="fe-row2"><label>Fade in (s)<input class="fe-f" data-k="fade_in" type="number" step="0.1" min="0" value="${+(x.fade_in || 0).toFixed(2)}"></label>
        <label>Fade out (s)<input class="fe-f" data-k="fade_out" type="number" step="0.1" min="0" value="${+(x.fade_out || 0).toFixed(2)}"></label></div>
      ${t.kind === "video" && what !== "picture" && info.sound ? `<label class="chk"><input type="checkbox" class="fe-f" data-k="mute" ${x.mute ? "checked" : ""}> Its own sound off</label>` : ""}
      ${t.kind === "audio" ? `<label class="chk"><input type="checkbox" class="fe-f" data-k="loop" ${x.loop ? "checked" : ""}> Loop it (plays again from its start until the piece ends)</label>` : ""}
      ${t.kind === "video" ? `<label>Fit<select class="fe-f" data-k="fit"><option value="fit" ${x.fit !== "fill" ? "selected" : ""}>Fit: all of it shows (bars around it)</option><option value="fill" ${x.fit === "fill" ? "selected" : ""}>Fill: it covers its box (edges cut)</option></select></label>${fePlaceHtml(x)}` : ""}
      <div class="row fe-ibtns">
        ${t.kind === "video" && what !== "picture" && info.sound && !x.mute ? `<button type="button" class="ghost small fe-detach" data-tip="Put its sound on a sound track of its own, linked to it: trim or move it on its own (to let a sound run past the cut)">🔊 Detach sound</button>` : ""}
        ${x.group ? `<button type="button" class="ghost small fe-unlink" data-tip="Its linked pieces move with it now. Unlink to move each on its own">⛓ Unlink</button>` : ""}
        ${t.kind === "video" && what !== "picture" ? `<button type="button" class="ghost small fe-freeze" data-tip="A still of the frame under the playhead, 2 s long, on the track above it (a freeze frame)">❄ Freeze frame</button>` : ""}
      </div>`;
    $$(".fe-f", el).forEach((f) => f.addEventListener(f.type === "range" ? "input" : "change", () => feField(x, f)));
    fePlaceWire(el, x);
    $(".fe-detach", el)?.addEventListener("click", () => feDetach(x));
    $(".fe-unlink", el)?.addEventListener("click", () => feChange("Unlinked pieces", () => { const g = x.group; FE.doc.items.forEach((y) => { if (y.group === g) delete y.group; }); }));
    $(".fe-freeze", el)?.addEventListener("click", () => feFreeze(x));
    return;
  }
  if (sel.length > 1) {
    el.innerHTML = `<h3 class="fe-ih">${sel.length} pieces</h3>
      <div class="row fe-ibtns"><button type="button" class="ghost small fe-link" data-tip="Link them: they move together">🔗 Link them</button>
        <button type="button" class="ghost small fe-del2">🗑 Delete them</button></div>
      <label>Volume of each <span class="muted fe-vv"></span><input type="range" class="fe-mvol" min="0" max="200" value="${Math.round(sel[0].volume ?? 100)}"></label>`;
    $(".fe-link", el).onclick = () => feChange("Linked pieces", () => { const g = "g" + Math.random().toString(16).slice(2, 8); sel.forEach((y) => { y.group = g; }); });
    $(".fe-del2", el).onclick = () => feDelete(false);
    $(".fe-mvol", el).onchange = (e) => feChange("Changed the volume of pieces", () => sel.forEach((y) => { y.volume = Number(e.target.value); }));
    return;
  }
  const d = FE.doc, p = FE.post;
  el.innerHTML = `<h3 class="fe-ih">${FE.ctx.reel ? "This video" : "This project"}</h3>
    ${FE.ctx.project ? `<label>Name<input class="fe-dn" maxlength="120" value="${esc(d.name || "")}"></label>` : ""}
    <div class="muted" style="font-size:12px">${d.w} × ${d.h} · ${feTime(feTotal())}</div>
    <label>Fade out at the end (s)<input class="fe-def" type="number" min="0" max="5" step="0.5" value="${d.end_fade ?? 1}"></label>
    <label class="chk"><input type="checkbox" class="fe-loud" ${d.loudness === "normal" ? "checked" : ""}> Level the loudness (about −16 LUFS, as for posting)</label>
    ${FE.ctx.reel ? `<div class="fe-post">${p?.file ? `${p.use ? `<b>The Final video is this edit</b>` : `<b>The Final video is the compiled one</b>`}
        <div class="muted" style="font-size:12px">Exported ${esc(fmtDate(p.built))}${p.stale ? ". Changed since: export again for the changes" : ""}.</div>
        ${p.use && FE.compiled?.file ? `<button type="button" class="ghost small fe-usec" data-tip="Make the compiled video (without these edits) the Final video again; this edit is kept">↩ Use the compiled one</button>` : !p.use ? `<button type="button" class="ghost small fe-usee" data-tip="Make the last export of this edit the Final video">Use the edited one</button>` : ""}`
      : `<div class="muted" style="font-size:12px">Nothing exported yet: ⬇ Export makes this edit the Final video (the compiled one is kept).</div>`}</div>` : ""}
    <div class="muted fe-tips">Click a piece to select it (⇧ to add more). Drag it to move it; drag its edges to trim it, the dots at its top corners to fade it. Right-click for more.</div>
    ${FE.notes.map((n) => `<div class="warn-note">${esc(n)}</div>`).join("")}`;
  $(".fe-dn", el)?.addEventListener("change", (e) => feChange("Renamed the project", () => { d.name = e.target.value.trim().slice(0, 120); $(".fe-name", FE.root).textContent = d.name; }, { draw: false }));
  $(".fe-def", el).onchange = (e) => feChange("Changed the fade at the end", () => { d.end_fade = Math.max(0, Math.min(5, Number(e.target.value) || 0)); }, { draw: false });
  $(".fe-loud", el).onchange = (e) => feChange(e.target.checked ? "Levelled the loudness" : "Stopped levelling the loudness", () => { if (e.target.checked) d.loudness = "normal"; else delete d.loudness; }, { draw: false });
  $(".fe-usec", el)?.addEventListener("click", () => feUse(false));
  $(".fe-usee", el)?.addEventListener("click", () => feUse(true));
}
// its place, crop and shape in the settings (the handles on the screen do the same)
function fePlaceHtml(x) {
  const b = feBox(x), c = x.crop || {}, pc = (v) => Math.round((v || 0) * 1000) / 10, m = FE.hm === "crop" ? "crop" : "move";
  const num = (p, v, lo, hi) => `<input class="fe-pf" data-p="${p}" type="number" step="1" min="${lo}" max="${hi}" value="${pc(v)}">`;
  return `<div class="fe-place"><div class="row" style="gap:4px;align-items:center"><b class="grow" style="font-size:12px">On the screen</b>
      <button type="button" class="tog tiny fe-hm" data-m="move" aria-pressed="${m === "move"}" data-tip="The handles on the screen move and size it">✥ Move and size</button>
      <button type="button" class="tog tiny fe-hm" data-m="crop" aria-pressed="${m === "crop"}" data-tip="The handles on the screen cut its edges off">✂ Crop</button></div>
    <div class="fe-row4"><label>Left %${num("box.x", b.x, -100, 198)}</label><label>Top %${num("box.y", b.y, -100, 198)}</label><label>Width %${num("box.w", b.w, 2, 300)}</label><label>Height %${num("box.h", b.h, 2, 300)}</label></div>
    <div class="fe-row4"><label>Crop left %${num("crop.l", c.l, 0, 90)}</label><label>top %${num("crop.t", c.t, 0, 90)}</label><label>right %${num("crop.r", c.r, 0, 90)}</label><label>bottom %${num("crop.b", c.b, 0, 90)}</label></div>
    <label>Shape<select class="fe-pf" data-p="shape">${FE_SHAPES.map(([k, l]) => `<option value="${k}" ${(x.shape || "rect") === k ? "selected" : ""}>${l}</option>`).join("")}</select></label>
    ${x.shape === "rounded" ? `<label>Corners <span class="muted fe-rv">${pc(x.round ?? 0.12)} %</span><input class="fe-pf" data-p="round" type="range" min="0" max="50" step="1" value="${pc(x.round ?? 0.12)}"></label>` : ""}
    <div class="row" style="gap:4px;flex-wrap:wrap"><button type="button" class="ghost tiny fe-pp" data-pp="full" data-tip="Its box is the whole frame again">⤢ Whole frame</button>
      <button type="button" class="ghost tiny fe-pp" data-pp="pip" data-tip="Small, in the top right corner (picture in picture)">▣ In a corner</button>
      <button type="button" class="ghost tiny fe-pp" data-pp="half" data-tip="Half the size, in the middle">◎ Middle, half size</button>
      ${fePlaced(x) ? `<button type="button" class="ghost tiny fe-pp" data-pp="none" data-tip="No place, crop or shape: the whole frame, as it was">↺ None</button>` : ""}</div></div>`;
}
function fePlaceWire(el, x) {
  $$(".fe-hm", el).forEach((b) => b.onclick = () => { FE.hm = b.dataset.m; feInsp(); feHandles(); });
  const tidy = () => { if (x.box && x.box.x === 0 && x.box.y === 0 && x.box.w === 1 && x.box.h === 1) delete x.box;
    if (x.crop && !x.crop.l && !x.crop.t && !x.crop.r && !x.crop.b) delete x.crop; if (x.shape === "rect") delete x.shape; if (x.shape !== "rounded") delete x.round; };
  $$(".fe-pf", el).forEach((f) => f.addEventListener(f.type === "range" ? "input" : "change", () => {
    const p = f.dataset.p;
    if (f.type === "range") { const v = $(".fe-rv", el); if (v) v.textContent = `${f.value} %`; if (!("was" in f.dataset)) f.dataset.was = x.round ?? ""; x.round = Number(f.value) / 100; feSync(false); return; }
    feChange(`Changed how “${x.name}” sits on the screen`, () => {
      if (p === "shape") x.shape = f.value;
      else { const [o, q] = p.split("."), v = Number(f.value) / 100;
        if (!Number.isFinite(v)) return;
        if (o === "box") { x.box = { ...feBox(x) }; x.box[q] = Math.round((q === "w" || q === "h" ? Math.max(0.02, Math.min(3, v)) : Math.max(-1, Math.min(1.98, v))) * 1000) / 1000; }
        else { x.crop = { l: 0, t: 0, r: 0, b: 0, ...(x.crop || {}) }; const op = { l: "r", r: "l", t: "b", b: "t" }[q]; x.crop[q] = Math.round(Math.max(0, Math.min(0.9, 0.95 - x.crop[op], v)) * 1000) / 1000; } }
      tidy();
    });
    feSync(false);
  }));
  $(".fe-pf[type=range]", el)?.addEventListener("change", (e) => {   // the corners: undone to what they were before the slider moved
    const now = x.round, was = e.target.dataset.was; delete e.target.dataset.was;
    if (was === "" || was === undefined) delete x.round; else x.round = Number(was);
    feChange(`Rounded the corners of “${x.name}”`, () => { x.round = now; }); feSync(false); });
  $$(".fe-pp", el).forEach((b) => b.onclick = () => { feChange(`Placed “${x.name}” on the screen`, () => {
    const d = FE.doc, pp = b.dataset.pp;
    if (pp === "full") delete x.box;
    else if (pp === "pip") { const w = 0.34, h = Math.min(0.9, w * d.w / d.h); x.box = { x: 0.62, y: 0.04, w, h: Math.round(h * 1000) / 1000 }; }
    else if (pp === "half") x.box = { x: 0.25, y: 0.25, w: 0.5, h: 0.5 };
    else { delete x.box; delete x.crop; delete x.shape; delete x.round; }
    tidy();
  }); feSync(false); });
}
function feField(x, f) {
  const k = f.dataset.k, info = feSrcInfo(x.src);
  let v = f.type === "checkbox" ? f.checked : f.type === "number" || f.type === "range" || k === "speed" ? Number(f.value) : f.value;
  if (f.type === "range") { const vv = $(".fe-vv", FE.root); if (vv) vv.textContent = `${v} %`; }
  if ((f.type === "number" || k === "speed") && !Number.isFinite(v)) return feInsp();
  feChange(`Changed the ${k.replace("_", " ")} of “${x.name || info.name}”`, () => {
    const room = feRoom(x);   // (2026-12-08) a piece never runs into the next one on its track
    if (k === "speed") { const end = x.in + x.len * feSpeed(x); x.speed = v; x.len = feRound(Math.max(0.04, Math.min((end - x.in) / v, room.hi - x.at))); }
    else if (k === "len") x.len = feRound(Math.max(0.04, Math.min(v, feMaxLen(x), room.hi - x.at)));
    else if (k === "in") { x.in = feRound(Math.max(0, Math.min(v, Number.isFinite(info.len) ? info.len - 0.05 : v))); x.len = feRound(Math.max(0.04, Math.min(x.len, feMaxLen(x)))); }
    else if (k === "at") { const d = feFreeShift([{ track: x.track, at: x.at, len: x.len }], Math.max(0, v) - x.at, new Set([x.id])); if (d != null) x.at = feRound(x.at + d); }
    else if (k === "track") { const d = feFreeShift([{ track: v, at: x.at, len: x.len }], 0, new Set([x.id])); x.track = v; if (d) x.at = feRound(x.at + d); }
    else if (["fade_in", "fade_out"].includes(k)) x[k] = feRound(Math.max(0, Math.min(v, x.len / 2)));   // (code review 2026-12-08 #17) at most half the piece, as the export does
    else if (typeof v === "boolean") { if (v) x[k] = true; else delete x[k]; }
    else x[k] = v;
  }, { draw: f.type !== "range" });
  if (f.type === "range") { const el = FE.root.querySelector(`.fe-item[data-id="${CSS.escape(x.id)}"]`); if (el) el.outerHTML = feItemHtml(x); feArt(); }
}
// the longest a piece can be from where it starts in its source (a picture or a looped sound: any length)
function feMaxLen(x) { const info = feSrcInfo(x.src); return x.loop || !Number.isFinite(info.len) || !info.len ? 1800 : Math.max(0.04, (info.len - (x.in || 0)) / feSpeed(x)); }

// ---- (2026-12-08, Ayan: "placing one video on another in the same track … should not be the case", for every track)
// never two pieces at once on one track: one put where another is goes to the nearest gap on its track that fits it
const feClash = (track, at, len, skip) => FE.doc.items.some((y) => y.track === track && !skip.has(y.id) && y.at < at + len - 0.01 && feEnd(y) > at + 0.01);
// the shift nearest d0 that puts every piece in ms ({track, at, len}: where it is before the shift) where nothing else is, or null
function feFreeShift(ms, d0, skip, reach = Infinity) {   // reach: how far from d0 a gap may be (a drag doesn't jump far away)
  const ok = (d) => Math.abs(d - d0) <= reach && ms.every((m) => m.at + d >= -1e-6 && !feClash(m.track, m.at + d, m.len, skip));
  if (ok(d0)) return d0;
  const cands = [-Math.min(...ms.map((m) => m.at))];
  for (const m of ms) for (const y of FE.doc.items) if (y.track === m.track && !skip.has(y.id)) cands.push(feEnd(y) - m.at, y.at - m.len - m.at);
  cands.sort((a, b) => Math.abs(a - d0) - Math.abs(b - d0));
  return cands.find(ok) ?? null;
}
// (2026-12-08, Ayan: "if we wanna move a clip over another clip … allow shifting the other clips") pieces put where others
// are (moving, already at their new place): the others make room. On the lead piece's track, put on the first half of a
// piece they go in before it, else after it; then on each track they're on, the pieces from there on move later by just
// enough, the pieces linked to those move with them, and what that pushes into moves on too. Returns the pieces moved
// (.snapped when the moving ones were put before/after a piece), or null (nothing changed) when one is on a locked track.
function fePushAside(moving, lead) {
  const mv = new Set(moving.map((y) => y.id)), others = FE.doc.items.filter((y) => !mv.has(y.id)), at0 = new Map(others.map((y) => [y.id, y.at]));
  const a = Math.min(...moving.filter((y) => y.track === lead.track).map((y) => y.at)), lo = Math.min(...moving.map((y) => y.at));
  const under = others.find((y) => y.track === lead.track && y.at < a - 0.01 && feEnd(y) > a + 0.01);
  let snapped = false;
  if (under) { const to = a - under.at < under.len / 2 && lo - (a - under.at) >= -1e-6 ? under.at : feEnd(under); moving.forEach((y) => { y.at = feRound(y.at + to - a); }); snapped = true; }
  const shift = new Map();
  const bump = (y, s) => { if (s <= (shift.get(y.id) || 0) + 1e-6) return; shift.set(y.id, s); if (y.group) others.forEach((z) => { if (z.group === y.group) bump(z, s); }); };
  for (const t of new Set(moving.map((y) => y.track))) {
    const ms = moving.filter((y) => y.track === t), aT = Math.min(...ms.map((y) => y.at)), bT = Math.max(...ms.map(feEnd));
    const hit = others.filter((y) => y.track === t && feEnd(y) > aT + 0.01);
    if (!hit.some((y) => y.at < bT - 0.01)) continue;
    const s = bT - Math.min(...hit.map((y) => y.at));
    hit.forEach((y) => bump(y, s));
    // ⛓ sync lock: room made on a sync-locked track is made on every sync-locked track too (from the same time), so
    // what's on them stays in line, as when a gap is closed (feDelete)
    if (feTrack(t).sync) for (const u of FE.doc.tracks) if (u.sync && u.id !== t && !moving.some((y) => y.track === u.id)) others.filter((y) => y.track === u.id && y.at >= aT - 0.01).forEach((y) => bump(y, s));
  }
  for (let n = 0; n < 60 && shift.size; n++) {   // what the moved pieces now run into moves on too
    others.forEach((y) => { y.at = feRound(at0.get(y.id) + (shift.get(y.id) || 0)); });
    let more = false;
    for (const t of FE.doc.tracks) {
      const key = (y) => mv.has(y.id) ? y.at : at0.get(y.id);   // in the order they were in: a piece pushed on never jumps over the next
      const xs = FE.doc.items.filter((y) => y.track === t.id).sort((p, q) => key(p) - key(q));
      let end = -Infinity;
      for (const y of xs) { if (!more && !mv.has(y.id) && y.at < end - 0.01) { bump(y, (shift.get(y.id) || 0) + end - y.at); more = true; } end = Math.max(end, feEnd(y)); }
    }
    if (!more) break;
  }
  if ([...shift.keys()].some((id) => feTrack(feItem(id).track).lock)) { others.forEach((y) => { y.at = at0.get(y.id); }); return null; }
  return Object.assign(others.filter((y) => shift.has(y.id)), { snapped });
}
// pieces just put on the timeline (pasted, duplicated, added): moved together to the nearest place where they're alone
function feSettle(made) {
  const d = feFreeShift(made.map((y) => ({ track: y.track, at: y.at, len: y.len })), 0, new Set(made.map((y) => y.id)));
  if (d) made.forEach((y) => { y.at = feRound(y.at + d); });
}
// the room a piece has on its track: from the end of the piece before it to the start of the one after it
function feRoom(x) {
  let lo = 0, hi = Infinity;
  for (const y of FE.doc.items) if (y !== x && y.track === x.track) { if (feEnd(y) <= x.at + 0.01) lo = Math.max(lo, feEnd(y)); else if (y.at >= feEnd(x) - 0.01) hi = Math.min(hi, y.at); }
  return { lo, hi };
}

// ---- editing
function feSplit() {
  const t = FE.t, picked = [...FE.sel].map(feItem).filter(Boolean), linked = new Set(picked.map((x) => x.group).filter(Boolean));
  const by = picked.length ? FE.doc.items.filter((x) => FE.sel.has(x.id) || (x.group && linked.has(x.group))) : FE.doc.items.filter((x) => !feTrack(x.track).lock);   // (2026-12-08) linked pieces split together
  const hit = by.filter((x) => x && x.at + 0.02 < t && feEnd(x) - 0.02 > t && !feTrack(x.track).lock);
  if (!hit.length) return toast("Nothing to split under the playhead");
  feChange(`Split ${hit.length === 1 ? `“${hit[0].name}”` : `${hit.length} pieces`}`, () => {
    const groups = {}, made = [];
    for (const x of hit) {
      const left = t - x.at, y = { ...x, id: feId(), at: feRound(t), len: feRound(feEnd(x) - t), fade_in: 0 };
      if (feWhat(x.src) !== "picture") y.in = feRound((x.in || 0) + left * feSpeed(x));
      x.len = feRound(left); x.fade_out = 0;
      if (x.group) y.group = groups[x.group] ||= "g" + Math.random().toString(16).slice(2, 8);
      FE.doc.items.push(y); made.push(y.id);
    }
    FE.sel = new Set(made);
  });
}
function feDelete(ripple) {
  const xs = [...FE.sel].map(feItem).filter((x) => x && !feTrack(x.track).lock);
  if (!xs.length) return toast("Select a piece first (click it)");
  const stuck = new Set();   // sync-locked tracks that couldn't follow
  feChange(`${ripple ? "Ripple-deleted" : "Deleted"} ${xs.length === 1 ? `“${xs[0].name}”` : `${xs.length} pieces`}`, () => {
    const gone = new Set(xs.map((x) => x.id));
    FE.doc.items = FE.doc.items.filter((x) => !gone.has(x.id));
    if (!ripple) { FE.sel.clear(); return; }
    // a piece on a track without sync lock: what comes after it on its own track closes the gap (as before)
    for (const x of xs.filter((y) => !feTrack(y.track).sync).sort((a, b) => b.at - a.at))
      for (const y of FE.doc.items) if (y.track === x.track && y.at >= feEnd(x) - 0.01) y.at = feRound(Math.max(0, y.at - x.len));
    // (2026-12-08) ⛓ sync lock: the time the deleted pieces on sync-locked tracks took (joined where they overlap) is closed
    // on every sync-locked track, so what's on them stays in line; a track keeping a piece inside that time stays as it is
    const spans = [];
    for (const x of xs.filter((y) => feTrack(y.track).sync).sort((a, b) => a.at - b.at)) {
      const l = spans[spans.length - 1];
      if (l && x.at <= l.e + 0.01) l.e = Math.max(l.e, feEnd(x)); else spans.push({ s: x.at, e: feEnd(x) });
    }
    for (const sp of spans.reverse()) for (const t of FE.doc.tracks) {
      if (!t.sync || t.lock) continue;
      const on = FE.doc.items.filter((y) => y.track === t.id);
      if (on.some((y) => y.at < sp.e - 0.01 && feEnd(y) > sp.s + 0.01)) { stuck.add(t.name); continue; }
      for (const y of on) if (y.at >= sp.e - 0.01) y.at = feRound(Math.max(0, y.at - (sp.e - sp.s)));
    }
    FE.sel.clear();
  });
  if (stuck.size) toast(`Sync lock: not moved, as a piece is in the gap there (select it too): ${[...stuck].join(", ")}`);
}
function feDuplicate() {
  const xs = [...FE.sel].map(feItem).filter(Boolean);
  if (!xs.length) return;
  const span = Math.max(...xs.map(feEnd)) - Math.min(...xs.map((x) => x.at));
  feChange(`Duplicated ${xs.length === 1 ? `“${xs[0].name}”` : `${xs.length} pieces`}`, () => {
    const made = xs.map((x) => ({ ...x, id: feId(), at: feRound(x.at + span), group: undefined }));
    FE.doc.items.push(...made); feSettle(made); FE.sel = new Set(made.map((x) => x.id));
  });
}
function feCopy() { FE.clipFrom = feProgKey(); FE.clip = [...FE.sel].map(feItem).filter(Boolean).map((x) => JSON.parse(JSON.stringify(x))); if (FE.clip.length) toast(`Copied ${FE.clip.length} piece${FE.clip.length === 1 ? "" : "s"}`); }
function fePaste() {
  if (!FE.clip?.length) return toast("Copy a piece first (⌘C)");
  const t0 = Math.min(...FE.clip.map((x) => x.at));
  feChange(`Pasted ${FE.clip.length} piece${FE.clip.length === 1 ? "" : "s"}`, () => {
    const made = FE.clip.filter((x) => feTrack(x.track)).map((x) => ({ ...x, id: feId(), at: feRound(FE.t + x.at - t0), group: undefined }));
    FE.doc.items.push(...made); feSettle(made); FE.sel = new Set(made.map((x) => x.id));
  });
}
function feDetach(x) {
  feChange(`Detached the sound of “${x.name}”`, () => {
    let t = FE.doc.tracks.find((y) => y.kind === "audio" && !y.lock && !FE.doc.items.some((z) => z.track === y.id && z.at < feEnd(x) - 0.01 && feEnd(z) > x.at + 0.01));
    if (!t) { t = { id: feNewTrackId("audio"), kind: "audio", name: "Scene sound" }; FE.doc.tracks.push(t); }
    const g = x.group || "g" + Math.random().toString(16).slice(2, 8);
    x.group = g; x.mute = true;
    const y = { id: feId(), track: t.id, src: { ...x.src }, name: `${x.name} (sound)`, at: x.at, in: x.in || 0, len: x.len, speed: feSpeed(x), volume: x.volume ?? 100, fade_in: 0, fade_out: 0, group: g, role: "clipsound", src_len: x.src_len };
    FE.doc.items.push(y);
    FE.sel = new Set([y.id]);
  });
  toast("Its sound is on a track of its own, linked to it: drag its edges to run it past the cut");
}
async function feFreeze(x) {
  const t = Math.min(Math.max(FE.t, x.at), feEnd(x) - 0.01), into = (x.in || 0) + (t - x.at) * feSpeed(x);
  let d;
  try { d = await feSend("POST", "film-editor/frame", { ...(FE.ctx.reel ? { reel: FE.ctx.reel } : { project: FE.ctx.project }), src: x.src, t: into }); } catch { return; }
  const vt = FE.doc.tracks.filter((y) => y.kind === "video"), i = vt.findIndex((y) => y.id === x.track);
  feChange(`Froze a frame of “${x.name}”`, () => {
    const at = feRound(t), free = (y) => !y.lock && !FE.doc.items.some((z) => z.track === y.id && z.at < at + 2 - 0.01 && feEnd(z) > at + 0.01);
    let up = vt.slice(0, Math.max(0, i)).reverse().find(free);   // the nearest track above that's free there (2026-12-08: never on top of another piece)
    if (!up) { up = { id: feNewTrackId("video"), kind: "video", name: `Video ${vt.length + 1}` }; FE.doc.tracks.unshift(up); }
    const y = { id: feId(), track: up.id, src: { frame: d.frame }, name: `${x.name} (still)`, at: feRound(t), in: 0, len: 2, speed: 1, volume: 100, fade_in: 0, fade_out: 0, fit: x.fit || "fit" };
    FE.doc.items.push(y); FE.sel = new Set([y.id]);
  });
}
function feNewTrackId(kind) { let n = 1; while (feTrack(`${kind[0]}${n}`)) n++; return `${kind[0]}${n}`; }
function feAddTrack(kind) {
  feChange(`Added a ${kind === "video" ? "video" : "sound"} track`, () => {
    const t = { id: feNewTrackId(kind), kind, name: kind === "video" ? `Video ${FE.doc.tracks.filter((x) => x.kind === "video").length + 1}` : `Sound ${FE.doc.tracks.filter((x) => x.kind === "audio").length + 1}` };
    if (kind === "video") FE.doc.tracks.unshift(t); else FE.doc.tracks.push(t);
  });
}

// ---- pointing at the timeline: select, move, trim, fade
const feX = (e) => e.clientX - $(".fe-canvas", FE.root).getBoundingClientRect().left;
function feSnapTo(t, skip, px = 8) {   // the nearest edge, playhead or 0 within px pixels, or t
  if (!FE.snap) return { t, at: null };
  let best = null, bd = px / FE.zoom;
  const cand = [0, FE.t];
  for (const y of FE.doc.items) if (!skip.has(y.id)) cand.push(y.at, feEnd(y));
  for (const c of cand) { const dd = Math.abs(c - t); if (dd < bd) { bd = dd; best = c; } }
  return best == null ? { t, at: null } : { t: best, at: best };
}
function feSnapLine(at) { const l = $(".fe-snapline", FE.root); l.hidden = at == null; if (at != null) l.style.left = `${at * FE.zoom}px`; }
function feLanePointer(e) {
  if (e.button !== 0) return;
  feMenuClose();
  const itEl = e.target.closest(".fe-item"), lane = e.target.closest(".fe-lane");
  if (!itEl) {   // empty space: the playhead goes there, and nothing is selected
    if (!lane) return;
    FE.sel.clear(); feSeek(Math.max(0, feX(e) / FE.zoom)); feDraw();
    return;
  }
  const x = feItem(itEl.dataset.id), track = feTrack(x.track);
  if (track.lock) { toast("That track is locked (🔒 on its left)"); return; }
  const h = e.target.dataset.h;
  if (e.shiftKey || e.metaKey) { if (FE.sel.has(x.id)) FE.sel.delete(x.id); else FE.sel.add(x.id); feDraw(); return; }
  if (!FE.sel.has(x.id)) FE.sel = new Set([x.id]);
  e.preventDefault();
  const sc = $(".fe-scroll", FE.root), x0 = feX(e), y0 = e.clientY, before = JSON.stringify(FE.doc);
  // what moves: the selected pieces and those linked to them
  const groups = new Set(FE.doc.items.filter((y) => FE.sel.has(y.id) && y.group).map((y) => y.group));
  let moving = FE.doc.items.filter((y) => FE.sel.has(y.id) || (y.group && groups.has(y.group))).filter((y) => !feTrack(y.track).lock);
  const start = new Map(moving.map((y) => [y.id, { at: y.at, in: y.in || 0, len: y.len, track: y.track, fade_in: y.fade_in || 0, fade_out: y.fade_out || 0 }]));
  let moved = false, copied = false, raf = 0, pushed = 0;
  const skip = new Set(moving.map((y) => y.id)), orig = new Map(FE.doc.items.map((y) => [y.id, y.at]));   // where every piece was (the ones made room for go back each step)
  const s0 = start.get(x.id), info = feSrcInfo(x.src), sp = feSpeed(x), room = feRoom(x);   // (2026-12-08) trims stop at the pieces beside it
  const onMove = (ev) => {
    const dx = (feX(ev) - x0) / FE.zoom;
    if (!moved && Math.abs(feX(ev) - x0) < 3 && Math.abs(ev.clientY - y0) < 3) return;
    if (!moved && !h && (ev.altKey || e.altKey) && !copied) {   // (⌥ held when pressing, or while dragging)   // ⌥-drag: move copies, leaving the pieces where they were
      copied = true;
      const copies = moving.map((y) => ({ ...JSON.parse(JSON.stringify(y)), id: feId(), group: undefined }));
      FE.doc.items.push(...copies.map((c, i) => ({ ...c, at: start.get(moving[i].id).at })));
      const ids = copies.map((c) => c.id);
      FE.doc.items.filter((y) => ids.includes(y.id)).forEach((y, i) => start.set(y.id, start.get(moving[i].id)));
      moving = FE.doc.items.filter((y) => ids.includes(y.id));
      FE.sel = new Set(ids);
    }
    moved = true;
    const free = ev.metaKey;
    if (h === "l") {   // trim its start: it starts later (or earlier, as far as its source goes)
      const minD = Math.max(-s0.at, room.lo - s0.at, Number.isFinite(info.len) && !x.loop ? -s0.in / sp : -s0.at), maxD = s0.len - 0.05;
      let t = s0.at + Math.max(minD, Math.min(maxD, dx));
      if (!free) { const s = feSnapTo(t, skip); t = Math.max(s0.at + minD, Math.min(s0.at + maxD, s.t)); feSnapLine(s.at); }
      const d = t - s0.at;
      x.at = feRound(t); x.len = feRound(s0.len - d); if (feWhat(x.src) !== "picture") x.in = feRound(Math.max(0, s0.in + d * sp));
    } else if (h === "r") {   // trim its end
      const maxL = Math.min(feMaxLenFrom(x, s0.in), room.hi - s0.at);
      let end = s0.at + Math.max(0.05, Math.min(maxL, s0.len + dx));
      if (!free) { const s = feSnapTo(end, skip); end = Math.max(s0.at + 0.05, Math.min(s0.at + maxL, s.t)); feSnapLine(s.at); }
      x.len = feRound(end - s0.at);
    } else if (h === "fi" || h === "fo") {   // a fade's length
      const v = feRound(Math.max(0, Math.min(x.len / 2, (h === "fi" ? s0.fade_in + dx : s0.fade_out - dx))));
      if (h === "fi") x.fade_in = v; else x.fade_out = v;
    } else {   // move: along the time, and the piece under the pointer to another track it fits
      let d = dx;
      const minAt = Math.min(...moving.map((y) => start.get(y.id).at));
      d = Math.max(-minAt, d);
      if (!free) {
        let best = null;
        for (const y of moving) for (const edge of [start.get(y.id).at + d, start.get(y.id).at + start.get(y.id).len + d]) {
          const s = feSnapTo(edge, skip);
          if (s.at != null && (best == null || Math.abs(s.t - edge) < Math.abs(best.dd))) best = { dd: s.t - edge, at: s.at };
        }
        if (best) d += best.dd;
        feSnapLine(best?.at ?? null);
      }
      const over = document.elementFromPoint(ev.clientX, ev.clientY)?.closest(".fe-lane");
      const to = over && feTrack(over.dataset.track);
      // to another track: when everything moving is on one track (linked pieces on two tracks stay on theirs)
      if (to && !to.lock && to.id !== x.track && moving.every((y) => y.track === x.track) && moving.every((y) => feFits(y.src, to))) moving.forEach((y) => { y.track = to.id; });
      // (2026-12-08, Ayan: "allow shifting the other clips") where other pieces are, they make room (fePushAside); with one
      // of them on a locked track, into the nearest gap that fits them all instead (else back on the track they came from)
      const sk = new Set(moving.map((y) => y.id));
      FE.doc.items.forEach((y) => { if (!sk.has(y.id) && orig.has(y.id)) y.at = orig.get(y.id); });
      for (const y of moving) y.at = feRound(Math.max(0, start.get(y.id).at + d));
      const room = fePushAside(moving, x);
      pushed = room ? room.length : 0;
      if (room?.snapped) feSnapLine(null);
      if (!room) {
        const ms = () => moving.map((y) => ({ track: y.track, at: start.get(y.id).at, len: y.len }));
        const reach = Math.max(2, ...moving.map((y) => y.len));   // a gap further than this from the pointer: back on its own track
        let fd = feFreeShift(ms(), d, sk, reach);
        if (fd == null) { moving.forEach((y) => { y.track = start.get(y.id).track; }); fd = feFreeShift(ms(), d, sk, reach) ?? feFreeShift(ms(), 0, sk, reach) ?? 0; }
        if (Math.abs(fd - d) > 1e-6) feSnapLine(null);
        for (const y of moving) y.at = feRound(Math.max(0, start.get(y.id).at + fd));
      }
    }
    cancelAnimationFrame(raf);
    raf = requestAnimationFrame(() => { feDraw(); });
    const b = sc.getBoundingClientRect();   // near an edge: scroll along
    if (ev.clientX > b.right - 30) sc.scrollLeft += 12; else if (ev.clientX < b.left + 30) sc.scrollLeft -= 12;
  };
  pointerDrag(sc, e, onMove, () => {
    feSnapLine(null);
    cancelAnimationFrame(raf);
    if (moved) {
      FE.hist.push({ label: (h === "l" || h === "r" ? `Trimmed “${x.name}”` : h ? `Changed a fade of “${x.name}”` : copied ? "Copied pieces" : `Moved ${moving.length === 1 ? `“${x.name}”` : `${moving.length} pieces`}`) + (pushed ? ` (${pushed} moved later to make room)` : ""), doc: before });
      if (pushed) toast(`Made room: ${pushed} piece${pushed === 1 ? "" : "s"} moved later (the video is ${feTime(feTotal())} now). ⌘Z puts them back.`);
      FE.fut = [];
      feDirty();
    }
    feDraw();
  });
}
function feMaxLenFrom(x, inAt) { const info = feSrcInfo(x.src); return x.loop || !Number.isFinite(info.len) || !info.len ? 1800 : Math.max(0.05, (info.len - inAt) / feSpeed(x)); }
function feRulerPointer(e) {
  const sc = $(".fe-scroll", FE.root);
  const go = (ev) => { let t = Math.max(0, feX(ev) / FE.zoom); if (FE.snap && !ev.metaKey) t = feSnapTo(t, new Set(), 6).t; feSeek(t); };
  fePause(); go(e);
  pointerDrag(sc, e, go, () => {});
}

// ---- (2026-12-08, Ayan's track functions) a track's own menu (⋯ or right-click on its header), its badges, dragging it
function feTrackBadges(t) {
  const b = [t.sync ? `<span data-tip="Sync lock on: closing a gap on a sync-locked track (⇧Delete) shifts this one too">⛓</span>` : "",
    (t.volume ?? 100) !== 100 ? `<span data-tip="Track volume">${Math.round(t.volume)}%</span>` : "",
    t.kind === "video" && (t.opacity ?? 100) !== 100 ? `<span data-tip="Track opacity">◐ ${Math.round(t.opacity)}%</span>` : ""].filter(Boolean);
  return b.length ? `<span class="fe-tbadges muted">${b.join(" ")}</span>` : "";
}
const feSameKind = (t) => FE.doc.tracks.filter((y) => y.kind === t.kind);
function feTrackMove(t, to) {   // to: its new place among the tracks of its kind (video tracks stay above sound tracks)
  const same = feSameKind(t), from = same.indexOf(t);
  to = Math.max(0, Math.min(same.length - 1, to));
  if (to === from) return;
  feChange(`Moved the track “${t.name}” ${to < from ? "up" : "down"}`, () => {
    same.splice(from, 1); same.splice(to, 0, t);
    const v = t.kind === "video" ? same : FE.doc.tracks.filter((y) => y.kind === "video"), a = t.kind === "audio" ? same : FE.doc.tracks.filter((y) => y.kind === "audio");
    FE.doc.tracks = [...v, ...a];
  });
}
function feTrackDup(t) {
  if (FE.doc.tracks.length >= 24) return toast("At most 24 tracks");
  const on = FE.doc.items.filter((x) => x.track === t.id);
  if (FE.doc.items.length + on.length > 400) return toast("At most 400 pieces on the timeline");
  feChange(`Duplicated the track “${t.name}”`, () => {
    const c = { ...JSON.parse(JSON.stringify(t)), id: feNewTrackId(t.kind), name: `${t.name} copy`.slice(0, 40) }, groups = {};
    delete c.lock;
    FE.doc.tracks.splice(FE.doc.tracks.indexOf(t) + 1, 0, c);
    const made = on.map((x) => { const y = { ...JSON.parse(JSON.stringify(x)), id: feId(), track: c.id }; if (x.group) y.group = groups[x.group] ||= "g" + Math.random().toString(16).slice(2, 8); return y; });
    FE.doc.items.push(...made); FE.sel = new Set(made.map((y) => y.id));
  });
}
function feTrackDelete(t) {
  const on = FE.doc.items.filter((x) => x.track === t.id);
  if (feSameKind(t).length < 2) return toast(`The last ${t.kind === "video" ? "video" : "sound"} track stays`);
  if (t.lock) return toast("That track is locked (🔒 on its left)");
  if (on.length && !confirm(`Delete the track “${t.name}” and its ${on.length} piece${on.length === 1 ? "" : "s"}? (⌘Z brings them back)`)) return;
  feChange(`Deleted the track “${t.name}”${on.length ? ` and ${on.length} piece${on.length === 1 ? "" : "s"}` : ""}`, () => {
    FE.doc.items = FE.doc.items.filter((x) => x.track !== t.id); FE.doc.tracks = FE.doc.tracks.filter((x) => x !== t);
    FE.solo.delete(t.id); FE.sel = new Set([...FE.sel].filter((id) => feItem(id)));
  });
}
function feSelectTrack(t, after) {   // every piece on it, or (after) everything after the playhead: on it, or on every track (t null)
  const xs = FE.doc.items.filter((x) => (!t || x.track === t.id) && !feTrack(x.track).lock && (!after || feEnd(x) > FE.t + 0.01));
  FE.sel = new Set(xs.map((x) => x.id)); feDraw();
  toast(xs.length ? `${xs.length} piece${xs.length === 1 ? "" : "s"} selected: drag one to move them all` : "Nothing there to select");
}
function feTrackMenu(t, x, y) {
  feMenuClose();
  const same = feSameKind(t), i = same.indexOf(t), n = FE.doc.items.filter((z) => z.track === t.id).length;
  const rows = [["🔢 Select all on this track", () => feSelectTrack(t, false)], ["⇥ Select everything after the playhead (this track)", () => feSelectTrack(t, true)],
    ["⇶ Select everything after the playhead (all tracks)", () => feSelectTrack(null, true)],
    [`⛓ Sync lock: ${t.sync ? "on (click to turn off)" : "off (click to turn on)"}`, () => feChange(`Sync lock ${t.sync ? "off" : "on"} for “${t.name}”`, () => { if (t.sync) delete t.sync; else t.sync = true; })],
    ...(i > 0 ? [["▲ Move the track up", () => feTrackMove(t, i - 1)]] : []), ...(i < same.length - 1 ? [["▼ Move the track down", () => feTrackMove(t, i + 1)]] : []),
    ["⧉ Duplicate the track (and its pieces)", () => feTrackDup(t)],
    ...(same.length > 1 ? [[n ? `🗑 Delete the track and its ${n} piece${n === 1 ? "" : "s"}` : "🗑 Delete the track", () => feTrackDelete(t)]] : [])];
  const m = FE.menu = Object.assign(document.createElement("div"), { className: "fe-menu fe-tm" });
  m.setAttribute("role", "menu");
  m.innerHTML = `<div class="fe-tm-h">${esc(t.name)}</div>
    <label class="fe-tm-row">🔊 Volume <input type="range" class="fe-tm-vol" min="0" max="200" step="5" value="${t.volume ?? 100}" aria-label="Track volume"><b class="fe-tm-vv">${Math.round(t.volume ?? 100)}%</b></label>
    ${t.kind === "video" ? `<label class="fe-tm-row">◐ Opacity <input type="range" class="fe-tm-op" min="0" max="100" step="5" value="${t.opacity ?? 100}" aria-label="Track opacity"><b class="fe-tm-ov">${Math.round(t.opacity ?? 100)}%</b></label>` : ""}
    <div class="fe-tm-row" role="group" aria-label="Colour">🎨 <button type="button" class="fe-tm-c" data-c="" aria-pressed="${!t.color}" aria-label="No colour" data-tip="No colour">∅</button>${Object.entries(FE_COLORS).map(([k, c]) => `<button type="button" class="fe-tm-c" data-c="${k}" aria-pressed="${t.color === k}" aria-label="${k}" data-tip="${k}" style="background:${c}"></button>`).join("")}</div>
    <div class="fe-tm-row" role="group" aria-label="Switches">${[[t.kind === "video" ? "hide" : "duck", t.kind === "video" ? "👁 Hide" : "⤵ Duck"], ["mute", "🔇 Mute"], ["solo", "🎧 Solo"], ["lock", "🔒 Lock"]].map(([k, l]) => `<button type="button" class="tog tiny fe-tm-t" data-k="${k}" aria-pressed="${k === "solo" ? FE.solo.has(t.id) : !!t[k]}">${l}</button>`).join("")}</div>
    <div class="fe-tm-row" role="group" aria-label="Height">↕ Height ${[["small", "Small"], ["", "Normal"], ["big", "Big"]].map(([k, l]) => `<button type="button" class="tog tiny fe-tm-s" data-s="${k}" aria-pressed="${(t.size || "") === k}" data-tip="⇧-click: every track">${l}</button>`).join("")}</div>
    ${rows.map(([l], k) => `<button type="button" role="menuitem" data-i="${k}"><span>${esc(l)}</span><kbd></kbd></button>`).join("")}`;
  document.body.append(m);
  onTop(m);
  m.style.left = `${Math.min(x, innerWidth - 320)}px`; m.style.top = `${Math.max(8, Math.min(y, innerHeight - m.offsetHeight - 8))}px`;
  $$("button[data-i]", m).forEach((b) => b.onclick = () => { feMenuClose(); rows[b.dataset.i][1](); });
  const slide = (cls, k, label, out) => { const s = $(cls, m); if (!s) return;
    const was = t[k];   // put back before the change is kept, so ⌘Z returns to it
    s.oninput = () => { $(out, m).textContent = `${s.value}%`; t[k] = Number(s.value); feSync(false); };   // heard / seen while it moves
    s.onchange = () => { const v = Number(s.value); if (was == null) delete t[k]; else t[k] = was;
      feChange(`${label} of “${t.name}”: ${v}%`, () => { if (v === 100) delete t[k]; else t[k] = v; }, { draw: false }); feDraw(); }; };
  slide(".fe-tm-vol", "volume", "Volume", ".fe-tm-vv"); slide(".fe-tm-op", "opacity", "Opacity", ".fe-tm-ov");
  $$(".fe-tm-c", m).forEach((b) => b.onclick = () => { feMenuClose(); feChange(`Colour of “${t.name}”`, () => { if (b.dataset.c) t.color = b.dataset.c; else delete t.color; }); });
  $$(".fe-tm-t", m).forEach((b) => b.onclick = () => { feMenuClose(); const k = b.dataset.k;   // the header's switches (a small track shows only its menu button)
    if (k === "solo") { if (FE.solo.has(t.id)) FE.solo.delete(t.id); else FE.solo.add(t.id); feDraw(); feSync(false); return; }
    feChange(`${t[k] ? "Turned off" : "Turned on"} ${k} on “${t.name}”`, () => { if (t[k]) delete t[k]; else t[k] = true; }); });
  $$(".fe-tm-s", m).forEach((b) => b.onclick = (e) => { feMenuClose(); const all = e.shiftKey;
    feChange(all ? "Height of every track" : `Height of “${t.name}”`, () => (all ? FE.doc.tracks : [t]).forEach((y) => { if (b.dataset.s) y.size = b.dataset.s; else delete y.size; })); });
  setTimeout(() => addEventListener("pointerdown", feMenuAway, true));
}
function feTrackDrag(e, t, h) {   // drag a track's header up or down to move it among the tracks of its kind
  if (e.button !== 0 || e.target.closest("input, button")) return;
  const list = $(".fe-head-list", FE.root), y0 = e.clientY;
  let moved = false, to = feSameKind(t).indexOf(t);
  const marks = () => $$(".fe-head", list).forEach((x) => x.classList.remove("fe-drop-above", "fe-drop-below"));
  pointerDrag(h, e, (ev) => {
    if (!moved && Math.abs(ev.clientY - y0) < 6) return;
    moved = true; h.classList.add("fe-tdrag"); marks();
    const same = feSameKind(t), heads = same.map((y) => $(`.fe-head[data-track="${CSS.escape(y.id)}"]`, list));
    to = heads.findIndex((x) => ev.clientY < x.getBoundingClientRect().top + x.offsetHeight / 2);
    if (to < 0) to = same.length;
    const from = same.indexOf(t);
    if (to > from) to--;   // its own place doesn't count
    const mark = heads[to >= from ? Math.min(to + 1, heads.length) - 1 : to];
    if (mark && to !== from) mark.classList.add(to > from ? "fe-drop-below" : "fe-drop-above");
  }, () => { h.classList.remove("fe-tdrag"); marks(); if (moved) feTrackMove(t, to); });
}

// ---- the right-click menu
function feContext(e) {
  const itEl = e.target.closest(".fe-item");
  if (!itEl) return;
  e.preventDefault();
  const x = feItem(itEl.dataset.id);
  if (!FE.sel.has(x.id)) { FE.sel = new Set([x.id]); feDraw(); }
  const what = feWhat(x.src), t = feTrack(x.track), info = feSrcInfo(x.src);
  const rows = [["✂ Split at the playhead", "S", feSplit], ["🗑 Delete", "Delete", () => feDelete(false)], ["⇤ Delete and close the gap", "⇧Delete", () => feDelete(true)],
    ["⧉ Duplicate", "⌘D", feDuplicate], ["📋 Copy", "⌘C", feCopy],
    ...(t.kind === "video" && what !== "picture" && info.sound && !x.mute ? [["🔊 Detach its sound", "", () => feDetach(x)]] : []),
    ...(t.kind === "video" && what !== "picture" ? [["❄ Freeze frame", "", () => feFreeze(x)]] : []),
    ["◢ Fade in and out (0.5 s)", "", () => feChange(`Faded “${x.name}”`, () => [...FE.sel].map(feItem).forEach((y) => { y.fade_in = Math.min(0.5, y.len / 2); y.fade_out = Math.min(0.5, y.len / 2); }))],
    ["◻ No fades", "", () => feChange(`Took the fades off “${x.name}”`, () => [...FE.sel].map(feItem).forEach((y) => { y.fade_in = 0; y.fade_out = 0; }))],
    ...(FE.sel.size > 1 ? [["🔗 Link them", "", () => feChange("Linked pieces", () => { const g = "g" + Math.random().toString(16).slice(2, 8); [...FE.sel].map(feItem).forEach((y) => { y.group = g; }); })]] : []),
    ...(x.group ? [["⛓ Unlink", "", () => feChange("Unlinked pieces", () => { const g = x.group; FE.doc.items.forEach((y) => { if (y.group === g) delete y.group; }); })]] : []),
    ...(what === "picture" ? [] : [0.5, 1, 1.5, 2].map((v) => [`⏩ Speed ${v}×`, "", () => feChange(`Speed ${v}× for “${x.name}”`, () => { const end = (x.in || 0) + x.len * feSpeed(x); x.speed = v; x.len = feRound(Math.max(0.04, (end - (x.in || 0)) / v)); })]))];
  feMenuClose();
  const m = FE.menu = Object.assign(document.createElement("div"), { className: "fe-menu" });
  m.setAttribute("role", "menu");
  m.innerHTML = rows.map(([l, k], i) => `<button type="button" role="menuitem" data-i="${i}"><span>${esc(l)}</span><kbd>${esc(k)}</kbd></button>`).join("");
  document.body.append(m);
  onTop(m);
  m.style.left = `${Math.min(e.clientX, innerWidth - 240)}px`; m.style.top = `${Math.min(e.clientY, innerHeight - m.offsetHeight - 8)}px`;
  $$("button", m).forEach((b) => b.onclick = () => { feMenuClose(); rows[b.dataset.i][2](); });
  setTimeout(() => addEventListener("pointerdown", feMenuAway, true));
}
function feMenuAway(e) { if (!FE.menu?.contains(e.target)) feMenuClose(); }
function feMenuClose() { FE.menu?.remove(); FE.menu = null; removeEventListener("pointerdown", feMenuAway, true); }

// ---- playing: each piece's own video, picture or sound element, kept in step with the playhead
function feSeek(t) { FE.t = Math.max(0, Math.min(t, Math.max(feTotal(), 0))); feHead(); feSync(true); feFollow(); }
function feFollow() { const sc = $(".fe-scroll", FE.root), x = FE.t * FE.zoom; if (x < sc.scrollLeft + 20 || x > sc.scrollLeft + sc.clientWidth - 40) sc.scrollLeft = Math.max(0, x - sc.clientWidth * 0.3); }
function fePlay() {
  if (FE.t >= feTotal() - 0.02) FE.t = 0;
  FE.playing = true; FE.t0 = FE.t; FE.p0 = performance.now();
  $(".fe-play", FE.root).textContent = "⏸";
  const tick = () => {
    if (!FE.playing || !FE.root) return;
    FE.t = FE.t0 + (performance.now() - FE.p0) / 1000;
    if (FE.t >= feTotal()) { FE.t = feTotal(); fePause(); feHead(); return; }
    feHead(); feSync(false); feFollow();
    FE.raf = requestAnimationFrame(tick);
  };
  feSync(true);
  FE.raf = requestAnimationFrame(tick);
}
function fePause() {
  FE.playing = false; cancelAnimationFrame(FE.raf); feHandles();
  if (FE.root) $(".fe-play", FE.root).textContent = "▶";
  for (const el of FE.els.values()) if (el.pause) el.pause();
}
function feSync(seek) {
  if (!FE.root) return;
  const scr = $(".fe-screen", FE.root), t = FE.t, order = FE.doc.tracks.map((x) => x.id), live = new Set();
  for (const x of FE.doc.items) {
    const tr = feTrack(x.track);
    if (!tr || x.missing) continue;
    const on = t >= x.at && t < feEnd(x) && (tr.kind === "video" ? !tr.hide : !tr.mute);
    const near = t >= x.at - 2 && t < feEnd(x) + 0.5;   // made ready a little before it's needed
    const info = feSrcInfo(x.src), what = feWhat(x.src);
    if (!near || !info.url) continue;
    live.add(x.id);
    let el = FE.els.get(x.id);
    const kind = tr.kind === "audio" ? "audio" : what === "picture" ? "img" : "video";
    if (!el || el.tagName.toLowerCase() !== kind || el.dataset.src !== info.url) {
      if (el) feDropEl(el);
      el = document.createElement(kind);
      el.dataset.src = info.url;
      if (kind !== "img") { el.preload = "auto"; el.playsInline = true; }
      el.src = info.url;
      el.className = "fe-layer";
      if (kind !== "audio") {   // (2026-12-08) in a box of its own (its place on the frame) and a region (what shows of it, in its shape)
        const w = Object.assign(document.createElement("div"), { className: "fe-lw" }), rg = Object.assign(document.createElement("div"), { className: "fe-lr" });
        rg.append(el); w.append(rg); scr.append(w); el._w = w;
        el.addEventListener(kind === "img" ? "load" : "loadedmetadata", () => { if (FE.root) feSync(false); });
      } else el.hidden = true;
      FE.els.set(x.id, el);
    }
    const local = t - x.at, sp = feSpeed(x);
    const fin = Math.min(x.fade_in || 0, x.len / 2), fout = Math.min(x.fade_out || 0, x.len / 2);   // capped at half the piece, as the export does
    const fade = Math.min(1, fin > 0 ? local / fin : 1, fout > 0 ? (feEnd(x) - t) / fout : 1);
    if (kind !== "audio") {
      const w = el._w;
      w.style.display = on ? "" : "none";
      w.style.zIndex = String(100 - order.indexOf(x.track));
      w.style.opacity = on ? String(Math.max(0, fade) * (tr.opacity ?? 100) / 100) : "0";
      feLayerGeo(el, x);
    }
    if (kind === "img") continue;
    const sound = (kind === "audio" ? true : !x.mute && !tr.mute) && (!FE.solo.size || FE.solo.has(tr.id));   // (2026-12-08) 🎧 solo
    el.muted = !sound;
    if (sound) el.volume = Math.max(0, Math.min(1, (x.volume ?? 100) / 100 * (tr.volume ?? 100) / 100 * Math.max(0, fade)));
    let want = (x.in || 0) + local * sp;
    if (x.loop && el.duration > 0) want %= el.duration;
    el.playbackRate = sp;
    if (on && FE.playing) {
      if (seek || el.paused || Math.abs(el.currentTime - want) > 0.25) { try { el.currentTime = Math.max(0, want); } catch { /* not loaded yet */ } }
      if (el.paused) el.play().catch(() => {});
    } else {
      if (!el.paused) el.pause();
      if (on && seek) { try { el.currentTime = Math.max(0, want); } catch { /* not loaded yet */ } }
    }
  }
  for (const [id, el] of FE.els) if (!live.has(id)) { feDropEl(el); FE.els.delete(id); }
  feHandles();
}
function feDropEl(el) {   // (2026-12-08) a picture is only taken off; a sound or video also lets its file go
  if (el.tagName === "IMG") el.remove(); else dropMedia(el, true);
  el._w?.remove();
}

// ---- (2026-12-08, Ayan: "drag to re position + allow size adjustment of videos on the editor screen, maybe even crop in
// different shapes") a piece on a video track: its place and size on the frame (box: fractions of it; none = the whole
// frame), its edges cut off (crop: fractions of its own picture) and a shape. Drawn the way the export makes it
// (FilmEditor.geo and shape): fit = all of what's left shows in its box, fill = it covers its box.
const FE_SHAPES = [["rect", "▭ Rectangle"], ["rounded", "▢ Rounded"], ["circle", "◯ Circle / oval"], ["heart", "♥ Heart"], ["star", "★ Star"], ["diamond", "◆ Diamond"]];
const fePlaced = (x) => !!(x.box || x.crop || (x.shape && x.shape !== "rect"));
const feBox = (x) => x.box || { x: 0, y: 0, w: 1, h: 1 };
function feGeo(x, W, H, sw, sh) {   // in px of a frame W × H: the region (rx, ry, rw, rh) and the picture in it (mx, my, mw, mh)
  const b = feBox(x), c = x.crop || {}, l = c.l || 0, t = c.t || 0, cw = sw * (1 - l - (c.r || 0)), ch = sh * (1 - t - (c.b || 0));
  const bx = b.x * W, by = b.y * H, bw = b.w * W, bh = b.h * H;
  if (x.fit === "fill") { const k = Math.max(bw / cw, bh / ch); return { rx: bx, ry: by, rw: bw, rh: bh, mw: sw * k, mh: sh * k, mx: (bw - cw * k) / 2 - l * sw * k, my: (bh - ch * k) / 2 - t * sh * k }; }
  const k = Math.min(bw / cw, bh / ch), rw = cw * k, rh = ch * k;
  return { rx: bx + (bw - rw) / 2, ry: by + (bh - rh) / 2, rw, rh, mw: sw * k, mh: sh * k, mx: -l * sw * k, my: -t * sh * k };
}
function feShapePath(shape, w, h) {   // the same points as FilmEditor.shape
  const P = (a, b) => `${(a * w).toFixed(1)} ${(b * h).toFixed(1)}`;
  if (shape === "diamond") return `M${P(0.5, 0)}L${P(1, 0.5)}L${P(0.5, 1)}L${P(0, 0.5)}Z`;
  if (shape === "star") { let d = ""; for (let k = 0; k < 10; k++) { const a = (-90 + 36 * k) * Math.PI / 180, r = k % 2 ? 0.2 : 0.5; d += `${k ? "L" : "M"}${P(0.5 + r * Math.cos(a), 0.55 + r * Math.sin(a))}`; } return d + "Z"; }
  if (shape === "heart") return `M${P(.5, .95)}C${P(.2, .72)} ${P(0, .55)} ${P(0, .32)}C${P(0, .14)} ${P(.14, .02)} ${P(.3, .02)}C${P(.4, .02)} ${P(.47, .08)} ${P(.5, .17)}C${P(.53, .08)} ${P(.6, .02)} ${P(.7, .02)}C${P(.86, .02)} ${P(1, .14)} ${P(1, .32)}C${P(1, .55)} ${P(.8, .72)} ${P(.5, .95)}Z`;
  return "";
}
function feLayerGeo(el, x) {
  const rg = el.parentElement, scr = $(".fe-screen", FE.root);
  if (!fePlaced(x)) { rg.style.cssText = ""; el.style.cssText = `object-fit:${x.fit === "fill" ? "cover" : "contain"}`; return; }
  const sw = el.videoWidth || el.naturalWidth, sh = el.videoHeight || el.naturalHeight;
  if (!sw || !sh) { rg.style.visibility = "hidden"; return; }
  const g = feGeo(x, scr.clientWidth, scr.clientHeight, sw, sh), sp = x.shape || "rect", r = Math.max(0, Math.min(0.5, x.round ?? 0.12)) * Math.min(g.rw, g.rh);
  const clip = sp === "circle" ? "clip-path:ellipse(50% 50% at 50% 50%);" : ["heart", "star", "diamond"].includes(sp) ? `clip-path:path("${feShapePath(sp, g.rw, g.rh)}");` : sp === "rounded" ? `border-radius:${r.toFixed(1)}px;` : "";
  rg.style.cssText = `left:${g.rx}px;top:${g.ry}px;width:${g.rw}px;height:${g.rh}px;right:auto;bottom:auto;${clip}`;
  el.style.cssText = `left:${g.mx}px;top:${g.my}px;width:${g.mw}px;height:${g.mh}px;max-width:none;max-height:none;object-fit:fill`;
}
// the handles on the screen for the one selected piece on a video track while it shows: drag it to move it, its corners
// and edges to size it (⇧ keeps its shape); in ✂ Crop, its edges cut it instead
function feHandles() {
  const scr = FE.root && $(".fe-screen", FE.root);
  if (!scr) return;
  let hb = $(".fe-hbox", scr);
  const x = FE.sel.size === 1 ? feItem([...FE.sel][0]) : null, tr = x && feTrack(x.track);
  const show = x && tr && tr.kind === "video" && !tr.hide && !tr.lock && !x.missing && FE.t >= x.at && FE.t < feEnd(x) && !FE.playing;
  if (!show) { hb?.remove(); return; }
  if (!hb) {
    hb = Object.assign(document.createElement("div"), { className: "fe-hbox" });
    hb.innerHTML = ["nw", "n", "ne", "e", "se", "s", "sw", "w"].map((k) => `<i data-hh="${k}" class="${k}"></i>`).join("");
    hb.addEventListener("pointerdown", feHandleDown);
    scr.append(hb);
  }
  const W = scr.clientWidth, H = scr.clientHeight, crop = FE.hm === "crop", el = FE.els.get(x.id);
  let r = (() => { const b = feBox(x); return { rx: b.x * W, ry: b.y * H, rw: b.w * W, rh: b.h * H }; })();
  if (crop && el && (el.videoWidth || el.naturalWidth)) r = feGeo(x, W, H, el.videoWidth || el.naturalWidth, el.videoHeight || el.naturalHeight);
  hb.dataset.id = x.id;
  hb.classList.toggle("crop", crop);
  hb.style.cssText = `left:${r.rx}px;top:${r.ry}px;width:${r.rw}px;height:${r.rh}px`;
  hb.dataset.tip = crop ? "Drag an edge to cut that side off (✂ Crop, in its settings: back to ✥ Move and size)" : "Drag to move it; drag a corner or edge to size it (⇧ keeps its shape). Its settings on the right: place, crop and shape";
}
function feHandleDown(e) {
  if (e.button !== 0) return;
  const hb = e.currentTarget, x = feItem(hb.dataset.id), scr = $(".fe-screen", FE.root);
  if (!x) return;
  e.preventDefault(); e.stopPropagation();
  const k = e.target.dataset.hh || "", W = scr.clientWidth, H = scr.clientHeight, x0 = e.clientX, y0 = e.clientY, before = JSON.stringify(FE.doc);
  const b0 = { ...feBox(x) }, c0 = { l: 0, t: 0, r: 0, b: 0, ...(x.crop || {}) }, crop = FE.hm === "crop", rect0 = hb.getBoundingClientRect();
  let moved = false;
  const snap = (v, marks, px, size) => { for (const m of marks) if (Math.abs(v - m) * size < px) return m; return v; };
  pointerDrag(hb, e, (ev) => {
    const dx = (ev.clientX - x0) / W, dy = (ev.clientY - y0) / H;
    if (!moved && Math.abs(ev.clientX - x0) + Math.abs(ev.clientY - y0) < 3) return;
    moved = true;
    if (crop) {   // an edge cuts its side: the share of the picture that's left, by how far it moved over what shows
      if (!k) return;
      const fx = (ev.clientX - x0) / Math.max(1, rect0.width) * (1 - c0.l - c0.r), fy = (ev.clientY - y0) / Math.max(1, rect0.height) * (1 - c0.t - c0.b), c = { ...c0 };
      if (k.includes("w")) c.l = Math.max(0, Math.min(0.9, 0.95 - c0.r, c0.l + fx));
      if (k.includes("e")) c.r = Math.max(0, Math.min(0.9, 0.95 - c0.l, c0.r - fx));
      if (k.includes("n")) c.t = Math.max(0, Math.min(0.9, 0.95 - c0.b, c0.t + fy));
      if (k.includes("s")) c.b = Math.max(0, Math.min(0.9, 0.95 - c0.t, c0.b - fy));
      for (const q of ["l", "t", "r", "b"]) c[q] = Math.round(c[q] * 1000) / 1000;
      if (c.l || c.t || c.r || c.b) x.crop = c; else delete x.crop;
    } else {
      const b = { ...b0 };
      if (!k) { b.x = b0.x + dx; b.y = b0.y + dy;   // moved: its edges and middle stick to the frame's
        if (!ev.metaKey) { b.x = snap(b.x, [0, 0.5 - b.w / 2, 1 - b.w], 8, W); b.y = snap(b.y, [0, 0.5 - b.h / 2, 1 - b.h], 8, H); } }
      else {
        if (k.includes("w")) { b.x = Math.min(b0.x + b0.w - 0.05, b0.x + dx); b.w = b0.x + b0.w - b.x; }
        if (k.includes("e")) b.w = Math.max(0.05, b0.w + dx);
        if (k.includes("n")) { b.y = Math.min(b0.y + b0.h - 0.05, b0.y + dy); b.h = b0.y + b0.h - b.y; }
        if (k.includes("s")) b.h = Math.max(0.05, b0.h + dy);
        if (ev.shiftKey && k.length === 2) {   // a corner with ⇧: its shape kept
          const s = Math.max(b.w / b0.w, b.h / b0.h);
          b.w = b0.w * s; b.h = b0.h * s;
          if (k.includes("w")) b.x = b0.x + b0.w - b.w;
          if (k.includes("n")) b.y = b0.y + b0.h - b.h;
        }
      }
      b.x = Math.max(-1, Math.min(1.9, b.x)); b.y = Math.max(-1, Math.min(1.9, b.y)); b.w = Math.min(3, b.w); b.h = Math.min(3, b.h);
      for (const q of ["x", "y", "w", "h"]) b[q] = Math.round(b[q] * 1000) / 1000;
      if (b.x === 0 && b.y === 0 && b.w === 1 && b.h === 1) delete x.box; else x.box = b;
    }
    feSync(false);
  }, () => {
    if (!moved) return;
    FE.hist.push({ label: crop ? `Cropped “${x.name}”` : k ? `Sized “${x.name}”` : `Moved “${x.name}” on the screen`, doc: before });
    if (FE.hist.length > 150) FE.hist.shift();
    FE.fut = [];
    feDirty(); feInsp();
  });
}
function feCut(dir) {
  const ts = [...new Set(FE.doc.items.flatMap((x) => [x.at, feEnd(x)]).concat(0))].sort((a, b) => a - b);
  const t = dir > 0 ? ts.find((v) => v > FE.t + 0.001) : [...ts].reverse().find((v) => v < FE.t - 0.001);
  if (t != null) { fePause(); feSeek(t); }
}

// ---- keys (only while the editor is open, and not while typing in a box)
function feKey(e) {
  if (!FE.root) return;
  const tag = document.activeElement?.tagName, typingIn = ["INPUT", "TEXTAREA", "SELECT"].includes(tag) && document.activeElement.type !== "range" && document.activeElement.type !== "checkbox";
  if (document.querySelector("#modal[open]")) return;
  const k = e.key, cmd = e.metaKey || e.ctrlKey;
  if (k === "Escape") { if (FE.menu) feMenuClose(); else if (typingIn) document.activeElement.blur(); else if (FE.sel.size) { FE.sel.clear(); feDraw(); } e.stopPropagation(); return; }
  if (typingIn) return;
  // (code review 2026-12-08 #43) a focused piece: Enter or Space selects it; a focused slider keeps its arrows, and a
  // focused button its Space and Enter
  const act = document.activeElement;
  if (!cmd && act?.classList?.contains("fe-item") && FE.root.contains(act) && (k === "Enter" || k === " ")) {
    const id = act.dataset.id, x = feItem(id);
    e.preventDefault(); e.stopPropagation();
    if (!x) return;
    if (feTrack(x.track).lock) { toast("That track is locked (🔒 on its left)"); return; }
    if (e.shiftKey) { if (FE.sel.has(id)) FE.sel.delete(id); else FE.sel.add(id); } else FE.sel = new Set([id]);
    feDraw();
    $(`.fe-item[data-id="${CSS.escape(id)}"]`, FE.root)?.focus();
    return;
  }
  if (!cmd && act && act !== document.body && !act.classList?.contains("fe-item")) {
    if (act.type === "range" && /^(Arrow|Home$|End$|Page)/.test(k)) return;
    if ((k === " " || k === "Enter") && (act.matches?.("button, a[href], summary, [role=button], input[type=checkbox], input[type=radio]"))) return;
  }
  const did = (() => {
    if (cmd && k.toLowerCase() === "z") { feUndo(e.shiftKey); return true; }
    if (cmd && k.toLowerCase() === "y") { feUndo(true); return true; }
    if (cmd && k.toLowerCase() === "b") { feSplit(); return true; }
    if (cmd && k.toLowerCase() === "d") { feDuplicate(); return true; }
    if (cmd && k.toLowerCase() === "c") { feCopy(); return true; }
    if (cmd && k.toLowerCase() === "v") { fePaste(); return true; }
    if (cmd && k.toLowerCase() === "a") { FE.sel = new Set(FE.doc.items.filter((x) => !feTrack(x.track).lock).map((x) => x.id)); feDraw(); return true; }
    if (cmd) return false;
    if (k === " " || k.toLowerCase() === "k") { if (k === " " || FE.playing) { FE.playing ? fePause() : fePlay(); } return true; }
    if (k.toLowerCase() === "l") { if (!FE.playing) fePlay(); return true; }
    if (k.toLowerCase() === "j") { fePause(); feSeek(FE.t - 1); return true; }
    if (k.toLowerCase() === "s") { feSplit(); return true; }
    if (k.toLowerCase() === "n") { FE.snap = !FE.snap; $(".fe-snap", FE.root).setAttribute("aria-pressed", FE.snap); toast(FE.snap ? "Snap on" : "Snap off"); return true; }
    if (k === "Delete" || k === "Backspace") { feDelete(e.shiftKey); return true; }
    if (k === "Home") { feSeek(0); return true; }
    if (k === "End") { feSeek(feTotal()); return true; }
    if (k === "ArrowUp") { feCut(-1); return true; }
    if (k === "ArrowDown") { feCut(1); return true; }
    if (k === "ArrowLeft" || k === "ArrowRight") {
      const step = (e.shiftKey ? 1 : FE_FRAME) * (k === "ArrowLeft" ? -1 : 1);
      if (e.altKey && FE.sel.size) {   // (2026-12-08) only into free room
        const xs = [...FE.sel].map(feItem).filter((x) => x && !feTrack(x.track).lock), sk = new Set(xs.map((x) => x.id));
        if (!xs.length) return true;
        if (xs.some((x) => x.at + step < -1e-6) || xs.some((x) => feClash(x.track, x.at + step, x.len, sk))) { toast("No room there: another piece is in the way"); return true; }
        feChange("Nudged pieces", () => xs.forEach((x) => { x.at = feRound(Math.max(0, x.at + step)); })); return true;
      }
      fePause(); feSeek(FE.t + step); return true;
    }
    if (k === "+" || k === "=") { feZoomBy(1.4); return true; }
    if (k === "-" || k === "_") { feZoomBy(1 / 1.4); return true; }
    if (k === "Z" && e.shiftKey) { feFit(); return true; }
    return false;
  })();
  if (did) { e.preventDefault(); e.stopPropagation(); }
}
function feKeysHelp() {
  const rows = [["Space / K", "Play or pause"], ["L", "Play"], ["J", "Back 1 s"], ["← →", "A frame back or on (⇧: a second)"], ["↑ ↓", "The previous or next cut"], ["Home / End", "The start or the end"],
    ["S or ⌘B", "Split at the playhead"], ["Delete", "Delete the selected pieces"], ["⇧Delete", "Delete and close the gap"], ["⌘D", "Duplicate"], ["⌘C / ⌘V", "Copy, paste at the playhead"],
    ["⌥ ← →", "Nudge the selected pieces a frame (⇧: a second)"], ["⌥-drag", "Move a copy"], ["⌘-drag", "Move without snapping"], ["N", "Snap on or off"], ["⌘A", "Select everything"],
    ["⌘Z / ⇧⌘Z", "Undo, redo"], ["+ / −", "Zoom in or out"], ["⌘ + scroll", "Zoom where the pointer is"], ["⇧Z", "Fit the whole video"], ["Esc", "Select nothing"]];
  modal(`<h2>⌨ Film editor keys</h2><table class="fe-keytable">${rows.map(([k, w]) => `<tr><td><kbd>${esc(k)}</kbd></td><td>${esc(w)}</td></tr>`).join("")}</table>
    <div class="row" style="margin-top:14px;justify-content:flex-end"><button value="cancel" formnovalidate>OK</button></div>`, () => {}, { nodirty: true });
}

// ---- exporting
async function feExport() {
  if (FE.busy) return;
  await feSave();
  if (FE.dirty) return;
  fePause();
  FE.busy = "export";
  const btn = $(".fe-export", FE.root);
  btn.disabled = true;
  const key = feProgKey(), poll = setInterval(async () => { const p = await fetch(`/api/film-editor/progress/${key}`).then((r) => r.json()).catch(() => null);
    if (p?.now && FE.root) btn.textContent = `⏳ ${p.now} ${Math.round(p.percent || 0)}%`; }, 600);
  btn.textContent = "⏳ Exporting…";
  try {
    const d = await feSend("POST", `${fePath()}/export`, FE.ctx.project ? { reveal: true } : {});
    if (FE.ctx.reel) { FE.post = d.post; FE.compiled = d.reel?.final_compiled || FE.compiled; toast("Exported: the Final video is now this edit (the compiled one is kept)"); refresh(true); }
    else toast(`Exported ${feTime(d.duration)}: shown in Finder`);
    if (d.warning) errorBox(`⚠ ${d.warning}`);   // (code review 2026-12-08 #49) pieces whose file is gone, left out
  } catch { /* the error was shown */ }
  finally { clearInterval(poll); FE.busy = ""; if (FE.root) { btn.disabled = false; btn.textContent = "⬇ Export"; feInsp(); } }
}
// (2026-12-08) 💾 Save: the edit made into a video of its own, kept as a version (the Final video doesn't change)
function feSaveVersion() {
  if (FE.busy) return;
  modal(`<h2>💾 Save this edit as a video</h2><div class="muted" style="font-size:13px">It's kept as a version of its own: the video's timeline → 🎞 Post production video. The Final video (the one that's posted) doesn't change.</div>
    <label>Name<input name="name" maxlength="80" autofocus placeholder="Version ${(FE.saves || []).length + 1}"></label>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button type="button" class="ghost" value="cancel" formnovalidate>Cancel</button><button>💾 Save</button></div>`,
  (f) => { feSaveVersionRun(String(f.get("name") || "").trim()); }, { nodirty: true });   // the pop-up closes at once: its progress is on the button
  $("#modal-body input[name=name]")?.focus();
}
async function feSaveVersionRun(name) {
  await feSave();
  if (FE.dirty || FE.busy) return;
  fePause();
  FE.busy = "save";
  const btn = $(".fe-savev", FE.root);
  btn.disabled = true; btn.textContent = "⏳ Saving…";
  const poll = setInterval(async () => { const p = await fetch(`/api/film-editor/progress/${feProgKey()}`).then((r) => r.json()).catch(() => null);
    if (p?.now && FE.root) btn.textContent = `⏳ ${p.now} ${Math.round(p.percent || 0)}%`; }, 600);
  try {
    const d = await feSend("POST", `${fePath()}/save`, { name });
    FE.saves = d.reel?.post_saves || FE.saves;
    toast(`Saved “${d.save.name}”: the video's timeline → 🎞 Post production video`);
    if (d.warning) errorBox(`⚠ ${d.warning}`);
    refresh(true);
  } catch { /* the error was shown */ }
  finally { clearInterval(poll); FE.busy = ""; if (FE.root) { btn.disabled = false; btn.textContent = "💾 Save"; } }
}
async function feUse(edited) {
  try { const d = await feSend("POST", `${fePath()}/use`, { edited }); FE.post = d.reel?.post || FE.post; FE.compiled = d.reel?.final_compiled || null; toast(edited ? "The Final video is the edited one" : "The Final video is the compiled one again"); refresh(true); feInsp(); } catch { /* shown */ }
}
async function feReset() {
  if (!confirm("Forget these edits and lay the video out again as Compile joins it? (Your last export stays until you export again.)")) return;
  try { await feSend("DELETE", fePath()); } catch { return; }
  FE.dirty = false;
  filmEditor(FE.ctx);
}

// ---- its own page (/addon/film-editor): projects of any files, and the studio's videos
async function filmEditorPage(main) {
  const alone = document.documentElement.classList.contains("alone");
  main.innerHTML = `<div class="card"><div class="row between"><h2 style="margin:0">🎞 Film editor</h2><button type="button" class="fep-new">＋ New project</button></div><div class="muted" style="font-size:12px;margin-top:4px">Videos are cut and saved with FFmpeg.</div>
    <div class="muted" style="margin-top:6px">Edit videos on a timeline: bring in videos, sounds and pictures from your Mac, trim, split and move them, fade them, change their speed and volume, then export an mp4. Everything runs on this Mac (ffmpeg).${alone ? " What you make is kept in this folder's user-data/." : " A studio video's post production opens from its Final video → 🎞 Post production."}</div></div>
    <div class="card"><h3 style="margin:0 0 8px">Projects</h3><div class="fep-list muted">Loading…</div></div>`;
  $(".fep-new", main).onclick = () => modal(`<h2>＋ New film editor project</h2><label>Name<input name="name" maxlength="120" placeholder="My film"></label>
      <label>Shape<select name="ratio"><option value="vertical">Vertical 9:16 (Reels, Shorts)</option><option value="landscape">Landscape 16:9</option><option value="square">Square 1:1</option><option value="portrait">Portrait 4:5</option></select></label>
      <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button type="button" class="ghost" value="cancel" formnovalidate>Cancel</button><button>Make it</button></div>`,
    async (f) => { const d = await feSend("POST", "film-editor/projects", { name: String(f.get("name") || "").trim() || "My film", ratio: f.get("ratio") }); filmEditor({ project: d.id }); }, { nodirty: true });
  let d;
  try { d = await feGet("film-editor/projects"); } catch { return; }
  const list = $(".fep-list", main);
  if (!list) return;
  list.classList.toggle("muted", !d.projects.length);
  list.innerHTML = d.projects.length ? d.projects.map((p) => `<div class="row fep-row"><b style="flex:1">${esc(p.name)}</b><span class="muted">${p.w}×${p.h} · ${p.items} piece${p.items === 1 ? "" : "s"}${p.changed ? ` · ${esc(fmtDate(p.changed))}` : ""}</span>
      <button type="button" class="ghost small fep-open" data-id="${esc(p.id)}">🎞 Open</button><button type="button" class="ghost small icon-only fep-del" data-id="${esc(p.id)}" data-tip="Move it to Recently deleted" aria-label="Delete">🗑</button></div>`).join("")
    : "No projects yet: ＋ New project.";
  $$(".fep-open", list).forEach((b) => b.onclick = () => filmEditor({ project: b.dataset.id }));
  $$(".fep-del", list).forEach((b) => b.onclick = async () => { if (!confirm("Move this project (its edit and the files brought into it) to Recently deleted?")) return; await feSend("DELETE", `film-editor/projects/${b.dataset.id}`).catch(() => {}); filmEditorPage(main); });
}

// What the studio's page calls (2026-12-08)
ADDONS["film-editor"] = { open: filmEditor, page: filmEditorPage };
