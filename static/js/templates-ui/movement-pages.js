function renderAspects() {
  const all = S.aspects || [], sk = "asp", tagsOf = (a) => [a.builtin ? "built in" : "yours", ...(a.tags || []), ...(a.positions ? ["positions"] : [])];
  const tf = tagFilter(sk, all, tagsOf), list = sortList(sk, tf.list.filter((a) => matches(sk, [a.id, a.name, a.description, ...tagsOf(a)].join(" "))));
  const cur = ASP.draft || all.find((a) => a.id === ASP.sel) || null, ro = false;   // every part can be changed (a built-in one comes back with ↺ As built)
  const posRow = (p) => `<div class="asp-pos"><input class="ap-id" maxlength="16" value="${esc(p.id || "")}" placeholder="open" aria-label="Id" ${ro ? "disabled" : ""}><input class="ap-name" maxlength="30" value="${esc(p.name || "")}" placeholder="Open" aria-label="Name" ${ro ? "disabled" : ""}>${ro ? "<span></span>" : `<button type="button" class="ghost small icon-only ap-del" aria-label="Remove this position" data-tip="Remove this position">✕</button>`}
    <input class="ap-note" maxlength="120" value="${esc(p.note || "")}" placeholder="When it shows, e.g. while a word is spoken" aria-label="When it shows" ${ro ? "disabled" : ""}></div>`;
  $("#main").innerHTML = `
    ${catalogNav("aspects")}
    ${tplSubNav("aspects")}
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Movable aspects</h2>${help("The parts of a drawing that can move: a head, eyes, a mouth, arms, legs, a tail, wings… Each has an id: in an SVG it's the group id=\"ps-<id>\" (a part with positions has one group per position: ps-mouth-open, ps-mouth-closed). Its tags say what kind of drawing can have it: character, place or thing. The drawing board (Catalog → Images → ＋ Add images → Make an SVG → Draw…) offers a part as a layer only when it's listed here with that kind's tag, so drawings and movements always use the same names. Where it turns from (its pivot) is where a swing or nod turns it. Movements (the tab before this one) move these parts. Places don't move in scenes yet: their parts are kept for later.")}</div>
      <button type="button" class="icon-only asp-new" data-tip="A new movable part" aria-label="New movable part">＋</button></div></div>
    <div class="tp-layout"><div class="tp-list"><div class="row tp-search"><span class="grow"></span>${searchBox(sk, "Search parts…")}${sortSelect(sk, all)}</div>${tf.html}
      <div class="card-grid tp-grid" data-ct-page="aspects">${list.map((a) => `<div class="tp-card ${cur?.id === a.id && !ASP.draft ? "on" : ""}" data-asp="${esc(a.id)}" tabindex="0" role="button"><div class="tp-card-body"><b class="tp-name">${esc(a.name)}</b>
        <code class="muted" style="font-size:11px" data-ct="id">ps-${esc(a.id)}${a.positions ? `-{${a.positions.map((p) => esc(p.id)).join(",")}}` : ""}</code>
        <div class="muted tp-note" data-ct="desc">${esc(a.description || "")}</div><div class="tag-line" data-ct="tags">${(a.tags || []).map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("")}</div>
        ${a.positions ? `<div class="muted" style="font-size:11px" data-ct="positions">Positions: ${a.positions.map((p) => esc(p.name)).join(", ")}</div>` : ""}
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${a.builtin ? "" : "ready"}" data-ct="creator">${a.builtin ? "built in" : "yours"}</span>${a.edited ? `<span class="badge waiting">changed</span>` : ""}${ctWhen(a)}</div></div></div>`).join("") || emptyBox()}</div></div>
    <div class="tp-play card asp-side">${cur ? `<b>${esc(cur.name || "A new part")}</b>
      <label>Id <span class="muted" style="font-weight:400">its name in drawings (ps-…)</span></label><input class="as-id" maxlength="31" value="${esc(cur.id || "")}" placeholder="e.g. trunk, antenna-l" ${ro || !ASP.draft ? "disabled" : ""}>
      <label>Name</label><input class="as-name" maxlength="40" value="${esc(cur.name || "")}" ${ro ? "disabled" : ""}>
      <label>Description <span class="muted" style="font-weight:400">what it is and how it moves (agents read it)</span></label><textarea class="as-desc" rows="3" maxlength="300" ${ro ? "disabled" : ""}>${esc(cur.description || "")}</textarea>
      <label>What can have it</label><div class="row" style="gap:10px">${["character", "place", "thing"].map((k) => `<label class="check" style="margin:0"><input type="checkbox" class="as-kind" value="${k}" ${(cur.tags || []).includes(k) ? "checked" : ""} ${ro ? "disabled" : ""}> ${k}</label>`).join("")}</div>
      <label>Other tags</label>${ro ? `<div>${(cur.tags || []).filter((t) => !["character", "place", "thing"].includes(t)).map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join(" ") || `<span class="muted">none</span>`}</div>` : tagEditor("as_tags", (cur.tags || []).filter((t) => !["character", "place", "thing"].includes(t)).join(", "))}
      <label>Turns from</label><select class="as-pivot" ${ro ? "disabled" : ""}>${ASP_PIVOTS.map(([k, l]) => `<option value="${k}" ${(cur.pivot || "centre") === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <label>Positions <span class="muted" style="font-weight:400">a layer each (two or more), or none</span></label>
      <div class="asp-pos asp-head" ${(cur.positions || []).length ? "" : "hidden"}><span>Id ${help("Its name in the drawing: the layer is ps-<part>-<id>, e.g. ps-mouth-open. Lower-case letters.")}</span><span>Name ${help("What it's called on screen, e.g. Open.")}</span><span></span></div><div class="asp-poss">${(cur.positions || []).map(posRow).join("")}</div>${ro ? "" : `<button type="button" class="ghost small ap-add">＋ A position</button>`}
      <div class="row" style="justify-content:flex-end;gap:8px;margin-top:12px">${ro ? "" : `${ASP.draft ? "" : cur.builtin ? (cur.edited ? `<button type="button" class="ghost small as-del" data-tip="Back to how it was built">↺ As built</button>` : "") : `<button type="button" class="ghost danger small as-del">Delete</button>`}<button type="button" class="ghost small as-cancel">${ASP.draft ? "Cancel" : "Close"}</button><button type="button" class="small as-save">${ASP.draft ? "Add the part" : "Save"}</button>`}</div>`
      : `<div class="muted" style="font-size:13px">Click a part to see or change it (built-in ones too), or ＋ to add one (a trunk, antennae, a jaw…).</div>`}</div></div>`;
  const side = $(".asp-side");
  wireTagFilter(sk, renderAspects); wireSearch(sk, renderAspects);
  wireTagEditors(side);
  $$("[data-asp]").forEach((el) => { el.onclick = () => { ASP.sel = el.dataset.asp; ASP.draft = null; renderAspects(); }; el.onkeydown = (e) => { if (e.key === "Enter") el.click(); }; });
  $(".asp-new").onclick = () => { ASP.draft = { id: "", name: "", description: "", tags: ["character"], pivot: "centre" }; renderAspects(); };
  $(".as-cancel", side)?.addEventListener("click", () => { ASP.draft = null; ASP.sel = ""; renderAspects(); });
  $(".ap-add", side)?.addEventListener("click", () => { const t = document.createElement("div"); t.innerHTML = posRow({}); $(".asp-poss", side).append(t.firstElementChild); $(".asp-head", side).hidden = false; $(".asp-poss .ap-id:last-of-type", side); $$(".asp-poss .ap-id", side).at(-1)?.focus(); });
  side.addEventListener("click", (e) => { if (e.target.closest(".ap-del")) { e.target.closest(".asp-pos").remove(); $(".asp-head", side).hidden = !$$(".asp-poss .asp-pos", side).length; } });
  $(".as-del", side)?.addEventListener("click", async () => {
    if (!confirm(cur.builtin ? `Put “${cur.name}” back to how it was built (your changes go)?` : `Delete the part “${cur.name}”? Drawings that have it keep it. It moves to Recently deleted (⚙ ▾).`)) return;
    const d = await call("DELETE", `aspects/${cur.id}`).catch(() => null);
    if (!d) return;
    S.aspects = d.aspect ? (S.aspects || []).map((a) => a.id === cur.id ? d.aspect : a) : (S.aspects || []).filter((a) => a.id !== cur.id);
    if (!d.aspect) ASP.sel = ""; renderAspects(); toast(d.aspect ? "Back to as built" : "Deleted");
  });
  $(".as-save", side)?.addEventListener("click", async () => {
    const tags = [...$$(".as-kind:checked", side).map((x) => x.value), ...String(side.querySelector('[name="as_tags"]')?.value || "").split(",").map((t) => t.trim()).filter(Boolean)];
    const positions = $$(".asp-pos", side).map((r) => ({ id: $(".ap-id", r).value.trim(), name: $(".ap-name", r).value.trim(), note: $(".ap-note", r).value.trim() })).filter((p) => p.id || p.name);
    const body = { id: (ASP.draft ? $(".as-id", side).value : cur.id).trim(), name: $(".as-name", side).value.trim(), description: $(".as-desc", side).value.trim(), tags, pivot: $(".as-pivot", side).value, positions };
    const d = await call("POST", "aspects", body).catch(() => null);
    if (!d) return;
    S.aspects = (S.aspects || []).some((a) => a.id === d.id) ? S.aspects.map((a) => a.id === d.id ? d : a) : [d, ...(S.aspects || [])];
    ASP.draft = null; ASP.sel = d.id; toast(`Saved “${d.name}”`); renderAspects();
  });
}
// Catalog → Templates' own tabs: Templates, Template blocks, Movements.
// An add-on's own tabs come after Template blocks (TPL_ADDON_TABS: the motion effects'). Explainer blocks is listed always, so without its add-on the tab says who to ask.
const tplSubNav = (tab) => "";   // (2026-12-17) the Catalog pages are in the rail's Catalog menu now; the row of tabs that was here is gone
// A movement's ways for kinds of picture (its "sub-classes"): a picture tagged with all of a way's tags (animal, bird…)
// does the movement that way; others do it the movement's own way. Built-in movements can have them too.
const waysBox = (m) => `<div class="ways"><div class="row between" style="margin-top:12px"><b style="font-size:13px">Ways for kinds of picture</b>${help("Like a parent and its kinds: the movement is done one way by default, and its own way by pictures tagged, for example, animal or bird. A picture's ✎ Edit → Movements can still do it its own way (that wins over these).")}</div>
  <div class="ways-list">${(m.variants || []).map((w, i) => `<div class="way" data-way="${i}"><div class="row" style="gap:6px;flex-wrap:wrap"><label class="mo-n">For pictures tagged <input class="way-tags" value="${esc((w.tags || []).join(", "))}" placeholder="e.g. animal, four legs" style="width:180px"></label>
    <select class="way-when" style="width:auto"><option value="">When: as the movement</option>${MOVE_WHEN.map(([k, l]) => `<option value="${k}" ${w.when === k ? "selected" : ""}>${l}</option>`).join("")}</select>
    <button type="button" class="ghost small way-play" data-tip="Play this way">▶</button><button type="button" class="ghost small icon-only way-del" aria-label="Remove this way">✕</button></div>${stepsBox(w.steps, false, "way-steps")}</div>`).join("")}</div>
  <button type="button" class="ghost small way-add" style="margin-top:6px">＋ A way for a kind of picture</button></div>`;
const readWays = (root) => $$(".way", root).map((w) => ({ tags: $(".way-tags", w).value.split(",").map((t) => t.trim().toLowerCase()).filter(Boolean), ...($(".way-when", w).value ? { when: $(".way-when", w).value } : {}), steps: readSteps($(".way-steps", w)) })).filter((w) => w.tags.length && w.steps.length);
// Catalog → Templates → Movements: every movement as a card (yours first), the player and the chosen one on the right.
// ＋ (2026-12-26, owner): a pop-up with tabs. Create from existing is what ＋ did before (the form on the right, from nothing or from a copy of
// one); the other tabs are links to the Workshop's movement makers (SVG art, Basic art, Blocky art), which make them with their own tools.
const MV_NEW_TABS = [["existing", "Create from existing"], ["go-svg", "SVG movements ↗"], ["go-3d", "3D movements ↗"], ["go-blocky", "Blocky movements ↗"]];
const MV_NEW_GO = { "go-svg": () => openWorkshopTool("drawing-desk", "Movements"), "go-3d": () => openWorkshopTool("3d-player", "Movements"), "go-blocky": () => openWorkshopTool("blocky-world", "Movements") };
function newMovementDialog() {
  const mine = [...(S.movements || [])].sort((a, b) => (a.builtin ? 1 : 0) - (b.builtin ? 1 : 0) || String(a.name).localeCompare(String(b.name)));
  modal(`<h2>New movement</h2>${tabBar(MV_NEW_TABS.map(([k, l]) => [k, esc(l)]), "existing", { attr: "mvnt", cls: "imp-tabs dc-tabs", label: "Ways to make a movement" })}
    <div class="mvn-pane"><label>Start from<br><select class="mvn-from"><option value="">Nothing: a blank movement</option>${mine.map((m) => `<option value="${esc(m.id)}">${esc(m.name)} (${m.builtin ? "built in" : "yours"}, ${moveType(m) === "3d" ? "3D" : "2D"})</option>`).join("")}</select></label>
      <div class="muted" style="font-size:12px;margin-top:6px">Opens the form beside the player: change its steps and save it as your own. To make a movement with a maker instead, use the other tabs: they lead to the Workshop.</div></div>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button type="button" class="mvn-go">Create</button></div>`, () => true, { nodirty: true });
  const r = $("#modal-body");
  $$("[data-mvnt]", r).forEach((b) => b.onclick = () => { const go = MV_NEW_GO[b.dataset.mvnt]; if (go) { $("#modal").close(); go(); } });
  $(".mvn-go", r).onclick = () => {
    const from = (S.movements || []).find((m) => m.id === $(".mvn-from", r).value);
    $("#modal").close();
    MVC.draft = from ? { ...JSON.parse(JSON.stringify(from)), id: undefined, builtin: false, name: from.name + " (mine)", from: from.id, type: moveType(from) }
      : { name: "", description: "", tags: [], when: "always", steps: [{ part: "head", kind: "bob" }] };
    renderMovements();
  };
}
const MVC = { sel: "", draft: null, on: "", variant: "" };   // on: the picture picked to play on ("" = the first it's made for); variant: one of its variants ("" = its default)
function renderMovements() {
  const all = S.movements || [], sk = "mvc", tagsOf = (m) => [m.builtin ? "built in" : "yours", moveType(m) === "3d" ? "3d movement" : "2d movement", ...(m.action ? ["drawn by the studio"] : (m.steps || []).length > 1 ? ["complex"] : []), ...(m.tags || [])];
  const tf = tagFilter(sk, all, tagsOf), list = sortList(sk, tf.list.filter((m) => matches(sk, [m.name, m.description, ...tagsOf(m)].join(" "))));
  const cur = MVC.draft || all.find((m) => m.id === MVC.sel) || null, curType = moveType(cur);
  const on = movePictures(cur || { steps: [] }), pictures = [...on.fits, ...on.others];   // (2026-12-24) the ones it's made for first; the others play too, with a warning
  const plays = (x) => !x.model || !!addOn("3d-player"), suited = on.fits.find(plays), near = [cur && moveKind(cur), "jointed"];   // none suits (or the 3D player is off): the nearest kind that plays
  const picked = pictures.find((x) => x.id === MVC.on) || suited || near.map((k) => pictures.find((x) => plays(x) && pictureKind(x) === k && (x.tags || []).includes("character"))).find(Boolean) || pictures[0];
  $("#main").innerHTML = `
    ${catalogNav("movements")}
    ${tplSubNav("movements")}
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Movements</h2>${help("One shared set of movements for rigged pictures (SVG drawings with named parts: ps-head, ps-arm-l, ps-tail…). The first six are drawn by the studio itself (talking with the words, blinking, nodding, waving, walking in, the idle loops of tails and wings). The rest are made of steps: a named part and a move (swing, nod, bob, pulse, spin, blink, glow, shake); several steps make a complex movement, and one part can do two moves at once. A picture's ✎ Edit → Movements picks from here only. Agents read the descriptions.")}</div>
      <button type="button" class="icon-only mvc-new" data-tip="New movement" aria-label="New movement">＋</button></div></div>
    <div class="tp-layout"><div class="tp-list"><div class="row tp-search"><span class="grow"></span>${searchBox(sk, "Search movements…")}${sortSelect(sk, all)}</div>${tf.html}
      <div class="card-grid tp-grid" data-ct-page="movements">${list.map((m) => `<div class="tp-card ${cur?.id === m.id ? "on" : ""}" data-mvc="${esc(m.id)}" tabindex="0" role="button"><div class="tp-card-body"><b class="tp-name">${esc(m.name)}</b>
        <div class="muted tp-note" data-ct="desc">${esc(m.description || "")}</div>${(m.tags || []).length ? `<div class="tag-line" data-ct="tags">${m.tags.map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("")}</div>` : ""}
        <div class="muted" style="font-size:11px" data-ct="parts">${m.action ? "drawn by the studio" : esc(moveParts(m).join(", "))}</div>
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${m.builtin ? "" : "ready"}" data-ct="creator">${m.builtin ? "built in" : "yours"}</span><span class="badge" data-ct="type">${moveType(m) === "3d" ? "3D" : "2D"}</span>${(m.steps || []).length ? `<span class="badge" data-ct="steps">${m.steps.length} step${m.steps.length === 1 ? "" : "s"}</span>` : ""}${ctWhen(m)}</div></div></div>`).join("") || emptyBox()}</div></div>
    <div class="tp-play card mvc-side" role="region" aria-label="Play area"><div class="row between" style="gap:6px;flex-wrap:wrap"><b>${cur ? esc(cur.name || "A new movement") : "Play area"}</b>
        <span class="row" style="gap:6px"><select class="mvc-on" style="width:auto" aria-label="Played on">${cur ? movePictureOptions(on, picked.id) : pictures.map((x) => `<option value="${esc(x.id)}" ${x.id === picked.id ? "selected" : ""}>${esc(short(x.name, 30))}</option>`).join("")}</select><select class="mvc-var" style="width:auto" aria-label="Variant" hidden></select>${tryWith(cur?.action === "wave" ? "wave" : cur?.action === "walk" ? "walk-in" : "talk")}</span></div>
      <div class="mvc-misfit"></div><div class="mvc-stage tp-stage"></div>
      <div class="mvc-form ${curType === "3d" ? "for-3d" : ""}">${cur ? (cur.action ? `<div class="muted" style="font-size:13px;margin-top:8px">${esc(cur.description)}</div><div class="muted" style="font-size:12px;margin-top:6px">Drawn by the studio itself: a picture's ✎ Edit → Movements sets how fast and how big, or its own way.</div>${waysBox(cur)}<div class="row" style="justify-content:flex-end;margin-top:8px"><button type="button" class="small mvc-ways">Save the ways</button></div>`
        : `${MVC.draft && !MVC.draft.from ? `<label>For</label><select class="mvc-type" style="width:auto">${Object.entries(MOVE_TYPES).map(([k, l]) => `<option value="${k}" ${curType === k ? "selected" : ""}>${l}</option>`).join("")}</select>` : `<div class="muted" style="font-size:12px;margin-top:6px">For ${MOVE_TYPES[curType].replace(/^Drawn/, "drawn")}.</div>`}${movementForm(cur, cur.builtin)}${waysBox(cur)}<div class="row" style="justify-content:flex-end;gap:8px;margin-top:10px">${cur.builtin ? `<button type="button" class="small mvc-ways">Save the ways</button><button type="button" class="ghost small mvc-dup">⧉ Duplicate to change</button>`
          : `${MVC.draft ? "" : `<button type="button" class="ghost danger small mvc-del">Delete</button>`}<button type="button" class="ghost small mvc-cancel">${MVC.draft ? "Cancel" : "Close"}</button><button type="button" class="small mvc-save">${MVC.draft ? "Add to the catalog" : "Save"}</button>`}</div>`)
        : `<div class="muted" style="font-size:13px;margin-top:8px">Click a movement to play it here and see its steps, or ＋ to make one.</div>`}</div></div></div>`;
  const side = $(".mvc-side"), stage = $(".mvc-stage", side);
  const chosen = () => pictures.find((x) => x.id === $(".mvc-on", side).value) || picked;
  const fillVariants = () => {   // a second list beside the character's, only when it has variants
    const box = $(".mvc-var", side), vs = chosen()?.variants || [];
    if (!vs.some((v) => v.id === MVC.variant)) MVC.variant = "";
    box.hidden = !vs.length;
    box.innerHTML = vs.length ? `<option value="">${esc(short(chosen().variant_name || "Default", 30))}</option>${vs.map((v) => `<option value="${esc(v.id)}" ${v.id === MVC.variant ? "selected" : ""}>${esc(short(v.name, 30))}</option>`).join("")}` : "";
  };
  const pic = () => {
    const im = chosen();
    if (im === SAMPLE_CHARACTER) return { url: SAMPLE.chars[0] };
    const x = movesTarget(im, MVC.variant);   // the variant's own drawing or model
    return { url: "/" + x.url.replace(/^\//, ""), tags: im.tags || [], model: x.model, aspect: x.model_meta?.aspect };
  };
  fillVariants();
  const warn = (m) => {   // plays on any picture; one it isn't made for gets a word about it, and a way to one that suits
    const x = movesTarget(chosen(), MVC.variant), off = !plays(x), why = moveMisfit(m, x);
    showMisfit($(".mvc-misfit", side), off ? "3D characters can't move here while the 3D player is off (Site Settings → Add-ons)." : why && curType === "3d" && !addOn("3d-player") ? `${why} 3D characters can't play it while the 3D player is off (Site Settings → Add-ons).` : why, suited && suited.id !== x.id ? ` <button type="button" class="ghost small mvc-suited">Play it on “${esc(short(suited.name, 24))}”</button>` : "");
    if (off) { stage._stop?.(); stage.innerHTML = ""; }
    $(".mvc-suited", side)?.addEventListener("click", () => { $(".mvc-on", side).value = suited.id; $(".mvc-on", side).onchange(); });
  };
  const play = () => {
    if (!cur) return;
    const f = !cur.action && $(".mf", side) ? readMovementForm(side) : cur;
    warn({ ...cur, steps: f.steps });
    playMoves(stage, pic(), cur.action ? {} : { custom: [{ steps: f.steps, when: f.when }] }, $(".mv-with", side).value, f.name);
  };
  if (cur && !cur.action && !cur.builtin) wireMovementForm(side, () => { clearTimeout(play.t); play.t = setTimeout(play, 400); });
  if (cur) {   // ways for kinds of picture
    $$(".way-steps", side).forEach((b) => wireStepsBox(b));
    $(".way-add", side).onclick = () => { const t = document.createElement("div"); t.innerHTML = waysBox({ variants: [{ tags: [], steps: [{ part: "leg-l", kind: "swing" }] }] }); const w = $(".way", t); w.dataset.way = $$(".way", side).length; $(".ways-list", side).append(w); wireStepsBox($(".way-steps", w)); };
    side.addEventListener("click", (e) => {
      if (e.target.closest(".way-del")) e.target.closest(".way").remove();
      const wp = e.target.closest(".way-play"); if (wp) { const w = wp.closest(".way"); warn({ ...cur, steps: readSteps($(".way-steps", w)), variants: [] }); playMoves(stage, pic(), { custom: [{ steps: readSteps($(".way-steps", w)), when: $(".way-when", w).value || cur.when }] }, $(".mv-with", side).value, cur.name); }
    });
    $(".mvc-ways", side)?.addEventListener("click", async () => {
      const d = await call("POST", "movements", { id: cur.id, variants: readWays(side) }).catch(() => null);
      if (!d) return;
      S.movements = (S.movements || []).map((m) => m.id === d.id ? d : m); toast(`Saved the ways of “${d.name}”`); renderMovements();
    });
  }
  $(".mvc-on", side).onchange = () => { MVC.on = $(".mvc-on", side).value; MVC.variant = ""; fillVariants(); play(); };
  $(".mvc-var", side).onchange = (e) => { MVC.variant = e.target.value; play(); };
  $(".mvc-type", side)?.addEventListener("change", (e) => { MVC.draft = { ...MVC.draft, ...readMovementForm(side), type: e.target.value }; MVC.on = ""; renderMovements(); });
  $(".mv-with", side).onchange = play;
  wireTagFilter(sk, renderMovements); wireSearch(sk, renderMovements);
  $$("[data-mvc]").forEach((el) => { el.onclick = () => { MVC.sel = el.dataset.mvc; MVC.draft = null; renderMovements(); }; el.onkeydown = (e) => { if (e.key === "Enter") el.click(); }; });
  $(".mvc-new").onclick = newMovementDialog;
  $(".mvc-dup", side)?.addEventListener("click", () => { MVC.draft = { ...JSON.parse(JSON.stringify(cur)), id: undefined, builtin: false, name: cur.name + " (mine)", from: cur.id, type: curType }; renderMovements(); });
  $(".mvc-cancel", side)?.addEventListener("click", () => { MVC.draft = null; MVC.sel = ""; renderMovements(); });
  $(".mvc-del", side)?.addEventListener("click", async () => {
    if (!confirm(`Delete the movement “${cur.name}”? It moves to Recently deleted (⚙ ▾).`)) return;
    if (await call("DELETE", `movements/${cur.id}`).catch(() => null)) { S.movements = (S.movements || []).filter((m) => m.id !== cur.id); MVC.sel = ""; renderMovements(); toast("Deleted"); }
  });
  $(".mvc-save", side)?.addEventListener("click", async () => {
    const f = readMovementForm(side);
    if (!f.name) return toast("Give the movement a name.");
    const d = await call("POST", "movements", MVC.draft ? { ...f, type: curType, variants: readWays(side) } : { id: cur.id, ...f, variants: readWays(side) }).catch(() => null);
    if (!d) return;
    S.movements = [d, ...(S.movements || []).filter((m) => m.id !== d.id)];
    MVC.draft = null; MVC.sel = d.id; toast(`Saved “${d.name}”`); renderMovements();
  });
  if (cur) play();
}
// Catalog → Templates → Poses (2026-12-09, owner): ready poses as one-click picks, only joint angles, so they fit every
// jointed character (2D drawings with ps-arm-l…, 3D characters). Built in or yours (＋, ⧉ Duplicate, Delete into Recently
// deleted). Each joint: a part held at deg (turn in the picture's plane; arm-l + lifts it outward, arm-r −), and for 3D
// swing (forward −) and twist; x and y move it (% of the part). A picture's ✎ Edit → Movements → 🧍 Pose picks one, a
// template's or scene's character takes one as pose.
const PSC = { sel: "", draft: null, on: "", variant: "" };
const jointRow = (j, three) => `<div class="row pj-row" style="gap:4px;flex-wrap:wrap;margin-top:4px"><input class="pj-part" list="pj-parts" value="${esc(j.part || "")}" placeholder="part" aria-label="Part" style="width:120px">
  ${["deg", ...(three ? ["swing", "twist"] : []), "x", "y"].map((f) => `<label class="mo-n" style="font-size:12px">${f} <input type="number" class="pj-${f}" value="${j[f] ?? ""}" min="${f === "x" || f === "y" ? -100 : -360}" max="${f === "x" || f === "y" ? 100 : 360}" step="1" style="width:62px"></label>`).join("")}
  <button type="button" class="ghost small icon-only pj-del" aria-label="Remove this joint" data-tip="Remove this joint">✕</button></div>`;
const readJoints = (root) => $$(".pj-row", root).map((r) => { const j = { part: $(".pj-part", r).value.trim() }; ["deg", "swing", "twist", "x", "y"].forEach((f) => { const v = $(`.pj-${f}`, r)?.value; if (v !== undefined && v !== "" && Number(v)) j[f] = Number(v); }); return j; }).filter((j) => j.part);
function renderPoses() {
  const all = S.poses || [], sk = "psc", tagsOf = (q) => [q.builtin ? "built in" : "yours", moveType(q) === "3d" ? "3d pose" : "2d pose", ...(q.tags || [])];
  const tf = tagFilter(sk, all, tagsOf), list = sortList(sk, tf.list.filter((q) => matches(sk, [q.name, q.description, ...tagsOf(q)].join(" "))));
  const cur = PSC.draft || all.find((q) => q.id === PSC.sel) || null, curType = moveType(cur), three = curType === "3d", ro = !!cur?.builtin && !PSC.draft;
  const rigged = (S.images || []).filter((x) => pictureType(x) === curType && !x.hidden);
  $("#main").innerHTML = `
    ${catalogNav("poses")}
    ${tplSubNav("poses")}
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Poses</h2>${help("Ready poses for jointed characters: only the angles their arms, legs, head and body are held at, so one pose fits every character with those parts (2D drawings with ps-arm-l, ps-forearm-r…, or 3D characters). Pick one in a picture's ✎ Edit → Movements (🧍 Pose), or for a character in a template or scene. Its movements still play over it; parts a picture hasn't got stay as drawn.")}</div>
      <button type="button" class="icon-only psc-new" data-tip="New pose" aria-label="New pose">＋</button></div></div>
    <div class="tp-layout"><div class="tp-list"><div class="row tp-search"><span class="grow"></span>${searchBox(sk, "Search poses…")}${sortSelect(sk, all)}</div>${tf.html}
      <div class="card-grid tp-grid" data-ct-page="poses">${list.map((q) => `<div class="tp-card ${cur?.id === q.id ? "on" : ""}" data-psc="${esc(q.id)}" tabindex="0" role="button"><div class="tp-card-body"><b class="tp-name">🧍 ${esc(q.name)}</b>
        <div class="muted tp-note" data-ct="desc">${esc(q.description || "")}</div>${(q.tags || []).length ? `<div class="tag-line" data-ct="tags">${q.tags.map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("")}</div>` : ""}
        <div class="muted" style="font-size:11px" data-ct="parts">${esc((q.joints || []).map((j) => j.part).join(", "))}</div>
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${q.builtin ? "" : "ready"}" data-ct="creator">${q.builtin ? "built in" : "yours"}</span><span class="badge" data-ct="type">${moveType(q) === "3d" ? "3D" : "2D"}</span>${ctWhen(q)}</div></div></div>`).join("") || `<div class="muted">No pose matches.</div>`}</div></div>
    <div class="tp-play card psc-side" role="region" aria-label="Play area"><div class="row between" style="gap:6px;flex-wrap:wrap"><b>${cur ? esc(cur.name || "A new pose") : "Play area"}</b>
        <span class="row" style="gap:6px"><select class="psc-on" style="width:auto" aria-label="Shown on">${three ? (rigged.length ? "" : `<option value="">No 3D character yet</option>`) : `<option value="">Sample character</option>`}${rigged.map((x) => `<option value="${esc(x.id)}" ${PSC.on === x.id ? "selected" : ""}>${esc(short(x.name, 30))}</option>`).join("")}</select></span></div>
      <div class="psc-stage tp-stage"></div>
      <div class="psc-form">${cur ? `
        ${PSC.draft && !PSC.draft.from ? `<label>For</label><select class="psc-type" style="width:auto">${Object.entries(MOVE_TYPES).map(([k, l]) => `<option value="${k}" ${curType === k ? "selected" : ""}>${l}</option>`).join("")}</select>` : `<div class="muted" style="font-size:12px;margin-top:6px">For ${MOVE_TYPES[curType]}</div>`}
        <label>Name</label><input class="psc-name" maxlength="40" value="${esc(cur.name || "")}" ${ro ? "readonly" : ""}>
        <label>Description</label><input class="psc-desc" maxlength="300" value="${esc(cur.description || "")}" ${ro ? "readonly" : ""}>
        <label>Tags</label><input class="psc-tags" value="${esc((cur.tags || []).join(", "))}" placeholder="e.g. rest, action" ${ro ? "readonly" : ""}>
        <div class="row between" style="margin-top:10px"><b style="font-size:13px">Joints</b>${help(three ? "deg turns the part in the picture's plane (arm-l + lifts it out to the screen's left, arm-r − to the right; for body: round), swing turns it forward (−) or back (+), twist turns it about its own length. x and y move it (% of the part; body y: down)." : "deg turns the part about its joint (arm-l + lifts it out to the screen's left, arm-r − to the right; a forearm bends inside its arm). x and y move it (% of the part's own box; whole moves the whole picture: y + is down).")}</div>
        <datalist id="pj-parts">${moveWords(three).map((w) => `<option value="${esc(w)}">`).join("")}</datalist>
        <fieldset class="pj-list" ${ro ? "disabled" : ""} style="border:0;padding:0;margin:0">${(cur.joints || []).map((j) => jointRow(j, three)).join("")}</fieldset>
        ${ro ? "" : `<button type="button" class="ghost small pj-add" style="margin-top:6px">＋ A joint</button>`}
        <div class="row" style="justify-content:flex-end;gap:6px;margin-top:12px">${ro ? `<button type="button" class="ghost small psc-cancel">Close</button><button type="button" class="small psc-dup">⧉ Duplicate to change</button>`
          : `${PSC.draft ? "" : `<button type="button" class="ghost small psc-dup">⧉ Duplicate</button><button type="button" class="ghost danger small psc-del">🗑 Delete</button>`}<button type="button" class="ghost small psc-cancel">${PSC.draft ? "Cancel" : "Close"}</button><button type="button" class="small psc-save">${PSC.draft ? "Add to the catalog" : "Save"}</button>`}</div>`
        : `<div class="muted" style="font-size:13px;margin-top:8px">Click a pose to see it here, or ＋ to make one.</div>`}</div></div></div>`;
  const side = $(".psc-side"), stage = $(".psc-stage", side);
  const chosen = () => rigged.find((x) => x.id === $(".psc-on", side).value) || (three ? rigged[0] : null);
  const pic = () => { const im = chosen(); if (!im) return { url: SAMPLE.chars[0] }; return { url: "/" + im.url.replace(/^\//, ""), tags: im.tags || [], model: im.model, aspect: im.model_meta?.aspect }; };
  const form = () => ({ name: $(".psc-name", side).value.trim(), description: $(".psc-desc", side).value.trim(), tags: $(".psc-tags", side).value.split(",").map((t) => t.trim().toLowerCase()).filter(Boolean), joints: readJoints(side) });
  const quiet = Object.fromEntries(Object.keys(MOVE_ACTS).filter((k) => k !== "blink").map((k) => [k, { on: false }]));
  const play = () => { if (!cur || (three && !rigged.length)) return; playMoves(stage, pic(), { moves: quiet, pose: { ...cur, ...form(), type: curType } }, "talk", cur.name); };
  wireTagFilter(sk, renderPoses); wireSearch(sk, renderPoses);
  $$("[data-psc]").forEach((el) => { el.onclick = () => { PSC.sel = el.dataset.psc; PSC.draft = null; renderPoses(); }; el.onkeydown = (e) => { if (e.key === "Enter") el.click(); }; });
  $(".psc-new").onclick = () => { PSC.draft = { name: "", description: "", tags: [], type: "rigged-2d", joints: [{ part: "arm-r", deg: -60 }] }; renderPoses(); };
  if (!cur) return;
  $(".psc-on", side).onchange = (e) => { PSC.on = e.target.value; play(); };
  $(".psc-type", side)?.addEventListener("change", (e) => { PSC.draft = { ...PSC.draft, ...form(), type: e.target.value }; PSC.on = ""; renderPoses(); });
  side.addEventListener("input", (e) => { if (e.target.closest(".pj-list")) { clearTimeout(play.t); play.t = setTimeout(play, 300); } });
  side.addEventListener("click", (e) => { if (e.target.closest(".pj-del")) { e.target.closest(".pj-row").remove(); play(); } });
  $(".pj-add", side)?.addEventListener("click", () => { const t = document.createElement("div"); t.innerHTML = jointRow({}, three); $(".pj-list", side).append(t.firstElementChild); });
  $(".psc-dup", side)?.addEventListener("click", () => { PSC.draft = { ...JSON.parse(JSON.stringify(cur)), ...(ro ? {} : form()), id: undefined, builtin: false, name: (cur.name + " (mine)").slice(0, 40), from: cur.id, type: curType }; renderPoses(); });
  $(".psc-cancel", side)?.addEventListener("click", () => { PSC.draft = null; PSC.sel = ""; renderPoses(); });
  $(".psc-del", side)?.addEventListener("click", async () => {
    if (!confirm(`Delete the pose “${cur.name}”? It moves to Recently deleted (⚙ ▾).`)) return;
    if (await call("DELETE", `poses/${cur.id}`).catch(() => null)) { S.poses = (S.poses || []).filter((q) => q.id !== cur.id); PSC.sel = ""; renderPoses(); toast("Deleted"); }
  });
  $(".psc-save", side)?.addEventListener("click", async () => {
    const f = form();
    if (!f.name) return toast("Give the pose a name.");
    if (!f.joints.length) return toast("Add at least one joint.");
    const d = await call("POST", "poses", PSC.draft ? { ...f, type: curType } : { id: cur.id, ...f }).catch(() => null);
    if (!d) return;
    S.poses = [d, ...(S.poses || []).filter((q) => q.id !== d.id)];
    PSC.draft = null; PSC.sel = d.id; toast(`Saved “${d.name}”`); renderPoses();
  });
  play();
}
