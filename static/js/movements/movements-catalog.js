// ---- Movements (2026-11-30). Catalog → Templates → Movements keeps one shared set: the studio's own actions (talk,
// blink, nod, wave, walk, idle loops) and movements made of steps (a named part and one move each; several steps make a
// complex movement). ✎ Edit → Movements on a rigged picture picks from that set only: each with its own on/off, speed,
// amount, when and note; a new one goes into the catalog first, then onto the picture.
const MOVE_KIND_NAMES = { swing: "Swing", nod: "Nod", bob: "Bob up and down", pulse: "Pulse (grow a little)", spin: "Spin", blink: "Blink (squash)", glow: "Glow (fade in and out)", shake: "Shake", keys: "Keys (your own beats)", show: "Show a position (a face: laugh, angry…)" };
// Ready-made keys (2026-12-01), to start from: deg turns, x/y move (% of the part), at = how far through its cycle
const KEY_PRESETS = {
  strike: ["Strike (wind-up, fast hit, settle)", 1, [{ at: 0 }, { at: 0.35, deg: -50, ease: "out" }, { at: 0.5, deg: -60, ease: "snap" }, { at: 0.6, deg: 95, ease: "out" }, { at: 0.8, deg: 85 }, { at: 1 }]],
  overhead: ["Overhead swing (big)", 1.4, [{ at: 0 }, { at: 0.3, deg: -150 }, { at: 0.45, deg: -160, ease: "snap" }, { at: 0.6, deg: 40, ease: "out" }, { at: 1 }]],
  anticipate: ["Anticipate (back, then go)", 1, [{ at: 0 }, { at: 0.4, deg: -20 }, { at: 0.6, deg: 45, ease: "back" }, { at: 1 }]],
  knee: ["Knee bend (walk; phase 0.25 behind its thigh)", 0.8, [{ at: 0, deg: 5 }, { at: 0.3, deg: 50 }, { at: 0.55, deg: 5 }, { at: 1, deg: 5 }]],
  thigh: ["Thigh swing (walk)", 0.8, [{ at: 0, deg: -25 }, { at: 0.5, deg: 25 }, { at: 1, deg: -25 }]],
  stepbob: ["Step dip (part: whole; two steps a cycle)", 0.8, [{ at: 0, y: 0 }, { at: 0.25, y: 3 }, { at: 0.5, y: 0 }, { at: 0.75, y: 3 }, { at: 1, y: 0 }]],
  recoil: ["Recoil (hit back)", 0.8, [{ at: 0 }, { at: 0.1, deg: -15, x: -6, ease: "out" }, { at: 0.5, deg: -4, x: -2 }, { at: 1 }]],
  turnslow: ["Turn round slowly (part: whole, axis round)", 6, [{ at: 0, ease: "linear" }, { at: 1, deg: 360 }], { axis: "round" }],   // (2026-12-09)
  turnhold: ["Turn to face right and hold (part: whole, axis round)", 1.5, [{ at: 0 }, { at: 1, deg: 90 }], { axis: "round", hold: true }],
};
const KEY_EASE_NAMES = [["in-out", "smooth"], ["linear", "steady"], ["in", "speeding up"], ["out", "slowing down"], ["snap", "snap"], ["back", "overshoot"], ["ease", "ease"]];
const keyAngle = (k, f, label, ro, cls = "") => `<label class="${cls}">${label} <input type="number" class="mk-${f}" min="-360" max="360" step="5" value="${k[f] ?? 0}" ${ro ? "disabled" : ""}>°</label>`;
const keyRow = (k, ro) => `<div class="mf-key"><label>at <input type="number" class="mk-at" min="0" max="1" step="0.05" value="${k.at ?? 0}" ${ro ? "disabled" : ""}></label>${keyAngle(k, "deg", "turn", ro)}${keyAngle(k, "swing", "swing", ro, "mk-3d")}${keyAngle(k, "twist", "twist", ro, "mk-3d")}
    <label>x <input type="number" class="mk-x" min="-100" max="100" step="1" value="${k.x ?? 0}" ${ro ? "disabled" : ""}>%</label><label>y <input type="number" class="mk-y" min="-100" max="100" step="1" value="${k.y ?? 0}" ${ro ? "disabled" : ""}>%</label>
    <select class="mk-ease" ${ro ? "disabled" : ""} title="How it goes on to the next key">${KEY_EASE_NAMES.map(([v, l]) => `<option value="${v}" ${(k.ease || "in-out") === v ? "selected" : ""}>${l}</option>`).join("")}</select>${ro ? "" : `<button type="button" class="mini-btn mk-del" aria-label="Take this key off">✕</button>`}</div>`;
