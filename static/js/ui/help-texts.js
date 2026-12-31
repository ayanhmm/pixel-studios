// ---- Help texts: the words of every "?" (2026-12-31, the owner: "every "?" button on the site gets its words from help-text
// files instead of from page code, all of them follow one short, easy shape, and ⌘K can search them").
// The words live in static/help-texts/<area>.json (the studio's, one file per area of the site) and in each add-on's own
// help-texts file (named in its addon.json as "help_texts"). The studio sends them all in one script, /help-texts.js
// (HelpTextFiles.java), loaded right before this file, so they are here before the first page is drawn. An entry:
//   "clips-editor.timeline": { title, where, short, points?: [up to 3], more?, link?: {href, label}, go?: {page, run, say}, words? }
// How to write one: docs/creation-context/how-to-write-a-question-mark.md. help("clips-editor.timeline") draws its "?".
const HELP_TEXTS = {};   // id → the entry, with the file, area and add-on it came from
const HELP_TEXT_PROBLEMS = [];   // files that could not be read, ids found twice (the page checks and layout_guard read these)
for (const f of window.HELP_FILES || []) {
  if (f.error) { HELP_TEXT_PROBLEMS.push(`${f.file}: ${f.error}`); continue; }
  for (const [id, e] of Object.entries(f.texts || {})) {
    if (HELP_TEXTS[id]) { HELP_TEXT_PROBLEMS.push(`${id} is in ${HELP_TEXTS[id].file} and in ${f.file}`); continue; }
    HELP_TEXTS[id] = { ...e, id, file: f.file, area: f.area, addon: f.addon || "" };
  }
}
if (HELP_TEXT_PROBLEMS.length) console.warn("Help texts:", HELP_TEXT_PROBLEMS);
// An id is lower-case words joined by "-", in parts joined by "." (its area first): "clips-editor.timeline". Plain words
// never look like one, so help("Some words") still works as before (an add-on outside this repository keeps working).
const HELP_ID = /^[a-z0-9]+(?:-[a-z0-9]+)*(?:\.[a-z0-9]+(?:-[a-z0-9]+)*)+$/;
const isHelpId = (s) => typeof s === "string" && HELP_ID.test(s);
const helpEntry = (id) => (isHelpId(id) ? HELP_TEXTS[id] || null : null);
// Named blanks, such as {site}, take the values the page gives (help(id, { vals: { site } })). A value is always escaped;
// a blank with no value stays as it is (the checks fail on that).
const HELP_BLANK = /\{([a-z][a-z0-9_]*)\}/gi;
const helpFill = (s, vals = {}, html = true) => String(s ?? "").replace(HELP_BLANK, (m, k) => (vals && Object.hasOwn(vals, k) ? (html ? esc(vals[k]) : String(vals[k] ?? "")) : m));
// **bold** is the only formatting a text may hold: the text is escaped first, then bold is made, then the blanks are filled
// (so a value can never turn into markup, not even into bold).
const helpHtml = (s, vals) => helpFill(esc(String(s ?? "")).replace(/\*\*(.+?)\*\*/g, "<b>$1</b>"), vals, true);
const helpPlainLine = (s, vals) => helpFill(String(s ?? "").replace(/\*\*(.+?)\*\*/g, "$1"), vals, false);
// The whole entry as plain words: the "?"'s data-help (what older code and the checks read) and what search looks through.
function helpPlain(e, vals) {
  if (!e) return "";
  const pts = (e.points || []).map((p) => "• " + helpPlainLine(p, vals));
  return [helpPlainLine(e.short, vals), ...pts, e.more ? helpPlainLine(e.more, vals) : ""].filter(Boolean).join("\n");
}
// The entry drawn in the one shape: the first line in bold, up to three points, More (closed), then the guide link.
// Used by the "?" box (ui/help-button.js) and by ⌘K's Help answers (ui/command-palette.js). idp: a prefix for ids inside.
function helpShapeHtml(e, vals, { idp = "help" } = {}) {
  const pts = (e.points || []).filter(Boolean);
  const more = String(e.more || "").trim();
  const paras = more ? more.split(/\n\s*\n/).map((p) => `<p>${helpHtml(p.trim(), vals).replace(/\n/g, "<br>")}</p>`).join("") : "";
  return `<h2 class="help-t" id="${idp}-t">${helpHtml(e.title, vals)}</h2>`
    + `<div id="${idp}-d"><p class="help-short"><b>${helpHtml(e.short, vals)}</b></p>`
    + (pts.length ? `<ul class="help-points">${pts.map((p) => `<li>${helpHtml(p, vals)}</li>`).join("")}</ul>` : "") + `</div>`
    + (paras ? `<details class="help-more"><summary>More</summary><div class="help-more-in">${paras}</div></details>` : "");
}
// What a missing id says (a page that names an entry no file has: the checks fail on it; the person still gets a "?").
const HELP_MISSING = "There is no help text for this yet.";
