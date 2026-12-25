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
// (2026-12-24, owner) the menus are short: what you slide or switch often is there, the rest opens beside its line (feMenuShow, below)
function feTrackMenu(t, x, y) {
  const same = feSameKind(t), i = same.indexOf(t), n = FE.doc.items.filter((z) => z.track === t.id).length, video = t.kind === "video";
  const flip = (k) => () => feChange(`${t[k] ? "Turned off" : "Turned on"} ${k === "sync" ? "sync lock" : k} on “${t.name}”`, () => { if (t[k]) delete t[k]; else t[k] = true; });
  const slide = (k, ic, label) => ({ row: `<label>${FE_SYM(ic, 16)}<span>${label}</span><input type="range" min="0" max="${k === "volume" ? 200 : 100}" step="5" value="${t[k] ?? 100}" aria-label="Track ${label.toLowerCase()}"><b>${Math.round(t[k] ?? 100)}%</b></label>`,
    wire: (el) => { const s = $("input", el), was = t[k];   // put back before the change is kept, so ⌘Z returns to it
      s.oninput = () => { $("b", el).textContent = `${s.value}%`; t[k] = Number(s.value); feSync(false); };   // heard / seen while it moves
      s.onchange = () => { const v = Number(s.value); if (was == null) delete t[k]; else t[k] = was;
        feChange(`${label} of “${t.name}”: ${v}%`, () => { if (v === 100) delete t[k]; else t[k] = v; }, { draw: false }); feDraw(); }; } });
  const colours = { row: `<div class="fe-m-cols" role="group" aria-label="Colour"><button type="button" class="fe-tm-c" data-c="" aria-pressed="${!t.color}" aria-label="No colour" data-tip="No colour">∅</button>${Object.entries(FE_COLORS).map(([k, c]) => `<button type="button" class="fe-tm-c" data-c="${k}" aria-pressed="${t.color === k}" aria-label="${k}" data-tip="${k}" style="background:${c}"></button>`).join("")}</div>`,
    wire: (el) => $$(".fe-tm-c", el).forEach((b) => b.onclick = () => { feMenuClose(); feChange(`Colour of “${t.name}”`, () => { if (b.dataset.c) t.color = b.dataset.c; else delete t.color; }); }) };
  const sizes = [["small", "Small"], ["", "Normal"], ["big", "Big"]];
  const size = ([k, label]) => ({ label, on: (t.size || "") === k, run: (e) => { const all = e.shiftKey;
    feChange(all ? "Height of every track" : `Height of “${t.name}”`, () => (all ? FE.doc.tracks : [t]).forEach((y2) => { if (k) y2.size = k; else delete y2.size; })); } });
  feMenuShow(x, y, t.name, [slide("volume", "sound", "Volume"), video && slide("opacity", "opacity", "Opacity"),
    { icons: [video ? { ic: "hide", label: "Hide this track", on: t.hide, run: flip("hide") } : { ic: "duck", label: "Duck: quieter while voices and other sounds play", on: t.duck, run: flip("duck") },
      { ic: "mute", label: "Mute", on: t.mute, run: flip("mute") },
      { ic: "headphones", label: "Solo: hear only this track here", on: FE.solo.has(t.id), run: () => { if (FE.solo.has(t.id)) FE.solo.delete(t.id); else FE.solo.add(t.id); feDraw(); feSync(false); } },
      { ic: "lock", label: "Lock: nothing on it changes", on: t.lock, run: flip("lock") },
      { ic: "link", label: "Sync lock: it closes the same gaps as the other sync-locked tracks", on: t.sync, run: flip("sync") }] },
    { ic: "selectall", label: "Select", sub: [{ ic: "selectall", label: "All on this track", run: () => feSelectTrack(t, false) }, { ic: "back", label: "After the playhead, this track", run: () => feSelectTrack(t, true) }, { ic: "listshow", label: "After the playhead, all tracks", run: () => feSelectTrack(null, true) }] },
    { ic: "palette", label: "Colour", value: t.color || "none", sub: [colours] },
    { ic: "height", label: "Height", value: sizes.find(([k]) => k === (t.size || ""))[1], sub: [...sizes.map(size), { row: `<small class="muted">⇧-click sets every track</small>` }] },
    { icons: [i > 0 && { ic: "up", label: "Move the track up", run: () => feTrackMove(t, i - 1) }, i < same.length - 1 && { ic: "down", label: "Move the track down", run: () => feTrackMove(t, i + 1) },
      { ic: "duplicate", label: "Duplicate the track and its pieces", run: () => feTrackDup(t) },
      same.length > 1 && { ic: "trash", label: n ? `Delete the track and its ${n} piece${n === 1 ? "" : "s"}` : "Delete the track", run: () => feTrackDelete(t) }] }]);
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

// ---- the right-click menu: a piece's, or on an empty part of a track, the track's
function feContext(e) {
  const itEl = e.target.closest(".fe-item"), lane = e.target.closest(".fe-lane");
  if (!itEl && !lane) return;
  e.preventDefault();
  if (!itEl) return feTrackMenu(feTrack(lane.dataset.track), e.clientX, e.clientY);
  const x = feItem(itEl.dataset.id);
  if (feTrack(x.track).lock) return feTrackMenu(feTrack(x.track), e.clientX, e.clientY);   // (2026-12-25) a locked piece can't be changed: its track's menu, where it is unlocked
  if (!FE.sel.has(x.id)) { FE.sel = new Set([x.id]); feDraw(); }
  const what = feWhat(x.src), film = feTrack(x.track).kind === "video" && what !== "picture", info = feSrcInfo(x.src);
  const picked = [...FE.sel].map(feItem).filter(Boolean), who = picked.length > 1 ? `${picked.length} pieces` : `“${x.name || info.name}”`;
  const fades = [["None", 0, 0], ["In", 0.5, 0], ["Out", 0, 0.5], ["In and out", 0.5, 0.5]], fadeNow = fades.find(([, a, b]) => !!x.fade_in === !!a && !!x.fade_out === !!b);
  const speeds = [0.5, 0.75, 1, 1.25, 1.5, 2, 3], sp = feSpeed(x);
  feMenuShow(e.clientX, e.clientY, picked.length > 1 ? who : x.name || info.name, [
    { icons: [{ ic: "scissors", label: "Split at the playhead", key: "S", run: feSplit }, { ic: "copy", label: "Copy", key: "⌘C", run: feCopy }, FE.clip?.length && { ic: "paste", label: "Paste at the playhead", key: "⌘V", run: fePaste },
      { ic: "duplicate", label: "Duplicate", key: "⌘D", run: feDuplicate }, { ic: "trash", label: "Delete", key: "Delete", run: () => feDelete(false) }, { ic: "closegap", label: "Delete and close the gap", key: "⇧Delete", run: () => feDelete(true) }] },
    what !== "picture" && { ic: "speed", label: "Speed", value: `${+sp.toFixed(2)}×`, sub: speeds.concat(speeds.includes(sp) ? [] : [sp]).sort((a, b) => a - b).map((v) => ({ label: `${+v.toFixed(2)}×`, on: v === sp,
      run: () => feChange(`Speed ${v}× for ${who}`, () => picked.filter((y) => feWhat(y.src) !== "picture").forEach((y) => feSetSpeed(y, v))) })) },
    { ic: "fade", label: "Fades", value: fadeNow[0].toLowerCase(), sub: fades.map(([label, a, b]) => ({ label: a || b ? `${label} (0.5 s)` : label, on: label === fadeNow[0],
      run: () => feChange(a || b ? `Faded ${who}` : `Took the fades off ${who}`, () => picked.forEach((y) => { y.fade_in = Math.min(a, y.len / 2); y.fade_out = Math.min(b, y.len / 2); })) })) },
    film && info.sound && !x.mute && { ic: "sound", label: "Detach its sound", run: () => feDetach(x) },
    film && { ic: "snowflake", label: "Freeze frame", run: () => feFreeze(x) },
    picked.length > 1 && { ic: "link", label: "Link them", run: () => feChange("Linked pieces", () => { const g = "g" + Math.random().toString(16).slice(2, 8); picked.forEach((y) => { y.group = g; }); }) },
    x.group && { ic: "unlink", label: "Unlink", run: () => feChange("Unlinked pieces", () => { const g = x.group; FE.doc.items.forEach((y) => { if (y.group === g) delete y.group; }); }) }]);
}

// ---- (2026-12-24, owner) the right-click menus' shared parts: short lines, a row of symbol buttons, and lines that open a menu
// beside them, so a menu stays small. A menu is a list of parts:
//   { icons: [{ ic, label, key, on, run }] }        a row of symbol buttons (on: a switch, pressed or not)
//   { ic, label, value, key, on, run }              a line (on: one choice of several)
//   { ic, label, value, sub: [parts] }              a line that opens its own menu beside it
//   { row: html, wire(el) }                         anything else (a slider, the colours)
const FE_SYM = (name, size = 17) => lineIcon(name, size);

// (2026-12-24, owner: "the + button's dropdown scrolls with the screen") a pop-up belongs to the place it was opened from. feAt puts it
// at a spot of the screen as a part of the page, so the page's own scrolling carries it along; feLeaves closes it once the spot it was
// opened from (y, on el) is out of sight. Returns what stops the watching.
function feAt(pop, left, top) { Object.assign(pop.style, { position: "absolute", right: "auto", bottom: "auto", left: `${left + scrollX}px`, top: `${top + scrollY}px` }); }
function feLeaves(el, y, close) {
  const from = el.getBoundingClientRect().top;
  const look = () => { const spot = y + el.getBoundingClientRect().top - from, bar = $("#topbar")?.getBoundingClientRect().bottom || 0; if (spot < bar || spot > innerHeight) close(); };
  addEventListener("scroll", look); addEventListener("resize", close);
  return () => { removeEventListener("scroll", look); removeEventListener("resize", close); };
}
function feMenuShow(x, y, title, parts) {
  feMenuClose();
  const m = FE.menu = feMenuBox(parts, title);
  document.body.append(m);
  onTop(m);
  feAt(m, Math.max(8, Math.min(x, innerWidth - m.offsetWidth - 8)), Math.max(8, Math.min(y, innerHeight - m.offsetHeight - 8)));
  m.addEventListener("keydown", feMenuKey);
  FE.menuRide = feLeaves(FE.root, y, feMenuClose);
  m.focus({ preventScroll: true });
  setTimeout(() => addEventListener("pointerdown", feMenuAway, true));
  return m;
}
function feMenuBox(parts, title = "") {
  const m = Object.assign(document.createElement("div"), { className: "fe-menu", tabIndex: -1 });
  m.setAttribute("role", "menu");
  if (title) { m.setAttribute("aria-label", title); m.innerHTML = `<div class="fe-m-h">${esc(title)}</div>`; }
  for (const p of parts.filter(Boolean)) {
    if (p.icons) {
      const row = Object.assign(document.createElement("div"), { className: "fe-m-icons" });
      row.setAttribute("role", "group");
      p.icons.filter(Boolean).forEach((i) => {
        const b = Object.assign(document.createElement("button"), { type: "button", className: `fe-m-ic ${i.on === undefined ? "ghost" : "tog"}`, innerHTML: FE_SYM(i.ic) });
        b.setAttribute("role", i.on === undefined ? "menuitem" : "menuitemcheckbox"); b.setAttribute("aria-label", i.label);
        if (i.on !== undefined) { b.setAttribute("aria-checked", !!i.on); b.setAttribute("aria-pressed", !!i.on); }
        b.dataset.tip = i.key ? `${i.label} (${i.key})` : i.label;
        b.onclick = (e) => { feMenuClose(); i.run(e); };
        row.append(b);
      });
      m.append(row);
    } else if (p.row !== undefined) {
      const d = Object.assign(document.createElement("div"), { className: "fe-m-row", innerHTML: p.row });
      p.wire?.(d); m.append(d);
    } else {
      const b = Object.assign(document.createElement("button"), { type: "button", className: `fe-m-line ${p.on ? "on" : ""}` });
      b.setAttribute("role", p.on === undefined ? "menuitem" : "menuitemradio");
      if (p.on !== undefined) b.setAttribute("aria-checked", !!p.on);
      b.innerHTML = `<span class="fe-m-i">${p.on !== undefined ? (p.on ? "✓" : "") : FE_SYM(p.ic, 16)}</span><span class="fe-m-l">${esc(p.label)}</span>${p.value ? `<span class="fe-m-v">${esc(p.value)}</span>` : ""}${p.key ? `<kbd>${esc(p.key)}</kbd>` : ""}${p.sub ? `<span class="fe-m-go" aria-hidden="true">▸</span>` : ""}`;
      if (p.sub) { b.setAttribute("aria-haspopup", "menu"); b.setAttribute("aria-expanded", "false"); b.feSub = p.sub; }
      b.onclick = (e) => { if (p.sub) feSubOpen(b); else { feMenuClose(); p.run(e); } };
      // resting on a line opens its menu (or closes another line's); a short wait lets the pointer cross a line on its way there
      b.onpointerenter = (e) => { if (e.pointerType === "touch") return; clearTimeout(FE.subT); FE.subT = setTimeout(() => { if (!b.isConnected || b.closest(".fe-sub")) return; if (p.sub) feSubOpen(b); else feSubClose(); }, 140); };
      m.append(b);
    }
  }
  return m;
}
function feSubOpen(b) {
  if (b.getAttribute("aria-expanded") === "true") return $(".fe-sub", FE.menu);
  feSubClose();
  const s = feMenuBox(b.feSub), at = b.getBoundingClientRect(), m = FE.menu.getBoundingClientRect();
  s.classList.add("fe-sub"); s.setAttribute("aria-label", $(".fe-m-l", b).textContent);
  s.onpointerenter = () => clearTimeout(FE.subT);
  FE.menu.append(s);   // inside the menu, so a click in it isn't a click away
  onTop(s);
  const right = m.right + s.offsetWidth + 4 <= innerWidth - 4;
  feAt(s, Math.max(4, right ? m.right - 2 : m.left - s.offsetWidth + 2), Math.max(8, Math.min(at.top - 5, innerHeight - s.offsetHeight - 8)));
  b.setAttribute("aria-expanded", "true");
  return s;
}
function feSubClose() {
  if (!FE.menu) return;
  $(".fe-sub", FE.menu)?.remove();
  $$("[aria-expanded=true]", FE.menu).forEach((b) => b.setAttribute("aria-expanded", "false"));
}
function feMenuKey(e) {   // ↑ ↓ along the menu, → into a line's own menu, ← or Esc back out
  const at = document.activeElement, box = at.closest(".fe-menu"), sub = box?.classList.contains("fe-sub"), k = e.key;
  const all = $$("button, input", box || FE.menu).filter((b) => b.closest(".fe-menu") === (box || FE.menu)), i = all.indexOf(at);
  if (at.type === "range" && (k === "ArrowLeft" || k === "ArrowRight")) return;   // a slider keeps its arrows
  const back = () => { const b = $("[aria-expanded=true]", FE.menu); feSubClose(); b?.focus(); };
  if (k === "Escape") { if (sub) back(); else feMenuClose(); }
  else if (k === "ArrowDown") all[(i + 1) % all.length]?.focus();
  else if (k === "ArrowUp") all[(i <= 0 ? all.length : i) - 1]?.focus();
  else if (k === "ArrowRight") { if (at.feSub) $("button, input", feSubOpen(at))?.focus(); else if (at.closest(".fe-m-icons")) all[i + 1]?.focus(); }
  else if (k === "ArrowLeft") { if (sub) back(); else if (at.closest(".fe-m-icons")) all[i - 1]?.focus(); }
  else return;
  e.preventDefault(); e.stopPropagation();
}
function feMenuAway(e) { if (!FE.menu?.contains(e.target)) feMenuClose(); }
function feMenuClose() {
  if (!FE.menu) return;
  clearTimeout(FE.subT); FE.menuRide?.();
  FE.menu.remove(); FE.menu = null;
  removeEventListener("pointerdown", feMenuAway, true);
  feFocusBack();
}
const feFocusBack = () => { if (FE.inline) FE.root?.focus({ preventScroll: true }); };   // so the keys work again
