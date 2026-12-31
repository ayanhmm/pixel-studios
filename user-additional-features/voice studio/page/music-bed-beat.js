// ------------------------------------------------------------ 🥁 The music bed's beat and each part's loudness (2026-12-30, asked by the owner)
// A grid of 16 steps a bar (1 to 4 bars), one row a drum: press a step to turn it on, again for stronger, softer, then off
// (the closed hi-hat also rolls). Ready patterns to start from, swing, Clear and Undo; while it plays, the playing step lights.
// The drums are made by code on this Mac (music beds: BedDrums.java); none is a recording. The settings: {bars, swing, rows}.
const MB_ROWS = { kick: ["Kick", "the deep thump"], snare: ["Snare", "the crack on the off beat"], clap: ["Clap", "hands together"], hat: ["Closed hi-hat", "the ticking"],
  open_hat: ["Open hi-hat", "a longer hiss"], bass808: ["808 bass", "a deep bass that follows the chords"], dhol: ["Dhol", "a deep drum, slapped when strong"], shaker: ["Shaker", "a short rattle"] };
const MB_STRENGTH = { "1": "soft", "2": "normal", "3": "strong", r: "a roll of two", t: "a roll of three" };
const mbNextStep = (row, c) => (row === "hat" ? { ".": "2", "2": "3", "3": "1", "1": "r", r: "t", t: "." } : { ".": "2", "2": "3", "3": "1", "1": "." })[c] || ".";
const mbCopy = (v) => v == null ? v : JSON.parse(JSON.stringify(v));
const mbBeatHtml = () => `<details class="sd-card mb-beat" data-nodirty><summary>Beat <span class="muted mb-beat-say"></span> ${help("Drums made on this Mac. Press a step to turn it on; press again for stronger, softer, then off. The closed hi-hat also rolls. Arrow keys move, Space changes a step, 1 2 3 set how hard, Delete clears it.")}</summary>
  <div class="mb-beatb"><div class="mb-pats" role="group" aria-label="Ready beats"></div>
    <div class="mb-line mb-beat-tools"><label>Bars <select class="mb-bars">${[1, 2, 3, 4].map((n) => `<option>${n}</option>`).join("")}</select></label>
      <label data-tip="Plays every second step a little late, for a bouncy feel">Swing <input type="range" class="mb-swing" min="0" max="50" step="1"><span class="mb-swing-v muted"></span></label>
      <button type="button" class="ghost small mb-beat-clear">Clear</button><button type="button" class="ghost small mb-beat-undo" disabled>Undo</button><button type="button" class="ghost small mb-beat-off">No beat</button></div>
    <div class="mb-grid" role="grid" aria-label="The beat: rows are drums, columns are steps"></div><p class="muted mb-beat-none" hidden>No beat. Pick a ready beat above to start one.</p></div></details>`;

