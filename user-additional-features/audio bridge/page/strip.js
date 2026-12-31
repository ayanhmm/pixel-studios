// ---- Audio bridge: its part of the Clips editor's Video music card (drawn again 2026-12-31, owner: "very bad ui … very hard to
// understand what half the things are"). One rule runs through it: nothing about the video changes until Apply (or a scene's
// end is dragged), and what would change is shown and can be played first. This file: what is chosen, reading the video, and
// each change as one step ↶ takes back. The other parts: strip-view.js (the layout), strip-draw.js (the picture),
// strip-drag.js (mouse and keys), strip-play.js (hearing it), strip-pace.js (how often scenes change), strip-problems.js.
// The song and its part are the video's own music (videos/video-music.js), chosen above it in the same card.
// What it saves is ordinary, so a studio without the add-on plays and builds the video the same.
const ABS_HELP = "Makes the scenes of this video change in time with its music. Let the studio find the beats of the song, pick how often the scenes should change, press Play to hear it, then Apply. Each scene then ends on a beat. A scene is never made shorter than its voice. Undo (⌘Z) takes back each change.";
const ABS = { sig: {}, wait: {}, ui: {}, tall: {} };   // per video: the scenes last seen (for the moments), what is chosen, and the section's height
const absUrl = (rid, what = "") => `audio-bridge/videos/${encodeURIComponent(rid)}${what ? `/${what}` : ""}`;
const absName = (n) => esc(short(n || "this scene", 40));
const absReel = (rid) => reelFull(rid) || reelOf(rid);   // the whole video (the light list has no files or voices)
const absSecs = (n) => `${(Math.round(n * 10) / 10).toFixed(1)} s`;
const absMany = (n, one, many = `${one}s`) => `${n} ${n === 1 ? one : many}`;
// What is chosen for a video and not saved: the pace, scenes left alone, and how the picture is seen. The song and its part are the
// video's music; another song or part starts the choices again.
function absUi(rid, s, m) {
  const D = ABS.ui[rid] ||= { audio: "", from: 0, to: 0, pace: "", shortest: 1.5, keep: new Set(), snap: s?.snap || "all",
    view: null, sel: -1, at: 0, open: new Set(), voices: true, click: false, before: false, quiet: false };
  if (D.audio !== (m?.id || "")) Object.assign(D, { pace: "", view: null, sel: -1, at: 0, before: false, quiet: false });
  else if (D.from !== (m?.from || 0) || D.to !== (m?.to || 0)) Object.assign(D, { pace: "", at: 0, before: false, quiet: false });
  return Object.assign(D, { audio: m?.id || "", from: m?.from || 0, to: m?.to || 0 });
}
const absSetting = (D) => ({ audio: D.audio, from: D.from, to: D.to, bar: D.bar || 4, snap: D.pace === "strong" ? "strong" : D.pace ? "all" : D.snap });
// The moments follow the scenes: after a reorder or a length change elsewhere, the scenes' beat marks are written again
// from where each scene now starts (a moment later, so many changes make one).
function absWatch(r) {
  if (!r?.audio_bridge || !r.clips) return;
  const sig = r.clips.filter((c) => !c.edit?.skip).map((c) => `${c.id}:${sceneSecs(c)}`).join("|");
  if (ABS.sig[r.id] === sig) return;
  ABS.sig[r.id] = sig;
  clearTimeout(ABS.wait[r.id]);
  ABS.wait[r.id] = setTimeout(() => sendToStudio("POST", absUrl(r.id, "marks")).then((o) => o?.changed && refresh(true)).catch(() => {}), 800);
}
// One change to the video, as one step ↶ takes back: the server answers what was there before, and Undo puts that back.
async function absChange(label, rid, what, body) {
  let before = null;
  return act(label, async () => { const o = await call("POST", absUrl(rid, what), body); before = o.before; return o; },
    async () => { if (before) await call("POST", absUrl(rid, "restore"), { before }); });
}
async function absShow(host, rid) {
  absStop();
  if (ABS.tall[rid]) host.style.minHeight = `${ABS.tall[rid]}px`;   // the page keeps its place while the section is read again
  if (!host.firstChild) host.innerHTML = `<p class="muted">Loading…</p>`;
  const st = await sendToStudio("GET", absUrl(rid)).catch(() => null);
  if (!st) { host.innerHTML = `<div class="err">Couldn't read this video's scenes.</div>`; return; }
  const D = absUi(rid, st.audio_bridge, videoMusic(absReel(rid))), song = D.audio ? audioOf(D.audio) : null;
  if (!song) absNoSong(host, rid, st, D);
  else {
    const kept = await abBeats(song.id).catch(() => null);
    if (kept) { D.bar = kept.bar; await absBoard(host, rid, st, D, song, kept); } else absFindFirst(host, rid, st, D, song);
  }
  host.style.minHeight = "";
  ABS.tall[rid] = host.offsetHeight;
}
// Saves what the picture shows: the lengths, the song and its part. Asks first when the video has other music.
async function absApply(P, lengths, label) {
  const now = await sendToStudio("GET", absUrl(P.rid)).catch(() => P.st), others = now.audio_bridge?.audio === P.D.audio ? [] : absOtherMusic(P);
  if (others.length) {
    const a = await askLimit({ title: "Take the other music out?", text: `The video also has other music: ${others.join(", ")}. Two songs at once would hide the beat, so only this song stays. Undo (⌘Z) puts it back.`, choices: [{ value: "no", label: "Cancel" }, { value: "yes", label: "Only this song", primary: true }] });
    if (a !== "yes") return;
  }
  const was = { pace: P.D.pace, keep: P.D.keep, snap: P.D.snap }, body = { ...absSetting(P.D), lengths: absLengths(P, lengths), replace: true };
  P.D.snap = body.snap; P.D.pace = ""; P.D.before = false;   // drawn again as saved
  try { await absChange(label, P.rid, "cut", body); } catch { Object.assign(P.D, was); }
}
// The music heard besides this song: the video's own tracks, or its project's.
function absOtherMusic(P) {
  const r = absReel(P.rid);
  return ((r?.audio || r?.audio_effective)?.tracks || []).filter((t) => t.id !== P.D.audio && !t.voice && !t.sfx && !["effect", "voice"].includes(audioOf(t.id)?.kind)).map((t) => `“${audioOf(t.id)?.name || "a sound that's gone"}”`);
}
const absLengths = (P, lengths) => Object.fromEntries(P.scenes.map((x, i) => [x.id, Math.round(lengths[i] * 10000) / 10000]));
// Turning it off: the cuts can stay, or the scenes can have their lengths from before.
async function absOff(P) {
  const a = await askLimit({ title: "Stop following the beat?", text: `The song stays as the video's music. ${P.st.audio_bridge?.was ? "The scenes can keep their new lengths, or go back to the lengths they had before." : "The scenes can keep these lengths, or each be as long as its voice again (this video was cut before the studio remembered the earlier lengths)."}`,
    choices: [{ value: "no", label: "Cancel" }, { value: "back", label: P.st.audio_bridge?.was ? "Put the old lengths back" : "As long as the voices" }, { value: "keep", label: "Keep these lengths", primary: true }] });
  if (a === "no") return;
  const ui = ABS.ui[P.rid];
  delete ABS.ui[P.rid];
  try { await absChange("Turned the Audio bridge off for this video", P.rid, "off", { put_back: a === "back" }); } catch { ABS.ui[P.rid] = ui; }
}
PAGE_LEFT.add(() => absStop());
