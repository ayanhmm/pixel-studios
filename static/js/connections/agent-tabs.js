// ---- Connections → AI agents: its two tabs, Providers and Semantic index. Both are the studio's own, so they are always there
// (no disappearing features), drawn by the page every tab shares (connection-page.js); without their add-on they say who to ask.
// Providers' cards and their pop-up are the agent autopilot add-on's: agentsPage() hands its sections to connPage.
function renderProviders() {
  const a = agentsOn() && addOn("agent-autopilot");
  if (a?.agentsPage) return a.agentsPage();
  connPage({ kind: "llm", local: false, create: () => needAddOn("agent-autopilot"),
    ...(agentsOn() ? { sections: [{ title: "Your providers", cards: [], empty: "Loading…" }] } : { notice: `<div class="card">${noAgentNote()}</div>` }) });
}
// The embedders on this Mac (role "embedder"), which search by meaning reads with: added here with or without the semantic search add-on
const NO_MEANING = "Search by meaning cannot connect. Ask the administrator.";
function renderSemanticIndex() {
  connPage({ kind: "semantic-index", create: () => addConnection("semantic-index"), notice: installed("semantic-search") ? ""
    : `<div class="alert warn si-missing">${esc(NO_MEANING)} <button type="button" class="ghost small" id="si-get">About search by meaning</button></div>` });
  $("#si-get")?.addEventListener("click", () => needAddOn("semantic-search"));
}
