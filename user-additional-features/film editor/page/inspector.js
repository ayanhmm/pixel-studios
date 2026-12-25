// ---- (2026-12-24, owner) two sides: the left has the whole video's settings and how the selected piece sits on the screen, the
// right has the selected piece itself
function feLeft(x) {   // x: the one selected piece on a video track, or null
  const el = $(".fe-left", FE.root), d = FE.doc, p = FE.post;
  el.innerHTML = `<h3 class="fe-ih">${FE.ctx.reel ? "This video" : "This project"} <small class="muted">${d.w} × ${d.h} · ${feTime(feTotal())}</small></h3>
    ${FE.ctx.project ? `<label>Name<input class="fe-dn" maxlength="120" value="${esc(d.name || "")}"></label>` : ""}
    <label data-tip="Only the sound: to fade the picture too, give the last piece a fade out">Fade the sound out at the end (s)<input class="fe-def" type="number" min="0" max="5" step="0.5" value="${d.end_fade ?? 1}"></label>
    <label class="chk"><input type="checkbox" class="fe-loud" ${d.loudness === "normal" ? "checked" : ""}> Level the loudness (about −16 LUFS, as for posting)</label>
    ${FE.ctx.reel ? `<h3 class="fe-ih">Final video</h3><div class="fe-post">${p?.file ? `<b>${p.use ? "It's this edit" : "It's the compiled one"}</b>
        <div class="muted">Exported ${esc(fmtDate(p.built))}${p.stale ? ". Changed since: export again for the changes" : ""}.</div>
        ${p.use && FE.compiled?.file ? `<button type="button" class="ghost small fe-usec" data-tip="Make the compiled video (without these edits) the Final video again; this edit is kept">↩ Use the compiled one</button>` : !p.use ? `<button type="button" class="ghost small fe-usee" data-tip="Make the last export of this edit the Final video">Use the edited one</button>` : ""}`
      : `<div class="muted">Nothing exported yet: Export (top right) makes this edit the Final video. The compiled one is kept.</div>`}</div>` : ""}
    ${x ? `<h3 class="fe-ih">On the screen</h3>
      <label>Fit<select class="fe-f" data-k="fit"><option value="fit" ${x.fit !== "fill" ? "selected" : ""}>Fit: all of it shows (bars around it)</option><option value="fill" ${x.fit === "fill" ? "selected" : ""}>Fill: it covers its box (edges cut)</option></select></label>${fePlaceHtml(x)}` : ""}
    ${FE.notes.map((n) => `<div class="warn-note">${esc(n)}</div>`).join("")}`;
  $(".fe-dn", el)?.addEventListener("change", (e) => feChange("Renamed the project", () => { d.name = e.target.value.trim().slice(0, 120); const n = $(".fe-page-name"); if (n) n.textContent = d.name; }, { draw: false }));
  $(".fe-def", el).onchange = (e) => feChange("Changed the fade at the end", () => { d.end_fade = Math.max(0, Math.min(5, Number(e.target.value) || 0)); }, { draw: false });
  $(".fe-loud", el).onchange = (e) => feChange(e.target.checked ? "Levelled the loudness" : "Stopped levelling the loudness", () => { if (e.target.checked) d.loudness = "normal"; else delete d.loudness; }, { draw: false });
  $(".fe-usec", el)?.addEventListener("click", () => feUse(false));
  $(".fe-usee", el)?.addEventListener("click", () => feUse(true));
  if (x) { $$(".fe-f", el).forEach((f) => f.addEventListener("change", () => feField(x, f))); fePlaceWire(el, x); }
}
function feInsp() {
  const el = $(".fe-insp", FE.root), sel = [...FE.sel].map(feItem).filter(Boolean);
  feLeft(sel.length === 1 && feTrack(sel[0].track).kind === "video" ? sel[0] : null);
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
      <div class="row fe-ibtns">
        ${t.kind === "video" && what !== "picture" && info.sound && !x.mute ? `<button type="button" class="ghost small fe-detach" data-tip="Put its sound on a sound track of its own, linked to it: trim or move it on its own (to let a sound run past the cut)">🔊 Detach sound</button>` : ""}
        ${x.group ? `<button type="button" class="ghost small fe-unlink" data-tip="Its linked pieces move with it now. Unlink to move each on its own">⛓ Unlink</button>` : ""}
        ${t.kind === "video" && what !== "picture" ? `<button type="button" class="ghost small fe-freeze" data-tip="A still of the frame under the playhead, 2 s long, on the track above it (a freeze frame)">❄ Freeze frame</button>` : ""}
      </div>`;
    $$(".fe-f", el).forEach((f) => { f.addEventListener("change", () => feField(x, f)); if (f.type === "range") f.addEventListener("input", () => feField(x, f, false)); });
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
  el.innerHTML = `<h3 class="fe-ih">Nothing selected</h3>
    <div class="muted fe-tips">Click a piece to see its settings here (⇧ to add more). Drag it to move it; drag its edges to trim it, the dots at its top corners to fade it. Right-click a piece or a track for more.</div>`;
}
// its place, crop and shape in the settings (the handles on the screen do the same)
function fePlaceHtml(x) {
  const b = feBox(x), c = x.crop || {}, pc = (v) => Math.round((v || 0) * 1000) / 10, m = FE.hm === "crop" ? "crop" : "move";
  const num = (p, v, lo, hi) => `<input class="fe-pf" data-p="${p}" type="number" step="1" min="${lo}" max="${hi}" value="${pc(v)}">`;
  return `<div class="fe-place"><div class="row" style="gap:4px;align-items:center"><button type="button" class="tog tiny fe-hm" data-m="move" aria-pressed="${m === "move"}" data-tip="The handles on the screen move and size it">✥ Move and size</button>
      <button type="button" class="tog tiny fe-hm" data-m="crop" aria-pressed="${m === "crop"}" data-tip="The handles on the screen cut its edges off">✂ Crop</button></div>
    <div class="fe-row4"><label>Left %${num("box.x", b.x, -100, 198)}</label><label>Top %${num("box.y", b.y, -100, 198)}</label><label>Width %${num("box.w", b.w, 2, 300)}</label><label>Height %${num("box.h", b.h, 2, 300)}</label></div>
    <span class="muted fe-cutoff">Cut off each side</span>
    <div class="fe-row4"><label>Left %${num("crop.l", c.l, 0, 90)}</label><label>Top %${num("crop.t", c.t, 0, 90)}</label><label>Right %${num("crop.r", c.r, 0, 90)}</label><label>Bottom %${num("crop.b", c.b, 0, 90)}</label></div>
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
// a piece's speed: it still ends at the same moment of its source, and never runs into the next piece on its track
function feSetSpeed(x, v) { const from = x.in || 0, end = from + x.len * feSpeed(x), hi = feRoom(x).hi; x.speed = v; x.len = feRound(Math.max(0.04, Math.min((end - from) / v, hi - x.at))); }
function feField(x, f, done = true) {
  const k = f.dataset.k, info = feSrcInfo(x.src);
  let v = f.type === "checkbox" ? f.checked : f.type === "number" || f.type === "range" || k === "speed" ? Number(f.value) : f.value;
  if (f.type === "range") { const vv = $(".fe-vv", FE.root); if (vv) vv.textContent = `${v} %`; }
  if ((f.type === "number" || k === "speed") && !Number.isFinite(v)) return feInsp();
  if (f.type === "range") {   // (2026-12-25) heard and drawn while it slides; kept as one step to undo when it is let go
    FE.slide ||= { doc: JSON.stringify(FE.doc) };
    x[k] = v;
    const el = FE.root.querySelector(`.fe-item[data-id="${CSS.escape(x.id)}"]`); if (el) el.outerHTML = feItemHtml(x);
    feArt(); feSync(false);
    if (!done) return;
    FE.hist.push({ label: `Changed the ${k} of “${x.name || info.name}”`, doc: FE.slide.doc }); if (FE.hist.length > 150) FE.hist.shift();
    FE.slide = null; FE.fut = []; feDirty();
    return;
  }
  feChange(`Changed the ${k.replace("_", " ")} of “${x.name || info.name}”`, () => {
    const room = feRoom(x);   // (2026-12-08) a piece never runs into the next one on its track
    if (k === "speed") feSetSpeed(x, v);
    else if (k === "len") x.len = feRound(Math.max(0.04, Math.min(v, feMaxLen(x), room.hi - x.at)));
    else if (k === "in") { x.in = feRound(Math.max(0, Math.min(v, Number.isFinite(info.len) ? info.len - 0.05 : v))); x.len = feRound(Math.max(0.04, Math.min(x.len, feMaxLen(x)))); }
    else if (k === "at") { const d = feFreeShift([{ track: x.track, at: x.at, len: x.len }], Math.max(0, v) - x.at, new Set([x.id])); if (d != null) x.at = feRound(x.at + d); }
    else if (k === "track") { const d = feFreeShift([{ track: v, at: x.at, len: x.len }], 0, new Set([x.id])); x.track = v; if (d) x.at = feRound(x.at + d); }
    else if (["fade_in", "fade_out"].includes(k)) x[k] = feRound(Math.max(0, Math.min(v, x.len / 2)));   // (code review 2026-12-08 #17) at most half the piece, as the export does
    else if (typeof v === "boolean") {
      if (v) x[k] = true; else delete x[k];
      if (k === "loop" && !v) { if (Number.isFinite(info.len) && info.len) x.in = feRound((x.in || 0) % info.len); x.len = feRound(Math.min(x.len, feMaxLen(x))); }   // (2026-12-25) no longer looped: only as long as there is of it
    }
    else x[k] = v;
  });
}
// the longest a piece can be from where it starts in its source (a picture or a looped sound: any length)
function feMaxLen(x) { const info = feSrcInfo(x.src); return x.loop || !Number.isFinite(info.len) || !info.len ? 1800 : Math.max(0.04, (info.len - (x.in || 0)) / feSpeed(x)); }

