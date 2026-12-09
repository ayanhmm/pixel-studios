// 🎙 Voice studio: an add-on of Pixel Studios (2026-12-03). Loaded by the studio's page after app.js when this folder is
// in Pixel Studios/user-additional-features/ (it uses the page's helpers: modal, call, $, esc…). On its own it's the same
// page (start.sh runs a private studio showing only /addon/voice-studio). It registers what it offers in ADDONS["voice-studio"].
// ------------------------------------------------------------ 🎙 Voice studio (2026-12-02, asked by Ayan)
// Record a voice live, take after take, with the words in front of you (they scroll as you speak); bring in files or
// Catalog audio too. Each take is trimmed, put in order (drag), given a gap after it and its own volume. Then: ✨ Clean
// (cut silence, remove noise and rumble, a noise gate, de-ess, compress, level the loudness), 🎭 Voice (pitch and speed,
// bass and treble, echo, radio / telephone / robot, ready presets), 🔊 Sound effects at moments, 🎚 Finish (fades,
// gain). ▶ Hear it renders the result on this Mac with ffmpeg (light: no model, no GPU); Save keeps it in Catalog →
// Audios as a voiceover tagged “user recording” (and as the scene's voice when it was opened from a scene). The browser
// records (MediaRecorder); the server only converts and filters. Opened from a scene's Voice tab → 🎙 Voiceover, and
// from Catalog → Audios → ＋ Add audio → 🎙 Voice studio.
const VS = { st: null, hist: [], fut: [], tab: "clean", preview: null, previewKey: "", busy: false, opts: null, cursor: {}, mine: [], naming: null };
// (2026-12-08, Ayan) your own voices: named settings of the Voice and Clean tabs (GET/POST/DELETE voice-studio/voices),
// listed with the ready-made ones in the Voice tab's dropdown. Picking one copies its settings (changing it later changes
// nothing already set). VS.naming: the name box under it ({mode: "new" | "rename", id}).
async function vsLoadMine(root) {
  const d = await call("GET", "voice-studio/voices").catch(() => null);
  VS.mine = d?.voices || [];
  if (root?.isConnected) { vsTakes(root); if (VS.tab === "voice") vsPolish(root); }   // (a take's row names yours too)
}
const vsMineOf = (id) => VS.mine.find((v) => v.id === id);
// a take changed away from one of yours: it still knows which (for 💾 Update it), and no longer says it's that one
const vsLeave = (cur, clean = false) => { if (!cur || !vsMineOf(cur.preset)) return; cur.mine = cur.preset; if (clean) cur.preset = ""; };
// a new take's settings: the selected take's (so takes recorded one after another sound alike), else none
const vsNewSettings = () => { const s0 = VS.st?.pieces[VS.st.sel]; return s0 ? { clean: { ...s0.clean }, voice: { ...s0.voice }, preset: s0.preset } : { clean: { ...VS_CLEAN0 }, voice: { ...VS_VOICE0 }, preset: "natural" }; };
const VS_REC = { stream: null, rec: null, chunks: [], t0: 0, tick: 0, raf: 0, an: null, paused: false, pausedAt: 0, pausedFor: 0, scroll: 0 };
let VS_AC = null;
const vsAc = () => (VS_AC ||= new (window.AudioContext || window.webkitAudioContext)());
const VS_PEAKS = {};   // url → peaks (a waveform's bars), or a promise of them
const VS_CLEAN0 = { trim_silence: false, denoise: "off", rumble: false, gate: false, deess: false, compress: false, normalize: false };
const VS_VOICE0 = { pitch: 0, speed: 1, echo: "none", look: "none", bass: 0, treble: 0, autotune: "off", key: "auto", scale: "auto" };   // (2026-12-02) autotune finds the key itself unless one is picked
const VS_KEYS = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];
const VS_PRESETS = [["natural", "🙂 Natural", {}], ["deeper", "🐻 Deeper", { pitch: -3, bass: 3 }], ["higher", "🐦 Higher", { pitch: 3, treble: 2 }],
  ["narrator", "🎙 Narrator", { pitch: -1, bass: 2, treble: 1 }], ["giant", "👹 Giant", { pitch: -7, bass: 4, echo: "hall" }], ["chipmunk", "🐿 Chipmunk", { pitch: 7, speed: 1.1 }],
  ["radio", "📻 Radio", { look: "radio" }], ["telephone", "☎ Telephone", { look: "telephone" }], ["robot", "🤖 Robot", { look: "robot" }], ["cave", "🕳 Cave", { echo: "cave" }], ["autotune", "🎵 Autotune", { autotune: "hard" }]];
const VS_CLEAN_ROWS = [["trim_silence", "Cut the silence at the start and end", "The quiet before you start speaking and after you stop is cut away."],
  ["rumble", "Remove rumble", "Cuts the low hum of fans, traffic and desk knocks (below 80 Hz): your voice stays as it is."],
  ["gate", "Noise gate", "Silences the quiet hiss between your words."],
  ["deess", "De-ess", "Softens sharp “s” and “sh” sounds."],
  ["compress", "Even out the loud and soft words", "A gentle compressor: soft words come up, loud ones come down, so it sounds steady."],
  ["normalize", "Level the loudness", "Levels the whole voice to about -16 LUFS, the loudness most reels and podcasts use."]];

function voiceStudio(opts) {
  VS.opts = opts;
  VS.st = { pieces: [], finish: { fade_in: 0, fade_out: 0, gain: 0 }, sfx: [], sel: 0 };
  VS.hist = []; VS.fut = []; VS.preview = null; VS.previewKey = ""; VS.tab = "clean"; VS.cursor = {}; VS.naming = null;
  const kept = opts.start?.length === 1 && audioOf(opts.start[0].audio)?.studio;   // a voice saved here before: its takes and settings again
  if (kept) {
    VS.st.pieces = (kept.pieces || []).map((x) => { const a = x.audio && audioOf(x.audio);
      return { ...x, url: x.url ? "/" + String(x.url).split("/").map(encodeURIComponent).join("/") : a ? audUrl(a) : "", duration: x.duration || a?.duration || 0,
        name: x.name || a?.name || "Take", from: x.from || 0, to: x.to || 0, gap: x.gap || 0, volume: x.volume ?? 100, clean: { ...VS_CLEAN0, ...(x.clean || kept.clean || {}) }, voice: { ...VS_VOICE0, ...(x.voice || kept.voice || {}) }, preset: x.preset || "" }; }).filter((p) => p.url);
    VS.st.finish = { ...VS.st.finish, ...(kept.finish || {}) }; VS.st.sfx = [...(kept.sfx || [])];
    if (!opts.target && !opts.script) opts.script = kept.lyrics || audioOf(opts.start[0].audio)?.lyrics || "";   // (2026-12-08) its lyrics again
  } else {
    VS.st.pieces = (opts.start || []).map((x) => { const a = x.audio && audioOf(x.audio); return a ? { audio: a.id, name: a.name.slice(0, 40), url: audUrl(a), duration: a.duration, from: 0, to: 0, gap: 0, volume: 100, ...vsNewSettings() } : null; }).filter(Boolean);
  }
  const tags0 = ["user recording", ...(opts.target ? ["voiceover"] : [])].join(", ");
  // (2026-12-08, Ayan: "no option to add lyrics" on the studio on its own) not for a scene: the words are yours to type or
  // paste (they scroll while you record, as a scene's narration does) and are kept with the voice, each word timed
  const lyr = !opts.target;
  modal(`<div class="vs">
    <div class="vs-head"><div><h2>🎙 Voice studio</h2><div class="muted" style="font-size:13px">For ${esc(opts.title)}. Record, trim, clean, shape, then save. ${help("Everything is done on this Mac and kept light: your browser records, and ffmpeg trims, joins and filters (no AI model, nothing uploaded anywhere). Takes you don't save are cleared after a day.")}</div></div>
      <div class="row" style="gap:4px"><button type="button" class="ghost small icon-only vs-undo" data-tip="Undo in the studio (⌘Z)" aria-label="Undo">↶</button><button type="button" class="ghost small icon-only vs-redo" data-tip="Redo (⇧⌘Z)" aria-label="Redo">↷</button></div></div>
    <div class="vs-top">
      <section class="vs-rec card"><div class="vs-rec-main">
          <button type="button" class="vs-recbtn" aria-label="Record" data-tip="Record a take (R)"><span></span></button>
          <div class="grow"><div class="vs-time">0:00.0</div><div class="vs-meter" aria-hidden="true"><i></i></div><div class="vs-rec-state muted">Ready. Press ● (or R) to record a take.</div></div>
          <button type="button" class="ghost small vs-pause" hidden>⏸ Pause</button></div>
        <div class="vs-count" hidden></div>
        <details class="vs-recset"><summary>Microphone and recording</summary><div class="ss-grid" style="margin-top:6px">
          <label>Microphone</label><select class="vs-mic"><option value="">The Mac's default</option></select>
          <label>Count in</label><label class="check" style="margin:0"><input type="checkbox" class="vs-countin" checked> 3, 2, 1 before it starts</label>
          <label>Browser cleanup</label><label class="check" style="margin:0"><input type="checkbox" class="vs-bns" checked> The browser's own noise suppression while recording</label></div></details></section>
      <section class="vs-script card"><div class="row between"><b style="font-size:13px">📜 ${lyr ? "Lyrics" : "Your words"}${lyr ? ` ${help("Type or paste the words (a song's lyrics, a script) to read while you record: they scroll as you speak. They're saved with the voice, and each word is timed (by the word-timing model when there is one, else spread over where you speak). 🎙 Edit opens the voice with them again.")}` : ""}</b><span class="row" style="gap:6px"><label class="check" style="margin:0;font-size:12px"><input type="checkbox" class="vs-roll" checked> Scroll while recording</label>
          <input type="range" class="vs-wpm" min="80" max="220" step="10" value="140" aria-label="Words a minute" data-tip="How fast it scrolls (words a minute)" style="width:90px"></span></div>
        ${lyr ? `<textarea class="vs-prompter vs-lyrics" maxlength="4000" aria-label="Lyrics: the words to read while recording" placeholder="Type or paste the words here (a song's lyrics, a script). They scroll while you record, and are saved with the voice.">${esc(opts.script || "")}</textarea>`
          : `<div class="vs-prompter" tabindex="0">${opts.script ? esc(opts.script).replace(/\n/g, "<br>") : `<span class="muted">No words for this one: just speak.</span>`}</div>`}</section>
    </div>
    <section class="card vs-takes-card"><div class="row between"><b style="font-size:13px">🎞 Takes &amp; clips <span class="muted vs-total" style="font-weight:400"></span></b>
        <span class="row" style="gap:6px"><select class="vs-addaud" style="width:auto" aria-label="Add one of your audios"><option value="">＋ From Catalog → Audios…</option>${[...(S.audio || [])].sort((a, b) => String(a.name).localeCompare(String(b.name))).map((a) => `<option value="${esc(a.id)}">${a.kind === "voice" ? "🎙" : a.kind === "effect" ? "🔊" : "🎵"} ${esc(a.name)} (${secs(a.duration)} s)</option>`).join("")}</select>
          <label class="ghost-btn small" style="cursor:pointer">⬆ A file<input type="file" class="vs-file" hidden accept=".mp3,.m4a,.wav,.aac,.ogg,.flac,audio/*"></label></span></div>
      <div class="muted" style="font-size:12px;margin:4px 0 8px">They play one after another, top to bottom: drag ⠿ to reorder, set where each starts and ends, a gap after it and its volume.</div>
      <div class="vs-takes"></div></section>
    <section class="card vs-polish"><div class="vs-ptabs" role="tablist"></div><div class="vs-pbody"></div></section>
    <section class="card vs-result"><div class="row" style="gap:10px;flex-wrap:wrap"><button type="button" class="vs-hear">▶ Hear the result</button><span class="vs-res-note muted" style="font-size:12px">Hear it before you save: it's made from your takes and settings.</span></div>
      <canvas class="vs-res-wave" height="56" hidden></canvas></section>
    <section class="vs-save card"><div class="ss-grid"><label>Name</label><input name="name" maxlength="80" required value="${esc(opts.name || "My voiceover")}">
      <label>Tags</label><div>${tagEditor("tags", tags0)}</div></div>
      <div class="muted" style="font-size:12px;margin-top:6px">${opts.target ? "Saved as this scene's voice (its words timed when the project has word timing), and in Catalog → Audios as a voiceover." : "Saved in Catalog → Audios as a voiceover."} “user recording” is always one of its tags.</div></section>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button value="save" class="vs-save-btn" formnovalidate>${opts.target ? "💾 Save as this scene's voice" : "💾 Save to Catalog → Audios"}</button></div>
  </div>`, async (fd) => vsSave(fd), { cls: "wide xwide vs-pop", onClose: vsStop });
  const root = $("#modal-body");
  wireTagEditors(root);
  $(".vs-lyrics", root)?.addEventListener("input", (e) => { VS.opts.script = e.target.value; MODAL.dirty = true; });
  wireVoiceStudio(root);
  vsLoadMine(root);
}

