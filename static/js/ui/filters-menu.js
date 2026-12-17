// ---- One "Filters" button beside every page's search box (2026-12-17, owner).
// Whatever a page filters by (the status dropdown, tags, accuracy, show hidden, search by meaning) moves into one pop-up from
// this button: a row for each filter, and a filter with choices (tags, accuracy) opens its own list inside its row.
// The filters keep their own code and wiring; this only gathers them, after the page is drawn (page-titles.js calls it).
let FX_OPEN = false;
const FX_ROWS = [
  ["select.f-cfilter", "Show"],
  [".im-filter:not(.acc-filter)", "Tags"],
  [".acc-filter", "Accuracy"],
  ["label.check", "Hidden"],
  [".f-meaning", "Meaning"],
];
function filtersMenu() {
  const main = $("#main"); if (!main) return;
  const q = [...main.querySelectorAll(".f-q")].find((e) => !e.closest("dialog, details, .fx-menu"));
  if (!q) return;
  const scope = q.closest(".card") || main;
  const found = [];
  FX_ROWS.forEach(([sel, kind]) => scope.querySelectorAll(sel).forEach((el) => {
    if (el.closest(".fx-menu, dialog, .im-filter") && !el.matches(".im-filter")) return;
    if (el.closest(".fx-menu, dialog")) return;
    if (kind === "Hidden" && !/hidden/i.test(el.textContent)) return;
    found.push([el, kind]);
  }));
  let menu = scope.querySelector(".fx-menu");
  if (!found.length && !menu) return;
  if (!menu) {
    menu = document.createElement("details");
    menu.className = "fx-menu";
    menu.open = FX_OPEN;
    menu.innerHTML = `<summary data-tip="Filters" aria-label="Filters">${lineIcon("funnel", 17)}<span class="fx-n" hidden></span></summary><div class="fx-pop"></div>`;
    menu.addEventListener("toggle", () => { FX_OPEN = menu.open; });
  }
  const pop = menu.querySelector(".fx-pop");
  found.forEach(([el, kind]) => {
    const row = document.createElement("div");
    row.className = "fx-row fx-" + kind.toLowerCase();
    if (kind === "Show" || kind === "Hidden" || kind === "Meaning") row.dataset.fxl = kind === "Show" ? "Show" : "";
    if (kind === "Tags") { const s = el.querySelector("summary"); if (s) s.dataset.fxl = "Tags"; }
    row.append(el);
    pop.append(row);
  });
  // every row the same way: a plain outline picture, then its name (tags, accuracy, show hidden, by meaning, show)
  pop.querySelectorAll(".fx-show").forEach((r) => { if (!r.querySelector(".fx-ic")) r.insertAdjacentHTML("afterbegin", `<span class="fx-ic">${lineIcon("listshow", 17)}</span><span class="fx-lbl">Show</span>`); });
  pop.querySelectorAll(".fx-hidden label.check").forEach((l) => { if (!l.querySelector(".fx-ic")) l.insertAdjacentHTML("afterbegin", `<span class="fx-ic">${lineIcon("eye", 17)}</span>`); });
  pop.querySelectorAll(".f-meaning").forEach((b) => { if (!b.dataset.fxd) { b.dataset.fxd = "1"; b.className = "f-meaning"; b.innerHTML = `<span class="fx-ic">${lineIcon("compass", 17)}</span><span class="fx-lbl">By meaning</span>`; } });
  pop.querySelectorAll(".acc-filter > summary").forEach((sm) => {
    if (sm.dataset.fxd) return; sm.dataset.fxd = "1";
    const v = sm.querySelector("b")?.textContent.trim() || "Any";
    const clr = sm.querySelector(".af-clear");
    sm.innerHTML = `<span class="fx-ic">${lineIcon("target", 17)}</span><span class="fx-lbl">Accuracy</span><b class="fx-val">${v}</b><span class="tf-caret">▾</span>`;
    if (clr) sm.append(clr);
  });
  pop.querySelectorAll(".im-filter:not(.acc-filter) > summary").forEach((sm) => { if (!sm.querySelector(".fx-lbl")) { sm.querySelector(".tf-caret")?.remove(); sm.querySelectorAll(".tf-n,.tf-not-sum,.im-filter-clear").forEach((x) => (x.className += " fx-val")); sm.insertAdjacentHTML("beforeend", `<span class="tf-caret">▾</span>`); sm.dataset.fxl = ""; sm.querySelector("svg")?.insertAdjacentHTML("afterend", `<span class="fx-lbl">Tags</span>`); sm.querySelector("svg")?.classList.add("fx-ic"); } });
  if (q.nextElementSibling !== menu) q.after(menu);
  // how many are on: the badge on the button
  let n = 0;
  menu.querySelectorAll(".tf-n").forEach((b) => { n += Number(b.textContent) || 0; });
  menu.querySelectorAll(".tf-not-sum").forEach(() => { n += 1; });
  menu.querySelectorAll(".acc-filter summary b").forEach((b) => { if (b.textContent.trim() && b.textContent.trim() !== "Any") n += 1; });
  menu.querySelectorAll(".fx-hidden label.check input:checked").forEach(() => { n += 1; });
  menu.querySelectorAll(".f-meaning[aria-pressed='true']").forEach(() => { n += 1; });
  menu.querySelectorAll("select.f-cfilter").forEach((s) => { if (s.selectedIndex > 0) n += 1; });
  const badge = menu.querySelector(".fx-n"); badge.textContent = n; badge.hidden = !n;
}
document.addEventListener("mousedown", (e) => { document.querySelectorAll(".fx-menu[open]").forEach((m) => { if (!m.contains(e.target)) m.open = false; }); });
