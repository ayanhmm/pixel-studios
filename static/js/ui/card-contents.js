// ---- "Contents": what a page's cards show (2026-12-18, owner).
// A button beside Filters and Sort, on every page whose cards are listed in CARD_FIELDS. It opens a list of the parts a card can
// show (Movements: description, tags, movable parts, number of steps, who made it, 2D or 3D); tick or untick them. The name is
// always shown. A page marks its card list with data-ct-page="<page>" and each part with data-ct="<part>"; what is hidden is
// one small style sheet (no redraw, nothing flickers), kept in prefs.cardFields. Add-ons can add a page with cardFields(page, fields).
const CARD_FIELDS = {
  movements: [["desc", "Description"], ["tags", "Tags"], ["parts", "Movable aspects"], ["steps", "Number of steps"], ["creator", "Made by (built in or yours)"], ["type", "2D or 3D"]],
  poses: [["desc", "Description"], ["tags", "Tags"], ["parts", "Joints it sets"], ["creator", "Made by (built in or yours)"], ["type", "2D or 3D"]],
  aspects: [["id", "Id in drawings (ps-…)"], ["desc", "Description"], ["tags", "Tags"], ["positions", "Positions"], ["creator", "Made by (built in or yours)"]],
  templates: [["desc", "Description"], ["tags", "Tags"], ["needs", "What it needs"], ["creator", "Made by (built in or yours)"], ["used", "Projects using it"]],
  blocks: [["desc", "Description"], ["tags", "Tags"], ["creator", "Made by (built in or yours)"]],
  images: [["tags", "Tags"], ["source", "Kind and source"], ["accuracy", "Accuracy score"], ["variants", "Variants"], ["warnings", "Warnings"]],
  videos: [["length", "Length"], ["tags", "Tags"], ["source", "Quality, size and source"], ["accuracy", "Accuracy score"]],
  audio: [["kind", "Kind"], ["length", "Length"], ["tags", "Tags"], ["licence", "Licence and credit"], ["accuracy", "Accuracy score"]],
  watermarks: [["details", "Font, style and places"], ["folder", "Folder menu"]],
  captions: [["text", "The text"], ["tags", "Tags"], ["example", "Example badge"]],
  hashtags: [["text", "The hashtags"], ["tags", "Tags"], ["example", "Example badge"]],
};
function cardFields(page, fields) { CARD_FIELDS[page] = fields; ctStyle(); }
const ctOff = (page) => (prefs.cardFields || {})[page] || {};
// the one style sheet that hides the parts turned off, for every page at once
function ctStyle() {
  let st = document.getElementById("ct-style");
  if (!st) { st = document.createElement("style"); st.id = "ct-style"; document.head.append(st); }
  st.textContent = Object.keys(CARD_FIELDS).flatMap((pg) => Object.entries(ctOff(pg)).filter(([, off]) => off)
    .map(([f]) => `[data-ct-page="${CSS.escape(pg)}"] [data-ct="${CSS.escape(f)}"] { display: none !important; }`)).join("\n");
}
ctStyle();
function contentsMenu() {
  const main = $("#main"); if (!main) return;
  const list = [...main.querySelectorAll("[data-ct-page]")].find((e) => !e.closest("dialog") && CARD_FIELDS[e.dataset.ctPage]);
  if (!list) return;
  const page = list.dataset.ctPage, fields = CARD_FIELDS[page];
  let menu = main.querySelector(".ct-menu");
  if (menu && menu.dataset.page === page) return;
  menu?.remove();
  menu = document.createElement("details");
  menu.className = "ct-menu"; menu.dataset.page = page;
  const off = ctOff(page);
  menu.innerHTML = `<summary aria-label="Contents" data-tip="Contents: what each card shows">${lineIcon("contents", 17)}</summary><div class="ct-pop" role="group" aria-label="What each card shows">
    <label class="ct-opt ct-fixed" data-tip="A card always shows its name"><input type="checkbox" checked disabled> Name <span class="muted">always</span></label>
    ${fields.map(([f, l]) => `<label class="ct-opt"><input type="checkbox" data-ctf="${esc(f)}" ${off[f] ? "" : "checked"}> ${esc(l)}</label>`).join("")}
    <button type="button" class="ct-all">Show everything</button></div>`;
  const save = () => { prefs.cardFields = { ...(prefs.cardFields || {}), [page]: Object.fromEntries([...menu.querySelectorAll("[data-ctf]")].filter((c) => !c.checked).map((c) => [c.dataset.ctf, true])) }; savePrefs(); ctStyle(); };
  menu.addEventListener("change", (e) => { if (e.target.matches("[data-ctf]")) save(); });
  menu.querySelector(".ct-all").onclick = () => { menu.querySelectorAll("[data-ctf]").forEach((c) => { c.checked = true; }); save(); };
  // beside Sort, else beside Filters, else after the search box
  const q = [...main.querySelectorAll(".f-q")].find((e) => !e.closest("dialog, details, .fx-menu"));
  const row = q?.parentElement;
  const after = row && ([...row.querySelectorAll(":scope > .sx-menu")].pop() || row.querySelector(":scope > .fx-menu") || q);
  if (after) after.after(menu); else list.before(menu);
}
document.addEventListener("mousedown", (e) => { document.querySelectorAll(".ct-menu[open]").forEach((m) => { if (!m.contains(e.target)) m.open = false; }); });