const vsPlanOf = (st) => ({
  pieces: st.pieces.map((p) => ({ ...(p.piece ? { piece: p.piece } : { audio: p.audio }), name: p.name || "", duration: p.duration, ...(p.from > 0 ? { from: +p.from.toFixed(2) } : {}),
    ...(p.to > 0 && p.to < p.duration - 0.02 ? { to: +p.to.toFixed(2) } : {}), ...(p.gap > 0 ? { gap: p.gap } : {}), ...(p.volume !== 100 ? { volume: p.volume } : {}),
    clean: p.clean || VS_CLEAN0, voice: p.voice || VS_VOICE0, ...(p.preset ? { preset: p.preset } : {}) })),
  finish: st.finish, sfx: st.sfx.filter((x) => x.audio) });
// what a take's settings do, in a few words (shown on its row)
const vsSummary = (p) => { const c = p.clean || {}, v = p.voice || {}, on = VS_CLEAN_ROWS.filter(([k]) => c[k]).length + (c.denoise && c.denoise !== "off" ? 1 : 0);
  const pr = VS_PRESETS.find(([k]) => k === p.preset && k !== "natural"), my = vsMineOf(p.preset);
  const vo = pr ? pr[1] : my ? `★ ${my.name}` : [v.pitch ? `${v.pitch > 0 ? "+" : ""}${v.pitch} st` : "", v.speed && v.speed !== 1 ? `${v.speed}×` : "", v.echo && v.echo !== "none" ? v.echo : "", v.look && v.look !== "none" ? v.look : "", v.autotune && v.autotune !== "off" ? `autotune ${v.autotune}${v.scale === "chromatic" ? " chromatic" : (v.key || "auto") === "auto" && (v.scale || "auto") === "auto" ? " (finds the key)" : ` ${(v.key || "auto") === "auto" ? "key found" : v.key} ${(v.scale || "auto") === "auto" ? "" : v.scale}`.trimEnd()}` : ""].filter(Boolean).join(" · ");
  return [on ? `✨ ${on} clean` : "", vo ? `🎭 ${vo}` : ""].filter(Boolean).join("  ") || "as recorded"; };
function vsSnap() { VS.hist.push(JSON.stringify(VS.st)); if (VS.hist.length > 60) VS.hist.shift(); VS.fut.length = 0; }
function vsChanged(root, what = "all") { MODAL.dirty = true; vsResultNote(root); if (what === "all" || what === "takes") vsTakes(root); if (what === "all" || what === "polish") vsPolish(root); vsUndoBtns(root); }
function vsUndoBtns(root) { const u = $(".vs-undo", root), r = $(".vs-redo", root); if (u) u.disabled = !VS.hist.length; if (r) r.disabled = !VS.fut.length; }
function vsResultNote(root) {
  if (!$(".vs-res-note", root)) return;
  const fresh = VS.preview && VS.previewKey === JSON.stringify(vsPlanOf(VS.st));
  $(".vs-res-note", root).textContent = !VS.st.pieces.length ? "Record a take (or add a clip) first." : fresh ? `The result: ${secs(VS.preview.duration)} s.${VS.preview.keys?.length ? ` Autotune found: ${VS.preview.keys.join("; ")}.` : ""}` : VS.preview ? "Changed since you heard it: ▶ to hear it again." : "Hear it before you save: it's made from your takes and settings.";
}

// ---- waveforms
async function vsPeaks(url, n = 240) {
  if (Array.isArray(VS_PEAKS[url])) return VS_PEAKS[url];
  if (VS_PEAKS[url]) return VS_PEAKS[url];
  VS_PEAKS[url] = (async () => {
    const buf = await fetch(url).then((r) => r.arrayBuffer());
    const au = await vsAc().decodeAudioData(buf), ch = au.getChannelData(0), step = Math.max(1, Math.floor(ch.length / n)), out = [];
    for (let i = 0; i < n; i++) { let m = 0; for (let j = i * step, e = Math.min(ch.length, j + step); j < e; j += 4) m = Math.max(m, Math.abs(ch[j])); out.push(m); }
    const top = Math.max(0.05, ...out);
    return (VS_PEAKS[url] = out.map((x) => x / top));
  })().catch(() => (VS_PEAKS[url] = []));
  return VS_PEAKS[url];
}
function vsDraw(cv, peaks, from = 0, to = 1, at = -1, cut = -1) {
  const dpr = window.devicePixelRatio || 1, w = cv.clientWidth || 400, h = cv.clientHeight || 48;
  cv.width = w * dpr; cv.height = h * dpr;
  const g = cv.getContext("2d"); g.scale(dpr, dpr); g.clearRect(0, 0, w, h);
  const css = getComputedStyle(document.documentElement), on = css.getPropertyValue("--accent").trim() || "#6aa8ff", off = css.getPropertyValue("--muted").trim() || "#888";
  const bw = w / Math.max(1, peaks.length);
  peaks.forEach((p, i) => { const x = i * bw, f = (i + 0.5) / peaks.length, bh = Math.max(1.5, p * (h - 6));
    g.fillStyle = f >= from && f <= to ? on : off; g.globalAlpha = f >= from && f <= to ? 0.95 : 0.3; g.fillRect(x + 0.5, (h - bh) / 2, Math.max(1, bw - 1), bh); });
  g.globalAlpha = 1;
  if (cut >= 0) { g.fillStyle = css.getPropertyValue("--warn").trim() || "#e8a33d"; g.fillRect(cut * w - 1, 0, 2, h); g.beginPath(); g.moveTo(cut * w - 5, 0); g.lineTo(cut * w + 5, 0); g.lineTo(cut * w, 6); g.fill(); }
  if (at >= 0) { g.fillStyle = css.getPropertyValue("--text").trim() || "#fff"; g.fillRect(at * w, 0, 1.5, h); }
}

// a take's waveform: its kept part bright, its cut line (orange) where the waveform was clicked, and where it's playing
function vsWave(box, i, at = -1) {
  const p = VS.st.pieces[i], cv = $(`.vs-take[data-i="${i}"] .vs-wave`, box);
  if (!p || !cv) return;
  vsPeaks(p.url).then((pk) => { if (!cv.isConnected) return; vsDraw(cv, pk, (p.from || 0) / p.duration, (p.to > 0 ? p.to : p.duration) / p.duration, at >= 0 ? at / p.duration : -1, VS.cursor[i] != null ? VS.cursor[i] / p.duration : -1); });
}
// ---- the takes
function vsTakes(root) {
  const ps = VS.st.pieces, box = $(".vs-takes", root);
  if (!box) return;
  const total = ps.reduce((t, p) => t + Math.max(0, (p.to > 0 ? p.to : p.duration) - (p.from || 0)) + (p.gap || 0), 0);
  $(".vs-total", root).textContent = ps.length ? `· ${ps.length} · about ${secs(total)} s` : "";
  if (VS.st.sel >= ps.length) VS.st.sel = Math.max(0, ps.length - 1);
  box.innerHTML = ps.length ? ps.map((p, i) => `<div class="vs-take ${i === VS.st.sel ? "sel" : ""}" data-i="${i}">
      <span class="vs-grip" draggable="true" data-tip="Drag to reorder" aria-label="Drag to reorder" role="img">⠿</span>
      <button type="button" class="small icon-only vs-tplay" data-tip="Listen to this one (its start to its end)" aria-label="Listen">▶</button>
      <div class="vs-tmain"><div class="row" style="gap:6px"><input class="vs-tname" value="${esc(p.name || `Take ${i + 1}`)}" maxlength="40" aria-label="Its name"><span class="muted" style="font-size:12px;white-space:nowrap">${secs(p.duration)} s${p.piece ? "" : " · from Catalog"}</span>
          <button type="button" class="vs-tset ${i === VS.st.sel ? "on" : ""}" data-tip="Its own cleaning and voice: edit them below">${esc(vsSummary(p))}</button></div>
        <canvas class="vs-wave" height="44"></canvas>
        <div class="vs-tnums"><label>Starts <input type="number" class="vs-from" min="0" max="${secs(p.duration)}" step="any" value="${secs(p.from || 0)}"> s</label>
          <label>Ends <input type="number" class="vs-to" min="0" max="${secs(p.duration)}" step="any" value="${p.to > 0 ? secs(p.to) : ""}" placeholder="${secs(p.duration)}"> s</label>
          <label>Gap after <input type="number" class="vs-gap" min="0" max="10" step="any" value="${p.gap || ""}" placeholder="0"> s</label>
          <label>Volume <input type="number" class="vs-vol" min="0" max="300" step="any" value="${p.volume ?? 100}"> %</label></div></div>
      <div class="vs-tbtns"><button type="button" class="mini-btn vs-split" aria-label="Split it in two" data-tip="Split it in two: where you clicked its waveform (the orange line), else in the middle">✂</button><button type="button" class="mini-btn vs-up" ${i ? "" : "disabled"} aria-label="Earlier" data-tip="Earlier">↑</button><button type="button" class="mini-btn vs-down" ${i < ps.length - 1 ? "" : "disabled"} aria-label="Later" data-tip="Later">↓</button><button type="button" class="mini-btn vs-del" aria-label="Take it out" data-tip="Take it out">${ICON.cross}</button></div></div>`).join("")
    : `<div class="vs-empty">🎙 No takes yet. Press the red button and speak: each recording becomes a take here.</div>`;
  ps.forEach((p, i) => vsWave(box, i));
}
async function vsAddPiece(root, blob, name, filename) {
  const note = $(".vs-rec-state", root);
  note.textContent = "Bringing it in…";
  const d = await upload("voice-studio/piece", blob, filename).catch(() => null);
  if (!d) { note.textContent = "That didn't come in: try again."; return; }
  vsSnap();
  VS.st.pieces.push({ piece: d.id, url: "/" + d.url.split("/").map(encodeURIComponent).join("/"), duration: d.duration, name, from: 0, to: 0, gap: 0, volume: 100, ...vsNewSettings() });
  VS.st.sel = VS.st.pieces.length - 1;
  note.textContent = `${name}: ${secs(d.duration)} s. Record another, or shape it below.`;
  vsChanged(root);   // the takes and their settings below (the new take is the one picked)
}

