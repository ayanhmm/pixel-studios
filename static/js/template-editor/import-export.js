// ---- Import and export a template as a file (2026-12-21, owner: "on the templates desk, in the top menu where we have delete, save
// template or close options, add import template and export template options as well").
// ⬇ Export saves what the desk shows (saved or not, a built-in one too) as "<name>.template.json". ⬆ Import reads such a file and opens
// it on the desk as a new template, not saved yet: Save template keeps it (it gets its own id then; nothing that is here is replaced).
// The file names the pictures, sounds and clips the template uses by their ids; on another Mac those the library doesn't have are
// simply missing from it, as for a template whose picture was deleted.
const TPL_FILE_KIND = "pixel-studios-template";
const TPL_FILE_FIELDS = ["name", "note", "instructions_own", "slots", "settings", "needs_own", "cast", "sfx", "elements", "bg_motion"];
function tplExportData(st) {
  const template = Object.fromEntries(TPL_FILE_FIELDS.filter((k) => st[k] !== undefined).map((k) => [k, JSON.parse(JSON.stringify(st[k]))]));
  return { kind: TPL_FILE_KIND, version: 1, exported: new Date().toISOString(), template };
}
const tplFileName = (name) => (String(name || "template").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "").slice(0, 60) || "template") + ".template.json";
function tplExport(st) {
  const blob = new Blob([JSON.stringify(tplExportData(st), null, 2)], { type: "application/json" });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob); a.download = tplFileName(st.name);
  document.body.append(a); a.click(); a.parentNode.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(a.href), 4000);
  toast(`Exported “${st.name}” as ${a.download}`);
}
// a file's text → the desk's state for a new template; a file that isn't a template says why (thrown)
function tplImportParse(text) {
  let d;
  try { d = JSON.parse(text); } catch { throw new Error("That file isn't a template file (it isn't JSON)."); }
  const t = d && d.kind === TPL_FILE_KIND ? d.template : d;   // a bare template object is taken too
  if (!t || typeof t !== "object" || !t.slots || typeof t.slots !== "object" || Array.isArray(t.slots)) throw new Error("That file isn't a template: it has no blocks (slots).");
  const obj = (v) => (v && typeof v === "object" && !Array.isArray(v) ? v : {}), arr = (v) => (Array.isArray(v) ? v : []);
  return { name: String(t.name || "Imported template").slice(0, 60), note: String(t.note || "").slice(0, 300), instructions_own: String(t.instructions_own || "").slice(0, 6000),
    slots: { ...t.slots }, settings: obj(t.settings), needs_own: obj(t.needs_own), cast: t.cast && typeof t.cast === "object" ? t.cast : null,
    sfx: arr(t.sfx), elements: arr(t.elements), bg_motion: arr(t.bg_motion) };
}
// open an imported template on the desk as a new one (the key "new~<a built-in>" is only where an empty new template starts from)
function tplOpenImported(st) {
  const key = "new~" + (TPL().templates.find((x) => x.builtin)?.id || TPL().templates[0]?.id || "story-card");
  Object.assign(TPED, { id: key, st, dirty: true }); delete TPED.lyUndo;
  if (view.page === "template" && view.reelId === key) renderTemplatePage(key); else go("template", key);
  toast(`Imported “${st.name}”: press Save template to keep it`);
}
function tplImportPick() {
  if (TPED.dirty && !confirm("Open a template from a file? Your changes to this one are not saved and will be lost.")) return;
  const inp = document.createElement("input");
  inp.type = "file"; inp.accept = ".json,application/json"; inp.hidden = true;
  inp.onchange = async () => {
    const f = inp.files?.[0]; inp.parentNode?.removeChild(inp); if (!f) return;
    try { tplOpenImported(tplImportParse(await f.text())); } catch (e) { toast(e.message || "That file couldn't be read."); }
  };
  document.body.append(inp); inp.click();
}
const tplFileButtons = () => `<button type="button" class="ghost small icon-only tp-import" data-tip="Import a template from a .template.json file: it opens here as a new template, saved when you press Save template" aria-label="Import template">⤓</button><button type="button" class="ghost small icon-only tp-export" data-tip="Export this template as a file you can keep or open on another Mac" aria-label="Export template">⤒</button>`;
function wireTplFileButtons(root, st) {
  $(".tp-import", root)?.addEventListener("click", tplImportPick);
  $(".tp-export", root)?.addEventListener("click", () => tplExport(st));
}
