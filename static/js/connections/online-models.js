// ---- Connections → models that run at a company's computers, with your key (2027-01-01): the online models add-on's
// (user-additional-features/online models/). The studio keeps their place, as it does for the models on this Mac
// (local-models.js): a heading on the Agents tab of ＋ Create, and a section on the page of each kind that has one.
const NO_ONLINE = "Online models cannot connect. Ask the administrator.";
const onlineModels = () => installed("online-models") ? addOn("online-models") : null;   // its page part (null while missing, or loading)
const connOnlineSection = (kind) => onlineModels()?.section(kind) || "";   // drawn once something is connected
const connWireOnline = (kind) => onlineModels()?.wire(kind);
// The part of the Agents tab between Quick setup and Your own model
const onlineAddPart = (kind) => `<h3 class="lm-part">Online models ${help("connections.add.online", { label: "About online models" })}</h3>`
  + (onlineModels()?.rows(kind) || `<p class="muted lm-none">${installed("online-models") ? "Loading…" : NO_ONLINE}</p>`);
const onlineAddWire = (root, kind) => onlineModels()?.wireRows(root, kind);
// (2027-01-01, the owner) "Any other online model", under "Any other tool or model" in Your own model: drawn by the studio, so
// it stays when the add-on is missing and says who to ask; the add-on opens its form.
const onlineOwnRow = () => `<div class="lm-q"><span class="lm-q-ic" aria-hidden="true">${lineIcon("globe", 24)}</span>
    <span class="lm-q-text"><b>Any other online model</b><span class="lm-q-facts muted">at a web address, with your key</span></span><button type="button" class="small om-own-go" aria-label="Add your own online model">Add</button></div>`;
const onlineOwnWire = (root, kind) => {
  const b = $(".om-own-go", root); if (!b) return;
  if (onlineModels()?.wireOwn) onlineModels().wireOwn(root, kind); else b.onclick = () => needAddOn("online-models");
};