const MOVE_WHEN = [["always", "Always"], ["talking", "While talking"], ["still", "When not talking"]];
const COMMON_PARTS = ["head", "eyes", "brows", "mouth", "eye-l", "eye-r", "mouth-open", "mouth-closed", "arm-l", "arm-r", "forearm-l", "forearm-r", "leg-l", "leg-r", "shin-l", "shin-r", "hand-l", "hand-r", "foot-l", "foot-r", "body", "fingers-l", "fingers-r", "index-l", "index-r", "thumb-l", "thumb-r", "toes-l", "toes-r", "held", "held-l", "whole", "tail", "wing-l", "wing-r", "ear-l", "ear-r", "fin", "petals", "leaves", "spin", "glow", "flame"];
// What a built-in action needs, and which picture setting it is.
const MOVE_ACTS = { talk: [["mouth-open"], "Talk"], blink: [["eyes", "eye-l", "eye-r"], "Blink"], nod: [["head"], "Nod while talking"], wave: [["arm-l", "arm-r"], "Wave hello"],
  walk: [["leg-l", "leg-r"], "Walk in"], idle: [["tail", "wing-l", "wing-r", "ear-l", "ear-r", "fin", "petals", "leaves", "spin", "glow", "flame"], "Idle loops"] };
const moveParts = (m) => m.action ? MOVE_ACTS[m.action][0] : [...new Set((m.steps || []).map((x) => x.part))];
// (a movement of the chest, seat or hips fits only a character that has those parts: one built grown up; see the 3D player)
// (2026-12-24) a drawing has a step's part under its name, or, for a face (show), as the layer of that position: mouth-smile
const stepIn = (x, parts) => x.part === "whole" || parts.includes(x.part) || (x.kind === "show" && !!posLayers(parts, x.part).of(x.position));
const partIn = (m, parts, p) => p === "whole" || parts.includes(p) || (!m.action && (m.steps || []).some((x) => x.part === p) && (m.steps || []).filter((x) => x.part === p).every((x) => stepIn(x, parts)));
const moveFits = (m, parts) => m.action ? MOVE_ACTS[m.action][0].some((p) => parts.includes(p)) : (m.steps || []).some((x) => x.part !== "whole" && stepIn(x, parts)) && (m.steps || []).every((x) => !/^(breast-[lr]|seat-[lr]|pelvis|cigarette)$/.test(x.part) || parts.includes(x.part));
// (2026-12-01) every part it moves is in the picture (the steps it would use for a picture with these tags; "whole" is
// always there): what Assign movement offers
// (A 3D movement's small face shapes, f-…, are extras on top of what it moves otherwise: a face without them still takes it.
// So are a face movement's fists.)
const moveFitsAll = (m, parts, tags = []) => { const steps = wayFor(m, tags)?.steps || m.steps || [], all = [...new Set(steps.map((x) => x.part))];
  const face = steps.some((x) => x.kind === "show"), main = all.filter((p) => !p.startsWith("f-") && !(face && p.startsWith("fingers-"))), has = (p) => partIn({ steps }, parts, p), ps = main.some((p) => p !== "whole" && has(p)) ? main : all;
  return ps.length > 0 && ps.every(has); };
