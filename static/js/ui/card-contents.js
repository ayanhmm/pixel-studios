// ---- "Contents": what a page's cards show (2026-12-18, owner).
// A button beside Filters and Sort, on every page whose cards are listed in CARD_FIELDS. It opens a list of the parts a card can
// show (Movements: description, tags, movable parts, number of steps, who made it, 2D or 3D); tick or untick them. The name is
// always shown. A page marks its card list with data-ct-page="<page>" and each part with data-ct="<part>"; what is hidden is
// one small style sheet (no redraw, nothing flickers), kept in prefs.cardFields. Add-ons can add a page with cardFields(page, fields).
// A page's cards can carry ctWhen(item) (created time) and mark their picture data-ct="preview".
// (2026-12-19, owner) a card with a picture or a thumbnail can hide it too ("preview"), and every page can show when each card
// was made ("created", off at first: a third item true means a part starts hidden until it is ticked).
const CT_PREVIEW = ["preview", "Preview"], CT_CREATED = ["created", "Created time", true];
const CARD_FIELDS = {
  movements: [["desc", "Description"], ["tags", "Tags"], ["parts", "Movable aspects"], ["steps", "Number of steps"], ["creator", "Made by (built in or yours)"], ["type", "2D or 3D"], CT_CREATED],
  poses: [["desc", "Description"], ["tags", "Tags"], ["parts", "Joints it sets"], ["creator", "Made by (built in or yours)"], ["type", "2D or 3D"], CT_CREATED],
  aspects: [["id", "Id in drawings (ps-…)"], ["desc", "Description"], ["tags", "Tags"], ["positions", "Positions"], ["creator", "Made by (built in or yours)"], CT_CREATED],
  templates: [["desc", "Description"], ["tags", "Tags"], ["needs", "What it needs"], ["creator", "Made by (built in or yours)"], ["used", "Projects using it"], CT_CREATED],
  blocks: [["desc", "Description"], ["tags", "Tags"], ["creator", "Made by (built in or yours)"], CT_CREATED],
  deliveries: [["desc", "How it is said"], ["sound", "Its sound"], ["tags", "Tags"], ["creator", "Made by (built in or yours)"], CT_CREATED],
  "voice-samples": [["desc", "Who speaks and how they sound"], ["variants", "Its variants"], ["tags", "Tags"], ["length", "Language and length"], CT_CREATED],
  images: [CT_PREVIEW, ["tags", "Tags"], ["source", "Kind and source"], ["accuracy", "Accuracy score"], ["variants", "Variants"], ["warnings", "Alerts"], CT_CREATED],
  videos: [CT_PREVIEW, ["length", "Length"], ["tags", "Tags"], ["source", "Quality, size and source"], ["accuracy", "Accuracy score"], ["warnings", "Alerts"], CT_CREATED],
  audio: [["kind", "Kind"], ["length", "Length"], ["tags", "Tags"], ["licence", "Licence and credit"], ["accuracy", "Accuracy score"], ["warnings", "Alerts"], CT_CREATED],
  watermarks: [CT_PREVIEW, ["details", "Font, style and places"], ["folder", "Folder menu"], CT_CREATED],
  captions: [["text", "The text"], ["tags", "Tags"], ["example", "Example badge"], CT_CREATED],
  hashtags: [["text", "The hashtags"], ["tags", "Tags"], ["example", "Example badge"], CT_CREATED],
  // (2026-12-24, owner) every page with Filters and Sort has Contents: the Prompts pages and the idea board
  instructions: [["text", "The instruction"], ["sub", "Status, who suggested it and date"], CT_CREATED],
  styles: [["text", "How it's done"], ["sub", "Who picked it and date"], CT_CREATED],
  guides: [["text", "The guide"], ["sub", "When to read it and date"], CT_CREATED],
  ideas: [["pics", "Pictures"], ["text", "The notes"], ["sub", "Videos, pictures and date"], CT_CREATED],
  // (2026-12-19, owner) a project's videos and All generations: the video cards
  generations: [CT_PREVIEW, ["project", "Project (All generations)"], ["clips", "Clips, ready and length"], ["status", "Status and where it's posted"], ["actions", "Buttons (open project, export, edit)"], CT_CREATED],
};
function cardFields(page, fields) { CARD_FIELDS[page] = fields; ctStyle(); }
// what is turned off on a page: what was saved (true off, false on), else each part's own start (off for a third item true)
// (2026-12-21) with the parts every card can show (CT_EXTRA, ui/menu-options.js, loaded after this file)
const ctAllFields = (page) => (typeof ctFieldsOf === "function" ? ctFieldsOf(page) : CARD_FIELDS[page] || []);
const ctOff = (page) => ({ ...Object.fromEntries(ctAllFields(page).filter((f) => f[2]).map(([f]) => [f, true])), ...((prefs.cardFields || {})[page] || {}) });
// (2026-12-19, owner) "Created time" on a card: when it was made, as a short date (nothing when the item has no date: a built-in one)
// (2026-12-21) …followed by the parts every card can show (id, last change, file size…: hidden until ticked; ui/menu-options.js)
const ctWhen = (x) => { const w = lsWhen(x); return (w && !isNaN(new Date(w)) ? `<span class="muted ct-when" data-ct="created" data-tip="Created ${esc(new Date(w).toLocaleString())}">Created ${esc(fmtDate(w))}</span>` : "") + (typeof ctExtraHtml === "function" ? ctExtraHtml(x) : ""); };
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
  const page = list.dataset.ctPage, fields = ctAllFields(page).filter(([f]) => typeof ctShownInMenu !== "function" || ctShownInMenu(page, f));   // (2026-12-21) the parts shown in Site Settings → Page menus
  let menu = main.querySelector(".ct-menu");
  const sig = page + ":" + fields.map(([f]) => f).join(",");
  if (menu && menu.dataset.sig === sig) return;
  menu?.remove();
  menu = document.createElement("details");
  menu.className = "ct-menu"; menu.dataset.page = page; menu.dataset.sig = sig;
  const off = ctOff(page);
  menu.innerHTML = `<summary aria-label="Contents" data-tip="Contents: what each card shows">${lineIcon("contents", 17)}</summary><div class="ct-pop" role="group" aria-label="What each card shows">
    <label class="ct-opt ct-fixed" data-tip="A card always shows its name"><input type="checkbox" checked disabled> Name <span class="muted">always</span></label>
    ${fields.map(([f, l]) => `<label class="ct-opt"><input type="checkbox" data-ctf="${esc(f)}" ${off[f] ? "" : "checked"}> ${esc(l)}</label>`).join("")}
    <button type="button" class="ct-all">Show everything</button></div>`;
  // every part is saved, on (false) or off (true), so a part that starts hidden stays shown once ticked
  const save = () => { prefs.cardFields = { ...(prefs.cardFields || {}), [page]: { ...ctOff(page), ...Object.fromEntries([...menu.querySelectorAll("[data-ctf]")].map((c) => [c.dataset.ctf, !c.checked])) } }; savePrefs(); ctStyle(); };   // (2026-12-21) parts not in the menu keep what they were
  menu.addEventListener("change", (e) => { if (e.target.matches("[data-ctf]")) save(); });
  menu.querySelector(".ct-all").onclick = () => { menu.querySelectorAll("[data-ctf]").forEach((c) => { c.checked = true; }); save(); };
  // beside Sort, else beside Filters, else after the search box: the search box of the list's own part of the page (2026-12-19:
  // a project's videos sit in one of its tabs, each drawn at once and shown in turn)
  let box = list.parentElement;
  while (box && box !== main && !box.querySelector(".f-q")) box = box.parentElement;
  const q = [...(box || main).querySelectorAll(".f-q")].find((e) => !e.closest("dialog, details, .fx-menu"));
  const row = q?.parentElement;
  const after = row && ([...row.querySelectorAll(":scope > .sx-menu")].pop() || row.querySelector(":scope > .fx-menu") || q);
  if (after) after.after(menu); else list.before(menu);
}
document.addEventListener("mousedown", (e) => { document.querySelectorAll(".ct-menu[open]").forEach((m) => { if (!m.contains(e.target)) m.open = false; }); });
