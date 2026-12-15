// ---- Motion effects: shapes and curves (2026-12-12). Points are {x, y}. Used by the morph (shapes resampled to the
// same number of points) and the motion paths (a point and its heading at any place along a curve). Plain functions:
// the same input always gives the same output.

const mfxDist = (a, b) => Math.hypot(b.x - a.x, b.y - a.y);

// A smooth curve through the points (Catmull-Rom, centripetal), as many points along each stretch as asked.
function mfxSmooth(pts, per = 16, closed = false) {
  if (pts.length < 3 && !closed) return pts.slice();
  const P = (i) => closed ? pts[(i + pts.length) % pts.length] : pts[Math.max(0, Math.min(pts.length - 1, i))];
  const out = [], spans = closed ? pts.length : pts.length - 1;
  for (let i = 0; i < spans; i++) {
    const p0 = P(i - 1), p1 = P(i), p2 = P(i + 1), p3 = P(i + 2);
    const t01 = Math.sqrt(mfxDist(p0, p1)) || 1e-4, t12 = Math.sqrt(mfxDist(p1, p2)) || 1e-4, t23 = Math.sqrt(mfxDist(p2, p3)) || 1e-4;
    const m1 = { x: (p2.x - p1.x + t12 * ((p1.x - p0.x) / t01 - (p2.x - p0.x) / (t01 + t12))), y: (p2.y - p1.y + t12 * ((p1.y - p0.y) / t01 - (p2.y - p0.y) / (t01 + t12))) };
    const m2 = { x: (p2.x - p1.x + t12 * ((p3.x - p2.x) / t23 - (p3.x - p1.x) / (t12 + t23))), y: (p2.y - p1.y + t12 * ((p3.y - p2.y) / t23 - (p3.y - p1.y) / (t12 + t23))) };
    for (let k = 0; k < per; k++) {
      const t = k / per, t2 = t * t, t3 = t2 * t;
      const h00 = 2 * t3 - 3 * t2 + 1, h10 = t3 - 2 * t2 + t, h01 = -2 * t3 + 3 * t2, h11 = t3 - t2;
      out.push({ x: h00 * p1.x + h10 * m1.x + h01 * p2.x + h11 * m2.x, y: h00 * p1.y + h10 * m1.y + h01 * p2.y + h11 * m2.y });
    }
  }
  if (!closed) out.push({ ...pts[pts.length - 1] });
  return out;
}

// The length along a line of points at each point (and the whole).
function mfxLengths(pts, closed = false) {
  const acc = [0];
  for (let i = 1; i < pts.length; i++) acc.push(acc[i - 1] + mfxDist(pts[i - 1], pts[i]));
  const total = acc[acc.length - 1] + (closed && pts.length > 1 ? mfxDist(pts[pts.length - 1], pts[0]) : 0);
  return { acc, total };
}

// The point at a share (0–1) of the way along a line of points, and its heading (degrees, 0 = to the right, 90 = down,
// as the screen measures). sx, sy: how much one unit across and one unit down are on screen (for headings in % of a
// frame that isn't square).
function mfxAlong(pts, share, { closed = false, sx = 1, sy = 1 } = {}) {
  if (!pts.length) return { x: 0, y: 0, angle: 0 };
  if (pts.length === 1) return { ...pts[0], angle: 0 };
  const ring = closed ? [...pts, pts[0]] : pts, { acc, total } = mfxLengths(ring);
  const want = Math.max(0, Math.min(1, share)) * total;
  let i = 1;
  while (i < ring.length - 1 && acc[i] < want) i++;
  const a = ring[i - 1], b = ring[i], seg = acc[i] - acc[i - 1], k = seg > 0 ? (want - acc[i - 1]) / seg : 0;
  return { x: a.x + (b.x - a.x) * k, y: a.y + (b.y - a.y) * k, angle: Math.atan2((b.y - a.y) * sy, (b.x - a.x) * sx) * 180 / Math.PI };
}

// n points evenly spaced along a closed outline (a shape to morph), starting where it starts.
function mfxResample(pts, n, closed = true) {
  const out = [];
  for (let i = 0; i < n; i++) { const p = mfxAlong(pts, closed ? i / n : i / (n - 1), { closed }); out.push({ x: p.x, y: p.y }); }
  return out;
}

// Which way round a closed outline goes (positive: clockwise on screen).
const mfxArea = (pts) => pts.reduce((s, p, i) => { const q = pts[(i + 1) % pts.length]; return s + (p.x * q.y - q.x * p.y); }, 0) / 2;

// Two outlines of the same number of points lined up for a morph: b turned to go the same way round as a, and started
// at the point that keeps every point's journey shortest (so the shape melts across, never twists through itself).
function mfxAlign(a, b) {
  let c = mfxArea(a) * mfxArea(b) < 0 ? b.slice().reverse() : b.slice();
  const n = a.length;
  let best = 0, bestCost = Infinity;
  for (let s = 0; s < n; s++) {
    let cost = 0;
    for (let i = 0; i < n; i++) { const p = a[i], q = c[(i + s) % n]; cost += (p.x - q.x) ** 2 + (p.y - q.y) ** 2; }
    if (cost < bestCost - 1e-9) { bestCost = cost; best = s; }
  }
  return c.slice(best).concat(c.slice(0, best));
}

const mfxBlendPts = (a, b, k) => a.map((p, i) => ({ x: p.x + (b[i].x - p.x) * k, y: p.y + (b[i].y - p.y) * k }));
// An SVG path for points (closed: back to the start).
const mfxPathD = (pts, closed = true, d = 2) => pts.length ? `M${pts.map((p) => `${mfxNum(p.x, d)} ${mfxNum(p.y, d)}`).join("L")}${closed ? "Z" : ""}` : "";

// Headings (degrees) as one continuous turn: each differs from the one before by at most 180, so a heading that goes
// from 178 to -176 turns on by 6 degrees (to 184) instead of spinning 354 the other way round.
function mfxUnwrap(angles) {
  const out = [];
  for (const a of angles) out.push(out.length ? out[out.length - 1] + ((((a - out[out.length - 1]) % 360) + 540) % 360 - 180) : a);
  return out;
}
// A heading as a tilt that is never upside down and never flips over: it leans with the way it goes, up to 60 degrees,
// and straightens up as the way turns to straight up or down (where "never upside down" would otherwise flip it from
// +90 to -90 at once). The same heading always gives the same tilt, and a heading that changes a little changes it a
// little.
function mfxUpright(angle) {
  const a = ((((angle % 360) + 540) % 360) - 180), t = Math.abs(a) > 90 ? a - Math.sign(a) * 180 : a;
  return Math.abs(t) <= 60 ? t : Math.sign(t) * 2 * (90 - Math.abs(t));
}