function movementForm(m = {}, ro = false) {
  const steps = m.steps?.length ? m.steps : [{ part: "head", kind: "nod" }], d = ro ? "disabled" : "";
  const step = (x) => stepRow(x, ro);   // the same row everywhere (keys, phase and delay too, 2026-12-01)
  return `<div class="mf">
    <label>Name</label><input class="mf-name" maxlength="40" value="${esc(m.name || "")}" placeholder="e.g. Happy bounce" ${d}>
    <label>Description <span class="muted" style="font-weight:400">what it looks like and when to use it (agents read it)</span></label><textarea class="mf-desc" rows="2" maxlength="300" ${d}>${esc(m.description || "")}</textarea>
    <label>Tags</label>${ro ? `<div>${(m.tags || []).map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join(" ") || `<span class="muted">none</span>`}</div>` : tagEditor("mf_tags", (m.tags || []).join(", "))}
    <label>When</label><select class="mf-when" ${d}>${MOVE_WHEN.map(([k, l]) => `<option value="${k}" ${(m.when || "always") === k ? "selected" : ""}>${l}</option>`).join("")}</select>
    <label>Plays ${help("Over and over: it loops for as long as it plays (all through the scene, while talking, while coming in…). Once: each step plays one cycle from when it starts, then the part is back at rest (a strike, a bow). To play it at a chosen moment, use a template cast member's ⚡ Actions.")}</label><select class="mf-once" ${d}><option value="" ${m.once ? "" : "selected"}>Over and over</option><option value="1" ${m.once ? "selected" : ""}>Once</option></select>
    <div class="row between" style="margin-top:10px"><b style="font-size:13px">Steps</b><span class="muted" style="font-size:12px">each moves one part; several make a complex movement, and a part can have two (swing and pulse)</span></div>
    <div class="mf-steps">${steps.map(step).join("")}</div>${ro ? "" : `<button type="button" class="ghost small mf-add" style="margin-top:6px">＋ A step</button>`}</div>`;
}
// Steps on their own: a picture's own way of a movement (its override), or a movement's way for a kind of picture.
const stepRow = (x, ro = false) => `<div class="mf-step"><input class="mf-sname" maxlength="40" value="${esc(x.name || "")}" placeholder="Its name (optional), e.g. wind up" aria-label="Step name" ${ro ? "disabled" : ""}><input class="mf-part" maxlength="31" value="${esc(x.part || "")}" placeholder="part, e.g. head" aria-label="Part" ${ro ? "disabled" : ""}>
    <select class="mf-kind" aria-label="Move" ${ro ? "disabled" : ""}>${Object.entries(MOVE_KIND_NAMES).map(([k, l]) => `<option value="${k}" ${x.kind === k ? "selected" : ""}>${esc(l)}</option>`).join("")}</select>
    <label class="mo-n">Amount <input type="number" class="mf-amount" min="0" max="3" step="0.1" value="${x.amount ?? 1}" ${ro ? "disabled" : ""}></label><label class="mo-n">Speed <input type="number" class="mf-speed" min="0.25" max="4" step="0.25" value="${x.speed ?? 1}" ${ro ? "disabled" : ""}></label>
    <label class="check mo-n" data-tip="The other way round (for the second of a pair: the right wing of two)"><input type="checkbox" class="mf-mirror" ${x.mirror ? "checked" : ""} ${ro ? "disabled" : ""}> Mirror</label>${ro ? "" : `<button type="button" class="ghost small icon-only mf-del" aria-label="Remove this step" data-tip="Remove this step">✕</button>`}
    <div class="mf-more"><label class="mo-n" title="How far behind in its cycle (0.25: a quarter, like a knee behind its thigh)">Phase <input type="number" class="mf-phase" min="0" max="0.95" step="0.05" value="${x.phase ?? 0}" ${ro ? "disabled" : ""}></label>
      <label class="mo-n" title="Seconds before it starts">Delay <input type="number" class="mf-delay" min="0" max="30" step="0.1" value="${x.delay ?? 0}" ${ro ? "disabled" : ""}> s</label></div>
    ${turnBox(x, ro)}
    <div class="mf-showbox row" style="gap:6px;flex-wrap:wrap;align-items:center" ${x.kind === "show" ? "" : "hidden"}><label class="mo-n">Position <input class="mf-pos" list="mf-poss" maxlength="16" value="${esc(x.position || "")}" placeholder="e.g. laugh" ${ro ? "disabled" : ""}></label>
      <label class="mo-n">For <input type="number" class="mf-sdur" min="0.1" max="20" step="0.1" value="${x.duration ?? 1.5}" ${ro ? "disabled" : ""}> s</label>
      ${help("Shows one of the part's positions (Catalog → Templates → Movable aspects: the mouth's laugh, the eyes' happy, the brows' angry…), its other positions hidden, for this long: all the time in a movement that's always on, once in an action. The drawing needs that position's layer, ps-<part>-<position> (ps-mouth-laugh); a character without it just keeps its face.")}</div>
    <div class="mf-keysbox" ${x.kind === "keys" ? "" : "hidden"}><div class="row" style="gap:6px;flex-wrap:wrap;align-items:center"><label class="mo-n">One cycle <input type="number" class="mf-dur" min="0.1" max="20" step="0.1" value="${x.duration ?? 1.2}" ${ro ? "disabled" : ""}> s</label>
        ${ro ? "" : `<select class="mf-preset" style="width:auto"><option value="">Start from…</option>${Object.entries(KEY_PRESETS).map(([k, [l]]) => `<option value="${k}">${esc(l)}</option>`).join("")}</select>`}
        ${help("Your own beats: each key says where the part is (turned some degrees, moved across x and down y in % of its own size) at a point of its cycle (at 0 to 1), and how it gets to the next. A strike: hold, wind back slowly, hit fast, settle. Part “whole” moves the whole picture (a dip on each step). Amount scales the keys.")}</div>
      <div class="mk-3d muted" style="font-size:12px;margin:4px 0">3D: <b>turn</b> tilts it sideways, in the screen's plane (on “body” it turns the whole character round: 90 faces right); <b>swing</b> bends it forward and back (minus: an arm or leg comes towards you; plus: the spine or head leans towards you); <b>twist</b> rotates it about its own length (head: looks left or right). <b>x</b> and <b>y</b> move only “body” and “whole”.</div>
      <div class="mf-keys">${(x.keys?.length ? x.keys : [{ at: 0 }, { at: 0.5, deg: 30 }, { at: 1 }]).map((k) => keyRow(k, ro)).join("")}</div>${ro ? "" : `<button type="button" class="ghost small mk-add">＋ A key</button>`}</div></div>`;