// ---- recording
async function vsMics(root) {
  try {
    const ds = (await navigator.mediaDevices.enumerateDevices()).filter((d) => d.kind === "audioinput");
    const sel = $(".vs-mic", root); if (!sel) return;
    const was = sel.value;
    sel.innerHTML = `<option value="">The Mac's default</option>${ds.map((d, n) => `<option value="${esc(d.deviceId)}">${esc(d.label || `Microphone ${n + 1}`)}</option>`).join("")}`;
    sel.value = was;
  } catch { /* no list */ }
}
async function vsRecord(root) {
  if (VS_REC.rec) return vsStopRec(root);
  if (VS_REC.starting) return;   // (code review 2026-12-08 #23) a press during the count-in is ignored: it used to open a second microphone
  if (!navigator.mediaDevices?.getUserMedia || !window.MediaRecorder) return toast("This browser can't record here.");
  VS_REC.starting = true;
  try { await vsRecordStart(root); } finally { VS_REC.starting = false; }
}
async function vsRecordStart(root) {
  const state = $(".vs-rec-state", root);
  VS_REC.stream?.getTracks().forEach((t) => t.stop()); VS_REC.stream = null;   // never two microphone streams at once
  try {
    const mic = $(".vs-mic", root).value, ns = $(".vs-bns", root).checked;
    VS_REC.stream = await navigator.mediaDevices.getUserMedia({ audio: { ...(mic ? { deviceId: { exact: mic } } : {}), noiseSuppression: ns, echoCancellation: false, autoGainControl: false } });
  } catch (e) { state.textContent = "The microphone isn't allowed: allow it for this page in the browser (the address bar's 🎤), then try again."; return; }
  vsMics(root);
  if ($(".vs-countin", root).checked) {
    const c = $(".vs-count", root); c.hidden = false;
    for (const n of [3, 2, 1]) { c.textContent = n; await new Promise((r) => setTimeout(r, 650)); if (!$("#modal").open) { vsStop(); return; } }
    c.hidden = true;
  }
  const mime = ["audio/webm;codecs=opus", "audio/mp4", "audio/ogg;codecs=opus", "audio/webm"].find((m) => MediaRecorder.isTypeSupported?.(m)) || "";
  const rec = VS_REC.rec = new MediaRecorder(VS_REC.stream, mime ? { mimeType: mime } : undefined);
  VS_REC.chunks = []; VS_REC.t0 = performance.now(); VS_REC.pausedFor = 0; VS_REC.paused = false;
  rec.ondataavailable = (e) => { if (e.data.size) VS_REC.chunks.push(e.data); };
  rec.onstop = () => {
    const type = rec.mimeType || mime || "audio/webm", ext = type.includes("mp4") ? "m4a" : type.includes("ogg") ? "ogg" : "webm";
    const blob = new Blob(VS_REC.chunks, { type }), n = VS.st.pieces.filter((p) => p.piece).length + 1;
    vsMeterOff(); VS_REC.stream?.getTracks().forEach((t) => t.stop()); VS_REC.stream = null; VS_REC.rec = null;
    root.querySelector(".vs-rec").classList.remove("on"); $(".vs-pause", root).hidden = true;
    if (blob.size > 2000) vsAddPiece(root, blob, `Take ${n}`, `take-${n}.${ext}`); else state.textContent = "That take was empty.";
  };
  rec.start(250);
  root.querySelector(".vs-rec").classList.add("on"); $(".vs-pause", root).hidden = false; $(".vs-pause", root).textContent = "⏸ Pause";
  state.textContent = "Recording… press ■ (or R) to stop.";
  vsMeterOn(root);
  const pr = $(".vs-prompter", root), wpm = Number($(".vs-wpm", root).value), words = (VS.opts.script || "").split(/\s+/).filter(Boolean).length;
  pr.scrollTop = 0;
  VS_REC.tick = setInterval(() => {
    const el = (performance.now() - VS_REC.t0 - VS_REC.pausedFor - (VS_REC.paused ? performance.now() - VS_REC.pausedAt : 0)) / 1000;
    $(".vs-time", root).textContent = `${Math.floor(el / 60)}:${(el % 60).toFixed(1).padStart(4, "0")}`;
    if ($(".vs-roll", root).checked && words && !VS_REC.paused) { const span = pr.scrollHeight - pr.clientHeight, dur = words / wpm * 60; pr.scrollTop = Math.min(span, span * el / Math.max(1, dur)); }
    if (el > 600) vsStopRec(root);   // 10 minutes a take at most
  }, 100);
}
function vsStopRec(root) { clearInterval(VS_REC.tick); if (VS_REC.rec && VS_REC.rec.state !== "inactive") VS_REC.rec.stop(); $(".vs-rec-state", root).textContent = "Bringing it in…"; }
function vsMeterOn(root) {
  try {
    const ac = vsAc(); ac.resume?.();
    const src = ac.createMediaStreamSource(VS_REC.stream), an = ac.createAnalyser(); an.fftSize = 1024; src.connect(an); VS_REC.an = { src, an };
    const buf = new Float32Array(an.fftSize), bar = $(".vs-meter i", root), meter = $(".vs-meter", root);
    const loop = () => { an.getFloatTimeDomainData(buf); let pk = 0, sum = 0; for (const v of buf) { pk = Math.max(pk, Math.abs(v)); sum += v * v; }
      const db = 20 * Math.log10(Math.sqrt(sum / buf.length) || 1e-5); bar.style.width = Math.max(0, Math.min(100, (db + 60) / 60 * 100)) + "%";
      meter.classList.toggle("hot", pk > 0.97); VS_REC.raf = requestAnimationFrame(loop); };
    loop();
  } catch { /* no meter */ }
}
function vsMeterOff() { cancelAnimationFrame(VS_REC.raf); try { VS_REC.an?.src.disconnect(); } catch { /* gone */ } VS_REC.an = null;
  const bar = $(".vs-meter i"); if (bar) bar.style.width = "0"; $(".vs-meter")?.classList.remove("hot"); }
function vsStop() {   // the pop-up closed: the microphone and any sound stop
  clearInterval(VS_REC.tick); vsMeterOff();
  if (VS_REC.rec && VS_REC.rec.state !== "inactive") { VS_REC.rec.onstop = null; VS_REC.rec.stop(); }
  VS_REC.stream?.getTracks().forEach((t) => t.stop()); VS_REC.stream = null; VS_REC.rec = null;
  VS.audio?.pause(); VS.audio = null;
}
function vsPlay(url, from = 0, to = 0, btn = null, onTime = null) {
  const unmark = (b) => { b.classList.remove("vs-playing"); b.textContent = b.dataset.label || "▶"; };
  if (VS.audio) { const was = VS.audio; was.pause(); VS.audio = null; was._end?.(); $$(".vs-playing").forEach(unmark); if (was._url === url && (was._btn === btn || !btn)) return; }
  const a = new Audio(url); a._url = url; a._btn = btn; VS.audio = a;
  a.currentTime = from;
  if (btn) { btn.dataset.label ||= btn.textContent; btn.classList.add("vs-playing"); btn.textContent = btn.dataset.label.length > 2 ? "⏸ Stop" : "⏸"; }
  const end = () => { a._end = null; if (VS.audio === a) VS.audio = null; if (btn) unmark(btn); onTime?.(-1); };
  a._end = end;
  a.ontimeupdate = () => { onTime?.(a.currentTime); if (to > 0 && a.currentTime >= to) { a.pause(); end(); } };
  a.onended = end;
  a.play().catch(end);
}

