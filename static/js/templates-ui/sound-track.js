// ---- The track of an Audio card (2026-12-28, owner: "make them play"): a card with a track is heard under its scenes when the
// video is compiled (the server's SceneMusic); without one it plays nothing. Here: its setting (a list, ▶ and suggestions that
// fit the card's mood, never picked by themselves), whether it will be heard, and its music in the previews.
const TRACK_MOODS = {
  "soft-devotional": ["devotional", "bhajan", "temple", "prayer", "spiritual", "flute", "bansuri", "tanpura", "sitar", "om", "peaceful", "sacred"],
  calm: ["calm", "peaceful", "soft", "slow", "gentle", "ambient", "relaxing", "quiet", "piano", "dreamy"],
  epic: ["epic", "heroic", "cinematic", "battle", "war", "orchestral", "drums", "powerful", "triumphant", "trailer"],
  tense: ["tense", "suspense", "dark", "horror", "mystery", "scary", "thriller", "ominous", "danger", "eerie"],
  upbeat: ["upbeat", "happy", "fun", "cheerful", "energetic", "playful", "bright", "funny", "dance", "pop"],
};
const cardTrack = (b, values = {}) => (b?.motion === "music" && audioOf(values.track ?? (b.settings || []).find((s) => s.key === "track")?.default)) || null;
const cardVolume = (b, values = {}) => Number(values.volume ?? (b?.settings || []).find((s) => s.key === "volume")?.default ?? 30);
// Your music that fits the card, best first: how many of its mood's words the track's name, tags and descriptions have.
function tracksFor(b, most = 3) {
  const words = TRACK_MOODS[b?.base || b?.id] || [];
  const fits = (a) => { const has = new Set([a.name, a.note, a.description, ...(a.tags || []), ...(a.aliases || [])].filter(Boolean).join(" ").toLowerCase().split(/[^a-z]+/)); return words.filter((w) => has.has(w)).length; };
  return (S.audio || []).filter((a) => (a.kind || "music") === "music" && !a.hidden).map((a) => [fits(a), a]).filter(([n]) => n).sort((x, y) => y[0] - x[0]).slice(0, most).map(([, a]) => a);
}
function trackField(b, v, attrs, disabled) {
  const list = (S.audio || []).filter((x) => x.kind !== "voice"), fit = disabled ? [] : tracksFor(b);
  const listen = (id, name) => `<button type="button" class="ghost small icon-only trk-play" data-track="${esc(id)}" data-tip="Listen" aria-label="Listen to ${esc(name)}">▶</button>`;
  return `<div class="trk-field"><div class="trk-row"><select ${attrs}><option value="">No track (plays nothing)</option>${list.map((x) => `<option value="${esc(x.id)}" ${x.id === v ? "selected" : ""}>${x.kind === "effect" ? "🔊" : "🎵"} ${esc(x.name)}${x.license ? ` (${esc(licenceCode(x))})` : ""}</option>`).join("")}</select>${listen("", "the chosen track")}</div>
    ${fit.length ? `<div class="trk-fit" ${v ? "hidden" : ""}><span class="muted">Fits this mood:</span>${fit.map((a) => `<div class="trk-row">${listen(a.id, a.name)}<span class="grow trk-name">${esc(a.name)}</span><button type="button" class="ghost small trk-use" data-track="${esc(a.id)}">Use</button></div>`).join("")}</div>` : ""}</div>`;
}
document.addEventListener("click", (e) => {
  const b = e.target.closest?.(".trk-play, .trk-use"); if (!b) return;
  const box = b.closest(".trk-field"), sel = $("select", box);
  e.preventDefault();
  if (b.matches(".trk-use")) { sel.value = b.dataset.track; ["input", "change"].forEach((t) => sel.dispatchEvent(new Event(t, { bubbles: true }))); return; }
  const a = audioOf(b.dataset.track || sel.value);
  if (!a) return toast("Pick a track first.");
  playToggle(`trk:${a.id}`, audUrl(a), { btn: b, group: $$(".trk-play", box), drop: true });
});
document.addEventListener("change", (e) => { const f = e.target.closest?.(".trk-field"), fit = f && $(".trk-fit", f); if (fit) fit.hidden = !!e.target.value; });

// Only one music plays in a video: what it has of its own (r.music_from, worked out by the server) keeps the cards silent.
const MUSIC_OWN = { background: "has Background music", tracks: "has a music track of its own", project: "gets its music from the project" };
// Under the Audio part's settings: will it be heard?
function trackHeard(ed, b, values) {
  if (b?.motion !== "music") return "";
  const [r] = ed.mode === "scene" ? ed.scene?.() || [] : [], a = cardTrack(b, values), own = MUSIC_OWN[r?.music_from];
  const fromProject = r && !r.sound ? projectOf(r.project_id)?.sound : "", picked = r && !settingsOwn(ed, "sound") ? blockOf(r.sound || fromProject || "") : null;
  return `<div class="trk-heard muted" role="status">${own ? `Silent here: this video ${own}, and only one music plays at a time.`
    : picked ? `This video uses the card “${esc(picked.name)}” instead (${fromProject ? "its project's Default settings → Style" : "Setup → Visuals"} → Baseline audio). Change something here to give this scene its own.`
    : a ? `Heard under ${r ? "this scene" : "scenes made with this template"} once the video is compiled${r ? "" : ", in videos with no music of their own"}.` : "Pick a track to hear music here."}</div>`;
}
// The card's music in a preview, from ▶ to ⏹. One that is playing goes on when the preview is drawn again with other settings.
function previewMusic(stage, slots, settings, was) {
  const b = blockOf(slots.sound), v = settings.sound || {}, a = settings.music_off ? null : cardTrack(b, v);
  if (was && was.id !== a?.id) was.audio.pause();
  if (!a) return null;
  const audio = was?.id === a.id ? was.audio : new Audio(audUrl(a));
  const loud = Math.min(1, cardVolume(b, v) / 100), fade = Number(v.fade ?? b.settings?.find((s) => s.key === "fade")?.default ?? 0);
  if (was?.audio !== audio || was.fade !== fade) audio._from = performance.now();   // it fades in again when that setting changed
  audio.loop = true; audio._level = () => Math.min(1, (performance.now() - audio._from) / 1000 / (fade || 0.001)) * loud;
  audio.volume = audio._level();
  const rise = () => { audio.volume = audio._level(); if (!audio.paused && audio.volume < loud) requestAnimationFrame(rise); };
  audio.onplay = rise; if (!audio.paused) rise();
  audio.ontimeupdate = () => { if (!stage.isConnected) audio.pause(); };   // its page was left
  if (audio.paused) audio.play().catch(() => {});
  return { id: a.id, audio, fade };
}
