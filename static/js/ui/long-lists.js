// ---- Long lists show 10 at a time (2026-12-21, owner: "anywhere in the platform where a list appears whose length can differ,
// make sure at a time only 10 entries are visible while a mini scrollbar gives access to the rest - similar to what we have for
// filters drop down"). Two ways a list gets it:
//  - marked: a box with class "cap-list" (its rows are its children), drawn by the page or an add-on;
//  - found: any box drawn on screen whose rows are more than 10 of the same kind, stacked one under the other, each a control or
//    holding one (a tick box, button, link, menu), and that doesn't scroll by itself already (a chat, the Filters pop-up).
// Such a box is cut to the height of its first 10 rows and scrolls with a thin bar (.cap10 in styles/shell/long-lists.css). Lists
// of a page's items (cards and pictures, which come in pages), tables, the left menu, text (a guide's bullet points) and anything inside
// .no-cap are left as they are. It looks again a moment after the page or a pop-up changes, so a list that grows or shrinks
// keeps the right height.
const CAP_ROWS = 10;
const CAP_SKIP = "#sub-rail, #rail, nav.rail, table, .card-grid, .tp-grid, .ws-grid, .no-cap, .fx-pop, .cat-pop, .sx-pop, .ct-pop, select, svg, .tl, .fe-scroll, pre, code, .proj-tree, .side-folder-body";
function capRowsOf(box) {
  const kids = [...box.children].filter((c) => !c.hidden && c.tagName !== "TEMPLATE" && c.tagName !== "SCRIPT" && c.tagName !== "SUMMARY" && !c.classList.contains("cap-skip"));
  return box.classList.contains("cap-list") ? kids : kids.filter((c) => c.tagName === kids[0]?.tagName);
}
const capIsRow = (c) => c.matches("button, a[href], label, [role=option], [role=menuitem], [role=menuitemradio], [tabindex]") || !!c.querySelector("input, button, select, a[href], [role=option], [tabindex]");
// the rows' tops: each lower than the one before and starting at the same left edge (one column)
function capStacked(rows) {
  let prev = null;
  for (const r of rows.slice(0, CAP_ROWS + 1)) {
    const b = r.getBoundingClientRect();
    if (!b.height) return null;
    if (prev && (b.top <= prev.top || Math.abs(b.left - prev.left) > 2)) return false;
    prev = b;
  }
  return true;
}
const CAP_SEEN = new WeakMap();
function capOne(box) {
  const marked = box.classList.contains("cap-list");
  if (!marked && (box.closest(CAP_SKIP) || box.id === "main" || box === document.body)) return;
  const rows = capRowsOf(box);
  const on = box.classList.contains("cap10");
  if (rows.length <= CAP_ROWS) { if (on) { box.classList.remove("cap10"); box.style.maxHeight = ""; } return; }
  if (!marked) {
    if (on) { /* found before: only its height is worked out again below */ }
    else {
      if (CAP_SEEN.get(box) === box.childElementCount) return;   // looked at already with these rows, and it wasn't a list
      const no = () => { CAP_SEEN.set(box, box.childElementCount); };
      if (rows.length < box.children.length * 0.6) return no();   // most of the box is these rows (a heading or a note may sit above them)
      if (rows.filter(capIsRow).length < rows.length * 0.8) return no();   // rows you act on, not text
      if (rows.some((r) => /card/.test(r.className) || r.querySelector("img, video, canvas, [class*=card]"))) return no();   // a page's items (cards, pictures) come in pages instead
      const cs = getComputedStyle(box);
      if (/(auto|scroll|hidden)/.test(cs.overflowY) || (cs.maxHeight && cs.maxHeight !== "none")) return no();   // scrolls by itself already
      const st = capStacked(rows);
      if (st === null) return;   // not on screen yet (a closed section): looked at again when it opens
      if (!st) return no();
    }
  }
  const first = rows[0], last = rows[CAP_ROWS - 1];
  const top = first.offsetTop, bottom = last.offsetTop + last.offsetHeight;
  if (!(bottom > top)) { if (marked) box.classList.add("cap10"); return; }   // not on screen yet (a closed section): the class is enough for now
  // the box's own space above its first row (a heading inside it) counts too
  const above = Math.max(0, top - (box.offsetParent === first.offsetParent ? box.offsetTop : 0));
  box.style.maxHeight = Math.ceil(above + bottom - top + 2) + "px";
  box.classList.add("cap10");
}
function capLists(root = document) {
  try {
    root.querySelectorAll(".cap-list").forEach(capOne);
    // found lists: every visible box with more than 10 element children (a walk over the page, cheap next to drawing it)
    const walk = document.createTreeWalker(root === document ? document.body : root, NodeFilter.SHOW_ELEMENT, {
      acceptNode: (n) => (n.matches(CAP_SKIP) ? NodeFilter.FILTER_REJECT : n.childElementCount > CAP_ROWS ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP),
    });
    for (let n = walk.nextNode(); n; n = walk.nextNode()) if (!n.classList.contains("cap-list")) capOne(n);
  } catch (e) { console.error("long lists:", e); }
}
{
  let pending = 0;
  const again = () => { if (pending) return; pending = setTimeout(() => { pending = 0; capLists(); }, 150); };   // at most one look per 150 ms, even on a page that keeps changing
  const start = () => { new MutationObserver(again).observe(document.body, { childList: true, subtree: true }); again(); };
  if (document.body) start(); else document.addEventListener("DOMContentLoaded", start);
  // a section opening shows its list: its rows now have a height
  document.addEventListener("toggle", again, true);
  window.addEventListener("resize", again);
}
// A search box above a list that can be long (2026-12-21, owner: the writer's guides): shows only the rows whose words have what
// is typed. listSearch(placeholder) is the box's HTML; put it just before the list box; it filters the rows of the box after it.
const listSearch = (placeholder = "Search…") => `<input type="search" class="list-q" placeholder="${esc(placeholder)}" aria-label="${esc(placeholder)}">`;
document.addEventListener("input", (e) => {
  const q = e.target.closest?.(".list-q"); if (!q) return;
  const box = q.nextElementSibling; if (!box) return;
  const t = q.value.trim().toLowerCase();
  [...box.children].forEach((r) => { r.hidden = !!t && !r.textContent.toLowerCase().includes(t); });
  capOne(box);
});
