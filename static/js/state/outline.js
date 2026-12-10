// ---- full copies, fetched when needed and let go of when not used for a while (newest last)
const REELS_FULL = new Map(), IDEAS_FULL = new Map(), loading = new Set();
const KEEP_FULL = 12;
function keep(map, id, v) {
  map.delete(id); map.set(id, v);
  for (const k of [...map.keys()]) if (map.size > KEEP_FULL && k !== view.reelId) map.delete(k);
}
// A video's full copy, or null (then it's fetched and the page redrawn when it arrives).
// (code review 2026-12-08 #37) A copy that couldn't be fetched isn't asked for again for a few seconds (the redraw
// after a failure asked again at once, for ever); the page says so with ⟳ Retry.
const FULL_FAILED = new Map();   // kind + id → {at, why}
const fullFailedNow = (kind, id) => { const f = FULL_FAILED.get(kind + id); return !!f && Date.now() - f.at < 8000; };
function reelFull(id, fetchIt = true) {
  const r = REELS_FULL.get(id);
  if (r) { keep(REELS_FULL, id, r); return r; }
  if (fetchIt && !fullFailedNow("reels", id)) loadFull("reels", id, REELS_FULL);
  return null;
}
function ideaFull(id, fetchIt = true) {
  const i = IDEAS_FULL.get(id);
  if (i) return i;
  if (fetchIt && !fullFailedNow("ideas", id)) loadFull("ideas", id, IDEAS_FULL);
  return null;
}
async function loadFull(kind, id, map) {
  if (loading.has(kind + id)) return;
  loading.add(kind + id);
  let why = "";
  try {
    const r = await fetch(`/api/${kind}/${encodeURIComponent(id)}`);
    if (r.ok) keep(map, id, await r.json());
    else why = r.status === 404 ? "it isn't there any more" : `the studio answered ${r.status}`;
  } catch { why = "the studio didn't answer"; }
  if (why) FULL_FAILED.set(kind + id, { at: Date.now(), why }); else FULL_FAILED.delete(kind + id);
  loading.delete(kind + id);
  if (!typing()) render(); else { refresh.pending = true; AFTER_RENDER.forEach((f) => f()); }   // a pop-up showing part of it still follows
}
const fetchFull = async (kind, id, map) => { map.delete(id); await loadFull(kind, id, map); return map.get(id); };
// A changed video: refetch it if it's on screen (its page, or an open "Edit details" box), else just forget it.
function staleReel(id) {
  REELS_FULL.delete(id);
  if (view.reelId === id || [...openDetails].some((k) => k.endsWith(id))) loadFull("reels", id, REELS_FULL);
}

// ---- saving: edits wait for Save / autosave; real actions save everything
const edit = (path, body) => call("POST", path, body, { "X-Defer": "1" });

