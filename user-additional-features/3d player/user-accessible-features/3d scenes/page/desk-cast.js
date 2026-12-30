// 3D scenes: the desk's Cast tab (2026-12-26): who is in it, where they stand (on a plan of the land seen from above) and what they do, step by step. Names start with sc3.
const sc3Letter = (c, i) => esc((c.name || "?").replace(/^TEST /, "").trim()[0]?.toUpperCase() || i + 1);
const SC3_TONES = ["#e5604f", "#3f7fe0", "#e0a020", "#8a55d8", "#22a07a", "#d2408f", "#5b6b7a", "#8e5a2a"];
/** The plan: the land from above with everyone on it, the ways they walk and the camera. */
function sc3PlanSvg(D) {
  const st = D.stage; if (!st) return "";
  const n = st.ground.size, c0 = D.camera();
  const ways = D.scene.cast.map((c, i) => (st.plans.get(c.id)?.walks || []).map((w) => `<polyline points="${w.walk.pts.map((p) => p.map((v) => v.toFixed(2)).join(",")).join(" ")}" fill="none" stroke="${SC3_TONES[i]}" stroke-width=".35" stroke-dasharray=".9 .6" stroke-linecap="round"/><circle cx="${w.walk.pts.at(-1)[0]}" cy="${w.walk.pts.at(-1)[1]}" r=".55" fill="${SC3_TONES[i]}"/>`).join("")).join("");
  const eye = c0 ? `<g transform="translate(${Math.max(0.8, Math.min(n - 0.8, c0.pos[0]))} ${Math.max(0.8, Math.min(n - 0.8, c0.pos[2]))}) rotate(${Math.atan2(c0.look[0] - c0.pos[0], -(c0.look[2] - c0.pos[2])) * 180 / Math.PI})"><path d="M0 0L-3 -6H3Z" fill="#fff" opacity=".35"/><circle r=".8" fill="#fff" stroke="#111" stroke-width=".25"/></g>` : "";
  const dots = D.scene.cast.map((c, i) => { const p = st.whereIs(c.id, D.t) || [c.x, 0, c.z]; return `<g class="s3-dot" data-c="${c.id}" transform="translate(${p[0]} ${p[2]})"><circle r="1.35" fill="${SC3_TONES[i]}" stroke="#fff" stroke-width="${D.who === c.id ? 0.5 : 0.22}"/><text y=".55" text-anchor="middle" font-size="1.6" font-weight="700" fill="#fff">${sc3Letter(c, i)}</text></g>`; }).join("");
  const sparks = typeof sc3EffectDots === "function" ? sc3EffectDots(D) : "", things = `${typeof sc3MoverWays === "function" ? sc3MoverWays(D) : ""}${D.tab === "effects" ? "" : sparks}` + (typeof sc3ThingDots === "function" ? sc3ThingDots(D) : ""); return D.tab === "effects" ? `${ways}${eye}${things}${dots}${sparks}` : D.tab === "things" ? `${ways}${eye}${dots}${things}` : `${ways}${eye}${things}${dots}`;
}
const sc3PlanHtml = (D) => `<div class="s3-plan ${D.pick ? "picking" : ""}"><img alt="The land from above" src="${D.above || ""}" ${D.above ? "" : "hidden"}><svg viewBox="0 0 ${D.stage?.ground.size || 40} ${D.stage?.ground.size || 40}" aria-hidden="true">${sc3PlanSvg(D)}</svg></div>`;
/** The thing a new step most likely means: the one they last picked up, else the first; and somebody else to give it to. */
const sc3Uses = (D, c, i) => ({ prop: c.steps.slice(0, i).findLast((s) => s.do === "hold")?.prop || D.scene.props?.[0]?.id, to: D.scene.cast.find((x) => x.id !== c.id)?.id });
/** The steps by what they are for, as the buttons show them (every one of ST3_DO once). */
const SC3_STEP_GROUPS = [["Go", ["walk", "turn", "jump", "sit", "lie", "stand", "ride", "off", "show", "hide", "wait"]], ["Say and feel", ["talk", "face", "look", "point", "wave", "nod", "shake", "bow", "move"]], ["With things", ["hold", "give", "drop"]]];
function sc3StepHtml(D, c, s, i) {
  const others = D.scene.cast.filter((x) => x.id !== c.id), short = D.stage?.plans.get(c.id)?.short.includes(i), wrong = (D.stage?.wrong || []).find((w) => w.who === c.id && w.step === i)?.text, picking = D.pick?.step === i && D.who === c.id;
  const more = s.do === "walk" ? `<button type="button" class="ghost small s3-spot ${picking ? "on" : ""}" aria-pressed="${picking}">${picking ? "Now click the plan" : s.x || s.z ? "Change the spot" : "Pick the spot"}</button>${others.length ? sc3Pick("s3-beside", "or next to", [["", "…"], ...others.map((x) => [x.id, x.name])], "") : ""}${sc3Pick("s3-pace", "Pace", Object.entries(ST3_PACES).map(([k, v]) => [k, v[0]]), s.pace)}`
    : s.do === "turn" ? sc3Pick("s3-to", "Faces", [...Object.entries(ST3_TURNS), ...others.map((x) => [x.id, x.name])], s.to)
    : s.do === "look" || s.do === "point" ? sc3Pick("s3-to", s.do === "look" ? "Looks" : "Points", [...Object.entries(s.do === "look" ? ST3_LOOKS_TO : ST3_TURNS), ...others.map((x) => [x.id, x.name]), ...(D.scene.props || []).map((x) => [x.id, x.name])], s.to)
    : s.do === "sit" ? sc3Box("s3-seat", "Seat height", s.up ?? "", { min: 0, max: 10, hold: "knees", tip: "In blocks. 0: on the ground, legs straight out. Left empty: as high as their knees, as on a chair." })
    : s.do === "ride" ? `${sc3Pick("s3-on", "On", [["", "Choose…"], ...others.map((x) => [x.id, x.name]), ...(D.scene.props || []).map((x) => [x.id, x.name])], s.on)}${sc3Pick("s3-how", "", Object.entries(ST3_RIDES), s.how)}${sc3Box("s3-seat", "Seat height", s.up ?? "", { min: 0, max: 20, hold: "on top", tip: "In blocks above its feet or wheels. Left empty: on top of it." })}${sc3Box("s3-fwd", "Forward", s.fwd || "", { min: -6, max: 6, step: 0.1, hold: "0", tip: "In blocks from its middle; minus is further back" })}${sc3Box("s3-aside", "Sideways", s.side || "", { min: -6, max: 6, step: 0.1, hold: "0", tip: "In blocks from its middle, so two can sit side by side" })}`
    : ST3_USES.includes(s.do) ? sc3ThingPick(D, s, others)
    : s.do === "face" ? sc3Pick("s3-feel", "Feeling", Object.entries(ST3_FACES), s.feel)
    : s.do === "move" ? sc3Pick("s3-move", "Movement", [["", "Choose one…"], ...(S.movements || []).filter((m) => typeFits(m.id, "3d")).map((m) => [m.id, m.name])], s.movement) + fromCatalog("movements") : "";
  return `<li class="s3-step" data-i="${i}"><span class="s3-num">${i + 1}</span><div class="s3-fields"><select class="s3-do" aria-label="What they do">${optionList(Object.entries(ST3_DO), s.do)}</select>${more}
      ${s.do === "face" ? `<span class="s3-f muted">until the next one</span>` : s.do === "look" ? `<span class="s3-f muted">only the head turns, until the next one</span>` : sc3Box("s3-secs", s.do === "walk" || s.do === "ride" ? "In" : "For", s.secs || "", { min: 0, max: ST3_MAX.secs, unit: "s", hold: s.do === "walk" ? "auto" : "", tip: s.do === "walk" ? "Left empty: as long as the walk takes at that pace" : "" })}
      ${i ? `<label class="check s3-f" data-tip="It starts at the same time as the step above, instead of after it"><input type="checkbox" role="switch" class="s3-with" ${s.together ? "checked" : ""}> With the step above</label>` : ""}${sc3Cue(s.word, "It starts", s, D.marks)}${sc3SoundPick(s, s.do, ST3_OWN_SOUND.includes(s.do))}
      ${short ? `<span class="s3-warn">Something is in the way: they stop as near as they can get.</span>` : ""}${wrong && (s.prop || s.do === "ride") ? `<span class="s3-warn">${esc(wrong)}</span>` : ""}${D.marks && D.stage ? sc3BeatWarnings(D.stage, { cast: [c] }, D.marks).filter((w) => w.i === i).map((w) => `<span class="s3-warn">${esc(w.text)}</span>`).join("") : ""}</div>
    <span class="s3-stepacts"><button type="button" class="ghost small s3-up" aria-label="Earlier" ${i ? "" : "disabled"}>${lineIcon("up", 14)}</button><button type="button" class="ghost small s3-down" aria-label="Later" ${i < c.steps.length - 1 ? "" : "disabled"}>${lineIcon("down", 14)}</button><button type="button" class="ghost small s3-del" aria-label="Take this step out">${ICON.cross}</button></span></li>`;
}
/** Dragging on the plan. done(kind ("c": somebody, "p": a thing, "e": an effect), id, [x, z] or [] (only clicked), let go of). picked([x, z]): a click while a spot is asked for. */
function sc3PlanDrag(D, root, done, picked = null) {
  const svg = $(".s3-plan svg", root); if (!svg) return; let drag = null;
  const spot = (e) => { const r = svg.getBoundingClientRect(), n = D.stage?.ground.size || 40; return [(e.clientX - r.left) / r.width * n, (e.clientY - r.top) / r.height * n].map((v) => st3Round(Math.max(0.5, Math.min(n - 0.5, v)))); };
  svg.onpointerdown = (e) => { if (picked?.(spot(e))) return; const dot = e.target.closest(".s3-dot"); if (dot) { drag = { kind: ["c", "p", "e"].find((k) => dot.dataset[k]), id: dot.dataset.c || dot.dataset.p || dot.dataset.e, dot }; svg.setPointerCapture(e.pointerId); } };
  svg.onpointermove = (e) => { if (!drag) return; drag.at = spot(e); drag.dot.setAttribute("transform", `translate(${drag.at.join(" ")})`); done(drag.kind, drag.id, drag.at, false); };
  svg.onpointerup = () => { const d = drag; drag = null; if (d) done(d.kind, d.id, d.at || [], true); };
}
function sc3CastHtml(D) {
  const cast = D.scene.cast, c = cast.find((x) => x.id === D.who), models = wdLibrary().filter((x) => (x.tags || []).some((t) => /character/.test(t))), rest = wdLibrary().filter((x) => !models.includes(x));
  const tile = (x) => `<button type="button" class="s3-face" data-add="${esc(x.id)}" data-text="${esc([x.name, ...(x.tags || [])].join(" "))}"><img src="/${esc(x.preview_url || x.url)}" alt="" loading="lazy"><span>${esc(x.name)}</span></button>`;
  const people = cast.map((x, i) => { const im = mediaOf("images", x.image); return `<button type="button" class="s3-who" data-who="${x.id}" aria-pressed="${D.who === x.id}" style="--tone:${SC3_TONES[i]}">${im ? `<img src="/${esc(im.preview_url || im.url)}" alt="">` : ""}<span>${esc(x.name || "?")}${im ? "" : " (gone from the library)"}</span></button>`; }).join("");
  const add = `<details class="s3-add" ${cast.length ? "" : "open"}><summary>Add a character</summary>${models.length || rest.length ? `<input type="search" class="s3-findface" placeholder="Search your 3D characters…" aria-label="Search your 3D characters"><div class="s3-faces">${[...models, ...rest].map(tile).join("")}</div>` : `<div class="muted s3-say">You have no 3D characters yet: build one in Blocky art or Basic art, under Characters.</div>`}</details>`;
  const one = !c ? "" : `<div class="s3-sec"><div class="s3-lab">${esc(c.name)}</div><div class="s3-fields">
      <button type="button" class="ghost small s3-place ${D.pick && D.pick.step == null ? "on" : ""}" aria-pressed="${!!(D.pick && D.pick.step == null)}">${D.pick && D.pick.step == null ? "Now click the plan" : "Move where they start"}</button>
      ${sc3Turns("s3-", c)}${sc3Box("s3-scale", "Size", c.scale, { min: 0.1, max: 8 })}${sc3Made("s3-made", c)}
      <label class="check s3-f" data-tip="Their head turns to whoever is talking, unless one of their steps says where to look"><input type="checkbox" role="switch" class="s3-listens" ${c.looks ? "checked" : ""}> Looks at whoever talks</label>
      <button type="button" class="ghost small s3-out">Take out</button></div>
      <div class="s3-lab">What they do</div>${c.steps.length ? `<ol class="s3-steps">${c.steps.map((s, i) => sc3StepHtml(D, c, s, i)).join("")}</ol>` : `<div class="muted s3-say">Nothing yet: they stand, breathe and blink.</div>`}
      ${c.steps.length < ST3_MAX.steps ? SC3_STEP_GROUPS.map(([name, list]) => `<div class="s3-addrow"><span class="muted">${name}</span><div class="s3-fields">${list.map((k) => `<button type="button" class="ghost small s3-more" data-do="${k}">＋ ${esc(ST3_DO[k])}</button>`).join("")}</div></div>`).join("") : ""}</div>`;
  return `<div class="s3-castdesk"><div>${sc3PlanHtml(D)}<div class="muted s3-say">The land from above; the front is at the bottom. Drag someone to move where they start.</div></div>
    <div class="s3-castside">${cast.length ? `<div class="s3-whos">${people}</div>` : ""}${cast.length < ST3_MAX.cast ? add : `<div class="muted s3-say">That is the most a scene holds (${ST3_MAX.cast}).</div>`}</div></div>${one}`;
}
/** Somebody or something was taken out: looks, points and effects that went to it stop doing so. */
function sc3Gone(D, id) {
  D.scene.cast.forEach((x) => { x.steps = x.steps.filter((s) => !((["look", "point"].includes(s.do) && s.to === id) || (s.do === "ride" && s.on === id))); });
  if (D.scene.effects) { D.scene.effects = D.scene.effects.filter((e) => e.on !== id); if (!D.scene.effects.length) delete D.scene.effects; }
  D.scene.shots.forEach((s) => { if (s.follow?.who === id) delete s.follow; });
}
function sc3CastWire(D, root) {
  const c = D.scene.cast.find((x) => x.id === D.who), done = () => { D.changed("cast"); D.redraw(); };
  $$("[data-who]", root).forEach((b) => { b.onclick = () => { D.who = b.dataset.who; D.pick = null; D.redraw(); }; });
  $$("[data-add]", root).forEach((b) => { b.onclick = () => {
    const im = mediaOf("images", b.dataset.add), w = D.stage?.S.w, at = D.stage ? D.stage.ground.near(w.hx + [0, 2.4, -2.4, 4.8, -4.8, 1.2, -1.2, 3.6][D.scene.cast.length], w.hz + 10) : [20, 24];
    let n = 1; while (D.scene.cast.some((x) => x.id === `c${n}`)) n++;
    D.scene.cast.push({ id: `c${n}`, image: im.id, name: im.name, x: at[0], z: at[1], scale: 1, turn: 0, steps: [] }); D.who = `c${n}`; done();
  }; });
  const find = $(".s3-findface", root); if (find) find.oninput = () => filterShown(find.value, $$(".s3-face", root));
  sc3PlanDrag(D, root, (kind, id, at, end) => { if (kind !== "c" || !end) return; const x = D.scene.cast.find((y) => y.id === id); D.who = id; if (at.length) { [x.x, x.z] = at; D.go(0); done(); } else D.redraw(); },
    ([x, z]) => { if (!D.pick || !c) return false; Object.assign(D.pick.step == null ? c : c.steps[D.pick.step], { x, z }); D.pick = null; done(); return true; });
  if (!c) return;
  $(".s3-place", root).onclick = () => { D.pick = D.pick && D.pick.step == null ? null : {}; D.redraw(); };
  for (const [key, most] of [["turn", 360], ["tilt", 90], ["roll", 180]]) $(`.s3-${key}`, root).onchange = (e) => { const v = Math.round(st3Num(e.target.value, -most, most, 0)); if (v || key === "turn") c[key] = v; else delete c[key]; D.changed("cast"); };
  $(".s3-scale", root).onchange = (e) => { c.scale = st3Num(e.target.value, 0.1, 8, 1); D.changed("cast"); };
  $(".s3-made", root).onchange = (e) => { if (e.target.value === "none") delete c.made; else c.made = e.target.value; D.changed("cast"); };
  $(".s3-listens", root).onchange = (e) => { if (e.target.checked) c.looks = "speaker"; else delete c.looks; D.changed("cast"); };
  $(".s3-out", root).onclick = () => { sc3Gone(D, c.id); D.scene.cast = D.scene.cast.filter((x) => x !== c); D.scene.cast.forEach((x) => x.steps.forEach((s) => { if (s.do === "give" && s.to === c.id) s.to = ""; })); D.scene.shots.forEach((s) => { if (s.follow?.who === c.id) delete s.follow; }); D.who = D.scene.cast[0]?.id || ""; D.pick = null; done(); };
  $$(".s3-more", root).forEach((b) => { b.onclick = () => { const s = st3StepOf({ do: b.dataset.do, x: c.x, z: c.z, ...(b.dataset.do === "ride" ? { on: D.scene.props?.[0]?.id || D.scene.cast.find((x) => x !== c)?.id } : {}), ...sc3Uses(D, c, c.steps.length) }); c.steps.push(s); D.pick = s.do === "walk" ? { step: c.steps.length - 1 } : null; done(); }; });
  $$(".s3-step", root).forEach((li) => {
    const i = +li.dataset.i, s = c.steps[i], swap = (j) => { [c.steps[i], c.steps[j]] = [c.steps[j], c.steps[i]]; D.pick = null; done(); }, set = (sel, fn, again) => { const el = $(sel, li); if (el) el.onchange = () => { fn(el); D.changed("cast"); if (again) D.redraw(); }; };
    set(".s3-do", (el) => { c.steps[i] = st3StepOf({ do: el.value, x: s.x ?? c.x, z: s.z ?? c.z, word: s.word, together: s.together, ...sc3Uses(D, c, i) }); D.pick = el.value === "walk" ? { step: i } : null; }, true);
    const by = $(".s3-beside", li); if (by) by.onchange = () => { const w = D.stage?.plans.get(c.id)?.steps[i], it = D.stage?.whereIs(by.value, w?.t1 ?? 0), me = D.stage?.whereIs(c.id, w?.t0 ?? 0); if (!it || !me) return; const d = Math.hypot(me[0] - it[0], me[2] - it[2]) || 1; s.x = st3Round(it[0] + (me[0] - it[0]) / d * 1.8); s.z = st3Round(it[2] + (me[2] - it[2]) / d * 1.8); D.pick = null; done(); };
    set(".s3-seat", (el) => { if (el.value === "") delete s.up; else s.up = st3Round(st3Num(el.value, 0, s.do === "ride" ? 20 : 10, 0)); });
    set(".s3-on", (el) => { s.on = el.value; if (el.value) s.how = /^c/.test(el.value) ? "astride" : s.how === "astride" ? "sit" : s.how; }, true); set(".s3-how", (el) => { s.how = el.value; });
    for (const [sel, key] of [[".s3-fwd", "fwd"], [".s3-aside", "side"]]) set(sel, (el) => { const v = st3Round(st3Num(el.value, -6, 6, 0)); if (v) s[key] = v; else delete s[key]; });
    set(".s3-pace", (el) => { s.pace = el.value; }); set(".s3-to", (el) => { s.to = el.value; }); set(".s3-prop", (el) => { s.prop = el.value; }); set(".s3-gets", (el) => { s.to = el.value; }); set(".s3-feel", (el) => { s.feel = el.value; }); set(".s3-move", (el) => { s.movement = el.value; });
    set(".s3-secs", (el) => { s.secs = st3StepOf({ ...s, secs: el.value === "" ? 0 : el.value }).secs; }); set(".s3-with", (el) => { if (el.checked) s.together = true; else delete s.together; });
    set(".s3-word", (el) => { const w = el.value.trim(); if (w) { s.word = w; delete s.beat; } else delete s.word; }, true); sc3BeatWire(li, s, () => { D.changed("cast"); D.redraw(); });
    sc3SoundWire(li, s, () => { MODAL.dirty = true; D.keep(); D.redraw(); });   // (2026-12-28) its sound
    const pick = $(".s3-spot", li); if (pick) pick.onclick = () => { D.pick = D.pick?.step === i ? null : { step: i }; D.redraw(); };
    $(".s3-up", li).onclick = () => swap(i - 1); $(".s3-down", li).onclick = () => swap(i + 1); $(".s3-del", li).onclick = () => { c.steps.splice(i, 1); D.pick = null; done(); };
  });
}
SC3_TABS.push({ id: "cast", icon: "person", label: "Characters", at: 1, html: sc3CastHtml, wire: sc3CastWire });
