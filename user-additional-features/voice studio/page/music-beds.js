// ------------------------------------------------------------ 🎼 Music beds (2026-12-09, asked by the owner)
// Quiet music under narration, made by code on this Mac from a fixed seed (the same settings always give the same track):
// a mood, a key, a tempo, a length and the instruments. Best at ambient and drone beds (tanpura and pad) and simple
// rhythmic ones (tabla and bass); it sounds like a synthesiser, not a recording. GET/POST voice-studio/music/…
const MB = { moods: null };
const MB_INS = { tanpura: ["Tanpura drone", "a steady hum", '<path d="M12 3v11"/><circle cx="12" cy="17.500" r="3.500"/><path d="M10 5h4M10 8h4"/>'], pad: ["Soft pad", "a warm blanket", '<path d="M3 15c3-6 6-6 9 0s6 6 9 0"/><path d="M3 10c3-6 6-6 9 0s6 6 9 0"/>'],
  flute: ["Flute", "a light tune", '<path d="M4 17L19 5l1.500 2L5.500 19z"/><path d="M10 13.500h.01M13 11h.01M16 8.700h.01"/>'], tabla: ["Tabla drums", "a soft beat", '<ellipse cx="12" cy="8" rx="7" ry="3"/><path d="M5 8l1.500 9c1 2.500 10 2.500 11 0L19 8"/>'],
  bass: ["Bass", "low and deep", '<path d="M4 9v6M8 6v12M12 9v6M16 4v16M20 10v4"/>'], piano: ["Piano", "clear notes", '<rect x="3.500" y="5" width="17" height="14" rx="1.500"/><path d="M9 5v8M15 5v8M9 13v6M15 13v6"/>'] };
// a mood's picture: a line of the feel it has, in its own colour (2026-12-30: the two moods with a beat use the theme's colours)
const MB_PIC = { calm: ["#5b8def", "M0 24C20 10 30 10 50 24S80 38 100 24S130 10 150 24S180 38 200 24"], tense: ["#8d6bd6", "M0 28L18 24 30 30 44 16 56 34 70 20 84 32 98 10 112 36 126 18 140 30 154 14 168 32 182 22 200 28"],
  epic: ["#e0823a", "M0 40L30 28 52 34 84 10 104 24 128 4 156 28 176 20 200 40"], playful: ["#2fae7a", "M0 36Q14 4 28 36Q42 8 56 36Q70 2 84 36Q98 10 112 36Q126 4 140 36Q154 8 168 36Q182 6 200 36"], devotional: ["#d6a021", "M0 36C40 36 60 30 78 20C88 14 96 4 100 2C104 4 112 14 122 20C140 30 160 36 200 36"],
  "hip-hop": ["var(--accent)", "M0 36L12 36 14 8 18 36 50 36 52 16 56 36 62 36 64 8 68 36 100 36 102 8 106 36 112 36 114 22 118 36 150 36 152 16 156 36 162 36 164 8 168 36 200 36"],
  "dark-trap": ["var(--muted)", "M0 40L10 40 12 6 16 40 30 40 32 24 34 40 38 40 40 26 42 40 46 40 48 28 50 40 60 40 62 6 66 40 90 40 92 20 94 40 98 40 100 22 102 40 106 40 108 24 110 40 130 40 132 6 136 40 160 40 162 18 164 40 200 40"] };
