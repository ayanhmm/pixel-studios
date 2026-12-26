// ---- ＋ Add: scenes, voices, your Catalog's sounds, pictures and videos, files brought in. (2026-12-24, owner) a pop-up under the
// ＋ button instead of a column of its own; it stays open while you add, and steps aside while something is dragged out of it
function feAddOpen() {
  feMenuClose(); feAddClose();
  const b = $(".fe-add", FE.root), at = b.getBoundingClientRect();
  const box = FE.addBox = Object.assign(document.createElement("div"), { className: "fe-bin fe-addbox", tabIndex: -1 });
  box.setAttribute("role", "dialog"); box.setAttribute("aria-label", "Add to the timeline");
  document.body.append(box);
  feBin(); onTop(box);
  // under the button, or above it when there's more room there; shorter when neither has room for all of it
  const bar = $("#topbar")?.getBoundingClientRect().bottom || 0, below = innerHeight - at.bottom - 14, above = at.top - bar - 14, up = below < Math.min(360, above);
  box.style.maxHeight = `${Math.max(220, up ? above : below)}px`;
  feAt(box, Math.max(8, Math.min(at.left, innerWidth - box.offsetWidth - 8)), up ? at.top - 6 - box.offsetHeight : at.bottom + 6);
  b.setAttribute("aria-expanded", "true");
  FE.addRide = feLeaves(b, at.top, feAddClose);
  box.addEventListener("keydown", (e) => { if (e.key === "Escape") { e.preventDefault(); e.stopPropagation(); feAddClose(); } });
  $(".fe-bq", box).focus({ preventScroll: true });
  setTimeout(() => addEventListener("pointerdown", feAddAway, true));
}
function feAddAway(e) { if (!FE.addBox?.contains(e.target) && !e.target.closest?.(".fe-add, #tip, #toast")) feAddClose(); }
function feAddClose() {
  if (!FE.addBox) return;
  FE.addRide?.(); FE.addBox.remove(); FE.addBox = null;
  removeEventListener("pointerdown", feAddAway, true);
  if (FE.root) { $(".fe-add", FE.root)?.setAttribute("aria-expanded", "false"); feFocusBack(); }
}
function feBin() {
  const b = FE.addBox;
  if (!b) return;
  const tabs = [...(FE.ctx.reel ? [["scenes", "🎬 Scenes"], ["voices", "🎙 Voices"]] : []), ["files", "📁 Files"], ["audio", "🔊 Sounds"], ["images", "🖼 Pictures"], ["videos", "🎞 Videos"]];
  const rows = (list) => list.length ? list.map((x) => `<div class="fe-bitem" draggable="true" data-src="${esc(JSON.stringify(x.src))}" data-tip="${esc(x.tip || "Drag it onto a track, or press ＋ to add it at the playhead")}">
      <span class="fe-bname">${esc(x.icon)} ${esc(x.name)}</span><span class="muted">${x.len ? `${+Number(x.len).toFixed(1)} s` : ""}</span>
      <button type="button" class="ghost tiny icon-only fe-badd" aria-label="Add at the playhead" data-tip="Add at the playhead">＋</button></div>`).join("") : `<div class="muted" style="font-size:var(--size-small);padding:8px">Nothing here yet.</div>`;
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
  b.innerHTML = `<div class="fe-bhead"><b>Add to the timeline</b><span class="muted">＋ puts it at the playhead, or drag it onto a track</span></div><div class="fe-btabs" role="tablist">${tabs.map(([k, l]) => `<button type="button" role="tab" class="tog small" data-bt="${k}" aria-pressed="${FE.binTab === k}" aria-selected="${FE.binTab === k}">${l}</button>`).join("")}</div>
    <input class="fe-bq" placeholder="Search" value="${esc(FE.binQ || "")}" aria-label="Search the files">
    <div class="fe-blist">${body}</div>`;
  $$("[data-bt]", b).forEach((x) => x.onclick = () => { FE.binTab = x.dataset.bt; feBin(); });
  $(".fe-bq", b).oninput = (e) => { FE.binQ = e.target.value; if (e.isComposing) return; const [p0, p1] = [e.target.selectionStart, e.target.selectionEnd]; feBin(); const i = $(".fe-bq", b); i.focus(); i.setSelectionRange(p0, p1); };
  $$(".fe-bitem", b).forEach((el) => {
    el.ondragstart = (e) => { e.dataTransfer.setData("text/fe-src", el.dataset.src); e.dataTransfer.effectAllowed = "copy"; setTimeout(() => b.classList.add("fe-aside")); };
    el.ondragend = (e) => { b.classList.remove("fe-aside"); if (e.dataTransfer.dropEffect !== "none") feAddClose(); };
    $(".fe-badd", el).onclick = (e) => { if (feAddSrc(JSON.parse(el.dataset.src), FE.t, null)) e.currentTarget.textContent = "✓"; };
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
  return true;
}
function feDrop(e) {
  const raw = e.dataTransfer.getData("text/fe-src");
  if (!raw) return;
  e.preventDefault();
  const lane = e.target.closest(".fe-lane"), b = $(".fe-canvas", FE.root).getBoundingClientRect();
  feAddSrc(JSON.parse(raw), Math.max(0, (e.clientX - b.left) / FE.zoom), lane?.dataset.track);
}

