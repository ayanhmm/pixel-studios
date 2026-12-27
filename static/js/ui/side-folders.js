// ---- Folders down the left, the picked one's cards beside them (2026-12-26, owner: the Prompts, Concepts and Watermarks pages "not very
// good. Improve that"). One look for every page whose cards are kept in folders: Global Instructions, Creation style, Guides, Idea Board,
// AI Scripts, Watermarks. The page gives the folders and draws its own cards; the side menu, the heading, the empty states and dragging a
// card onto a folder are here. Style: styles/catalog/side-folders.css.
// The column itself is sfColumn, made of sfRow and sfAdd: a page with a layout of its own beside it (the Dev test studio) draws its column with these.

/** A folder's picture: a line icon on a tile of its colour. */
const folderPic = (icon, tone = "", size = 18) => `<span class="sf-pic" ${tone ? `style="--tone:${esc(tone)}"` : ""} aria-hidden="true">${lineIcon(icon, size)}</span>`;
/** Nothing here yet: a picture, what belongs here, and (button: [class, words]) how to start. */
const sfEmpty = ({ icon, title, text = "", button = null }) => `<div class="sf-empty">${folderPic(icon, "", 28)}<b>${title}</b>${text ? `<span>${text}</span>` : ""}${button ? `<button type="button" class="${button[0]}">${button[1]}</button>` : ""}</div>`;
const sfPicked = (key) => prefs[key + "Shelf"] || "";
const sfPick = (key, id) => { prefs[key + "Shelf"] = id; savePrefs(); };

/**
 * One folder of the column. pic: its picture (folderPic); on: the picked one; none: nothing in it (its name is grey); href: a link instead of a button;
 * deep: how many folders it is inside; fold: "open" or "closed" when it has folders inside (an arrow at its right end, with foldAttrs); attrs: more attributes.
 */
function sfRow({ name, pic, on = false, none = false, href = "", deep = 0, fold = "", foldAttrs = "", attrs = "" }) {
  const cls = `class="sf-item ${on ? "on" : ""} ${none ? "none" : ""}"`, inside = `${pic}<span class="sf-name">${esc(name)}</span>`;
  const row = href ? `<a ${cls} href="${esc(href)}" ${on ? `aria-current="true"` : ""} ${attrs}>${inside}</a>` : `<button type="button" ${cls} aria-pressed="${on}" ${attrs}>${inside}</button>`;
  if (!deep && !fold) return row;
  return `<div class="sf-nest" style="--deep:${deep}">${row}${fold ? `<button type="button" class="sf-fold" aria-expanded="${fold === "open"}" aria-label="${fold === "open" ? "Close" : "Open"} ${esc(name)}" ${foldAttrs}><span class="chev"></span></button>` : ""}</div>`;
}
/** The column's last button: ＋ New topic, ＋ New folder… (icon: another picture, for a button that isn't "new"). */
const sfAdd = (words, attrs = "", icon = "plus") => `<button type="button" class="sf-item sf-add" ${attrs}><span class="sf-pic" aria-hidden="true">${lineIcon(icon, 16)}</span><span class="sf-name">${esc(words)}</span></button>`;
/** The column: the entry with everything, a line, the folders, then foot (sfAdd…). label: its name for a screen reader. */
const sfColumn = ({ label = "Folders", all, rows, foot = "" }) => `<nav class="sf-side" aria-label="${esc(label)}">${all}<div class="sf-line"></div>
      ${rows}${foot}</nav>`;

/**
 * key: the page's name in what is remembered; page: its name for Contents (data-ct-page); all: {name, icon, lead, hint, acts}, the entry with every card;
 * folders: [{id, name, pic (html), acts (its buttons' html), hint, empty (html, for one with no cards)}]; items; folderOf(item) → a folder's id;
 * card(item) → html; none: the html when a search or a filter leaves nothing; add: { name, go }, the column's last button (＋ New topic) and what it does; move(cardId, folderId): cards can be
 * dragged onto a folder (a card then carries draggable and data-sfcard).
 */
function sideFolders({ key, page, label = "Folders", all, folders, items, folderOf, card, none = "", add = null, move = null }) {
  const inIt = (id) => items.filter((x) => folderOf(x) === id), cur = folders.find((f) => f.id === sfPicked(key)) || null, list = cur ? inIt(cur.id) : items, at = cur || all;
  const row = (id, name, pic, n) => sfRow({ name, pic, on: id === (cur?.id || ""), none: !n, attrs: `data-sf="${esc(id)}"` });
  const html = `<div class="sf-wrap" data-sfkey="${esc(key)}">${sfColumn({ label, all: row("", all.name, folderPic(all.icon), items.length), rows: folders.map((f) => row(f.id, f.name, f.pic, inIt(f.id).length)).join(""), foot: add ? sfAdd(add.name) : "" })}
    <section class="sf-main"><div class="sf-head" ${cur ? `data-folder="${esc(cur.id)}"` : ""}>${cur ? cur.pic : folderPic(all.icon)}<div class="sf-words"><h3>${esc(at.name)}</h3>${at.lead ? `<div class="muted">${at.lead}</div>` : ""}</div>${at.acts ? `<span class="row sf-acts">${at.acts}</span>` : ""}</div>
      ${list.length ? `<div class="card-grid sf-cards" data-ct-page="${esc(page)}">${list.map(card).join("")}</div>` : (cur && cur.empty) || none || emptyBox()}</section></div>`;
  const wire = (redraw) => {
    const root = $(`.sf-wrap[data-sfkey="${CSS.escape(key)}"]`); if (!root) return;
    $$("[data-sf]", root).forEach((b) => { b.onclick = () => { sfPick(key, b.dataset.sf); redraw(); $(`.sf-wrap .sf-item[data-sf="${CSS.escape(b.dataset.sf)}"]`)?.focus({ preventScroll: true }); }; });
    const plus = $(".sf-add", root); if (plus) plus.onclick = add.go;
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
  const clear = () => $$(".drop-on, .dragging", root).forEach((x) => x.classList.remove("drop-on", "dragging")), over = (e) => e.dataTransfer.types.includes("text/x-sf") && e.target.closest?.("[data-sf]");
  root.addEventListener("dragstart", (e) => { const c = e.target.closest?.("[data-sfcard]"); if (!c) return; e.dataTransfer.setData("text/x-sf", c.dataset.sfcard); e.dataTransfer.effectAllowed = "move"; c.classList.add("dragging"); hideTip(); });
  root.addEventListener("dragend", clear);
  root.addEventListener("dragover", (e) => { const f = over(e); $$(".drop-on", root).forEach((x) => x !== f && x.classList.remove("drop-on")); if (f) { e.preventDefault(); f.classList.add("drop-on"); } });
  root.addEventListener("drop", (e) => { const f = over(e); if (!f) return; e.preventDefault(); const id = e.dataTransfer.getData("text/x-sf"); clear(); move(id, f.dataset.sf); });
}
