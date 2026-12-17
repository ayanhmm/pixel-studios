// ---- the left menu's layout: what's where, in order, as the server keeps it
const layoutNow = () => ({ folders: projectFolders(), items: S.projects.map((p) => ({ id: p.id, folder: folderOf(p) })) });
async function applyLayout(lay) {
  const byId = new Map(S.projects.map((p) => [p.id, p]));
  const back = { projects: S.projects.slice(), folders: S.folders, in: S.projects.map((p) => [p, p.folder]) };   // (code review 2026-12-08 #46) a refused move goes back
  S.projects = lay.items.filter((it) => byId.has(it.id)).map((it) => { const p = byId.get(it.id); p.folder = it.folder; return p; });   // show it at once
  S.folders = lay.folders;
  renderSidebar(); if (view.page === "projects") renderProjectsPage();
  try { await edit("projects/layout", { ...lay, items: lay.items.filter((it) => byId.has(it.id)) }); }
  catch (e) { S.projects = back.projects; back.in.forEach(([p, f]) => { p.folder = f; }); S.folders = back.folders; renderSidebar(); if (view.page === "projects") renderProjectsPage(); throw e; }
}
async function saveLayout(lay, label = "Changed the order in the left menu") {
  const before = layoutNow();
  await act(label, () => applyLayout(lay), () => applyLayout(before), "").catch(() => {});
}
function moveProject(pid, folder, beforeId) {   // beforeId: put it before that project; null: at the end of the folder
  const lay = layoutNow();
  const at = lay.items.findIndex((i) => i.id === pid);
  if (at < 0) return;
  const [it] = lay.items.splice(at, 1);
  it.folder = folder;
  let idx = beforeId ? lay.items.findIndex((i) => i.id === beforeId) : -1;
  if (idx < 0) { idx = lay.items.length; lay.items.forEach((i, n) => { if (i.folder === folder) idx = n + 1; }); }
  lay.items.splice(idx, 0, it);
  if (folder && !lay.folders.includes(folder)) lay.folders.push(folder);
  if (folder) SIDE_OPEN["folder:" + folder] = true;   // show where it went
  savePrefs();
  const name = projectOf(pid)?.name, was = folderOf(projectOf(pid) || {});
  saveLayout(lay, was === folder ? `Moved “${name}” in the left menu` : folder ? `Moved “${name}” into the folder “${folder}”` : `Took “${name}” out of the folder “${was}”`);
}
function renamePath(lay, from, to) {   // a folder and everything inside it get the new path
  const swap = (f) => f === from ? to : f.startsWith(from + "/") ? to + f.slice(from.length) : f;
  lay.folders = lay.folders.map(swap).filter((f, n, a) => a.indexOf(f) === n);
  lay.items.forEach((i) => { i.folder = swap(i.folder || ""); });
}
function moveFolder(name, target, where) {   // where: "before" | "after" | "into"
  if (target === name || target.startsWith(name + "/")) return;   // never into itself
  const lay = layoutNow();
  const to = (where === "into" ? target : folderParent(target)) ? `${where === "into" ? target : folderParent(target)}/${folderName(name)}` : folderName(name);
  if (to !== name && lay.folders.includes(to)) return toast(`There's already a folder “${folderLabel(to)}”.`);
  renamePath(lay, name, to);
  if (where !== "into") {   // its place among the folders
    lay.folders = lay.folders.filter((f) => f !== to);
    const idx = lay.folders.indexOf(target);
    lay.folders.splice(idx < 0 ? lay.folders.length : idx + (where === "after" ? 1 : 0), 0, to);
  } else SIDE_OPEN["folder:" + target] = true;
  savePrefs();
  saveLayout(lay, where === "into" ? `Moved the folder “${folderName(name)}” into “${folderLabel(target)}”` : `Moved the folder “${folderLabel(name)}”`);
}
function folderDialog(old = "", parent = "") {   // old: rename that folder; parent: a new folder inside that one
  const inside = old ? folderParent(old) : parent, full = (nm) => inside ? `${inside}/${nm}` : nm;
  nameDialog({ title: old ? "Rename folder" : inside ? `New folder in “${folderLabel(inside)}”` : "New folder", max: 60, ok: old ? "Rename" : "Create folder", old: old ? folderName(old) : "",
    note: "Folders group projects in the left menu, and can hold folders of their own. Drag projects into it, or pick it in <b>Edit project → Folder</b>.",
    validate: (nm) => nm.includes("/") ? "A folder's name can't have a / in it." : layoutNow().folders.includes(full(nm)) ? `There's already a folder “${folderLabel(full(nm))}”.` : "",
    save: async (nm) => {   // saveLayout keeps an undo step (the layout as it was)
      const name = full(nm), lay = layoutNow();
      if (old) renamePath(lay, old, name);
      else lay.folders.push(name);
      Object.assign(SIDE_OPEN, { projects: true, ["folder:" + name]: true, ...(inside ? { ["folder:" + inside]: true } : {}) });
      savePrefs();
      await saveLayout(lay, old ? `Renamed the folder “${folderLabel(old)}” to “${nm}”` : `Made the folder “${folderLabel(name)}”`);
      return true;
    } });
}
async function removeFolder(name) {   // what's in it (projects and folders) moves up one level; nothing is deleted
  const n = S.projects.filter((p) => inFolderTree(p, name)).length, up = folderParent(name);
  if (n && !confirm(`Remove the folder "${folderLabel(name)}"? What's in it (${n} project${n === 1 ? "" : "s"}) moves ${up ? `into “${folderLabel(up)}”` : "to the top of the menu"}; nothing is deleted.`)) return;
  const lay = layoutNow();
  const lift = (f) => f === name ? up : f.startsWith(name + "/") ? (up ? up + "/" : "") + f.slice(name.length + 1) : f;
  lay.items.forEach((i) => { i.folder = lift(i.folder || ""); });
  lay.folders = lay.folders.filter((f) => f !== name).map(lift).filter((f, k, a) => f && a.indexOf(f) === k);
  await saveLayout(lay, `Removed the folder “${folderLabel(name)}”`);
}

