// The shared reader of the menus that lead to a page (static/js/core/menus.js): plain functions, no page. Run by the unit tests
// (MenuGuidesTest) with node: moving, reordering and regrouping in the data, an add-on's entries, and entries with no valid place.
import { createRequire } from "module";
import assert from "assert/strict";
import { fileURLToPath } from "url";
import path from "path";
const require = createRequire(import.meta.url);
const here = path.dirname(fileURLToPath(import.meta.url));
globalThis.LISTS_NOW = () => ({});
const { menuPlace, menuArrange } = require(path.join(here, "../../../static/js/core/menus.js"));
const ids = (xs) => xs.map((x) => x.id);

// order as written; an entry without an id or a name is left out
assert.deepEqual(ids(menuPlace([{ id: "a", name: "A" }, { id: "b" }, { name: "C" }, { id: "d", name: "D" }])), ["a", "d"]);
// reordering in the data reorders the menu
assert.deepEqual(ids(menuPlace([{ id: "d", name: "D" }, { id: "a", name: "A" }])), ["d", "a"]);
// an add-on's entries go after the one they name, in the order they come; one whose place isn't there goes last, marked more
const placed = menuPlace([{ id: "a", name: "A" }, { id: "b", name: "B" }, { id: "x", name: "X", after: "a" }, { id: "y", name: "Y", after: "a" }, { id: "z", name: "Z", after: "nope" }]);
assert.deepEqual(ids(placed), ["a", "x", "y", "b", "z"]);
assert.equal(placed[4].more, true);

// sections, groups and pages
const list = { sections: [{ id: "s1", name: "One" }, { id: "s2", name: "Two" }],
  groups: [{ id: "g1", section: "s1", name: "G1", pages: ["p1", "p2", "gone"] }, { id: "g2", section: "s2", name: "G2", pages: ["p3"] }, { id: "g3", section: "lost", name: "G3", pages: [] }],
  pages: [{ id: "p1", name: "P1" }, { id: "p2", name: "P2" }, { id: "p3", name: "P3" }, { id: "p4", name: "P4" }, { id: "p5", name: "P5", group: "g2", after: "p9" }, { id: "p6", name: "P6", group: "g1", after: "p1" }] };
const m = menuArrange(list);
assert.deepEqual(ids(m.sections), ["s1", "s2", "more"]);
assert.deepEqual(ids(m.sections[0].groups[0].pages), ["p1", "p6", "p2"]);   // an add-on's page joins its group after the one it names; a missing page is left out
assert.deepEqual(ids(m.sections[1].groups.find((g) => g.id === "g2").pages), ["p3", "p5"]);   // after a page the group hasn't got: last in the group
assert.deepEqual(ids(m.sections[2].groups), ["g3", "more"]);   // a group whose section isn't there, and the pages no group names, go under More
assert.deepEqual(ids(m.groups.find((g) => g.id === "more").pages), ["p4"]);
// regrouping in the data moves a page
const moved = menuArrange({ ...list, groups: [{ ...list.groups[0], pages: ["p2"] }, { ...list.groups[1], pages: ["p3", "p1"] }] });
assert.deepEqual(ids(moved.groups.find((g) => g.id === "g2").pages), ["p3", "p1", "p5"]);
// a menu of pages alone has no More group; a missing or broken list gives an empty menu
assert.deepEqual(menuArrange({ pages: [{ id: "a", name: "A" }] }).more, []);
assert.deepEqual(menuArrange(null).pages, []);
console.log("menus: ok");
