// ---- (2026-12-08, the owner's track functions) a track's own menu (⋯ or right-click on its header), its badges, dragging it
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

