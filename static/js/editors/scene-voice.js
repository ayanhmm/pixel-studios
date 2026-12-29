// ---- Expressive voices (Voice made → Expressive: new projects start with it; older ones only if chosen). The project's emotion table: each emotion's
// speed (× normal; sent to the voice model), pitch (semitones), volume (dB), reverb (0–1) and pause after a line (s),
// applied by the studio after the model speaks. Starts as the studio's table (S.voice_emotions); changes are the project's.
const EMO_COLS = [["speed", "Speed ×", 0.5, 2, 0.01], ["pitch", "Pitch (semitones)", -6, 6, 0.5], ["volume", "Volume (dB)", -12, 12, 0.5], ["reverb", "Reverb", 0, 1, 0.05], ["pause", "Pause after (s)", 0, 3, 0.05]];
const EMO_EDITED = new Set();
const emotionsOf = (p) => ({ ...(S.voice_emotions || {}), ...(p?.emotions || {}) });
function emotionTable(p) {
  const t = emotionsOf(p), own = Object.keys(p?.emotions || {}).length;
  return `<details class="clip-prompt emo-box"><summary>Emotion table <span class="ep-hint">for expressive voices${own ? " · changed for this project" : ""}</span> ${help("Used only when the voice is made Expressive. Each line of a scene's narration is spoken with an emotion: its speed goes to the voice model, then the studio sets its pitch, volume and reverb and the pause after it. Scenes and lines pick an emotion and an intensity (0 to 1, how strongly). Change any number, add your own emotions, or go back to the studio's table.")}</summary>
    <div class="emo-wrap"><table class="emo"><thead><tr><th>Emotion</th>${EMO_COLS.map(([, l]) => `<th>${l}</th>`).join("")}<th></th></tr></thead><tbody>
    ${Object.entries(t).map(([name, r]) => emoRow(name, r)).join("")}</tbody></table></div>
    <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small emo-add">＋ Emotion</button>${own ? `<button type="button" class="ghost small emo-reset">↺ The studio's table</button>` : ""}</div></details>`;
}
const emoRow = (name, r = {}) => `<tr><td><input class="emo-name" value="${esc(name)}" maxlength="30" placeholder="e.g. hopeful"></td>${EMO_COLS.map(([k, , lo, hi, st]) => `<td><input type="number" class="emo-v" data-k="${k}" min="${lo}" max="${hi}" step="${st}" value="${r[k] ?? (k === "speed" ? 1 : 0)}"></td>`).join("")}<td><button type="button" class="mini-btn emo-del" aria-label="Remove this emotion">${ICON.cross}</button></td></tr>`;
function readEmotions(root) {
  const out = {};
  $$(".emo tbody tr", root).forEach((tr) => { const n = $(".emo-name", tr).value.trim().toLowerCase(); if (!n) return; out[n] = Object.fromEntries($$(".emo-v", tr).map((f) => [f.dataset.k, Number(f.value)])); });
  return out;
}
function wireEmotionTable(root, p, dirty) {
  const box = $(".emo-box", root);
  if (!box) return;
  const edited = () => { EMO_EDITED.add(p.id); dirty(); };
  box.addEventListener("input", edited);
  box.addEventListener("click", (e) => {
    if (e.target.closest(".emo-del")) { e.target.closest("tr").remove(); edited(); }
    if (e.target.closest(".emo-add")) { $(".emo tbody", box).insertAdjacentHTML("beforeend", emoRow("", {})); edited(); }
    if (e.target.closest(".emo-reset")) { $(".emo tbody", box).innerHTML = Object.entries(S.voice_emotions || {}).map(([n, r]) => emoRow(n, r)).join(""); EMO_EDITED.add(p.id); $$(".emo tbody tr", box).forEach(() => {}); dirty(); }
  });
}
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
const VO_FRESH = new Set();   // clips whose voice studio starts again from the voice it has (🎙 on its row)
const VO_KIND = {}, VO_OPEN = new Set();   // clip id → the way shown; clips whose voice 1 has its way open (not saved)
const VO_SEL = {};   // clip id → which of its voices is shown (0 = the scene's own, then its pieces, then a piece being added) (not saved)
// (2026-12-24, owner) each voice (the scene's own, or a piece) has its ways along the top: Generate, Upload, Studio
const WAYS = [["generate", "✨", "Generate", "A voice model on this Mac speaks the words"], ["upload", "⬆", "Upload", "A voice file from your Mac"], ["voiceover", "🎙", "Studio", "Record it yourself and shape it in the voice studio, right here"]];
const voTabs = (cur, cls) => `<div class="vo-tabs" role="tablist" aria-label="How this voice is made">${WAYS.map(([k, ic, l, tip]) => `<button type="button" class="vo-tab ${cls} ${cur === k ? "on" : ""}" role="tab" aria-selected="${cur === k}" data-k="${k}" data-w="${k}" data-tip="${esc(tip)}"><span class="vo-tic">${ic}</span>${l}</button>`).join("")}</div>`;
const studioHost = (piece) => ADDONS["voice-studio"] ? `<div class="vs-host" data-vs-host${piece != null ? ` data-piece="${piece}"` : ""}></div>` : missingAddOnHtml("Voice studio");   // clip id → the way shown; clips whose voice 1 has its three ways open (✎) (not saved)
const voiceSource = (v) => v?.source === "upload" ? "upload" : v?.source === "recording" ? "voiceover" : "generate";
function voiceBox(r, c) {
  const style = (c.voice_style_effective || r.setup?.voice_style || "plain"), exp = style === "expressive";
  const v = c.voice, models = (S.local_models || []).filter((x) => x.role === "voice"), emos = Object.keys(emotionsOf(projectOf(r.project_id)));
  const directed = models.some((x) => x.acting?.directions);   // (2026-12-29) a voice model on this Mac takes written directions
  const kind = VO_KIND[c.id] || voiceSource(v);
  const own = r.voices || [], fromP = reelProject(r)?.voices || [], pvs = [...own, ...fromP], prev = sceneAt(r, c, -1), speaks = sceneVoiceOf(r, c);
  const opt = (x) => `<option value="${esc(x.id)}" ${c.voice_pick === x.id ? "selected" : ""}>${esc(x.name)}</option>`;
  const pickRow = pvs.length ? `<div class="ss-grid" style="margin-top:6px"><label>Speaks with ${help("One of this video's voices (Setup → Voice) or its project's (Default settings → Voice). “Same as the scene before” follows the scene before's voice, so a run of scenes keeps one voice and changes together. Without a pick, the video's ★ default speaks (else the project's). Change it, then make the voice again.")}</label>
      <select class="vo-pick"><option value="">The default (${esc((pvs.find((x) => x.default) || pvs[0]).name)})</option>${prev ? `<option value="same" ${c.voice_pick === "same" ? "selected" : ""}>Same as the scene before${c.voice_pick === "same" && speaks ? ` (${esc(speaks.name)})` : ""}</option>` : ""}${own.length && fromP.length ? `<optgroup label="This video's">${own.map(opt).join("")}</optgroup><optgroup label="The project's">${fromP.map(opt).join("")}</optgroup>` : pvs.map(opt).join("")}</select></div>` : "";
  const srcName = v ? (v.source === "upload" ? "uploaded" : v.source === "recording" ? "your recording" : v.style === "expressive" ? `expressive, ${v.lines} line${v.lines === 1 ? "" : "s"}` : "plain") : "";
  // (2026-12-08, owner: the column was cluttered; no shared Generate/Upload/Voiceover) the scene's voice is row 1 of the
  // list of its voices, like the pieces after it: its player and what it is; ✎ opens its three ways (open while it has none)
  const vName = v ? v.voice_name || (v.source ? srcName : models.find((x) => x.id === v.model)?.name || v.model || "Its voice") : "";
  const open = !v || VO_OPEN.has(c.id);
  const has = `<div class="vm-row vo-main"><div class="row vo-top"><span class="vm-n">1</span>${v ? `<button type="button" class="mini-btn vo-play" data-tip="Listen" aria-label="Listen">▶</button><b class="grow vo-name" title="${esc(vName)}">${esc(vName)}</b>
      <button type="button" class="mini-btn vo-edit" aria-label="Edit in the voice studio" data-tip="Open this voice in the voice studio: trim it, clean it, change how it sounds, autotune, add effects or more takes, then save it as this scene's voice (the one now goes to Recently deleted)">🎙</button>${v.source ? `<button type="button" class="mini-btn vo-retime" aria-label="Time its words" data-tip="Time its words: listen to it again with the project's word timing (Whisper) and time the narration's words to it, after you change the narration or if the subtitles drift">⟳</button>` : ""}` : `<b class="grow" style="font-size:var(--size-note)">The scene's voice</b>`}</div>
    ${v ? `<div class="muted vo-meta">${esc(secs(v.duration))} s · ${esc(srcName)}${v.source ? "" : ` · ${esc(models.find((x) => x.id === v.model)?.name || v.model || "")}${v.voice ? ` (${esc(v.voice)})` : ""}`}${v.words ? ` · words timed` : ""} · ${esc(String(v.made || "").slice(0, 16).replace("T", " "))}</div>
    ${v.source || v.effects_skipped ? ownVoiceNotes(c, v) : ""}
    <label class="check" style="margin:6px 0 0"><input type="checkbox" role="switch" class="vo-remake" ${c.voice_remake ? "checked" : ""}> Needs remake ${help("A scene that already has a voice keeps it at Compile (and when every scene is made) unless this is on. It turns on by itself when what the scene says changes (its words, lines, emotion, speed, pause or voice), and off once the voice is made again, whichever way. Untick it to keep the old voice.")}</label>
      ${c.voice_stale && !c.voice_remake ? `<div class="muted" style="font-size:var(--size-small);margin-top:4px">⚠ Its words changed since this voice was made: tick Needs remake to make it again at Compile.</div>` : ""}` : `<div class="muted" style="font-size:var(--size-small)">No voice yet: make one, upload one, or record one.</div>`}`;
  const uploadPart = `<div class="vo-pane" style="margin-top:8px"><label class="add-drop vo-drop">⬆ Choose a voice file from your Mac (MP3, M4A, WAV, AAC, OGG or FLAC)…<input type="file" class="vo-file" hidden accept=".mp3,.m4a,.wav,.aac,.ogg,.flac,audio/*"></label>
      <div class="muted" style="font-size:var(--size-small);margin-top:6px">It becomes this scene's voice (the one it has goes to Recently deleted), is kept in Catalog → Audios as a voiceover tagged “uploaded voice”, and its words are timed by the project's word timing (Default settings → Captions) when there is one.</div><div class="muted vo-up-note" style="font-size:var(--size-small)"></div></div>`;
  const studioPart = `<div class="vo-pane vo-studio-pane" style="margin-top:8px">${studioHost()}</div>`;
  return `<details class="pd-sec re-sec-box vo-box" id="cs-voice"><summary>🎙 Voice studio${v ? ` <span class="ep-hint">${esc(String(v.duration))} s · ${esc(srcName)}${v.words ? ` · words timed` : ""}${(c.voice_more || []).length ? ` · and more pieces` : ""}</span>` : ` <span class="ep-hint">none yet</span>`} ${help("Speaks this scene's narration with a voice model on this Mac (Connections → Audio → Locally hosted) and keeps it in Catalog → Audios under its video. With a word-timing model too, the talking character's mouth follows the words. Plain reads the narration in one go; Expressive (new projects start with it; Voice made, in the project's Voice & style or this video's Setup → Voice) speaks it line by line with emotions and pauses. Voice 1 is the scene's own; the ones after it are more voice pieces.")}</summary>
    ${voiceMoreBox(r, c, { name: v ? vName : "", meta: v ? `${secs(v.duration)} s · ${srcName}` : "", detail: voTabs(open ? kind : "", "vo-kind") + has + (open ? `${kind === "upload" ? uploadPart : kind === "voiceover" ? studioPart : `<div class="vo-pane">${models.length ? "" : `<div class="muted" style="font-size:var(--size-small);margin-top:8px">No voice model on this Mac yet: add one in Connections → Audio based (or upload or record the voice).</div>`}
    ${pickRow}
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap">
      <span class="grow"></span><span class="muted" style="font-size:var(--size-small)">${exp ? "Expressive" : "Plain"} (Setup → Voice)</span>
      <button type="button" class="small vo-make" ${models.length ? "" : "disabled data-tip=\"Add a voice model in Connections → Audio → Locally hosted\""}>${v ? "🎙 Make it again" : "🎙 Make the voice"}</button></div>
    ${exp ? `<div class="ss-grid" style="margin-top:8px">
      <label>Emotion</label><select data-sc="emotion"><option value="">neutral</option>${emos.filter((e) => e !== "neutral").map((e) => `<option ${c.emotion === e ? "selected" : ""}>${esc(e)}</option>`).join("")}</select>
      <label>Intensity</label><span class="row" style="gap:6px"><input type="range" data-sc="intensity" min="0" max="1" step="0.1" value="${c.intensity ?? 1}"><span class="muted vo-int">${c.intensity ?? 1}</span></span>
      ${directed ? `<label>How to say it ${help("For voice models that take written directions (like Qwen3-TTS): a few words on how to say this scene, like “Whisper it, scared”. It wins over the emotion for those models; other models leave it out. A line can have its own: (sad 0.6; Say it close to tears) its words.")}</label><span><input data-sc="direction" maxlength="300" list="vo-dir-list" value="${esc(c.direction || "")}" placeholder="Empty = from the emotion"><datalist id="vo-dir-list">${DIRECTION_CHOICES.map((d) => `<option value="${esc(d)}"></option>`).join("")}</datalist></span>` : ""}
      <label>Speed</label><span class="row" style="gap:6px"><input type="number" data-sc="speed" min="0.5" max="2" step="0.05" value="${c.speed ?? ""}" placeholder="1" style="width:80px"><span class="muted" style="font-size:var(--size-small)">× (empty = normal)</span></span>
      <label>Pause after</label><span class="row" style="gap:6px"><input type="number" data-sc="pause_after" min="0" max="5" step="0.1" value="${c.pause_after ?? ""}" placeholder="0" style="width:80px"><span class="muted" style="font-size:var(--size-small)">seconds after the scene's last line</span></span>
      <label>Lines</label><div><textarea class="vo-lines" rows="4" placeholder="Empty = the narration, one line per sentence. Or one line each, like:\n(excited 0.8) Banana थोड़ा सा radioactive होता है! [pause 0.6]\n(calm) लेकिन डरने की कोई बात नहीं।">${esc(linesText(c.lines))}</textarea>
        <div class="muted" style="font-size:var(--size-small)">Each line: optional <code>(emotion intensity${directed ? "; how to say it" : ""})</code>, the words, and <code>[pause 0.6]</code> anywhere for a pause. Emotions: ${emos.map(esc).join(", ")}.</div></div>
    </div>` : ""}</div>`}` : "") + "</div>" })}</details>`;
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