// (2026-12-09, owner: "rotate a charater slowly around some axis") a whole character's spin or keys step: which way it turns,
// once round, or turn to an angle and hold
const TURN_AXES = [["", "As before"], ["round", "Round (about its own up line)"], ["forward", "Forward / back (3D only)"], ["sideways", "Sideways (over to a side)"]];
const turnFits = (part, kind) => (part === "whole" || part === "body") && (kind === "spin" || kind === "keys");
const turnBox = (x, ro = false) => `<div class="mf-turnbox row" style="gap:6px;flex-wrap:wrap;align-items:center" ${turnFits(x.part, x.kind) ? "" : "hidden"}>
      <label class="mo-n">Axis <select class="mf-axis" style="width:auto" ${ro ? "disabled" : ""}>${TURN_AXES.map(([k, l]) => `<option value="${k}" ${(x.axis || "") === k ? "selected" : ""}>${esc(l)}</option>`).join("")}</select></label>
      <label class="check mo-n mf-oncebox" ${x.kind === "spin" ? "" : "hidden"}><input type="checkbox" class="mf-once" ${x.once ? "checked" : ""} ${ro ? "disabled" : ""}> Once round (360°), then stays</label>
      <label class="check mo-n mf-holdbox" ${x.kind === "keys" ? "" : "hidden"}><input type="checkbox" class="mf-hold" ${x.hold ? "checked" : ""} ${ro ? "disabled" : ""}> Hold at the last key (turn to an angle and stay)</label>
      ${help("The whole character turns about an axis. Round: a 3D character turns round (90 faces right); a drawn one does a coin turn (squashed to its edge, then mirrored), showing its variants named “Side…” and “Back…” at the quarter turns when it has them. Forward / back: it tips towards you or away (3D only). Sideways: it tips over to a side (a drawn picture's plain turn). Keys: turn sets the angle; slow it with a long cycle. As before: turn round on body (3D), in the screen's plane on a drawing.")}</div>`;
