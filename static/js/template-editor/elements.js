// Backdrop → Atmosphere (called Motion on top until 2026-12-27; 2026-12-02, moved here from a scene's BG tab): subtle CSS motion over the place picture,
// several at once (up to 6). A template's are its scenes'; a scene's template pop-up changes it for that scene only.
function bgMotionPanel(ed) {
  const { st, ro } = ed, mo = st.bg_motion || [], scene = ed.mode === "scene";
  const differs = scene && !sameJson(mo, ed.base.bg_motion || []);
  return `<div class="muted" style="font-size:var(--size-small);margin:6px 0">Movement drawn over the place picture: nothing to download. Up to 6 at once. ${help("Light particles, clouds, snow, rain, fireflies, bokeh, stars, dust in a beam, sun rays, mist, leaves, bubbles, sparkles, a warm light leak, or a parallax drift (the picture drifts while the people and things move a little the other way). Several can be on at once. Shown over a picture only (not over a background video or a colour).")}</div>
    ${mo.length ? `<ul class="atm-list">${mo.map((k) => { const l = BG_MOTIONS.find(([x]) => x === k)?.[1] || k; return `<li class="atm-row"><span class="set-pic" aria-hidden="true">${lineIcon("effects", 16)}</span><b>${esc(l)}</b>${ro ? "" : `<button type="button" class="mini-btn atm-del" data-mo="${esc(k)}" aria-label="Take off ${esc(l)}" data-tip="Take it off">✕</button>`}</li>`; }).join("")}</ul>` : `<div class="atm-none muted">Nothing over the picture yet.</div>`}
    <div class="row" style="gap:6px;margin-top:10px;flex-wrap:wrap">${ro ? "" : mo.length < 6 ? `<select class="add-menu atm-add" aria-label="Add to the atmosphere"><option value="">＋ Add…</option>${optionList(BG_MOTIONS.filter(([k]) => !mo.includes(k)), "")}</select>` : `<span class="muted" style="font-size:var(--size-small)">6 is the most: take one off to add another.</span>`}${mo.length > 1 && !ro ? `<button type="button" class="ghost small tbg-none">Take all off</button>` : ""}${differs && !ro ? `<button type="button" class="ghost small tbg-reset">↺ As the template</button>` : ""}</div>`;
}
function wireBgMotionPanel(root, ed, changed) {
  const set = (list) => { ed.st.bg_motion = list; changed(); ed.redraw(); };
  $(".atm-add", root)?.addEventListener("change", (e) => { if (e.target.value) set([...(ed.st.bg_motion || []), e.target.value].slice(0, 6)); });
  $$(".atm-del", root).forEach((b) => b.onclick = () => set((ed.st.bg_motion || []).filter((x) => x !== b.dataset.mo)));
  $(".tbg-none", root)?.addEventListener("click", () => set([]));
  $(".tbg-reset", root)?.addEventListener("click", () => set([...(ed.base.bg_motion || [])]));
}
// Backdrop → Ambient motion (called Elements until 2026-12-27; 2026-12-01): things moving in the background, each an action (a BG elements block) with a
// picture and its settings; kept in st.elements [{element, image?, settings?}]. Laid out like the Cast: pick one in
// "Showing", then its parts in tabs (🖼 Picture: a picture from Catalog → Images; ▶ Action: what it does and how).
const MAX_ELEMENTS = 8;   // per template and per scene (the server checks the same)
const MAX_COMP_ELEMENTS = 40, MAX_ELEMENT_MOVES = 4;   // Components → BG Elements; a rigged element's movements
// The movements that move some of these parts (Catalog → Templates → Movements; the built-in actions are a character's)
const movesForParts = (parts) => (S.movements || []).filter((m) => !m.action && moveType(m) === "rigged-2d" && [m, ...(m.variants || [])].some((w) => (w.steps || []).some((x) => parts.includes(x.part))));
function elementsPanel(ed) {
  const { st, ro, ui } = ed, scene = ed.mode === "scene", isComp = ed.mode === "comp", els = st.elements || [], d = ro ? "disabled" : "", blocks = TPL().blocks.filter((b) => b.kind === "bg_element");
  const max = isComp ? MAX_COMP_ELEMENTS : MAX_ELEMENTS, ready = isComp ? [] : ed.compEls?.() || [];
  if (!Number.isInteger(ui.eltab) || ui.eltab >= els.length) ui.eltab = els.length ? els.length - 1 : 0;
  if (!["pic", "act"].includes(ui.elcomp)) ui.elcomp = "pic";
  const e = els[ui.eltab], b = e && blockOf(e.element), im = e && imageOf(e.image);
  // a scene: only the video's or project's ready elements and its template's (2026-12-01); one that isn't won't show
  const okHere = (x) => !scene || (ed.compEls?.() || []).concat(ed.base?.elements || []).some((y) => y.element === x.element && (y.image || "") === (x.image || ""));
  const label = (x, i) => `${i + 1}. ${okHere(x) ? "" : "⚠ "}${isComp && x.name ? x.name + " · " : ""}${blockOf(x.element)?.name || "?"} · ${imageOf(x.image)?.name || "no picture yet"}`;
  const add = ro || els.length >= max || scene ? "" : `<select class="el-add" style="width:auto" aria-label="Add an element"><option value="">＋ ${isComp ? "A new element" : "An element"}…</option>${blocks.map((x) => `<option value="${esc(x.id)}">${KIND_ICON.bg_element} ${esc(x.name)}</option>`).join("")}</select> ${fromCatalog("bg_element")}`;
  const groups = [...new Set(ready.map((x) => x.group))];   // ready ones (Components → BG Elements of this video and its project)
  const fromReady = ro || els.length >= max || !ready.length ? "" : `<select class="el-from" style="width:auto" aria-label="Add a ready element" data-tip="Ready elements from Components → BG Elements (a picture with its action and settings)"><option value="">＋ A ready one…</option>${groups.map((g) => `<optgroup label="${esc(g)}">${ready.map((x, k) => x.group !== g ? "" : `<option value="${k}">${esc(x.name || blockOf(x.element)?.name || "?")} · ${esc(imageOf(x.image)?.name || "no picture")}</option>`).join("")}</optgroup>`).join("")}</select>`;
  const head = `<div class="muted" style="font-size:var(--size-small);margin:6px 0">${isComp ? "Ready background elements, each a picture with an action, its settings and a name, for scenes to pick (their ✎ template pop-up → Backdrop → Ambient motion → ＋ A ready one). For different pictures in one sky (a crow and a sparrow), add the same action twice, each with its own picture."
    : `Things moving in the background so it feels alive: birds flying across, stars twinkling, the sun shining. Each is an action from Catalog → Ambient motion, with a picture you choose. They're part of the background: behind the characters and things.${scene ? " A scene uses this video's and its project's ready ones (＋ A ready one, from Components → BG Elements): make new ones there." : ready.length ? " ＋ A ready one adds one from Components → BG Elements." : ""}`}</div>`;
  if (!e) return `<div class="el-box">${head}<div class="empty" style="margin:6px 0">No elements yet.</div><div class="row" style="gap:6px;flex-wrap:wrap">${fromReady}${add}</div></div>`;
  const notOk = !okHere(e) ? `<div class="tp-check" style="margin:6px 0">⚠ This one isn't in this video's or its project's Components → BG Elements (nor its template's), so it isn't shown. Add it there, or take it off.</div>` : "";
  const q = ui.elq || "", pics = (S.images || []).filter((x) => !x.hidden && wordsMatch(q, [x.name, ...(x.tags || [])].join(" "))).slice(0, 60);
  const comp = (k, html) => `<div class="el-comp" data-elc="${k}" ${ui.elcomp === k ? "" : "hidden"}>${html}</div>`;
  return `<div class="el-box">${head}
    <div class="ss-grid"><label>Showing</label><select class="el-who">${els.map((x, i) => `<option value="${i}" ${i === ui.eltab ? "selected" : ""}>${esc(label(x, i))}</option>`).join("")}</select></div>
    ${isComp ? "" : `<div class="ss-grid"><label>Across cuts ${help("When the scene before has an element with this same picture and action, this one can go on from where it was (clouds keep drifting, birds keep flying, lights keep their timing) instead of starting again. One only this scene has starts at the cut.")}</label><select class="el-carry" ${d}>${optionList(CARRY, e.carry || "place")}</select></div>`}
    ${scene && ed.placeVariants?.().length ? `<div class="ss-grid"><label>With the place ${help("Show it only while the scene's place shows this variant: birds by Day, stars at Night. When the place changes variant at a moment (Images → BG → Variant → ＋ Change at a moment), it comes and goes with it.")}</label><select class="el-var" ${d}><option value="">Any variant (always)</option>${ed.placeVariants().map((v) => `<option value="${esc(v.id)}" ${e.variant === v.id ? "selected" : ""}>Only “${esc(v.name)}”</option>`).join("")}</select></div>` : ""}
    ${isComp ? `<div class="ss-grid"><label>Name</label><input class="el-name" maxlength="80" value="${esc(e.name || "")}" placeholder="${esc(b?.name || "Its name")}, e.g. Crows, Night stars" ${d}></div>` : ""}
    ${notOk}<div class="row" style="gap:6px;flex-wrap:wrap;margin:6px 0">${fromReady}${add}${ro ? "" : `<button type="button" class="ghost small danger el-del">Take this one off</button>`}
      ${scene && !ro && !sameJson(els, ed.base.elements || []) ? `<button type="button" class="ghost small el-reset">↺ As the template</button>` : ""}</div>
    ${tabBar([["pic", "🖼 Picture"], ["act", "▶ Action"]], ui.elcomp, { attr: "elcomp", cls: "imp-tabs tpe-itabs cast-tabs", label: "Its parts" })}
    ${comp("pic", `<div class="row" style="gap:10px;align-items:center;margin:8px 0">${im ? `<img src="/${esc(im.url)}" alt="" class="el-now">` : `<span class="el-now el-none">?</span>`}<span><b>${esc(im?.name || "No picture yet")}</b><br><span class="muted" style="font-size:var(--size-small)">${im ? (im.transparent === false ? "It has a background, so it shows as a box: one without a background looks better." : "") : "Scenes leave it out until it has one (previews show a sample)."}</span></span>
        ${im && !ro ? `<button type="button" class="ghost small el-nopic" style="margin-left:auto">No picture</button>` : ""}</div>
      ${ro || scene ? (scene && !ro ? `<div class="muted" style="font-size:var(--size-small)">Its picture is the ready element's (Components → BG Elements). For another picture, add another ready one.</div>` : "") : `<input type="search" class="el-q" placeholder="Search your images (-word leaves out)…" value="${esc(q)}"><div class="el-pics">${pics.map((x) => `<button type="button" class="el-pic ${x.id === e.image ? "on" : ""}" data-elpic="${esc(x.id)}" data-tip="${esc(x.name)}"><img src="/${esc(x.url)}" alt="" loading="lazy"></button>`).join("") || `<div class="muted" style="font-size:var(--size-small)">${NOTHING}</div>`}</div>`}`)}
    ${comp("act", `<div class="muted" style="font-size:var(--size-small);margin:6px 0">What it does. ${help("The actions are in Catalog → Ambient motion; make your own there (⧉ Duplicate) to keep settings you like.")} ${fromCatalog("bg_element", { card: e.element })}</div>
      <div class="tpe-blocks">${blocks.filter((x) => !scene || x.id === e.element).map((x) => `<button type="button" class="tpe-blk el-blk ${x.id === e.element ? "on" : ""}" data-elb="${esc(x.id)}" aria-pressed="${x.id === e.element}" ${scene ? "disabled" : d} data-tip="${esc(x.note || "")}"><b>${esc(x.name)}</b><span class="muted">${x.builtin ? "built in" : "yours"}</span></button>`).join("")}</div>
      ${b ? `<div class="re-pane-h" style="margin-top:10px">${esc(b.name)}: its settings here</div>${blockSettingsFields(b, e.settings || {}, "data-els", ro)}` : ""}
      ${e.settings && Object.keys(e.settings).length && !ro ? `<button type="button" class="ghost small el-sreset" style="margin-top:8px">↺ The action's own settings</button>` : ""}
      ${elementMovesHtml(e, im, ro)}`)}
  </div>`;
}
// A rigged element's movements (2026-12-01): its picture has named parts (ps-wing-l, ps-tail…), so movements from the
// catalog can move them (a bird flapping as it flies); its idle loops and its own Movements play too.
function elementMovesHtml(e, im, ro) {
  const parts = im?.rig || [];
  if (!parts.length) return im ? `<div class="muted" style="font-size:var(--size-small);margin-top:12px">Its parts can move too when its picture is rigged (parts named ps-wing-l, ps-tail…; ✎ Edit an image → Rig).</div>` : "";
  const ok = movesForParts(parts), list = e.moves || [], d = ro ? "disabled" : "";
  const row = (m, k) => `<div class="elm-row row" data-k="${k}" style="gap:6px;margin-top:6px;flex-wrap:wrap">
      <select class="elm-mv" ${d} aria-label="Movement">${ok.some((x) => x.id === m.movement) ? "" : `<option value="${esc(m.movement)}" selected>${esc(movementOf(m.movement)?.name || "(not in the catalog)")}</option>`}${optionList(ok, m.movement)}</select>
      <label>Speed <input type="number" class="elm-sp" min="0.25" max="4" step="0.05" value="${m.speed ?? 1}" style="width:72px" ${d}> ×</label>
      <label>Amount <input type="number" class="elm-am" min="0" max="3" step="0.1" value="${m.amount ?? 1}" style="width:72px" ${d}> ×</label>
      ${ro ? "" : `<button type="button" class="mini-btn elm-del" aria-label="Take it off" data-tip="Take it off">${ICON.cross}</button>`}</div>`;
  return `<div class="re-pane-h" style="margin-top:12px">Its parts move</div>
    <div class="muted" style="font-size:var(--size-small)">Its picture is rigged (${esc(parts.join(", "))}): these movements play all the time, each copy a little out of step. Its idle loops and its own Movements (✎ Edit → Movements) play too.</div>
    <div class="elm-list">${list.map(row).join("")}</div>
    ${ro ? "" : list.length >= MAX_ELEMENT_MOVES ? "" : ok.length ? `<button type="button" class="ghost small elm-add" style="margin-top:6px">＋ A movement</button>` : `<div class="muted" style="font-size:var(--size-small);margin-top:6px">No movement in Catalog → Templates → Movements moves these parts yet: make one there (＋), then pick it here.</div>`}`;
}
function wireElements(root, ed, changed) {
  const box = $(".el-box", root), { st, ui } = ed;
  if (!box) return;
  const cur = () => (st.elements || [])[ui.eltab];
  const redraw = () => { ed.changed(); ed.redraw(); };
  wireTabBar(box, "elcomp", (k) => { ui.elcomp = k; }, { panes: [".el-comp", "data-elc"] });
  box.addEventListener("change", (e) => {
    const t = e.target;
    if (t.matches(".el-who")) { ui.eltab = Number(t.value); ed.redraw(); return; }
    if (t.matches(".el-add") && t.value) { st.elements = [...(st.elements || []), ed.mode === "comp" ? { name: blockOf(t.value)?.name || "Element", element: t.value } : { element: t.value }]; ui.eltab = st.elements.length - 1; ui.elcomp = "pic"; redraw(); }
    if (t.matches(".el-from") && t.value !== "") {   // a ready one: a copy of it (its name stays in Components)
      const x = (ed.compEls?.() || [])[Number(t.value)];
      if (x) { const { name, group, ...rest } = x; st.elements = [...(st.elements || []), JSON.parse(JSON.stringify(rest))]; ui.eltab = st.elements.length - 1; ui.elcomp = "pic"; redraw(); }
    }
    const x = cur(), row = t.closest(".elm-row");
    if (x && t.matches(".el-carry")) { if (t.value === "place") delete x.carry; else x.carry = t.value; changed(); return; }   // across cuts (2026-12-01)
    if (x && t.matches(".el-var")) { if (t.value) x.variant = t.value; else delete x.variant; changed(); return; }   // with a variant of the place (2026-12-03)
    if (x && row && t.matches(".elm-mv")) { x.moves[Number(row.dataset.k)].movement = t.value; changed(); }
  });
  box.addEventListener("click", (e) => {
    const x = cur(), pic = e.target.closest("[data-elpic]"), blk = e.target.closest("[data-elb]");
    if (e.target.closest(".el-del") && x) { st.elements = st.elements.filter((_, k) => k !== ui.eltab); ui.eltab = Math.max(0, ui.eltab - 1); redraw(); return; }
    if (e.target.closest(".el-reset")) { st.elements = JSON.parse(JSON.stringify(ed.base.elements || [])); ui.eltab = 0; redraw(); return; }
    if (!x) return;
    if (pic) { x.image = pic.dataset.elpic; if (ed.mode === "comp") ui.pics = false; redraw(); return; }
    if (e.target.closest(".el-nopic")) { delete x.image; redraw(); return; }
    if (blk && blk.dataset.elb !== x.element) { if (ed.mode === "comp" && (!x.name || x.name === blockOf(x.element)?.name)) x.name = blockOf(blk.dataset.elb)?.name || x.name;   // its name follows the action until you name it
      x.element = blk.dataset.elb; delete x.settings; redraw(); return; }   // another action's settings don't fit
    if (e.target.closest(".el-sreset")) { delete x.settings; redraw(); return; }
    if (e.target.closest(".elm-add")) { const ok = movesForParts(imageOf(x.image)?.rig || []); if (ok.length) { x.moves = [...(x.moves || []), { movement: ok[0].id }]; redraw(); } return; }
    const row = e.target.closest(".elm-row");
    if (e.target.closest(".elm-del") && row) { x.moves = x.moves.filter((_, k) => k !== Number(row.dataset.k)); if (!x.moves.length) delete x.moves; redraw(); }
  });
  box.addEventListener("input", (e) => {
    const t = e.target, x = cur();
    if (t.matches(".el-q")) { ui.elq = t.value; if (e.isComposing) return; clearTimeout(wireElements.t); wireElements.t = setTimeout(() => { const old = $(".el-q", root), at = old ? [old.selectionStart, old.selectionEnd] : null; ed.redraw(); const q = $(".el-q", root); if (q && at && q !== old) { q.focus(); q.setSelectionRange(Math.min(at[0], q.value.length), Math.min(at[1], q.value.length)); } }, 250); return; }   // (2026-12-17) the cursor stays where it was
    if (x && t.matches(".el-name")) { x.name = t.value; const o = $(".el-who", root)?.selectedOptions[0]; if (o) o.textContent = `${ui.eltab + 1}. ${t.value ? t.value + " · " : ""}${blockOf(x.element)?.name || "?"} · ${imageOf(x.image)?.name || "no picture yet"}`; changed(); return; }
    const mrow = t.closest(".elm-row");
    if (x && mrow && (t.matches(".elm-sp") || t.matches(".elm-am"))) {
      const m = x.moves[Number(mrow.dataset.k)], key = t.matches(".elm-sp") ? "speed" : "amount", v = Number(t.value);
      if (t.value === "" || v === 1 || !Number.isFinite(v)) delete m[key]; else m[key] = v;
      changed(); return;
    }
    if (!x || !t.hasAttribute("data-els")) return;
    const b = blockOf(x.element), s = (b?.settings || []).find((y) => y.key === t.getAttribute("data-els"));
    if (!s) return;
    const v = s.type === "number" ? Number(t.value) : t.value;
    x.settings = { ...(x.settings || {}), [s.key]: v };
    if (v === s.default) delete x.settings[s.key];
    if (!Object.keys(x.settings).length) delete x.settings;
    const sv = t.parentElement.querySelector(".bs-v"); if (sv) sv.textContent = v + (s.unit ? " " + s.unit : "");
    changed();
  });
}
