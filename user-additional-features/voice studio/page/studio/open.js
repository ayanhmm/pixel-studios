// 🎙 Voice studio: an add-on of Pixel Studios (2026-12-03). Loaded by the studio's page after its own scripts when this folder is
// in Pixel Studios/user-additional-features/ (it uses the page's helpers: modal, call, $, esc…). On its own it's the same
// page (start.sh runs a private studio showing only /addon/voice-studio). It registers what it offers in ADDONS["voice-studio"].
// ------------------------------------------------------------ 🎙 Voice studio (2026-12-02, asked by the owner)
// Record a voice live, take after take, with the words in front of you (they scroll as you speak); bring in files or
// Catalog audio too. Each take is trimmed, put in order (drag), given a gap after it and its own volume. Then: ✨ Clean
// (cut silence, remove noise and rumble, a noise gate, de-ess, compress, level the loudness), 🎭 Voice (pitch and speed,
// bass and treble, echo, radio / telephone / robot, ready presets), 🔊 Sound effects at moments, 🎚 Finish (fades,
// gain). ▶ Hear it renders the result on this Mac with ffmpeg (light: no model, no GPU); Save keeps it in Catalog →
// Audios as a voiceover tagged “user recording” (and as the scene's voice when it was opened from a scene). The browser
// records (MediaRecorder); the server only converts and filters. Opened from a scene's Voice tab → 🎙 Voiceover, and
// from Library → Audios → ＋ Add audio → 🎙 Voice studio.
const VS = { st: null, hist: [], fut: [], tab: "clean", preview: null, previewKey: "", busy: false, opts: null, cursor: {}, mine: [], naming: null };
// (2026-12-08, owner) your own voices: named settings of the Voice and Clean tabs (GET/POST/DELETE voice-studio/voices),
// listed with the ready-made ones in the Voice tab's dropdown. Picking one copies its settings (changing it later changes
// nothing already set). VS.naming: the name box under it ({mode: "new" | "rename", id}).
async function vsLoadMine(root) {
  const d = await fetch("/api/voice-studio/voices").then((x) => x.ok ? x.json() : null).catch(() => null);   // (2026-12-24) not call(): it redraws the page, and the studio in the Clips editor is drawn again by that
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
const VS_CLEAN0 = { trim_silence: false, denoise: "off", rumble: false, gate: false, deess: false, compress: false, normalize: false };
const VS_VOICE0 = { pitch: 0, speed: 1, echo: "none", look: "none", bass: 0, treble: 0, autotune: "off", key: "auto", scale: "auto" };   // (2026-12-02) autotune finds the key itself unless one is picked
const VS_KEYS = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];
// the ready-made tunings: [id, name, the settings that differ, what it does, tags] (their cards: ../voice-tuning.js)
const VS_PRESETS = [["natural", "🙂 Natural", {}, "The voice as it was recorded or made, with nothing changed.", ["plain"]],
  ["deeper", "🐻 Deeper", { pitch: -3, bass: 3 }, "A lower, fuller voice. Good for a grown-up, a villain or a voice that sounds too thin.", ["character"]],
  ["higher", "🐦 Higher", { pitch: 3, treble: 2 }, "A lighter, brighter voice. Good for a younger character.", ["character"]],
  ["narrator", "🎙 Narrator", { pitch: -1, bass: 2, treble: 1 }, "A little lower, warmer and clearer, as storytellers sound. Good for a whole video.", ["story"]],
  ["giant", "👹 Giant", { pitch: -7, bass: 4, echo: "hall" }, "Very deep, with a big hall around it. For giants, demons and gods.", ["character", "story"]],
  ["chipmunk", "🐿 Chipmunk", { pitch: 7, speed: 1.1 }, "Very high and a little fast. For small animals and jokes.", ["character", "funny"]],
  ["radio", "📻 Radio", { look: "radio" }, "Thin and a little rough, as if from an old radio. For news, history and memories.", ["device"]],
  ["telephone", "☎ Telephone", { look: "telephone" }, "As if on the other end of a phone call.", ["device"]],
  ["robot", "🤖 Robot", { look: "robot" }, "A metal, machine-like voice.", ["character", "device"]],
  ["cave", "🕳 Cave", { echo: "cave" }, "Long echoes, as if in a cave or an empty temple. Good for slow, short lines.", ["place"]],
  ["autotune", "🎵 Autotune", { autotune: "hard" }, "Snaps a sung voice onto the notes of its key, for the robotic pop sound.", ["singing"]]];
