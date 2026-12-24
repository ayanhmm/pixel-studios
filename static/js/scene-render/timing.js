// ---- A cast member timed on a moment of the scene (2026-12-24, asked for by the sessions that made the Karna and
// Shravan videos: "on a word", not seconds counted by hand, which go wrong when the voice is made again). A character's
// or thing's enter, exit and path may say {when, offset?}: a moment like a sound's (word:4, action:characters.0.0,
// pathend:things.1…) plus seconds. And part_times [{part, show, when, offset?}]: a part of its picture (a held bow, worn
// armour) that goes, or comes, at a moment, so it can be dropped, taken off or handed to someone else.
const castMembers = (settings) => [...(settings.cast?.characters || []), ...(settings.cast?.things?.items || [])].filter(Boolean);
const castHasMoments = (settings) => castMembers(settings).some((o) => o.enter?.when || o.exit?.when || o.path?.when || (o.part_times || []).length);

// The member with its moments turned into the seconds the drawing uses (delay, exit.at, path.start), and enterAt: when
// it comes in, or null (its delay as before). A moment that isn't there leaves it as it was without one.
function castTimed(ctx, o) {
  const at = (x) => x?.when ? ctx.at(x.when, x.offset) : null, en = at(o.enter), ex = at(o.exit), pa = at(o.path);
  if (en == null && ex == null && pa == null) return { o, enterAt: null };
  const c = { ...o };
  if (en != null) c.enter = { ...o.enter, ...(o.enter.style === "none" ? { style: "appear", duration: 0.05 } : {}) };   // "already there" at a moment: it isn't there before it
  if (ex != null) c.exit = { ...o.exit, at: ctx.D - ex - (Number(o.exit.duration) || 0.6) };
  if (pa != null) c.path = { ...o.path, start: pa };
  return { o: c, enterAt: en };
}

// Its parts that go or come at a moment: [[part, animation]]. Hidden with visibility, so a movement of the same part
// (which may fade it) still plays.
function partTimes(ctx, o, name) {
  const by = {}, pct = (t) => (Math.max(0, Math.min(ctx.D, t)) / ctx.D * 100).toFixed(2);
  (o?.part_times || []).forEach((x) => { const t = ctx.at(x.when, x.offset); if (t != null && x.part) (by[x.part] ||= []).push({ t, show: !!x.show }); });
  return Object.entries(by).map(([part, list], k) => {
    list.sort((a, b) => a.t - b.t);
    const pts = [{ t: 0, show: !list[0].show }, ...list, { t: ctx.D, show: list.at(-1).show }];
    return [part, ctx.A(`pt${name}p${k}`, pts.map((p) => `${pct(p.t)}%{visibility:${p.show ? "visible" : "hidden"};animation-timing-function:step-end}`).join(""), ctx.D, 0, { easing: "step-end" })];
  });
}
