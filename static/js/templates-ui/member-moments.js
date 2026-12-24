// ---- The template page's controls for a character's or thing's moments (2026-12-24): its way in, way out and path may
// start on one (a word, someone's action) instead of after some seconds, and parts of its picture may go or appear at
// one (a bow dropped, armour taken off, a thing handed over). Drawn by scene-render/timing.js.
const PHASES_TIMED = ["enter", "exit", "path"];
/** A member with every moment it names passed through fix({when, …}). */
function memberMoments(o, fix) {
  if (!o) return o;
  const out = { ...o };
  if (o.actions) out.actions = o.actions.map(fix);
  if (o.part_times) out.part_times = o.part_times.map(fix);
  PHASES_TIMED.forEach((ph) => { if (o[ph]?.when) out[ph] = fix(o[ph]); });
  return out;
}
/** Every moment a member names. */
const momentsOf = (o) => [...(o?.actions || []), ...(o?.part_times || []), ...PHASES_TIMED.map((ph) => o?.[ph]).filter((x) => x?.when)].map((x) => x.when);

const momentOptions = (groups, v) => `${v && !groups.some(([, xs]) => xs.some(([w]) => w === v)) ? `<option value="${esc(v)}" selected>${esc(v)}</option>` : ""}${groups.map(([g, xs]) => `<optgroup label="${esc(g)}">${xs.map(([w, l]) => `<option value="${esc(w)}" ${v === w ? "selected" : ""}>${esc(l)}</option>`).join("")}</optgroup>`).join("")}`;
/** The moments a way in, way out or path can start at (none of its own: it can't wait for itself). */
const phaseMoments = (st, needs, ui, key) => actionMoments(st, needs, ui, key, 0).slice(1);
/** "Starts on a moment" under a way in (en), way out (ex) or path (pa). */
const phaseMomentField = (cls, x, groups, d, label = "Starts on") => `<div class="mo-sub"><label title="A moment of the scene: it follows the words when the voice is made again">${label} <select class="${cls}-w" ${d}><option value="">its seconds</option>${momentOptions(groups, x?.when)}</select></label>${x?.when ? `<label>plus <input type="number" class="${cls}-o" min="-5" max="30" step="0.1" value="${x.offset ?? 0}" ${d}> s</label>` : ""}</div>`;
/** What those fields say: {when, offset?} or {}. */
function phaseMomentRead(box, cls, was) {
  const sel = $(`.${cls}-w`, box);
  if (!sel) return was?.when ? { when: was.when, ...(was.offset ? { offset: was.offset } : {}) } : {};
  if (!sel.value) return {};
  const off = Math.min(30, Math.max(-5, Number($(`.${cls}-o`, box)?.value) || 0));
  return { when: sel.value, ...(off ? { offset: off } : {}) };
}

/** The Parts section: each row a part that goes, or appears, at a moment. */
function partTimesPart(o, parts, groups, d, ro) {
  const list = o.part_times || [], all = [...new Set([...parts, ...list.map((x) => x.part)])];
  return `<div class="muted" style="font-size:12px;margin-bottom:6px">Parts of its picture that go, or appear, at a moment: a bow that is dropped, armour taken off. ${help("To hand a thing over: the giver's held part goes on a word, a thing with a path comes in on the same word and moves across, and the other one's held part appears when that path ends.")}</div>
    ${list.map((x, k) => `<div class="act-row" data-k="${k}"><select class="pt-part" ${d} aria-label="Part">${all.map((p) => `<option ${p === x.part ? "selected" : ""}>${esc(p)}</option>`).join("")}</select>
      <select class="pt-show" ${d} aria-label="Goes or appears"><option value="" ${x.show ? "" : "selected"}>goes</option><option value="1" ${x.show ? "selected" : ""}>appears</option></select>
      <label class="act-l">at <select class="pt-when" ${d} aria-label="When">${momentOptions(groups, x.when)}</select></label>
      <label class="mo-n">plus <input type="number" class="pt-off" min="-5" max="30" step="0.1" value="${x.offset ?? 0}" ${d}> s</label>${ro ? "" : `<button type="button" class="mini-btn pt-del" data-k="${k}" aria-label="Take it off">✕</button>`}</div>`).join("") || `<div class="muted" style="font-size:12px">${all.length ? "None." : "Its picture has no named parts."}</div>`}
    ${ro || list.length >= 8 || !all.length ? "" : `<button type="button" class="ghost small pt-add" data-part="${esc(all.includes("held") ? "held" : all[0])}" style="margin-top:6px">＋ A part</button>`}`;
}
/** A click in the Parts section: true when it changed the member. */
function partTimesClick(t, o) {
  const add = t.closest(".pt-add"), del = t.closest(".pt-del");
  if (add) o.part_times = [...(o.part_times || []), { part: add.dataset.part, show: false, when: "word:last" }];
  else if (del) { o.part_times = o.part_times.filter((_, k) => k !== Number(del.dataset.k)); if (!o.part_times.length) delete o.part_times; }
  return !!(add || del);
}
/** A change in one of its rows: true when it was one. */
function partTimesInput(t, o) {
  if (!t.matches(".pt-part, .pt-show, .pt-when, .pt-off")) return false;
  const k = Number(t.closest(".act-row").dataset.k), row = t.closest(".act-row"), off = Math.min(30, Math.max(-5, Number($(".pt-off", row).value) || 0));
  o.part_times = (o.part_times || []).map((x, j) => j === k ? { part: $(".pt-part", row).value, show: !!$(".pt-show", row).value, when: $(".pt-when", row).value, ...(off ? { offset: off } : {}) } : x);
  return true;
}
