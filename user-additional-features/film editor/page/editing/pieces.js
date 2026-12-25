// ---- (2026-12-08, owner: "placing one video on another in the same track … should not be the case", for every track)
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
// (2026-12-08, owner: "if we wanna move a clip over another clip … allow shifting the other clips") pieces put where others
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
  const xs = [...FE.sel].map(feItem).filter((x) => x && !feTrack(x.track).lock);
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
  // (2026-12-25) only onto tracks that are there and not locked
  const clip = FE.clip.filter((x) => feTrack(x.track) && !feTrack(x.track).lock);
  if (!clip.length) return toast(FE.clip.some((x) => feTrack(x.track)) ? "That track is locked (🔒 on its left)" : "The track it was copied from is gone");
  const t0 = Math.min(...clip.map((x) => x.at));
  feChange(`Pasted ${clip.length} piece${clip.length === 1 ? "" : "s"}`, () => {
    const made = clip.map((x) => ({ ...x, id: feId(), at: feRound(FE.t + x.at - t0), group: undefined }));
    FE.doc.items.push(...made); feSettle(made); FE.sel = new Set(made.map((x) => x.id));
  });
}
function feDetach(x) {
  const free = FE.doc.tracks.find((y) => y.kind === "audio" && !y.lock && !FE.doc.items.some((z) => z.track === y.id && z.at < feEnd(x) - 0.01 && feEnd(z) > x.at + 0.01));
  if (!free && feTracksFull()) return;
  feChange(`Detached the sound of “${x.name}”`, () => {
    let t = free;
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
  const at = feRound(t), free = (y) => !y.lock && !FE.doc.items.some((z) => z.track === y.id && z.at < at + 2 - 0.01 && feEnd(z) > at + 0.01);
  let up = vt.slice(0, Math.max(0, i)).reverse().find(free);   // the nearest track above that's free there (2026-12-08: never on top of another piece)
  if (!up && feTracksFull()) return;
  feChange(`Froze a frame of “${x.name}”`, () => {
    if (!up) { up = { id: feNewTrackId("video"), kind: "video", name: `Video ${vt.length + 1}` }; FE.doc.tracks.unshift(up); }
    const y = { id: feId(), track: up.id, src: { frame: d.frame }, name: `${x.name} (still)`, at: feRound(t), in: 0, len: 2, speed: 1, volume: 100, fade_in: 0, fade_out: 0, fit: x.fit || "fit" };
    FE.doc.items.push(y); FE.sel = new Set([y.id]);
  });
}
function feNewTrackId(kind) { let n = 1; while (feTrack(`${kind[0]}${n}`)) n++; return `${kind[0]}${n}`; }
const feTracksFull = () => FE.doc.tracks.length >= 24 && (toast("At most 24 tracks"), true);   // (the server keeps no more)
function feAddTrack(kind) {
  if (feTracksFull()) return;
  feChange(`Added a ${kind === "video" ? "video" : "sound"} track`, () => {
    const t = { id: feNewTrackId(kind), kind, name: kind === "video" ? `Video ${FE.doc.tracks.filter((x) => x.kind === "video").length + 1}` : `Sound ${FE.doc.tracks.filter((x) => x.kind === "audio").length + 1}` };
    if (kind === "video") FE.doc.tracks.unshift(t); else FE.doc.tracks.push(t);
  });
}

