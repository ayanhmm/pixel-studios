// ---- The chosen dialogue delivery's settings, for one scene (2026-12-30, owner: "similar to how when we chose any template card, we get options
// to alter their settings, that feature also be available in voice studio"). What is changed is kept on the scene (its `emotions`: {name: {what
// differs}}), over its video's and project's; the Catalog's card stays as it is. A scene whose lines are said in other ways has a button for each.
const DLV_AT = {};   // clip id → which of its deliveries is shown (not saved)
const dlvUsed = (c) => [...new Set([...(lineFollows(c) ? [c.emotion || "neutral"] : []), ...(c.lines || []).map((l) => (l.emotion || c.emotion || "neutral").toLowerCase())])];
function sceneDeliveryBox(r, c) {
  const table = emotionsOf(projectOf(r.project_id), r, c), all = dlvUsed(c).filter((n) => table[n]);
  if (!all.length) return "";
  const name = all.includes(DLV_AT[c.id]) ? DLV_AT[c.id] : all[0], own = !!c.emotions?.[name];
  return `<details class="pd-sec dl-scene" id="cs-dlv" data-name="${esc(name)}"><summary>Delivery settings <span class="ep-hint">${own ? "changed for this scene" : "as in the card"}</span> ${help("The chosen delivery's settings, changed for this scene only: the card in the Catalog stays as it is, and so do your other scenes. Lines of this scene said the same way follow them too. Make the voice again to hear them in the scene.")}</summary>
      ${all.length > 1 ? `<div class="row dl-names" role="group" aria-label="Which delivery" style="gap:6px;flex-wrap:wrap;margin-top:8px">${all.map((n) => `<button type="button" class="tog small" data-dn="${esc(n)}" aria-pressed="${n === name}">${esc(n)}</button>`).join("")}</div>` : ""}
      <div>${dlvFields(table[name], { rows: 3 })}</div>
      <div class="row" style="gap:8px;margin-top:10px">${dlvPlay(name)}<span class="muted grow" style="font-size:var(--size-small)">Hear a line with these settings</span><button type="button" class="ghost small dl-undo" ${own ? "" : "hidden"}>Back to the card's settings</button></div></details>`;
}
function wireSceneDelivery({ r, c, i, base, el }) {
  const box = $("#cs-dlv", el); if (!box) return;
  const name = box.dataset.name, under = emotionsOf(projectOf(r.project_id), r)[name] || DLV_PLAIN, stay = () => { KEEP_OPEN.add("cs-voice"); KEEP_OPEN.add("cs-dlv"); };
  const save = (row, what) => {   // only what differs from the card is kept
    const now = { ...(c.emotions || {}) }; if (Object.keys(row).length) now[name] = row; else delete now[name];
    stay();
    return editStep(`${what} “${name}” in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { emotions: now }, { emotions: c.emotions || {} }, pagePath(), false).catch(() => {});
  };
  dlvWire(box);
  box.addEventListener("change", (e) => { if (e.target.matches("[data-dl], .dl-about")) save(dlvDiffers(dlvRead(box), under), "Changed the delivery"); });
  $(".dl-undo", box).onclick = () => save({}, "Took back the card's settings of");
  $(".dl-play", box).onclick = (e) => dlvHear(e.currentTarget, name, dlvRead(box), { video: r.id });
  $$("[data-dn]", box).forEach((b) => b.onclick = () => { DLV_AT[c.id] = b.dataset.dn; stay(); render(); });
}
