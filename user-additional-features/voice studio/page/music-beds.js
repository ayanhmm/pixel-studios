// ------------------------------------------------------------ 🎼 Music beds (2026-12-09, asked by the owner)
// Quiet music under narration, made by code on this Mac from a fixed seed (the same settings always give the same track):
// a mood, a key, a tempo, a length and the instruments. Best at ambient and drone beds (tanpura and pad) and simple
// rhythmic ones (tabla and bass); it sounds like a synthesiser, not a recording. GET/POST voice-studio/music/…
const MB = { moods: null };
const MB_INS = { tanpura: ["🪕", "Tanpura drone"], pad: ["🎹", "Soft pad"], flute: ["🪈", "Flute-like lead"], tabla: ["🥁", "Tabla-like drums"], bass: ["🎸", "Bass"], piano: ["🎹", "Piano"] };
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
  const mood = () => cat.moods.find((m) => m.id === st.mood);
  modal(`<h2>🎼 Make a music bed${opts.title ? ` ${esc(opts.title)}` : ""} ${help("Quiet music for under a voice, made on this Mac by code: no download, no AI model, no copyright. The same settings always make the same track. It is a synthesiser: best at slow drone and pad beds, okay for a simple tabla loop.")}</h2>
    ${tabBar([["sound", "Sound"], ["set", "Settings"], ["tune", "Your own tune"]], "sound", { attr: "mbt", cls: "imp-tabs dc-tabs", label: "Making a music bed" })}
    <div class="mb-pane" data-mp="sound"><div class="mb-lab">Mood</div><div class="row" style="gap:6px;flex-wrap:wrap" data-nodirty>${cat.moods.map((m) => `<button type="button" class="tog mb-mood" data-m="${esc(m.id)}" aria-pressed="false" data-tip="${esc(m.about)}">${esc(m.name)}</button>`).join("")}</div>
      <div class="muted mb-about" style="font-size:12.5px;margin:8px 0 14px"></div>
    <div class="mb-lab">Instruments ${help("Which instruments play. At least one. A tune written below is played by the flute or the piano as well.")}</div><div class="row" style="gap:6px;flex-wrap:wrap">${cat.instruments.map((i) => `<button type="button" class="tog small mb-ins" data-i="${esc(i)}" aria-pressed="false">${MB_INS[i]?.[0] || "🎵"} ${esc(MB_INS[i]?.[1] || i)}</button>`).join("")}</div></div>
    <div class="mb-pane" data-mp="set" hidden><div class="mb-lab">Settings ${help("Key and tempo set the feel (picking a mood fills in good ones). Length: make it as long as the video, or a little longer: it fades out at the end. Seed: the notes are chosen from it, so a new seed is another track with the same settings (press the dice).")}</div><div class="row" style="gap:14px;flex-wrap:wrap;align-items:end">
      <label>Key<br><select class="mb-key">${cat.keys.map((k) => `<option>${esc(k)}</option>`).join("")}</select></label>
      <label>Tempo (bpm)<br><input type="number" class="mb-tempo" min="${cat.limits.tempo[0]}" max="${cat.limits.tempo[1]}" style="width:84px"></label>
      <label>Length (seconds)<br><input type="number" class="mb-length" min="${cat.limits.length[0]}" max="${cat.limits.length[1]}" style="width:84px" data-tip="5 to 120"></label>
      <label>Seed<br><span class="row" style="gap:4px"><input type="number" class="mb-seed" min="0" max="2147483647" style="width:120px"><button type="button" class="ghost small mb-dice" data-tip="Another track with the same settings">🎲</button></span></label></div></div>
    <div class="mb-pane" data-mp="tune" hidden><div class="mb-lab">A tune of your own, in ABC notation ${help("Leave it empty to let the mood make the music.")}</div>
      <div class="muted" style="font-size:12px;margin:6px 0">ABC is the standard plain-text format for tunes (abcnotation.com): notes <code>C D E F G A B c d</code>, lengths <code>C2 C/2</code>, rests <code>z</code>, bars <code>|</code>, repeats <code>|: :|</code>, chords in quotes <code>"Am"</code> (they drive the pad and bass). It starts with header lines and ends with the key, e.g. <code>L:1/4</code> <code>Q:1/4=90</code> <code>K:C</code>. It is only read as notes: nothing in it runs. The tune repeats to fill the length.</div>
      <textarea class="mb-abc" rows="8" spellcheck="false" style="width:100%;font-family:ui-monospace,Menlo,monospace;font-size:12px" placeholder='X:1&#10;T:My tune&#10;M:4/4&#10;L:1/4&#10;Q:1/4=90&#10;K:C&#10;"C"CCGG|"F"AAG2|'></textarea>
      <div class="row" style="gap:10px;align-items:center;margin-top:4px;flex-wrap:wrap"><label>Played by <select class="mb-melody"><option value="flute">🪈 flute</option><option value="piano">🎹 piano</option></select></label><button type="button" class="ghost small mb-abc-clear">✕ Without a tune</button><span class="muted mb-abc-state" style="font-size:12px"></span></div></div>
    <div class="mb-bar"><div class="row" style="gap:8px;align-items:center"><button type="button" class="mb-hear">▶ Hear it</button><span class="muted mb-state" style="font-size:12px"></span></div>
      <audio class="mb-audio" controls style="width:100%;margin-top:8px" hidden></audio>
      <div class="row" style="gap:8px;flex-wrap:wrap;align-items:end;margin-top:12px"><label style="flex:1;min-width:180px">Name<br><input class="mb-name" maxlength="80" style="width:100%" value="${esc(opts.name || "")}"></label>
      <label style="flex:1;min-width:160px">Tags<br><input class="mb-tags" maxlength="200" placeholder="e.g. temple, night" style="width:100%"></label>
      <button type="button" class="mb-save">💾 Save to Catalog → Audios</button></div></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), $$$ = (q) => root.querySelector(q);
  const showPane = (k) => { $$("[data-mp]", root).forEach((x) => { x.hidden = x.dataset.mp !== k; }); $$("[data-mbt]", root).forEach((b) => { b.classList.toggle("on", b.dataset.mbt === k); b.setAttribute("aria-selected", String(b.dataset.mbt === k)); }); };
  $$("[data-mbt]", root).forEach((b) => b.onclick = () => showPane(b.dataset.mbt));
  if (opts.start?.abc) showPane("tune");
  const paint = () => {
    $$(".mb-mood", root).forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.m === st.mood)));
    $$(".mb-ins", root).forEach((b) => b.setAttribute("aria-pressed", String(st.instruments.includes(b.dataset.i))));
    $$$(".mb-about").textContent = mood().about;
    $$$(".mb-key").value = st.key; $$$(".mb-tempo").value = st.tempo; $$$(".mb-length").value = st.length; $$$(".mb-seed").value = st.seed;
    if (!$$$(".mb-name").value || $$$(".mb-name").dataset.auto === "1") { $$$(".mb-name").value = `${mood().name} bed`; $$$(".mb-name").dataset.auto = "1"; }
  };
  $$(".mb-mood", root).forEach((b) => b.onclick = () => { const m = cat.moods.find((x) => x.id === b.dataset.m); Object.assign(st, { mood: m.id, key: m.key, tempo: m.tempo, instruments: [...m.instruments] }); heard = ""; paint(); });
  $$(".mb-ins", root).forEach((b) => b.onclick = () => { const i = b.dataset.i, on = st.instruments.includes(i); if (on && st.instruments.length === 1) { toast("A bed needs at least one instrument."); return; } st.instruments = on ? st.instruments.filter((x) => x !== i) : [...st.instruments, i]; heard = ""; paint(); });
  $$$(".mb-key").onchange = (e) => { st.key = e.target.value; heard = ""; };
  $$$(".mb-tempo").onchange = (e) => { st.tempo = Math.max(cat.limits.tempo[0], Math.min(cat.limits.tempo[1], Number(e.target.value) || mood().tempo)); heard = ""; paint(); };
  $$$(".mb-length").onchange = (e) => { st.length = Math.max(cat.limits.length[0], Math.min(cat.limits.length[1], Number(e.target.value) || 30)); heard = ""; paint(); };
  $$$(".mb-seed").onchange = (e) => { st.seed = Math.max(0, Math.min(2147483647, Math.floor(Number(e.target.value) || 0))); heard = ""; };
  $$$(".mb-dice").onclick = () => { st.seed = Math.floor(Math.random() * 1e9); heard = ""; paint(); };
  $$$(".mb-name").oninput = (e) => { e.target.dataset.auto = "0"; };
  // ABC notation: the text is read by the studio; its key, tempo and length fill the boxes, and the melody instrument is chosen here
  const abcPaint = () => { $$$(".mb-abc").value = st.abc || ""; $$$(".mb-melody").value = st.melody || "flute"; };
  const abcCheck = async () => {
    const text = $$$(".mb-abc").value;
    if (!text.trim()) { delete st.abc; delete st.melody; $$$(".mb-abc-state").textContent = ""; heard = ""; return; }
    const d = await fetch("/api/voice-studio/music/abc", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ abc: text }) }).then((r) => r.json()).catch(() => null);
    if (!root.isConnected) return;
    if (!d || d.error) { $$$(".mb-abc-state").textContent = "✗ " + (d?.error || "The tune couldn't be checked."); $$$(".mb-abc-state").style.color = "var(--bad, #e66)"; delete st.abc; return; }
    st.abc = text; st.melody = $$$(".mb-melody").value; heard = "";
    st.key = d.tonic;
    if (d.tempo >= cat.limits.tempo[0] && d.tempo <= cat.limits.tempo[1]) st.tempo = d.tempo;
    st.length = Math.max(cat.limits.length[0], Math.min(cat.limits.length[1], Math.ceil(d.beats * 60 / st.tempo) + 2));
    $$$(".mb-abc-state").style.color = "";
    $$$(".mb-abc-state").textContent = `✓ ${d.title ? `“${d.title}”, ` : ""}${d.notes} notes, ${d.voices} voice${d.voices === 1 ? "" : "s"}, ${d.chords} chord${d.chords === 1 ? "" : "s"}, key ${d.key}${d.tempo && d.tempo !== st.tempo ? ` (Q: ${d.tempo} is outside ${cat.limits.tempo[0]}–${cat.limits.tempo[1]} bpm)` : ""}`;
    paint();
  };
  $$$(".mb-abc").onchange = abcCheck;
  $$$(".mb-melody").onchange = (e) => { if (st.abc) st.melody = e.target.value; heard = ""; };
  $$$(".mb-abc-clear").onclick = () => { $$$(".mb-abc").value = ""; abcCheck(); };
  $$$(".mb-hear").onclick = async (e) => {
    if ($$$(".mb-abc").value.trim() !== (st.abc || "").trim()) await abcCheck();   // (a tune typed but not left yet)
    e.target.disabled = true; $$$(".mb-state").textContent = "Making it…";
    const d = await call("POST", "voice-studio/music/render", { settings: st }).catch(() => null);
    e.target.disabled = false; $$$(".mb-state").textContent = "";
    if (!d || !root.isConnected) return;
    const au = $$$(".mb-audio"); au.hidden = false; au.src = "/" + d.url + "?t=" + Date.now(); au.play().catch(() => {});
    heard = JSON.stringify(st); $$$(".mb-state").textContent = `${Math.round(d.duration)} s, ready`;
  };
  $$$(".mb-save").onclick = async (e) => {
    if ($$$(".mb-abc").value.trim() !== (st.abc || "").trim()) await abcCheck();
    const name = $$$(".mb-name").value.trim();
    if (!name) { toast("Give the bed a name first."); $$$(".mb-name").focus(); return; }
    e.target.disabled = true;
    const d = await call("POST", "voice-studio/music/save", { settings: st, name, tags: $$$(".mb-tags").value.split(",").map((t) => t.trim()).filter(Boolean) }).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in Catalog → Audios (a ${mood().name.toLowerCase()} music bed)`);
    MODAL.dirty = false; $("#modal").close(); opts.saved?.();
  };
  paint(); abcPaint();
}