// ---- the polish tabs
function vsPolish(root) {
  if (VS.fxOnly && !["clean", "voice"].includes(VS.tab)) VS.tab = "voice";   // the Effects pop-up: Clean and Voice only
  const st = VS.st, t = VS.tab, cur = st.pieces[st.sel];
  $(".vs-ptabs", root).innerHTML = [["clean", "✨ Clean"], ["voice", "🎭 Voice"], ...(VS.fxOnly ? [] : [["sfx", `🔊 Sound effects${st.sfx.length ? ` · ${st.sfx.length}` : ""}`], ["finish", "🎚 Finish"]])].map(([k, l]) => `<button type="button" role="tab" class="re-tab ${t === k ? "on" : ""}" aria-selected="${t === k}" data-vst="${k}">${l}</button>`).join("");
  const c = cur?.clean || VS_CLEAN0, v = cur?.voice || VS_VOICE0, f = st.finish, sfxA = sfxAudio().filter((a) => a.kind === "effect" || a.kind !== "voice");
  const sl = (cls, label, min, max, step, val, unit, tip) => `<label>${label}${tip ? ` ${help(tip)}` : ""}</label><span class="row" style="gap:8px"><input type="range" class="${cls}" min="${min}" max="${max}" step="${step}" value="${val}" style="flex:1"><span class="vs-v">${val}${unit}</span></span>`;
  const forTake = ["clean", "voice"].includes(t), whose = VS.fxOnly ? `<div class="vs-for"><span class="muted" style="font-size:12px">Put on every voice made with “${esc(cur?.name || "")}”, after it's made.</span></div>` : forTake ? (cur ? `<div class="vs-for"><span>Settings for</span><select class="vs-forsel" aria-label="Which take">${st.pieces.map((p, i) => `<option value="${i}" ${i === st.sel ? "selected" : ""}>${esc(p.name || `Take ${i + 1}`)}</option>`).join("")}</select>
      ${st.pieces.length > 1 ? `<button type="button" class="ghost small vs-same" data-tip="Give every take this one's cleaning and voice">⧉ Same for every take</button>` : ""}<span class="muted" style="font-size:12px">each take has its own: click a take (or its ✨ 🎭 button) to change its</span></div>` : `<div class="muted" style="font-size:12px;margin-bottom:8px">Record a take first: each take has its own cleaning and voice.</div>`)
    : `<div class="vs-for"><span class="muted" style="font-size:12px">For the whole voice (all the takes together).</span></div>`;
  $(".vs-pbody", root).innerHTML = whose + (forTake && !cur ? "" : t === "clean" ? `<div class="row" style="gap:8px;margin-bottom:8px;flex-wrap:wrap"><button type="button" class="small vs-autoclean">✨ Make it clean</button><span class="muted" style="font-size:12px">turns on the usual ones for a voice recorded at a desk</span></div>
      <div class="vs-switches">${VS_CLEAN_ROWS.map(([k, l, tip]) => `<label class="vs-switch"><input type="checkbox" data-vc="${k}" ${c[k] ? "checked" : ""}><span>${l}</span>${help(tip)}</label>`).join("")}
        <div class="vs-switch"><span>Remove background noise</span>${help("Takes out steady noise (fans, hiss, a room's hum). Light keeps the voice natural; strong removes more and may sound a little thin.")}
          <span class="row" style="gap:4px;margin-left:auto">${["off", "light", "strong"].map((k) => `<button type="button" class="tog small vs-dn" data-dn="${k}" aria-pressed="${c.denoise === k}">${k[0].toUpperCase() + k.slice(1)}</button>`).join("")}</span></div></div>`
    : t === "voice" ? vsVoicePick(cur) + `
      <div class="ss-grid" style="margin-top:10px">${sl("vs-pitch", "Pitch", -12, 12, 1, v.pitch, " semitones", "Higher or deeper, keeping its speed (and its own character: formants kept).")}${sl("vs-speed", "Speed", 0.5, 2, 0.05, v.speed, "×", "Faster or slower, keeping its pitch.")}
        ${sl("vs-bass", "Bass", -10, 10, 1, v.bass, " dB", "Warmth: more or less of the low part of the voice.")}${sl("vs-treble", "Treble", -10, 10, 1, v.treble, " dB", "Clarity: more or less of the high part.")}
        <label>Echo</label><select class="vs-echo">${[["none", "None"], ["room", "A room"], ["hall", "A hall"], ["cave", "A cave"]].map(([k, l]) => `<option value="${k}" ${v.echo === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>Autotune ${help("Moves the voice onto the notes of a key, the way singers are tuned: Soft keeps it natural (it glides and corrects most of the way), Hard snaps to each note (the robotic sound). “Find it” works out the take's key (and whether it's major or minor) from the notes it sings most, and the result says which key it found. Or pick the key and scale of the music under it, or Chromatic for every note. Light: it finds the pitch every 20 ms and shifts it, no AI model.")}</label>
        <span class="row" style="gap:6px;flex-wrap:wrap">${["off", "soft", "hard"].map((k) => `<button type="button" class="tog small vs-at" data-at="${k}" aria-pressed="${(v.autotune || "off") === k}">${k[0].toUpperCase() + k.slice(1)}</button>`).join("")}
          <select class="vs-key" aria-label="Key" style="width:auto" ${(v.autotune || "off") === "off" || v.scale === "chromatic" ? "disabled" : ""}><option value="auto" ${(v.key || "auto") === "auto" ? "selected" : ""}>Key: find it</option>${VS_KEYS.map((k) => `<option ${v.key === k ? "selected" : ""}>${k}</option>`).join("")}</select>
          <select class="vs-scale" aria-label="Scale" style="width:auto" ${(v.autotune || "off") === "off" ? "disabled" : ""}>${[["auto", "Major or minor: find it"], ["major", "Major"], ["minor", "Minor"], ["chromatic", "Chromatic (every note)"]].map(([k, l]) => `<option value="${k}" ${(v.scale || "auto") === k ? "selected" : ""}>${l}</option>`).join("")}</select></span>
        <label>Sounds like</label><select class="vs-look">${[["none", "Itself"], ["radio", "An old radio"], ["telephone", "A telephone"], ["robot", "A robot"]].map(([k, l]) => `<option value="${k}" ${v.look === k ? "selected" : ""}>${l}</option>`).join("")}</select></div>`
    : t === "sfx" ? `<div class="muted" style="font-size:12px;margin-bottom:6px">Sound effects from Catalog → Audios, each at a moment of the voice (seconds from its start).</div>
      <div class="vs-sfx">${st.sfx.map((x, i) => `<div class="vs-sfx-row" data-i="${i}"><select class="vs-sa">${sfxA.map((a) => `<option value="${esc(a.id)}" ${a.id === x.audio ? "selected" : ""}>${a.kind === "effect" ? "🔊" : "🎵"} ${esc(a.name)}</option>`).join("")}</select>
          <label>At <input type="number" class="vs-sat" min="0" max="600" step="any" value="${x.at ?? 0}"> s</label><label>Volume <input type="number" class="vs-svol" min="0" max="300" step="any" value="${x.volume ?? 70}"> %</label>
          <button type="button" class="small icon-only vs-splay" aria-label="Listen" data-tip="Listen">▶</button><button type="button" class="mini-btn vs-sdel" aria-label="Take it out" data-tip="Take it out">${ICON.cross}</button></div>`).join("") || `<div class="muted" style="font-size:12px">None yet.</div>`}</div>
      ${st.sfx.length >= 12 ? "" : `<button type="button" class="ghost small vs-sadd" style="margin-top:6px" ${sfxA.length ? "" : `disabled data-tip="Add sound effects in Catalog → Audios first"`}>＋ A sound effect</button>`}`
    : `<div class="ss-grid">${sl("vs-fin", "Fade in", 0, 5, 0.1, f.fade_in, " s")}${sl("vs-fout", "Fade out", 0, 5, 0.1, f.fade_out, " s")}${sl("vs-gain", "Louder or softer", -12, 12, 1, f.gain, " dB", "After everything else. A limiter keeps the loudest moments from clipping either way.")}</div>`);
}

// (2026-12-08, Ayan) the Voice tab's voices as a dropdown (the ready-made ones, then yours; searchable when long, like
// the site's other dropdowns), and saving the take's settings as a voice of your own, renaming, updating or deleting it
function vsVoicePick(cur) {
  const mine = vsMineOf(cur?.mine) || vsMineOf(cur?.preset), nm = VS.naming, my = [...VS.mine].sort((a, b) => a.name.localeCompare(b.name));
  return `<div class="vs-vpick"><div class="ss-grid"><label>Voice ${help("A ready-made voice sets the Voice tab's settings below. Yours (★) are your own: set the sliders and switches, then ＋ Save as my voice; one of yours sets the Clean tab too. Picking one copies its settings onto this take, so changing it later doesn't change takes or voice cards already set.")}</label>
      <select class="vs-preset" aria-label="Voice">${cur?.preset ? "" : `<option value="" selected>Your own settings (not saved as a voice)</option>`}
        <optgroup label="Ready-made">${VS_PRESETS.map(([k, l]) => `<option value="${k}" ${cur?.preset === k ? "selected" : ""}>${l}</option>`).join("")}</optgroup>
        ${my.length ? `<optgroup label="Yours">${my.map((v) => `<option value="${esc(v.id)}" ${cur?.preset === v.id ? "selected" : ""}>★ ${esc(v.name)}</option>`).join("")}</optgroup>` : ""}</select></div>
    <div class="row vs-mine-btns" style="gap:6px;flex-wrap:wrap;margin-top:6px">
      <button type="button" class="ghost small vs-mine-new" data-tip="Keep this take's Voice and Clean settings as a voice of your own, in this list">＋ Save as my voice</button>
      ${mine ? `<span class="muted" style="font-size:12px">★ ${esc(mine.name)}:</span><button type="button" class="ghost small vs-mine-upd" data-tip="Give “${esc(mine.name)}” this take's settings as they are now">💾 Update it</button><button type="button" class="ghost small vs-mine-ren">✎ Rename</button><button type="button" class="ghost small vs-mine-del" aria-label="Delete ${esc(mine.name)}">🗑 Delete</button>` : ""}</div>
    ${nm ? `<div class="row vs-mine-name" style="gap:6px;margin-top:6px"><input class="vs-mine-in" maxlength="40" placeholder="Its name, e.g. My narrator" aria-label="The voice's name" value="${esc(nm.mode === "rename" ? vsMineOf(nm.id)?.name || "" : "")}" style="flex:1">
      <button type="button" class="small vs-mine-ok">${nm.mode === "rename" ? "✎ Rename" : "＋ Save"}</button><button type="button" class="ghost small vs-mine-no">Cancel</button></div>` : ""}</div>`;
}
const vsMineBody = (cur) => { const fx = tidyEffects({ clean: cur.clean, voice: cur.voice }) || {}; return { clean: fx.clean || {}, voice: fx.voice || {} }; };
async function vsMineDo(root, what) {
  const cur = VS.st.pieces[VS.st.sel]; if (!cur) return;
  const mine = vsMineOf(cur.mine) || vsMineOf(cur.preset);   // the one of yours it was set from (this time, or when it was saved)
  if (what === "new" || what === "ren") { VS.naming = what === "new" ? { mode: "new" } : { mode: "rename", id: mine?.id }; vsPolish(root); const box = $(".vs-mine-in", root); box?.focus(); box?.select(); return; }   // (renaming: its name picked, so typing replaces it)
  if (what === "no") { VS.naming = null; return vsPolish(root); }
  let d = null;
  if (what === "ok") {
    const name = $(".vs-mine-in", root)?.value.trim(); if (!name) return toast("Give it a name.");
    d = await call("POST", "voice-studio/voices", VS.naming?.mode === "rename" ? { id: VS.naming.id, name } : { name, ...vsMineBody(cur) }).catch(() => null);
    if (!d) return;
    if (VS.naming?.mode !== "rename") { cur.mine = cur.preset = d.voice.id; MODAL.dirty = true; }
    toast(VS.naming?.mode === "rename" ? `Renamed: “${name}”` : `“${name}” is one of your voices now`);
    VS.naming = null;
  } else if (what === "upd" && mine) {
    d = await call("POST", "voice-studio/voices", { id: mine.id, ...vsMineBody(cur) }).catch(() => null);
    if (!d) return;
    cur.preset = mine.id; toast(`“${mine.name}” has these settings now`);
  } else if (what === "del" && mine) {
    if (!confirm(`Delete your voice “${mine.name}”? Takes and voice cards that use its settings keep them.`)) return;
    d = await call("DELETE", `voice-studio/voices/${encodeURIComponent(mine.id)}`).catch(() => null);
    if (!d) return;
    VS.st.pieces.forEach((p) => { if (p.preset === mine.id) p.preset = ""; if (p.mine === mine.id) p.mine = null; });
    toast(`Deleted “${mine.name}”`);
  }
  if (d) VS.mine = d.voices || VS.mine;
  vsChanged(root);
}

function wireVoiceStudio(root) {
  const st = () => VS.st;
  vsTakes(root); vsPolish(root); vsResultNote(root); vsUndoBtns(root);
  vsMics(root);
  // Enter in a field doesn't close or save the studio (its fields keep what you typed)
  root.addEventListener("keydown", (e) => {
    if (e.target.matches(".vs-mine-in") && (e.key === "Enter" || e.key === "Escape")) { e.preventDefault(); e.stopPropagation(); return vsMineDo(root, e.key === "Enter" ? "ok" : "no"); }
    if (e.key === "Enter" && e.target.matches("input:not(.tag-in)")) { e.preventDefault(); e.target.blur?.(); } });
  root.addEventListener("click", async (e) => {
    const t = e.target;
    if (t.closest(".vs-recbtn")) return vsRecord(root);
    if (t.closest(".vs-pause") && VS_REC.rec) {
      if (VS_REC.rec.state === "recording") { VS_REC.rec.pause(); VS_REC.paused = true; VS_REC.pausedAt = performance.now(); t.textContent = "▶ Go on"; $(".vs-rec-state", root).textContent = "Paused."; }
      else { VS_REC.rec.resume(); VS_REC.paused = false; VS_REC.pausedFor += performance.now() - VS_REC.pausedAt; t.textContent = "⏸ Pause"; $(".vs-rec-state", root).textContent = "Recording…"; }
      return;
    }
    if (t.closest(".vs-undo") && VS.hist.length) { VS.fut.push(JSON.stringify(VS.st)); VS.st = JSON.parse(VS.hist.pop()); return vsChanged(root); }
    if (t.closest(".vs-redo") && VS.fut.length) { VS.hist.push(JSON.stringify(VS.st)); VS.st = JSON.parse(VS.fut.pop()); return vsChanged(root); }
    const tk = t.closest(".vs-take"), i = tk ? Number(tk.dataset.i) : -1, p = tk ? st().pieces[i] : null;
    const box = $(".vs-takes", root);
    if (p && t.closest(".vs-tplay")) return vsPlay(p.url, VS.cursor[i] ?? p.from ?? 0, p.to || 0, t.closest(".vs-tplay"), (s0) => vsWave(box, i, s0));
    if (p && t.closest(".vs-split")) {   // (2026-12-02) one take into two: at its cut line, else in the middle of its kept part
      const a0 = p.from || 0, b0 = p.to > 0 ? p.to : p.duration, cut = VS.cursor[i] != null && VS.cursor[i] > a0 + 0.1 && VS.cursor[i] < b0 - 0.1 ? VS.cursor[i] : (a0 + b0) / 2;
      if (b0 - a0 < 0.3) return toast("It's too short to split.");
      vsSnap();
      const base = (p.name || `Take ${i + 1}`).replace(/ [ab]$/, "").slice(0, 37).trim(), second = { ...JSON.parse(JSON.stringify(p)), from: +cut.toFixed(2), name: `${base} b` };   // room for " a" / " b"
      Object.assign(p, { to: +cut.toFixed(2), gap: 0, name: `${base} a` });
      st().pieces.splice(i + 1, 0, second);
      delete VS.cursor[i];
      toast(`Split at ${secs(cut)} s: “${p.name}” and “${second.name}”`);
      return vsChanged(root);
    }
    if (p && t.closest(".vs-up, .vs-down")) { vsSnap(); const j = i + (t.closest(".vs-up") ? -1 : 1); [st().pieces[i], st().pieces[j]] = [st().pieces[j], st().pieces[i]]; if (st().sel === i) st().sel = j; else if (st().sel === j) st().sel = i; VS.cursor = {}; return vsChanged(root); }
    if (p && t.closest(".vs-del")) { vsSnap(); st().pieces.splice(i, 1); VS.cursor = {}; if (st().sel >= i && st().sel > 0) st().sel--; return vsChanged(root); }
    if (p && t.closest(".vs-wave")) {   // a click on its waveform: its cut line there (for ✂), and it plays from there
      const r = t.getBoundingClientRect(), at = Math.max(0, Math.min(p.duration, (e.clientX - r.left) / r.width * p.duration));
      VS.cursor = { [i]: at };
      if (st().sel !== i) { st().sel = i; vsTakes(root); vsPolish(root); }
      $$(".vs-wave", box).forEach((_, k) => k !== i && vsWave(box, k));
      return vsPlay(p.url, at, p.to || 0, $(`.vs-take[data-i="${i}"] .vs-tplay`, box), (s0) => vsWave(box, i, s0));
    }
    if (p && (t.closest(".vs-tset") || !t.closest("input, button, select, label, canvas"))) {   // a take picked: the settings below are its
      if (st().sel !== i) { st().sel = i; vsTakes(root); vsPolish(root); }
      if (t.closest(".vs-tset")) { if (!["clean", "voice"].includes(VS.tab)) { VS.tab = "clean"; vsPolish(root); } $(".vs-polish", root).scrollIntoView({ behavior: "smooth", block: "nearest" }); }
      return;
    }
    if (t.closest(".vs-same")) { const cur = st().pieces[st().sel]; vsSnap(); st().pieces.forEach((x) => { x.clean = { ...cur.clean }; x.voice = { ...cur.voice }; x.preset = cur.preset; }); toast("Every take has these settings now"); return vsChanged(root); }
    const tab = t.closest("[data-vst]"); if (tab) { VS.tab = tab.dataset.vst; return vsPolish(root); }
    const cur = st().pieces[st().sel];
    if (cur && t.closest(".vs-autoclean")) { vsSnap(); vsLeave(cur, true); Object.assign(cur.clean, { trim_silence: true, rumble: true, denoise: "light", deess: true, compress: true, normalize: true }); return vsChanged(root); }
    const dn = t.closest(".vs-dn"); if (cur && dn) { vsSnap(); vsLeave(cur, true); cur.clean.denoise = dn.dataset.dn; return vsChanged(root); }
    const at = t.closest(".vs-at"); if (cur && at) { vsSnap(); vsLeave(cur); cur.voice.autotune = at.dataset.at; cur.preset = ""; return vsChanged(root); }
    const mb = t.closest(".vs-mine-new, .vs-mine-upd, .vs-mine-ren, .vs-mine-del, .vs-mine-ok, .vs-mine-no"); if (cur && mb) return vsMineDo(root, mb.className.match(/vs-mine-(\w+)/)[1]);
    if (t.closest(".vs-sadd")) { vsSnap(); const a = sfxAudio().find((x) => x.kind === "effect") || sfxAudio()[0]; st().sfx.push({ audio: a.id, at: 0, volume: 70 }); return vsChanged(root, "polish"); }
    const sr = t.closest(".vs-sfx-row");
    if (sr && t.closest(".vs-sdel")) { vsSnap(); st().sfx.splice(Number(sr.dataset.i), 1); return vsChanged(root, "polish"); }
    if (sr && t.closest(".vs-splay")) { const a = audioOf(st().sfx[Number(sr.dataset.i)].audio); if (a) vsPlay(audUrl(a), 0, 0, t.closest(".vs-splay")); return; }
    if (t.closest(".vs-hear")) return vsHear(root, t.closest(".vs-hear"));
    const rw = t.closest(".vs-res-wave"); if (rw && VS.preview) { const r = rw.getBoundingClientRect(); return vsPlay(VS.preview.url, (e.clientX - r.left) / r.width * VS.preview.duration, 0, $(".vs-hear", root)); }
  });
  // numbers and switches: kept as they change (one undo step for each field you change)
  let snapFor = null;
  root.addEventListener("input", (e) => {
    const t = e.target, tk = t.closest(".vs-take"), p = tk ? st().pieces[Number(tk.dataset.i)] : null;
    if (!t.closest(".vs-takes, .vs-pbody")) return;
    e.stopPropagation();
    if (t.matches(".vs-forsel")) { st().sel = Number(t.value); vsTakes(root); vsPolish(root); return; }
    if (t.matches(".vs-mine-in")) return;   // a name being typed
    if (t.matches(".vs-preset")) {   // a voice picked: its settings copied onto the take (yours: its Clean ones too)
      const c0 = st().pieces[st().sel]; if (!c0 || !t.value) return;
      vsSnap(); snapFor = null;
      const pr = VS_PRESETS.find(([k]) => k === t.value), my = vsMineOf(t.value);
      if (pr) { c0.voice = { ...VS_VOICE0, ...pr[2] }; c0.preset = pr[0]; }
      else if (my) { c0.voice = { ...VS_VOICE0, ...(my.voice || {}) }; c0.clean = { ...VS_CLEAN0, ...(my.clean || {}) }; c0.preset = c0.mine = my.id; }
      return vsChanged(root);
    }
    if (snapFor !== t) { vsSnap(); snapFor = t; }
    const n = (min, max) => Math.min(max, Math.max(min, Number(t.value) || 0));
    if (p) {
      if (t.matches(".vs-tname")) p.name = t.value;
      if (t.matches(".vs-from")) p.from = n(0, p.duration - 0.1);
      if (t.matches(".vs-to")) p.to = t.value === "" ? 0 : n(0, p.duration);
      if (t.matches(".vs-gap")) p.gap = n(0, 10);
      if (t.matches(".vs-vol")) p.volume = n(0, 300);
      if (t.matches(".vs-from, .vs-to")) { const cv = $(".vs-wave", tk); vsPeaks(p.url).then((pk) => vsDraw(cv, pk, (p.from || 0) / p.duration, (p.to > 0 ? p.to : p.duration) / p.duration)); }
      MODAL.dirty = true; vsResultNote(root); vsUndoBtns(root); return;
    }
    const cur = st().pieces[st().sel], v = cur?.voice || {}, f = st().finish, show = () => { const o = t.parentElement.querySelector(".vs-v"); if (o) o.textContent = t.value + (o.textContent.match(/[^\d.-].*$/)?.[0] || ""); };
    if (cur && t.matches("[data-vc]")) { cur.clean[t.dataset.vc] = t.checked; snapFor = null; vsLeave(cur, true); }
    const vset = (k, val) => { if (!cur) return; vsLeave(cur); v[k] = val; cur.preset = ""; };
    if (t.matches(".vs-pitch")) vset("pitch", Number(t.value));
    if (t.matches(".vs-speed")) vset("speed", Number(t.value));
    if (t.matches(".vs-bass")) vset("bass", Number(t.value));
    if (t.matches(".vs-treble")) vset("treble", Number(t.value));
    if (t.matches(".vs-echo")) { vset("echo", t.value); snapFor = null; }
    if (t.matches(".vs-look")) { vset("look", t.value); snapFor = null; }
    if (t.matches(".vs-key")) { vset("key", t.value); snapFor = null; }
    if (t.matches(".vs-scale")) { vset("scale", t.value); snapFor = null; const k = $(".vs-key", root); if (k) k.disabled = t.value === "chromatic"; }
    if (t.matches(".vs-fin")) f.fade_in = Number(t.value);
    if (t.matches(".vs-fout")) f.fade_out = Number(t.value);
    if (t.matches(".vs-gain")) f.gain = Number(t.value);
    const sr = t.closest(".vs-sfx-row");
    if (sr) { const x = st().sfx[Number(sr.dataset.i)]; if (t.matches(".vs-sa")) x.audio = t.value; if (t.matches(".vs-sat")) x.at = n(0, 600); if (t.matches(".vs-svol")) x.volume = n(0, 300); }
    show();
    const ps = $(".vs-preset", root);
    if (ps && cur && ps.value !== (cur.preset || "")) { if (!cur.preset && !ps.querySelector('option[value=""]')) ps.insertAdjacentHTML("afterbegin", `<option value="">Your own settings (not saved as a voice)</option>`); ps.value = cur.preset || ""; }
    if (cur && t.closest(".vs-pbody") && !t.closest(".vs-sfx-row")) { const sb = $(`.vs-take[data-i="${st().sel}"] .vs-tset`, root); if (sb) sb.textContent = vsSummary(cur); }
    MODAL.dirty = true; vsResultNote(root); vsUndoBtns(root);
  });
  root.addEventListener("change", (e) => { if (e.target.closest(".vs-takes, .vs-pbody")) { e.stopPropagation(); snapFor = null; } });
  $(".vs-addaud", root)?.addEventListener("change", (e) => {
    const a = audioOf(e.target.value); e.target.value = ""; if (!a) return;
    vsSnap(); st().pieces.push({ audio: a.id, url: audUrl(a), duration: a.duration, name: a.name.slice(0, 40), from: 0, to: 0, gap: 0, volume: 100, ...vsNewSettings() }); st().sel = st().pieces.length - 1; vsChanged(root);
  });
  onFiles($(".vs-file", root), ([f]) => { if (f) vsAddPiece(root, f, f.name.replace(/\.[^.]*$/, "").slice(0, 40), f.name); });
  // drag a take up or down
  let dragI = -1;
  const takes = $(".vs-takes", root) || document.createElement("div");   // (none in the Effects pop-up)
  takes.addEventListener("dragstart", (e) => { const tk = e.target.closest?.(".vs-grip") && e.target.closest(".vs-take"); if (!tk) return; dragI = Number(tk.dataset.i); tk.classList.add("dragging"); e.dataTransfer.effectAllowed = "move"; try { e.dataTransfer.setData("text/plain", String(dragI)); } catch { /* fine */ } });
  takes.addEventListener("dragover", (e) => { const tk = e.target.closest?.(".vs-take"); if (dragI < 0 || !tk) return; e.preventDefault(); const below = e.clientY > tk.getBoundingClientRect().top + tk.offsetHeight / 2;
    $$(".vs-take", takes).forEach((x) => x.classList.remove("drop-above", "drop-below")); if (Number(tk.dataset.i) !== dragI) tk.classList.add(below ? "drop-below" : "drop-above"); });
  takes.addEventListener("dragend", () => { dragI = -1; $$(".vs-take", takes).forEach((x) => x.classList.remove("dragging", "drop-above", "drop-below")); });
  takes.addEventListener("drop", (e) => {
    const tk = e.target.closest?.(".vs-take"); if (dragI < 0 || !tk) return;
    e.preventDefault();
    const to = Number(tk.dataset.i) + (tk.classList.contains("drop-below") ? 1 : 0), from = dragI; dragI = -1;
    if (to === from || to === from + 1) return vsTakes(root);
    vsSnap(); const selP = st().pieces[st().sel], [p] = st().pieces.splice(from, 1); st().pieces.splice(to > from ? to - 1 : to, 0, p); st().sel = Math.max(0, st().pieces.indexOf(selP)); VS.cursor = {}; vsChanged(root);
  });
  // R records or stops; ⌘Z and ⇧⌘Z undo and redo in the studio (not the page's), while it's open
  if (VS.keys) document.removeEventListener("keydown", VS.keys, true);   // the one from an earlier opening
  if (VS.fxOnly) return;   // the Effects pop-up: no recording keys
  const keys = VS.keys = (e) => {
    if (!$("#modal").open || !root.isConnected || !$(".vs", root)) { VS.keys = null; return document.removeEventListener("keydown", keys, true); }
    const typing = e.target.matches?.("input:not([type=range]):not([type=checkbox]), textarea, select");
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "z" && !typing) { e.preventDefault(); e.stopPropagation(); $(e.shiftKey ? ".vs-redo" : ".vs-undo", root).click(); return; }
    if (!typing && !e.metaKey && !e.ctrlKey && e.key.toLowerCase() === "r") { e.preventDefault(); vsRecord(root); }
  };
  document.addEventListener("keydown", keys, true);
}
async function vsHear(root, btn) {
  if (!VS.st.pieces.length) return toast("Record a take (or add a clip) first.");
  const key = JSON.stringify(vsPlanOf(VS.st));
  if (VS.preview && VS.previewKey === key) return vsPlay(VS.preview.url, 0, 0, btn, (s0) => vsResWave(root, s0));
  if (VS.audio?._btn === btn) return vsPlay(VS.audio._url, 0, 0, btn);   // it's playing: stop
  if (VS.busy) return;
  VS.busy = true; btn.disabled = true; btn.dataset.label ||= btn.textContent; const was = btn.dataset.label; btn.textContent = "Making it…";
  const d = await call("POST", "voice-studio/render", vsPlanOf(VS.st)).catch(() => null);
  VS.busy = false; btn.disabled = false; btn.textContent = was;
  if (!d) return;
  VS.preview = { url: "/" + d.url.split("/").map(encodeURIComponent).join("/"), duration: d.duration, keys: d.keys || [] }; VS.previewKey = key;
  vsResultNote(root); vsResWave(root, -1);
  vsPlay(VS.preview.url, 0, 0, btn, (s0) => vsResWave(root, s0));
}
function vsResWave(root, s0) {
  const cv = $(".vs-res-wave", root); if (!cv || !VS.preview) return;
  cv.hidden = false;
  vsPeaks(VS.preview.url, 400).then((pk) => vsDraw(cv, pk, 0, 1, s0 < 0 ? -1 : s0 / VS.preview.duration));
}
async function vsSave(fd) {
  if (!VS.st.pieces.length) { toast("Record a take (or add a clip) first."); return false; }
  const name = String(fd.get("name") || "").trim(), tags = String(fd.get("tags") || "").split(",").map((x) => x.trim()).filter(Boolean);
  if (!name) { toast("Give it a name."); return false; }
  const btn = $(".vs-save-btn"); if (btn) { btn.disabled = true; btn.textContent = "Saving…"; }
  const t = VS.opts.target;
  const lyrics = t ? "" : String(VS.opts.script || "").trim();
  const d = await call("POST", "voice-studio/save", { plan: vsPlanOf(VS.st), name, tags, ...(t ? { reel: t.reel, clip: t.clip } : {}), ...(lyrics ? { lyrics } : {}) }).catch(() => null);
  if (btn) { btn.disabled = false; btn.textContent = t ? "💾 Save as this scene's voice" : "💾 Save to Catalog → Audios"; }
  if (!d) return false;
  MODAL.dirty = false;
  toast(t ? `Saved as the scene's voice: ${secs(d.clip?.voice?.duration || d.audio?.duration || 0)} s${d.clip?.voice?.words ? `, ${d.clip.voice.words.length} words timed` : ""} (also in Catalog → Audios)` : `“${name}” is in Catalog → Audios${d.audio?.words?.length ? `, its ${d.audio.words.length} words timed` : ""}`);
  VS.opts.saved?.(d);
}

// ---- A voice card's effects (Projects → Voices, a video's Setup → Voice): the studio's Clean and Voice tabs
// (2026-12-02, Ayan) a voice card's studio effects, in a few words
const vsFxSummary = (fx) => fx ? vsSummary({ clean: fx.clean || {}, voice: { ...VS_VOICE0, ...(fx.voice || {}) }, preset: fx.preset || "" }).replace("as recorded", "none") : "none";
// only what differs from "as made" is kept (null: no effects)
function tidyEffects(p) {
  const clean = Object.fromEntries(Object.entries(p.clean || {}).filter(([k, v]) => k === "denoise" ? v && v !== "off" : !!v));
  const voice = Object.fromEntries(Object.entries(p.voice || {}).filter(([k, v]) => v !== VS_VOICE0[k]));
  if (voice.autotune === undefined || voice.autotune === "off") { delete voice.key; delete voice.scale; }
  const out = { ...(Object.keys(clean).length ? { clean } : {}), ...(Object.keys(voice).length ? { voice } : {}), ...(p.preset && p.preset !== "natural" && Object.keys(voice).length ? { preset: p.preset } : {}) };
  return Object.keys(out).length ? out : null;
}
// 🎛 Effects for a voice card (2026-12-02): the voice studio's Clean and Voice tabs, for every voice the card makes
function voiceEffectsDialog(card, done) {
  VS.fxOnly = true; VS.opts = { target: null, script: "" };
  VS.st = { pieces: [{ name: card.name || "this voice", clean: { ...VS_CLEAN0, ...(card.effects?.clean || {}) }, voice: { ...VS_VOICE0, ...(card.effects?.voice || {}) }, preset: card.effects?.preset || "", url: "", duration: 1 }],
    sel: 0, finish: { fade_in: 0, fade_out: 0, gain: 0 }, sfx: [] };
  VS.hist = []; VS.fut = []; VS.tab = "voice"; VS.preview = null; VS.naming = null;
  modal(`<div class="vs vs-fx"><h2>🎛 Effects for “${esc(card.name || "this voice")}”</h2>
    <div class="muted" style="font-size:13px">Every voice this card makes is put through these as soon as it's made (then its words are timed): the same settings as the voice studio's, done on this Mac with ffmpeg. ${help("For example a narrator who is always a little deeper and warmer, cleaned and levelled; a character who always sounds like an old radio; a singer autotuned. A voice made before keeps how it was: make it again to get them.")}</div>
    <section class="card vs-polish"><div class="vs-ptabs" role="tablist"></div><div class="vs-pbody"></div></section>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button type="button" class="ghost vs-fx-none">No effects</button><button value="save">Use these effects</button></div></div>`,
  () => { done(tidyEffects(VS.st.pieces[0])); }, { cls: "wide", onClose: () => { VS.fxOnly = false; } });
  const root = $("#modal-body");
  $(".vs-fx-none", root).onclick = () => { done(null); MODAL.dirty = false; $("#modal").close(); };
  wireVoiceStudio(root);
  vsLoadMine(root);
}

// ------------------------------------------------------------ 🎼 Music beds (2026-12-09, asked by Ayan)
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
  modal(`<h2>🎼 A music bed${opts.title ? ` ${esc(opts.title)}` : ""}</h2>
    <div class="muted" style="font-size:13px;margin-bottom:8px">Quiet music for under a voice, made on this Mac by code: no download, no AI model, no copyright. Same settings, same track. it is a synthesiser: best at slow drone and pad beds, okay for a simple tabla loop. For a tune of your own, write it in ABC notation below.</div>
    <div class="row" style="gap:6px;flex-wrap:wrap" data-nodirty>${cat.moods.map((m) => `<button type="button" class="tog mb-mood" data-m="${esc(m.id)}" aria-pressed="false" data-tip="${esc(m.about)}">${esc(m.name)}</button>`).join("")}</div>
    <div class="muted mb-about" style="font-size:12px;margin:4px 0 8px"></div>
    <div class="row" style="gap:12px;flex-wrap:wrap;align-items:end">
      <label>Key<br><select class="mb-key">${cat.keys.map((k) => `<option>${esc(k)}</option>`).join("")}</select></label>
      <label>Tempo (bpm)<br><input type="number" class="mb-tempo" min="${cat.limits.tempo[0]}" max="${cat.limits.tempo[1]}" style="width:84px"></label>
      <label>Length (seconds)<br><input type="number" class="mb-length" min="${cat.limits.length[0]}" max="${cat.limits.length[1]}" style="width:84px" data-tip="How long the track is (5 to 120). Make it as long as the video, or a little longer: it fades out at the end"></label>
      <label>Seed<br><span class="row" style="gap:4px"><input type="number" class="mb-seed" min="0" max="2147483647" style="width:120px"><button type="button" class="ghost small mb-dice" data-tip="Another track with the same settings: a new seed changes the notes">🎲</button></span></label></div>
    <details class="mb-abc-box" style="margin:8px 0"${opts.start?.abc ? " open" : ""}><summary>🎵 Write the tune (ABC notation)</summary>
      <div class="muted" style="font-size:12px;margin:6px 0">ABC is the standard plain-text format for tunes (abcnotation.com): notes <code>C D E F G A B c d</code>, lengths <code>C2 C/2</code>, rests <code>z</code>, bars <code>|</code>, repeats <code>|: :|</code>, chords in quotes <code>"Am"</code> (they drive the pad and bass). It starts with header lines and ends with the key, e.g. <code>L:1/4</code> <code>Q:1/4=90</code> <code>K:C</code>. It is only read as notes: nothing in it runs. The tune repeats to fill the length.</div>
      <textarea class="mb-abc" rows="8" spellcheck="false" style="width:100%;font-family:ui-monospace,Menlo,monospace;font-size:12px" placeholder='X:1&#10;T:My tune&#10;M:4/4&#10;L:1/4&#10;Q:1/4=90&#10;K:C&#10;"C"CCGG|"F"AAG2|'></textarea>
      <div class="row" style="gap:10px;align-items:center;margin-top:4px;flex-wrap:wrap"><label>Played by <select class="mb-melody"><option value="flute">🪈 flute</option><option value="piano">🎹 piano</option></select></label><button type="button" class="ghost small mb-abc-clear">✕ Without a tune</button><span class="muted mb-abc-state" style="font-size:12px"></span></div></details>
    <div class="row" style="gap:6px;flex-wrap:wrap;margin:10px 0">${cat.instruments.map((i) => `<button type="button" class="tog small mb-ins" data-i="${esc(i)}" aria-pressed="false">${MB_INS[i]?.[0] || "🎵"} ${esc(MB_INS[i]?.[1] || i)}</button>`).join("")}</div>
    <div class="row" style="gap:8px;align-items:center"><button type="button" class="mb-hear">▶ Hear it</button><span class="muted mb-state" style="font-size:12px"></span></div>
    <audio class="mb-audio" controls style="width:100%;margin-top:8px" hidden></audio>
    <div class="row" style="gap:8px;margin-top:12px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="mb-name" maxlength="80" style="width:100%" value="${esc(opts.name || "")}"></label>
      <label style="flex:1;min-width:160px">Tags<br><input class="mb-tags" maxlength="200" placeholder="e.g. temple, night" style="width:100%"></label>
      <button type="button" class="mb-save">💾 Save to Catalog → Audios</button></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), $$$ = (q) => root.querySelector(q);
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

// ------------------------------------------------------------ 🔊 Sound effects from recipes (2026-12-09, asked by Ayan)
// A sound effect is a short list of layers (a tone or noise, its pitch and glide, its shape, a filter, an echo, a repeat),
// plain settings the studio checks and renders on this Mac: nothing anyone writes here is ever run as code. Start from a
// ready recipe (a bell, a whoosh, a drum hit…) and change it. GET/POST voice-studio/sfx/…
const SX = { cat: null };
const SX_SOURCES = { sine: "Sine (a pure tone)", triangle: "Triangle (soft, hollow)", square: "Square (buzzy)", saw: "Saw (bright, rough)", "noise-white": "White noise (hiss)", "noise-pink": "Pink noise (soft wind)", "noise-brown": "Brown noise (rumble)" };
const SX_NUM = [   // [key, label, min, max, default, step, tip]
  ["freq", "Pitch (Hz)", 20, 12000, 440, 1, "How high it is. Noise ignores it"], ["freq_end", "Glides to (Hz)", 20, 12000, "", 1, "Leave empty for a steady pitch; fill it for a drop, a rise or a zap"],
  ["harmonics", "Harmonics", 1, 8, 1, 1, "A sine only: more of them make it brighter and richer"], ["wobble_rate", "Wobble (Hz)", 0.1, 30, "", 0.1, "How fast the pitch wavers (vibrato)"], ["wobble_depth", "Wobble (%)", 0, 50, 0, 1, "How far the pitch wavers"],
  ["start", "Starts at (s)", 0, 10, 0, 0.01, "When this layer begins"], ["dur", "Lasts (s)", 0.01, 10, "", 0.01, "Empty: to the end"], ["attack", "Attack (s)", 0, 5, 0.005, 0.001, "How long it takes to reach full volume"],
  ["hold", "Hold (s)", 0, 10, 0, 0.01, "How long it stays at full volume"], ["decay", "Decay (s)", 0.01, 10, 0.3, 0.01, "How fast it dies away (the time to fall to a third)"], ["release", "Fade-out (s)", 0, 5, 0.02, 0.01, "A gentle fade at its very end"],
  ["gain", "Volume (%)", 0, 100, 80, 1, "How loud this layer is against the others"]];
async function sxLoad() {
  if (!SX.cat) SX.cat = await fetch("/api/voice-studio/sfx/starters").then((r) => r.json()).catch(() => null);
  return SX.cat;
}
async function soundMaker(opts = {}) {
  const cat = await sxLoad();
  if (!cat) { toast("The sound maker can't be reached: is the voice studio add-on running?"); return; }
  const st = structuredClone(opts.start || cat.starters[0].recipe);
  if (!opts.start) st.seed = Math.floor(Math.random() * 1e9);
  const root0 = { open: new Set([0]) };
  const num = (l, [k, label, lo, hi, d, step, tip]) => `<label data-tip="${esc(tip)}">${esc(label)}<br><input type="number" data-k="${k}" min="${lo}" max="${hi}" step="${step}" value="${l[k] ?? ""}" placeholder="${d === "" ? "–" : d}" style="width:78px"></label>`;
  const sub = (l, g, k, label, lo, hi, d, step, tip) => `<label data-tip="${esc(tip)}">${esc(label)}<br><input type="number" data-g="${g}" data-k="${k}" min="${lo}" max="${hi}" step="${step}" value="${l[g]?.[k] ?? ""}" placeholder="${d}" style="width:78px"></label>`;
  const layerHtml = (l, i) => `<details class="sx-layer" data-i="${i}" ${root0.open.has(i) ? "open" : ""} style="border:1px solid var(--line);border-radius:8px;padding:8px;margin:6px 0">
      <summary style="cursor:pointer"><b>Layer ${i + 1}</b> · ${esc(SX_SOURCES[l.source] || l.source)}${l.freq_end ? ` · ${l.freq}→${l.freq_end} Hz` : l.source.startsWith("noise") ? "" : ` · ${l.freq} Hz`}</summary>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end;margin-top:8px"><label>Sound<br><select data-k="source">${cat.sources.map((o) => `<option value="${esc(o)}" ${o === l.source ? "selected" : ""}>${esc(SX_SOURCES[o] || o)}</option>`).join("")}</select></label>
        ${SX_NUM.map((f) => num(l, f)).join("")}</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end;margin-top:8px"><label data-tip="Keeps only the low, the high or a band of the sound; the sweep moves it while the sound plays">Filter<br><select data-g="filter" data-k="type"><option value="">None</option>${cat.filters.map((o) => `<option value="${o}" ${l.filter?.type === o ? "selected" : ""}>${o === "low" ? "Low-pass (dull)" : o === "high" ? "High-pass (thin)" : "Band-pass (a band)"}</option>`).join("")}</select></label>
        ${sub(l, "filter", "freq", "Cutoff (Hz)", 20, 16000, 1000, 1, "Where the filter cuts")}${sub(l, "filter", "freq_end", "Sweeps to (Hz)", 20, 16000, "–", 1, "Empty: it stays; else the cutoff glides here")}${sub(l, "filter", "q", "Sharpness", 0.3, 12, 0.8, 0.1, "Higher: a narrower, more ringing filter")}
        ${sub(l, "echo", "delay", "Echo every (s)", 0.02, 1, "–", 0.01, "Empty: no echo")}${sub(l, "echo", "feedback", "Echo stays", 0, 0.85, 0.4, 0.05, "How much of each echo comes back (0 to 0.85)")}
        ${sub(l, "repeat", "count", "Repeat (times)", 2, 8, "–", 1, "Empty: once; else the layer plays this many times")}${sub(l, "repeat", "every", "…every (s)", 0.02, 5, 0.3, 0.01, "The gap between repeats")}
        ${st.layers.length > 1 ? `<button type="button" class="ghost small danger sx-del" data-tip="Take this layer out">🗑</button>` : ""}</div></details>`;
  modal(`<h2>🔊 A sound effect${opts.title ? ` ${esc(opts.title)}` : ""}</h2>
    <div class="muted" style="font-size:13px;margin-bottom:8px">Build a sound from layers: a tone or some noise, its pitch and shape, a filter, an echo. Start from a ready one and change it. Made on this Mac by code you can't break: these are settings, not a program. Same recipe, same sound.</div>
    <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end"><label>Start from<br><select class="sx-start"><option value="">Pick a ready one…</option>${cat.starters.map((x) => `<option value="${esc(x.id)}" data-tip="${esc(x.about)}">${esc(x.name)}</option>`).join("")}</select></label>
      <label>Length (s)<br><input type="number" class="sx-length" min="0.1" max="10" step="0.1" style="width:78px"></label>
      <label data-tip="A room's echo over everything">Reverb (%)<br><input type="number" class="sx-reverb" min="0" max="60" style="width:78px"></label>
      <label data-tip="Noise layers use it: another seed, another hiss">Seed<br><span class="row" style="gap:4px"><input type="number" class="sx-seed" min="0" max="2147483647" style="width:110px"><button type="button" class="ghost small sx-dice" data-tip="Another seed">🎲</button></span></label></div>
    <div class="sx-layers"></div>
    <div class="row" style="gap:8px;align-items:center;margin-top:6px"><button type="button" class="ghost small sx-add">＋ A layer</button><button type="button" class="sx-hear">▶ Hear it</button><span class="muted sx-state" style="font-size:12px"></span></div>
    <audio class="sx-audio" controls style="width:100%;margin-top:8px" hidden></audio>
    <div class="row" style="gap:8px;margin-top:12px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="sx-name" maxlength="80" style="width:100%" value="${esc(opts.name || "")}"></label>
      <label style="flex:1;min-width:160px">Tags<br><input class="sx-tags" maxlength="200" placeholder="e.g. magic, door" style="width:100%"></label>
      <button type="button" class="sx-save">💾 Save to Catalog → Audios</button></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c);
  const paint = () => {
    q(".sx-length").value = st.length; q(".sx-reverb").value = st.reverb || 0; q(".sx-seed").value = st.seed;
    q(".sx-layers").innerHTML = st.layers.map(layerHtml).join("");
    q(".sx-add").hidden = st.layers.length >= 8;
  };
  const clean = (l) => { for (const g of ["filter", "echo", "repeat"]) if (l[g] && !Object.keys(l[g]).length) delete l[g]; };
  const DEF = { filter: { type: "low", freq: 1000, q: 0.8 }, echo: { delay: 0.2, feedback: 0.4 }, repeat: { count: 2, every: 0.3 } };
  q(".sx-start").onchange = (e) => { const x = cat.starters.find((o) => o.id === e.target.value); if (!x) return; Object.assign(st, structuredClone(x.recipe), { seed: st.seed }); root0.open = new Set([0]); if (!q(".sx-name").value || q(".sx-name").dataset.auto === "1") { q(".sx-name").value = x.name; q(".sx-name").dataset.auto = "1"; } paint(); };
  q(".sx-name").oninput = (e) => { e.target.dataset.auto = "0"; };
  q(".sx-length").onchange = (e) => { st.length = Math.max(0.1, Math.min(10, Number(e.target.value) || 2)); paint(); };
  q(".sx-reverb").onchange = (e) => { st.reverb = Math.max(0, Math.min(60, Number(e.target.value) || 0)); paint(); };
  q(".sx-seed").onchange = (e) => { st.seed = Math.max(0, Math.min(2147483647, Math.floor(Number(e.target.value) || 0))); };
  q(".sx-dice").onclick = () => { st.seed = Math.floor(Math.random() * 1e9); paint(); };
  q(".sx-add").onclick = () => { st.layers.push({ source: "sine", freq: 440, decay: 0.3, gain: 60 }); root0.open = new Set([st.layers.length - 1]); paint(); };
  q(".sx-layers").addEventListener("toggle", (e) => { const d = e.target.closest?.(".sx-layer"); if (d) d.open ? root0.open.add(Number(d.dataset.i)) : root0.open.delete(Number(d.dataset.i)); }, true);
  q(".sx-layers").addEventListener("click", (e) => { const b = e.target.closest(".sx-del"); if (!b) return; st.layers.splice(Number(b.closest(".sx-layer").dataset.i), 1); root0.open = new Set([0]); paint(); });
  q(".sx-layers").addEventListener("change", (e) => {
    const t = e.target, l = st.layers[Number(t.closest(".sx-layer")?.dataset.i)];
    if (!l || !t.dataset.k) return;
    const g = t.dataset.g, k = t.dataset.k, v = t.value === "" ? undefined : t.tagName === "SELECT" ? t.value : Number(t.value);
    if (g) {
      if (v === undefined && (k === "type" || (g !== "filter" && ["delay", "count"].includes(k)))) delete l[g];
      else { l[g] = l[g] || structuredClone(DEF[g]); if (v === undefined) delete l[g][k]; else l[g][k] = v; }
      clean(l);
    } else if (v === undefined) delete l[k]; else l[k] = v;
    paint();
  });
  q(".sx-hear").onclick = async (e) => {
    e.target.disabled = true; q(".sx-state").textContent = "Making it…";
    const d = await call("POST", "voice-studio/sfx/render", { recipe: st }).catch(() => null);
    e.target.disabled = false; q(".sx-state").textContent = "";
    if (!d || !root.isConnected) return;
    const au = q(".sx-audio"); au.hidden = false; au.src = "/" + d.url + "?t=" + Date.now(); au.play().catch(() => {});
    q(".sx-state").textContent = `${d.duration.toFixed(1)} s, ready`;
  };
  q(".sx-save").onclick = async (e) => {
    const name = q(".sx-name").value.trim();
    if (!name) { toast("Give the sound a name first."); q(".sx-name").focus(); return; }
    e.target.disabled = true;
    const d = await call("POST", "voice-studio/sfx/save", { recipe: st, name, tags: q(".sx-tags").value.split(",").map((t) => t.trim()).filter(Boolean) }).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in Catalog → Audios (a sound effect)`);
    MODAL.dirty = false; $("#modal").close(); opts.saved?.();
  };
  paint();
}

// ------------------------------------------------------------ 📝 Sounds written as text: sfxr / jsfxr (2026-12-09, asked by Ayan)
// A sound as an existing, strict text format: the small JSON of fixed parameters that sfxr and jsfxr use for retro effects
// (coins, lasers, explosions, power-ups, hits, jumps). Paste or write it (or ask an AI agent for "jsfxr parameters"), or
// draw a random one of a kind. The studio checks every name and number and renders the sound itself: it is parameters,
// not a program, so nothing pasted can run. GET/POST voice-studio/sfxr/...
const SF = { cat: null };
async function sfLoad() {
  if (!SF.cat) SF.cat = await fetch("/api/voice-studio/sfxr/presets").then((r) => r.json()).catch(() => null);
  return SF.cat;
}
async function sfxrMaker(opts = {}) {
  const cat = await sfLoad();
  if (!cat) { toast("The sound maker can't be reached: is the voice studio add-on running?"); return; }
  const text = (o) => JSON.stringify(o, null, 2);
  modal(`<h2>📝 A sound from text (sfxr)${opts.title ? ` ${esc(opts.title)}` : ""}</h2>
    <div class="muted" style="font-size:13px;margin-bottom:8px">Retro sound effects (coins, lasers, explosions, power-ups, hits, jumps) written as <b>sfxr / jsfxr</b> text: a small list of named numbers. Paste yours below, or have a random one drawn. It is only parameters: the studio checks each one and makes the sound itself, so nothing can run. (Bells, whooshes and beds are better in 🔊 A sound effect.)</div>
    <div class="row" style="gap:6px;flex-wrap:wrap" data-nodirty>${cat.presets.map((x) => `<button type="button" class="tog small sf-make" data-p="${esc(x.id)}" aria-pressed="false" data-tip="${esc(x.about)} A new random one each click">🎲 ${esc(x.name)}</button>`).join("")}</div>
    <textarea class="sf-text" rows="14" spellcheck="false" style="width:100%;margin-top:8px;font-family:ui-monospace,Menlo,monospace;font-size:12px" placeholder='{"wave_type": 0, "p_base_freq": 0.5, "p_env_decay": 0.3}'>${esc(opts.start ? text(opts.start) : "")}</textarea>
    <div class="muted" style="font-size:12px">wave_type 0 square, 1 saw, 2 sine, 3 noise · p_... values 0-1 (some -1 to 1) · anything left out is neutral · <button type="button" class="ghost small sf-pretty">tidy the text</button></div>
    <div class="row" style="gap:8px;align-items:center;margin-top:8px"><button type="button" class="sf-hear">▶ Hear it</button><span class="muted sf-state" style="font-size:12px"></span></div>
    <audio class="sf-audio" controls style="width:100%;margin-top:8px" hidden></audio>
    <div class="row" style="gap:8px;margin-top:12px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="sf-name" maxlength="80" style="width:100%" value="${esc(opts.name || "")}"></label>
      <label style="flex:1;min-width:160px">Tags<br><input class="sf-tags" maxlength="200" placeholder="e.g. game, reward" style="width:100%"></label>
      <button type="button" class="sf-save">💾 Save to Catalog → Audios</button></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c);
  const read = () => {
    try { const o = JSON.parse(q(".sf-text").value); if (!o || typeof o !== "object" || Array.isArray(o)) throw new Error("not an object"); return o; }
    catch { toast("That isn't JSON text yet: it starts with { and has “name”: number pairs. Draw a random one to see how it looks."); return null; }
  };
  $$(".sf-make", root).forEach((b) => b.onclick = async () => {
    const d = await call("POST", "voice-studio/sfxr/make", { preset: b.dataset.p }).catch(() => null);
    if (!d || !root.isConnected) return;
    q(".sf-text").value = text(d.params);
    if (!q(".sf-name").value || q(".sf-name").dataset.auto === "1") { q(".sf-name").value = cat.presets.find((x) => x.id === b.dataset.p).name; q(".sf-name").dataset.auto = "1"; }
    q(".sf-hear").click();
  });
  q(".sf-name").oninput = (e) => { e.target.dataset.auto = "0"; };
  q(".sf-pretty").onclick = () => { const o = read(); if (o) q(".sf-text").value = text(o); };
  q(".sf-hear").onclick = async (e) => {
    const o = read(); if (!o) return;
    e.target.disabled = true; q(".sf-state").textContent = "Making it…";
    const d = await call("POST", "voice-studio/sfxr/render", { params: o }).catch(() => null);
    e.target.disabled = false; q(".sf-state").textContent = "";
    if (!d || !root.isConnected) return;
    const au = q(".sf-audio"); au.hidden = false; au.src = "/" + d.url + "?t=" + Date.now(); au.play().catch(() => {});
    q(".sf-state").textContent = `${d.duration.toFixed(2)} s, ready`;
  };
  q(".sf-save").onclick = async (e) => {
    const o = read(); if (!o) return;
    const name = q(".sf-name").value.trim();
    if (!name) { toast("Give the sound a name first."); q(".sf-name").focus(); return; }
    e.target.disabled = true;
    const d = await call("POST", "voice-studio/sfxr/save", { params: o, name, tags: q(".sf-tags").value.split(",").map((t) => t.trim()).filter(Boolean) }).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in Catalog → Audios (a sound effect)`);
    MODAL.dirty = false; $("#modal").close(); opts.saved?.();
  };
}

// Its own page, /addon/voice-studio (2026-12-03): in the studio, or on its own with start.sh (Ayan: "a completely
// start.sh based app": no separate page). A new voice, and the voices made here (Catalog → Audios, "user recording").
function voiceStudioPage(main) {
  const mine = (S.audio || []).filter((a) => (a.tags || []).includes("user recording")).sort((a, b) => String(b.created || "").localeCompare(String(a.created || "")));
  const fxs = (S.audio || []).filter((a) => a.recipe || a.sfxr).sort((a, b) => String(b.created || "").localeCompare(String(a.created || "")));
  const beds = (S.audio || []).filter((a) => a.music).sort((a, b) => String(b.created || "").localeCompare(String(a.created || "")));
  const alone = document.documentElement.classList.contains("alone");
  main.innerHTML = `<div class="card"><div class="row between"><h2 style="margin:0">🎙 Voice studio</h2><span class="row" style="gap:6px"><button type="button" class="vsp-new">🎙 Record a new voice</button><button type="button" class="ghost vsp-music" data-tip="Quiet music for under a voice, made on this Mac by code">🎼 Make a music bed</button><button type="button" class="ghost vsp-sfx" data-tip="A whoosh, a bell, a drum hit… built from layers of tone and noise on this Mac">🔊 Make a sound effect</button><button type="button" class="ghost vsp-sfxr" data-tip="A retro sound (coin, laser, explosion…) written as sfxr / jsfxr text: paste it, or draw a random one">📝 Sound from text</button></span></div>
    <div class="muted" style="margin-top:6px">Record a voice live, take after take; join, split and trim the takes; clean them, change the voice, autotune it, add fades and sound effects. Everything runs on this Mac. ${alone ? "What you save is kept in this folder's user-data/ (its Catalog → Audios)." : "What you save goes to Catalog → Audios."}</div></div>
    <div class="card"><div class="row" style="gap:8px"><h3 style="margin:0">Your voices</h3><span class="muted">${mine.length}</span></div>
    ${mine.length ? mine.map((a) => `<div class="row vsp-row" style="gap:12px;padding:8px 0;border-top:1px solid var(--line)"><b style="flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(a.name)}</b><span class="muted">${secs(a.duration)} s</span>
      <audio controls preload="none" src="${esc(audUrl(a))}" style="height:32px"></audio><button type="button" class="ghost small vsp-edit" data-aud="${esc(a.id)}">🎙 Edit</button></div>${a.lyrics ? `<div class="muted vsp-lyr" style="font-size:12px;margin:-4px 0 6px">📜 ${esc(short(a.lyrics.replace(/\s+/g, " "), 140))}${a.words?.length ? ` · ${a.words.length} words timed` : ""}</div>` : ""}`).join("")
      : `<div class="muted">Nothing saved yet: 🎙 Record a new voice, then 💾 Save.</div>`}</div>
    <div class="card"><div class="row" style="gap:8px"><h3 style="margin:0">Your music beds</h3><span class="muted">${beds.length}</span></div>
    ${beds.length ? beds.map((a) => `<div class="row vsp-row" style="gap:12px;padding:8px 0;border-top:1px solid var(--line)"><b style="flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(a.name)}</b><span class="muted">${esc(a.music.mood)} · ${esc(a.music.key)} · ${secs(a.duration)} s</span>
      <audio controls preload="none" src="${esc(audUrl(a))}" style="height:32px"></audio><button type="button" class="ghost small vsp-bed" data-aud="${esc(a.id)}" data-tip="Open its settings to change them: saved as a new bed, this one stays">🎼 Change</button></div>`).join("")
      : `<div class="muted">None yet: 🎼 Make a music bed.</div>`}</div>
    <div class="card"><div class="row" style="gap:8px"><h3 style="margin:0">Your sound effects</h3><span class="muted">${fxs.length}</span></div>
    ${fxs.length ? fxs.map((a) => `<div class="row vsp-row" style="gap:12px;padding:8px 0;border-top:1px solid var(--line)"><b style="flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(a.name)}</b><span class="muted">${a.recipe ? `${a.recipe.layers.length} layer${a.recipe.layers.length === 1 ? "" : "s"}` : "sfxr text"} · ${secs(a.duration)} s</span>
      <audio controls preload="none" src="${esc(audUrl(a))}" style="height:32px"></audio><button type="button" class="ghost small vsp-fx" data-aud="${esc(a.id)}" data-tip="Open its recipe to change it: saved as a new sound, this one stays">🔊 Change</button></div>`).join("")
      : `<div class="muted">None yet: 🔊 Make a sound effect.</div>`}</div>`;
  const back = () => { refresh(true); };
  $(".vsp-music", main).onclick = () => musicBed({ saved: back });
  $(".vsp-sfx", main).onclick = () => soundMaker({ saved: back });
  $(".vsp-sfxr", main).onclick = () => sfxrMaker({ saved: back });
  $$(".vsp-fx", main).forEach((b) => b.onclick = () => { const a = audioOf(b.dataset.aud); if (a.sfxr) return sfxrMaker({ start: a.sfxr, name: `${short(a.name, 60)} (changed)`, title: `(a new sound; “${short(a.name, 40)}” stays)`, saved: back }); soundMaker({ start: a.recipe, name: `${short(a.name, 60)} (changed)`, title: `(a new sound; “${short(a.name, 40)}” stays)`, saved: back }); });
  $(".vsp-new", main).onclick = () => voiceStudio({ title: "a new voice", script: "", target: null, name: "My voice", saved: back });
  $$(".vsp-bed", main).forEach((b) => b.onclick = () => { const a = audioOf(b.dataset.aud); musicBed({ start: a.music, name: `${short(a.name, 60)} (changed)`, title: `(a new bed; “${short(a.name, 40)}” stays)`, saved: back }); });
  $$(".vsp-edit", main).forEach((b) => b.onclick = () => { const a = audioOf(b.dataset.aud);
    voiceStudio({ title: `“${short(a.name, 50)}” (a new voice; this one stays)`, script: "", target: null, name: `${short(a.name, 60)} (edited)`, start: [{ audio: a.id }], saved: back }); });
}

// What the studio's page calls (2026-12-03)
ADDONS["voice-studio"] = { open: voiceStudio, music: musicBed, sfx: soundMaker, sfxr: sfxrMaker, effectsDialog: voiceEffectsDialog, summary: vsFxSummary, page: voiceStudioPage };
