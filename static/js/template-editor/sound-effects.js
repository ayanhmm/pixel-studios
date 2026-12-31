// 🔊 SFX: each sound pinned to a moment of the scene ({audio, when, offset?, volume?}); kept in st.sfx.
// marks: the scene's time_marks ({} with none), or undefined/null in a template: add-ons' groups of moments follow (time-marks.js)
function sfxMoments(st, needs, words, varMoments = [], marks = null) {
  const nC = Array.isArray(st.cast?.characters) ? st.cast.characters.length : needs.characters, nT = Number.isFinite(st.cast?.things?.count) ? st.cast.things.count : 3;
  const who = (kind, n, label) => Array.from({ length: n }, (_, i) => [[`enter:${kind}.${i}`, `${label} ${i + 1} starts coming in`], [`in:${kind}.${i}`, `${label} ${i + 1} is in`], [`exit:${kind}.${i}`, `${label} ${i + 1} starts going out`], [`path:${kind}.${i}`, `${label} ${i + 1} starts moving across`], [`pathend:${kind}.${i}`, `${label} ${i + 1} stops moving across`]]).flat();
  return [["The scene", [["start", "When the scene starts"], ["end", "As the scene ends"], ["text", "When the title text appears"]]],
    ["Its words", [["word:first", "On the first word"], ["word:last", "On the last word"], ...(words || []).map((w, n) => [`word:${n}`, `On “${short(w, 24)}” (word ${n + 1})`])]],
    ...(nC ? [["Characters", who("characters", nC, "Character")]] : []), ...(nT ? [["Things", who("things", nT, "Thing")]] : []),
    ...(() => { const acts = [...(Array.isArray(st.cast?.characters) ? st.cast.characters : []).flatMap((c, i) => (c?.actions || []).flatMap((a, k) => [[`action:characters.${i}.${k}`, `Character ${i + 1}'s action ${k + 1} (${movementOf(a.move)?.name || "?"}) starts`], [`actionend:characters.${i}.${k}`, `Character ${i + 1}'s action ${k + 1} (${movementOf(a.move)?.name || "?"}) ends`]])),
      ...(st.cast?.things?.items || []).flatMap((t, i) => (t?.actions || []).flatMap((a, k) => [[`action:things.${i}.${k}`, `Thing ${i + 1}'s action ${k + 1} (${movementOf(a.move)?.name || "?"}) starts`], [`actionend:things.${i}.${k}`, `Thing ${i + 1}'s action ${k + 1} (${movementOf(a.move)?.name || "?"}) ends`]]))];
      return acts.length ? [["Actions", acts]] : []; })(),
    ...(varMoments.length ? [["Variant changes", varMoments]] : []), ...markMomentGroups(marks)];   // (2026-12-03) when a picture changes variant
}
// (2026-12-08, owner: the "after" list was hard to read) the moments an action can start at, grouped: this character or
// thing first (its previous action's end or start, its own coming in and going out, its earlier actions), then the
// scene, its words, each other character and thing, and variant changes. [[group, [[when, label]]]]
function actionMoments(st, needs, ui, key, k) {
  const [kind, i] = key.split("."), me = kind === "characters" ? "This character" : "This thing";
  const all = sfxMoments(st, needs, ui.words || [], ui.varMoments || [], ui.marks), get = (g) => all.find(([x]) => x === g)?.[1] || [];
  const acts = (kind === "characters" ? st.cast?.characters?.[i] : st.cast?.things?.items?.[i])?.actions || [];
  const mvName = (a) => movementOf(a?.move)?.name || "?";
  const own = [...(k ? [["prev:end", `When its previous action (${mvName(acts[k - 1])}) ends`], ["prev:start", `When its previous action (${mvName(acts[k - 1])}) starts`]] : []),
    [`enter:${key}`, "When it starts coming in"], [`in:${key}`, "When it's fully in"], [`path:${key}`, "When it starts moving across"], [`pathend:${key}`, "When it stops moving across"], [`exit:${key}`, "When it starts going out"],
    ...acts.slice(0, Math.max(0, k - 1)).flatMap((a, j) => [[`action:${key}.${j}`, `When its action ${j + 1} (${mvName(a)}) starts`], [`actionend:${key}.${j}`, `When its action ${j + 1} (${mvName(a)}) ends`]])];
  const others = (kd) => [...get(kd === "characters" ? "Characters" : "Things"), ...get("Actions")].filter(([w]) => !(w.endsWith(`:${key}`) || w.includes(`:${key}.`)));   // not this one's own
  const group = (kd, word) => { const xs = others(kd).filter(([w]) => w.includes(`:${kd}.`)), ns = [...new Set(xs.map(([w]) => Number(w.split(":")[1].split(".")[1])))].sort((a, b) => a - b);
    return ns.map((j) => [`${word} ${j + 1}`, xs.filter(([w]) => w.split(":")[1].split(".")[1] === String(j)).map(([w, l]) => { const r = l.replace(new RegExp(`^${word} ${j + 1}('s)? `), ""); return [w, r.startsWith("action") ? `When its ${r}` : `When it ${r}`]; })]); };
  const fixed = new Set(["The scene", "Its words", "Characters", "Things", "Actions", "Variant changes"]);   // (2026-12-30) add-ons' groups (time-marks.js) after the rest
  return [[me, own], ["The scene", get("The scene")], ["Its words", get("Its words")], ...group("characters", "Character"), ...group("things", "Thing"), ...(get("Variant changes").length ? [["Variant changes", get("Variant changes")]] : []), ...all.filter(([g]) => !fixed.has(g))].filter(([, xs]) => xs.length);
}
// (2026-12-08, owner) a character's or thing's Visibility, in Staging → Layers: which parts of its picture show. A button
// opens a searchable tick-list (10 rows tall, like the site's long dropdowns); unticking a part hides it there.
function visRow(box, key, st, ro, needs, ui, onChange) {
  if (!box || !/^(characters|things)\.\d+$/.test(key)) return;
  const [kd, si] = key.split("."), i = Number(si), kind = kd === "characters" ? "char" : "thing", tag = kind === "char" ? "character" : "thing";
  const member = () => kd === "characters" ? st.cast?.characters?.[i] || {} : st.cast?.things?.items?.[i] || {};
  const own = ui.picRig?.(kind, i), slotType = ui.picType?.(kind, i) || "";
  const kindParts = [...(S.aspects || []).filter((a) => moveType(a) === (slotType === "3d" ? "3d" : "rigged-2d") && (a.tags || []).includes(tag)).map((a) => a.id), ...(kind === "char" ? ["forearm-l", "forearm-r", "shin-l", "shin-r", "held", "held-l"] : [])];   // a jointed one's too
  const EXTRA = { "forearm-l": "Forearm, left", "forearm-r": "Forearm, right", "shin-l": "Shin, left", "shin-r": "Shin, right", held: "Held item, right hand", "held-l": "Held item, left hand" };
  const nameOf = (p) => (S.aspects || []).find((a) => a.id === p)?.name || EXTRA[p] || p;
  const parts = () => [...new Set([...(own || kindParts), ...(member().hide || [])])];
  const label = () => { const n = parts().length, h = (member().hide || []).length; return n ? (h ? `Shows ${n - h} of ${n} parts` : `Shows all ${n} parts`) : "No named parts"; };
  box.insertAdjacentHTML("beforeend", `<div class="ss-grid vis-line" style="margin-top:10px"><label>Visibility ${help(`${own ? "The parts of its picture in this scene" : "The parts a " + tag + "'s picture can have"}: untick one to hide it here, whatever its movements do (a part inside it goes too: an arm takes its hand). Hidden only here: the picture itself stays whole. A rider in a chariot without legs, a character behind a desk without its lower half.`)}</label>
    <button type="button" class="ghost small vis-btn" ${parts().length ? "" : "disabled"} aria-haspopup="dialog">${label()} ▾</button></div>`);
  const btn = $(".vis-btn", box);
  const write = (p, show) => {
    const set = new Set(member().hide || []); if (show) set.delete(p); else set.add(p);
    if (kd === "characters") { st.cast = { ...(st.cast || {}) }; if (!Array.isArray(st.cast.characters)) st.cast.characters = Array.from({ length: needs.characters }, () => ({})); while (st.cast.characters.length <= i) st.cast.characters.push({}); st.cast.characters[i] = { ...(st.cast.characters[i] || {}) }; const o = st.cast.characters[i]; if (set.size) o.hide = [...set]; else delete o.hide; }
    else { st.cast = { ...(st.cast || {}) }; st.cast.things = { ...(st.cast.things || {}) }; const l = [...(st.cast.things.items || [])]; while (l.length <= i) l.push({}); const o = (l[i] = { ...(l[i] || {}) }); if (set.size) o.hide = [...set]; else delete o.hide; st.cast.things.items = l; }
    btn.textContent = label() + " ▾"; onChange();
  };
  const open = () => {
    closeSelPop();
    const el = document.createElement("div");
    el.className = "sel-pop vis-pop";
    el.innerHTML = `<input type="search" class="sel-q" placeholder="Search ${parts().length} parts…" aria-label="Search the parts"><div class="sel-list" role="group" aria-label="Parts"></div>${ro ? "" : `<div class="row vis-pop-foot"><button type="button" class="ghost small vis-all">Show every part</button></div>`}`;
    (btn.closest("dialog") || document.body).appendChild(el);   // inside a pop-up: drawn above it
    const r = btn.getBoundingClientRect(), below = window.innerHeight - r.bottom;
    Object.assign(el.style, { left: `${Math.max(6, Math.min(r.left, window.innerWidth - 286))}px`, minWidth: "280px", ...(below > 360 || below > r.top ? { top: `${r.bottom + 2}px`, maxHeight: `${Math.max(180, Math.min(400, below - 12))}px` } : { bottom: `${window.innerHeight - r.top + 2}px`, maxHeight: `${Math.max(180, Math.min(400, r.top - 12))}px` }) });
    const list = $(".sel-list", el), q = $(".sel-q", el);
    const draw = () => { const w = q.value.trim().toLowerCase(), hide = member().hide || [];
      list.innerHTML = parts().filter((p) => wordsMatch(w, `${nameOf(p)} ${p}`)).map((p) => `<label class="sel-o vis-o"><input type="checkbox" data-part="${esc(p)}" ${hide.includes(p) ? "" : "checked"} ${ro ? "disabled" : ""}> ${esc(nameOf(p))} <span class="muted">(${esc(p)})</span></label>`).join("") || `<div class="sel-none muted">${NOTHING}</div>`; };
    draw();
    list.addEventListener("change", (e) => { const c = e.target.closest("input[data-part]"); if (c) write(c.dataset.part, c.checked); });
    $(".vis-all", el)?.addEventListener("click", () => { const l = member().hide || []; [...l].forEach((p) => write(p, true)); draw(); });
    q.addEventListener("input", draw);
    el.addEventListener("keydown", (e) => { if (e.key === "Escape") { e.preventDefault(); e.stopPropagation(); closeSelPop(); btn.focus(); } });   // from the search or a tick: only the list closes (not a pop-up it's in)
    SEL_POP = { el, sel: btn };
    q.focus(); setTimeout(() => q.focus(), 0);   // typing straight away goes into the search
  };
  btn.addEventListener("click", () => { if (SEL_POP?.sel === btn) { closeSelPop(); btn.focus(); } else open(); });   // pressed again: closed
}
const SFX_KIND_ORDER = { effect: 0, music: 1, voice: 2 };   // sound effects first, then music; scene voices last
const sfxAudio = () => [...(S.audio || [])].sort((a, b) => ((SFX_KIND_ORDER[a.kind] ?? 1) - (SFX_KIND_ORDER[b.kind] ?? 1)) || String(a.name).localeCompare(b.name));
function sfxPanel(ed, needs) {
  const { st, ro } = ed, list = st.sfx || [], groups = sfxMoments(st, needs, ed.words, ed.ui?.varMoments || [], ed.ui?.marks), auds = sfxAudio(), d = ro ? "disabled" : "";
  const known = new Set(groups.flatMap(([, xs]) => xs.map(([k]) => k)));
  const row = (x, i) => `<div class="sfx-row" data-i="${i}">
      <div class="sfx-line"><select class="sfx-when" ${d} aria-label="When">${known.has(x.when) ? "" : `<option value="${esc(x.when)}" selected>${esc(x.when)}</option>`}${groups.map(([g, xs]) => `<optgroup label="${esc(g)}">${optionList(xs, x.when)}</optgroup>`).join("")}</select>
        ${ro ? "" : `<button type="button" class="mini-btn sfx-del" aria-label="Take it off" data-tip="Take it off">${ICON.cross}</button>`}</div>
      <div class="sfx-line"><select class="sfx-aud" ${d} aria-label="Sound">${auds.some((a) => a.id === x.audio) ? "" : `<option value="${esc(x.audio)}" selected>(not in Catalog → Audios)</option>`}${[["effect", "🔊 Sound effects"], ["music", "🎵 Music"], ["voice", "🎙 Voiceovers"]].map(([k, l]) => { const xs = auds.filter((a) => (a.kind === "effect" || a.kind === "voice" ? a.kind : "music") === k); return xs.length ? `<optgroup label="${l}">${optionList(xs, x.audio)}</optgroup>` : ""; }).join("")}</select>
        <button type="button" class="ghost small icon-only sfx-play" data-tip="Listen" aria-label="Listen">▶</button></div>
      <div class="sfx-line sfx-nums"><label>After <input type="number" class="sfx-off" min="-5" max="30" step="0.1" value="${x.offset ?? ""}" placeholder="0" ${d} title="Seconds after that moment (before it: negative)"> s</label>
        <label>Volume <input type="number" class="sfx-vol" min="0" max="300" step="5" value="${x.volume ?? 100}" ${d}> %</label></div></div>`;
  return `<div class="sfx-box"><div class="muted" style="font-size:var(--size-small);margin-bottom:8px">Each sound plays at a moment of the scene, plus or minus some seconds, and moves with it when the scene gets longer or shorter. ${ed.mode === "scene" ? "These are this scene's: they start as its template's." : "Every scene made with this template plays them (a scene can change its own)."}</div>
    <div class="sfx-list">${list.map(row).join("") || `<div class="empty" style="margin:6px 0">No sounds yet.</div>`}</div>
    ${ro || list.length >= 12 ? "" : `<button type="button" class="ghost small sfx-add" ${auds.length ? "" : `disabled data-tip="Add sounds in Catalog → Audios first"`}>＋ A sound</button>`}
    ${ed.mode === "scene" && !ro && !sameJson(st.sfx || [], ed.base.sfx || []) ? `<button type="button" class="ghost small sfx-reset" style="margin-left:6px">↺ The template's sounds</button>` : ""}
    ${ed.mode === "scene" && !ro && (ed.spoken || []).length ? `<div class="sfx-sug"><div class="sfx-sug-head">Suggested sounds ${help("Sound effects whose trigger words this scene says (in English or Hindi), at the word, when the timing model has timed its voice. Nothing is added until you press ＋ Add. Each effect's trigger words are in Catalog → Audios → ✎ Edit.")}</div><div class="sfx-sug-list muted">Looking at its words…</div></div>` : ""}</div>`;
}
// (2026-12-11, owner) Suggested sounds: the effects this scene's spoken words name, offered at the word; added only on a click.
const SFX_ASKED = { key: "", answer: null };   // the last question and its answer
async function sfxSuggest(box, ed, changed) {
  const list = $(".sfx-sug-list", box);
  if (!list) return;
  let failed = "";
  const question = { words: ed.spoken, sfx: ed.st.sfx || [] }, key = JSON.stringify([question, (S.audio || []).map((a) => [a.id, a.name, a.triggers, a.hidden])]);
  // (2026-12-26) this runs each time the part is drawn, so it only asks (askStudio, never call), and the answer to the same question is kept
  const d = SFX_ASKED.key === key ? SFX_ASKED.answer : await askStudio("audio/suggest", question).catch((e) => { failed = String(e?.message || e || "the request failed"); return null; });
  if (!failed) { SFX_ASKED.key = key; SFX_ASKED.answer = d; }
  if (!list.isConnected) return;
  if (failed) { list.classList.add("muted"); list.textContent = `Couldn't look for suggested sounds: ${failed}`; list.onclick = null; return; }
  const xs = d?.suggestions || [], full = (ed.st.sfx || []).length >= 12;
  list.classList.toggle("muted", !xs.length);
  list.innerHTML = xs.length ? xs.map((x, k) => `<div class="sfx-sug-row" data-k="${k}"><span class="grow">On “${esc(short(x.word, 24))}” <span class="muted">${Number.isFinite(x.at) ? `at ${secs(x.at)} s` : `(word ${x.n + 1})`}</span>: <b>${esc(x.name)}</b> <span class="muted">at ${x.volume} %</span></span>
      <button type="button" class="ghost small icon-only sfx-sug-play" data-tip="Listen" aria-label="Listen">▶</button>
      <button type="button" class="ghost small sfx-sug-add" ${full ? `disabled data-tip="A scene has at most 12 sounds"` : ""}>＋ Add</button></div>`).join("")
    : "No sound effect's trigger words are said in this scene.";
  list.onclick = (e) => {
    const r = e.target.closest(".sfx-sug-row"), x = r && xs[Number(r.dataset.k)];
    if (!x) return;
    if (e.target.closest(".sfx-sug-play")) { const a = audioOf(x.audio); if (a) playToggle(`sug:${x.audio}`, audUrl(a), { btn: e.target.closest(".sfx-sug-play"), group: $$(".sfx-sug-play", box), tag: "sfx", volume: x.volume }); return; }
    if (e.target.closest(".sfx-sug-add") && (ed.st.sfx || []).length < 12) {
      ed.st.sfx = [...(ed.st.sfx || []), { audio: x.audio, when: x.when, ...(x.volume !== 100 ? { volume: x.volume } : {}) }];
      changed(); ed.redraw();
    }
  };
}
function wireSfx(root, ed, needs, changed) {
  const box = $(".sfx-box", root), st = ed.st;
  if (!box) return;
  sfxSuggest(box, ed, changed);
  box.addEventListener("click", (e) => {
    const r = e.target.closest(".sfx-row"), i = r ? Number(r.dataset.i) : -1;
    if (e.target.closest(".sfx-play") && r) { const a = audioOf($(".sfx-aud", r).value); if (!a) return; playToggle(`sfx:${i}:${a.id}`, audUrl(a), { btn: e.target.closest(".sfx-play"), group: $$(".sfx-play", box), tag: "sfx", volume: Number($(".sfx-vol", r).value) || 100 }); return; }
    if (ed.ro) return;
    if (e.target.closest(".sfx-add")) { const a = sfxAudio()[0]; st.sfx = [...(st.sfx || []), { audio: a.id, when: "start" }]; changed(); ed.redraw(); return; }
    if (e.target.closest(".sfx-del") && r) { st.sfx = st.sfx.filter((_, k) => k !== i); changed(); ed.redraw(); return; }
    if (e.target.closest(".sfx-reset")) { st.sfx = JSON.parse(JSON.stringify(ed.base.sfx || [])); changed(); ed.redraw(); }
  });
  box.addEventListener("input", (e) => {
    const r = e.target.closest(".sfx-row");
    if (!r || ed.ro) return;
    e.stopPropagation();
    const i = Number(r.dataset.i), x = { ...st.sfx[i] };
    x.when = $(".sfx-when", r).value; x.audio = $(".sfx-aud", r).value;
    const off = $(".sfx-off", r).value, vol = $(".sfx-vol", r).value;
    if (off === "" || Number(off) === 0) delete x.offset; else x.offset = Math.max(-5, Math.min(30, Number(off)));
    if (vol === "" || Number(vol) === 100) delete x.volume; else x.volume = Math.max(0, Math.min(300, Number(vol)));
    st.sfx = st.sfx.map((y, k) => k === i ? x : y);
    changed();
  });
}
// When each SFX plays (seconds into the scene), from the moments the scene was drawn with (sceneDoc → events).
function sfxTimes(events, sfx) {
  return (sfx || []).map((x) => { const t0 = events?.[x.when]; return Number.isFinite(t0) ? { audio: x.audio, at: Math.max(0, Math.round((t0 + (Number(x.offset) || 0)) * 100) / 100), ...(x.volume != null ? { volume: x.volume } : {}) } : null; })
    .filter((x) => x && (S.audio || []).some((a) => a.id === x.audio));
}
// Before a build, the page tells the studio when every studio-made scene's SFX play (it alone knows the moments).
async function sendSfxTimes(r) {
  const clips = {}, camera_notes = {}, missed = [], voices = {};
  for (const c of r.clips || []) {
    const p = sceneParts(r, c);
    if (!p) { if ((c.voice_more || []).length || c.voice_times) voices[c.id] = voiceChain(c).filter((x) => (S.audio || []).some((a) => a.id === x.audio)); continue; }   // (2026-12-08) not drawn by a template: its pieces one after another
    await svgChars([...elementSvgs(p.settings), ...svgPlace(p.content.place), ...(p.content.switchUrls || []), ...(p.content.viewChars || []).flatMap((v) => Object.values(v || {}))]);
    const sfx = p.settings.sfx || [], doc = sceneDoc(p.slots, p.settings, { ...p.content, chars: await svgChars(p.content.chars || []), things: await svgChars(p.content.things || []) }, { duration: p.duration });   // drawn as the render draws it (rigged parts known: their movements' sounds)
    const times = [...sfxTimes(doc.events, sfx), ...doc.moveSfx.filter((x) => (S.audio || []).some((a) => a.id === x.audio))].slice(0, 48);   // the template's, then its pictures' movements'
    const cm = doc.camMiss, note = cm ? `The camera's moment “${cm.when}” isn't in this scene, so it started at ${Math.round(cm.used * 100) / 100} s instead.` : "";
    if (note || c.camera_note) { camera_notes[c.id] = note; if (note) missed.push(clipLabel(c, (r.clips || []).indexOf(c))); }
    if ((doc.voices || []).length || c.voice_times) voices[c.id] = (doc.voices || []).filter((x) => (S.audio || []).some((a) => a.id === x.audio));   // (2026-12-08) its voice pieces after the first
    if (!times.length && !c.sfx_times) continue;
    clips[c.id] = times;
  }
  if (Object.keys(clips).length || Object.keys(camera_notes).length || Object.keys(voices).length) await call("POST", `reels/${r.id}/sfx-times`, { clips, ...(Object.keys(camera_notes).length ? { camera_notes } : {}), ...(Object.keys(voices).length ? { voices } : {}) }).catch(() => null);
  if (missed.length) Object.keys(WARN_CACHE).forEach((k) => delete WARN_CACHE[k]);   // (its note shows in the video's ⚠)
}

