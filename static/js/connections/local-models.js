// ---- Connections → Locally hosted (2026-12-13): the models on this Mac are the locally hosted models add-on's
// (user-additional-features/locally hosted models/, its page/local-models.js draws them). Each Connections page asks for
// its section here; without the add-on the section stays and says that locally hosted models cannot connect, and ＋ Create's two
// tabs for them say who to ask (the owner: "in this app we dont keep dissappearing functionalities").
const NO_MODELS = "Locally hosted models cannot connect. Ask the administrator.";
const localModels = () => installed("locally-hosted-models") ? addOn("locally-hosted-models") : null;   // its page part (null while missing, or loading)
// Voices offered by locally hosted voice models, for the Voice suggestions ("hi_meera", …): none without the add-on.
const localVoices = () => [...new Set((S.local_models || []).filter((x) => x.role === "voice").flatMap((x) => x.voices || []))];
function connLocalSection(kind) {
  const lm = localModels();
  if (lm) return lm.section(kind);
  return connTitleRow("Locally hosted", "on this Mac", guideLink("help-local", "How to set up and add local models"))
    + `<div class="muted conn-none no-local-models">${installed("locally-hosted-models") ? "Loading…" : NO_MODELS}</div>`;
}
const connWireLocal = (kind) => localModels()?.wire(kind);