// ---- drag and drop in the left menu
let DRAG = null;   // {type: "project" | "folder", id}
function dropTarget(e) {
  if (!DRAG) return null;
  const half = (el) => e.clientY > el.getBoundingClientRect().top + el.getBoundingClientRect().height / 2;
  if (DRAG.type === "folder") {
    const sum = e.target.closest(".side-folder > summary");
    const name = sum?.parentElement.dataset.folder;
    if (!sum || name === DRAG.id) return null;
    if (name.startsWith(DRAG.id + "/")) return null;   // never into its own sub-folder
    const r = sum.getBoundingClientRect(), y = (e.clientY - r.top) / r.height, where = y < 0.3 ? "before" : y > 0.7 ? "after" : "into";
    return { el: sum, cls: where === "into" ? "drop-into" : where === "after" ? "drop-after" : "drop-before", apply: () => moveFolder(DRAG.id, name, where) };
  }
  const item = e.target.closest("[data-pid]");
  if (item) {
    if (item.dataset.pid === DRAG.id) return null;
    const p = projectOf(item.dataset.pid), after = half(item);
    const list = S.projects.filter((x) => folderOf(x) === folderOf(p) && x.id !== DRAG.id);
    const next = after ? list[list.findIndex((x) => x.id === p.id) + 1] : p;
    return { el: item, cls: after ? "drop-after" : "drop-before", apply: () => moveProject(DRAG.id, folderOf(p), next ? next.id : null) };
  }
  const sum = e.target.closest(".side-folder > summary, .folder-empty");
  if (sum) {
    const name = sum.closest(".side-folder").dataset.folder;
    return { el: sum, cls: "drop-into", apply: () => moveProject(DRAG.id, name, null) };
  }
  const top = e.target.closest(".drop-top");
  if (top) return { el: top, cls: "drop-into", apply: () => moveProject(DRAG.id, "", null) };
  return null;
}
const clearDropMarks = () => $$("#main .drop-before, #main .drop-after, #main .drop-into").forEach((x) => x.classList.remove("drop-before", "drop-after", "drop-into"));
{
  const side = $("#main");   // the project tree is on the Projects page now (2026-12-17)
  side.addEventListener("dragstart", (e) => {
    const item = e.target.closest?.("[data-pid]"), sum = e.target.closest?.(".side-folder > summary");
    if (item) DRAG = { type: "project", id: item.dataset.pid };
    else if (sum) DRAG = { type: "folder", id: sum.parentElement.dataset.folder };
    else return;
    e.dataTransfer.effectAllowed = "move";
    e.dataTransfer.setData("text/plain", DRAG.id);
    hideTip();
    requestAnimationFrame(() => { side.classList.add("dragging", "dragging-" + DRAG?.type); (item || sum)?.classList.add("drag-src"); });
  });
  side.addEventListener("dragover", (e) => {
    const t = dropTarget(e);
    clearDropMarks();
    if (!t) return;
    e.preventDefault();
    e.dataTransfer.dropEffect = "move";
    t.el.classList.add(t.cls);
  });
  side.addEventListener("drop", (e) => {
    const t = dropTarget(e);
    if (!t) return;
    e.preventDefault();
    t.apply();
  });
  side.addEventListener("dragend", () => {
    DRAG = null;
    side.classList.remove("dragging", "dragging-project", "dragging-folder");
    clearDropMarks();
    if (renderSidebar.pending) { renderSidebar.pending = false; renderSidebar(); if (view.page === "projects") renderProjectsPage(); }
    else $$("#main .drag-src").forEach((x) => x.classList.remove("drag-src"));
  });
}