const VS_CLEAN_ROWS = [["trim_silence", "Cut the silence at the start and end", "The quiet before you start speaking and after you stop is cut away."],
  ["rumble", "Remove rumble", "Cuts the low hum of fans, traffic and desk knocks (below 80 Hz): your voice stays as it is."],
  ["gate", "Noise gate", "Silences the quiet hiss between your words."],
  ["deess", "De-ess", "Softens sharp “s” and “sh” sounds."],
  ["compress", "Even out the loud and soft words", "A gentle compressor: soft words come up, loud ones come down, so it sounds steady."],
  ["normalize", "Level the loudness", "Levels the whole voice to about -16 LUFS, the loudness most reels and podcasts use."]];

// (2026-12-24) the studio's state for what it is opened on (opts): the pop-up and the section on the Clips editor both start from here
function vsInit(opts) {
  VS.opts = opts;
  VS.st = { pieces: [], finish: { fade_in: 0, fade_out: 0, gain: 0 }, sfx: [], sel: 0 };
  VS.hist = []; VS.fut = []; VS.preview = null; VS.previewKey = ""; VS.tab = "clean"; VS.page = "rec"; VS.cursor = {}; VS.naming = null;
  const kept = opts.start?.length === 1 && audioOf(opts.start[0].audio)?.studio;   // a voice saved here before: its takes and settings again
  if (kept) {
    VS.st.pieces = (kept.pieces || []).map((x) => { const a = x.audio && audioOf(x.audio);
      return { ...x, url: x.url ? "/" + String(x.url).split("/").map(encodeURIComponent).join("/") : a ? audUrl(a) : "", duration: x.duration || a?.duration || 0,
        name: x.name || a?.name || "Take", from: x.from || 0, to: x.to || 0, gap: x.gap || 0, volume: x.volume ?? 100, clean: { ...VS_CLEAN0, ...(x.clean || kept.clean || {}) }, voice: { ...VS_VOICE0, ...(x.voice || kept.voice || {}) }, preset: x.preset || "" }; }).filter((p) => p.url);
    if (kept.backing?.audio) VS.st.backing = { ...kept.backing };   // (2026-12-30) its backing music
    VS.st.finish = { ...VS.st.finish, ...(kept.finish || {}) }; VS.st.sfx = [...(kept.sfx || [])]; if (kept.eq) VS.st.eq = kept.eq;   // (2026-12-18) its equaliser
    if (!opts.target && !opts.script) opts.script = kept.lyrics || audioOf(opts.start[0].audio)?.lyrics || "";   // (2026-12-08) its lyrics again
  } else {
    VS.st.pieces = (opts.start || []).map((x) => { const a = x.audio && audioOf(x.audio); return a ? { audio: a.id, name: a.name.slice(0, 40), url: audUrl(a), duration: a.duration, from: 0, to: 0, gap: 0, volume: 100, ...vsNewSettings() } : null; }).filter(Boolean);
  }
}

