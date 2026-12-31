// ---- Expressive voices (Voice made → Expressive: new projects start with it; older ones only if chosen). How a line is said is a
// dialogue delivery: catalog/deliveries.js (emotionsOf: the ones that apply here; the emotion table was here until 2026-12-29).
// A scene's voice: made on this Mac by a voice model (POST …/voice), plain or expressive. Expressive scenes have an
// emotion, intensity, speed and pause after, and may be written as lines: "(excited 0.8) Text [pause 0.6] more text".
// (2026-12-29) "(sad 0.6; Say it close to tears) …": after a semicolon, how to say it, for voice models that take written directions
const LINE_RE = /^\(\s*([a-z][a-z0-9 _-]*?)(?:\s+([0-9]*\.?[0-9]+))?\s*(?:;\s*([^)]{1,300}?))?\s*\)\s*(.*)$/i;
const linesText = (lines) => (lines || []).map((l) => `${l.emotion || l.direction ? `(${l.emotion || "neutral"}${l.intensity != null ? " " + l.intensity : ""}${l.direction ? "; " + l.direction : ""}) ` : ""}${l.text}${l.pause_after != null ? ` [pause ${l.pause_after}]` : ""}`).join("\n");
// Ready choices for "How to say it" (any words work; only voice models that take written directions use them)
const DIRECTION_CHOICES = ["Whisper it, scared.", "Say it sadly, close to tears.", "Say it angrily.", "Say it calmly and slowly.", "Say it frightened, with a shaking voice.",
  "Say it brightly, like a child.", "Say it slowly, like an old woman telling a story.", "Say it like a news reader."];
