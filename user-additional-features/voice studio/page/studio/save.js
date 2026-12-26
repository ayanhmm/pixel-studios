async function vsHear(root, btn) {
  if (!VS.st.pieces.length) return toast("Record a take (or add a clip) first.");
  const key = JSON.stringify(vsPlanOf(VS.st));
  if (VS.preview && VS.previewKey === key) return vsPlay(VS.preview.url, 0, 0, btn, (s0) => vsResWave(root, s0));
  if (VS.audio?._btn === btn) return vsPlay(VS.audio._url, 0, 0, btn);   // it's playing: stop
  if (VS.busy) return;
  VS.busy = true; btn.disabled = true; btn.dataset.label ||= btn.textContent; const was = btn.dataset.label, note = $(".vs-res-note", root), round = !!btn.closest(".vs-result");
  if (round) { btn.classList.add("busy"); if (note) note.textContent = "Making it…"; } else btn.textContent = "Making it…";
  const d = await call("POST", "voice-studio/render", vsPlanOf(VS.st)).catch(() => null);
  VS.busy = false; btn.disabled = false; btn.classList.remove("busy"); btn.textContent = was;
  if (!d) return vsResultNote(root);
  VS.preview = { url: "/" + d.url.split("/").map(encodeURIComponent).join("/"), duration: d.duration, keys: d.keys || [] }; VS.previewKey = key;
  vsResultNote(root); vsResWave(root, -1);
  vsPlay(VS.preview.url, 0, 0, btn, (s0) => vsResWave(root, s0));
}
function vsResWave(root, s0) {
  const cv = $(".vs-res-wave", root); if (!cv || !VS.preview) return;
  cv.classList.add("on");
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
  if (btn) { btn.disabled = false; btn.textContent = vsSaveLabel(t); }
  if (!d) return false;
  vsDirty(false);
  toast(t ? `Saved as the scene's voice: ${secs(d.clip?.voice?.duration || d.audio?.duration || 0)} s${d.clip?.voice?.words ? `, ${d.clip.voice.words.length} words timed` : ""} (also in the library's Audios)` : `“${name}” is in the library's Audios${d.audio?.words?.length ? `, its ${d.audio.words.length} words timed` : ""}`);
  VS.opts.saved?.(d);
}

// ---- A voice card's effects (Projects → Voices, a video's Setup → Voice): the studio's Clean and Voice tabs
// (2026-12-02, owner) a voice card's studio effects, in a few words
const vsFxSummary = (fx) => { if (!fx) return "none"; const s = vsSummary({ clean: fx.clean || {}, voice: { ...VS_VOICE0, ...(fx.voice || {}) }, preset: fx.preset || "" }), eq = fx.eq && fx.eq !== "off" ? `🎚 ${eqName(fx.eq)}` : "";
  return s === "as recorded" ? eq || "none" : [s, eq].filter(Boolean).join("  "); };
// only what differs from "as made" is kept (null: no effects)
function tidyEffects(p) {
  const clean = Object.fromEntries(Object.entries(p.clean || {}).filter(([k, v]) => k === "denoise" ? v && v !== "off" : !!v));
  const voice = Object.fromEntries(Object.entries(p.voice || {}).filter(([k, v]) => v !== VS_VOICE0[k]));
  if (voice.autotune === undefined || voice.autotune === "off") { delete voice.key; delete voice.scale; }
  const out = { ...(Object.keys(clean).length ? { clean } : {}), ...(Object.keys(voice).length ? { voice } : {}), ...(p.preset && p.preset !== "natural" && Object.keys(voice).length ? { preset: p.preset } : {}),
    ...(typeof p.eq === "string" && p.eq && p.eq !== "off" ? { eq: p.eq } : {}) };   // (2026-12-18) its equaliser
  return Object.keys(out).length ? out : null;
}
// 🎛 Effects for a voice card (2026-12-02): the voice studio's Clean and Voice tabs, for every voice the card makes
function voiceEffectsDialog(card, done) {
  vsInlineDrop();
  VS.fxOnly = true; VS.opts = { target: null, script: "" };
  VS.st = { pieces: [{ name: card.name || "this voice", clean: { ...VS_CLEAN0, ...(card.effects?.clean || {}) }, voice: { ...VS_VOICE0, ...(card.effects?.voice || {}) }, preset: card.effects?.preset || "", ...(card.effects?.eq ? { eq: card.effects.eq } : {}), url: "", duration: 1 }],
    sel: 0, finish: { fade_in: 0, fade_out: 0, gain: 0 }, sfx: [] };
  VS.hist = []; VS.fut = []; VS.tab = "voice"; VS.preview = null; VS.naming = null;
  modal(`<div class="vs vs-fx"><h2>Effects for “${esc(card.name || "this voice")}”</h2>
    <div class="muted" style="font-size:13px">Every voice this card makes is put through these as soon as it's made (then its words are timed): the same settings as the voice studio's, done on this Mac with ffmpeg. ${help("For example a narrator who is always a little deeper and warmer, cleaned and levelled; a character who always sounds like an old radio; a singer autotuned. A voice made before keeps how it was: make it again to get them.")}</div>
    <section class="card vs-polish"><div class="vs-ptabs" role="tablist"></div><div class="vs-pbody"></div></section>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button type="button" class="ghost vs-fx-none">No effects</button><button value="save">Use these effects</button></div></div>`,
  () => { done(tidyEffects(VS.st.pieces[0])); }, { cls: "wide", onClose: () => { VS.fxOnly = false; } });
  const root = $("#modal-body");
  $(".vs-fx-none", root).onclick = () => { done(null); MODAL.dirty = false; $("#modal").close(); };
  wireVoiceStudio(root);
  vsLoadMine(root);
}

