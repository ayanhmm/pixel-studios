// ---- Folders down the left, the picked one's cards beside them (2026-12-26, owner: the Prompts, Concepts and Watermarks pages "not very
// good. Improve that"). One look for every page whose cards are kept in folders: Global Instructions, Creation style, Guides, Idea Board,
// AI Scripts, Watermarks. The page gives the folders and draws its own cards; the side menu, the heading, the empty states and dragging a
// card onto a folder are here. Style: styles/catalog/side-folders.css.

/** A folder's picture: a line icon on a tile of its colour. */
const folderPic = (icon, tone = "", size = 18) => `<span class="sf-pic" ${tone ? `style="--tone:${esc(tone)}"` : ""} aria-hidden="true">${lineIcon(icon, size)}</span>`;
/** Nothing here yet: a picture, what belongs here, and (button: [class, words]) how to start. */
const sfEmpty = ({ icon, title, text = "", button = null }) => `<div class="sf-empty">${folderPic(icon, "", 28)}<b>${title}</b>${text ? `<span>${text}</span>` : ""}${button ? `<button type="button" class="${button[0]}">${button[1]}</button>` : ""}</div>`;
const sfPicked = (key) => prefs[key + "Shelf"] || "";
const sfPick = (key, id) => { prefs[key + "Shelf"] = id; savePrefs(); };

/**
 * key: the page's name in what is remembered; page: its name for Contents (data-ct-page); all: {name, icon, lead, hint, acts}, the entry with every card;
 * folders: [{id, name, pic (html), acts (its buttons' html), hint, empty (html, for one with no cards)}]; items; folderOf(item) → a folder's id;
 * card(item) → html; none: the html when a search or a filter leaves nothing; foot: html under the menu; move(cardId, folderId): cards can be
 * dragged onto a folder (a card then carries draggable and data-sfcard).
 */
function sideFolders({ key, page, label = "Folders", all, folders, items, folderOf, card, none = "", foot = "", move = null }) {
  const inIt = (id) => items.filter((x) => folderOf(x) === id), cur = folders.find((f) => f.id === sfPicked(key)) || null, list = cur ? inIt(cur.id) : items, at = cur || all;
  const row = (id, name, pic, n) => `<button type="button" class="sf-item ${id === (cur?.id || "") ? "on" : ""} ${n ? "" : "none"}" data-sf="${esc(id)}" aria-pressed="${id === (cur?.id || "")}">${pic}<span class="sf-name">${esc(name)}</span><span class="sf-n">${n}</span></button>`;
  const html = `<div class="sf-wrap" data-sfkey="${esc(key)}"><nav class="sf-side" aria-label="${esc(label)}">${row("", all.name, folderPic(all.icon), items.length)}<div class="sf-line"></div>
      ${folders.map((f) => row(f.id, f.name, f.pic, inIt(f.id).length)).join("")}${foot}</nav>
    <section class="sf-main"><div class="sf-head" ${cur ? `data-folder="${esc(cur.id)}"` : ""}>${cur ? cur.pic : folderPic(all.icon)}<div class="sf-words"><h3>${esc(at.name)} <span class="muted">${at.hint ?? list.length}</span></h3>${at.lead ? `<div class="muted">${at.lead}</div>` : ""}</div>${at.acts ? `<span class="row sf-acts">${at.acts}</span>` : ""}</div>
      ${list.length ? `<div class="card-grid sf-cards" data-ct-page="${esc(page)}">${list.map(card).join("")}</div>` : (cur && cur.empty) || none || emptyBox()}</section></div>`;
  const wire = (redraw) => {
    const root = $(`.sf-wrap[data-sfkey="${CSS.escape(key)}"]`); if (!root) return;
    $$(".sf-item", root).forEach((b) => { b.onclick = () => { sfPick(key, b.dataset.sf); redraw(); $(`.sf-wrap .sf-item[data-sf="${CSS.escape(b.dataset.sf)}"]`)?.focus({ preventScroll: true }); }; });
    if (move) sfDragging(root, move);
  };
  return { html, wire, folder: cur?.id || "" };
}
/** The folders and folderOf of cards that belong to projects (in the rail's order; only the projects that have some), those without one last. */
function projectFoldersOf(items, projectId, restName, restIcon) {
  const of = (x) => projectOf(projectId(x)) ? projectId(x) : "none", used = new Set(items.map(of));
  return { folderOf: of, folders: [...S.projects.filter((p) => used.has(p.id)).map((p) => ({ id: p.id, name: p.name, pic: avatar(p, 24) })), ...(used.has("none") ? [{ id: "none", name: restName, pic: folderPic(restIcon, "#8a93a3") }] : [])] };
}
// a card dragged onto a folder of the menu ("" is the first entry: out of its folder)
function sfDragging(root, move) {
  const clear = () => $$(".drop-on, .dragging", root).forEach((x) => x.classList.remove("drop-on", "dragging")), over = (e) => e.dataTransfer.types.includes("text/x-sf") && e.target.closest?.(".sf-item");
  root.addEventListener("dragstart", (e) => { const c = e.target.closest?.("[data-sfcard]"); if (!c) return; e.dataTransfer.setData("text/x-sf", c.dataset.sfcard); e.dataTransfer.effectAllowed = "move"; c.classList.add("dragging"); hideTip(); });
  root.addEventListener("dragend", clear);
  root.addEventListener("dragover", (e) => { const f = over(e); $$(".drop-on", root).forEach((x) => x !== f && x.classList.remove("drop-on")); if (f) { e.preventDefault(); f.classList.add("drop-on"); } });
  root.addEventListener("drop", (e) => { const f = over(e); if (!f) return; e.preventDefault(); const id = e.dataTransfer.getData("text/x-sf"); clear(); move(id, f.dataset.sf); });
}