// The parts a step can name, for a drawn picture or a 3D body (each its own: face shapes and toes mean nothing on a drawing).
const WORDS_3D = ["head", "neck", "eyes", "mouth", "mouth-open", "brows", "spine", "body", "arm-l", "arm-r", "forearm-l", "forearm-r", "hand-l", "hand-r", "leg-l", "leg-r", "shin-l", "shin-r", "foot-l", "foot-r", "whole"];
const moveWords = (three) => [...new Set([...(three ? WORDS_3D : COMMON_PARTS), ...(S.aspects || []).filter((a) => (moveType(a) === "3d") === three).flatMap((a) => a.positions ? a.positions.map((p) => `${a.id}-${p.id}`) : [a.id])])];
// the axis row shows only for a whole character's spin or keys step
function turnShow(r) { const tb = r?.querySelector(".mf-turnbox"); if (!tb) return; const kind = $(".mf-kind", r).value;
  tb.hidden = !turnFits($(".mf-part", r).value.trim().replace(/^ps-/, ""), kind); $(".mf-oncebox", tb).hidden = kind !== "spin"; $(".mf-holdbox", tb).hidden = kind !== "keys"; }
document.addEventListener("input", (e) => { const pt = e.target.closest?.(".mf-part"); if (pt) turnShow(pt.closest(".mf-step")); }, true);
document.addEventListener("focusin", (e) => {   // a part box offers its movement's type's names (.for-3d: a 3D one)
  const box = e.target.closest?.(".mf-part"); if (!box) return;
  const three = !!box.closest(".for-3d"), id = `mf-parts-${three ? "3d" : "2d"}`, list = document.getElementById(id) || document.body.appendChild(Object.assign(document.createElement("datalist"), { id }));
  list.innerHTML = moveWords(three).map((p) => `<option value="${esc(p)}">`).join(""); box.setAttribute("list", id);
});
const stepsBox = (steps, ro = false, cls = "") => `<div class="steps-box ${cls}"><datalist id="mf-poss">${[...new Set((S.aspects || []).flatMap((a) => (a.positions || []).map((p) => p.id)))].map((p) => `<option value="${p}">`).join("")}</datalist>
  <div class="mf-steps">${(steps?.length ? steps : [{ part: "head", kind: "bob" }]).map((x) => stepRow(x, ro)).join("")}</div>${ro ? "" : `<button type="button" class="ghost small sb-add" style="margin-top:6px">＋ A step</button>`}</div>`;
const readSteps = (box) => $$(".mf-step", box).map((r) => { const kind = $(".mf-kind", r).value, ph = Math.min(0.95, Math.max(0, Number($(".mf-phase", r)?.value) || 0)), dl = Math.min(30, Math.max(0, Number($(".mf-delay", r)?.value) || 0));
  const keys = kind === "keys" ? readKeys(r) : null;
  const nm = ($(".mf-sname", r)?.value || "").trim().slice(0, 40), named = nm ? { name: nm } : {};   // (2026-12-08) a step's own name
  if (kind === "show") return { ...named, part: $(".mf-part", r).value.trim().replace(/^ps-/, ""), kind, position: ($(".mf-pos", r)?.value || "").trim().toLowerCase(), duration: Math.min(20, Math.max(0.1, Number($(".mf-sdur", r)?.value) || 1.5)), ...(dl ? { delay: dl } : {}) };
  return { ...named, part: $(".mf-part", r).value.trim().replace(/^ps-/, ""), kind, amount: Math.min(3, Math.max(0, Number($(".mf-amount", r).value) || 0)),
    speed: Math.min(4, Math.max(0.25, Number($(".mf-speed", r).value) || 1)), ...($(".mf-mirror", r).checked ? { mirror: true } : {}), ...(ph ? { phase: ph } : {}), ...(dl ? { delay: dl } : {}),
    ...(keys ? { keys, duration: Math.min(20, Math.max(0.1, Number($(".mf-dur", r).value) || 1.2)) } : {}), ...turnOf(r, kind) }; }).filter((x) => x.part);
// (2026-12-09) a step's axis, once and hold, when it turns the whole character
const turnOf = (r, kind) => { const part = $(".mf-part", r).value.trim().replace(/^ps-/, ""), o = {}; if (!turnFits(part, kind)) return o;
  const ax = $(".mf-axis", r)?.value; if (ax) o.axis = ax;
  if (kind === "spin" && $(".mf-once", r)?.checked) o.once = true; if (kind === "keys" && $(".mf-hold", r)?.checked) o.hold = true; return o; };
