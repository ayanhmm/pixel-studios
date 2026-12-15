// (2026-12-11, owner) Lip sync: a talking character's mouth takes the shape of each sound. The studio works out each
// timed word's shapes (its "mouth": [{at, shape}], at in seconds from the word's start; the nine shapes of Rhubarb Lip
// Sync's scheme, A to H and X at rest). A drawn character shows them with its mouth's lip-sync layers (ps-mouth-a …
// ps-mouth-x); a shape not drawn is shown by the nearest one that is, and the old open and closed mouth stand in last.

const LIP_SHAPES = ["A", "B", "C", "D", "E", "F", "G", "H", "X"];
// each shape → the layers that can show it, best first ("rest": the mouth's rest layer, ps-mouth-closed or ps-mouth)
const LIP_STAND_IN = { A: ["a", "x", "rest"], B: ["b", "c", "open"], C: ["c", "b", "open"], D: ["d", "c", "open"], E: ["e", "c", "open"],
  F: ["f", "e", "c", "open"], G: ["g", "b", "a", "rest"], H: ["h", "c", "open"], X: ["x", "rest", "a"] };
const LIP_GAP = 0.12;   // a pause at least this long between words closes the mouth

/** (2026-12-15, owner) Who talks: only a character a scene names as the speaker (talks: true on its scene layer, else on its
 *  cast). A narration voice alone makes nobody talk, and one that isn't named never moves its mouth. */
const charTalks = (layerTalks, castTalks) => (layerTalks ?? castTalks) === true;

/** (2026-12-15, owner) When a word's mouth stops: at the last sound the studio heard in its audio ("mouth_len", seconds from
 *  the word's start), not at whisper's word end, which often runs on into the pause after it. No length: the word's end. */
const mouthEnd = (w) => Number.isFinite(w.mouth_len) ? Math.min(w.end, w.start + Math.max(0, w.mouth_len)) : w.end;

/** Does this drawing have lip-sync mouth layers? (any of ps-mouth-a … ps-mouth-h) */
const hasLipLayers = (parts = []) => "abcdefgh".split("").some((k) => parts.includes(`mouth-${k}`));

/** The mouth's shapes over the scene from its said words: [{t, shape}], X before, between (in pauses) and after them.
 *  Words without shapes (spread evenly, not timed) open and close; a mute piece (no words) does too. null: none has shapes.
 *  even: every word just opens and closes (lip sync off, or no timing, on a drawing with no mouth-open to flap). */
function lipCues(said, even = false) {
  const shaped = (w) => !even && Array.isArray(w.mouth) && w.mouth.length;
  if (!even && !said.some(shaped)) return null;
  const words = said.filter((w) => Number.isFinite(w.start) && Number.isFinite(w.end) && w.end > w.start).map((w) => ({ ...w, end: mouthEnd(w) })).filter((w) => w.end > w.start).sort((a, b) => a.start - b.start), out = [{ t: 0, shape: "X" }];
  words.forEach((w, k) => {
    const shapes = shaped(w) ? w.mouth.filter((m) => LIP_SHAPES.includes(m.shape)).map((m) => ({ t: w.start + (Number(m.at) || 0), shape: m.shape }))
      : Array.from({ length: Math.max(1, Math.round((w.end - w.start) / 0.12)) }, (_, n) => ({ t: w.start + n * 0.12, shape: n % 2 ? "B" : "C" }));
    shapes.filter((c) => c.t < w.end).forEach((c) => out.push(c));
    const next = words[k + 1];
    if (!next || next.start - w.end >= LIP_GAP) out.push({ t: w.end, shape: "X" });
  });
  // in time order; a later cue at the same moment wins; the same shape twice in a row is one
  const sorted = out.map((c, n) => ({ ...c, n })).sort((a, b) => a.t - b.t || a.n - b.n), tidy = [];
  sorted.forEach((c) => { if (tidy.length && Math.abs(tidy.at(-1).t - c.t) < 1e-4) tidy.pop(); if (!tidy.length || tidy.at(-1).shape !== c.shape) tidy.push({ t: c.t, shape: c.shape }); });
  return tidy;
}

/** Which drawn layer shows each shape in this drawing: {A: "mouth-a", …}; rest: the mouth's rest layer. */
function lipLayers(parts, rest) {
  const of = (k) => k === "rest" ? rest : k === "open" ? (parts.includes("mouth-open") ? "mouth-open" : null) : parts.includes(`mouth-${k}`) ? `mouth-${k}` : null;
  return Object.fromEntries(LIP_SHAPES.map((s) => [s, LIP_STAND_IN[s].map(of).find(Boolean) || rest || null]));
}

/** The CSS animations that show the shapes: {layer: animation}, every lip-sync layer (and the open and rest mouth)
 *  shown only while its shape is said, over the scene's D seconds. kf: where the @keyframes go; id: the scene's. */
function lipSyncAnims(cues, parts, rest, D, kf, id) {
  const pick = lipLayers(parts, rest), layers = [...new Set([...Object.values(pick), rest, "mouth-open", ..."abcdefghx".split("").map((k) => `mouth-${k}`)])].filter((l) => l && parts.includes(l));
  const pc = (t) => (Math.max(0, Math.min(D, t)) / D * 100).toFixed(3), out = {};
  layers.forEach((l, n) => {
    const frames = cues.map((c) => `${pc(c.t)}%{opacity:${pick[c.shape] === l ? 1 : 0}}`);
    frames.push(`100%{opacity:${pick[cues.at(-1).shape] === l ? 1 : 0}}`);
    if (!cues.length || cues[0].t > 0) frames.unshift("0%{opacity:0}");
    const nm = `${id}-ls${n}`;
    kf.push(`@keyframes ${nm}{${frames.join("")}}`);
    out[l] = `${nm} ${D.toFixed(3)}s step-end 0s 1 both`;
  });
  return out;
}
