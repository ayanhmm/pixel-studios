// 3D scenes: what a thing does by itself (2026-12-26), in the desk's Things tab: it goes to a spot (a cart, a bird, a ball), spins, hops, grows, falls over, appears or disappears. The steps
// follow one another like a character's and count until somebody picks the thing up. Names start with sc3.
const sc3Swap = (list, i, j) => { [list[i], list[j]] = [list[j], list[i]]; };
/** The buttons at the end of a step's row. */
const sc3StepActs = (i, n) => `<span class="s3-stepacts"><button type="button" class="ghost small s3-up" aria-label="Earlier" ${i ? "" : "disabled"}>${lineIcon("up", 14)}</button><button type="button" class="ghost small s3-down" aria-label="Later" ${i < n - 1 ? "" : "disabled"}>${lineIcon("down", 14)}</button><button type="button" class="ghost small s3-del" aria-label="Take this step out">${ICON.cross}</button></span>`;
const sc3With = (s, i) => (i ? `<label class="check s3-f" data-tip="It starts at the same time as the step above, instead of after it"><input type="checkbox" role="switch" class="s3-with" ${s.together ? "checked" : ""}> With the step above</label>` : "");
/** The ways things go, on the plan from above. */
const sc3MoverWays = (D) => (D.scene.props || []).map((p) => { let at = [p.x, p.z]; return (D.stage?.movers?.get(p.id)?.moves || []).map((m) => { const d = `<path d="M${at.join(" ")}L${m.to[0]} ${m.to[2]}" stroke="#f2c14e" stroke-width=".3" stroke-dasharray=".7 .5" fill="none"/><circle cx="${m.to[0]}" cy="${m.to[2]}" r=".45" fill="#f2c14e"/>`; at = [m.to[0], m.to[2]]; return d; }).join(""); }).join("");
function sc3MoverHtml(D, p) {
  const steps = p.steps || [], row = (s, i) => {
    const picking = D.pick?.step === i, more = s.do === "go" ? `<button type="button" class="ghost small s3-spot ${picking ? "on" : ""}" aria-pressed="${picking}">${picking ? "Now click the plan" : s.x || s.z ? "Change the spot" : "Pick the spot"}</button>${sc3Pick("s3-pace", "Pace", Object.entries(ST3_PACES).map(([k, v]) => [k, v[0]]), s.pace)}${sc3Box("s3-goup", "Height there", s.up, { min: 0, max: 20, tip: "Off the ground, in blocks. Above 0 it flies straight there; at 0 it keeps to the ground and goes round what is in the way." })}<label class="check s3-f" data-tip="A cart or a bird turns its front to where it goes; a ball or a box may stay as it is"><input type="checkbox" role="switch" class="s3-ahead" ${s.ahead ? "checked" : ""}> Faces where it goes</label>`
      : s.do === "spin" ? sc3Box("s3-turns", "Turns", s.turns, { min: -20, max: 20, step: 0.25, tip: "1 is once round; minus goes the other way" }) : s.do === "grow" ? sc3Box("s3-size", "To this size", s.size, { min: 0.1, max: 8, tip: "1 is as it is now; 2 is twice as big" }) : "";
    return `<li class="s3-step" data-i="${i}"><span class="s3-num">${i + 1}</span><div class="s3-fields"><select class="s3-do" aria-label="What it does">${optionList(Object.entries(ST3_THING_DO), s.do)}</select>${more}${sc3Box("s3-secs", s.do === "go" ? "In" : "For", s.secs || "", { min: 0, max: ST3_MAX.secs, unit: "s", hold: s.do === "go" ? "auto" : "", tip: s.do === "go" ? "Left empty: as long as the way takes at that pace" : "" })}${sc3With(s, i)}${sc3Cue(s.word, "It starts", s, D.marks)}${sc3SoundPick(s, s.do, false)}</div>${sc3StepActs(i, steps.length)}</li>`; };
  return `<details class="s3-moves" ${steps.length ? "open" : ""}><summary>Moves by itself</summary>${steps.length ? `<ol class="s3-steps">${steps.map(row).join("")}</ol>` : `<div class="muted s3-say">A cart that drives off, a bird that flies over, a box that falls. Add what happens, one after the other.</div>`}
    <div class="s3-fields s3-addmoves">${steps.length < ST3_MAX.steps ? Object.entries(ST3_THING_DO).map(([k, v]) => `<button type="button" class="ghost small s3-moremove" data-do="${k}">＋ ${esc(v)}</button>`).join("") : ""}</div></details>`;
}
/** done(): after a change that is drawn again. */
function sc3MoverWire(D, root, p, done) {
  const steps = () => (p.steps ||= []), at = { x: p.x, z: p.z };
  $$(".s3-moremove", root).forEach((b) => { b.onclick = () => { const last = steps().findLast((s) => s.do === "go") || at; steps().push(st3ThingStep({ do: b.dataset.do, ...last, word: "", together: false, secs: 0, up: last.up ?? p.up })); D.pick = b.dataset.do === "go" ? { step: p.steps.length - 1 } : null; done(); }; });
  $$(".s3-moves .s3-step", root).forEach((li) => {
    const i = +li.dataset.i, s = p.steps[i], set = (sel, fn, again) => { const el = $(sel, li); if (el) el.onchange = () => { fn(el); D.changed("cast"); if (again) D.redraw(); }; }, held = (key) => (el) => { s[key] = st3ThingStep({ ...s, [key]: el.value === "" ? undefined : el.value })[key]; };
    set(".s3-do", (el) => { p.steps[i] = st3ThingStep({ ...at, do: el.value, word: s.word, together: s.together }); D.pick = el.value === "go" ? { step: i } : null; }, true);
    set(".s3-pace", (el) => { s.pace = el.value; }); set(".s3-goup", held("up")); set(".s3-turns", held("turns")); set(".s3-size", held("size")); set(".s3-secs", (el) => { s.secs = st3ThingStep({ ...s, secs: el.value === "" ? 0 : el.value }).secs; });
    for (const [sel, key] of [[".s3-ahead", "ahead"], [".s3-with", "together"]]) set(sel, (el) => { if (el.checked) s[key] = true; else delete s[key]; });
    set(".s3-word", (el) => { const w = el.value.trim(); if (w) { s.word = w; delete s.beat; } else delete s.word; }, true); sc3BeatWire(li, s, () => { D.changed("cast"); D.redraw(); });
    sc3SoundWire(li, s, () => { MODAL.dirty = true; D.keep(); D.redraw(); });   // (2026-12-28) its sound
    const pick = $(".s3-spot", li); if (pick) pick.onclick = () => { D.pick = D.pick?.step === i ? null : { step: i }; D.redraw(); };
    $(".s3-up", li).onclick = () => { sc3Swap(p.steps, i, i - 1); D.pick = null; done(); }; $(".s3-down", li).onclick = () => { sc3Swap(p.steps, i, i + 1); D.pick = null; done(); }; $(".s3-del", li).onclick = () => { p.steps.splice(i, 1); if (!p.steps.length) delete p.steps; D.pick = null; done(); };
  });
}
