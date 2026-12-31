// ---- The scene's tools: cards side by side under the video, the open one across the page below them (2026-12-31, owner: the two
// folding bars "touch" and "i dont like how this particular ui appears"; then "lets do b, and put audio bridge too there only").
// On a scene: Template editor, Voice studio, then the add-ons' sections (addon-strips.js: Audio bridge). On the Final video: Film
// editor, then the add-ons'. Each tool is still a <details> with its own id, so what opens one, keeps it open (KEEP_OPEN) or draws
// it once it is open (lazySection) works as before; its card stands in for its summary. One is open at a time, all closed at first.
// A tool: {id, icon (line-icons.js), name, state (short: what this scene has now), todo (nothing there yet), help ("" or a "?"), body}.
function sceneTools(tools) {
  const list = tools.filter(Boolean), here = [...KEEP_OPEN].filter((id) => list.some((t) => t.id === id)), open = here.pop();
  here.forEach((id) => KEEP_OPEN.delete(id));   // only the one opened last
  if (!list.length) return "";
  return `<div class="re-tools"><div class="re-tool-cards">${list.map((t) => `<div class="re-tool"><button type="button" class="re-tool-b" data-tool="${esc(t.id)}" aria-controls="${esc(t.id)}" aria-expanded="${t.id === open}">
      <span class="re-tool-ic">${lineIcon(t.icon, 22)}</span><span class="re-tool-t"><b>${esc(t.name)}</b><span class="re-tool-s ${t.todo ? "todo" : ""}">${esc(t.state)}</span></span></button>${t.help || ""}</div>`).join("")}</div>
    ${list.map((t) => `<details class="pd-sec re-sec-box ${t.cls || ""}" id="${esc(t.id)}"><summary>${esc(t.name)}</summary>${t.body}</details>`).join("")}</div>`;
}
function wireSceneTools(root = $("#main .re-tools")) {
  if (!root) return;
  const secs = $$(":scope > details", root), card = (d) => $(`[data-tool="${d.id}"]`, root);
  $$("[data-tool]", root).forEach((b) => b.addEventListener("click", () => { const d = secs.find((x) => x.id === b.dataset.tool); d.open = !d.open; }));
  secs.forEach((d) => d.addEventListener("toggle", () => {
    card(d).setAttribute("aria-expanded", d.open);
    if (d.open) secs.forEach((x) => { if (x !== d) x.open = false; });
  }));
}