/**
 * (2026-12-28) Plays timed sounds on the page (a preview, the 3D scene maker's ▶), from `from` seconds in: [{audio, at, volume?, secs?, loop?, skip?}],
 * as the video will have them: one with secs stops after that long (softly), a looping one goes round for that long with soft ends, skip is where in its
 * sound a loop already was. → stop(): stops them all at once.
 */
function sfxPlay(list = [], from = 0) {
  const on = [];
  for (const x of list) {
    const a0 = audioOf(x.audio), secs = Number(x.secs) || 0, gone = from - x.at; if (!a0 || (secs && gone >= secs)) continue;
    const one = { x }; on.push(one);
    one.t = setTimeout(() => {
      const a = new Audio(audUrl(a0)), loud = Math.min(1, (x.volume ?? 100) / 100), began = performance.now() - Math.max(0, gone) * 1000, ins = x.loop ? 0.15 : 0, outs = x.loop ? 0.3 : 0.15;
      a.loop = !!x.loop; a.volume = ins ? 0 : loud; one.a = a;
      const at = (Number(x.skip) || 0) + Math.max(0, gone); if (at) a.addEventListener("loadedmetadata", () => { a.currentTime = a.loop && a.duration ? at % a.duration : Math.min(at, a.duration || at); }, { once: true });
      a.play().catch(() => {});
      if (secs) one.fade = setInterval(() => { const s = (performance.now() - began) / 1000; if (s >= secs) { a.pause(); clearInterval(one.fade); return; } a.volume = loud * Math.max(0, Math.min(1, ins ? s / ins : 1, (secs - s) / outs)); }, 40);
    }, Math.max(0, -gone) * 1000);
  }
  return () => on.splice(0).forEach((o) => { clearTimeout(o.t); clearInterval(o.fade); o.a?.pause(); });
}
