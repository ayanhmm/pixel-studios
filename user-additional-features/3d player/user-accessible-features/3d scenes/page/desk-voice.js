// 3D scenes: the desk's Voice tab (2026-12-26): hear the scene with the voice of the video it is for, and fit its steps and cuts to it. The voice is only for listening here: a 3D scene never holds one,
// the video plays its own. Names start with sc3.
const sc3Voiced = (r) => (r?.clips || []).filter((c) => c.voice?.words?.length);
function sc3VoiceHtml(D) {
  const V = D.voice || {}, reels = [...(S.reels || [])].sort((a, b) => (b.created || "").localeCompare(a.created || "")), clips = sc3Voiced(V.reel), c = clips.find((x) => x.id === V.clip);
  const cues = [...D.scene.cast.flatMap((x) => x.steps), ...D.scene.shots].filter((x) => x.word).map((x) => st3Said(D.said || [], x.word)).filter((t) => t != null);
  const words = !c ? "" : `<div class="s3-sec"><div class="s3-lab">What is said</div><p class="s3-words">${D.said.map((w, i) => `<button type="button" class="s3-w ${cues.some((t) => Math.abs(t - w.start) < 0.001) ? "cue" : ""}" data-w="${i}" data-tip="${w.start.toFixed(1)} s">${esc(w.word)}</button>`).join(" ")}</p>
      <div class="muted s3-say">${V.length.toFixed(1)} seconds. Click a word to go there; underlined words start a step or a cut.</div>
      <div class="s3-fields s3-fitrow"><button type="button" class="small s3-fit">Fit the scene to this voice</button>${V.before ? `<button type="button" class="ghost small s3-unfit">Put it back</button>` : ""}</div>
      <div class="muted s3-say">${V.says || "Steps and cuts with a word or a beat stay on it. What is between them is stretched or squeezed to fill the time, and the other cuts move to a pause."}</div></div>`;
  return `<div class="s3-sec"><div class="s3-lab">Hear it with a video's voice</div><div class="s3-fields">
      <label class="s3-f">Video <select class="s3-vreel">${optionList([["", "Choose a video…"], ...reels.map((r) => [r.id, r.title])], V.reel?.id || "")}</select></label>
      ${V.reel && clips.length ? `<label class="s3-f">Scene <select class="s3-vclip">${optionList([["", "Choose a scene…"], ...clips.map((x) => [x.id, clipLabel(x, V.reel.clips.indexOf(x))])], V.clip || "")}</select></label>` : ""}</div>
      ${V.reel && !clips.length ? `<div class="muted s3-say">No scene of this video has a voice yet. Make its voices first.</div>` : ""}${!V.reel ? `<div class="muted s3-say">▶ then plays the voice along with the picture, and everything that waits for a word starts on it.</div>` : ""}</div>${words}`;
}
/** Use a scene of a video. The scene that shows this very picture is taken first. */
async function sc3UseVoice(D, reelId, clipId = "") {
  D.hush(); const r = reelId ? await call("GET", `reels/${reelId}`).catch(() => null) : null, uses = (c) => D.old && c.images?.place && picOf(r, c.images.place)?.image?.id === D.old.id, c = r && (r.clips.find((x) => x.id === clipId) || sc3Voiced(r).find(uses));
  D.voice = r ? { reel: r, clip: c?.id || "", ...(c ? sc3VoiceOf(r, c) : {}) } : null; D.said = D.voice?.said || []; D.marks = D.voice?.marks || null; D.quiet("cast"); D.redraw();
}
function sc3VoiceWire(D, root) {
  const V = D.voice, el = (s) => $(s, root); el(".s3-vreel").onchange = (e) => sc3UseVoice(D, e.target.value); if (el(".s3-vclip")) el(".s3-vclip").onchange = (e) => sc3UseVoice(D, V.reel.id, e.target.value);
  $$(".s3-w", root).forEach((b) => { b.onclick = () => { D.free = null; D.stop(); D.go(D.said[+b.dataset.w].start + 0.01); }; });
  if (el(".s3-fit")) el(".s3-fit").onclick = () => { const { scene, missing, lost } = sc3Fit(D.scene, D.stage, D.said, V.length, D.marks), was = D.length(); V.before ||= JSON.stringify(D.scene); D.scene = scene;
    V.says = `Fitted: it was ${was.toFixed(1)} s and now lasts ${V.length.toFixed(1)} s.${missing.length ? ` This voice never says ${esc(missing.map((w) => `“${w}”`).join(", "))}: what waited for it follows the step before.` : ""}${lost.length ? ` ${lost.length === 1 ? "A beat" : `${lost.length} beats`} these scenes don't have: what waited for ${lost.length === 1 ? "it" : "them"} follows the step before.` : ""}`; D.stop(); D.changed("cast"); D.redraw(); };
  if (el(".s3-unfit")) el(".s3-unfit").onclick = () => { D.scene = JSON.parse(V.before); delete V.before; V.says = ""; D.stop(); D.changed("cast"); D.redraw(); };
}
/** The voices along with ▶: start(t) from that moment, stop(). A voice's skip: seconds into it where it starts (the video's music, from where it is then). */
function sc3Speaker() {
  let on = [], waits = [];
  const stop = () => { waits.forEach(clearTimeout); on.forEach((a) => a.pause()); on = []; waits = []; };
  return { stop, start(voices, t) { stop(); for (const v of voices) { const a = new Audio(v.url), go = (from) => { a.currentTime = from + (v.skip || 0); a.play().catch(() => {}); }; on.push(a); if (v.at > t) waits.push(setTimeout(() => go(0), (v.at - t) * 1000)); else { a.preload = "auto"; go(t - v.at); } } } };
}
SC3_TABS.push({ id: "voice", icon: "mic", label: "Voice", at: 4, html: sc3VoiceHtml, wire: sc3VoiceWire });
