// ---- Audio bridge: the beat tool's changes, each a plain function of the beats ([{t: seconds, s: strong}], in order).
// None of them touches the screen, so the strip under the timeline and the Edit tab change beats the same way.
const AB_CLOSEST = 0.1;   // two beats at least this far apart (the server keeps the same rule)
const abSorted = (beats) => beats.slice().sort((a, b) => a.t - b.t);
const abRound = (t) => Math.round(t * 1000) / 1000;
// A new beat at t, unless one is too close; its index, or -1.
function abAdd(beats, t, dur) {
  t = abRound(Math.max(0, Math.min(dur, t)));
  if (beats.some((b) => Math.abs(b.t - t) < AB_CLOSEST)) return -1;
  beats.push({ t, s: false });
  beats.sort((a, b) => a.t - b.t);
  return beats.findIndex((b) => b.t === t);
}
// Moves beat i to t, kept between its neighbours.
function abMove(beats, i, t, dur) {
  const lo = i > 0 ? beats[i - 1].t + AB_CLOSEST : 0, hi = i < beats.length - 1 ? beats[i + 1].t - AB_CLOSEST : dur;
  beats[i].t = abRound(Math.max(lo, Math.min(hi, t)));
}
// A beat between every two (and after the last, where the song goes on): twice as fast.
function abDouble(beats, dur) {
  const out = [];
  beats.forEach((b, i) => {
    out.push({ ...b });
    const next = beats[i + 1]?.t ?? (i > 0 ? b.t + (b.t - beats[i - 1].t) : null);
    const half = next == null ? null : abRound((b.t + next) / 2);
    if (half != null && half <= dur && half - b.t >= AB_CLOSEST) out.push({ t: half, s: false });
  });
  return out;
}
// Every other beat, keeping the strong ones' side: half as fast.
function abHalve(beats) {
  const first = Math.max(0, beats.findIndex((b) => b.s));
  return beats.filter((_, i) => (i - first) % 2 === 0).map((b) => ({ ...b }));
}
// All the beats moved by d seconds; any pushed off either end of the song go.
const abShift = (beats, d, dur) => beats.map((b) => ({ ...b, t: abRound(b.t + d) })).filter((b) => b.t >= 0 && b.t <= dur);
// Strong beats every bar, counting from beat i (the first of a bar).
const abBarFrom = (beats, i, bar) => beats.map((b, k) => ({ ...b, s: (k - i) % bar === 0 }));
// The beat from taps (at least four, in seconds): a steady grid through the whole song at the taps' pace, the first tap
// starting a bar. Null when the taps are too few or too uneven to say.
function abFromTaps(taps, dur, bar) {
  if (taps.length < 4) return null;
  const gaps = taps.slice(1).map((t, i) => t - taps[i]).sort((a, b) => a - b), gap = gaps[Math.floor(gaps.length / 2)];
  if (!(gap >= 0.2 && gap <= 3) || gaps[0] < gap * 0.6 || gaps.at(-1) > gap * 1.4) return null;
  const k = taps.map((t) => Math.round((t - taps[0]) / gap)), step = k.at(-1) ? (taps.at(-1) - taps[0]) / k.at(-1) : gap;
  const anchor = taps.reduce((a, t, i) => a + (t - k[i] * step), 0) / taps.length, start = ((anchor % step) + step) % step;
  const beats = [];
  for (let t = start, n = 0; t <= dur && beats.length < 6000; t = start + ++n * step) beats.push({ t: abRound(t), s: false });
  const first = beats.reduce((best, b, i) => (Math.abs(b.t - anchor) < Math.abs(beats[best].t - anchor) ? i : best), 0);
  return abBarFrom(beats, first, bar);
}
// From the kept form ({beats, strong}) to the tool's, and back.
const abFromKept = (k) => (k?.beats || []).map((t) => ({ t, s: (k.strong || []).includes(t) }));
const abToKept = (beats, bar) => ({ beats: beats.map((b) => b.t), strong: beats.filter((b) => b.s).map((b) => b.t), bar, tempo: abTempo(beats.map((b) => b.t)) || undefined });
