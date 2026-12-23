// ------------------------------------------------------------ Workshop → Template editor: its own page (2026-12-21, owner)
// "workshop>templates editor should also have its own page with 2 top tabs, overview and templates desk, currently it leads to
// the catalog>templates page which is not what we require". The page has two tabs at the top:
//  - Overview (/template-editor): every template as a card (yours first) with search, sort and filters as on other Workshop pages,
//    ＋ New template, and a click on a card opens it on the desk;
//  - Templates desk (/template/<id>, the address it always had, so old links still work): the editor itself (save.js).
// Catalog → Templates stays as it is (its cards still open the desk).
const TPLED = { last: "" };   // the template the desk had last, so the Templates desk tab goes back to it
const onTemplateEditor = () => view.page === "template" || view.page === "template-editor";
function tplEditorTabs(on) {
  const desk = (on === "desk" ? view.reelId : "") || TPED.id || TPLED.last || "new";
  const tab = (k, l, href) => `<a role="tab" class="re-tab ${on === k ? "on" : ""}" aria-selected="${on === k}" ${on === k ? 'aria-current="page"' : ""} href="${href}" data-tple="${k}">${l}</a>`;
  return `<nav class="re-tabs sub-nav ws-tabs tple-tabs" role="tablist" aria-label="Template editor">${tab("overview", "Overview", addr("template-editor"))}${tab("desk", "Templates desk", addr("template", desk))}</nav>`;
}
function renderTemplateEditorHome() {
  const all = TPL().templates || [], mine = all.filter((t) => !t.builtin), built = all.filter((t) => t.builtin);
  const card = (t) => `<div class="tp-card tple-card" data-tple-open="${esc(t.id)}" tabindex="0" role="button" aria-label="Open ${esc(t.name)} on the desk">
      <div class="tp-card-body"><b class="tp-name">${esc(t.name)}</b>
        <div class="muted tp-note" data-ct="desc">${esc(t.note || "")}</div>
        <div class="tp-needs" data-ct="needs">Needs: ${esc(needsText(t.needs))}</div>
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${t.builtin ? "" : "ready"}" data-ct="creator">${t.builtin ? "built in" : "yours"}</span>${tpUsedBy(t.id).length ? `<span class="badge" data-ct="used">${tpUsedBy(t.id).length} project${tpUsedBy(t.id).length === 1 ? "" : "s"}</span>` : ""}${ctWhen(t)}</div></div></div>`;
  const list = workshopCards("template-editor", [...mine, ...built], { card,
    fields: [["desc", "Note"], ["needs", "What it needs"], ["creator", "Yours or built in"], ["used", "Projects using it"]],
    filters: { all: ["All", () => true], mine: ["Yours", (t) => !t.builtin], builtin: ["Built in", (t) => t.builtin] },
    textOf: (t) => [t.name, t.note, ...tplTagsOf(t)].filter(Boolean).join(" "),
    empty: "No templates yet: ＋ New template.", placeholder: "Search your templates…" });
  $("#main").innerHTML = tplEditorTabs("overview") + `<div class="card tple-home"><div class="row between"><h2 style="margin:0">🧩 Template editor</h2>
      <button type="button" class="tple-new" data-tip="Start a new template on the desk (from the story card; you change every part)">＋ New template</button></div>
    <div class="muted" style="font-size:12px;margin:4px 0 8px">A template is how a scene looks and moves: one block for each part (layout, background, characters, big text, captions, camera, transition, sound). Open one on the Templates desk to change it; built-in ones open to look at and duplicate.</div>
    ${list.html}</div>`;
  list.wire(renderTemplateEditorHome);
  const main = $("#main"), home = $(".tple-home", main);
  $(".tple-new", main).onclick = () => { TPED.id = ""; go("template", "new"); };
  const open = (el) => { const id = el?.dataset.tpleOpen; if (id) go("template", id); };
  home.addEventListener("click", (e) => { if (!e.target.closest("button, a, input, select, details")) open(e.target.closest("[data-tple-open]")); });
  home.addEventListener("keydown", (e) => { if ((e.key === "Enter" || e.key === " ") && e.target.matches?.("[data-tple-open]")) { e.preventDefault(); open(e.target); } });
}
