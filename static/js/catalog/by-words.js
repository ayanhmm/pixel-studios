// ---- (2026-12-28, owner) Searching by words through the studio: one paged search for pictures and sounds,
// GET or POST /api/images/find and /api/audio/find (catalog/MediaFindService.java). It reads words as wordsMatch does
// (every word, "-word" or "not word" leaves out, any language) over the same text as the pages (imgSearchText,
// audSearchText); src/test/frontend/selftest/search-cases.json holds cases both answer the same way.
// mediaFind(list, ask): one page {items, total, page, per, pages}, or null when the studio can't be reached. An
// answer that comes after a newer one was asked for is dropped (ask.tag: the asker; the newest ask per tag wins).
const FIND_SEQ = {};
async function mediaFind(list, ask = {}, tag = "") {
  const n = (FIND_SEQ[tag] = (FIND_SEQ[tag] || 0) + 1);
  const body = { ...ask };
  const d = await fetch(`/api/${list === "audio" ? "audio" : "images"}/find`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) })
    .then((r) => r.ok ? r.json() : null).catch(() => null);
  if (tag && FIND_SEQ[tag] !== n) return undefined;   // a newer ask meanwhile: this answer is late
  return d && Array.isArray(d.items) ? d : null;
}
const FIND_AWAY = "Pixel Studios can't be reached just now, so the search looks only at what this page already has.";
// The Library's Images and Audio pages: their word search asks the studio which items match (filters, sorting, pages
// and search by meaning stay the page's own). Until it answers, the page's own match shows (the same answer), so
// nothing waits; when the studio can't be reached, the page's own match stays and a calm line says so.
const WORDS = {};   // search key ("img", "aud") → {q, hits: Set(id) | null, away, redraw}
const WORDS_LIST = { img: "images", aud: "audio" };
function byWords(key, list, textOf) {
  const q = String(SEARCH[key] || "").trim(), w = (WORDS[key] ||= { q: "", hits: null, away: false, redraw: null });
  if (!q) return list.slice();
  const here = list.filter((x) => wordsMatch(q, textOf(x)));
  if (w.q !== q) { wordsAsk(key, q, here); return here; }
  return w.hits ? list.filter((x) => w.hits.has(x.id)) : here;
}
async function wordsAsk(key, q, here) {
  const w = WORDS[key];
  w.q = q; w.hits = null;
  const ids = [];
  for (let page = 1; page <= 50; page++) {   // ids only, 2,000 at a time: one ask for nearly every library
    const d = await mediaFind(WORDS_LIST[key], { q, hidden: true, fields: "ids", per: 2000, page }, `words-${key}`);
    if (d === undefined || w.q !== q) return;   // newer words meanwhile
    if (!d) { const was = w.away; w.away = true; if (!was) w.redraw?.(); return; }
    ids.push(...d.items);
    if (page >= d.pages) break;
  }
  const same = here.length === ids.length && here.every((x) => ids.includes(x.id)), was = w.away;
  w.hits = new Set(ids); w.away = false;
  if (!same || was) w.redraw?.();
}
const wordsNote = (key) => WORDS[key]?.away && String(SEARCH[key] || "").trim() && !MEANING[key]?.on ? `<div class="muted" style="font-size:var(--size-small)">${esc(FIND_AWAY)}</div>` : "";
// The page that draws the list again when the studio's answer differs from the page's own (or it can't be reached).
const wireWords = (key, redraw) => { (WORDS[key] ||= { q: "", hits: null, away: false, redraw: null }).redraw = redraw; };
