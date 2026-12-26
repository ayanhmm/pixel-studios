// ---- The bar over a list of cards that has a page of its own (Catalog's Templates, blocks, Movable aspects, Movements, Poses, Motion
// effects, Explainer blocks, and Branding's Thumbnails). One place (2026-12-26) for what each of them wrote out: the search box, Sort
// (with Created), the tag filter, the list they leave, and wiring them. A Workshop Overview uses workshopCards (ui/workshop-cards.js);
// a list with a Show menu and its own orders uses cardControls (pages/all-generations.js).
// key: the list's own name (its search, sort and tags are kept under it); items: what there is, in its usual order; textOf(x): the words
// the search looks through (its tags are added); tagsOf(x): its tags, for a tag filter; nameOf(x): its name, for Sort when it isn't
// x.name; before: HTML at the left end of the bar (a menu); note: a line of words there.
// Returns {list, bar, wire}: put bar over the cards, and call wire(redraw) once the page is drawn.
function searchedList(key, items, { textOf, tagsOf = null, nameOf = lsName, placeholder = "Search…", before = "", note = "" }) {
  const tags = tagsOf ? tagFilter(key, items, tagsOf) : null;
  const words = (x) => [...textOf(x), ...(tagsOf ? tagsOf(x) : [])].filter(Boolean).join(" ");
  const list = sortList(key, (tags ? tags.list : items).filter((x) => matches(key, words(x))), nameOf);
  const bar = `<div class="row tp-search">${before}${note ? `<span class="muted tp-search-note">${esc(note)}</span>` : ""}<span class="grow"></span>${searchBox(key, placeholder)}${sortSelect(key, items)}</div>${tags ? tags.html : ""}`;
  return { list, bar, wire: (redraw) => { wireSearch(key, redraw); if (tags) wireTagFilter(key, redraw); } };
}
