// ---- the layout
// (2026-12-24, owner) the top bar's buttons are symbols: what each does is its hover label, and its name for a screen reader
const feSymBtn = (cls, ic, tip, more = "", look = "ghost") => `<button type="button" class="${look} icon-only fe-sym ${cls}" data-tip="${esc(tip)}" aria-label="${esc(tip.split(/[:(]/)[0].trim())}" ${more}>${lineIcon(ic, 18)}</button>`;
function feLayout() {
  const d = FE.doc, ratio = `${d.w} / ${d.h}`;
  FE.root.innerHTML = `<div class="fe-top">
      <button type="button" class="ghost small icon-only fe-close" data-tip="Close the film editor (it's saved as you go)" aria-label="Close">✕</button>
      <span class="desk-name">🎞 Film editor</span>
      <span class="fe-saved muted" role="status">✓ Saved</span>
      ${feSymBtn("fe-undo", "undo", "Undo")}${feSymBtn("fe-redo", "redo", "Redo")}
      <span class="fe-sep"></span>
      ${feSymBtn("fe-add", "plus", "Add scenes, voices, sounds, pictures, videos or files from your Mac", `aria-haspopup="dialog" aria-expanded="false"`)}
      ${feSymBtn("fe-split", "scissors", "Split at the playhead (S or ⌘B): the selected pieces, or every piece under the playhead when none is selected")}
      ${feSymBtn("fe-del", "trash", "Delete the selected pieces (Delete). ⇧Delete closes the gap they leave")}
      ${feSymBtn("fe-snap", "magnet", "Snap (N): pieces stick to the playhead and to other pieces' edges. Hold ⌘ while dragging to move freely", `aria-pressed="${FE.snap}"`, "tog")}
      <span class="grow"></span>
      ${FE.ctx.reel ? feSymBtn("fe-reset", "restart", "Start over: forget these edits and lay the video out again as Compile joins it (asks first)") : ""}
      ${FE.ctx.reel ? feSymBtn("fe-savev", "save", "Save the edit as a video of its own, kept as a version (the video's timeline → Post production video). The Final video doesn't change") : ""}
      ${feSymBtn("fe-export", "export", FE.ctx.reel ? "Export the edited video with ffmpeg: it becomes this video's Final video (the compiled one is kept, to switch back)" : "Export the video as an mp4 (into this project's exports folder, shown in Finder)", "", "")}
    </div>
    <div class="fe-mid">
      <aside class="fe-left" aria-label="The video's settings"></aside>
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
      <aside class="fe-insp" aria-label="The selected piece"></aside>
    </div>
    <div class="fe-tl">
      <div class="fe-tl-tools"><span class="muted" style="font-size:var(--size-small)">Tracks</span><span class="grow"></span>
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
  $(".fe-add", r).onclick = () => (FE.addBox ? feAddClose() : feAddOpen());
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
  feDraw(); feSaveState(); feSync(true);   // the first frame shows at once
  if (FE.notes.length) toast(FE.notes[0]);
}

// ---- drawing the timeline
function feDraw() {
  if (!FE.root) return;
  FE.sel = new Set([...FE.sel].filter((id) => feItem(id) && !feTrack(feItem(id).track)?.lock));   // (2026-12-25) locking a track lets go of its pieces, so nothing (settings, keys) changes them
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
      <span class="fe-trow1"><span class="fe-tgrip" aria-hidden="true" data-tip="Drag to move the track up or down">⠿</span><input class="fe-tname" value="${esc(t.name || "")}" maxlength="40" aria-label="Track name">${feTrackBadges(t)}${d.items.some((x) => x.track === t.id) || d.tracks.filter((y) => y.kind === t.kind).length < 2 ? "" : `<button type="button" class="ghost tiny icon-only fe-tdel" data-tip="Remove this empty track" aria-label="Remove track">✕</button>`}</span>
      <span class="row fe-tbtns">${t.kind === "video" ? `<button type="button" class="tog tiny fe-th" data-k="hide" aria-pressed="${!!t.hide}" data-tip="${t.hide ? "Hidden: show this track" : "Hide this track (its pictures aren't drawn)"}" aria-label="Hide">👁</button>` : `<button type="button" class="tog tiny fe-th" data-k="duck" aria-pressed="${!!t.duck}" data-tip="${t.duck ? "Ducked: it goes quieter while anything else sounds (voices, sound effects). Click to stop" : "Duck: make this track go quieter while voices and other sounds play (for music)"}" aria-label="Duck">⤵</button>`}
        <button type="button" class="tog tiny fe-th" data-k="mute" aria-pressed="${!!t.mute}" data-tip="${t.mute ? "Muted: turn its sound back on" : "Mute this track's sound"}" aria-label="Mute">🔇</button>
        <button type="button" class="tog tiny fe-solo" aria-pressed="${FE.solo.has(t.id)}" data-tip="${FE.solo.has(t.id) ? "Soloed: only soloed tracks are heard here. Click to stop" : "Solo: hear only this track (and other soloed ones) while you play here; the export isn't changed"}" aria-label="Solo">🎧</button>
        <button type="button" class="tog tiny fe-th" data-k="lock" aria-pressed="${!!t.lock}" data-tip="${t.lock ? "Locked: its pieces can't be changed. Click to unlock" : "Lock this track, so nothing on it changes by mistake"}" aria-label="Lock">🔒</button>
        <button type="button" class="ghost tiny icon-only fe-tmenu" data-tip="More for this track: volume${t.kind === "video" ? ", opacity" : ""}, colour, height, move, duplicate, select, sync lock, delete" aria-label="More for this track">⋯</button></span></div>`).join("");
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

