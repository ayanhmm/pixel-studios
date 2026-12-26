// The 3D player: a 3D thing's preview picture (2026-12-26, owner: "with all 3d pictures, add a preview image option … that's what will show on the
// overview/images pages to save computing, while only when opening a 3d picture will it render in 3d"). Every 3D thing has its poster (made from the model,
// used in scenes); its preview is a picture you choose for its card instead: one of your own, or the view on screen. Kept as `preview` on the picture
// (POST 3d-player/preview); the page gets preview_url. The field goes in a maker's Details section and in ✎ Edit. Names start with p3v.

const P3V_HELP = "The picture its card shows on the overview and in the library, so the studio doesn't draw it in 3D until you open it. Left alone, it is a front view of the model. Choose a picture of your own, or turn the model and press “Use this view”. Scenes still use the model itself.";
/** The field: what the card shows now, and the ways to change it. x: the saved 3D thing (none for a new one). shot: there is a live view to take it from. */
const p3vField = (x, { shot = false } = {}) => `<div class="dt-f p3v-field"><label>Preview picture ${help(P3V_HELP)}</label><div class="row" style="gap:10px;flex-wrap:nowrap;align-items:center">
  <span class="p3v-pic">${x ? `<img src="/${esc(x.preview_url || x.url)}" alt="Its preview picture now">` : `<span class="muted">Front view</span>`}</span>
  <span class="row" style="gap:6px"><button type="button" class="ghost small p3v-own" data-tip="A picture from your Mac">⬆ Choose a picture</button><input type="file" class="p3v-file" accept="image/*" hidden>
    ${shot ? `<button type="button" class="ghost small p3v-shot" data-tip="The model as it is turned in the preview now">📷 Use this view</button>` : ""}<button type="button" class="ghost small p3v-back" ${x?.preview_url ? "" : "hidden"} data-tip="Its card shows the model's own front view again">↺ Its own view</button></span></div></div>`;
/** Make it work. o: {x, shot(): a data: PNG of the live view, or null}. → {save(id): keeps what was chosen, if anything was; changed()}. */
function p3vWire(root, { x = null, shot = null } = {}) {
  const box = $(".p3v-field", root); let chosen;   // undefined: not touched; "": its own view; else a data: PNG
  if (!box) return { save: async () => true, changed: () => false };
  const put = (v) => { chosen = v; const src = v || (x ? "/" + x.url : ""); $(".p3v-pic", box).innerHTML = src ? `<img src="${esc(src)}" alt="Its preview picture">` : `<span class="muted">Front view</span>`; $(".p3v-back", box).hidden = !v; };
  $(".p3v-own", box).onclick = () => $(".p3v-file", box).click();
  $(".p3v-file", box).onchange = async (e) => {
    const f = e.target.files[0]; e.target.value = ""; if (!f) return;
    try { put(await p3vPng(f)); } catch { showError(`“${f.name}” couldn't be read as a picture.`); }
  };
  $(".p3v-shot", box) && ($(".p3v-shot", box).onclick = () => { const v = shot?.(); v ? put(v) : toast("Wait a moment: the model is still being made."); });
  $(".p3v-back", box).onclick = () => put("");
  return { changed: () => chosen !== undefined, save: async (id) => {
    if (chosen === undefined || (chosen === "" && !x?.preview_url)) return true;
    try { await call("POST", "3d-player/preview", { id, picture: chosen }); return true; } catch { showError("It was saved, but its preview picture couldn't be kept. Choose it again in ✎ Edit."); return false; }
  } };
}
/** A picture file as a PNG of at most 720 pixels a side (a data: address). */
async function p3vPng(file) {
  const url = URL.createObjectURL(file), img = new Image();
  try {
    img.src = url; await img.decode();
    const w = img.naturalWidth || 512, h = img.naturalHeight || 512, k = Math.min(1, 720 / Math.max(w, h)), cv = document.createElement("canvas");
    cv.width = Math.max(1, Math.round(w * k)); cv.height = Math.max(1, Math.round(h * k)); cv.getContext("2d").drawImage(img, 0, 0, cv.width, cv.height);
    return cv.toDataURL("image/png");
  } finally { URL.revokeObjectURL(url); }
}
/** What a live stage shows now, as it is turned (a data: PNG); null without one. */
const p3vShot = (stage) => { if (!stage) return null; stage.seek(0); return stage.canvas.toDataURL("image/png"); };
