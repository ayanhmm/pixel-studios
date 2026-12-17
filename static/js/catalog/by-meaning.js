// ---- Catalog → Images, Audios, Videos: "🧭 Semantic search" beside the search box (2026-12-13, owner). Always there (no
// disappearing features): without the semantic search add-on it says to ask the administrator; with it but no embedder,
// it points to Connections → AI agents → Semantic index. When on, the search box's words go to the studio's one Catalog
// search (GET /api/catalog/search?by=meaning) and the list shows what comes closest, best first, with how close.
const MEANING = {};   // search key ("img", "aud", "vid") → {on, q, hits: Map(id → {score, close}) | null, note}
const MEANING_KIND = { img: "images", aud: "audio", vid: "videos" };
const meaningReady = () => !!S.config?.["semantic-search"]?.ready;
const meaningToggle = (key) => { const on = !!MEANING[key]?.on; return `<button type="button" class="small ${on ? "" : "ghost"} f-meaning" data-meaning="${esc(key)}" aria-pressed="${on}" data-tip="${on ? "Searching by what things mean: press to search by words again" : "Search by what things mean, not only by the words in their names"}">🧭 Semantic search</button>`; };
// The list as a search by meaning shows it (closest first), or null when the box is searching by words.
function byMeaning(key, list) {
  const m = MEANING[key], q = String(SEARCH[key] || "").trim();
  if (!m?.on || !q) return null;
  if (m.q !== q) { meaningAsk(key, q); return m.hits ? list.filter((x) => m.hits.has(x.id)) : []; }
  if (!m.hits) return [];
  return list.filter((x) => m.hits.has(x.id)).sort((a, b) => m.hits.get(b.id).score - m.hits.get(a.id).score);
}
async function meaningAsk(key, q) {
  const m = MEANING[key];
  m.q = q;
  const d = await fetch(`/api/library/search?${new URLSearchParams({ q, kind: MEANING_KIND[key], by: "meaning", limit: "50" })}`).then((r) => r.json()).catch(() => null);
  if (m.q !== q) return;   // newer words meanwhile
  m.hits = new Map((d?.results || []).map((r) => [r.id, { score: r.score, close: !!r.close }]));
  m.note = d?.note || (d ? "" : "Pixel Studios didn't answer.");
  m.redraw?.();
}
// A card's "how close" badge while searching by meaning.
const meaningBadge = (key, id) => { const m = MEANING[key], h = m?.on && m.q && m.hits?.get(id); return h ? `<span class="badge ${h.close ? "ready" : ""}" data-tip="${h.close ? "A close match: close enough to use as it is" : "How close it comes in meaning (0 to 1)"}">🧭 ${Number(h.score).toFixed(2)}</span>` : ""; };
const meaningNote = (key) => { const m = MEANING[key]; return m?.on && m.note && String(SEARCH[key] || "").trim() ? `<div class="muted" style="font-size:12px">${esc(m.note)}</div>` : ""; };
function wireMeaning(key, redraw) {
  const b = $(`.f-meaning[data-meaning="${CSS.escape(key)}"]`);
  if (!b) return;
  (MEANING[key] ||= { on: false, q: "", hits: null, note: "" }).redraw = redraw;
  b.onclick = () => {
    const m = MEANING[key];
    if (!m.on) {
      if (!installed("semantic-search")) { needAddOn("semantic-search"); return; }
      if (!meaningReady()) {
        modal(`<h2>Search by meaning has no embedder yet</h2>
          <div class="muted" style="font-size:13px;margin:8px 0">Choose an embedder in Connections → AI agents → Semantic index: it reads your pictures, sounds and videos, then searches find things by what they mean.</div>
          <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><a class="btn-link" href="/connections/agents/semantic-index" onclick="document.getElementById('modal').close()">Open Semantic index</a></div>`, () => {}, { nodirty: true });
        return;
      }
    }
    m.on = !m.on; m.q = ""; m.hits = null; m.note = "";
    redraw();
  };
}