const mbPicture = (id) => { const [c, d] = MB_PIC[id] || MB_PIC.calm; return `<svg viewBox="0 0 200 44" preserveAspectRatio="none" aria-hidden="true" style="color:${c}"><path d="${d} V44 H0 Z" fill="currentColor" opacity=".16"/><path d="${d}" fill="none" stroke="currentColor" stroke-width="2.500" vector-effect="non-scaling-stroke" stroke-linejoin="round"/></svg>`; };
async function mbLoad() {
  if (!MB.moods) MB.moods = await fetch("/api/voice-studio/music/moods").then((r) => r.json()).catch(() => null);
  return MB.moods;
}
async function musicBed(opts = {}) {
  const cat = await mbLoad();
  if (!cat) { toast("The music beds can't be reached: is the voice studio add-on running?"); return; }
  const first = cat.moods.find((m) => m.id === opts.start?.mood) || cat.moods[0];
  const st = { mood: first.id, key: first.key, tempo: first.tempo, length: 30, instruments: [...first.instruments], seed: Math.floor(Math.random() * 1e9), ...(opts.start || {}) };
  let heard = "";
  const own = () => ["music bed", st.mood, "music"];   // the tags it always gets (the server gives them too)
  const mood = () => cat.moods.find((m) => m.id === st.mood);
  const SL = [{ k: "tempo", label: "Speed", lo: cat.limits.tempo[0], hi: cat.limits.tempo[1], step: 1, unit: "beats a minute", scale: "lin", def: first.tempo, ends: ["slow", "lively"] },
    { k: "length", label: "Length", lo: cat.limits.length[0], hi: cat.limits.length[1], step: 1, unit: "s", scale: "lin", def: 30, ends: ["short", "2 minutes"], tip: "As long as the video, or a little longer: it fades out at the end" }];
  // (2026-12-26, owner: its look "can still be improved") one page, easiest first, like the sound effect maker: a mood, the player, then what
  // plays and how; a tune of your own is folded away
  modal(`<h2>Make a music bed${opts.title ? ` ${esc(opts.title)}` : ""} ${help("Music made on this Mac: quiet music for under a voice, or a beat to rap over. Pick a mood to start, then change the instruments, the beat or the tune. No download, no AI model, no copyright. The same settings always make the same track. It sounds like a synthesiser, not a recording, and it doesn't sing.")}</h2>
    <h3 class="sd-h">Pick a mood</h3>
    <div class="mb-moods" data-nodirty>${cat.moods.map((m) => `<button type="button" class="mb-mood" data-m="${esc(m.id)}" aria-pressed="false">${mbPicture(m.id)}<b>${esc(m.name)}</b><span class="muted">${esc(m.about)}</span></button>`).join("")}</div>
    <div class="sd-card" data-nodirty>${sdPlayerHtml("mb-hear")}
      <div class="sx-tools"><button type="button" class="ghost small mb-dice" data-tip="The same mood and settings with other notes">Another tune</button><span class="muted mb-state" role="status"></span></div></div>
    <div class="mb-two">
      <div class="sd-card"><h3 class="sd-h">Instruments ${help("Which instruments play: at least one, unless there is a beat. A tune of your own is played by the flute or the piano as well.")}</h3>
        <div class="mb-inss">${cat.instruments.map((i) => `<button type="button" class="mb-ins" data-i="${esc(i)}" aria-pressed="false"><svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="1.700" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${MB_INS[i]?.[2] || '<circle cx="12" cy="12" r="6"/>'}</svg><span><b>${esc(MB_INS[i]?.[0] || i)}</b><small class="muted">${esc(MB_INS[i]?.[1] || "")}</small></span></button>`).join("")}</div></div>
      <div class="sd-card mb-how"><h3 class="sd-h">Speed, length and key ${help("Picking a mood fills in good ones. The key is the note the music rests on. The track number decides its notes: the same number with the same settings is the same track.")}</h3>
        <div class="mb-sls"></div>
        <div class="mb-line"><label>Key <select class="mb-key">${cat.keys.map((k) => `<option>${esc(k)}</option>`).join("")}</select></label><label>Track number <input type="number" class="mb-seed" min="0" max="2147483647"></label></div></div></div>
    ${mbBeatHtml()}
    ${mbVolumesHtml()}
    <details class="sd-card mb-own" ${opts.start?.abc ? "open" : ""}><summary>Your own tune <span class="muted">write the notes yourself (optional)</span></summary>
      <div class="mb-ownb"><div><textarea class="mb-abc" rows="8" spellcheck="false" aria-label="Your tune, in ABC notation" placeholder='X:1&#10;T:My tune&#10;M:4/4&#10;L:1/4&#10;Q:1/4=90&#10;K:C&#10;"C"CCGG|"F"AAG2|'></textarea>
        <div class="row" style="gap:10px;align-items:center;margin-top:8px;flex-wrap:wrap"><label class="mb-by">Played by <select class="mb-melody"><option value="flute">flute</option><option value="piano">piano</option></select></label><button type="button" class="ghost small mb-abc-clear">Without a tune</button></div><div class="muted mb-abc-state" role="status"></div>${mbTuneGridHtml()}</div>
        <div class="muted mb-abc-help"><b>How to write it</b><br>It uses ABC notation, plain text for tunes (abcnotation.com).<ul><li>Notes: <code>C D E F G A B c d</code></li><li>Longer, shorter: <code>C2 C/2</code></li><li>Rest: <code>z</code>, bar: <code>|</code>, repeat: <code>|: :|</code></li><li>Chords, for the pad and bass: <code>"Am"</code></li><li>First lines: <code>L:1/4</code> <code>Q:1/4=90</code>, and last the key <code>K:C</code></li></ul>Leave it empty and the mood makes the music. The tune repeats to fill the length.</div></div></details>
    ${detailsBoard({ name: opts.name || "", nameCls: "mb-name", namePlaceholder: "Name this music", tags: "", own: own(), note: "Saved in the library's Audios as music.", buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="mb-save" data-tip="Keeps it with your audios in the library: any video can use it, as music, a voice or a sound effect">Save to library</button>` })}`, () => true, { cls: "wide xwide", nodirty: true });
  const root = $("#modal-body"), $$$ = (q) => root.querySelector(q), named = suggestName($$$(".mb-name")); wireTagEditors(root); sdEnter(root);
  const player = sdPlayer(root, () => { if (heard && heard === JSON.stringify(st) && $$$(".mb-abc").value.trim() === (st.abc || "").trim()) return true; hear(); return false; });
  const changed = () => { heard = ""; player.clear("not made yet"); $(".sd-play", root).disabled = false; vols?.paint(); };
  // (2026-12-30) the beat, each part's loudness and the tune grid (music-bed-beat.js, music-bed-tune.js)
  if (st.beat === undefined && first.beat && !opts.start) st.beat = JSON.parse(JSON.stringify(first.beat));
  const beat = mbBeatWire(root, st, cat, changed, player), vols = mbVolumesWire(root, st, changed);
  const grid = mbTuneGrid(root, st, () => mood().scale || [0, 2, 4, 5, 7, 9, 11], $$$(".mb-abc"), () => abcCheck());
  const paint = () => {
    $$(".mb-mood", root).forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.m === st.mood)));
    $$(".mb-ins", root).forEach((b) => b.setAttribute("aria-pressed", String(st.instruments.includes(b.dataset.i))));
    $$$(".mb-key").value = st.key; $$$(".mb-seed").value = st.seed;
    sdRedraw($$$(".mb-sls"), SL.map((f) => sdSlider(f, st[f.k])).join(""));
    sdSliders($$$(".mb-sls"), SL, (f, v, done) => { st[f.k] = v; if (done) changed(); });
    named(`${mood().name} bed`);
    beat.paint(); vols.paint(); grid.paint();
  };
  $$(".mb-mood", root).forEach((b) => b.onclick = () => { const m = cat.moods.find((x) => x.id === b.dataset.m); Object.assign(st, { mood: m.id, key: m.key, tempo: m.tempo, instruments: [...m.instruments] }); beat.moodChanged(m); detailsOwn(root, own()); changed(); paint(); hear(); });
  $$(".mb-ins", root).forEach((b) => b.onclick = () => { const i = b.dataset.i, on = st.instruments.includes(i); if (on && st.instruments.length === 1 && !st.beat) { toast("A bed needs at least one instrument, or a beat."); return; } st.instruments = on ? st.instruments.filter((x) => x !== i) : [...st.instruments, i]; changed(); paint(); });
  $$$(".mb-key").onchange = (e) => { st.key = e.target.value; changed(); grid.paint(); };
  $$$(".mb-seed").onchange = (e) => { st.seed = Math.max(0, Math.min(2147483647, Math.floor(Number(e.target.value) || 0))); changed(); };
  $$$(".mb-dice").onclick = () => { st.seed = Math.floor(Math.random() * 1e9); changed(); paint(); hear(); };
  // ABC notation: the text is read by the studio; its key, tempo and length fill the boxes, and the melody instrument is chosen here
  const abcPaint = () => { $$$(".mb-abc").value = st.abc || ""; $$$(".mb-melody").value = st.melody || "flute"; };
  const abcCheck = async () => {
    const text = $$$(".mb-abc").value;
    if (!text.trim()) { delete st.abc; delete st.melody; $$$(".mb-abc-state").textContent = ""; changed(); grid.paint(); return; }
    const d = await fetch("/api/voice-studio/music/abc", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ abc: text }) }).then((r) => r.json()).catch(() => null);
    if (!root.isConnected) return;
    if (!d || d.error) { $$$(".mb-abc-state").textContent = "✗ " + (d?.error || "The tune couldn't be checked."); $$$(".mb-abc-state").style.color = "var(--bad, #e66)"; delete st.abc; grid.paint(); return; }
    st.abc = text; st.melody = $$$(".mb-melody").value; changed();
    st.key = d.tonic;
    if (d.tempo >= cat.limits.tempo[0] && d.tempo <= cat.limits.tempo[1]) st.tempo = d.tempo;
    st.length = Math.max(cat.limits.length[0], Math.min(cat.limits.length[1], Math.ceil(d.beats * 60 / st.tempo) + 2));
    $$$(".mb-abc-state").style.color = "";
    $$$(".mb-abc-state").textContent = `✓ ${d.title ? `“${d.title}”, ` : ""}${d.notes} notes, ${d.voices} voice${d.voices === 1 ? "" : "s"}, ${d.chords} chord${d.chords === 1 ? "" : "s"}, key ${d.key}${d.tempo && d.tempo !== st.tempo ? ` (Q: ${d.tempo} is outside ${cat.limits.tempo[0]}–${cat.limits.tempo[1]} bpm)` : ""}`;
    paint();
  };
  $$$(".mb-abc").onchange = abcCheck;
  $$$(".mb-melody").onchange = (e) => { if (st.abc) st.melody = e.target.value; changed(); };
  $$$(".mb-abc-clear").onclick = () => { $$$(".mb-abc").value = ""; abcCheck(); };
  // ---- hearing it: made by the studio unless this very one is already made (asked: only the last press plays)
  let asked = 0;
  async function hear() {
    if ($$$(".mb-abc").value.trim() !== (st.abc || "").trim()) await abcCheck();   // (a tune typed but not left yet)
    const now = JSON.stringify(st), n = ++asked;
    $$$(".mb-state").textContent = "Making it…";
    const d = await call("POST", "voice-studio/music/render", { settings: st }).catch(() => null);
    if (n !== asked || !root.isConnected || !$("#modal").open) return;
    $$$(".mb-state").textContent = "";
    if (!d || now !== JSON.stringify(st)) return;
    heard = now; player.load(`/${d.url}?t=${Date.now()}`, d.duration, true);
  }
  $$$(".mb-save").onclick = async (e) => {
    if ($$$(".mb-abc").value.trim() !== (st.abc || "").trim()) await abcCheck();
    const name = $$$(".mb-name").value.trim();
    if (!name) { toast("Give the bed a name first."); $$$(".mb-name").focus(); return; }
    e.target.disabled = true;
    const d = await call("POST", "voice-studio/music/save", { settings: st, name, tags: detailsOf(root).tags }).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in Library → Audios (a ${mood().name.toLowerCase()} music bed)`);
    MODAL.dirty = false; $("#modal").close(); opts.saved?.();
  };
  abcPaint(); paint(); changed();
}

