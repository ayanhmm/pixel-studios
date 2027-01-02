/** Moments naming a character or thing past the cast's counts (after "how many" went down), or an action it no longer
 *  has, start when the scene starts instead (the server does the same on Save). */
function unpointPast(st, needs) {
  const nC = Array.isArray(st.cast?.characters) ? st.cast.characters.length : needs.characters, th = st.cast?.things || {}, nT = Number.isFinite(th.count) ? th.count : Number.isFinite(th.max) ? th.max : 3;
  const gone = (w) => { const m = MEMBER_REF.exec(String(w ?? "")); if (!m) return false; const n = Number(m[3]); if (n >= (m[2] === "characters" ? nC : nT)) return true;
    if (!/^action/.test(m[1])) return false; const o = m[2] === "characters" ? st.cast?.characters?.[n] : th.items?.[n]; return Number(String(m[4] || "").slice(1)) >= (o?.actions || []).length; };
  const fix = (o) => o && gone(o.when) ? { ...o, when: "start" } : o;
  if (st.cast?.characters) st.cast.characters = st.cast.characters.map((o) => memberMoments(o, fix));
  if (th.items) st.cast.things = { ...th, items: th.items.map((o) => memberMoments(o, fix)) };
  if (st.sfx) st.sfx = st.sfx.map(fix);
  if (st.settings?.camera?.when && gone(st.settings.camera.when)) st.settings = { ...st.settings, camera: { ...st.settings.camera, when: "start" } };
}
const memberWord = (key) => { const [kind, k] = key.split("."); return `${kind === "characters" ? "Character" : "Thing"} ${Number(k) + 1}`; };
/** The delete's confirm: what goes with it, and what will start at the scene's start instead. */
const memberDeleteAsk = (st, key, name) => { const [kind, k] = key.split("."), n = refsToMember(st, kind, Number(k));
  return `Delete ${name || memberWord(key)}? Its place, Visibility, motion, moves and actions go with it, and the ${kind === "characters" ? "characters" : "things"} after it move up one.${n ? ` ${n} moment${n === 1 ? "" : "s"} (sounds, the camera, others' actions) that start${n === 1 ? "s" : ""} at it will start when the scene starts instead.` : ""} Nothing is saved until you press Save.`; };
const fillMove = (st) => { const v = st.settings.things?.move ?? (blockOf(st.slots.things)?.settings || []).find((x) => x.key === "move")?.default; return v || "still"; };
const MAX_CHARS = studioLimit("characters"), MAX_THINGS = studioLimit("things");   // per template and per scene (configs/lists/limits.json; the server checks the same)
// A template's cast has places of its own (🎭 Staging shows "own").
const castLaid = (cast) => [...(cast?.characters || []), ...(cast?.things?.items || [])].some((o) => ["x", "lift", "y", "size", "turn", "tilt", "rotate", "opacity", "z"].some((k) => o?.[k] != null)) || !!Object.keys(cast?.layers || {}).length;
// The template editor's 🎭 Staging → Layers: its own preview screen becomes the stage, with sample pictures;
// the list and the picked one's settings are on the right. Kept on each cast member (x, lift or y, size, turn and tilt (3D), rotate, opacity, z).
function wireTplLayers(root, st, ro, needs, changed, redraw, ui = TPED) {
  const nOf = () => Array.isArray(st.cast?.characters) ? st.cast.characters.length : needs.characters;
  const nT = () => Number.isFinite(st.cast?.things?.count) ? st.cast.things.count : 3;
  const castNow = () => (st.cast = { ...(st.cast || {}) });
  const tidy = () => { const t = st.cast?.things; if (t?.items) { while (t.items.length && !Object.keys(t.items.at(-1) || {}).length) t.items.pop(); if (!t.items.length) delete t.items; } if (t && !Object.keys(t).length) delete st.cast.things; if (st.cast && !Object.keys(st.cast).length) st.cast = null; };
  let t0 = 0;
  const lyEd = layerEditor($(".tpe-wrap", root), {
    id: "tpl",
    del: ro ? null : (key) => {   // (2026-12-08, owner) delete a character or thing
      if (!confirm(memberDeleteAsk(st, key))) return;
      const snap = { ...castSnap(st), ctab: ui.ctab }, moved = castDelete(st, needs, key);
      showingAfterDelete(ui, key);
      ui.lyUndo = { snap, note: `Deleted ${memberWord(key)}${moved ? `; ${moved} moment${moved === 1 ? "" : "s"} now start${moved === 1 ? "s" : ""} at the scene's start` : ""}.` };
      changed(); redraw();
    },
    undoNote: () => ui.lyUndo?.note || "",
    undo: () => { const u = ui.lyUndo; if (!u) return; castRestore(st, u.snap); ui.ctab = u.snap.ctab; delete ui.lyUndo; changed(); redraw(); },
    after: (key, box) => visRow(box, key, st, ro, needs, ui, () => { changed(); lyEd?.redraw(false); }),   // (2026-12-08) its Visibility
    parts: () => ({ slots: st.slots, settings: { ...st.settings, ...(st.cast ? { cast: st.cast } : {}) }, duration: PREVIEW_SECS,
      content: { ...tplSample(st), chars: Array.from({ length: nOf() }, (_, i) => SAMPLE.chars[i % SAMPLE.chars.length]), things: Array.from({ length: nT() }, (_, i) => SAMPLE.things[i % SAMPLE.things.length]), ownThings: Number.isFinite(st.cast?.things?.count) ? st.cast.things.count : 0, showAll: true, markLayer: true, marks: watermarks()?.sample(st.cast?.layers?.watermark) } }),
    watermarkNote: true,
    read: (key) => { if (TPL_LAYERS.includes(key)) return { ...(st.cast?.layers?.[key] || {}) };
      const [kind, k] = key.split("."), o = kind === "characters" ? st.cast?.characters?.[Number(k)] || {} : st.cast?.things?.items?.[Number(k)] || {};
      return { x: o.x, y: kind === "characters" ? o.lift : o.y, size: o.size, turn: o.turn, tilt: o.tilt, rotate: o.rotate, opacity: o.opacity, z: o.z }; },
    put: (key, f, v) => { if (ro) return toast("A built-in template: ⧉ Duplicate it to change it.");
      if (TPL_LAYERS.includes(key)) {   // (2026-12-02) the big text's, captions' or watermark's place, order (or hidden)
        castNow(); const l = st.cast.layers = { ...(st.cast.layers || {}) }, o = l[key] = { ...(l[key] || {}) };
        if (v == null) delete o[f]; else o[f] = v;
        if (!Object.keys(o).length) delete l[key];
        if (!Object.keys(l).length) delete st.cast.layers;
        tidy(); clearTimeout(t0); t0 = setTimeout(changed, 250); return;
      }
      const [kind, k] = key.split("."), i = Number(k);
      castNow();
      let o;
      if (kind === "characters") { if (!Array.isArray(st.cast.characters)) st.cast.characters = Array.from({ length: needs.characters }, () => ({})); o = st.cast.characters[i] = { ...(st.cast.characters[i] || {}) }; }
      else { st.cast.things = { ...(st.cast.things || {}) }; const l = [...(st.cast.things.items || [])]; while (l.length <= i) l.push({}); st.cast.things.items = l; o = l[i] = { ...l[i] }; }
      const name = kind === "characters" && f === "y" ? "lift" : f;
      if (v == null) delete o[name]; else o[name] = v;
      tidy(); clearTimeout(t0); t0 = setTimeout(changed, 250); },
    nameOf: (key) => { if (TPL_LAYERS.includes(key)) return TEXT_LAYER_NAME[key]; const [kind, k] = key.split("."); return kind === "characters" ? `👤 Character ${Number(k) + 1}` : `◆ Thing ${Number(k) + 1}`; },
    range: lyRange,
  });
  $(".tpl-ly-reset", root)?.addEventListener("click", () => {
    [...(st.cast?.characters || []), ...(st.cast?.things?.items || [])].forEach((o) => ["x", "lift", "y", "size", "turn", "tilt", "rotate", "opacity", "z"].forEach((k) => delete o?.[k]));
    if (st.cast?.layers) delete st.cast.layers;   // the text's and captions' order too
    tidy(); changed(); redraw();
  });
}
// The cast's motion fields → {enter?, exit?, path?} on a character or thing (unset ones are taken off; their movements stay).
// (code review 2026-12-02 #34) a number box's value held to its own min and max, which are the studio's limits: a cast
// timing typed past them (an exit 90 s before the end) was refused on save and the change lost
function boxNum(el) {
  if (!el || el.value === "") return NaN;
  let v = Number(el.value);
  if (!Number.isFinite(v)) return NaN;
  if (el.min !== "") v = Math.max(Number(el.min), v);
  if (el.max !== "") v = Math.min(Number(el.max), v);
  return v;
}
function readCastMotion(box, o) {
  const keep = (k) => (o[k]?.moves ? { moves: o[k].moves } : {}), ease = (cls) => ($(cls, box)?.value ? { ease: $(cls, box).value } : {});
  // (2026-12-12) Smooth curve and Turns along the way (shown with the motion effects add-on; kept as they were without it)
  // (turning along needs the smooth curve: turning off Smooth curve turns it off too)
  const pathFx = () => $(".mo-pa-c", box) ? ($(".mo-pa-c", box).checked ? { curve: "smooth", ...($(".mo-pa-t", box).checked ? { turn: true } : {}) } : {}) : { ...(o.path?.curve ? { curve: o.path.curve } : {}), ...(o.path?.turn && o.path?.curve === "smooth" ? { turn: true } : {}) };
  if ($(".mo-en", box)) { const en = $(".mo-en", box).value || "block", end = $(".mo-en-d", box)?.value; const on = phaseMomentRead(box, "mo-en", o.enter); if (en === "block" && !o.enter?.moves && !on.when) delete o.enter; else o.enter = { style: en, ...on, ...(end && !["block", "none"].includes(en) ? { duration: boxNum($(".mo-en-d", box)) } : {}), ...(["block", "none"].includes(en) ? {} : ease(".mo-en-e")), ...keep("enter") }; }
  if ($(".mo-ex", box)) { const ex = $(".mo-ex", box).value || "", exat = $(".mo-ex-at", box)?.value, exd = $(".mo-ex-d", box)?.value; if (!ex) delete o.exit; else o.exit = { style: ex, ...phaseMomentRead(box, "mo-ex", o.exit), ...(exat ? { at: boxNum($(".mo-ex-at", box)) } : {}), ...(exd ? { duration: boxNum($(".mo-ex-d", box)) } : {}), ...ease(".mo-ex-e"), ...keep("exit") }; }
  if ($(".mo-pa", box)) {
    const pa = $(".mo-pa", box).value || "";
    if (!pa) delete o.path;
    else { const pts = $$(".mo-pt", box).map((r) => ({ x: boxNum($(".mo-px", r)) || 0, y: boxNum($(".mo-py", r)) || 0 }));
      o.path = { points: pts.length >= 2 ? pts : JSON.parse(JSON.stringify(PATH_PRESETS.across[1])), duration: boxNum($(".mo-pa-d", box)) || 4, mode: pa, ...phaseMomentRead(box, "mo-pa", o.path), ...($(".mo-pa-s", box)?.value ? { start: boxNum($(".mo-pa-s", box)) } : {}), ...ease(".mo-pa-e"), ...($(".mo-pa-f", box)?.checked ? { face: true } : {}), ...pathFx(), ...keep("path") }; }
  }
  return o;
}
function wireCastPanel(root, st, ro, needs, changed, redraw, ui = TPED, reset = () => { st.cast = null; }) {
  const box = $(".cast-box", root);
  if (!box) return;
  const whos = $(".cast-whos", box);   // the column keeps its place when the editor is drawn again, with the picked one in sight
  if (whos) { whos.scrollTop = ui.whoTop || 0; const on = $(".cast-who.on", whos);
    if (on && whos.clientHeight) { const y = on.offsetTop - whos.offsetTop; if (y < whos.scrollTop) whos.scrollTop = y; else if (y + on.offsetHeight > whos.scrollTop + whos.clientHeight) whos.scrollTop = y + on.offsetHeight - whos.clientHeight; }
    whos.onscroll = () => { ui.whoTop = whos.scrollTop; }; }
  $$(".cast-who", box).forEach((b) => b.onclick = () => { ui.ctab = b.dataset.who; redraw(); });
  wireTabBar(box, "ccomp", (k) => { ui.ccomp = k; const own = $(`.cc-comp[data-comp="${k}"]`, box), pic = $(".cast-pic", box);   // its picture's tabs, or its motion and moves
    if (pic) { pic.hidden = !!own; showPicTab(pic, k); }
    $(".cast-own", box).hidden = !own; }, { panes: [".cc-comp", "data-comp"] });
  box.addEventListener("toggle", (e) => { const d = e.target; if (d.classList?.contains("cc-sec")) (ui.cOpen ||= {})[d.dataset.sec] = d.open; }, true);   // a part kept open as it's drawn again
  const tidy = () => {
    const t = st.cast?.things;
    if (t?.items) { t.items = t.items.map((x) => x || {}); while (t.items.length && !Object.keys(t.items.at(-1)).length) t.items.pop(); if (!t.items.length) delete t.items; }
    if (t && !Object.keys(t).length) delete st.cast.things;
    if (st.cast && !Object.keys(st.cast).length) st.cast = null;
  };
  const castNow = () => (st.cast = { ...(st.cast || {}) });
  const charsNow = () => { castNow(); if (!Array.isArray(st.cast.characters)) st.cast.characters = Array.from({ length: needs.characters }, () => ({})); return st.cast.characters; };   // "as its layout says" becomes that many of its own
  const thingAt = (i) => { castNow(); st.cast.things = { ...(st.cast.things || {}) }; const l = [...(st.cast.things.items || [])]; while (l.length <= i) l.push({}); st.cast.things.items = l; return (l[i] = { ...l[i] }); };
  if (ro) return;
  const memberOf = (el) => { const w = el.closest(".cast-c, .cast-t"); if (!w) return null; return w.classList.contains("cast-c") ? { w, o: (charsNow()[Number(w.dataset.cc)] = { ...(charsNow()[Number(w.dataset.cc)] || {}) }) } : { w, o: thingAt(Number(w.dataset.ti)), ti: Number(w.dataset.ti) }; };
  const putBack = (m) => { if (m.ti != null) st.cast.things.items[m.ti] = m.o; else st.cast.characters[Number(m.w.dataset.cc)] = m.o; };
  $(".cast-n", box)?.addEventListener("change", (e) => {
    const v = e.target.value;
    castNow();
    if (v === "") delete st.cast.characters;
    else { const k = Number(v), old = st.cast.characters || []; st.cast.characters = Array.from({ length: k }, (_, i) => old[i] || {}); }
    if (st.needs_own?.characters != null) { st.needs_own = { ...st.needs_own }; delete st.needs_own.characters; }   // the cast now says how many
    unpointPast(st, needs); tidy(); changed(); redraw();
  });
  $(".cast-nt", box)?.addEventListener("change", (e) => { castNow(); st.cast.things = { ...(st.cast.things || {}), count: Number(e.target.value) }; delete st.cast.things.max; unpointPast(st, needs); tidy(); changed(); redraw(); });
  $(".cast-thblk", box)?.addEventListener("change", (e) => { st.slots.things = e.target.value; delete st.settings.things; changed(); redraw(); });
  box.addEventListener("click", (e) => {
    const blk = e.target.closest(".cc-blk");
    if (blk) { const m = memberOf(blk); if (m.o.block !== blk.dataset.blk) { m.o.block = blk.dataset.blk; delete m.o.settings; putBack(m); changed(); redraw(); } return; }
    const del = e.target.closest(".cc-mv-del"), tr = e.target.closest(".ti-reset"), phd = e.target.closest(".ph-del");
    if (del) { const m = memberOf(del); m.o.moves = m.o.moves.filter((_, k) => k !== Number(del.dataset.k)); if (!m.o.moves.length) delete m.o.moves; putBack(m); tidy(); changed(); redraw(); return; }
    if (tr) { const i = Number(tr.closest(".cast-t").dataset.ti); thingAt(i); st.cast.things.items[i] = {}; tidy(); changed(); redraw(); return; }
    const m = memberOf(e.target);
    if (!m) return;
    if (e.target.closest(".act-add")) { const kind = m.ti != null ? "thing" : "char", want = ui.picType?.(kind, m.ti ?? Number(m.w.dataset.cc)) || "rigged-2d", pool = (S.movements || []).filter((x) => !x.action && moveType(x) === want), mv = pool.find((x) => (x.steps || []).some((s) => s.kind === "keys")) || pool[0]; if (!mv) return toast("No movement fits this picture."); m.o.actions = [...(m.o.actions || []), (m.o.actions || []).length ? { move: mv.id, when: "prev:end" } : { move: mv.id, when: "start", offset: 0.5 }]; putBack(m); changed(); redraw(); return; }   // (2026-12-08) a later one starts when its previous one ends
    const ad = e.target.closest(".act-del");
    if (ad) { m.o.actions = m.o.actions.filter((_, k) => k !== Number(ad.dataset.k)); if (!m.o.actions.length) delete m.o.actions; putBack(m); tidy(); changed(); redraw(); return; }
    if (phd) { const ph = phd.closest(".ph-moves").dataset.phase; m.o[ph] = { ...m.o[ph], moves: m.o[ph].moves.filter((_, k) => k !== Number(phd.dataset.k)) }; if (!m.o[ph].moves.length) delete m.o[ph].moves; if (ph === "enter" && (!m.o.enter.style || m.o.enter.style === "block") && !m.o.enter.moves) delete m.o.enter; putBack(m); tidy(); changed(); redraw(); return; }
    if (partTimesClick(e.target, m.o)) { putBack(m); tidy(); changed(); redraw(); return; }
    const pre = e.target.closest(".mo-pre"), add = e.target.closest(".mo-pt-add"), pdel = e.target.closest(".mo-pt-del");
    if (!pre && !add && !pdel) return;
    readCastMotion(m.w, m.o);
    if (pre) m.o.path = { ...(m.o.path || { duration: 4, mode: "once" }), points: JSON.parse(JSON.stringify(PATH_PRESETS[pre.dataset.pre][1])) };
    if (add && m.o.path) { const last = m.o.path.points.at(-1); m.o.path.points.push({ x: Math.min(100, last.x + 10), y: last.y }); }
    if (pdel && m.o.path) m.o.path.points.splice(Number(pdel.closest(".mo-pt").dataset.k), 1);
    putBack(m); tidy(); changed(); redraw();
  });
  box.addEventListener("input", (e) => {
    const t = e.target;
    if (t.matches(".cast-n, .cast-nt, .cast-thblk")) return;
    const m = memberOf(t);
    if (!m) return;
    if (partTimesInput(t, m.o)) { putBack(m); castSaysNow(box, st, ui.ctab); changed(); return; }
    const ar = t.closest(".act-row");
    if (ar) {   // an action's movement, moment or offset
      const k = Number(ar.dataset.k), a = { ...(m.o.actions || [])[k] };
      if (t.matches(".act-mv")) a.move = t.value;
      if (t.matches(".act-when")) a.when = t.value;
      if (t.matches(".act-off")) { const v = Math.min(30, Math.max(-5, Number(t.value) || 0)); if (v) a.offset = v; else delete a.offset; }
      m.o.actions = (m.o.actions || []).map((x, j) => j === k ? a : x); putBack(m); castSaysNow(box, st, ui.ctab); changed(); return;
    }
    if (t.matches(".ph-add")) { if (t.value) { const ph = t.closest(".ph-moves").dataset.phase; m.o[ph] = { ...(m.o[ph] || (ph === "enter" ? { style: "block" } : {})), moves: [...(m.o[ph]?.moves || []), t.value] }; putBack(m); tidy(); changed(); redraw(); } return; }
    const structural = t.matches(".mo-en, .mo-ex, .mo-pa, .mo-pa-c, .mo-en-w, .mo-ex-w, .mo-pa-w");   // fields that show or hide others (Smooth curve: whether Turns along the way can be ticked)
    const o = m.o, num = (cls, key) => { if (t.classList.contains(cls)) { if (t.value === "" || !Number.isFinite(boxNum(t))) delete o[key]; else o[key] = boxNum(t); } };
    if (m.ti == null) {
      num("cc-x", "x"); num("cc-lift", "lift"); num("cc-size", "size"); num("cc-delay", "delay");
      if (t.classList.contains("cc-rot")) { if (Number(t.value)) o.rotate = Number(t.value); else delete o.rotate; }
      if (t.classList.contains("cc-op")) { if (Number(t.value) < 100) o.opacity = Number(t.value); else delete o.opacity; }
      if (t.classList.contains("cc-faces")) { if (t.value) o.faces = t.value; else delete o.faces; }   // (2026-12-03) faces, not flip
      if (t.classList.contains("cc-talks")) { if (t.value) o.talks = t.value === "yes"; else delete o.talks; }
      if (t.classList.contains("cc-lipsync")) { if (t.value === "no") o.lipsync = false; else delete o.lipsync; }   // (2026-12-12, owner) lip sync is on unless turned off
      if (t.classList.contains("cc-pose")) { if (t.value) o.pose = t.value; else delete o.pose; }
      if (t.classList.contains("cc-mv-add")) { if (t.value) { o.moves = [...(o.moves || []), t.value]; putBack(m); tidy(); changed(); redraw(); } return; }
      if (t.hasAttribute("data-ccs")) { const b = blockOf(o.block) || blockOf(st.slots.character), sdef = (b?.settings || []).find((x) => x.key === t.dataset.ccs); if (sdef) { o.settings = { ...(o.settings || {}) }; o.settings[sdef.key] = sdef.type === "number" ? Number(t.value) : t.value; } }
    } else {
      num("ti-x", "x"); num("ti-y", "y"); num("ti-size", "size"); num("ti-delay", "delay");
      if (t.classList.contains("ti-rot")) { if (Number(t.value)) o.rotate = Number(t.value); else delete o.rotate; }
      if (t.classList.contains("ti-op")) { if (Number(t.value) < 100) o.opacity = Number(t.value); else delete o.opacity; }
      if (t.classList.contains("ti-move")) { if (t.value) o.move = t.value; else delete o.move; }
      if (t.hasAttribute("data-tis")) { const sdef = (blockOf(st.slots.things)?.settings || []).find((x) => x.key === t.dataset.tis); if (sdef) { o.settings = { ...(o.settings || {}) }; o.settings[sdef.key] = sdef.type === "number" ? Number(t.value) : t.type === "checkbox" ? t.checked : t.value; } }
    }
    if (t.className.startsWith("mo-")) readCastMotion(m.w, o);
    putBack(m);
    const sv = t.type === "range" ? t.parentElement.querySelector(".bs-v") : null; if (sv) sv.textContent = sv.textContent.replace(/^[^ ]*/, t.value);
    tidy();
    if (structural) { changed(); redraw(); return; }
    castSaysNow(box, st, ui.ctab);
    clearTimeout(wireCastPanel.t); wireCastPanel.t = setTimeout(changed, 250);
  });
  $(".cast-reset", box)?.addEventListener("click", () => { reset(); changed(); redraw(); });
}
// The block that turns a part off (no text, no captions, no camera move, a cut, no sound…), if its kind has one.
const offBlock = (k) => TPL().blocks.find((b) => b.kind === k && b.builtin && ["none", "still", "cut", "off", "silent", "silence"].includes(b.motion)) || null;
const NEED_WORD = { required: "needed", optional: "optional", none: "not used" };
