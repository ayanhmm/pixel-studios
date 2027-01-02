// ---- A Workshop page's Overview as cards (2026-12-19, the owner: "in workshop pages, all overview tabs, arrange them in card based
// format we have throughout the other pages, along with the search bar, sort, contents dropdown").
// The voice studio, drawing desk, film editor, 3D player and 3D character maker list what you made as cards, like Catalog and All
// generations: a search box, a Show menu when the list holds more than one kind (it goes into Filters), Sort (newest, oldest, name),
// and Contents (ui/card-contents.js) for what each card shows, its preview and created time included. An add-on draws its own cards
// (so its buttons keep their classes and wiring) and calls this for the bar and the grid; nothing is stored apart from the page's
// prefs (the sort, the Show choice, the Contents choices), and old saved data is untouched.
const wsWhen = (x) => String(x?.created ?? x?.created_at ?? x?.made ?? x?.added ?? x?.changed ?? "");
const WS_SORTS = {
  newest: [sortName("newest"), (a, b) => wsWhen(b).localeCompare(wsWhen(a))],
  oldest: [sortName("oldest"), (a, b) => wsWhen(a).localeCompare(wsWhen(b))],
  az: [sortName("az"), (a, b) => lsName(a).localeCompare(lsName(b))],
  za: [sortName("za"), (a, b) => lsName(b).localeCompare(lsName(a))],
};
// key: the list's own name (its search and sort are kept under "ws-" + key); items: what to show; card(x): one card's HTML (give it
// data-ct="…" parts named in fields, and ctWhen(x) for its created time); fields: its Contents list ([part, label]); filters: the
// Show menu ({id: [label, keep(x)]}, the first is "All"); textOf(x): what the search looks through; empty: the words when there is
// nothing yet; wide: bigger cards (an audio player or a 3D view in each). Returns {html, list, wire}: put html where the list goes and call wire() once the page is drawn.
function workshopCards(key, items, { card, fields = [], filters = null, textOf = null, empty = "Nothing yet.", placeholder = "Search names…", wide = false, filterLabel } = {}) {
  const page = "ws-" + key;
  if (!CARD_FIELDS[page]) cardFields(page, [...fields, CT_CREATED]);
  const text = textOf || ((x) => [x.name, x.description, x.note, ...(x.tags || [])].filter(Boolean).join(" "));
  const c = cardControls(page, WS_SORTS, filters || { all: ["All", () => true] }, items, text, "", { placeholder, filterLabel });
  const grid = `<div class="card-grid ws-grid${wide ? " ws-wide" : ""}" data-ct-page="${esc(page)}">${c.list.map(card).join("") || emptyBox(items.length ? NOTHING : esc(empty))}</div>`;
  return { html: `<div class="ws-list">${c.html}${grid}</div>`, list: c.list, wire: (redraw = render) => c.wire(redraw) };
}
