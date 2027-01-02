// ---- Menus that lead to a page (2027-01-02, the owner: "one list per menu, configs/lists/menu-<name>.json, in one shape …
// one shared reader arranges any menu, as plain functions that can be tested without a page"). A menu's list has, as it needs:
//   sections [{id, name}], groups [{id, section, name, picture, about, pages: [page ids]}], pages [{id, name, picture, about, tabs}].
// An add-on adds entries in its own resources/configs/lists/menu-<name>.json (they come joined, each with "from"): an entry may say
// "after" (the id it goes after) and, for a page, "group" (the group it joins). An entry without an id or a name is left out; one
// whose place isn't there goes last, under "More". What an entry opens, and the checks that hide one, stay in the page's code,
// found by the entry's id; each menu keeps its own look. These functions read only what they are given (src/test/frontend/menus.mjs).
const menuOk = (x) => !!x && typeof x === "object" && typeof x.id === "string" && x.id !== "" && typeof x.name === "string";
/** Entries in order: those without "after" as they come, then each with "after" right after that id (and after earlier ones
 *  placed there). One whose "after" isn't there goes last, marked more: true. Entries without an id or name are left out. */
function menuPlace(entries) {
  const list = (Array.isArray(entries) ? entries : []).filter(menuOk), out = list.filter((e) => !e.after), late = [];
  const placed = {};
  list.filter((e) => e.after).forEach((e) => {
    const anchor = placed[e.after] || e.after, at = out.findIndex((x) => x.id === anchor);
    if (at < 0) { late.push({ ...e, more: true }); return; }
    out.splice(at + 1, 0, e); placed[e.after] = e.id;
  });
  return out.concat(late);
}
/** The whole menu arranged: { sections: [{…, groups}], groups: [{…, pages: [page]}], pages: [page], more: [page] }. A group whose
 *  section isn't there goes in a last section "More"; a page no group names, when the menu has groups, goes in a last group "More". */
function menuArrange(list, moreName = "More") {
  list = list && typeof list === "object" ? list : {};
  const pages = menuPlace(list.pages), byId = Object.fromEntries(pages.map((p) => [p.id, p]));
  const sections = menuPlace(list.sections), secIds = new Set(sections.map((s) => s.id));
  const groups = menuPlace(list.groups).map((g) => ({ ...g, pages: [...new Set(Array.isArray(g.pages) ? g.pages : [])].map((id) => byId[id]).filter(Boolean) }));
  const gById = Object.fromEntries(groups.map((g) => [g.id, g]));
  pages.filter((p) => p.group).forEach((p) => {   // an add-on's page joins its group (after "after" when that page is in it)
    const g = gById[p.group]; if (!g || g.pages.includes(p)) return;
    const at = g.pages.findIndex((x) => x.id === p.after); if (at < 0) g.pages.push(p); else g.pages.splice(at + 1, 0, p);
  });
  const inGroup = new Set(groups.flatMap((g) => g.pages.map((p) => p.id)));
  const more = groups.length ? pages.filter((p) => !inGroup.has(p.id)) : [];
  const allGroups = more.length ? groups.concat([{ id: "more", name: moreName, pages: more, more: true }]) : groups;
  const out = sections.map((s) => ({ ...s, groups: allGroups.filter((g) => g.section === s.id) }));
  const lost = allGroups.filter((g) => sections.length && !secIds.has(g.section));
  if (lost.length) out.push({ id: "more", name: moreName, groups: lost, more: true });
  return { sections: out, groups: allGroups, pages, more };
}
/** One menu's list as the page got it (window.LISTS), arranged. */
const menuOf = (name) => menuArrange(LISTS_NOW()["menu-" + name]);
if (typeof module !== "undefined") module.exports = { menuOk, menuPlace, menuArrange };
