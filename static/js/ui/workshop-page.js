// ---- A page an add-on (or the studio) shows in the Workshop: its heading, its buttons and the cards of what was made with it (2026-12-26,
// owner: "wherever above can share, make them share from core, not with each other"). The page gives words, buttons and what a card's
// buttons do; the look and the wiring are here. The list itself is workshopCards (workshop-cards.js).

/** The buttons of a card: [[class, label, tip?, more classes ("ghost small" when left out)?]]. */
const cardButtons = (buttons) => buttons.filter(Boolean).map(([cls, label, tip, look = "ghost small"]) =>
  `<button type="button" class="${look} ${cls}"${tip ? ` data-tip="${esc(tip)}"` : ""}>${label}</button>`).join("");
/** One made thing with a picture, as a card: x has id, name, url. badge: its kind; details: a line under its name; actions: the buttons' HTML (cardButtons). */
const madeCard = (x, { src = "/" + (x.preview_url || x.url), badge = "", details = "", actions = "" } = {}) => `<div class="ws-card vr-card" data-id="${esc(x.id)}"><div class="vr-pic ws-pic" data-ct="preview"><img src="${esc(src)}" alt="" loading="lazy"></div>
      <b class="ws-name" data-tip="${esc(x.name)}">${esc(x.name)}</b>${badge ? `<span class="badge">${esc(badge)}</span>` : ""}${details ? `<div class="muted ws-sub" data-ct="details">${details}</div>` : ""}
      <div class="row ws-acts" data-ct="actions">${actions}</div>${ctWhen(x)}</div>`;
/** What the cards' buttons do: acts is {".its-class": (the thing, its card, the button) => …}; a card names its thing with data-id. */
function wireMadeCards(root, items, acts) {
  for (const [sel, run] of Object.entries(acts)) $$(sel, root).forEach((b) => { b.onclick = () => { const card = b.closest("[data-id]"), x = items.find((i) => String(i.id) === card.dataset.id); if (x) run(x, card, b); }; });
}
/**
 * The page. title: its heading; buttons: [{cls, label, run, tip, ghost, off (true: hidden here)}]; credit: a small line (whose work it is based on);
 * about: what it is for; list: from workshopCards; items + acts: what the cards' buttons do (wireMadeCards); body: HTML in place of a list (one still loading).
 */
function workshopPage(main, { title, buttons = [], credit = "", about = "", list = null, items = [], acts = {}, body = "" }) {
  main.innerHTML = `<div class="card"><div class="row between"><h2 class="page-title">${title}</h2>${buttons.length ? `<span class="row page-buttons">${buttons.map((b) =>
      `<button type="button" class="${b.ghost ? "ghost " : ""}${b.cls}"${b.tip ? ` data-tip="${esc(b.tip)}"` : ""}${b.off ? " hidden" : ""}>${b.label}</button>`).join("")}</span>` : ""}</div>
    ${credit ? `<div class="muted page-credit">${credit}</div>` : ""}${about ? `<div class="muted page-about">${about}</div>` : ""}</div>
    <div class="card">${list ? list.html : body}</div>`;
  list?.wire();
  buttons.forEach((b) => { $("." + b.cls, main).onclick = () => b.run(); });
  wireMadeCards(main, items, acts);
}

// ---- A Catalog page (Templates, Movements, Poses, Motion effects, Explainer blocks, Thumbnails…)
/** Its heading row: title, about (a help(…) button), and what stands at its right end (addButton). */
const pageHead = (title, about = "", right = "") => `<div class="row between"><div class="row" style="gap:6px"><h2>${title}</h2>${about}</div>
      ${right}</div>`;
/** The ＋ at the end of a heading. at: `id="…"` or `class`-only pages give {cls}. */
const addButton = ({ id = "", cls = "", tip, label = tip }) => `<button type="button" class="icon-only${cls ? " " + cls : ""}"${id ? ` id="${id}"` : ""} data-tip="${esc(tip)}" aria-label="${esc(label)}">＋</button>`;
/** The left side of a page with a play area: the bar (searchedList's) and the cards. name: the page's name for Contents; none: said when no card is left. */
const playList = (name, found, cards, none = "") => `<div class="tp-list">${found.bar}
      <div class="card-grid tp-grid" data-ct-page="${name}">${cards.join("") || none || emptyBox()}</div></div>`;
