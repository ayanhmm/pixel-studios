// ---- What a scene says, line by line (2026-12-30, owner): each line with its own delivery beside it, in place of typing "(serious 0.6) …".
// The same lines can still be written as text ("Edit as text"). With no lines of its own a scene says its narration, a line per sentence.
// What Java's VoiceLines.splitLines does: its own line breaks, then each sentence; a [pause 0.6] stays whole.
function narrationLines(text) {
  return String(text || "").split(/\n+/).flatMap((para) => {
    const marks = [], t = para.replace(/\[\s*pause\s+[0-9]*\.?[0-9]+\s*s?\s*]/gi, (m) => `\u0001${marks.push(m) - 1}\u0002`);
    return (t.match(/[^.!?।॥]+(?:[.!?।॥]+|$)/g) || []).map((x) => x.replace(/\u0001(\d+)\u0002/g, (_, i) => marks[i]).trim()).filter(Boolean);
  });
}
const sceneLines = (c) => c.lines?.length ? c.lines : narrationLines(c.narration).map((text) => ({ text }));
// is a line said as the scene is (it has no delivery of its own)
const lineFollows = (c) => !c.lines?.length || c.lines.some((l) => !l.emotion);
// (2027-01-01, owner) the recording a line's (or the scene's) emotion is borrowed from, for a voice model that keeps one voice and takes its feeling from
// another recording (IndexTTS): a sound of the Library. Empty = a voice model that takes directions acts the line first.
const feelsHere = () => (S.local_models || []).some((m) => m.role === "voice" && m.acting?.emotion_sample);
const feelingHtml = (id, empty) => { const a = id ? (S.audio || []).find((x) => x.id === id) : null;
  return `<span class="row vl-dlv-l vl-feel" data-id="${esc(id || "")}"><span class="muted">Emotion recording</span><button type="button" class="ghost small vl-feel-pick" data-tip="Choose a recording whose emotion this borrows: an actor, or any sound in the Library. Only for voice models that borrow an emotion (IndexTTS)">${id ? `<b>${esc(a ? short(a.name, 40) : "a voice sample, or not in the Library")}</b>` : `<span class="muted">${empty}</span>`}<span aria-hidden="true">▾</span></button>
    ${a ? `<button type="button" class="mini-btn vl-feel-play" data-tip="Listen" aria-label="Listen to the emotion recording">▶</button>` : ""}${id ? `<button type="button" class="mini-btn vl-feel-off" data-tip="Take it off" aria-label="Take the emotion recording off">${ICON.cross}</button>` : ""}</span>`; };