const vsSaveLabel = (target) => (target ? "Save as this scene's voice" : "Save to library");
function vsHtml(opts, inline = false) {
  const own = ["user recording", "voice", ...(opts.target ? ["voiceover"] : [])];
  // (2026-12-08, owner: "no option to add lyrics" on the studio on its own) not for a scene: the words are yours to type or
  // paste (they scroll while you record, as a scene's narration does) and are kept with the voice, each word timed
  const lyr = !opts.target;
  const recHead = (ic, words, more = "") => `<div class="vs-h"><span class="vs-ic">${lineIcon(ic, 18)}</span><b>${words}</b>${more}</div>`;
  return `<div class="vs vs-paged">
    <div class="vs-head"><div>${inline ? "" : "<h2>Voice studio</h2>"}<div class="muted" style="font-size:var(--size-note)">For ${esc(opts.title)}. Record, trim, clean, shape, then save. ${help("Everything is done on this Mac and kept light: your browser records, and ffmpeg trims, joins and filters (no AI model, nothing uploaded anywhere). Takes you don't save are cleared after a day.")}</div></div>
      <div class="row" style="gap:4px"><button type="button" class="ghost small icon-only vs-undo" data-tip="Undo in the studio (⌘Z)" aria-label="Undo">${lineIcon("undo", 16)}</button><button type="button" class="ghost small icon-only vs-redo" data-tip="Redo (⇧⌘Z)" aria-label="Redo">${lineIcon("redo", 16)}</button></div></div>
    <div class="mk-sided"><nav class="mk-side vs-pagebar"></nav>
    <div class="vs-page" data-page="rec">
    <div class="vs-top">
      <section class="vs-rec card">
        <div class="vs-time">0:00.0</div>
        <div class="vs-meter" aria-hidden="true"><i></i></div>
        <div class="vs-rec-main"><button type="button" class="vs-recbtn" aria-label="Record" data-tip="Record a take (R)"><span></span></button><button type="button" class="ghost small vs-pause" hidden>⏸ Pause</button></div>
        <div class="vs-rec-state muted">Press the red button (or R) to record a take.</div>
        <div class="vs-count" hidden></div>
        <details class="vs-recset"><summary>Microphone</summary><div class="ss-grid" style="margin-top:6px">
          <label>Microphone</label><select class="vs-mic"><option value="">The Mac's default</option></select>
          <label>Count in</label><label class="check" style="margin:0"><input type="checkbox" role="switch" class="vs-countin" checked> 3, 2, 1 before it starts</label>
          <label>Browser cleanup</label><label class="check" style="margin:0"><input type="checkbox" role="switch" class="vs-bns" checked> Less background noise while recording</label></div></details>
        ${vsBackingHtml(opts)}</section>
      <section class="vs-script card">${recHead("script", lyr ? "Words to read" : "Your words", lyr ? help("Type or paste the words (a song's lyrics, a script) to read while you record: they scroll as you speak. They're saved with the voice, and each word is timed (by the word-timing model when there is one, else spread over where you speak). Edit, then Open the voice studio, opens the voice with them again.") : "")}
        ${lyr ? `<textarea class="vs-prompter vs-lyrics" maxlength="4000" aria-label="Lyrics: the words to read while recording" placeholder="Type or paste a script or lyrics here. They scroll while you record, and are saved with the voice.">${esc(opts.script || "")}</textarea>`
          : `<div class="vs-prompter" tabindex="0">${opts.script ? esc(opts.script).replace(/\n/g, "<br>") : `<span class="muted">No words for this one: just speak.</span>`}</div>`}
        <div class="vs-rollrow"><label class="check"><input type="checkbox" role="switch" class="vs-roll" checked> Scroll while recording</label>
          <span class="vs-pace"><span class="muted">slower</span><input type="range" class="vs-wpm" min="80" max="220" step="10" value="140" aria-label="Words a minute" data-tip="How fast the words scroll (words a minute)"><span class="muted">faster</span></span></div></section>
    </div>
    <section class="card vs-takes-card"><div class="row between" style="flex-wrap:wrap;gap:8px">${recHead("listshow", "Takes and clips", `<span class="muted vs-total"></span>${help("They play one after another, top to bottom. Drag ⠿ to reorder. Set where each starts and ends, a gap after it, and its volume. Click a wave to mark where to split it.")}`)}
        <span class="row" style="gap:6px"><select class="vs-addaud" style="width:auto" aria-label="Add one of your audios from the library" data-tip="Adds one of the library's audios as a clip after your takes"><option value="">＋ Add from library</option>${[...(S.audio || [])].sort((a, b) => String(a.name).localeCompare(String(b.name))).map((a) => `<option value="${esc(a.id)}">${a.kind === "voice" ? "🎙" : a.kind === "effect" ? "🔊" : "🎵"} ${esc(a.name)} (${secs(a.duration)} s)</option>`).join("")}</select>
          <label class="ghost-btn small icon-only" style="cursor:pointer" data-tip="Add an audio file from your Mac (mp3, m4a, wav, aac, ogg or flac) as a clip">⬆<input type="file" class="vs-file" aria-label="Add an audio file from your Mac" hidden accept=".mp3,.m4a,.wav,.aac,.ogg,.flac,audio/*"></label></span></div>
      <div class="vs-takes"></div></section>
    </div>
    <div class="vs-page" data-page="polish" hidden><section class="card vs-polish"><div class="vs-ptabs" role="tablist"></div><div class="vs-pbody"></div></section></div></div>
    <section class="card vs-result"><button type="button" class="vs-hear" aria-label="Hear the result" data-tip="Joins your takes with their settings and plays the result">▶</button>
      <div class="vs-res-side"><div class="vs-res-top"><b>Hear the result</b><span class="vs-res-note muted">Hear it before you save: it's made from your takes and settings.</span></div>
        <canvas class="vs-res-wave" height="56"></canvas></div></section>
    ${detailsBoard({ title: "Voice details", name: opts.name || "My voiceover", tags: "", own, note: `${opts.target ? "Saved as this scene's voice (its words timed when the project has word timing), and in the library's Audios as a voiceover." : "Saved in the library's Audios as a voiceover."}`,
      buttons: `${inline ? "" : '<button value="cancel" class="ghost" formnovalidate>Close</button>'}<button value="save" class="vs-save-btn" formnovalidate data-tip="${opts.target ? "This scene speaks with it; a copy is kept in the library's Audios" : "Joins your takes with their settings into one voice, and keeps it with your audios in the library"}">${vsSaveLabel(opts.target)}</button>` })}
  </div>`;
}

function voiceStudio(opts) {
  vsInlineDrop();   // one studio at a time: a pop-up takes the section's place
  vsInit(opts);
  modal(vsHtml(opts), async (fd) => vsSave(fd), { cls: "wide xwide vs-pop", onClose: vsStop });
  const root = $("#modal-body");
  wireTagEditors(root);
  $(".vs-lyrics", root)?.addEventListener("input", (e) => { VS.opts.script = e.target.value; vsDirty(); });
  wireVoiceStudio(root);
  vsLoadMine(root);
}

const vsPlanOf = (st) => ({
  pieces: st.pieces.map((p) => ({ ...(p.piece ? { piece: p.piece } : { audio: p.audio }), name: p.name || "", duration: p.duration, ...(p.from > 0 ? { from: +p.from.toFixed(2) } : {}),
    ...(p.to > 0 && p.to < p.duration - 0.02 ? { to: +p.to.toFixed(2) } : {}), ...(p.gap > 0 ? { gap: p.gap } : {}), ...(p.volume !== 100 ? { volume: p.volume } : {}),
    clean: p.clean || VS_CLEAN0, voice: p.voice || VS_VOICE0, ...(p.preset ? { preset: p.preset } : {}), ...(p.backing_at != null ? { backing_at: p.backing_at } : {}) })),
  finish: st.finish, sfx: st.sfx.filter((x) => x.audio), ...(st.eq && st.eq !== "off" ? { eq: st.eq } : {}), ...(st.backing?.audio ? { backing: st.backing } : {}) });
// what a take's settings do, in a few words (shown on its row)
const vsSummary = (p) => { const c = p.clean || {}, v = p.voice || {}, on = VS_CLEAN_ROWS.filter(([k]) => c[k]).length + (c.denoise && c.denoise !== "off" ? 1 : 0);
  const pr = VS_PRESETS.find(([k]) => k === p.preset && k !== "natural"), my = vsMineOf(p.preset);
  const vo = pr ? pr[1] : my ? `★ ${my.name}` : [v.pitch ? `${v.pitch > 0 ? "+" : ""}${v.pitch} st` : "", v.speed && v.speed !== 1 ? `${v.speed}×` : "", v.echo && v.echo !== "none" ? v.echo : "", v.look && v.look !== "none" ? v.look : "", v.autotune && v.autotune !== "off" ? `autotune ${v.autotune}${v.scale === "chromatic" ? " chromatic" : (v.key || "auto") === "auto" && (v.scale || "auto") === "auto" ? " (finds the key)" : ` ${(v.key || "auto") === "auto" ? "key found" : v.key} ${(v.scale || "auto") === "auto" ? "" : v.scale}`.trimEnd()}` : ""].filter(Boolean).join(" · ");
  return [on ? `✨ ${on} clean` : "", vo ? `🎭 ${vo}` : ""].filter(Boolean).join("  ") || "as recorded"; };
function vsSnap() { VS.hist.push(JSON.stringify(VS.st)); if (VS.hist.length > 60) VS.hist.shift(); VS.fut.length = 0; }
function vsChanged(root, what = "all") { vsDirty(); vsResultNote(root); if (what === "all" || what === "takes") vsTakes(root); if (what === "all" || what === "polish") vsPolish(root); vsUndoBtns(root); vsBackingPaint(root); }
function vsUndoBtns(root) { const u = $(".vs-undo", root), r = $(".vs-redo", root); if (u) u.disabled = !VS.hist.length; if (r) r.disabled = !VS.fut.length; }
function vsResultNote(root) {
  if (!$(".vs-res-note", root)) return;
  $(".vs-result", root)?.classList.toggle("none", !VS.st.pieces.length);
  const fresh = VS.preview && VS.previewKey === JSON.stringify(vsPlanOf(VS.st));
  $(".vs-res-note", root).textContent = !VS.st.pieces.length ? "Record a take (or add a clip) first." : fresh ? `The result: ${secs(VS.preview.duration)} s.${VS.preview.keys?.length ? ` Autotune found: ${VS.preview.keys.join("; ")}.` : ""}` : VS.preview ? "Changed since you heard it: ▶ to hear it again." : "Hear it before you save: it's made from your takes and settings.";
}


// (2026-12-24, owner) the studio as a section of the Clips editor (a scene's Voice studio, under its Template editor), not a pop-up: drawn
// into host. key names what it is open on (reel and scene); drawn again for the same key (the page redraws now and then) it keeps its
// takes and settings, and fresh starts it over (✎ Edit in studio on the scene's voice).
function voiceStudioInline(host, opts, key, fresh = false) {
  const keep = VS.inline && VS.inlineKey === key && VS.st && !fresh, unsaved = keep && VS.inline.classList.contains("dirty");
  if (!keep) { vsStop(); vsInit(opts); } else VS.opts = opts;
  if (opts.at) { VS.page = opts.at === "rec" ? "rec" : "polish"; if (opts.at !== "rec") VS.tab = opts.at; }   // (2026-12-30) opened at one of its parts
  const form = document.createElement("form");
  form.className = "vs-inline";
  form.innerHTML = vsHtml(opts, true);
  detailsApart(form);
  host.replaceChildren(form);
  VS.inline = form; VS.inlineKey = key;
  form.classList.toggle("dirty", !!unsaved);
  form.onsubmit = async (e) => { e.preventDefault(); await vsSave(new FormData(form)); };
  wireTagEditors(form);
  $(".vs-lyrics", form)?.addEventListener("input", (e) => { VS.opts.script = e.target.value; vsDirty(); });
  wireVoiceStudio(form);
  vsLoadMine(form);
  return form;
}
// the section is gone (another studio opened, or the page left): the microphone and sound stop
function vsInlineDrop() {
  if (!VS.inline) return;
  vsStop(); VS.inline.innerHTML = `<div class="muted" style="padding:8px 0">The voice studio is open in a pop-up.</div>`;
  VS.inline = null; VS.inlineKey = "";
}
// takes or changes not saved yet, on something else than key (opening that would drop them)
const vsUnsaved = (key) => !!VS.inline && VS.inlineKey !== key && VS.inline.classList.contains("dirty");
// what changed since it was saved: the pop-up's own flag, or the section's (the page doesn't redraw over it while it is on)
function vsDirty(on = true) { if (VS.inline) VS.inline.classList.toggle("dirty", on); else MODAL.dirty = on; }
// is the studio still on screen (the pop-up open, or the section on the page)
const vsLive = (root) => VS.inline ? root.isConnected : $("#modal").open;