// a keys step's keys, in order, each later than the one before (repeats of an at are dropped)
const readKeys = (r) => { const out = []; $$(".mf-key", r).map((k) => { const n = (c, lo, hi) => Math.min(hi, Math.max(lo, Number($(c, k).value) || 0)), o = { at: n(".mk-at", 0, 1) };
    const deg = n(".mk-deg", -360, 360), swing = n(".mk-swing", -360, 360), twist = n(".mk-twist", -360, 360), x = n(".mk-x", -100, 100), y = n(".mk-y", -100, 100), ease = $(".mk-ease", k).value;
    if (deg) o.deg = deg; if (swing) o.swing = swing; if (twist) o.twist = twist; if (x) o.x = x; if (y) o.y = y; if (ease && ease !== "in-out") o.ease = ease; return o; }).sort((a, b) => a.at - b.at).forEach((o) => { if (!out.length || o.at > out.at(-1).at) out.push(o); });
  return out.length >= 2 ? out : [{ at: 0 }, { at: 1 }]; };
// a keys step's own controls (any box of step rows): show its keys, start from a ready-made one, add or take off a key
document.addEventListener("change", (e) => {
  const kind = e.target.closest?.(".mf-kind"), pre = e.target.closest?.(".mf-preset");
  if (kind) { const r = kind.closest(".mf-step"), box = r?.querySelector(".mf-keysbox"), sb = r?.querySelector(".mf-showbox"); if (box) box.hidden = kind.value !== "keys"; if (sb) sb.hidden = kind.value !== "show"; turnShow(r); }
  if (pre?.value) {
    const [label, dur, keys, turn] = KEY_PRESETS[pre.value], r = pre.closest(".mf-step");
    $(".mf-keys", r).innerHTML = keys.map((k) => keyRow(k, false)).join(""); $(".mf-dur", r).value = dur; pre.value = "";
    if (/part: whole/.test(label)) $(".mf-part", r).value = "whole";   // the step dip moves the whole picture
    turnShow(r);   // (2026-12-09) a turn: its axis, and hold
    if (turn && $(".mf-axis", r)) { $(".mf-axis", r).value = turn.axis || ""; $(".mf-hold", r).checked = !!turn.hold; }
    r.dispatchEvent(new Event("input", { bubbles: true }));
  }
}, true);
document.addEventListener("click", (e) => {
  const add = e.target.closest?.(".mk-add"), del = e.target.closest?.(".mk-del");
  if (!add && !del) return;
  const r = (add || del).closest(".mf-step");
  if (add) { const ks = $$(".mf-key", r), last = Number($(".mk-at", ks.at(-1))?.value) || 0; if (ks.length >= 16) return toast("At most 16 keys"); const t = document.createElement("div"); t.innerHTML = keyRow({ at: Math.min(1, Math.round((last + 0.1) * 100) / 100) }, false); $(".mf-keys", r).append(t.firstElementChild); }
  if (del) { if ($$(".mf-key", r).length <= 2) return toast("A keys step has at least 2 keys"); del.closest(".mf-key").remove(); }
  r.dispatchEvent(new Event("input", { bubbles: true }));
});
// (2026-12-08, owner: "allow naming each step"; "wherever steps are listed, show them as a choose-from-dropdown with edit
// and add-new, like the cast") every list of steps shows one step at a time: a Step dropdown (its name, else its part and
// move) above it; the shown one is edited in place, ＋ A step adds one and shows it. The other rows stay in the page
// (hidden), so everything that reads the steps reads them all.
const stepLabel = (r, i) => { const n = $(".mf-sname", r)?.value.trim(), part = $(".mf-part", r)?.value.trim(), k = $(".mf-kind", r)?.selectedOptions[0]?.textContent || "";
  return `${i + 1}. ${n || `${part || "(no part)"} · ${k}`}`; };