// Wires the beat in root. st is the bed's settings (st.beat: the beat, null when turned off); changed() marks the track as
// not made yet. Returns {paint(), moodChanged(mood)}.
function mbBeatWire(root, st, cat, changed, player) {
  const q = (s) => root.querySelector(s), grid = q(".mb-grid"), undo = [];
  let focus = [0, 0];
  const keep = () => { undo.push(mbCopy(st.beat)); if (undo.length > 60) undo.shift(); q(".mb-beat-undo").disabled = false; };
  const steps = () => cat.steps * (st.beat?.bars || 1);
  const set = (beat) => { if (beat) st.beat = beat; else if (cat.moods.find((m) => m.id === st.mood)?.beat) st.beat = null; else delete st.beat; changed(); paint(); };
  const cell = (row, i, c) => `<button type="button" class="mb-step mb-s${c === "." ? "0" : c}${i % 4 === 0 ? " mb-q" : ""}${i % cat.steps === 0 ? " mb-bar" : ""}" role="gridcell" tabindex="-1" data-r="${row}" data-i="${i}" aria-label="${esc(MB_ROWS[row]?.[0] || row)}, step ${i + 1}: ${c === "." ? "off" : MB_STRENGTH[c]}"></button>`;
  function paint() {
    const b = st.beat;
    q(".mb-pats").innerHTML = cat.patterns.map((p) => `<button type="button" class="ghost small mb-pat" data-p="${esc(p.id)}" data-tip="${esc(p.about)}" aria-pressed="${String(!!b && JSON.stringify(b) === JSON.stringify(p.beat))}">${esc(p.name)}</button>`).join("");
    $$(".mb-pat", root).forEach((x) => x.onclick = () => { keep(); set(mbCopy(cat.patterns.find((p) => p.id === x.dataset.p).beat)); });
    q(".mb-beat-tools").hidden = !b; q(".mb-beat-none").hidden = !!b; grid.hidden = !b;
    say();
    if (!b) { grid.innerHTML = ""; return; }
    q(".mb-bars").value = String(b.bars); q(".mb-swing").value = b.swing; q(".mb-swing-v").textContent = `${b.swing}%`;
    grid.style.setProperty("--mb-steps", steps());
    grid.innerHTML = cat.rows.map((row) => `<div class="mb-row" role="row"><span class="mb-rlabel" role="rowheader" data-tip="${esc(MB_ROWS[row]?.[1] || "")}">${esc(MB_ROWS[row]?.[0] || row)}</span>${[...b.rows[row]].map((c, i) => cell(row, i, c)).join("")}</div>`).join("");
    const f = grid.querySelector(`.mb-step[data-r="${cat.rows[focus[0]]}"][data-i="${Math.min(focus[1], steps() - 1)}"]`) || grid.querySelector(".mb-step");
    if (f) f.tabIndex = 0;
  }
  const say = () => { const b = st.beat; q(".mb-beat-say").textContent = b ? `${cat.patterns.find((p) => JSON.stringify(p.beat) === JSON.stringify(b))?.name || "your own"}, ${b.bars} bar${b.bars === 1 ? "" : "s"}` : "none";
    $$(".mb-pat", root).forEach((x) => x.setAttribute("aria-pressed", String(!!b && JSON.stringify(b) === JSON.stringify(cat.patterns.find((p) => p.id === x.dataset.p).beat)))); };
  const put = (row, i, c) => { const r = st.beat.rows[row]; st.beat.rows[row] = r.slice(0, i) + c + r.slice(i + 1); changed(); say(); };
  const redrawCell = (row, i) => { const old = grid.querySelector(`.mb-step[data-r="${row}"][data-i="${i}"]`), tmp = document.createElement("div"); tmp.innerHTML = cell(row, i, st.beat.rows[row][i]); const n = tmp.firstChild; n.tabIndex = 0; old.replaceWith(n); n.focus(); };
  grid.onclick = (e) => { const s = e.target.closest(".mb-step"); if (!s) return; const { r, i } = s.dataset; keep(); focus = [cat.rows.indexOf(r), Number(i)]; put(r, Number(i), mbNextStep(r, st.beat.rows[r][i])); redrawCell(r, Number(i)); };
  grid.onkeydown = (e) => {
    const s = e.target.closest(".mb-step"); if (!s) return;
    const r = cat.rows.indexOf(s.dataset.r), i = Number(s.dataset.i), mv = { ArrowLeft: [0, -1], ArrowRight: [0, 1], ArrowUp: [-1, 0], ArrowDown: [1, 0], Home: [0, -i], End: [0, steps() - 1 - i] }[e.key];
    if (mv) {
      e.preventDefault(); focus = [Math.max(0, Math.min(cat.rows.length - 1, r + mv[0])), Math.max(0, Math.min(steps() - 1, i + mv[1]))];
      s.tabIndex = -1; const n = grid.querySelector(`.mb-step[data-r="${cat.rows[focus[0]]}"][data-i="${focus[1]}"]`); n.tabIndex = 0; n.focus(); return;
    }
    const row = s.dataset.r, to = ["Delete", "Backspace", "0"].includes(e.key) ? "." : ["1", "2", "3"].includes(e.key) ? e.key : null;
    if (to == null) return;
    e.preventDefault(); keep(); put(row, i, to); redrawCell(row, i);
  };
  q(".mb-bars").onchange = (e) => {
    keep(); const n = Number(e.target.value), b = st.beat;
    for (const row of cat.rows) { const one = b.rows[row].slice(0, cat.steps * b.bars); b.rows[row] = one.repeat(Math.ceil(n / b.bars)).slice(0, cat.steps * n); }   // (more bars repeat the ones there)
    b.bars = n; changed(); paint();
  };
  q(".mb-swing").oninput = (e) => { q(".mb-swing-v").textContent = `${e.target.value}%`; };
  q(".mb-swing").onchange = (e) => { keep(); st.beat.swing = Number(e.target.value); changed(); };
  q(".mb-beat-clear").onclick = () => { keep(); for (const row of cat.rows) st.beat.rows[row] = ".".repeat(steps()); changed(); paint(); };
  q(".mb-beat-undo").onclick = () => { if (!undo.length) return; set(undo.pop()); q(".mb-beat-undo").disabled = !undo.length; };
  q(".mb-beat-off").onclick = () => { keep(); set(null); };
  // the playing step lights (the beat starts with the track and repeats)
  let raf = 0;
  const light = () => {
    raf = 0; const on = grid.querySelectorAll(".mb-now"); on.forEach((x) => x.classList.remove("mb-now"));
    if (!st.beat || player.au.paused || !grid.isConnected) return;
    const i = Math.floor(player.au.currentTime / (60 / st.tempo / 4)) % steps();
    grid.querySelectorAll(`.mb-step[data-i="${i}"]`).forEach((x) => x.classList.add("mb-now"));
    raf = requestAnimationFrame(light);
  };
  ["play", "pause", "ended", "seeked"].forEach((n) => player.au.addEventListener(n, () => { if (!raf) light(); }));
  return { paint, moodChanged: (m) => { undo.length = 0; q(".mb-beat-undo").disabled = true; if (m.beat) st.beat = mbCopy(m.beat); else delete st.beat; q(".mb-beat").open = !!m.beat; } };
}