// a click on it: undefined when it only played (or nothing was chosen), "" when taken off, else the sound's id
async function feelingClick(e) {
  const at = e.target.closest(".vl-feel"), id = at.dataset.id, play = e.target.closest(".vl-feel-play");
  if (play) { const a = (S.audio || []).find((x) => x.id === id); if (a) playToggle(a.id, audUrl(a), { btn: play, group: $$(".vl-feel-play"), tag: "feel" }); return undefined; }
  if (e.target.closest(".vl-feel-off")) return "";
  return e.target.closest(".vl-feel-pick") ? (await pickAudio({ title: "Whose emotion is borrowed?" })) || undefined : undefined;
}
function lineRow(l, c, table, directed) {
  const name = (l.emotion || c.emotion || "neutral").toLowerCase(), k = l.intensity ?? c.intensity ?? 1;
  return `<div class="vl-row"><textarea class="vl-say" rows="1" maxlength="1000" aria-label="What this line says" placeholder="What this line says">${esc(l.text || "")}</textarea>
      <div class="row vl-how"><span class="row vl-dlv-l"><span class="muted">Dialogue delivery</span><button type="button" class="ghost small vl-dlv" data-tip="Choose how this line is said" aria-label="Dialogue delivery: ${esc(name)}. Choose another"><b>${esc(name)}</b>${l.emotion ? "" : `<span class="muted">as the scene</span>`}<span aria-hidden="true">▾</span></button></span>
        <label class="muted">Strength <input type="range" class="vl-int" min="0" max="1" step="0.1" value="${k}" data-was="${k}"><span class="vl-intv">${Math.round(k * 100)}%</span></label>
        <label class="muted">Pause after <input type="number" class="vl-pause" min="0" max="5" step="0.05" value="${l.pause_after ?? ""}" placeholder="${table[name]?.pause ?? 0}"> s</label>
        ${l.speed != null ? `<label class="muted">Speed <input type="number" class="vl-speed" min="0.5" max="2" step="0.05" value="${l.speed}"> ×</label>` : ""}
        <span class="grow"></span><button type="button" class="mini-btn vl-del" data-tip="Take this line off" aria-label="Take this line off">${ICON.cross}</button></div>
      ${directed || l.direction ? `<input class="vl-dir" maxlength="300" list="vo-dir-list" value="${esc(l.direction || "")}" aria-label="How to say this line" data-tip="For voice models that take written directions: used in place of the delivery's description" placeholder="How to say it (empty = from the delivery)">` : ""}
      ${feelsHere() || l.emotion_sample ? `<div class="row">${feelingHtml(l.emotion_sample, c.emotion_sample ? "as the scene" : "none: acted from how it's said")}</div>` : ""}</div>`;
}
function sceneLinesBox(c, table, directed) {   // directed: a voice model here takes written directions
  return `<div class="vl" data-directed="${directed ? 1 : ""}"><datalist id="vo-dir-list">${DIRECTION_CHOICES.map((d) => `<option value="${esc(d)}"></option>`).join("")}</datalist><div class="vl-list">${sceneLines(c).map((l) => lineRow(l, c, table, directed)).join("")}</div>
    <div class="row" style="gap:8px;flex-wrap:wrap;margin-top:6px"><button type="button" class="ghost small vl-add">＋ Line</button>
      ${c.lines?.length ? `<button type="button" class="ghost small vl-narr" data-tip="Take these lines off: the voice says the scene's narration, a line per sentence">Use the narration again</button>` : `<span class="muted" style="font-size:var(--size-small)">From the narration. Changing a line here changes what the voice says, not the narration.</span>`}</div>
    <details class="pd-sec vl-text" id="cs-lines-text"><summary>Edit as text</summary><textarea class="vo-lines" rows="4" aria-label="The lines as text" placeholder="Empty = the narration, one line per sentence. Or one line each, like:\n(excited 0.8) Banana थोड़ा सा radioactive होता है! [pause 0.6]\n(calm) लेकिन डरने की कोई बात नहीं।">${esc(linesText(c.lines))}</textarea>
      <div class="muted" style="font-size:var(--size-small)">Each line: optional <code>(delivery strength${directed ? "; how to say it" : ""})</code>, the words, and <code>[pause 0.6]</code> anywhere for a pause.</div></details></div>`;
}
function wireSceneLines({ r, c, i, base, el }) {
  const box = $(".vl", el); if (!box) return;
  const owners = [projectOf(r.project_id), r, c].filter(Boolean), table = emotionsOf(...owners), list = sceneLines(c).map((l) => ({ ...l }));
  const save = (lines, what) => { KEEP_OPEN.add("cs-voice"); if (JSON.stringify(lines) === JSON.stringify(sceneLines(c))) return;
    editStep(`${what} in ${clipLabel(c, i)}`, base, { lines: lines.length ? lines : null }, { lines: c.lines || null }, pagePath(), false).catch(() => {}); };
  const rows = () => $$(".vl-row", box);
  // the lines as the page shows them now (what else a line keeps stays with it)
  const read = () => rows().map((row, k) => {
    const l = { ...list[k], text: $(".vl-say", row).value.replace(/\s+/g, " ").trim() }, k1 = $(".vl-int", row), p = $(".vl-pause", row).value, sp = $(".vl-speed", row);
    if (k1.value !== k1.dataset.was) l.intensity = Number(k1.value);
    if (p === "") delete l.pause_after; else l.pause_after = Math.max(0, Math.min(5, Number(p) || 0));
    const dir = $(".vl-dir", row); if (dir) { if (dir.value.trim()) l.direction = dir.value.replace(/[()]/g, "").trim(); else delete l.direction; }
    if (sp) { if (sp.value === "") delete l.speed; else l.speed = Math.max(0.5, Math.min(2, Number(sp.value) || 1)); }
    return l;
  });
  const said = (ls) => ls.filter((l) => l.text);
  box.addEventListener("input", (e) => { if (e.target.matches(".vl-int")) $(".vl-intv", e.target.closest(".vl-row")).textContent = `${Math.round(e.target.value * 100)}%`; });
  box.addEventListener("keydown", (e) => { if (e.target.matches(".vl-say") && e.key === "Enter" && !e.isComposing) { e.preventDefault(); e.target.blur(); } });
  box.addEventListener("change", (e) => {
    if (e.target.closest(".vl-row")) return save(said(read()), "Changed a voice line");
    if (!e.target.matches(".vo-lines")) return;
    KEEP_OPEN.add("cs-lines-text");   // written as text: a line with the same words keeps the speed and the emotion recording it had (text can't say them)
    save(readLines(e.target.value).map((l) => { const was = list.find((x) => x.text === l.text) || {}; return { ...l, ...(was.speed != null ? { speed: was.speed } : {}), ...(was.emotion_sample ? { emotion_sample: was.emotion_sample } : {}) }; }), "Changed the voice lines");
  });
  box.addEventListener("click", async (e) => {
    const row = e.target.closest(".vl-row"), at = row ? rows().indexOf(row) : -1;
    if (e.target.closest(".vl-add")) { list.push({ text: "" }); $(".vl-list", box).insertAdjacentHTML("beforeend", lineRow({ text: "" }, c, table, !!box.dataset.directed)); return rows().at(-1).querySelector(".vl-say").focus(); }
    if (e.target.closest(".vl-narr")) return save([], "Took the voice lines off");
    if (e.target.closest(".vl-del")) { const ls = read(); ls.splice(at, 1); return said(ls).length ? save(said(ls), "Took a voice line off") : toast("It's the only line: change its words instead."); }
    if (e.target.closest(".vl-feel")) {
      const ls = read(), id = await feelingClick(e); if (id === undefined) return;
      if (!ls[at].text) return toast("Write what the line says first");
      if (id) ls[at].emotion_sample = id; else delete ls[at].emotion_sample;
      return save(said(ls), id ? "Chose a line's emotion recording" : "Took a line's emotion recording off");
    }
    if (!e.target.closest(".vl-dlv")) return;
    const ls = read(); if (!ls[at].text) return toast("Write what the line says first");
    const n = await pickDelivery({ title: `How is “${short(ls[at].text)}” said?`, owners, cur: ls[at].emotion || c.emotion || "" });
    if (n != null) { ls[at].emotion = n; save(said(ls), "Changed how a line is said"); }
  });
  $(".vo-feel", el)?.addEventListener("click", async (e) => {   // the scene's own, for the lines without one
    const id = e.target.closest(".vl-feel") ? await feelingClick(e) : undefined; if (id === undefined) return;
    KEEP_OPEN.add("cs-voice");
    editStep(`${id ? "Chose" : "Took off"} the emotion recording of ${clipLabel(c, i)}`, base, { emotion_sample: id || null }, { emotion_sample: c.emotion_sample || null }, pagePath(), false).catch(() => {});
  });
  $(".vo-allone", el)?.addEventListener("click", async () => {   // every line has its own delivery: one for all of them instead
    const n = await pickDelivery({ title: "How is every line said?", owners, cur: "" }); if (n == null) return;
    KEEP_OPEN.add("cs-voice");
    const same = c.lines.map(({ emotion, ...l }) => l);
    editStep(`Said every line of ${clipLabel(c, i)} one way`, base, { emotion: n === "neutral" ? "" : n, lines: same }, { emotion: c.emotion || "", lines: c.lines }, pagePath(), false).catch(() => {});
  });
}