function syncStepPick(list, pick = null) {
  const rows = [...list.children].filter((x) => x.classList.contains("mf-step"));
  let bar = list.previousElementSibling?.classList.contains("mf-pick-row") ? list.previousElementSibling : null;
  if (!bar) { bar = document.createElement("div"); bar.className = "row mf-pick-row"; bar.innerHTML = `<label class="mo-n">Step <select class="mf-pick" aria-label="Which step to show"></select></label><span class="muted mf-pick-n" style="font-size:12px"></span>`; list.before(bar); }
  const on = Math.max(0, Math.min(rows.length - 1, pick ?? Number(list.dataset.on || 0)));
  list.dataset.on = on;
  $(".mf-pick", bar).innerHTML = rows.map((r, i) => `<option value="${i}" ${i === on ? "selected" : ""}>${esc(stepLabel(r, i))}</option>`).join("");
  $(".mf-pick-n", bar).textContent = rows.length > 1 ? `${rows.length} steps` : "";
  rows.forEach((r, i) => { r.hidden = i !== on; });
}
new MutationObserver((ms) => {
  const lists = new Map();
  ms.forEach((m) => {
    if (m.target.classList?.contains("mf-steps")) { const added = [...m.addedNodes].find((x) => x.classList?.contains("mf-step")); lists.set(m.target, added ? [...m.target.children].indexOf(added) : lists.get(m.target) ?? null); }
    m.addedNodes.forEach((x) => { if (x.nodeType !== 1) return; (x.classList.contains("mf-steps") ? [x] : [...x.querySelectorAll(".mf-steps")]).forEach((l) => { if (!lists.has(l)) lists.set(l, null); }); });
  });
  lists.forEach((pick, l) => syncStepPick(l, pick));
}).observe(document.body, { childList: true, subtree: true });
document.addEventListener("change", (e) => { const p = e.target.closest?.(".mf-pick"); if (p) { const l = p.closest(".mf-pick-row").nextElementSibling; if (l?.classList.contains("mf-steps")) syncStepPick(l, Number(p.value)); } });
document.addEventListener("input", (e) => {   // a step's name, part or move changed: its entry in the dropdown follows
  const r = e.target.closest?.(".mf-step"), l = r?.parentElement;
  if (!r || !l?.classList.contains("mf-steps") || !e.target.matches(".mf-sname, .mf-part, .mf-kind")) return;
  const o = l.previousElementSibling?.querySelector?.(`.mf-pick option[value="${[...l.children].indexOf(r)}"]`);
  if (o) o.textContent = stepLabel(r, Number(o.value));
});
function wireStepsBox(box, changed = () => {}) {
  box.addEventListener("input", changed); box.addEventListener("change", changed);
  box.addEventListener("click", (e) => {
    if (e.target.closest(".mf-del")) { const all = $$(".mf-step", box); if (all.length > 1) { e.target.closest(".mf-step").remove(); changed(); } }
    if (e.target.closest(".sb-add")) { const t = document.createElement("div"); t.innerHTML = stepRow({ part: "", kind: "swing" }); $(".mf-steps", box).append(t.firstElementChild); changed(); }
  });
}
function readMovementForm(root) {
  const tags = root.querySelector('[name="mf_tags"]')?.value || "";
  return { name: $(".mf-name", root).value.trim(), description: $(".mf-desc", root).value.trim(), tags: tags.split(",").map((t) => t.trim()).filter(Boolean), when: $(".mf-when", root).value, once: $(".mf-once", root)?.value === "1",
    steps: readSteps(root) };
}
function wireMovementForm(root, changed = () => {}) {
  wireTagEditors(root);
  root.addEventListener("input", changed);
  root.addEventListener("change", changed);
  root.addEventListener("click", (e) => {
    if (e.target.closest(".mf-del")) { const all = $$(".mf-step", root); if (all.length > 1) { e.target.closest(".mf-step").remove(); changed(); } }
    if (e.target.closest(".mf-add")) { const tmp = document.createElement("div"); tmp.innerHTML = movementForm({ steps: [{ part: "", kind: "swing" }] }); $(".mf-steps", root).append($(".mf-step", tmp)); changed(); }
  });
}
// Plays moves on a picture (its SVG code, or a sample character) in a sample scene: talking, waving, walking in or still.
async function playMoves(stage, pic, moves, motion = "talk", text = "") {
  const turn = stage._turn = (stage._turn || 0) + 1;   // (2026-12-24) a picture still loading when another is picked isn't played over it
  if (pic?.model) return addOn("3d-player")?.play(stage, pic, moves, motion);   // (2026-12-03) a 3D picture: played on the model itself
  const svg = pic?.svg ?? (pic?.url ? (SVG_TEXT[pic.url] && typeof SVG_TEXT[pic.url] === "string" ? SVG_TEXT[pic.url] : await fetch(pic.url).then((r) => r.text()).catch(() => "")) : "");
  if (stage._turn !== turn) return;
  const cb = TPL().blocks.find((b) => b.kind === "character" && b.motion === motion) || blockOf("wave-hello");
  tplPreview(stage, { ...soloSlots(cb), layout: "one-centre" }, {}, true, { place: SAMPLE.place, chars: [{ svg, url: "", moves, tags: pic?.tags || [] }], text: text || "Moves", narration: "Hello! This is how I move in a scene, talking for a few seconds." });
}
const tryWith = (sel = "talk") => `<select class="mv-with" style="width:auto" aria-label="Play it">${[["talk", "Talking"], ["wave", "Waving hello"], ["walk-in", "Walking in"], ["still", "Standing still"]].map(([k, l]) => `<option value="${k}" ${k === sel ? "selected" : ""}>${l}</option>`).join("")}</select>`;

