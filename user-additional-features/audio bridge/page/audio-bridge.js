// ---- Audio bridge (2026-12-30, owner): a song's beats, found once and kept per sound, checked and changed by ear in the
// beat tool, and used to cut a video's scenes. This file: what the add-on offers the studio, and the calls the other files share.
const AB = { peaks: {} };   // the wave of each sound, once fetched
const AB_BARS = [3, 4, 6, 7, 8];
const abHasBeats = (id) => (S.config?.audio_bridge_beats || []).includes(id);
const abBeats = (id) => sendToStudio("GET", `audio-bridge/beats/${encodeURIComponent(id)}`).then((b) => (b?.none ? null : b));
const abJob = () => sendToStudio("GET", "audio-bridge/job");
async function abPeaks(id) {
  if (!AB.peaks[id]) AB.peaks[id] = sendToStudio("GET", `audio-bridge/peaks/${encodeURIComponent(id)}`).catch((e) => { delete AB.peaks[id]; throw e; });
  return AB.peaks[id];
}
// Finds a song's beats: starts the job (or lays them out at once from a rhythm the sound already has), then asks how it's
// going every half second, telling progress(0 to 1). Resolves to the kept beats, null for "No steady beat found", or
// throws; cancelled resolves to "cancelled".
// resume: one already under way for this song (the Edit pop-up was opened again while it listens).
async function abFind(id, bar, progress = () => {}, resume = false) {
  let j = resume ? await abJob() : await call("POST", "audio-bridge/find", { audio: id, bar });
  while (j.state === "working") {
    progress(j.progress || 0);
    await new Promise((r) => setTimeout(r, 500));
    j = await abJob();
    if (j.audio !== id) throw new Error("Another song's beats are being found");
  }
  if (j.state === "cancelled") return "cancelled";
  if (j.state === "failed") throw new Error(j.error || "Couldn't listen to this sound");
  await refresh(true);   // the Library card now says "beats found"
  return j.beats || null;
}
const abCancel = () => sendToStudio("POST", "audio-bridge/cancel");
// Keeps beats changed by hand, as one step ↶ can take back (to the beats before, or none).
function abKeep(audio, beats, before) {
  const body = (b) => (b ? { beats: b.beats, strong: b.strong, bar: b.bar, tempo: b.tempo } : { beats: null });
  return editStep(`Changed the beats of “${short(audio.name, 40)}”`, `audio-bridge/beats/${encodeURIComponent(audio.id)}`, body(beats), body(before), pagePath(), false);
}
// The tempo of some beats (the middle gap), as the server works it out.
function abTempo(beats) {
  if (beats.length < 2) return 0;
  const gaps = beats.slice(1).map((b, i) => b - beats[i]).sort((a, b) => a - b);
  return Math.max(20, Math.min(300, Math.round(6000 / gaps[Math.floor(gaps.length / 2)]) / 100));
}
ADDONS["audio-bridge"] = {
  editTabs: (kind, x) => abEditTabs(kind, x),
  cardNote: (kind, x) => (kind === "audio" && abHasBeats(x.id) ? "beats found" : ""),
  beatTool: (host, o) => abBeatTool(host, o),
  desk: (id) => abDesk(id), cutDesk: () => abCutDesk(),   // Workshop → Music studio → Audio bridge
  beats: abBeats, find: abFind, cancel: abCancel, keep: abKeep,
};
// Its part of the Clips editor's Video music card (strip.js; loaded after this file).
ADDONS["audio-bridge"].timelineSection = { title: "Change scenes on the beat", hint: "Audio bridge",
  label: (r) => { absWatch(r); return !r.audio_bridge ? "Off" : r.audio_bridge.audio === videoMusic(r)?.id ? "On" : "Fits an older song"; },
  draw: (host, { reel }) => { host.closest("details")?.addEventListener("toggle", (e) => { if (!e.target.open) absStop(); }); absShow(host, reel.id); } };   // (closed, it stops playing)
