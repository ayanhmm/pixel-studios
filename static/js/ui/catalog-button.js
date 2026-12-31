// ------------------------------------------------------------ The "from the Catalog" button (2026-12-27)
// (owner: "wherever we have options to choose from, catalog cards … a new button similar to the question mark button … telling that these
// options are appearing from the catalog cards, and a link taking you to that specific catalog card") A small round button with a cards
// picture, the twin of the "?" (ui/help-button.js opens both). fromCatalog(page) goes beside a choice whose options are cards of a
// Catalog page: resting on it says so, and its link opens that page in a new tab, at the card picked now. Site Settings shows or hides them all.
const catalogPageOf = (page) => { const all = catalogPages(); return all.find((p) => p.id === page) || all.find((p) => p.id === page.split("/")[0] || (page && p.id.startsWith(page + "/"))); };
/** page: a Catalog page's id ("" Templates, a block kind, "movements", "motion-effects/motion-paths"…). card: the picked card's id or name (left out: read from the menu beside it). cards: the names of the cards there, when not every choice has one. what: the help-text id that says more (left out: catalog.from-catalog). "" where that page isn't installed. */
function fromCatalog(page, { card = "", what = "", name = "", cards = null } = {}) {
  const p = catalogPageOf(page);
  if (!p) return "";
  // what: a help-text id of the "catalog" area (catalog.from-catalog.samples…); plain words from an add-on outside this repository still work
  const shown = name || p.name, say = !what ? "catalog.from-catalog" : isHelpId(what) ? what : `These choices are cards in the Catalog, on its ${shown} page. ${what}`;
  const at = `data-catalog="${esc(page.startsWith(p.id) ? page : p.id)}" data-card="${esc(card)}" ${cards ? `data-cards="${esc(cards.join("|"))}" ` : ""}data-page-name="${esc(name || p.name)}"`;
  return help(say, { label: `From the Catalog: ${shown}`, cls: "cat-i", ...(isHelpId(say) ? { vals: { page: shown } } : {}) }).replace("<button ", () => `<button ${at} `).replace(">?<", () => `>${lineIcon("cards", 11)}<`);
}
/** A block setting whose options are an add-on's Catalog cards (the motion effects' "Flies in along"): the add-on says which page. */
function settingFromCatalog(s) {
  const at = Object.values(ADDONS).map((a) => a.settingCards?.(s.key)).find(Boolean);
  return at ? fromCatalog(at.page, at) : "";
}
/** [address, words] of a button's link: the card picked now, else its page. */
function catalogLinkOf(b) {
  const label = b.closest("label"), near = [label, label?.nextElementSibling, b.previousElementSibling];
  const menu = b.dataset.card ? null : near.map((x) => x?.matches("select") ? x : x?.querySelector("select")).find(Boolean), picked = menu?.selectedOptions[0];
  const has = (v) => b.dataset.cards === undefined || b.dataset.cards.split("|").includes(v);
  const card = b.dataset.card || (picked && menu.value && has(menu.value) ? menu.value : "");
  const known = card && (blockOf(card) || tplOf(card) || movementOf(card) || poseOf(card)), shown = known?.name || (picked?.hasAttribute("value") ? "" : card);
  return [addr("templates", b.dataset.catalog) + (card ? `?card=${encodeURIComponent(card)}` : ""), shown ? `Open “${shown}” in the Catalog` : `Open ${b.dataset.pageName} in the Catalog`];
}
// The Catalog page such a link opened: its card is brought into view and outlined for a moment.
let CARD_WANTED = new URLSearchParams(location.search).get("card") || "";
function showWantedCard() {
  if (!CARD_WANTED || !onCatalog()) return;
  const el = $$("#main .tp-card").find((c) => [c.dataset.tpl, c.dataset.blk, c.dataset.mvc, c.dataset.psc, c.dataset.vstyle, c.dataset.dlv].includes(CARD_WANTED) || $(".tp-name", c)?.textContent === CARD_WANTED);
  if (!el) {   // on a later page of the list: the next one, until it is there
    const pager = $("#main .im-pager[data-pgkey]"), next = pager && $(".pg-next", pager);
    if (next && !next.disabled) { PG[pager.dataset.pgkey] = Number(next.dataset.pg); setTimeout(render, 0); }
    return;
  }
  el.classList.add("card-wanted"); el.scrollIntoView({ block: "center" });
  clearTimeout(showWantedCard.t);
  showWantedCard.t = setTimeout(() => { CARD_WANTED = ""; $$(".card-wanted").forEach((x) => x.classList.remove("card-wanted")); const u = new URL(location.href); if (u.searchParams.has("card")) { u.searchParams.delete("card"); history.replaceState(null, "", u.pathname + u.search); } }, 4000);
}
AFTER_RENDER.add(showWantedCard);
// Site Settings → Appearance → Catalog buttons
const CATALOG_BUTTONS_KEY = "ps-hide-catalog-buttons";
const catalogButtonsHidden = () => document.documentElement.classList.contains("hide-catalog-buttons");
function setCatalogButtons(show) {
  document.documentElement.classList.toggle("hide-catalog-buttons", !show);
  try { localStorage.setItem(CATALOG_BUTTONS_KEY, show ? "" : "1"); } catch { /* private mode */ }
  if (!show) HELP_POP.hidden = true;
}
try { if (localStorage.getItem(CATALOG_BUTTONS_KEY)) document.documentElement.classList.add("hide-catalog-buttons"); } catch { /* */ }