// ---- Each part's loudness: a slider (0–200%) and a mute button for every instrument that plays and every drum that has steps.
// st.volumes keeps only the ones that aren't 100 (left out: as before).
const mbVolumesHtml = () => `<details class="sd-card mb-vols" data-nodirty><summary>Loudness of each part ${help("Make one instrument or drum louder or quieter, or mute it. 100% is as the mood makes it.")}</summary><div class="mb-volsb"></div></details>`;
function mbVolumesWire(root, st, changed) {
  const host = root.querySelector(".mb-volsb"), before = {};
  const level = (n) => st.volumes?.[n] ?? 100;
  const setLevel = (n, v) => { st.volumes = { ...(st.volumes || {}), [n]: v }; if (v === 100) delete st.volumes[n]; if (!Object.keys(st.volumes).length) delete st.volumes; changed(); };
  function paint() {
    const parts = [...st.instruments.map((i) => [i, MB_INS[i]?.[0] || i]), ...(st.abc ? [[st.melody || "flute", `${MB_INS[st.melody || "flute"]?.[0] || "Flute"} (your tune)`]] : []),
      ...Object.entries(st.beat?.rows || {}).filter(([, r]) => /[^.]/.test(r)).map(([k]) => [k, MB_ROWS[k]?.[0] || k])];
    const seen = new Set(), list = parts.filter(([k]) => !seen.has(k) && seen.add(k));
    host.innerHTML = list.length ? list.map(([k, name]) => `<div class="mb-vol"><span>${esc(name)}</span><input type="range" min="0" max="200" step="5" value="${level(k)}" data-v="${esc(k)}" aria-label="${esc(name)}: loudness"><output class="muted">${level(k)}%</output>
      <button type="button" class="ghost small mb-mute" data-v="${esc(k)}" aria-pressed="${String(level(k) === 0)}">${level(k) === 0 ? "Muted" : "Mute"}</button></div>`).join("") : `<p class="muted">Nothing plays yet.</p>`;
    $$("input[data-v]", host).forEach((x) => { x.oninput = () => { x.nextElementSibling.textContent = `${x.value}%`; }; x.onchange = () => { setLevel(x.dataset.v, Number(x.value)); paint(); }; });
    $$(".mb-mute", host).forEach((x) => x.onclick = () => { const k = x.dataset.v, v = level(k); if (v) before[k] = v; setLevel(k, v ? 0 : before[k] || 100); paint(); });
  }
  return { paint };
}
