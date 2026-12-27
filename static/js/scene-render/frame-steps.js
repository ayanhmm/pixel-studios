// ------------------------------------------------------------ Movement in whole frames (2026-12-27, the owner: video styles)
// A scene's movements are CSS animations, smooth at any frame rate. A look such as a silent film or stop motion wants
// them to jump from picture to picture, 10 or 15 times a second, the same in the preview and the made video. This
// turns one animation into that: its start, length and keyframes are put on the frame grid (1/fps s), and each step
// between two keyframes is held for whole frames (steps(n, jump-end)), so every member moves on the same beats.
// Pure text in, text out: no clock, no Math.random, so frame N looks the same whichever frame is drawn first.
// Without a frame rate (fps 0, the usual case) nothing here runs and a scene is drawn as before.
// The easing between two keyframes becomes even steps (the place at each frame follows a straight line between them):
// close to the eased path for short steps, and the held, jumpy feel is the point of these looks.
const FRAME_RATES = [10, 15];   // pictures a second that divide 30 evenly (a made video has 30)

// "0%{a}50%,to{b}" → [{p: 0, body: "a"}, {p: 50, body: "b"}, {p: 100, body: "b"}], in the order written
function keyframeList(frames) {
  const out = [];
  for (const m of String(frames || "").matchAll(/([^{}]+)\{([^{}]*)\}/g)) {
    for (const sel of m[1].split(",")) {
      const s = sel.trim().toLowerCase(), p = s === "from" ? 0 : s === "to" ? 100 : /^-?\d+(\.\d+)?%$/.test(s) ? Number(s.slice(0, -1)) : NaN;
      if (Number.isFinite(p)) out.push({ p: Math.max(0, Math.min(100, p)), body: m[2] });
    }
  }
  return out;
}
// One animation in whole frames: {frames, dur, delay, easing}. dur and delay in seconds; neg: a negative delay is kept
// (an animation already under way when the scene starts).
function frameSteps({ frames, dur, delay = 0, fps, neg = false }) {
  const g = 1 / fps, snap = (x) => Math.round(x / g) * g;
  const d = Math.max(g, snap(Math.max(0.01, dur))), n = Math.max(1, Math.round(d / g));
  const dl = neg ? snap(delay) : Math.max(0, snap(delay));
  const list = keyframeList(frames);
  if (!list.length) return { frames, dur: d, delay: dl, easing: `steps(${n}, jump-end)` };
  // each keyframe on a frame (later ones at the same frame add to and win over earlier ones, as CSS does)
  const at = new Map();
  for (const k of list) {
    const f = Math.round(k.p / 100 * n), clean = k.body.replace(/animation-timing-function\s*:[^;}]*;?/gi, "").trim();
    at.set(f, (at.has(f) ? at.get(f) + ";" : "") + clean);
  }
  const fs = [...at.keys()].sort((a, b) => a - b);
  const pct = (f) => `${Number((f / n * 100).toFixed(4))}%`;
  const body = fs.map((f, i) => {
    const next = i + 1 < fs.length ? fs[i + 1] : n, k = Math.max(1, next - f);
    const decl = at.get(f).replace(/;+/g, ";").replace(/^;|;$/g, "");
    return `${pct(f)}{${decl}${decl ? ";" : ""}animation-timing-function:steps(${k}, jump-end)}`;
  }).join("");
  // before the first keyframe (when it isn't at 0%), CSS uses the animation's own timing: as many steps as frames there
  return { frames: body, dur: d, delay: dl, easing: `steps(${Math.max(1, fs[0])}, jump-end)` };
}
