// ---- Long dropdowns get a search (2026-11-30): pressing a <select> with more than 12 choices opens a list with a
// search box on top (shown only while it's open) instead of the plain menu. Typing narrows it; arrows move, Enter picks,
// Escape closes. Picking sets the select's value and sends "input" and "change", so everything wired to it still works.
const SEL_SEARCH_MIN = 10;   // more than 10 choices: the searchable list, 10 tall, the rest by scrolling
let SEL_POP = null;
function closeSelPop() { SEL_POP?.el.remove(); SEL_POP = null; }
PAGE_LEFT.add(closeSelPop);
function openSelPop(sel) {
  closeSelPop();
  const opts = [...sel.options].map((o) => ({ v: o.value, t: o.textContent.trim(), g: o.parentElement.tagName === "OPTGROUP" ? o.parentElement.label : "", dis: o.disabled }));
  const el = document.createElement("div");
  el.className = "sel-pop";
  // (code review 2026-12-08 #43) a combobox for screen readers: the highlighted choice is announced (active descendant)
  const named = sel.getAttribute("aria-label") || sel.labels?.[0]?.textContent?.trim() || "the choices";
  el.innerHTML = `<input type="search" class="sel-q" placeholder="Search ${opts.length} choices…" aria-label="Search ${esc(named)}" role="combobox" aria-expanded="true" aria-autocomplete="list" aria-controls="sel-pop-list"><div class="sel-list" id="sel-pop-list" role="listbox" aria-label="${esc(named)}"></div>`;
  (sel.closest("dialog") || document.body).appendChild(el);
  const r = sel.getBoundingClientRect(), below = window.innerHeight - r.bottom;
  Object.assign(el.style, { left: `${Math.max(6, Math.min(r.left, window.innerWidth - Math.max(r.width, 260) - 6))}px`, minWidth: `${Math.max(r.width, 260)}px`,
    ...(below > 360 || below > r.top ? { top: `${r.bottom + 2}px`, maxHeight: `${Math.max(180, Math.min(360, below - 12))}px` } : { bottom: `${window.innerHeight - r.top + 2}px`, maxHeight: `${Math.max(180, Math.min(360, r.top - 12))}px` }) });
  const list = $(".sel-list", el), q = $(".sel-q", el);
  let at = 0, shown = [];
  const draw = () => {
    const w = q.value.trim().toLowerCase();
    shown = opts.filter((o) => wordsMatch(w, `${o.t} ${o.g}`));
    at = Math.max(0, Math.min(at, shown.length - 1));
    let g = null;
    list.innerHTML = shown.map((o, i) => { const head = o.g !== g ? `<div class="sel-g">${esc(o.g)}</div>` : ""; g = o.g;
      return `${o.g ? head : ""}<div class="sel-o ${o.v === sel.value ? "cur" : ""} ${i === at ? "at" : ""} ${o.dis ? "dis" : ""}" role="option" id="sel-pop-o${i}" aria-selected="${i === at}" ${o.dis ? `aria-disabled="true"` : ""} data-i="${i}">${esc(o.t) || "&nbsp;"}</div>`; }).join("") || `<div class="sel-none muted">${NOTHING}</div>`;
    if (shown.length) q.setAttribute("aria-activedescendant", `sel-pop-o${at}`); else q.removeAttribute("aria-activedescendant");
    list.querySelector(".at")?.scrollIntoView({ block: "nearest" });
  };
  const pick = (o) => { if (!o || o.dis) return; closeSelPop(); if (sel.value !== o.v) { sel.value = o.v; sel.dispatchEvent(new Event("input", { bubbles: true })); sel.dispatchEvent(new Event("change", { bubbles: true })); } sel.focus(); };
  at = Math.max(0, opts.findIndex((o) => o.v === sel.value));
  draw();
  list.addEventListener("mousedown", (e) => { e.preventDefault(); const d = e.target.closest("[data-i]"); if (d) pick(shown[Number(d.dataset.i)]); });
  q.addEventListener("input", () => { at = 0; draw(); });
  q.addEventListener("keydown", (e) => {
    if (e.key === "ArrowDown" || e.key === "ArrowUp") { e.preventDefault(); at = Math.max(0, Math.min(shown.length - 1, at + (e.key === "ArrowDown" ? 1 : -1))); draw(); }
    else if (e.key === "Enter") { e.preventDefault(); pick(shown[at]); }
    else if (e.key === "Escape") { e.preventDefault(); e.stopPropagation(); closeSelPop(); sel.focus(); }
  });
  SEL_POP = { el, sel };
  setTimeout(() => q.focus(), 0);
}
document.addEventListener("mousedown", (e) => {
  const sel = e.target.closest?.("select");
  if (SEL_POP && !sel && SEL_POP.sel === e.target.closest?.(".vis-btn")) return;   // the open tick-list's own button: its click opens or closes it
  if (SEL_POP && !e.target.closest(".sel-pop")) { const same = SEL_POP.sel === sel; closeSelPop(); if (same) { e.preventDefault(); return; } }
  if (!sel || sel.multiple || sel.disabled || sel.options.length <= SEL_SEARCH_MIN || sel.dataset.plain != null) return;
  e.preventDefault();
  sel.focus();
  openSelPop(sel);
}, true);
document.addEventListener("keydown", (e) => {   // Space or Alt+↓ on a long dropdown opens the searchable list too
  const sel = e.target.closest?.("select");
  if (!sel || sel.multiple || sel.options.length <= SEL_SEARCH_MIN || sel.dataset.plain != null) return;
  if (e.key === " " || (e.altKey && e.key === "ArrowDown")) { e.preventDefault(); openSelPop(sel); }
}, true);
window.addEventListener("scroll", (e) => { if (SEL_POP && !e.target.closest?.(".sel-pop")) closeSelPop(); }, true);
window.addEventListener("resize", closeSelPop);
// The project picker's search: typing keeps the projects that match (their folders open while searching).
document.addEventListener("input", (e) => {
  const q = e.target.closest?.(".pp-q");
  if (!q) return;
  const w = q.value.trim(), menu = q.closest(".pp-menu");
  filterShown(w, $$(".pp-item", menu), { into: menu });
  $$("details", menu).forEach((d) => { if (w) d.open = true; d.hidden = !!w && !$$(".pp-item", d).some((b) => !b.hidden); });
});
// A box at the start of a row of tag buttons: typing keeps only the tags that match (Enter picks the only one left).
const tagFind = (n) => n > 6 ? `<input type="search" class="tag-q" placeholder="Find a tag (${n})…" aria-label="Find a tag" data-nodirty>` : "";
document.addEventListener("input", (e) => {
  const q = e.target.closest?.(".tag-q");
  if (!q) return;
  filterShown(q.value, $$(".tog", q.parentElement).filter((b) => b.dataset.tftag || b.dataset.ipt), { text: (b) => b.dataset.tftag || b.dataset.ipt, box: (b) => b.closest(".tf-pair") || b, into: q.parentElement });   // ("All" always stays)
});
document.addEventListener("keydown", (e) => {
  const q = e.target.closest?.(".tag-q");
  if (!q || e.key !== "Enter") return;
  e.preventDefault();
  const left = $$(".tog", q.parentElement).filter((b) => !(b.closest(".tf-pair") || b).hidden && (b.dataset.tftag || b.dataset.ipt));
  if (left.length === 1) left[0].click();
});
