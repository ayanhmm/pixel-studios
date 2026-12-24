// 🎞 Film editor: an add-on of Pixel Studios (2026-12-08, asked by the owner). Loaded by the studio's page after its own scripts when
// this folder is in Pixel Studios/user-additional-features/ (it uses the page's helpers: call, $, esc, toast, showError…).
// On its own (start.sh) it's the same page, showing only /addon/film-editor: projects of any files from the Mac.
// Post production for a studio video: its Final video → 🎞 Post production. A timeline like most video editors: the
// preview at the top, the video's settings on the left, the selected piece's settings on the right, and the tracks below
// (video tracks above, sound tracks under them). Every piece can be trimmed (drag its edges), split (S), moved (drag; a
// voice can run on past its scene's cut into the next), faded (drag the dots at its top corners), sped up or slowed down,
// and turned up or down; a scene's own sound can be detached to move or trim it on its own (J and L cuts). The owner's
// choices: edits are a separate edit list (the scenes never change), exporting makes the edited video the Final video
// (the compiled one is kept), and on its own it edits any files. The server exports with ffmpeg (server/).
const FE = { ctx: null, doc: null, scenes: {}, urls: {}, catalog: {}, space: "", notes: [], post: null, compiled: null, saved: false,
  hist: [], fut: [], sel: new Set(), t: 0, playing: false, zoom: 60, snap: true, saveT: 0, saving: false, dirty: false, root: null,
  els: new Map(), raf: 0, clip: null, binTab: "scenes", busy: "", busyNow: "", menu: null, addBox: null };
const FE_FPS = 30, FE_FRAME = 1 / 30;
const FE_TRACK_H = { video: 58, audio: 46 };
// (2026-12-08, the owner's track functions) a track's height (size small | big) and colour label
const FE_TRACK_SIZES = { video: { small: 36, big: 96 }, audio: { small: 30, big: 80 } };
const feTrackH = (t) => FE_TRACK_SIZES[t.kind][t.size] || FE_TRACK_H[t.kind];
const FE_COLORS = { red: "#e0524f", orange: "#e8913a", yellow: "#e6c84a", green: "#4fb86a", teal: "#3fb3ad", blue: "#4f86e0", purple: "#9a6ae0", pink: "#e06aa8" };
const feRound = (x) => Math.round(x * 1000) / 1000;
// minutes:seconds.hundredths
const feTime = (t) => { const cs = Math.round(Math.max(0, t) * 100), m = Math.floor(cs / 6000), s = Math.floor(cs / 100) % 60; return `${m}:${String(s).padStart(2, "0")}.${String(cs % 100).padStart(2, "0")}`; };
const feUrl = (u) => !u ? "" : "/" + String(u).replace(/^\//, "").split("/").map(encodeURIComponent).join("/");
const feId = () => "it-" + Math.random().toString(16).slice(2, 10);
const feTrack = (id) => FE.doc.tracks.find((t) => t.id === id);
const feItem = (id) => FE.doc.items.find((x) => x.id === id);
const feEnd = (x) => x.at + x.len;
const feTotal = () => Math.max(0, ...FE.doc.items.filter((x) => !x.missing).map(feEnd));
const feSpeed = (x) => (x.speed >= 0.25 && x.speed <= 4 ? x.speed : 1);

// ---- what a piece is made of
// What its source is: "picture" (video tracks only), "sound" (sound tracks only) or "video" (either; on a sound track, its sound)
function feWhat(src) {
  if (src.scene || src.video) return "video";
  if (src.audio) return "sound";
  if (src.image || src.frame) return "picture";
  const m = FE.doc.media.find((x) => x.id === src.media);
  return m?.kind === "audio" ? "sound" : m?.kind === "image" ? "picture" : "video";
}
function feSrcInfo(src) {   // {url, len (its whole length; Infinity for a picture), sound, name}
  if (src.scene) { const s = FE.scenes[src.scene]; return { url: feUrl(s?.url), len: s?.len || 0, sound: !!s?.sound, name: s?.name || "Scene" }; }
  if (src.audio) { const a = (typeof audioOf === "function" && audioOf(src.audio)) || FE.catalog["audio:" + src.audio]; return { url: feUrl(a?.url || (a?.file && "user-data/" + a.file)), len: a?.duration || 0, sound: true, name: a?.name || "Sound" }; }
  if (src.image) { const a = (typeof mediaOf === "function" && mediaOf("images", src.image)) || FE.catalog["image:" + src.image]; return { url: feUrl(a?.url || (a?.file && "user-data/" + a.file)), len: Infinity, sound: false, name: a?.name || "Picture" }; }
  if (src.video) { const a = (typeof mediaOf === "function" && mediaOf("videos", src.video)) || FE.catalog["video:" + src.video]; return { url: feUrl(a?.url || (a?.file && "user-data/" + a.file)), len: a?.duration || 0, sound: true, name: a?.name || "Video" }; }
  if (src.frame) return { url: feUrl(`user-data/film-editor/${FE.space}/frames/${src.frame}`), len: Infinity, sound: false, name: "Still" };
  const m = FE.doc.media.find((x) => x.id === src.media);
  return { url: feUrl(FE.urls[src.media]), len: m?.kind === "image" ? Infinity : m?.duration || 0, sound: !!m?.sound, name: m?.name || "File" };
}
const feFits = (src, track) => { const w = feWhat(src); return w === "video" || (w === "picture") === (track.kind === "video"); };

