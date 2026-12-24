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
  if (e.shiftKey || e.metaKey || e.ctrlKey) { if (FE.sel.has(x.id)) FE.sel.delete(x.id); else FE.sel.add(x.id); feDraw(); return; }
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
    const free = ev.metaKey || ev.ctrlKey;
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
      // (2026-12-08, owner: "allow shifting the other clips") where other pieces are, they make room (fePushAside); with one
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
  const go = (ev) => { let t = Math.max(0, feX(ev) / FE.zoom); if (FE.snap && !(ev.metaKey || ev.ctrlKey)) t = feSnapTo(t, new Set(), 6).t; feSeek(t); };
  fePause(); go(e);
  pointerDrag(sc, e, go, () => {});
}

