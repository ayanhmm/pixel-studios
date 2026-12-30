// ------------------------------------------------------------ 🎹 The music bed's tune grid (2026-12-30, asked by the owner)
// Place notes with a click instead of writing them: rows are the notes of the mood's scale (two octaves from the key), columns
// are eighth notes. The ABC text stays the one true copy: the grid writes it, and reads back only a tune it can show (one voice,
// eighth notes and their lengths, 4/4); any other tune is left untouched and the grid says so.
const MB_PC = ["C", "^C", "D", "^D", "E", "F", "^F", "G", "^G", "A", "^A", "B"], MB_NAME = ["C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B"];
const mbAbcNote = (midi) => { const pc = MB_PC[midi % 12], o = Math.floor(midi / 12) - 1, letter = pc.slice(-1), acc = pc.length > 1 ? "^" : "=";
  return acc + (o >= 5 ? letter.toLowerCase() + "'".repeat(o - 5) : letter + ",".repeat(Math.max(0, 4 - o))); };
// A tune the grid can show as {bars, title, notes: [{at, len, midi}]} (at and len in eighths), or null with why.
function mbReadTune(text) {
  if (!text.trim()) return { bars: 2, title: "", notes: [] };
  const lines = text.split(/\r?\n/).map((l) => l.trim()).filter(Boolean), head = {};
  let i = 0;
  for (; i < lines.length && /^[A-Za-z]:/.test(lines[i]); i++) { const f = lines[i][0]; if (head[f] !== undefined || !"XTMLQK".includes(f)) return { why: `the header ${f}: isn't one the grid writes` }; head[f] = lines[i].slice(2).trim(); if (f === "K") { i++; break; } }
  if (head.K === undefined) return { why: "it has no K: line" };
  if ((head.M || "4/4") !== "4/4" || (head.L || "1/8") !== "1/8") return { why: "the grid shows 4/4 in eighth notes (M:4/4, L:1/8)" };
  const plain = /^(C|Am|none)$/i.test(head.K), notes = [];
  const body = lines.slice(i).join(" ").replace(/\|\]?\s*$/, "");
  if (!body.trim()) return { bars: 2, title: head.T || "", notes };
  const bars = body.split("|");
  let at = 0;
  for (const bar of bars) {
    let len = 0;
    for (const tok of bar.trim().split(/\s+/).filter(Boolean).flatMap((t) => t.match(/[=^]?[A-Ga-gz][',]*\d*/g)?.join("") === t ? t.match(/[=^]?[A-Ga-gz][',]*\d*/g) : [null])) {
      if (!tok) return { why: "it has things the grid can't show (chords, ties, flats, triplets or more voices)" };
      const m = tok.match(/^([=^]?)([A-Ga-gz])([',]*)(\d*)$/), n = Number(m[4] || 1);
      if (m[2] !== "z") {
        if (!m[1] && !plain) return { why: "its notes lean on the key's sharps or flats (the grid writes each one out)" };
        const up = m[2] === m[2].toLowerCase(), base = "CDEFGAB".indexOf(m[2].toUpperCase());
        const midi = 12 * (5 + (up ? 1 : 0) + (m[3].match(/'/g) || []).length - (m[3].match(/,/g) || []).length) + [0, 2, 4, 5, 7, 9, 11][base] + (m[1] === "^" ? 1 : 0);
        notes.push({ at: at + len, len: n, midi });
      }
      len += n;
    }
    if (len !== 8) return { why: "a bar isn't 8 eighth notes long" };
    at += 8;
  }
  if (bars.length > 8) return { why: "it is longer than 8 bars" };
  return { bars: bars.length, title: head.T || "", notes };
}
function mbWriteTune(t, key, tempo) {
  const out = [];
  for (let b = 0; b < t.bars; b++) {
    const toks = [];
    for (let at = b * 8; at < b * 8 + 8;) {
      const n = t.notes.find((x) => x.at === at), len = n ? Math.min(n.len, b * 8 + 8 - at) : (t.notes.filter((x) => x.at > at && x.at < b * 8 + 8).map((x) => x.at)[0] ?? b * 8 + 8) - at;
      toks.push((n ? mbAbcNote(n.midi) : "z") + (len > 1 ? len : ""));
      at += len;
    }
    out.push(toks.join(" "));
  }
  const lines = []; for (let i = 0; i < out.length; i += 4) lines.push(out.slice(i, i + 4).join(" | ") + " |");
  return `X:1\nT:${t.title || "My tune"}\nM:4/4\nL:1/8\nQ:1/4=${tempo}\nK:${key}\n${lines.join("\n")}`;
}
const mbTuneGridHtml = () => `<div class="mb-tg"><div class="mb-line"><label>Bars <select class="mb-tg-bars">${[1, 2, 3, 4, 5, 6, 7, 8].map((n) => `<option>${n}</option>`).join("")}</select></label>
  <label>New notes last <select class="mb-tg-len"><option value="1">an eighth</option><option value="2" selected>a quarter</option><option value="4">a half</option><option value="8">a whole bar</option></select></label>
  <button type="button" class="ghost small mb-tg-undo" disabled>Undo</button></div>
  <div class="mb-tgrid" role="grid" aria-label="Your tune: rows are notes, columns are eighth notes"></div><p class="muted mb-tg-why" role="status"></p></div>`;

// Wires the tune grid in root: textarea is the ABC text, scale() the mood's scale, onText() is called after the grid wrote the text.
function mbTuneGrid(root, st, scale, textarea, onText) {
  const q = (s) => root.querySelector(s), host = q(".mb-tgrid"), undo = [];
  let tune = null, focus = [0, 0];
  const rows = () => { const k = Math.max(0, MB_NAME.indexOf((st.key || "C").replace("#", "♯"))), base = 60 + k, out = [];
    for (let o = 0; o < 2; o++) for (const s of scale()) out.push(base + 12 * o + s);
    out.push(base + 24); return [...new Set(out)].sort((a, b) => b - a); };
  const name = (m) => `${MB_NAME[m % 12]}${Math.floor(m / 12) - 1}`;
  const covers = (r, c) => tune.notes.find((n) => n.midi === r && c >= n.at && c < n.at + n.len);
  function paint() {
    const read = mbReadTune(textarea.value || "");
    tune = read.why ? null : read;
    const rs = rows();
    if (tune && tune.notes.some((n) => !rs.includes(n.midi))) { tune = null; read.why = "some notes are outside the mood's scale in this key"; }
    q(".mb-tg-why").textContent = tune ? "" : `The grid can't show this tune: ${read.why}. Change it in the text, or press Without a tune to start the grid empty.`;
    host.hidden = !tune; q(".mb-tg .mb-line").hidden = !tune;
    if (!tune) { host.innerHTML = ""; return; }
    q(".mb-tg-bars").value = String(tune.bars);
    host.style.setProperty("--mb-cols", tune.bars * 8);
    host.innerHTML = rs.map((r, ri) => `<div class="mb-row" role="row"><span class="mb-rlabel" role="rowheader">${name(r)}</span>${Array.from({ length: tune.bars * 8 }, (_, c) => {
      const n = covers(r, c), head = n && n.at === c;
      return `<button type="button" class="mb-cell${n ? (head ? " mb-on" : " mb-held") : ""}${c % 2 === 0 ? " mb-q" : ""}${c % 8 === 0 ? " mb-bar" : ""}" role="gridcell" tabindex="${ri === focus[0] && c === focus[1] ? 0 : -1}" data-r="${r}" data-c="${c}" aria-label="${name(r)}, eighth ${c + 1}: ${head ? "a note" : n ? "held" : "empty"}"></button>`; }).join("")}</div>`).join("");
    if (!host.querySelector('[tabindex="0"]')) host.querySelector(".mb-cell").tabIndex = 0;
  }
  const write = () => { textarea.value = tune.notes.length ? mbWriteTune(tune, st.key, st.tempo) : ""; onText(); };
  const keep = () => { undo.push(textarea.value); q(".mb-tg-undo").disabled = false; };
  const toggle = (r, c) => {
    keep();
    const hit = tune.notes.find((n) => n.midi === r && n.at === c);
    tune.notes = tune.notes.filter((n) => !(c >= n.at && c < n.at + n.len) && n !== hit);   // (one note at a time in a column)
    if (!hit) {
      const len = Math.min(Number(q(".mb-tg-len").value), Math.ceil((c + 1) / 8) * 8 - c);
      tune.notes = tune.notes.filter((n) => n.at + n.len <= c || n.at >= c + len).map((n) => n.at < c && n.at + n.len > c ? { ...n, len: c - n.at } : n);
      tune.notes.push({ at: c, len, midi: r });
    }
    tune.notes.sort((a, b) => a.at - b.at); write();
  };
  host.onclick = (e) => { const b = e.target.closest(".mb-cell"); if (!b) return; focus = [rows().indexOf(Number(b.dataset.r)), Number(b.dataset.c)]; toggle(Number(b.dataset.r), Number(b.dataset.c)); host.querySelector(`.mb-cell[data-r="${b.dataset.r}"][data-c="${b.dataset.c}"]`)?.focus(); };
  host.onkeydown = (e) => {
    const b = e.target.closest(".mb-cell"); if (!b) return;
    const rs = rows(), mv = { ArrowLeft: [0, -1], ArrowRight: [0, 1], ArrowUp: [-1, 0], ArrowDown: [1, 0] }[e.key];
    if (mv) { e.preventDefault(); focus = [Math.max(0, Math.min(rs.length - 1, rs.indexOf(Number(b.dataset.r)) + mv[0])), Math.max(0, Math.min(tune.bars * 8 - 1, Number(b.dataset.c) + mv[1]))];
      b.tabIndex = -1; const n = host.querySelector(`.mb-cell[data-r="${rs[focus[0]]}"][data-c="${focus[1]}"]`); n.tabIndex = 0; n.focus(); }
  };
  q(".mb-tg-bars").onchange = (e) => { keep(); tune.bars = Number(e.target.value); tune.notes = tune.notes.filter((n) => n.at < tune.bars * 8).map((n) => ({ ...n, len: Math.min(n.len, tune.bars * 8 - n.at) })); write(); };
  q(".mb-tg-undo").onclick = () => { if (!undo.length) return; textarea.value = undo.pop(); q(".mb-tg-undo").disabled = !undo.length; onText(); };
  return { paint };
}
