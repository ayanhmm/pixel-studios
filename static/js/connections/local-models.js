// ---- Connections → Locally hosted (2026-12-13): the models on this Mac are the locally hosted models add-on's
// (user-additional-features/locally hosted models/, its page/local-models.js draws them). Each Connections page asks for
// its section here; without the add-on the section stays, says that locally hosted models cannot connect, and its ＋
// says who to ask (the owner: "in this app we dont keep dissappearing functionalities").
const NO_MODELS = "Locally hosted models cannot connect. Ask the administrator.";
const localModels = () => installed("locally-hosted-models") ? addOn("locally-hosted-models") : null;   // its page part (null while missing, or loading)
// Voices offered by locally hosted voice models, for the Voice suggestions ("hi_meera", …): none without the add-on.
const localVoices = () => [...new Set((S.local_models || []).filter((x) => x.role === "voice").flatMap((x) => x.voices || []))];
function connLocalSection(kind) {
  const lm = localModels();
  if (lm) return lm.section(kind);
  return `<div class="side-title row" style="gap:8px;align-items:center">Locally hosted <span style="text-transform:none;letter-spacing:0">(on this Mac)</span>
      ${guideLink("help-local", "How to set up and add local models")}
      <button type="button" class="icon-only" id="add-local" data-tip="Add a locally hosted tool or model" aria-label="Add a locally hosted tool or model">＋</button></div>
    <div class="muted no-local-models" style="font-size:var(--size-small);margin:6px 0 14px">${installed("locally-hosted-models") ? "Loading…" : NO_MODELS}</div>`;
}
function connWireLocal(kind) {
  const lm = localModels();
  if (lm) return lm.wire(kind);
  $("#add-local")?.addEventListener("click", () => needAddOn("locally-hosted-models"));
}
