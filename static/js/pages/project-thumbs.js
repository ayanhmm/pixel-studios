// ------------------------------------------------------------ A project's thumbnails, in its Branding tab (2026-12-21, owner)
// "in project item page, the thumbnail section is present in the default settings subtab. Remove it from here and move it to the
// branding subtab ... Just add it like a box below the branding box." The same choice as before (the template with each video's
// title, pictures from Catalog → Images in turn, or none), kept in the same project fields (thumb_mode, thumb_pool), with its own Save.
function thumbsBox(p) {
  const tmode = thumbModeOf(p), imgs = S.images || [];
  return `<div class="pd-box pj-thumbs" id="pj-thumbs">
    <div class="row between"><h3>Thumbnails</h3><span class="muted ep-hint" style="font-size:var(--size-small)">${tmode === "pool" ? `${(p.thumb_pool || []).length} pictures in turn` : tmode === "none" ? "YouTube picks" : "the project's template"}</span></div>
    <div class="muted" style="font-size:var(--size-small);margin-bottom:6px">For videos without a thumbnail of their own.</div>
    <div class="pd-modes">${[["template", "The template with each video's title (Edit project → YouTube)"], ["pool", "Pictures from Catalog → Images, in turn"], ["none", "None: YouTube picks one"]].map(([k, l]) =>
      `<label class="check" style="margin:0"><input type="radio" name="pd-tmode" value="${k}" ${tmode === k ? "checked" : ""}> ${l}</label>`).join("")}</div>
    <div class="img-pick pd-tpool" ${tmode === "pool" ? "" : "hidden"}>${imgs.length ? imgs.map((x) => `<button type="button" class="img-pick-b pd-img ${(p.thumb_pool || []).includes(x.id) ? "on" : ""}" data-img="${esc(x.id)}" data-tip="${esc(x.name)}"><img data-src="/${esc(x.url)}" alt=""></button>`).join("")
      : `<span class="muted" style="font-size:var(--size-small)">No pictures yet: add or make some in <a href="/library/images">Catalog → Images</a>.</span>`}</div>
    <div class="row" style="margin-top:10px"><button type="button" id="pj-thumbs-save" data-save disabled>Save thumbnails</button></div>
  </div>`;
}
function wireThumbsBox(p) {
  const box = $("#pj-thumbs");
  if (!box) return;
  const read = () => ({ thumb_mode: $("input[name=pd-tmode]:checked", box)?.value || "template", thumb_pool: $$(".pd-img.on", box).map((x) => x.dataset.img) });
  const dirty = savedCheck(read, $("#pj-thumbs-save"), box);
  box.addEventListener("change", (e) => { if (e.target.name === "pd-tmode") $(".pd-tpool", box).hidden = e.target.value !== "pool"; dirty(); });
  $$(".pd-img", box).forEach((b) => b.onclick = () => { b.classList.toggle("on"); dirty(); });
  $("#pj-thumbs-save").onclick = () => {
    box.classList.remove("dirty");
    const was = { thumb_mode: thumbModeOf(p), thumb_pool: p.thumb_pool ?? [] };
    editStep(`Changed the thumbnails of “${p.name}”`, "projects", { id: p.id, ...read() }, { id: p.id, ...was }, pagePath(), false).then(() => { dirty.start(); toast("Thumbnails saved"); }).catch(() => dirty());
  };
  dirty.start();
}
