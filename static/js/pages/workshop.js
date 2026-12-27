// ------------------------------------------------------------ The Workshop page (/workshop; 2026-12-25, owner)
// Every tool as a card, in the groups of WORKSHOP (js/ui/workshop-menu.js): press the card to open the tool, or one of its buttons to
// start that right away. A tool that isn't installed keeps its card and says who to ask for it.
/** One card of the Workshop page, or of the Catalog's Browse all: does = its buttons, [[what a press names, words]]; gone: what to say when it isn't installed. */
const toolCard = ({ id, pic, href, name, say, does = [], gone = "" }) => `<article class="wk-card ${gone ? "wk-gone" : ""}" data-tool="${esc(id)}">
      <span class="wk-pic" aria-hidden="true">${pic}</span>
      <div class="wk-text"><h3><a class="wk-open" href="${esc(href)}">${esc(name)}</a></h3><p>${esc(say)}</p></div>
      ${gone ? `<p class="wk-ask">${gone}</p>` : does.length ? `<div class="wk-does">${does.map(([k, w]) => `<button type="button" class="ghost small" data-does="${esc(k)}">${esc(w)}</button>`).join("")}</div>` : ""}</article>`;
function renderWorkshopPage() {
  const card = (t) => toolCard({ id: t.id, pic: wsToolPic(t), href: wsToolHref(t), name: t.name, say: t.say, does: wsStarts(t).map((w) => [w, w]), gone: wsMissing(t) ? `Not installed. ${ADDON_ASK}` : "" });
  $("#main").innerHTML = WORKSHOP.map(([group, tools]) => `<section class="wk-group" data-group="${esc(group)}" aria-label="${esc(group)}"><h2 class="wk-head">${esc(group)}</h2><div class="wk-grid">${tools.map(card).join("")}</div></section>`).join("");
  $("#main").querySelectorAll(".wk-card").forEach((c) => c.addEventListener("click", (e) => {
    if (e.metaKey || e.ctrlKey || e.shiftKey) return;   // ⌘-click: a new tab
    e.preventDefault(); e.stopPropagation();
    openWorkshopTool(c.dataset.tool, e.target.closest("[data-does]")?.dataset.does || "");
  }));
  if (WS.scrollTo) { const g = [...$("#main").querySelectorAll(".wk-group")].find((x) => x.dataset.group === WS.scrollTo); WS.scrollTo = ""; g?.scrollIntoView({ block: "start" }); }   // (the Add pop-ups' Workshop tab: at the Sound heading)
}

