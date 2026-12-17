// ---- Connections → AI agents → Semantic index (2026-12-13, owner). The tab is the studio's own, so it's always there
// (no disappearing features): with the semantic search add-on its page is the add-on's (ADDONS["semantic-search"].indexPage);
// without it, it says to ask the administrator. Embedders on this Mac (the "embedder" role) are added here either way,
// by the locally hosted models add-on (its own contact-admin box without it).
const NO_MEANING = "Search by meaning cannot connect. Ask the administrator.";
function renderSemanticIndex() {
  const a = addOn("semantic-search");
  if (a?.indexPage) return a.indexPage();
  const loading = installed("semantic-search");
  $("#main").innerHTML = `<div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Semantic index</h2>${help("Search the Catalog by what things mean, not only by the words in their names: “rain on a roof” finds a sound named “storm patter”. An embedder reads each picture's, sound's and video's name, description, other names and tags; Catalog's By meaning and Auto-pilot's Catalog search then find things by meaning. It's the semantic search add-on.")}</div></div>
      <div class="muted">What Catalog's <b>Semantic search</b> and Auto-pilot's Catalog search use to find things by what they mean.</div>
      ${loading ? `<div class="empty">Loading…</div>` : `<div class="alert warn si-missing" style="margin-top:10px">${esc(NO_MEANING)} <button type="button" class="ghost small" id="si-get">About search by meaning</button></div>`}</div>
    <div class="card">${connLocalSection("semantic-index")}</div>`;
  pageTabs();
  connWireLocal("semantic-index");
  $("#si-get")?.addEventListener("click", () => needAddOn("semantic-search"));
}
