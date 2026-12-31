// ---- Connections → Locally hosted (2026-12-13): the models on this Mac are the locally hosted models add-on's
// (user-additional-features/locally hosted models/, its page/local-models.js draws them). Each Connections page asks for
// its section here; without the add-on the section stays and says that locally hosted models cannot connect, and ＋ Create's two
// tabs for them say who to ask (the owner: "in this app we dont keep dissappearing functionalities").
const NO_MODELS = "Locally hosted models cannot connect. Ask the administrator.";
const localModels = () => installed("locally-hosted-models") ? addOn("locally-hosted-models") : null;   // its page part (null while missing, or loading)
// Voices offered by locally hosted voice models, for the Voice suggestions ("hi_meera", …): none without the add-on.
const localVoices = () => [...new Set((S.local_models || []).filter((x) => x.role === "voice").flatMap((x) => x.voices || []))];
// plus: a ＋ of its own, on a page with no ＋ Create (Semantic index)
const localPlus = (plus) => plus ? `<button type="button" class="icon-only" id="add-local" data-tip="Add a model on this computer" aria-label="Add a locally hosted tool or model">＋</button>` : "";
function connLocalSection(kind, plus = true) {
  const lm = localModels();
  if (lm) return lm.section(kind, localPlus(plus));
  return `<div class="side-title row" style="gap:8px;align-items:center">Locally hosted <span style="text-transform:none;letter-spacing:0">(on this Mac)</span>
      ${guideLink("help-local", "How to set up and add local models")} ${localPlus(plus)}</div>
    <div class="muted no-local-models" style="font-size:var(--size-small);margin:6px 0 14px">${installed("locally-hosted-models") ? "Loading…" : NO_MODELS}</div>`;
}
function connWireLocal(kind) {
  $("#add-local")?.addEventListener("click", () => addConnection(kind, CONN_MEDIUM));
  localModels()?.wire(kind);
}
