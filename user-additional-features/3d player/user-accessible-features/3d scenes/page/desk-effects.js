// 3D scenes: the desk's Effects tab (2026-12-26): fire, smoke, sparkles, confetti… at a spot, or on somebody or a thing (it goes with them), from a moment or a word. Names start with sc3.
const sc3EffectDots = (D) => (D.scene.effects || []).filter((e) => !e.on).map((e) => { const on = D.effect === e.id && D.tab === "effects"; return `<g class="s3-dot" data-e="${e.id}" transform="translate(${e.x} ${e.z})"><path d="M0-1.5L.45-.45L1.5 0L.45.45L0 1.5L-.45.45L-1.5 0L-.45-.45Z" fill="#ff7ad0" stroke="${on ? "#111" : "#fff"}" stroke-width="${on ? 0.35 : 0.2}"/></g>`; }).join("");
/** A small picture of an effect, drawn from the same numbers as the real one. */
function sc3EffectPicture(cv, kind) {
  const g = cv.getContext("2d"), K = ST3_KINDS[kind], t = K.once ? K.life * 0.38 : K.life * 1.6, tall = { petals: 5.4, leaves: 5.4, confetti: 4.4, smoke: 4.2, fireflies: 3.4 }[kind] || 2.7, k = cv.height / tall, night = g.createLinearGradient(0, 0, 0, cv.height); night.addColorStop(0, "#1e2740"); night.addColorStop(1, "#34405f"); g.fillStyle = night; g.fillRect(0, 0, cv.width, cv.height); if (K.add) g.globalCompositeOperation = "lighter";
  for (const b of st3Bits({ kind, t0: 0, t1: Infinity, size: 1, seed: 47 }, t, () => [0, 0, 0])) {
    const s = b.size * k, m = sc3EffectPicture[K.mark + b.tone] ||= (() => { const c = st3Mark(K.mark), q = c.getContext("2d"); q.setTransform(1, 0, 0, 1, 0, 0); q.globalCompositeOperation = "source-in"; q.fillStyle = b.tone; q.fillRect(0, 0, 64, 64); return c; })();
    g.save(); g.globalAlpha = b.see; g.translate(cv.width / 2 + b.x * k, cv.height - b.y * k - 6); g.rotate(-b.spin); g.scale(b.wide, 1); g.drawImage(m, -s / 2, -s / 2, s, s); g.restore();
  }
}
function sc3EffectsHtml(D) {
  const list = D.scene.effects || [], e = list.find((x) => x.id === D.effect), whose = [...D.scene.cast, ...(D.scene.props || [])], name = (x) => whose.find((w) => w.id === x)?.name || "";
  const mine = list.map((x) => `<button type="button" class="s3-who" data-effect="${x.id}" aria-pressed="${D.effect === x.id}" style="--tone:#ff7ad0"><span>${esc(ST3_EFFECTS[x.kind])}${x.on ? ` on ${esc(name(x.on))}` : ""}</span></button>`).join("");
  const add = list.length >= ST3_MAX.effects ? `<div class="muted s3-say">That is the most a scene holds (${ST3_MAX.effects}).</div>` : `<details class="s3-addeffect" ${list.length ? "" : "open"}><summary>Add an effect</summary><div class="s3-faces s3-effects">${Object.entries(ST3_EFFECTS).map(([k, v]) => `<button type="button" class="s3-face" data-addeffect="${k}"><canvas width="168" height="148" data-fx="${k}" aria-hidden="true"></canvas><span>${esc(v)}</span></button>`).join("")}</div></details>`;
  const one = !e ? "" : `<div class="s3-sec"><div class="s3-lab">${esc(ST3_EFFECTS[e.kind])}</div><div class="s3-fields">
      ${sc3Pick("s3-eon", "Where", [["", "At its spot on the plan"], ...whose.map((w) => [w.id, `On ${w.name}`])], e.on || "")}${sc3Box("s3-esize", "Size", e.size, { min: 0.2, max: 6 })}${sc3Box("s3-eup", "Height off the ground", e.up, { min: 0, max: 20, tip: "In blocks: the smoke of a chimney starts high up" })}
      ${sc3Box("s3-estart", "Starts at", e.start, { min: 0, max: ST3_MAX.secs, unit: "s" })}${ST3_KINDS[e.kind].once ? "" : sc3Box("s3-esecs", "Lasts", e.secs || "", { min: 0, max: ST3_MAX.secs, unit: "s", hold: "to the end", tip: "Left empty: until the scene ends" })}
      <label class="s3-f s3-cue" data-tip="It starts when this word is said in the scene, instead of at its second">Starts on the word <input type="text" class="s3-word" maxlength="60" value="${esc(e.word || "")}" placeholder="at its second"></label>${sc3Beat(e, D.marks)}
      ${sc3SoundPick(e, e.kind, false)}<button type="button" class="ghost small s3-eshow">Show it</button><button type="button" class="ghost small s3-eout">Take out</button></div>
      <div class="muted s3-say">${e.on ? `It goes wherever ${esc(name(e.on))} goes.` : "Drag the pink star on the plan to move it."}</div></div>`;
  return `<div class="s3-castdesk"><div>${sc3PlanHtml(D)}<div class="muted s3-say">The land from above; the front is at the bottom.</div></div><div class="s3-castside">${list.length ? `<div class="s3-whos">${mine}</div>` : ""}${add}</div></div>${one}`;
}
function sc3EffectsWire(D, root) {
  const list = D.scene.effects || [], e = list.find((x) => x.id === D.effect), done = () => { D.changed("cast"); D.redraw(); }, whole = (x) => st3EffectOf(x, x.id, [...D.scene.cast, ...(D.scene.props || [])].map((w) => w.id));
  $$("[data-fx]", root).forEach((cv) => sc3EffectPicture(cv, cv.dataset.fx));
  $$("[data-effect]", root).forEach((b) => { b.onclick = () => { D.effect = b.dataset.effect; D.redraw(); }; });
  $$("[data-addeffect]", root).forEach((b) => { b.onclick = () => { const w = D.stage?.S.w, at = D.stage ? D.stage.ground.near(w.hx + (list.length % 3 - 1) * 3, w.hz + 9) : [20, 24]; let k = 1; while (list.some((x) => x.id === `e${k}`)) k++; (D.scene.effects ||= []).push(whole({ id: `e${k}`, kind: b.dataset.addeffect, x: at[0], z: at[1], start: ST3_KINDS[b.dataset.addeffect].once ? D.t : 0 })); D.effect = `e${k}`; done(); }; });
  sc3PlanDrag(D, root, (kind, id, at, end) => { if (kind !== "e" || !end) return; D.effect = id; if (at.length) { const x = list.find((q) => q.id === id); [x.x, x.z] = at; done(); } else D.redraw(); });
  if (!e) return; const put = (more) => { const now = whole({ ...e, ...more }); Object.keys(e).forEach((k) => delete e[k]); Object.assign(e, now); };
  $(".s3-eon", root).onchange = (ev) => { const p = D.stage?.whereIs(e.on, D.t); put({ on: ev.target.value, ...(ev.target.value || !p ? {} : { x: p[0], z: p[2] }) }); done(); };
  for (const [sel, key] of [["s3-esize", "size"], ["s3-eup", "up"], ["s3-estart", "start"], ["s3-esecs", "secs"], ["s3-word", "word"]]) { const el = $(`.${sel}`, root); if (el) el.onchange = () => { put({ [key]: el.value, ...(key === "word" && el.value.trim() ? { beat: undefined } : {}) }); D.changed("cast"); if (key === "word") D.redraw(); }; }
  sc3BeatWire($(".s3-sec", root), e, done);   // (2026-12-30) on a beat
  sc3SoundWire($(".s3-sec", root), e, () => { MODAL.dirty = true; D.keep(); D.redraw(); });   // (2026-12-28) its sound
  $(".s3-eshow", root).onclick = () => { D.stop(); D.free = null; D.go(st3CueAt(e, D.said || [], st3Marks(D.marks)) ?? e.start); $(".s3-play").click(); };
  $(".s3-eout", root).onclick = () => { D.scene.effects = list.filter((x) => x !== e); if (!D.scene.effects.length) delete D.scene.effects; D.effect = D.scene.effects?.[0]?.id || ""; done(); };
}
SC3_TABS.push({ id: "effects", icon: "effects", label: "Effects", at: 2.5, html: sc3EffectsHtml, wire: sc3EffectsWire });
