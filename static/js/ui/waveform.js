// ------------------------------------------------------------ A sound's waveform (2026-12-31: moved here from the voice studio, so that
// the Catalog's voice samples and the voice studio draw the same one)
const SOUND_PEAKS = {};   // url → its bars (0–1), or a promise of them
let SOUND_READER = null;
async function soundPeaks(url, n = 240) {
  if (SOUND_PEAKS[url]) return SOUND_PEAKS[url];
  SOUND_PEAKS[url] = (async () => {
    const buf = await fetch(url).then((r) => r.arrayBuffer());
    SOUND_READER ||= new (window.AudioContext || window.webkitAudioContext)();
    const au = await SOUND_READER.decodeAudioData(buf), ch = au.getChannelData(0), step = Math.max(1, Math.floor(ch.length / n)), out = [];
    for (let i = 0; i < n; i++) { let m = 0; for (let j = i * step, e = Math.min(ch.length, j + step); j < e; j += 4) m = Math.max(m, Math.abs(ch[j])); out.push(m); }
    const top = Math.max(0.05, ...out);
    return (SOUND_PEAKS[url] = out.map((x) => x / top));
  })().catch(() => (SOUND_PEAKS[url] = []));
  return SOUND_PEAKS[url];
}
// from–to: the part that is kept, bright; at: where it is playing; cut: a marked place. All from 0 to 1.
function drawWave(cv, peaks, from = 0, to = 1, at = -1, cut = -1) {
  cv.redrawColours = () => drawWave(cv, peaks, from, to, at, cut);   // (2026-12-30) drawn again when the studio's colours change
  const dpr = window.devicePixelRatio || 1, w = cv.clientWidth || 400, h = cv.clientHeight || 48;
  cv.width = w * dpr; cv.height = h * dpr;
  const g = cv.getContext("2d"); g.scale(dpr, dpr); g.clearRect(0, 0, w, h);
  const css = getComputedStyle(document.documentElement), on = css.getPropertyValue("--accent").trim() || "#6aa8ff", off = css.getPropertyValue("--muted").trim() || "#888";
  const bw = w / Math.max(1, peaks.length);
  peaks.forEach((p, i) => { const x = i * bw, f = (i + 0.5) / peaks.length, bh = Math.max(1.5, p * (h - 6));
    g.fillStyle = f >= from && f <= to ? on : off; g.globalAlpha = f >= from && f <= to ? 0.95 : 0.3; g.fillRect(x + 0.5, (h - bh) / 2, Math.max(1, bw - 1), bh); });
  g.globalAlpha = 1;
  if (cut >= 0) { g.fillStyle = css.getPropertyValue("--warn").trim() || "#e8a33d"; g.fillRect(cut * w - 1, 0, 2, h); g.beginPath(); g.moveTo(cut * w - 5, 0); g.lineTo(cut * w + 5, 0); g.lineTo(cut * w, 6); g.fill(); }
  if (at >= 0) { g.fillStyle = css.getPropertyValue("--text").trim() || "#fff"; g.fillRect(at * w, 0, 1.5, h); }
}
