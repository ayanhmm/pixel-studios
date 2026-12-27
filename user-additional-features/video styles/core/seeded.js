// ---- Video styles: drawing from a fixed seed (2026-12-27). A style's grain, flicker and wobble must look the same in
// the preview and in the made video, and any moment must be drawable first. So nothing here uses chance (the page's
// random numbers) or the clock: every "random" number comes from a seed (the video's and the scene's ids and the
// style's Variation setting) and the number of the frame, and every movement is written into @keyframes that the
// scene's time plays.

// A whole number from any text (FNV-1a, 32 bits).
function vstHash(text) {
  let h = 0x811c9dc5;
  for (const ch of String(text)) { h ^= ch.codePointAt(0); h = Math.imul(h, 0x01000193) >>> 0; }
  return h >>> 0;
}
// Numbers from 0 to 1, always the same ones for one seed (mulberry32).
function vstNumbers(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
const vstRound = (x, d = 3) => Number(Number(x).toFixed(d));
// An @keyframes body that holds a different value on each of n frames and then starts again: one keyframe per frame,
// each held (steps(1, jump-end)) so nothing slides between them. value(i, next) → frame i's declarations, where next()
// gives the seed's numbers in turn. Played over n / fps seconds, looped.
function vstFrameLoop(seed, n, value) {
  const next = vstNumbers(seed), out = [];
  let first = "";
  for (let i = 0; i < n; i++) {
    const v = value(i, next);
    if (!i) first = v;
    out.push(`${vstRound(i / n * 100, 4)}%{${v};animation-timing-function:steps(1, jump-end)}`);
  }
  out.push(`100%{${first}}`);   // (the loop ends where it starts)
  return out.join("");
}
// Pictures for a background, as data addresses: SVG noise (feTurbulence with its own seed), so nothing is downloaded.
const vstSvgUrl = (svg) => `url("data:image/svg+xml,${encodeURIComponent(svg)}")`;
// Film grain: fine specks, dark or light; strength 0 to 1.
function vstGrainImage(seed, tone = "dark", strength = 0.5) {
  const c = tone === "light" ? 1 : 0, a = vstRound(Math.max(0, Math.min(1, strength)), 2);
  return vstSvgUrl(`<svg xmlns='http://www.w3.org/2000/svg' width='240' height='240'><filter id='g'><feTurbulence type='fractalNoise' baseFrequency='.85' numOctaves='2' seed='${seed % 1000}' stitchTiles='stitch'/><feColorMatrix values='0 0 0 0 ${c} 0 0 0 0 ${c} 0 0 0 0 ${c} 0 0 0 ${vstRound(a * 2.4, 2)} -${vstRound(a * 0.9, 2)}'/></filter><rect width='240' height='240' filter='url(#g)'/></svg>`);
}
// Paper: soft fibres and blotches in a warm grey, laid over a scene with mix-blend-mode: multiply; strength 0 to 1.
function vstPaperImage(seed, strength = 0.5) {
  const a = vstRound(Math.max(0, Math.min(1, strength)), 2);
  return vstSvgUrl(`<svg xmlns='http://www.w3.org/2000/svg' width='420' height='420'><filter id='p'><feTurbulence type='fractalNoise' baseFrequency='.03 .5' numOctaves='3' seed='${seed % 1000}' stitchTiles='stitch'/><feColorMatrix values='0 0 0 0 .52 0 0 0 0 .45 0 0 0 0 .35 0 0 0 ${vstRound(a * 1.1, 2)} -${vstRound(a * 0.3, 2)}'/></filter><rect width='420' height='420' filter='url(#p)'/></svg>`);
}
