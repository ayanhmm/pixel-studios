// ---- One template, on a page of its own (/template/<id>; /template/new, or new~<id> to start from a copy):
// the slots and their settings on the left, the preview in the middle, what it needs on the right.
const TPED = { id: "", st: null, dirty: false, slot: "layout", tab: "part", btab: "needs", solo: false };
// ✨ A template's instructions written from it: what it's for, what a scene needs, who's in it and how each stands and
// moves, then every part with this template's values (what a renderer or an agent needs to make a scene with it).
function autoInstructions(st, needs) {
  const nd = { ...needs, ...(Array.isArray(st.cast?.characters) ? { characters: st.cast.characters.length } : {}), ...(st.needs_own || {}) };
  const lines = [`Template “${st.name}”.${st.note ? " " + st.note.trim() : ""}`, `A scene made with it needs: ${needsText(nd)}.`];
  const cs = st.cast?.characters;
  if (Array.isArray(cs) && cs.length) lines.push(`Cast: ${cs.length} character${cs.length === 1 ? "" : "s"} (the first speaks). ` + cs.map((c, i) => `Character ${i + 1}: ${[Number.isFinite(c.x) ? `${c.x}% across` : "", Number.isFinite(c.size) ? `${c.size}% of the frame's height` : "", c.lift ? `raised ${c.lift}%` : "", c.flip ? "facing the other way" : "", Number.isFinite(c.delay) ? `comes in after ${c.delay} s` : "", c.block ? `moves as “${blockOf(c.block)?.name || c.block}”` : "", (c.moves || []).length ? `also does ${c.moves.map((m) => movementOf(m)?.name || m).join(", ")}` : ""].filter(Boolean).join(", ") || "as the template says"}.`).join(" "));
  const th = st.cast?.things;
  if (th) lines.push(`Things: ${[th.size ? `${th.size}% of their usual size` : "", Number.isFinite(th.max) ? `at most ${th.max}` : ""].filter(Boolean).join(", ") || "as the Things part says"}${(th.items || []).some((x) => Object.keys(x || {}).length) ? "; " + th.items.map((x, i) => Object.keys(x || {}).length ? `thing ${i + 1}: ${[Number.isFinite(x.x) ? `${x.x}% across` : "", Number.isFinite(x.y) ? `${x.y}% down` : "", Number.isFinite(x.size) ? `${x.size}% wide` : "", x.move ? x.move : "", Number.isFinite(x.delay) ? `in after ${x.delay} s` : ""].filter(Boolean).join(", ")}` : "").filter(Boolean).join("; ") : ""}.`);
  lines.push("", "The parts, in order:", tplInstr(st.slots, st.settings));
  return lines.join("\n").slice(0, 6000);
}
// Movements a cast member does while it comes in, goes out or moves along its path: [{movement, from, to}] (seconds).
function phaseMoves(o, delay, enterSecs, D, ctx = null, key = "") {
  const out = [], add = (ids, from, to) => (ids || []).forEach((m) => out.push({ movement: m, from: Math.max(0, from), to: Math.max(from + 0.2, to) }));
  const en = o.enter?.style && o.enter.style !== "block" ? Number(o.enter.duration) || 0.7 : enterSecs;
  add(o.enter?.moves, delay, delay + en);
  if (o.exit?.style) { const du = Number(o.exit.duration) || 0.6, at = Number(o.exit.at) || 0; add(o.exit.moves, D - at - du, D - at); }
  if ((o.path?.points || []).length >= 2) { const st = o.path.start ?? delay, du = Number(o.path.duration) || 4; add(o.path.moves, st, (o.path.mode || "once") === "once" ? st + du : D); }
  // its actions (2026-12-01): a movement once, at a moment of the scene (as an SFX's when, + offset); each one's moment
  // is "action:<key>.<n>", so a sound, or another's action (a reaction), can follow it
  // (2026-12-08) also "actionend:<key>.<n>" (when it has played once), and prev:start / prev:end: its previous action's
  // start or end (the first action: when it's fully in)
  (o.actions || []).forEach((a, n) => {
    const pv = /^prev:(start|end)$/.exec(a.when || ""), when = pv ? (n ? `${pv[1] === "end" ? "actionend" : "action"}:${key}.${n - 1}` : `in:${key}`) : a.when;
    const t = ctx?.at(when, a.offset);
    if (t == null) return;
    if (key) { ctx.EV[`action:${key}.${n}`] = t; ctx.EV[`actionend:${key}.${n}`] = t + actionSecs(a.move); }
    out.push({ movement: a.move, from: t, to: t });
  });
  return out;
}
// How long a movement takes played once (an action): its longest step, with its delay and phase (2026-12-08)
const actionSecs = (id) => Math.max(0.2, ...(movementOf(id)?.steps || []).map((s) => { const v = Number(s.speed) || 1, dur = Number(s.duration) > 0 ? Number(s.duration) : s.kind === "keys" ? 1.2 : s.kind === "show" ? 1.5 : Number(OWN_MOVES[s.kind]?.(1)?.[1]) || 1, d = dur / v;
  return (Number(s.delay) || 0) + ((Number(s.phase) || 0) % 1) * d + d; }));
// The cast's ways in and out (keyframes on their own properties, so they add to the rest).
const CAST_ENTER = { fade: "from{opacity:0}to{opacity:1}", pop: "0%{scale:0}70%{scale:1.12}100%{scale:1}", zoom: "from{scale:1.8;opacity:0}to{scale:1;opacity:1}",
  "from-left": "from{translate:-260% 0}to{translate:0 0}", "from-right": "from{translate:260% 0}to{translate:0 0}", "from-top": "from{translate:0 -180%}to{translate:0 0}",
  "from-bottom": "from{translate:0 180%}to{translate:0 0}", spin: "from{rotate:-360deg;scale:0}to{rotate:0deg;scale:1}", none: "", appear: "from{opacity:0}to{opacity:1}",
  bounce: "0%{translate:0 -170%}55%{translate:0 0}70%{translate:0 -14%}85%{translate:0 0}93%{translate:0 -4%}100%{translate:0 0}", flip: "from{rotate:y 90deg;opacity:0}to{rotate:y 0deg;opacity:1}",
  blur: "from{filter:blur(14px);opacity:0}to{filter:blur(0);opacity:1}", swing: "0%{rotate:-28deg;opacity:0}55%{rotate:9deg;opacity:1}80%{rotate:-3deg}100%{rotate:0deg}", grow: "from{scale:.55;opacity:0}to{scale:1;opacity:1}",
  "wipe": "from{clip-path:inset(0 100% 0 0)}to{clip-path:inset(0 0 0 0)}" };
const CAST_EXIT = { fade: "from{opacity:1}to{opacity:0}", shrink: "from{scale:1}to{scale:0}", "to-left": "from{translate:0 0}to{translate:-260% 0}", "to-right": "from{translate:0 0}to{translate:260% 0}",
  "to-top": "from{translate:0 0}to{translate:0 -180%}", "to-bottom": "from{translate:0 0}to{translate:0 180%}", spin: "from{rotate:0deg;scale:1}to{rotate:360deg;scale:0}",
  flip: "from{rotate:y 0deg;opacity:1}to{rotate:y 90deg;opacity:0}", blur: "from{filter:blur(0);opacity:1}to{filter:blur(14px);opacity:0}", fall: "from{translate:0 0;rotate:0deg}to{translate:0 170%;rotate:28deg}",
  "pop-out": "0%{scale:1}30%{scale:1.15}100%{scale:0}", wipe: "from{clip-path:inset(0 0 0 0)}to{clip-path:inset(0 0 0 100%)}" };
const ENTER_NAMES = [["block", "As its block does"], ["none", "Already there"], ["fade", "Fade in"], ["pop", "Pop in"], ["zoom", "Zoom in"], ["from-left", "Slide in from the left"], ["from-right", "Slide in from the right"], ["from-top", "Drop in from the top"], ["from-bottom", "Rise in from the bottom"], ["spin", "Spin in"], ["bounce", "Drop in and bounce"], ["flip", "Flip in"], ["blur", "Come into focus"], ["swing", "Swing in"], ["grow", "Grow in"], ["wipe", "Wipe in"]];
const EXIT_NAMES = [["", "Stays to the end"], ["fade", "Fade out"], ["shrink", "Shrink away"], ["to-left", "Slide out to the left"], ["to-right", "Slide out to the right"], ["to-top", "Fly out of the top"], ["to-bottom", "Drop out of the bottom"], ["spin", "Spin away"], ["flip", "Flip away"], ["blur", "Blur away"], ["fall", "Fall over and out"], ["pop-out", "Pop away"], ["wipe", "Wipe away"]];
// How a way in, way out or path speeds up and slows down ("" = as each one does).
const EASE_NAMES = [["", "Smooth"], ["linear", "Steady"], ["springy", "Springy"], ["gentle", "Gentle"], ["snappy", "Snappy"]];
const EASES = { linear: "linear", springy: "cubic-bezier(.34,1.56,.64,1)", gentle: "ease-in-out", snappy: "cubic-bezier(.7,0,.2,1)" };
// Ready-made paths across the frame (x across, y up for characters / down for things, in %).
const PATH_PRESETS = { across: ["Walk across", [{ x: 10, y: 0 }, { x: 90, y: 0 }]], back: ["There and back", [{ x: 25, y: 0 }, { x: 75, y: 0 }, { x: 25, y: 0 }]],
  zigzag: ["Zigzag", [{ x: 15, y: 10 }, { x: 35, y: 30 }, { x: 55, y: 10 }, { x: 75, y: 30 }, { x: 90, y: 10 }]], circle: ["Circle", [{ x: 50, y: 10 }, { x: 70, y: 22 }, { x: 70, y: 42 }, { x: 50, y: 54 }, { x: 30, y: 42 }, { x: 30, y: 22 }, { x: 50, y: 10 }]],
  hop: ["Hop", [{ x: 40, y: 0 }, { x: 45, y: 18 }, { x: 50, y: 0 }, { x: 55, y: 18 }, { x: 60, y: 0 }]] };
// A template's cast (2026-11-30): how many characters it shows (0 to 3, or as its layout says), and for each its place
// across the frame, how high it stands, its size, which way it faces, when it comes in, and its own move (another
// Characters block: the first talks while the second waves); and its things: how big, and at most how many.
const castText = (cast, needs) => { const n = Array.isArray(cast?.characters) ? cast.characters.length : needs.characters; return `${n || "no"} character${n === 1 ? "" : "s"}${cast?.things ? " · things set" : ""}`; };
function castPanel(st, ro, needs, ui = TPED, resetLabel = st.cast ? "↺ The whole cast as its blocks say" : "", which = "element") {
  const cs = st.cast?.characters, n = Array.isArray(cs) ? cs.length : null, nC = n ?? needs.characters, d = ro ? "disabled" : "", charBlocks = TPL().blocks.filter((b) => b.kind === "character");
  const th = st.cast?.things || {}, nT = Number.isFinite(th.count) ? th.count : Number.isFinite(th.max) ? th.max : 3, items = th.items || [];
  const thBlocks = TPL().blocks.filter((b) => b.kind === "things");
  // (2026-12-08) the Staging part's Cast tab: how many characters and things, and where unplaced things go
  if (which === "cast") return `<div class="cast-box"><div class="muted" style="font-size:12px;margin:6px 0 8px">${ui.isScene ? "Who and what is in this scene. Each one's picture: Element-wise → Picture." : "Who and what is in a scene made with this template. Scenes give the pictures (their Images)."} Where each one ends up: Layers; how each comes in, moves and goes out: Element-wise.</div>
    <div class="ss-grid"><label>Characters</label><select class="cast-n" ${d}><option value="" ${n == null ? "selected" : ""}>As its layout says (${needs.characters})</option>${Array.from({ length: MAX_CHARS + 1 }, (_, k) => `<option value="${k}" ${n === k ? "selected" : ""}>${k || "None"}</option>`).join("")}</select>
      <label>Things</label><select class="cast-nt" ${d}>${Array.from({ length: MAX_THINGS + 1 }, (_, k) => `<option value="${k}" ${nT === k ? "selected" : ""}>${k || "None"}</option>`).join("")}</select>
      <label>Things not placed ${help("Where a thing goes until you place it yourself (Staging → Layers): in the corners, beside the character, one big in the middle, in a row, or spread out.")}</label><select class="cast-thblk" ${d}>${thBlocks.map((x) => `<option value="${esc(x.id)}" ${st.slots.things === x.id ? "selected" : ""}>${esc(x.name)}</option>`).join("")}</select></div>
    ${resetLabel && !ro ? `<button type="button" class="ghost small cast-reset" style="margin-top:10px">${resetLabel}</button>` : ""}</div>`;
  const members = [...Array.from({ length: nC }, (_, i) => [`c${i}`, `👤 Character ${i + 1}${i === 0 ? " (speaks)" : ""}`]), ...Array.from({ length: nT }, (_, i) => [`t${i}`, `◆ Thing ${i + 1}`])];
  if (!members.some(([k]) => k === ui.ctab)) ui.ctab = members[0]?.[0] || "";
  const who = ui.ctab, kindOf = who[0] === "c" ? "char" : who[0] === "t" ? "thing" : "";
  const slotType = kindOf ? ui.picType?.(kindOf, Number(who.slice(1))) || "" : "";   // its picture's type: only those movements are offered
  // (2026-12-08, owner) Motion = where it goes over time; Moves = what its body does. Each setting in one place only.
  // Its place, size, turn and see-through are in Layers (the old Where tab is gone), its parts' Visibility too.
  const COMPS = { char: [["motion", "⇄ Motion"], ["moves", "↻ Moves"]], thing: [["motion", "⇄ Motion"], ["moves", "↻ Moves"]] };
  const GROUPS = { char: { motion: ["when", "inout", "path"], moves: ["move", "mvs", "during", "acts", "parts"] }, thing: { motion: ["when", "inout", "path"], moves: ["look", "mvs", "during", "acts", "parts"] } };
  const SEC = { when: "◷ When it comes in, which way it looks", inout: "⇄ How it comes in and goes out", path: "↝ Moving across the frame", move: "▶ Its usual way of moving (block)",
    mvs: "↻ Movements all through the scene", during: "⏯ Movements only while it comes in, goes out or moves across", acts: "⚡ Actions: a movement once, at a moment", parts: "✋ Parts that go or appear at a moment", look: "✦ How it keeps moving" };
  const open = (ui.cOpen ||= {});
  const key = kindOf === "char" ? `characters.${who.slice(1)}` : `things.${who.slice(1)}`;
  const moments = kindOf ? phaseMoments(st, needs, ui, key) : [], partMoments = kindOf ? actionMoments(st, needs, ui, key, 0) : [];
  // its actions (2026-12-01; grouped moments 2026-12-08): a movement played once, starting at a moment, plus seconds
  const actions = (o) => { const acts = o.actions || [], mvs = (S.movements || []).filter((m) => !m.action && (!slotType || moveType(m) === slotType));
    return `<div class="muted" style="font-size:12px;margin-bottom:6px">Movements it does once, each starting at a moment: a sword chop on a word, a recoil just after the other's strike, a bow when its previous action ends. ${help("Each plays its movement once (a keys movement like a strike suits it best). Starts: a moment of this one (its previous action ends, it's fully in…), of the scene (its start, a word), or of another character or thing (it comes in, its action starts or ends: a reaction). Plus seconds moves it later (minus: earlier). A sound can follow an action too (Sound → SFX).")}</div>
      ${acts.map((a, k) => { const groups = actionMoments(st, needs, ui, key, k), known = groups.some(([, xs]) => xs.some(([w]) => w === a.when));
        return `<div class="act-row" data-k="${k}"><span class="act-n muted">${k + 1}</span><select class="act-mv" ${d} aria-label="Movement">${mvs.some((m) => m.id === a.move) ? "" : `<option value="${esc(a.move)}" selected>${esc(movementOf(a.move)?.name || a.move)}</option>`}${moveOptions(mvs, slotType, a.move)}</select>
        <label class="act-l">Starts <select class="act-when" ${d} aria-label="When it starts">${known ? "" : `<option value="${esc(a.when)}" selected>${esc(a.when)}</option>`}${groups.map(([g, xs]) => `<optgroup label="${esc(g)}">${xs.map(([w, l]) => `<option value="${esc(w)}" ${a.when === w ? "selected" : ""}>${esc(l)}</option>`).join("")}</optgroup>`).join("")}</select></label>
        <label class="mo-n">plus <input type="number" class="act-off" min="-5" max="30" step="0.1" value="${a.offset ?? 0}" ${d} title="Seconds after that moment (before it: minus)"> s</label>${ro ? "" : `<button type="button" class="mini-btn act-del" data-k="${k}" aria-label="Take it off">✕</button>`}</div>`; }).join("") || `<div class="muted" style="font-size:12px">No actions.</div>`}
      ${ro || acts.length >= 6 || !mvs.length ? "" : `<button type="button" class="ghost small act-add" style="margin-top:6px">＋ An action</button>`}`; };
  // (2026-12-08, owner: the clip editor's Images tab is merged in) a scene's pop-up shows each one's own picture first:
  // its picture, variant, look and how it goes on across the cut (saved on the scene at once, as before)
  // (2026-12-24, owner: "I do not like how the element-wise page looks") its picture's own tabs (PIC_TABS, editors/scene-pictures.js)
  // stand in this one row beside Motion and Moves: there were two rows of tabs, both starting with Picture
  const picTabs = ui.isScene && kindOf ? PIC_TABS[who[0]] : [], comps = [...picTabs, ...(COMPS[kindOf] || [])];
  if (comps.length && !comps.some(([k]) => k === ui.ccomp)) ui.ccomp = comps[0][0];
  // movements done during a phase (coming in, going out, moving across): chips and a menu to add one
  const phase = (o, ph, word) => { const ids = o[ph]?.moves || [], can = ph === "path" ? (o.path?.points || []).length >= 2 : ph === "exit" ? !!o.exit?.style : true;
    return `<div class="ph-moves" data-phase="${ph}"><span class="ph-l">${word}</span>
      <div class="row" style="gap:6px;flex-wrap:wrap;margin-top:4px">${ids.map((m, k) => `<span class="tag-chip">${esc(movementOf(m)?.name || m)}${ro ? "" : ` <button type="button" class="mini-btn ph-del" data-k="${k}" aria-label="Take it off">✕</button>`}</span>`).join("") || `<span class="muted" style="font-size:12px">none</span>`}
        ${ro || ids.length >= 4 ? "" : can ? `<select class="ph-add" style="width:auto"><option value="">＋ A movement…</option>${moveOptions((S.movements || []).filter((m) => !m.action && !ids.includes(m.id)), slotType)}</select>` : `<span class="muted" style="font-size:12px">(${ph === "exit" ? "set how it goes out first: Motion" : "give it a path first: Motion"})</span>`}</div></div>`; };
  const during = (o) => `<div class="muted" style="font-size:12px;margin-bottom:6px">Movements it does only during one part of its motion: legs swinging while it walks in, waving as it goes out, wings flapping as it flies across. ${help("From Catalog → Templates → Movements (made of steps). They move only the parts its drawing has. Set how it comes in, goes out and moves across in Motion.")}</div>
      ${phase(o, "enter", "While it comes in")}${phase(o, "exit", "While it goes out")}${phase(o, "path", "While it moves across")}`;
  const easeSel = (cls, v) => `<select class="${cls}" ${d} style="width:auto" title="How it speeds up and slows down">${EASE_NAMES.map(([k, l]) => `<option value="${k}" ${(v || "") === k ? "selected" : ""}>${l}</option>`).join("")}</select>`;
  const num = (cls, min, max, step, v, ph, label, unit) => `<label>${label} <input type="number" class="${cls}" min="${min}" max="${max}" step="${step}" value="${v ?? ""}" placeholder="${ph}" ${d}> ${unit}</label>`;
  const inout = (o, blockWay = "") => `<div class="mo-field"><label class="mo-l">Comes in</label><select class="mo-en" ${d}>${ENTER_NAMES.map(([k, l]) => `<option value="${k}" ${(o.enter?.style || "block") === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        ${o.enter?.style && !["block", "none"].includes(o.enter.style) ? `<div class="mo-sub">${num("mo-en-d", 0.1, 10, 0.1, o.enter?.duration, "0.7", "Takes", "s")}<label>Speed ${easeSel("mo-en-e", o.enter?.ease)}</label></div>` : blockWay}${phaseMomentField("mo-en", o.enter, moments, d, "Comes in on")}</div>
      <div class="mo-field" style="margin-top:10px"><label class="mo-l">Goes out</label><select class="mo-ex" ${d}>${EXIT_NAMES.map(([k, l]) => `<option value="${k}" ${(o.exit?.style || "") === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        ${o.exit?.style ? `<div class="mo-sub">${num("mo-ex-at", 0, 60, 0.1, o.exit?.at, "0", "Starts", "s before the end")}${num("mo-ex-d", 0.1, 10, 0.1, o.exit?.duration, "0.6", "Takes", "s")}<label>Speed ${easeSel("mo-ex-e", o.exit?.ease)}</label></div>${phaseMomentField("mo-ex", o.exit, moments, d)}` : ""}</div>`;
  const pathPart = (o, yWord) => { const p = o.path || {}, pts = p.points || [];
    return `<div class="mo-field"><label class="mo-l">Path ${help(`A path it moves along while the scene plays: points across (x) and ${yWord} (y), in % of the frame. Once (it stays at the end), over and over (from the last point it glides back to the first), or there and back.`)}</label><select class="mo-pa" ${d}><option value="">None: it stays where it stands</option>${[["once", "Once"], ["loop", "Over and over"], ["pingpong", "There and back"]].map(([k, l]) => `<option value="${k}" ${pts.length >= 2 && (p.mode || "once") === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        ${pts.length >= 2 ? `<div class="mo-sub">${num("mo-pa-d", 0.1, 60, 0.1, p.duration ?? 4, "4", "Takes", "s")}${num("mo-pa-s", 0, 60, 0.1, p.start, "when in", "From", "s")}<label>Speed ${easeSel("mo-pa-e", p.ease)}</label>
          <label class="check" style="margin:0" title="It turns to face the way it's going (it's mirrored while it moves left)"><input type="checkbox" class="mo-pa-f" ${p.face ? "checked" : ""} ${d}> Faces the way it goes</label>${Object.values(ADDONS).some((a) => a.castPathFields?.()) ? `
          <label class="check" style="margin:0" title="One smooth curve through its points, at an even pace (the motion effects add-on)"><input type="checkbox" class="mo-pa-c" ${p.curve === "smooth" ? "checked" : ""} ${d}> Smooth curve</label>
          <label class="check" style="margin:0" title="It turns with the curve, like a paper plane (with Smooth curve)"><input type="checkbox" class="mo-pa-t" ${p.turn && p.curve === "smooth" ? "checked" : ""} ${d || (p.curve === "smooth" ? "" : "disabled")}> Turns along the way</label>` : ""}</div>${phaseMomentField("mo-pa", p, moments, d)}` : ""}</div>
      ${pts.length >= 2 ? `<div class="row" style="gap:4px;flex-wrap:wrap;margin:6px 0">${ro ? "" : Object.entries(PATH_PRESETS).map(([k, [l]]) => `<button type="button" class="ghost small mo-pre" data-pre="${k}">${l}</button>`).join("")}</div>
        <div class="mo-pts">${pts.map((q, k) => `<div class="mo-pt" data-k="${k}"><span class="muted">${k + 1}</span><label>across <input type="number" class="mo-px" min="-150" max="250" step="1" value="${q.x}" ${d}></label><label>${yWord} <input type="number" class="mo-py" min="-150" max="250" step="1" value="${q.y}" ${d}></label>${ro || pts.length <= 2 ? "" : `<button type="button" class="mini-btn mo-pt-del" aria-label="Remove this point">✕</button>`}</div>`).join("")}</div>
        ${ro || pts.length >= 8 ? "" : `<button type="button" class="ghost small mo-pt-add">＋ A point</button>`}` : ""}`; };
  const mvsPart = (o, cls) => `<div class="muted" style="font-size:12px;margin-bottom:6px">Movements it does all through the scene, on top of its picture's own. Only while coming in, going out or moving across: the next section.</div>
        <div class="row" style="gap:6px;flex-wrap:wrap">${(o.moves || []).map((m, k) => `<span class="tag-chip">${esc(movementOf(m)?.name || m)}${ro ? "" : ` <button type="button" class="mini-btn ${cls}-mv-del" data-k="${k}" aria-label="Take it off">✕</button>`}</span>`).join("") || `<span class="muted" style="font-size:12px">None of its own.</span>`}
        ${ro || (o.moves || []).length >= 6 ? "" : `<select class="${cls}-mv-add" style="width:auto"><option value="">＋ A movement…</option>${moveOptions((S.movements || []).filter((m) => !m.action && !(o.moves || []).includes(m.id)), slotType)}</select>`}</div>`;
  // (2026-12-09) its pose: a ready one from Catalog → Templates → Poses, held under its movements (else its picture's own)
  const posePart = (o) => { const ps = (S.poses || []).filter((q) => !slotType || moveType(q) === slotType);
    return `<div class="row" style="gap:6px;margin-top:10px;font-size:13px" data-tip="Holds its arms, legs and head at a ready pose's angles; its movements still play over it. Parts its picture hasn't got stay as drawn.">🧍 Pose <select class="cc-pose" ${d} style="width:auto"><option value="">Its picture's own (or none)</option>${ps.map((q) => `<option value="${esc(q.id)}" ${o.pose === q.id ? "selected" : ""}>${esc(q.name)}${slotType ? "" : ` (${moveType(q) === "3d" ? "3D" : "2D"})`}</option>`).join("")}${o.pose && !ps.some((q) => q.id === o.pose) ? `<option value="${esc(o.pose)}" selected>${esc(poseOf(o.pose)?.name || o.pose)} (doesn't fit)</option>` : ""}</select></div>`; };
  const secs = {}, comp = (k, html) => { secs[k] = html; return ""; };   // each part's fields, put in its tab's collapsible section below
  const groups = () => Object.entries(GROUPS[kindOf] || {}).map(([g, ks]) => `<div class="cc-comp" data-comp="${g}" ${ui.ccomp === g ? "" : "hidden"}>${ks.filter((k) => secs[k] != null).map((k) =>
    `<details class="cc-sec" data-sec="${k}" ${open[k] ? "open" : ""}><summary>${SEC[k]}</summary><div class="cc-sec-b">${secs[k]}</div></details>`).join("")}</div>`).join("");
  let body = "";
  if (kindOf === "char") { const i = Number(who.slice(1)), c = cs?.[i] || {}, cur = c.block || st.slots.character, b = blockOf(cur);
    body = `<div class="cast-c" data-cc="${i}">` + comp("when", `<div class="ss-grid"><label>Comes in after</label><span class="row" style="gap:6px"><input type="number" class="cc-delay" min="0" max="30" step="0.1" value="${c.delay ?? ""}" placeholder="${(i * 0.25).toFixed(2)}" ${d} style="width:80px"> s from the scene's start</span>
        <label>Faces ${help("Which way it looks on screen: left or right whatever its place (a picture drawn looking left is mirrored to look right), or as it's drawn. Nothing is turned by itself. A scene's Images can say otherwise for one scene.")}</label><select class="cc-faces" ${d} style="width:auto">${FACES.map(([k, l]) => `<option value="${k}" ${(c.faces || "") === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>Talks ${help("Its mouth moves with the words. Only a character set to Yes talks (the one speaking in the scene); a narrator's voice alone moves no mouth.")}</label><select class="cc-talks" ${d} style="width:auto"><option value="" ${c.talks === undefined ? "selected" : ""}>Not said (stays quiet)</option><option value="yes" ${c.talks === true ? "selected" : ""}>Yes</option><option value="no" ${c.talks === false ? "selected" : ""}>No</option></select>
        <label>Lip sync ${help("On (the default): its mouth takes the shape of each sound. A drawing uses its mouth's lip-sync positions (Movable aspects: Lip sync A to X); one without them gets default shapes made from its own open and closed mouth. A 3D character uses its face's mouth shapes, or its jaw. Off: its mouth only opens and closes.")}</label><select class="cc-lipsync" ${d} style="width:auto"><option value="" ${c.lipsync !== false ? "selected" : ""}>On</option><option value="no" ${c.lipsync === false ? "selected" : ""}>Off</option></select></div>`)
      + comp("inout", inout(c)) + comp("path", pathPart(c, "raised"))
      + comp("move", `<div class="muted" style="font-size:12px;margin-bottom:6px">How this character moves once it's in: ${esc(kindNote("character"))} ${help("A way in set in Motion (Comes in) wins over a block that walks it in.")}</div>
        <div class="tpe-blocks">${charBlocks.map((x) => `<button type="button" class="tpe-blk cc-blk ${x.id === cur ? "on" : ""}" data-blk="${esc(x.id)}" ${ro ? "disabled" : ""} data-tip="${esc(x.note || "")}"><b>${esc(x.name)}</b><span class="muted">${x.builtin ? "built in" : "yours"}</span></button>`).join("")}</div>
        ${b && (b.settings || []).length ? `<div class="re-pane-h" style="margin-top:10px">${esc(b.name)}: its settings for this character</div>${blockSettingsFields(b, { ...(c.block ? {} : st.settings.character || {}), ...(c.settings || {}) }, "data-ccs", ro)}` : ""}`)
      + comp("mvs", mvsPart(c, "cc") + posePart(c)) + comp("during", during(c)) + comp("acts", actions(c)) + comp("parts", partTimesPart(c, ui.picRig?.("char", i) || [], partMoments, d, ro)) + groups() + `</div>`; }
  if (kindOf === "thing") { const i = Number(who.slice(1)), t = items[i] || {}, tb = blockOf(st.slots.things), own = (tb?.settings || []).filter((x) => THING_OWN.includes(x.key));
    const vals = { ...(st.settings.things || {}), ...(t.settings || {}) }, enterOwn = own.filter((x) => x.key === "enter"), lookOwn = own.filter((x) => x.key !== "enter");
    const blockWay = enterOwn.length ? `<div class="mo-sub" style="display:block">${blockSettingsFields({ ...tb, settings: enterOwn }, vals, "data-tis", ro)}<div class="muted" style="font-size:12px">The way in its block (“${esc(tb?.name || "?")}”) gives it, for this thing.</div></div>` : "";
    body = `<div class="cast-t" data-ti="${i}">` + comp("when", `<div class="ss-grid"><label>Comes in after</label><span class="row" style="gap:6px"><input type="number" class="ti-delay" min="0" max="30" step="0.1" value="${t.delay ?? ""}" ${d} placeholder="auto" style="width:80px"> s from the scene's start</span></div>`)
      + comp("inout", inout(t, blockWay)) + comp("path", pathPart(t, "down"))
      + comp("look", `<div class="ss-grid"><label>Keeps moving</label><select class="ti-move" ${d}><option value="">As its block (${esc(blockOf(st.slots.things) ? fillMove(st) : "?")})</option>${["still", "float", "sway", "wiggle", "breathe", "spin", "tilt", "pulse"].map((m) => `<option ${t.move === m ? "selected" : ""}>${m}</option>`).join("")}</select></div>
        ${lookOwn.length ? blockSettingsFields({ ...tb, settings: lookOwn }, vals, "data-tis", ro) : ""}`)
      + comp("mvs", mvsPart(t, "ti")) + comp("during", during(t)) + comp("acts", actions(t)) + comp("parts", partTimesPart(t, ui.picRig?.("thing", i) || [], partMoments, d, ro)) + groups()
      + `${Object.keys(t).length && !ro ? `<button type="button" class="ghost small ti-reset" style="margin-top:8px" data-tip="Everything set for this thing here and in Layers back to its block's">↺ All of this thing as its block</button>` : ""}</div>`; }
  const onPic = picTabs.some(([k]) => k === ui.ccomp);
  if (!kindOf) body = `<div class="muted">No characters or things: set how many in the Cast tab.</div>`;
  return `<div class="cast-box cast-side"><div class="cast-whos" role="group" aria-label="Which character or thing">${members.map(([k, l]) => whoCard(k, l, k === who, ui)).join("")}</div><div class="cast-main">
    ${comps.length ? tabBar(comps, ui.ccomp, { attr: "ccomp", cls: "imp-tabs tpe-itabs cast-tabs", label: "Its parts" }) : ""}
    <div class="cast-pane">${ui.isScene && kindOf ? `<div class="cast-pic" ${onPic ? "" : "hidden"}><div class="stp-host" data-nodirty data-host="pics" data-who="${esc(who)}"></div></div>` : ""}<div class="cast-own" ${onPic ? "hidden" : ""}>${body}</div></div></div></div>`;
}
// One character or thing to pick in Element-wise: its picture and name (a scene's), or its place in the cast (a template's).
function whoCard(k, label, on, ui) {
  return `<button type="button" class="cast-who ${on ? "on" : ""}" data-who="${k}" data-label="${esc(label)}" aria-pressed="${on}">${whoCardIn(k, label, ui)}</button>`;
}
function whoCardIn(k, label, ui) {
  const [icon, ...words] = label.split(" "), i = Number(k.slice(1)), p = ui.isScene ? ui.picShown?.(k[0] === "c" ? "char" : "thing", i) : null, place = words.join(" ");
  return `<span class="cast-who-pic ${ui.isScene && !p ? "none" : ""}">${p?.url ? `<img src="${esc(p.url)}" alt="">` : icon}</span><span class="cast-who-t"><b>${esc(p?.name || place.replace(" (speaks)", ""))}</b>${p ? `<span class="muted">${esc(place)}</span>` : ui.isScene ? `<span class="muted">No picture yet</span>` : / \(speaks\)$/.test(place) ? `<span class="muted">Speaks</span>` : ""}</span>`;
}
/** The cards again after a picture was chosen (it's saved at once, and the editor around it isn't drawn again). */
const whoCardsNow = (box, ui) => $$(".cast-who", box).forEach((b) => { b.innerHTML = whoCardIn(b.dataset.who, b.dataset.label, ui); });
const THING_OWN = ["enter", "amount", "backing", "backing_colour", "plays"];   // a Things block's settings each thing may set for itself
// (2026-12-08) the Staging part's tabs; (2026-12-19, owner) 📊 Explainer blocks joined them (a scene's own, from the explainer
// blocks add-on: it was a button in the clips editor's Scene tab)
const STAGE_TABS = [["cast", "Cast", "👥", "How many characters and things there are, and how they come in together"], ["layers", "Layers", "📐", "Where each one ends up, and which is in front (drag them on the screen)"],
  ["element", "Element-wise", "◎", "One character or thing at a time: how it comes in, moves and goes out"], ["xb", "Explainer blocks", "📊", "A scene's quizzes, timelines, charts, maps and Manim clips"]];
// (2026-12-08, owner: "in the staging>layers, allow deleting a layer/object aswell, make sure that syncs up with rest of the
// tabs") Deleting a character or thing: it goes with its place, moves, actions and Visibility; the ones after it move up
// (Character 3 becomes Character 2), and every moment naming them follows. A moment that named the deleted one (another's
// action "when Character 2 is in", a sound, the camera, a voice piece) starts when the scene starts instead, plus its same
// seconds (owner chose this over taking them off). The server does the same for anything left pointing past the cast.
const MEMBER_REF = /^(enter|in|exit|path|pathend|action|actionend|variant):(characters|things)\.(\d+)(\..*)?$/;
/** A moment after deleting kind.i: renumbered, "start" when it named the deleted one, else as it was. */
const refAfterDelete = (w, kind, i) => { const m = MEMBER_REF.exec(String(w ?? "")); if (!m || m[2] !== kind) return w; const n = Number(m[3]); return n === i ? "start" : n > i ? `${m[1]}:${kind}.${n - 1}${m[4] || ""}` : w; };
/** Renumber a {"characters.<n>": …} map's keys after deleting kind.i (the deleted one's entry goes). */
const keysAfterDelete = (map, kind, i) => Object.fromEntries(Object.entries(map || {}).flatMap(([k, v]) => { const [kd, n] = k.split("."); if (kd !== kind || n == null || !/^\d+$/.test(n)) return [[k, v]]; return +n === i ? [] : [[+n > i ? `${kind}.${+n - 1}` : k, v]]; }));
/** How many moments (actions of the others, sounds, the camera) start at kind.i: said in the delete's confirm. */
function refsToMember(st, kind, i) {
  const at = (w) => { const m = MEMBER_REF.exec(String(w ?? "")); return !!m && m[2] === kind && Number(m[3]) === i; };
  const others = [...(st.cast?.characters || []).filter((_, k) => !(kind === "characters" && k === i)), ...(st.cast?.things?.items || []).filter((_, k) => !(kind === "things" && k === i))];
  return others.flatMap(momentsOf).filter(at).length + (st.sfx || []).filter((x) => at(x.when)).length + (at(st.settings?.camera?.when) ? 1 : 0);
}
/** Take kind.i out of a template's (or a scene's draft) cast; renumbers what names the rest. Returns how many moments now start at the scene's start. */
function castDelete(st, needs, key) {
  const [kind, si] = key.split("."), i = Number(si);
  st.cast = { ...(st.cast || {}) };
  if (kind === "characters") {
    const n = Array.isArray(st.cast.characters) ? st.cast.characters.length : needs.characters;
    st.cast.characters = Array.from({ length: n }, (_, k) => st.cast.characters?.[k] || {});
    st.cast.characters.splice(i, 1);
  } else {
    const th = st.cast.things = { ...(st.cast.things || {}) }, n = Number.isFinite(th.count) ? th.count : Number.isFinite(th.max) ? th.max : 3;
    th.count = Math.max(0, n - 1);
    if (th.items) { th.items = [...th.items]; th.items.splice(i, 1); if (!th.items.length) delete th.items; }
  }
  let moved = 0;
  const fix = (o, f) => { if (!o || o[f] == null) return o; const w = refAfterDelete(o[f], kind, i); if (w === o[f]) return o; if (w === "start") moved++; return { ...o, [f]: w }; };
  st.cast.characters = Array.isArray(st.cast.characters) ? st.cast.characters.map((o) => memberMoments(o, (a) => fix(a, "when"))) : st.cast.characters;
  if (st.cast.things?.items) st.cast.things.items = st.cast.things.items.map((o) => memberMoments(o, (a) => fix(a, "when")));
  if (st.sfx) st.sfx = st.sfx.map((x) => fix(x, "when"));
  if (st.settings?.camera?.when) st.settings = { ...st.settings, camera: fix(st.settings.camera, "when") };
  return moved;
}
/** After a delete, Element-wise's "Showing" follows: the deleted one's pick goes, later ones move up. */
const showingAfterDelete = (ui, key) => { const [kind, si] = key.split("."), i = Number(si), p = kind === "characters" ? "c" : "t", w = ui.ctab || "";
  if (w[0] === p && /^\d+$/.test(w.slice(1))) { const n = Number(w.slice(1)); ui.ctab = n === i ? "" : n > i ? `${p}${n - 1}` : w; } };
/** What a delete can be undone back to: the cast, sounds and camera as they were. */
const castSnap = (st) => JSON.parse(JSON.stringify({ cast: st.cast ?? null, sfx: st.sfx ?? null, camera: st.settings?.camera ?? null }));
const castRestore = (st, snap) => { st.cast = snap.cast; if (snap.sfx == null) delete st.sfx; else st.sfx = snap.sfx; st.settings = { ...(st.settings || {}) }; if (snap.camera == null) delete st.settings.camera; else st.settings.camera = snap.camera; };