// 🔊 Sounds of one movement (on a rigged picture): each plays when the movement starts, each time it repeats (every
// n-th time), or when it ends, a little after if you like, at its own volume. Scenes time them as they draw it.
function moveSfxBox(list = []) {
  const auds = sfxAudio(), row = (x, i) => `<div class="sfx-row msx-row" data-i="${i}">
      <div class="sfx-line"><select class="msx-aud" aria-label="Sound">${auds.some((a) => a.id === x.audio) ? "" : `<option value="${esc(x.audio)}" selected>(not in Catalog → Audios)</option>`}${auds.map((a) => `<option value="${esc(a.id)}" ${a.id === x.audio ? "selected" : ""}>${a.kind === "effect" ? "🔊" : a.kind === "voice" ? "🗣" : "🎵"} ${esc(a.name)}</option>`).join("")}</select>
        <button type="button" class="ghost small icon-only msx-play" data-tip="Listen" aria-label="Listen">▶</button><button type="button" class="mini-btn msx-del" aria-label="Take it off" data-tip="Take it off">${ICON.cross}</button></div>
      <div class="sfx-line"><select class="msx-when" aria-label="When">${MOVE_SFX_WHEN.map(([k, l]) => `<option value="${k}" ${(x.when || "start") === k ? "selected" : ""}>${l}</option>`).join("")}</select></div>
      <div class="sfx-line sfx-nums">${x.when === "each" ? `<label data-tip="1: every time it repeats; 2: every other time; 3: every third time…">Plays 1 in <input type="number" class="msx-every" min="1" max="20" step="1" value="${x.every ?? 1}"></label>` : ""}
        <label>After <input type="number" class="msx-off" min="-5" max="30" step="0.05" value="${x.offset ?? ""}" placeholder="0"> s</label>
        <label>Volume <input type="number" class="msx-vol" min="0" max="300" step="5" value="${x.volume ?? 100}"> %</label></div></div>`;
  return `<div class="msx-box"><div class="re-pane-h" style="margin-top:12px">🔊 Sounds ${help("Sounds this movement makes in scenes: when it starts, each time it repeats (a footstep on each step, a flap on each wingbeat; every 2nd or 3rd time if that's too many) or when it ends. “After” moves it a little later (or earlier, below 0). A scene plays at most " + MOVE_SFX_SCENE + " of these sounds.")}</div>
    <div class="sfx-list">${(list || []).map(row).join("") || `<div class="muted" style="font-size:12px">No sounds.</div>`}</div>
    ${(list || []).length >= MOVE_SFX_MAX ? "" : `<button type="button" class="ghost small msx-add" ${auds.length ? "" : `disabled data-tip="Add sounds in Catalog → Audios first"`}>＋ A sound</button>`}</div>`;
}
const readMoveSfx = (box) => $$(".msx-row", box).map((r) => {
  const n = (cls, min, max) => { const f = $(cls, r); if (!f || f.value === "") return null; const v = Number(f.value); return Number.isFinite(v) ? Math.min(max, Math.max(min, v)) : null; };
  const x = { audio: $(".msx-aud", r).value, when: $(".msx-when", r).value }, every = n(".msx-every", 1, 20), off = n(".msx-off", -5, 30), vol = n(".msx-vol", 0, 300);
  if (x.when === "each" && every > 1) x.every = Math.round(every);
  if (off) x.offset = off;
  if (vol != null && vol !== 100) x.volume = vol;
  return x;
});