function readLines(t) {
  return t.split("\n").map((x) => x.trim()).filter(Boolean).map((x) => {
    const m = LINE_RE.exec(x), line = m ? { text: m[4], emotion: m[1].toLowerCase(), ...(m[2] ? { intensity: Math.min(1, Number(m[2])) } : {}), ...(m[3]?.trim() ? { direction: m[3].trim() } : {}) } : { text: x };
    const end = /\[\s*pause\s+([0-9]*\.?[0-9]+)\s*s?\s*]\s*$/i.exec(line.text);   // a pause at the very end is the line's pause after
    if (end) { line.text = line.text.slice(0, end.index).trim(); line.pause_after = Math.min(5, Number(end[1])); }
    return line;
  }).filter((l) => l.text);
}
// The voices a video's scenes can pick (2026-12-02): the video's own (Setup → Voice), then its project's.
const videoVoices = (r) => [...(r.voices || []), ...(reelProject(r)?.voices || [])];
// Which voice speaks a scene: its pick, "same" (followed back), else the video's default, the project's (or the first).
function sceneVoiceOf(r, c) {
  const vs = videoVoices(r);
  if (!vs.length) return null;
  let at = (r.clips || []).findIndex((x) => x.id === c.id), pick = c.voice_pick || "";
  while (pick === "same" && at > 0) { at--; pick = r.clips[at].voice_pick || ""; }
  return vs.find((v) => v.id === pick) || vs.find((v) => v.default) || vs[0];
}
// (2026-12-02) an uploaded or recorded voice and its subtitles: the subtitles show the narration's words, each at the
// moment it's said (word timing listens to the voice). When the voice says other words, the subtitles can't match it:
// say so, and offer to make the narration what it says (editable). Timings lost to a bug: offer to time them again.
function ownVoiceNotes(c, v) {
  const out = [];
  if (v.effects_skipped) out.push(`<div class="tp-check">⚠ Made without its voice card's effects: the voice studio (an add-on) isn't installed. Contact the app administrator to get it, then make the voice again to have them.</div>`);   // (2026-12-03)
  if (v.words_lost) out.push(`<div class="tp-check">⚠ Its subtitle timings were wrong (a studio bug, fixed on 2 December) and were taken off, so its words are spread evenly. Press ⟳ Time its words.</div>`);
  if (v.mismatch) out.push(`<div class="tp-check vo-mis">⚠ It doesn't say the scene's narration, so the subtitles (the narration's words) can't follow it. It sounds like: <i>“${esc(short(v.heard || "", 220))}”</i>
      <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="small vo-useheard">Use what it says as the narration…</button><span class="muted" style="font-size:var(--size-small)">or change the narration (Scene tab), then ⟳ Time its words</span></div></div>`);
  else if (v.heard_partial) out.push(`<div class="muted" style="font-size:var(--size-small);margin-top:4px">The word timing heard only part of it, so the subtitle words follow where you speak in the recording (its pauses) instead.</div>`);
  if (!v.mismatch && c.voice_stale) out.push(`<div class="tp-check">⚠ The narration changed since this voice was timed: ⟳ Time its words, so the subtitles follow the new words.</div>`);
  if (!v.heard_words && !v.words_lost && !(S.local_models || []).some((x) => x.role === "timing")) out.push(`<div class="muted" style="font-size:var(--size-small);margin-top:4px">No word timing on this Mac: the subtitles are spread evenly over the voice. Add Whisper in Connections → Audio based → Captions.</div>`);
  return out.join("");
}
// (2026-12-02, owner) how a scene gets its voice: made by a voice model (Generate), a file from the Mac (Upload), or
// recorded and shaped in the 🎙 voice studio (Voiceover). The voice it has shows above them, whichever way it came.
const VO_KIND = {}, VO_OPEN = new Set();   // clip id → the way shown; clips whose voice 1 has its way open (not saved)
const VO_SEL = {};   // clip id → which of its voices is shown (0 = the scene's own, then its pieces, then a piece being added) (not saved)
// (2026-12-24, owner) each voice (the scene's own, or a piece) has its ways: Generate, Upload, Record (2026-12-30: Studio before; editing is voice-tools.js)
const WAYS = [["generate", "✨", "Generate", "A voice model on this Mac speaks the words"], ["upload", "⬆", "Upload", "A voice file from your Mac"], ["voiceover", "🎙", "Record", "Record it yourself, right here"]];
const voTabs = (cur, cls) => `<div class="vo-tabs" role="tablist" aria-label="How this voice is made">${WAYS.map(([k, ic, l, tip]) => `<button type="button" class="vo-tab ${cls} ${cur === k ? "on" : ""}" role="tab" aria-selected="${cur === k}" data-k="${k}" data-w="${k}" data-tip="${esc(tip)}"><span class="vo-tic">${ic}</span>${l}</button>`).join("")}</div>`;
// where the voice studio is drawn: to record a new voice, or (edit) to work on the one there is; piece = a voice piece's number
const studioHost = (piece, edit) => ADDONS["voice-studio"] ? `<div class="vs-host" data-vs-host${piece != null ? ` data-piece="${piece}"` : ""}${edit ? " data-edit" : ""}></div>` : missingAddOnHtml("Voice studio");
const voWays = (tabs, has) => `<div class="vo-ways"><span class="muted vo-tools-h">${has ? "Replace it" : "Give it a voice"}</span>${tabs}</div>`;
const studioKey = (r, c, piece, edit) => [r.id, c.id, piece ?? "", edit ? "edit" : "new", (piece == null ? c.voice : c.voice_more?.[piece])?.audio || ""].join(":");
const voiceSource = (v) => v?.source === "upload" ? "upload" : v?.source === "recording" ? "voiceover" : "generate";
// (2026-12-30, owner) a scene's own Intensity and Speed are not asked for any more: Delivery settings does both. One that has them (an agent, an
// import) still shows them, since they still change its voice.
function voiceBox(r, c) {
  const style = (c.voice_style_effective || r.setup?.voice_style || "plain"), exp = style === "expressive";
  const v = c.voice, models = (S.local_models || []).filter((x) => x.role === "voice"), emos = emotionsOf(projectOf(r.project_id), r, c);
  const directed = models.some((x) => x.acting?.directions);   // (2026-12-29) a voice model on this Mac takes written directions
  const kind = VO_KIND[c.id] || voiceSource(v);
  const own = r.voices || [], fromP = reelProject(r)?.voices || [], pvs = [...own, ...fromP], prev = sceneAt(r, c, -1), speaks = sceneVoiceOf(r, c);
  const opt = (x) => `<option value="${esc(x.id)}" ${c.voice_pick === x.id ? "selected" : ""}>${esc(x.name)}</option>`;
  let step = 0;   // the steps of making a voice, in the order they are done, then its button (2026-12-30, owner)
  const lab = (t, h = "") => `<label><b class="vo-step">${++step}</b> ${t} ${h}</label>`;
  const pickRow = pvs.length ? `${lab("Who speaks", help("One of this video's voices (Setup → Voice) or its project's (Default settings → Voice). “Same as the scene before” follows the scene before's voice, so a run of scenes keeps one voice and changes together. Without a pick, the video's ★ default speaks (else the project's). Change it, then make the voice again."))}
      <select class="vo-pick"><option value="">The default (${esc((pvs.find((x) => x.default) || pvs[0]).name)})</option>${prev ? `<option value="same" ${c.voice_pick === "same" ? "selected" : ""}>Same as the scene before${c.voice_pick === "same" && speaks ? ` (${esc(speaks.name)})` : ""}</option>` : ""}${own.length && fromP.length ? `<optgroup label="This video's">${own.map(opt).join("")}</optgroup><optgroup label="The project's">${fromP.map(opt).join("")}</optgroup>` : pvs.map(opt).join("")}</select>` : "";
  const srcName = v ? (v.source === "upload" ? "uploaded" : v.source === "recording" ? "from the voice studio" : v.style === "expressive" ? `expressive, ${v.lines} line${v.lines === 1 ? "" : "s"}` : "plain") : "";
  // (2026-12-30, owner) the voice it has comes first, with the tools that edit it, then the ways to replace it
  const vName = v ? v.voice_name || (v.source ? (v.source === "upload" ? "Uploaded voice" : "From the voice studio") : models.find((x) => x.id === v.model)?.name || v.model || "Its voice") : "";
  const open = !v || VO_OPEN.has(c.id), edit = !!v && open && kind === "edit", way = open && !edit ? (kind === "edit" ? "generate" : kind) : "";
  const madeBy = v ? [v.source ? srcName : `${srcName}, made with ${models.find((x) => x.id === v.model)?.name || v.model || "a voice model"}${v.voice ? ` (${v.voice})` : ""}`, String(v.made || "").slice(0, 16).replace("T", " ")].filter(Boolean).join(" · ") : "";
  const has = `<div class="vm-row vo-main">${v ? `<div class="row vo-top"><button type="button" class="mini-btn vo-play" data-tip="Listen" aria-label="Listen">▶</button><b class="vo-name" title="${esc(vName)}">${esc(vName)}</b><span class="muted grow vo-meta">${esc(secs(v.duration))} s${v.words ? " · words timed" : ""}</span>
      ${v.source ? `<button type="button" class="mini-btn vo-retime" aria-label="Time its words" data-tip="Time its words: listen to it again with the project's word timing (Whisper) and time the narration's words to it, after you change the narration or if the subtitles drift">⟳</button>` : ""}
      <label class="check vo-remake-l"><input type="checkbox" role="switch" class="vo-remake" ${c.voice_remake ? "checked" : ""}> Needs remake ${help("A scene that already has a voice keeps it at Compile (and when every scene is made) unless this is on. It turns on by itself when what the scene says changes (its words, lines, emotion, speed, pause or voice), and off once the voice is made again, whichever way. Untick it to keep the old voice.")}</label></div>
    <div class="muted vo-meta">${esc(madeBy)}</div>
    ${v.source || v.effects_skipped ? ownVoiceNotes(c, v) : ""}
    ${c.voice_stale && !c.voice_remake ? `<div class="muted" style="font-size:var(--size-small);margin-top:4px">⚠ Its words changed since this voice was made: tick Needs remake to make it again at Compile.</div>` : ""}` : `<b style="font-size:var(--size-note)">No voice yet</b>`}
    ${voiceToolsRow({ has: !!v?.audio, open: edit })}</div>${edit ? `<div class="vo-pane vo-studio-pane" style="margin-top:8px">${studioHost(null, true)}</div>` : ""}`;
  const uploadPart = `<div class="vo-pane" style="margin-top:8px"><label class="add-drop vo-drop">⬆ Choose a voice file from your Mac (MP3, M4A, WAV, AAC, OGG or FLAC)…<input type="file" class="vo-file" hidden accept=".mp3,.m4a,.wav,.aac,.ogg,.flac,audio/*"></label>
      <div class="muted" style="font-size:var(--size-small);margin-top:6px">It becomes this scene's voice (the one it has goes to Recently deleted), is kept in Catalog → Audios as a voiceover tagged “uploaded voice”, and its words are timed by the project's word timing (Default settings → Captions) when there is one.</div><div class="muted vo-up-note" style="font-size:var(--size-small)"></div></div>`;
  const studioPart = `<div class="vo-pane vo-studio-pane" style="margin-top:8px">${studioHost()}</div>`;
  // Generate: who speaks, what is said, how, the silence after it, and the button that makes it last
  const generatePart = () => { const follows = lineFollows(c), cur = c.emotion || "neutral"; return `<div class="vo-pane">${models.length ? "" : `<div class="muted" style="font-size:var(--size-small);margin-top:8px">No voice model on this Mac yet: add one in Connections → Audio based (or upload or record the voice).</div>`}
    <div class="ss-grid vo-steps">${pickRow}
      ${lab("What is said")}${exp ? sceneLinesBox(c, emos, directed) : `<div>${esc(c.narration || "") || `<span class="muted">No narration yet.</span>`}<div class="muted" style="font-size:var(--size-small)">The narration, read in one go: change it in the Scene tab.</div></div>`}
      ${exp ? `${lab("How it is said", `${help("How this scene's words are said: whisper, angry, mysterious… Each is made in Catalog → Audio → Dialogue delivery, with a description and its sound. A line can have its own (above).")} ${fromCatalog("deliveries")}`)}<span class="row" style="gap:8px;flex-wrap:wrap"><input type="hidden" data-sc="emotion" value="${esc(c.emotion || "")}">${follows
        ? `<button type="button" class="ghost dl-pick vo-dlv"><b>${esc(cur)}</b><span class="muted">${esc(emos[cur] ? dlvSays(emos[cur]) : "not one of the deliveries: spoken as neutral")}</span></button>`
        : `<span class="muted">${c.lines.length > 1 ? "Each line has its own, above." : "Its line has its own, above."}</span>${c.lines.length > 1 ? `<button type="button" class="ghost small vo-allone">Say them all one way…</button>` : ""}`}</span>
      ${sceneDeliveryBox(r, c)}
      ${directed ? `${lab("How to say it", help("For voice models that take written directions (like Qwen3-TTS): a few words on how to say this scene, like “Whisper it, scared”. It is used in place of the delivery's description; other models leave it out. A line can have its own (above)."))}<span><input data-sc="direction" maxlength="300" list="vo-dir-list" value="${esc(c.direction || "")}" placeholder="Empty = from the delivery"></span>` : ""}
      ${c.intensity != null ? `<label>Intensity</label><span class="row" style="gap:6px"><input type="range" data-sc="intensity" min="0" max="1" step="0.1" value="${c.intensity}"><span class="muted vo-int">${c.intensity}</span></span>` : ""}
      ${c.speed != null ? `<label>Speed</label><span class="row" style="gap:6px"><input type="number" data-sc="speed" min="0.5" max="2" step="0.05" value="${c.speed}" placeholder="1" style="width:80px"><span class="muted" style="font-size:var(--size-small)">× (empty = normal)</span></span>` : ""}
      ${lab("Silence at the end of the scene")}<span class="row" style="gap:6px"><input type="number" data-sc="pause_after" min="0" max="5" step="0.1" value="${c.pause_after ?? ""}" placeholder="0" style="width:80px"><span class="muted" style="font-size:var(--size-small)">seconds, after its last line</span></span>` : ""}</div>
    <div class="row vo-make-row"><span class="muted" style="font-size:var(--size-small)">${exp ? "Expressive" : "Plain"} (Setup → Voice)</span>
      <button type="button" class="vo-make" ${models.length ? "" : "disabled data-tip=\"Add a voice model in Connections → Audio → Locally hosted\""}>${v ? "🎙 Make it again" : "🎙 Make the voice"}</button></div></div>`; };
  return { id: "cs-voice", cls: "vo-box", icon: "mic", name: "Clip voice", state: scenesSilent(r) ? "Kept silent in this video" : v ? `${secs(v.duration)} s${(c.voice_more || []).length ? " · and more pieces" : ""}` : "No voice yet", todo: !v && !scenesSilent(r),
    help: help("Speaks this scene's narration with a voice model on this Mac (Connections → Audio → Locally hosted) and keeps it in Catalog → Audios under its video. With a word-timing model too, the talking character's mouth follows the words. Plain reads the narration in one go; Expressive (new projects start with it; Voice made, in the project's Voice & style or this video's Setup → Voice) speaks it line by line with emotions and pauses. Voice 1 is the scene's own; the ones after it are more voice pieces."),
    body: `${scenesSilent(r) ? `<div class="vm-note">Kept silent: this video is told by one long voice. Change it in Video music, Other audio.</div>` : ""}
    ${voiceMoreBox(r, c, { name: v ? vName : "", meta: v ? `${secs(v.duration)} s` : "", detail: has + voWays(voTabs(way, "vo-kind"), !!v) + (way === "upload" ? uploadPart : way === "voiceover" ? studioPart : way === "generate" ? generatePart() : "") })}` };
}
// Pictures in this scene: its place, characters and things, picked from your images (Catalog → Images), for this scene
// only (cards of the video and its project). Their descriptions also go into the prompt copied for a video site.
const SP_MORE = {};   // clip id → how many thing slots its Images tab shows (＋ Thing adds one; not saved)
const SP_MOREC = {};   // … and character slots (＋ Character)
const SP_UI = {};   // clip id → {who: the character or thing shown in its Images (c0, t1…), tab: {c: tab, t: tab}} (not saved)
// One picture's morph: a live preview, the quick presets, a slider for each setting (dark edges and the focus point
// for the place only), a tint colour, flip, Reset and Save. Closed until its ◐ is pressed (MORPH_OPEN).
const MORPH_OPEN = new Set();
// The preview's CSS: the same filters the scene uses (the tint made with filters here too), and the flip.
const morphThumbCss = (m) => { const f = morphFilter(m, true).replace(/blur\(([\d.]+)cqh\)/, (_, v) => `blur(${(v * 0.6).toFixed(1)}px)`); return `${f ? `filter:${f};` : ""}${m?.flip ? "transform:scaleX(-1);" : ""}`; };
function morphEditor(key, im, m0) {
  const m = { ...(m0 || {}) }, place = key === "place", val = (k) => m[k] ?? MORPH_FIELDS[k][2];
  const row = (k) => { const [lo, hi, , label] = MORPH_FIELDS[k]; return `<label class="mp-l">${label}</label><span class="row" style="gap:8px"><input type="range" data-mf="${k}" min="${lo}" max="${hi}" step="1" value="${val(k)}" style="flex:1"><span class="mp-v" data-mv="${k}">${val(k)}</span></span>`; };
  return `<div class="mp" data-mkey="${esc(key)}">
    <div class="mp-prev ${place ? "wide" : ""}"><div class="mp-img" style="background:url('/${esc(im.url)}') ${val("focus_x")}% ${val("focus_y")}%/${place ? "cover" : "contain"} no-repeat"></div><div class="mp-layers"></div></div>
    <div class="mp-body">
      <div class="mp-presets">${Object.entries(MORPH_PRESETS).map(([k, [l]]) => `<button type="button" class="tog small" data-mp="${k}" aria-pressed="${(m.preset || (morphOn(m) ? "" : "none")) === k}">${esc(l)}</button>`).join("")}</div>
      <div class="ss-grid mp-grid">${["brightness", "blur", "saturation", "contrast", "grayscale"].map(row).join("")}
        <label class="mp-l">Tint colour</label><span class="row" style="gap:8px"><input type="color" data-mf="tint" value="${esc(m.tint || DEFAULT_TINT)}"><input type="range" data-mf="tint_amount" min="0" max="100" step="1" value="${val("tint_amount")}" style="flex:1" aria-label="How much tint"><span class="mp-v" data-mv="tint_amount">${val("tint_amount")}</span></span>
        ${place ? ["vignette", "focus_x", "focus_y"].map(row).join("") : ""}
        <label class="mp-l">Flip</label><label class="check" style="margin:0"><input type="checkbox" role="switch" data-mf="flip" ${m.flip ? "checked" : ""}> Mirror it left to right</label></div>
      <div class="row" style="gap:8px;margin-top:8px;justify-content:flex-end"><button type="button" class="ghost small mp-reset">Reset</button><button type="button" class="small mp-save" disabled>Save</button></div>
    </div></div>`;
}
// Wires the open morph panels of a scene: the preview follows every change; Save keeps it on the scene.
function wireMorphs(el, r, c, i, base) {
  $$(".mp", el).forEach((box) => {
    const key = box.dataset.mkey, was = JSON.stringify((c.images?.morphs || {})[key] || {});
    let m = { ...((c.images?.morphs || {})[key] || {}) };
    const draw = () => {
      const pic = $(".mp-img", box);
      pic.style.filter = morphFilter(m, true).replace(/blur\(([\d.]+)cqh\)/, (_, v) => `blur(${(v * 1.6).toFixed(1)}px)`) || "none";
      pic.style.transform = m.flip ? "scaleX(-1)" : "none";
      if (key === "place") $(".mp-img", box).style.backgroundPosition = `${m.focus_x ?? 50}% ${m.focus_y ?? 50}%`;
      $(".mp-layers", box).innerHTML = key === "place" ? morphLayers({ ...m, tint_amount: 0 }) : "";
      $$("[data-mf]", box).forEach((f) => { const k = f.dataset.mf; if (f.type === "checkbox") f.checked = !!m.flip; else if (k === "tint") f.value = m.tint || DEFAULT_TINT; else f.value = m[k] ?? MORPH_FIELDS[k][2]; });
      $$("[data-mv]", box).forEach((x) => { x.textContent = m[x.dataset.mv] ?? MORPH_FIELDS[x.dataset.mv][2]; });
      $$("[data-mp]", box).forEach((b) => b.setAttribute("aria-pressed", String((m.preset || (morphOn(m) ? "" : "none")) === b.dataset.mp)));
      $(".mp-save", box).disabled = JSON.stringify(clean()) === was;
    };
    const clean = () => Object.fromEntries(Object.entries(m).filter(([k, v]) => k === "preset" ? v && v !== "none" : k === "flip" ? v === true : k === "tint" ? Number(m.tint_amount) > 0 : MORPH_FIELDS[k] ? Number(v) !== MORPH_FIELDS[k][2] : false));
    box.addEventListener("input", (e) => {
      const f = e.target.closest("[data-mf]");
      if (!f) return;
      const k = f.dataset.mf;
      m[k] = f.type === "checkbox" ? f.checked : k === "tint" ? f.value : Number(f.value);
      if (k === "tint" && !Number(m.tint_amount)) m.tint_amount = 35;
      delete m.preset;
      draw();
    });
    $$("[data-mp]", box).forEach((b) => b.onclick = () => { m = { ...(b.dataset.mp === "none" ? {} : { ...MORPH_PRESETS[b.dataset.mp][1], preset: b.dataset.mp }), ...(m.flip ? { flip: true } : {}), ...(key === "place" && m.focus_x != null ? { focus_x: m.focus_x, focus_y: m.focus_y } : {}) }; draw(); });
    $(".mp-reset", box).onclick = () => { m = {}; draw(); };
    $(".mp-save", box).onclick = () => {
      const own = c.images || {}, morphs = { ...(own.morphs || {}) }, now = clean();
      if (Object.keys(now).length) morphs[key] = now; else delete morphs[key];
      editStep(`Changed how a picture looks in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { images: { ...own, morphs } }, { images: own }, pagePath(), false)
        .then(() => toast("Saved: the scene is made with it next time (Compile makes changed scenes again)")).catch(() => {});
    };
    draw();
  });
}
// (2026-12-03) A scene picture's variant: the one it shows, and the moments it changes to another (images.variants).
// a change's style (cut, fade, flash) and length
const varStyleFields = (w) => `<select class="spv-style" aria-label="How it changes" data-tip="Cut: at once · Fade: the two cross over · Flash: a burst of light over the change">${optionList(VAR_STYLES, w.style || "cut")}</select>${(w.style || "cut") === "cut" ? "" : `<input type="number" class="spv-dur" step="0.1" min="0.1" max="5" value="${Number(w.duration) || (w.style === "fade" ? 0.8 : 0.4)}" style="width:64px" aria-label="How long it takes, in seconds" data-tip="How long the ${w.style === "fade" ? "fade" : "flash"} takes (s)"><span class="muted" style="font-size:var(--size-small)">s</span>`}`;
