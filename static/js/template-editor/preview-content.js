// ---- The template page's Preview tab (2026-12-26): what this template's own preview shows, instead of the sample picture and words. ----
// A template made for 3D scenes shows one of them, a cooking template a kitchen. Only previews use it (tplSample, templates-ui/preview.js):
// a scene made with the template always shows its own pictures and words.
function tplPreviewPane(st, ro) {
  const p = st.preview || {}, im = p.place && imageOf(p.place), off = ro ? "disabled" : "";
  return `<div class="re-bpane tpe-pane" data-tpe="preview" ${TPED.btab === "preview" ? "" : "hidden"}>
    <div class="tp-needs-big tp-needs-ed" style="margin-top:8px">
      <label>Picture behind</label><div class="row" style="gap:8px;flex-wrap:wrap">${im ? `<img src="/${esc((im.preview_url || im.url).replace(/^\//, ""))}" alt="" class="tp-pw-pic">` : ""}<span>${im ? `${esc(im.name)}${im.scene3d ? ` <span class="muted">3D scene: it plays</span>` : ""}` : `<span class="muted">${p.place ? "That picture isn't in the library any more: the sample shows" : "The sample picture"}</span>`}</span>
        ${ro ? "" : `<button type="button" class="ghost small tp-pw-pick">${im ? "Choose another" : "Choose a picture"}</button>${p.place ? `<button type="button" class="ghost small tp-pw-none">Use the sample</button>` : ""}`}</div>
      <label>On-screen text</label><input class="tp-pw" data-k="text" maxlength="80" value="${esc(p.text || "")}" placeholder="${esc(SAMPLE.text)}" ${off}>
      <label>Spoken words</label><input class="tp-pw" data-k="narration" maxlength="300" value="${esc(p.narration || "")}" placeholder="${esc(SAMPLE.narration)}" ${off}></div>
    <div class="muted" style="font-size:var(--size-small);margin-top:6px">Only this template's preview shows these. Your scenes always use their own pictures and words.</div></div>`;
}
function wireTplPreviewPane(root, st, changed, redraw) {
  const set = (k, v) => { st.preview = { ...(st.preview || {}) }; if (v) st.preview[k] = v; else delete st.preview[k]; changed(); };
  $$(".tp-pw", root).forEach((i) => i.oninput = () => set(i.dataset.k, i.value.trim()));
  $(".tp-pw-none", root)?.addEventListener("click", () => { set("place", ""); redraw(); });
  $(".tp-pw-pick", root)?.addEventListener("click", async () => {
    const id = pickParts(await pickImage({ title: "Show in this template's preview", kind: "place" })).id;
    if (id) { set("place", id); redraw(); }
  });
}
