// ---- ✎ Edit → Movements (a rigged picture): its movements as cards on the left, the player and the chosen one's
// settings on the right. Only movements from the catalog: ＋ Add one, or ＋ New (into the catalog first, then here).
const MV = { id: "", st: null, sel: "talk", mode: "" };
function movesPanel(x, embedded = false) {
  if (MV.id !== x.id) Object.assign(MV, { id: x.id, st: JSON.parse(JSON.stringify(x.moves || {})), sel: "talk", mode: "" });
  return `<div class="mv-box"><div class="mv-grid"><div class="mv-left"></div>
      <div class="mv-right"><div class="row" style="gap:8px"><b class="mv-playing">Playing</b><span class="grow"></span><button type="button" class="ghost small icon-only mv-go" data-tip="Play it again" aria-label="Play it again">↻</button></div>
        <div class="mv-misfit"></div><div class="mv-stage tp-stage"></div><div class="mv-sel"></div></div></div>
    ${embedded ? `<div class="muted" style="font-size:var(--size-small);margin-top:10px">They're kept with the drawing when you add it.</div>` : `<div class="row window-buttons"><button type="button" class="ghost mv-reset">Back to as built</button><button type="button" class="mv-save">Save movements</button></div>`}</div>`;
}
function wireMovesPanel(root, x, opts = {}) {
  const box = $(".mv-box", root), parts = opts.parts ? opts.parts() : x.model ? addOn("3d-player")?.parts(x) || [] : x.rig || [], st = MV.st, type = x.model ? "3d" : "rigged-2d";
  box.classList.toggle("for-3d", type === "3d");
  st.moves ||= {}; st.custom ||= [];
  const acts = opts.noActs ? [] : Object.entries(MOVE_ACTS).filter(([k, [need]]) => need.some((p) => parts.includes(p)) || (k === "idle" && x.model));   // (a scene's element: its own movements only)
  const drawCards = () => {   // (code review 2026-12-08 #5) the cards on the left alone: typing or sliding on the right keeps its focus
    const cardA = ([k, [, l]]) => { const m = st.moves[k] || {}; return `<button type="button" class="mv-card ${MV.sel === k ? "on" : ""} ${m.on === false ? "off" : ""}" data-sel="${k}"><b>${esc(l)}</b><span class="muted">${m.on === false ? "off" : [m.speed && m.speed !== 1 ? `speed ${m.speed}×` : "", m.amount != null && m.amount !== 1 ? `amount ${m.amount}×` : "", (m.sfx || []).length ? `🔊 ${m.sfx.length}` : ""].filter(Boolean).join(" · ") || "as built"}</span><span class="badge">built in</span></button>`; };
    const cardC = (c, n) => { const mv = movementOf(c.movement), name = mv?.name || c.name || "Move"; const miss = mv && !moveFits(mv, parts);
      return `<button type="button" class="mv-card ${MV.sel === "c" + n ? "on" : ""} ${c.on === false ? "off" : ""}" data-sel="c${n}"><b>${esc(name)}</b><span class="muted">${c.on === false ? "off" : esc(short(mv?.description || "", 70))}${(c.sfx || []).length && c.on !== false ? ` · 🔊 ${c.sfx.length}` : ""}</span>${miss ? `<span class="badge waiting" data-tip="It moves parts this drawing doesn't have">no such part</span>` : ""}</button>`; };
    const poses = (S.poses || []).filter((q) => moveType(q) === type);   // (2026-12-09) a ready pose from Catalog → Templates → Poses: held under every movement
    $(".mv-left", box).innerHTML = `<div class="muted" style="font-size:var(--size-small);margin-bottom:6px">Parts: ${esc(parts.join(", "))}</div>
      ${opts.noActs || !poses.length ? "" : `<label class="row mv-pose-row" style="gap:6px;margin:0 0 8px;font-size:var(--size-note)" data-tip="Holds its arms, legs and head at a ready pose's angles (Catalog → Templates → Poses); movements still play over it. Parts it hasn't got are left as drawn.">🧍 Pose <select class="mv-pose" style="width:auto"><option value="">None (as drawn)</option>${poses.map((q) => `<option value="${esc(q.id)}" ${st.pose === q.id ? "selected" : ""}>${esc(q.name)}${poseFits(q, parts) ? "" : " (some parts missing)"}</option>`).join("")}</select> ${fromCatalog("poses")}</label>`}
      <div class="mv-cards">${acts.map(cardA).join("")}${st.custom.map(cardC).join("")}</div>
      <div class="row" style="gap:6px;margin-top:8px;flex-wrap:wrap"><button type="button" class="ghost small mv-add">＋ Assign movement</button><button type="button" class="ghost small mv-new">＋ New movement</button></div>`;
  };
  const draw = () => { drawCards(); drawSel(); };
  const drawSel = () => {
    const sel = $(".mv-sel", box);
    if (MV.mode === "add") {
      const have = new Set(st.custom.map((c) => c.movement)), list = (S.movements || []).filter((m) => !m.action && moveType(m) === type && !have.has(m.id) && moveFitsAll(m, parts, x.tags || []));   // only ones whose every part it has (2026-12-01; it used to be at least one)
      sel.innerHTML = `<div class="row between"><span><b>Assign movement</b> ${fromCatalog("movements")}</span><button type="button" class="ghost small mv-back">Cancel</button></div><input type="search" class="mv-q" placeholder="Search movements…" style="margin-top:6px">
        <div class="mv-pick">${list.map((m) => `<button type="button" class="mv-card" data-add="${esc(m.id)}" data-text="${esc([m.name, m.description, ...(m.tags || [])].join(" ").toLowerCase())}"><b>${esc(m.name)}</b><span class="muted">${esc(short(m.description || "", 90))}</span>
          <span class="muted" style="font-size:var(--size-tiny)">${moveParts(m).map((p) => `${partIn(m, parts, p) ? "✓" : "✕"} ${esc(p)}`).join(" · ")}</span></button>`).join("") || `<div class="muted">No other movement in the catalog moves only parts it has (${esc(parts.join(", "))}). Make one with ＋ New movement: the others are there to start from.</div>`}</div>`;
      return;
    }
    if (MV.mode === "new") {
      // (2026-12-01) the catalog's movements made for other parts: one can be the start of the new one (its steps copied, to
      // point at this picture's parts)
      const others = (S.movements || []).filter((m) => !m.action && moveType(m) === type && !moveFitsAll(m, parts, x.tags || [])), from = MV.newFrom ? movementOf(MV.newFrom) : null;
      sel.innerHTML = `<div class="mv-new-box"><div class="row between"><b>A new movement</b><button type="button" class="ghost small mv-back">Cancel</button></div><div class="muted" style="font-size:var(--size-small)">It goes into Catalog → Templates → Movements first (so any picture can use it), then onto this one. It plays above as you change it.</div>
        ${others.length ? `<details class="mv-others" ${MV.newFrom ? "open" : ""}><summary>Start from a movement made for other parts</summary><div class="muted" style="font-size:var(--size-small);margin:4px 0">Each moves a part this picture doesn't have (✕; it has ${esc(parts.join(", "))}). Pick one to copy its steps, then point those at its own parts.</div>
          <div class="mv-pick">${others.map((m) => `<button type="button" class="mv-card ${MV.newFrom === m.id ? "on" : ""}" data-from="${esc(m.id)}"><b>${esc(m.name)}</b><span class="muted">${esc(short(m.description || "", 80))}</span><span class="muted" style="font-size:var(--size-tiny)">${moveParts(m).map((p) => `${partIn(m, parts, p) ? "✓" : "✕"} ${esc(p)}`).join(" · ")}</span></button>`).join("")}</div></details>` : ""}
        ${movementForm(from ? { name: `${from.name} (for this)`.slice(0, 40), description: from.description || "", steps: structuredClone(from.steps || []), when: from.when, ...(from.once ? { once: true } : {}) } : { steps: [{ part: parts.find((p) => !p.startsWith("mouth")) || parts[0] || "head", kind: "swing" }] })}<div class="row" style="justify-content:flex-end;margin-top:8px"><button type="button" class="small mv-new-save">Save to the catalog and add</button></div></div>`;
      // (code review 2026-12-08 #41) wired on the box just drawn: wiring the lasting panel again on every drawing made ＋ A step add two or three
      wireMovementForm($(".mv-new-box", sel), () => { clearTimeout(drawSel.t); drawSel.t = setTimeout(play, 400); });
      return;
    }
    const isAct = !MV.sel.startsWith("c"), c = isAct ? (st.moves[MV.sel] || {}) : st.custom[Number(MV.sel.slice(1))];
    if (!c) { sel.innerHTML = ""; return; }
    const mv = isAct ? null : movementOf(c.movement), title = isAct ? MOVE_ACTS[MV.sel][1] : mv?.name || c.name || "Move";
    const num = (k, l, min, max, stp) => `<label>${l}</label><span class="row" style="gap:8px"><input type="range" class="mvs-${k}" min="${min}" max="${max}" step="${stp}" value="${c[k] ?? 1}" style="flex:1"><span class="mvs-v">${Number(c[k] ?? 1).toFixed(2)}×</span></span>`;
    sel.innerHTML = `<div class="row between"><b>${esc(title)}</b>${isAct ? "" : `<button type="button" class="ghost small danger mvs-del">Take it off</button>`}</div>
      <div class="muted" style="font-size:var(--size-small)">${esc(isAct ? (S.movements || []).find((m) => m.action === MV.sel)?.description || "" : mv?.description || "")}</div>
      <div class="ss-grid" style="margin-top:8px"><label>On</label><label class="check" style="margin:0"><input type="checkbox" role="switch" class="mvs-on" ${c.on !== false ? "checked" : ""}> It does this</label>
        ${num("speed", "Speed", 0.25, 4, 0.05)}${["talk", "blink", "idle"].includes(MV.sel) ? "" : num("amount", "Amount", 0, 3, 0.05)}
        ${MV.sel === "wave" ? `<label>Arm</label><select class="mvs-part"><option value="">The outer one</option>${["arm-l", "arm-r"].filter((p) => parts.includes(p)).map((p) => `<option value="${p}" ${c.part === p ? "selected" : ""}>${p === "arm-l" ? "Left" : "Right"}</option>`).join("")}</select>` : ""}
        ${isAct ? "" : `<label>When</label><select class="mvs-when"><option value="">As the movement says (${esc((MOVE_WHEN.find(([k]) => k === (mv?.when || "always")) || MOVE_WHEN[0])[1].toLowerCase())})</option>${optionList(MOVE_WHEN, c.when)}</select>
        <label>Plays</label><select class="mvs-once"><option value="">As the movement says (${mv?.once ? "once" : "over and over"})</option><option value="loop" ${c.once === false ? "selected" : ""}>Over and over</option><option value="once" ${c.once === true ? "selected" : ""}>Once</option></select>`}
        <label>Note</label><input class="mvs-note" maxlength="300" value="${esc(c.note || "")}" placeholder="How it should look on this one (agents read it)"></div>
      ${moveSfxBox(c.sfx)}
      <label class="check" style="margin-top:10px" data-tip="Do it this picture's own way: any parts and moves, under this movement's name. Without it, the movement's own way (or its way for this kind of picture) is used."><input type="checkbox" role="switch" class="mvs-own" ${c.steps ? "checked" : ""}> <b>Its own way</b> <span class="muted" style="font-weight:400">(overrides the catalog's)</span></label>
      ${c.steps ? stepsBox(c.steps, false, "mvs-steps") : `<div class="muted" style="font-size:var(--size-small)">Done ${(() => { const base = isAct ? (S.movements || []).find((m) => m.action === MV.sel) : mv, w = isAct && type === "3d" ? null : wayFor(base, x.tags || []); return w ? `the way for pictures tagged ${esc(w.tags.join(", "))}` : isAct ? "the way the studio draws it" : "the catalog's way"; })()}.</div>`}
      ${mv && !mv.builtin ? `<a href="${addr("templates", "movements")}" class="small mvs-open" style="display:inline-block;margin-top:6px">Change the movement itself in the catalog ↗</a>` : ""}`;
    if ($(".mvs-steps", sel)) wireStepsBox($(".mvs-steps", sel), () => { const cc = cur(); cc.steps = readSteps($(".mvs-steps", sel)); if (!cc.steps.length) delete cc.steps; clearTimeout(play.t); play.t = setTimeout(play, 400); });
  };
  const cur = () => (MV.sel.startsWith("c") ? st.custom[Number(MV.sel.slice(1))] : (st.moves[MV.sel] ||= {}));
  const setSfx = (c, list) => { if (list.length) c.sfx = list; else delete c.sfx; };
  const tidy = () => { Object.keys(st.moves).forEach((k) => { if (!Object.keys(st.moves[k]).length) delete st.moves[k]; }); };
  // what plays is the chosen card on its own (the others still), in the scene that shows it: waving, walking in, else talking
  const play = () => {
    const all = JSON.parse(JSON.stringify(st)), quiet = Object.fromEntries(Object.keys(MOVE_ACTS).map((k) => [k, { on: false }]));
    let moves, motion = "talk", label = "";
    const posed = () => { if (all.pose && moves) moves.pose = all.pose; };
    if (MV.mode === "new") { const f = readMovementForm($(".mv-sel", box)); moves = { moves: { ...quiet, talk: all.moves.talk || {} }, custom: [{ steps: f.steps, when: f.when }] }; label = f.name || "The new movement"; }
    else if (MV.sel.startsWith("c")) { const c = all.custom[Number(MV.sel.slice(1))]; moves = { moves: { ...quiet, talk: all.moves.talk || {} }, custom: c ? [{ ...c, on: true }] : [] }; label = movementOf(c?.movement)?.name || c?.name || "Move"; }
    else { const a = MV.sel; moves = { moves: { ...quiet, [a]: { ...(all.moves[a] || {}), on: true }, ...(a === "nod" ? { talk: all.moves.talk || {} } : {}) } }; motion = a === "wave" ? "wave" : a === "walk" ? "walk-in" : "talk"; label = MOVE_ACTS[a]?.[1] || a; }
    posed();
    const own = MV.mode !== "new" && MV.sel.startsWith("c") ? all.custom[Number(MV.sel.slice(1))] : null;   // (2026-12-24) one made for another kind of character plays, with a warning; its own way (own steps) is made for it
    showMisfit($(".mv-misfit", box), own && !own.steps ? moveMisfit(movementOf(own.movement), x, parts) : "");
    $(".mv-playing", box).textContent = `Playing: ${label}${all.pose ? ` · pose ${poseOf(all.pose)?.name || ""}` : ""}`;
    playMoves($(".mv-stage", box), opts.pic ? { ...opts.pic(), tags: x.tags || [] } : { url: "/" + x.url.replace(/^\//, ""), tags: x.tags || [], model: x.model, aspect: x.model_meta?.aspect }, moves, motion, x.name);
  };
  box.addEventListener("click", async (e) => {
    const card = e.target.closest("[data-sel]"), add = e.target.closest("[data-add]");
    if (card) { MV.sel = card.dataset.sel; MV.mode = ""; draw(); play(); return; }
    if (add) { st.custom.push({ movement: add.dataset.add }); MV.sel = "c" + (st.custom.length - 1); MV.mode = ""; draw(); play(); return; }
    if (e.target.closest(".mv-add")) { MV.mode = "add"; drawSel(); return; }
    if (e.target.closest(".msx-add")) { const a = sfxAudio()[0], c = cur(); if (!a) return; setSfx(c, [...(c.sfx || []), { audio: a.id, when: "start" }]); tidy(); draw(); play(); return; }
    if (e.target.closest(".msx-del")) { const c = cur(), k = Number(e.target.closest(".msx-row").dataset.i); setSfx(c, (c.sfx || []).filter((_, j) => j !== k)); tidy(); draw(); play(); return; }
    if (e.target.closest(".msx-play")) { const r = e.target.closest(".msx-row"), a = audioOf($(".msx-aud", r).value); if (a) playToggle(`msx:${r.dataset.i}:${a.id}`, audUrl(a), { btn: e.target.closest(".msx-play") }); return; }
    if (e.target.closest(".mv-new")) { MV.mode = "new"; MV.newFrom = ""; drawSel(); play(); return; }
    const from = e.target.closest("[data-from]");   // New movement, started from one made for other parts
    if (from) { MV.newFrom = MV.newFrom === from.dataset.from ? "" : from.dataset.from; drawSel(); play(); return; }
    if (e.target.closest(".mv-back")) { MV.mode = ""; drawSel(); return; }
    if (e.target.closest(".mvs-del")) { st.custom.splice(Number(MV.sel.slice(1)), 1); MV.sel = "talk"; draw(); play(); return; }
    if (e.target.closest(".mv-new-save")) {
      const f = readMovementForm($(".mv-sel", box));
      if (!f.name) return toast("Give the movement a name.");
      const d = await call("POST", "movements", { ...f, type }).catch(() => null);
      if (!d) return;
      S.movements = [d, ...(S.movements || [])];
      st.custom.push({ movement: d.id }); MV.sel = "c" + (st.custom.length - 1); MV.mode = "";
      toast(`“${d.name}” is in Catalog → Templates → Movements, and on “${x.name}”`);
      draw(); play();
    }
  });
  box.addEventListener("input", (e) => {
    const c = cur(), t = e.target;
    if (t.matches(".mvs-speed, .mvs-amount")) { const k = t.matches(".mvs-speed") ? "speed" : "amount"; c[k] = Number(t.value); if (c[k] === 1) delete c[k]; t.parentElement.querySelector(".mvs-v").textContent = Number(t.value).toFixed(2) + "×"; }
    else if (t.matches(".mvs-note")) { if (t.value.trim()) c.note = t.value.trim(); else delete c.note; }
    else if (t.closest(".msx-row")) { if (t.matches("select")) return; setSfx(c, readMoveSfx(box)); tidy(); clearTimeout(play.t); play.t = setTimeout(play, 500); return; }
    else if (t.matches(".mv-q")) { filterShown(t.value, $$(".mv-pick [data-add]", box)); return; }
    else return;
    tidy(); clearTimeout(play.t); play.t = setTimeout(() => { drawCards(); play(); }, 350);   // (code review 2026-12-08 #5) not drawSel: it would rebuild the field being typed in
  });
  box.addEventListener("change", (e) => {
    if (e.target.matches(".mv-pose")) { if (e.target.value) st.pose = e.target.value; else delete st.pose; play(); return; }
    const c = cur(), t = e.target;
    if (t.matches(".mvs-on")) { if (t.checked) delete c.on; else c.on = false; }
    else if (t.matches(".mvs-own")) {   // its own way: starts as the way it's done now
      if (!t.checked) delete c.steps;
      else { const base = MV.sel.startsWith("c") ? movementOf(c.movement) : (S.movements || []).find((m) => m.action === MV.sel), w = wayFor(base, x.tags || []);
        c.steps = JSON.parse(JSON.stringify(w?.steps || base?.steps || [{ part: (MOVE_ACTS[MV.sel]?.[0] || []).find((p) => parts.includes(p)) || parts[0] || "head", kind: "swing" }])); }
      draw(); play(); return;
    }
    else if (t.matches(".mvs-part")) { if (t.value) c.part = t.value; else delete c.part; }
    else if (t.matches(".mvs-when")) { if (t.value) c.when = t.value; else delete c.when; }
    else if (t.matches(".mvs-once")) { if (t.value) c.once = t.value === "once"; else delete c.once; }
    else if (t.closest(".msx-row")) { setSfx(c, readMoveSfx(box)); tidy(); if (t.matches(".msx-when")) draw(); play(); return; }
    else return;
    tidy(); draw(); play();
  });
  $(".mv-go", box).onclick = play;
  const save = async (mv) => {
    const d = opts.save ? await opts.save(mv).catch(() => null) : await call("POST", `images/${x.id}`, { moves: (mv.custom || []).length || Object.keys(mv.moves || {}).length || mv.pose ? mv : null }).catch(() => null);
    if (!d) return;
    if (opts.save) { MV.id = ""; toast("Movements saved for this variant: scenes use them from now on"); $("#modal").close(); return; }
    Object.assign(x, { moves: d.moves }); MV.id = "";
    const at = (S.images || []).findIndex((y) => y.id === x.id); if (at >= 0) S.images[at] = { ...S.images[at], moves: d.moves };
    toast("Movements saved: scenes use them from now on");
    $("#modal").close();
  };
  wireMovesPanel.play = play;
  if (opts.embedded) { draw(); play(); return; }
  $(".mv-save", box).onclick = () => { tidy(); save({ ...(Object.keys(st.moves).length ? { moves: st.moves } : {}), ...(st.custom.length ? { custom: st.custom } : {}), ...(st.pose ? { pose: st.pose } : {}) }); };
  if (opts.resetLabel) $(".mv-reset", box).textContent = opts.resetLabel;
  $(".mv-reset", box).onclick = () => { if (confirm(opts.save ? "Play the picture's movements again (this variant's own go)?" : "Back to how it moves as built (every change here goes)?")) save({}); };
  $("#modal").addEventListener("close", () => { $(".mv-stage", box)?._stop?.(); MV.id = ""; }, { once: true });
  draw(); play();
}
const RIG_ACTS = [["mouth-open", "talks"], ["eyes", "blinks"], ["eye-l", "blinks"], ["arm-r", "waves"], ["arm-l", "waves"], ["leg-l", "walks"], ["head", "nods"]];
const rigSummary = (rig) => [...new Set(RIG_ACTS.filter(([p]) => rig.includes(p)).map(([, a]) => a))].join(", ") || `${rig.length} parts`;
function wireImageLibrary() {
  setTimeout(measureLibrary, 1500);   // things not measured yet (new ones) are measured in the background
  $$("#img-lib .img-item[data-anim]").forEach((fig) => {   // an animation plays while the pointer is on it
    let stop = null, turn = 0;
    fig.addEventListener("mouseenter", async () => {
      if (stop || $(".lt-hover", fig)) return;
      const mine = ++turn, spot = Object.assign(document.createElement("div"), { className: "lt-hover" });
      spot.dataset.lottie = fig.dataset.anim;
      fig.prepend(spot);
      const s = await playLotties(fig);
      if (mine !== turn) { s?.(); return; }   // (code review 2026-12-08 #46) left before it loaded: stopped, so the next hover plays it again
      stop = s;
    });
    fig.addEventListener("mouseleave", () => { turn++; stop?.(); stop = null; $(".lt-hover", fig)?.remove(); });
  });
  $("#im-add").onclick = () => addDialog("images");
  wireImgShelf(() => { renderPage(); lazyMedia(); });
  wireMTabs("images", () => { renderPage(); lazyMedia(); });
  const again = () => { delete PG.img; renderPage(); lazyMedia(); };
  wireTagFilter("img", again);
  wireAccFilter("img", again);
  wireSearch("img", again);
  wireMeaning("img", again);
  wireWords("img", again);
  wirePageBars($("#img-lib"), () => {   // another page: the shown pictures are let go first
    $$("#img-lib .img-item img").forEach((im) => { im.removeAttribute("src"); im.removeAttribute("data-src"); });
    renderPage();
    lazyMedia();
  });
  $("#im-hidden").onchange = (e) => { SHOW_HIDDEN = e.target.checked; again(); };
  $("#im-faulty").onchange = (e) => { prefs.imgHideFaulty = e.target.checked; savePrefs(); again(); };   // (2026-12-19) Filters → Hide faulty
  $$(".img-item").forEach((fig) => { $(".im-edit", fig).onclick = () => mediaEdit("images", fig.dataset.img); });
}
// (2026-12-03) the drawing desk is an add-on (user-additional-features/drawing desk); which desk a picture opens on stays here (variants use it)
const deskModeOf = (im) => (im.tags || []).includes("place") || (im.tags || []).includes("background") ? "scene" : (im.tags || []).includes("character") || (im.rig || []).some((p) => ["head", "arm-l", "arm-r", "leg-l", "leg-r"].includes(p)) ? "character" : "object";
function editSite(x, kind = "video", medium = "") {
  const st = x || { name: "", url: "https://", note: "", domains: [], plan: "free + paid", kind, type: "website", ...(medium ? { media: [medium] } : {}) };
  modal(`
    <h2>${x ? `Edit your ${x.type === "api" ? "open API" : "website"}` : "Add your own website or open API"}</h2>
    <div class="muted">A website you use (free or paid), or an open API (a free service asked directly, with no account). It's kept in <code>user-data/connections/sites/</code>.</div>
    <label>Type</label><select name="type"><option value="website" ${st.type === "api" ? "" : "selected"}>Website: a page you open and use</option><option value="api" ${st.type === "api" ? "selected" : ""}>Open API: a free service asked directly (no account)</option></select>
    <label>Name</label><input name="name" required value="${esc(st.name)}" ${x ? "readonly" : ""} placeholder="e.g. My favourite generator">
    <label>Address (the page the studio opens, or the API's documentation)</label><input name="url" required type="url" pattern="https?://.+" value="${esc(st.url)}">
    <label>Kind</label>
    <select name="kind">${SITE_KINDS.map((k) => `<option value="${k}" ${siteKind(st) === k ? "selected" : ""}>${SITE_KIND_WHAT[k]}</option>`).join("")}</select>
    <div class="site-media" ${["scoring", "background-removal"].includes(siteKind(st)) ? "" : "hidden"}><label>Works on</label><select name="media">${Object.entries(MEDIUM_WORD).map(([k, l]) => `<option value="${k}" ${siteMedia(st)[0] === k ? "selected" : ""}>${l[0].toUpperCase() + l.slice(1)}</option>`).join("")}</select></div>
    <div class="api-only" ${st.type === "api" ? "" : "hidden"}><label>Test address (optional: a small search that answers quickly; empty = the address above)</label><input name="test" type="url" value="${esc(st.test || "")}" placeholder="https://api.example.org/search?q=cat&limit=1"></div>
    <label>Plan</label>
    <select name="plan">${["free", "free + paid", "paid"].map((p) => `<option ${p === (st.plan || "free + paid") ? "selected" : ""}>${p}</option>`).join("")}</select>
    <label>Notes (price, credits, watermark, what it's good at)</label><textarea name="note" rows="2">${esc(st.note)}</textarea>
    <label>Extra download domains (optional, comma-separated)</label><input name="domains" value="${esc((st.domains || []).join(", "))}" placeholder="e.g. cdn.example-video.com">
    <div class="muted" style="font-size:var(--size-small)">Only needed if the site's videos come from a different domain than its address, and downloads stay <i>waiting</i>. Open the video in Finder → Get Info → "Where from" shows it.</div>
    <div class="row" style="margin-top:16px;justify-content:space-between">
      <span>${x ? `<button type="button" class="danger" id="site-del">Remove</button>` : ""}</span>
      <span class="row"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></span>
    </div>`, async (fd) => {
    const body = Object.fromEntries(fd);
    if (x) body.id = x.id;
    if (!["scoring", "background-removal"].includes(body.kind)) delete body.media;
    const page = connPageOf(body);   // show it in its own part of Connections
    const was = x && { id: x.id, name: x.name, url: x.url, note: x.note || "", plan: x.plan, kind: siteKind(x), type: x.type || "website", test: x.test || "", domains: (x.domains || []).join(", "), ...(x.media ? { media: x.media } : {}) };   // (code review 2026-12-08 #7) its "Works on" too
    let sid = x?.id;
    const saved = await act(x ? `Edited the site “${x.name}”` : `Added the site “${body.name}”`,
      async () => { const d = await call("POST", "sites", sid ? { ...body, id: sid } : body); sid = d.id; return d; },
      () => x ? call("POST", "sites", was) : call("DELETE", `sites/${sid}`), addr(page)).catch(() => null);
    if (!saved) return false;
    toast(`${saved.name} saved in ${KIND_INFO[siteKind(saved)][0]}`);
    go(page);
    setTimeout(() => { const card = $(`[data-site-tile="${CSS.escape(saved.id)}"]`); card?.scrollIntoView({ block: "center" }); card?.classList.add("flash"); }, 60);
  });
  $('#modal-body [name="type"]').onchange = (e) => { $("#modal-body .api-only").hidden = e.target.value !== "api"; };
  $('#modal-body [name="kind"]').addEventListener("change", (e) => { $("#modal-body .site-media").hidden = !["scoring", "background-removal"].includes(e.target.value); });
  $("#site-del")?.addEventListener("click", async () => {
    if (!confirm(`Remove "${x.name}"? It moves to Recently deleted (⚙ ▾), where you can bring it back.`)) return;
    await call("DELETE", `sites/${x.id}`).then(() => $("#modal").close()).catch(() => {});
  });
}

