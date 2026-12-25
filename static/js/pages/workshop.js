// ------------------------------------------------------------ The Workshop page (/workshop; 2026-12-25, owner)
// Every tool as a card, in the groups of WORKSHOP (js/ui/workshop-menu.js): press the card to open the tool, or one of its buttons to
// start that right away. A tool that isn't installed keeps its card and says who to ask for it.
function renderWorkshopPage() {
  const card = (t) => {
    const gone = wsMissing(t), words = wsStarts(t);
    return `<article class="wk-card ${gone ? "wk-gone" : ""}" data-tool="${esc(t.id)}">
      <span class="wk-pic" aria-hidden="true">${wsToolPic(t)}</span>
      <div class="wk-text"><h3><a class="wk-open" href="${esc(wsToolHref(t))}">${esc(t.name)}</a></h3><p>${esc(t.say)}</p></div>
      ${gone ? `<p class="wk-ask">Not installed. ${ADDON_ASK}</p>` : words.length ? `<div class="wk-does">${words.map((w) => `<button type="button" class="ghost small" data-does="${esc(w)}">${esc(w)}</button>`).join("")}</div>` : ""}</article>`;
  };
  $("#main").innerHTML = WORKSHOP.map(([group, tools]) => `<section class="wk-group" data-group="${esc(group)}" aria-label="${esc(group)}"><h2 class="wk-head">${esc(group)}</h2><div class="wk-grid">${tools.map(card).join("")}</div></section>`).join("");
  $("#main").querySelectorAll(".wk-card").forEach((c) => c.addEventListener("click", (e) => {
    if (e.metaKey || e.ctrlKey || e.shiftKey) return;   // ⌘-click: a new tab
    e.preventDefault(); e.stopPropagation();
    openWorkshopTool(c.dataset.tool, e.target.closest("[data-does]")?.dataset.does || "");
  }));
  if (WS.scrollTo) { const g = [...$("#main").querySelectorAll(".wk-group")].find((x) => x.dataset.group === WS.scrollTo); WS.scrollTo = ""; g?.scrollIntoView({ block: "start" }); }   // (the Add pop-ups' Workshop tab: at the Sound heading)
}

