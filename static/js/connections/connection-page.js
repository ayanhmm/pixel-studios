// ---- Connections: the one page every tab is drawn by (2026-12-31, owner: "let the pop ups remain different while the ui of the
// main page is shared"). Providers and Semantic index drew pages of their own, so one had no ＋ Create and the other a bare ＋.
// A tab says what it shows; this draws the heading (moved to the top bar), ＋ Create, each section's title, its cards or the line
// said when it has none, and Locally hosted. What a card opens is the tab's own: a provider's pop-up is not a website's.
//   kind, medium   the tab's (KIND_INFO), for its words and its models on this computer
//   create()       what ＋ Create does
//   sections       [{ title, from, more, cards: [html], empty }]: from = the small words beside the title, more = its "?"s;
//                  one with no cards and no empty line isn't drawn
//   local          false: no Locally hosted section (nor Online models)
//   notice         a box above the sections (an add-on that isn't there)
let CONN_MEDIUM = "";   // the medium of the Connections page on screen (scorers and removers), for its local models and ＋ Create
const connTitleRow = (title, from = "", more = "") => `<div class="side-title row conn-title">${title}${from ? ` <span class="conn-from">(${from})</span>` : ""}${more}</div>`;
const connCards = (cards, empty = "") => cards.length ? `<div class="site-grid">${cards.join("")}</div>` : `<div class="muted conn-none">${empty}</div>`;
// A model's logo (2027-01-01, owner: "replace the icons with the model logos - once connected, their cards should also show those"):
// in ＋ Create → Agents, on its card and in its window. One with no logo of its own gets the line icon of what it does.
const modelPic = (x, icon, size = 44) => x.icon ? siteIcon(x, size)
  : `<span class="lm-q-ic" aria-hidden="true" style="width:${size}px;height:${size}px">${lineIcon(icon, Math.round(size * 0.55))}</span>`;
function connPage({ kind, medium = "", create, sections = [], local = true, notice = "" }) {
  CONN_MEDIUM = medium;
  const [name, about] = KIND_INFO[kind];
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><h2>${name}${medium ? `: ${MEDIUM_WORD[medium]}` : ""}</h2><span class="row" style="gap:8px">${guideLink("help-catalog", "How Connections works")}<button type="button" class="icon-only" id="add-site" data-tip="Add a connection" aria-label="Add a connection">＋</button></span></div>
      <div class="muted">${about}</div>
    </div>
    ${notice && `<div class="conn-notice">${notice}</div>`}
    ${sections.filter((s) => s.cards.length || s.empty).map((s) => connTitleRow(s.title, s.from, s.more) + connCards(s.cards, s.empty)).join("")}
    ${local ? connOnlineSection(kind) + connLocalSection(kind) : ""}`;
  pageTabs();
  if (local) { connWireOnline(kind); connWireLocal(kind); }
  $("#add-site").onclick = create;
}
// Websites (yours, then the built-in ones) apart from open APIs (free, no account); local models have their own section
function renderSites(kind = "video", medium = "") {
  const list = sitesOfKind(kind).filter((x) => !medium || siteMedia(x).includes(medium)), isApi = (x) => x.type === "api";
  const mine = list.filter((x) => x.custom && !isApi(x)), builtIn = list.filter((x) => !x.custom && !x.local && !isApi(x));
  const apis = [...list.filter((x) => x.custom && isApi(x)), ...list.filter((x) => !x.custom && !x.local && isApi(x))];
  connPage({ kind, medium, create: () => addConnection(kind, medium), sections: [
    { title: "Your websites", cards: mine.map(siteCard) },
    { title: "Built-in websites", from: "from its config file", cards: builtIn.map(siteCard) },
    { title: "Open APIs", more: help("connections.open-apis") + helpMore(MORE_APIS), cards: apis.map(siteCard), empty: "None here yet. ＋ Create → Open API adds one." }] });
  $$("[data-site-tile]").forEach((b) => b.onclick = () => siteModal(siteOf(b.dataset.siteTile)));
}
