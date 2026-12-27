// ---- Which workshop opens a picture to change it (2026-12-27, owner: "all variants should have a edit option leading to respective workshops").
// One answer for every place that shows an Edit button: a card, the library's Edit window, each variant on the Variants page.
//   makerOf(x, v) → { label, tip, open() } or null (nothing here can change it: an animation from a file)
// x: a picture of the library; v: null for the picture itself (its default), one of its variants ({id, name}), or {id: "new", name} to build one from it.
// A 3D thing is opened by the 3D player, which reads in the model's own file which maker made it (3d player/page/glb-file.js).
function makerOf(x, v = null) {
  if (!x) return null;
  if (v?.default) v = null;
  const own = v && v.id !== "new" ? (x.variants || []).find((y) => y.id === v.id) : null, at = own || x, file = String(at.file || at.url || "");
  if (at.model) {
    return { label: "Edit", tip: "Change it in the workshop it was made in (a model from elsewhere: put pictures and text on it)", open: () => needAddOn("3d-player")?.editModel(x, v && { id: v.id, name: v.name }) };
  }
  if (x.scene3d && !v) return { label: "Edit", tip: "Change this 3D scene in the 3D scene maker", open: () => needAddOn("3d-scenes")?.build({ image: x }) };
  if (/\.svg$/i.test(file)) return deskable(x) ? { label: "Edit", tip: "Change this drawing on the drawing desk", open: () => deskFor(x, own, v) } : null;
  if (/\.(png|jpe?g|webp)$/i.test(file) && v?.id !== "new") return { label: "Edit", tip: "Crop or resize this picture", open: () => fitSaved(x, own, file) };
  return null;
}
/** The drawing desk with the picture, one of its variants, or a new variant that starts as a copy of it. */
function deskFor(x, own, v) {
  const desk = needAddOn("drawing-desk"); if (!desk) return;
  const variant = v && { image: x.id, id: own ? own.id : "", name: v.name, of: x.name };
  return desk.drawBoard(deskModeOf(x), !v ? { edit: x } : { edit: own ? { ...x, url: String(own.url).replace(/^\//, ""), name: own.name, moves: own.moves || x.moves } : { ...x, name: v.name }, variant });
}
/** A photo or a flat picture has no maker: its workshop is the crop and resize window. What comes out takes its place (the earlier one goes to Recently deleted). */
async function fitSaved(x, own, path) {
  const png = /\.(png|webp)$/i.test(path); let out = null; const name = own ? `${own.name}” of “${x.name}` : x.name;
  try {
    const got = await fetch(`/${String((own || x).url).replace(/^\//, "")}`); if (!got.ok) throw new Error("Its picture file is gone.");
    const blob = await got.blob(), img = await chosenPicture(blob), W = img.naturalWidth, H = img.naturalHeight, big = Math.min(2048, Math.max(W, H));
    const cv = await pictureFit(blob, { title: `Edit “${name}”`, why: "Crop it or change its size.", sizes: [{ name: `As it is (${W}×${H})`, w: W, h: H }, { name: `Half the size (${Math.ceil(W / 2)}×${Math.ceil(H / 2)})`, w: Math.ceil(W / 2), h: Math.ceil(H / 2) },
      { name: `Square (${big}×${big})`, w: big, h: big }, { name: "Upright video (1080×1920)", w: 1080, h: 1920 }, { name: "Wide video (1920×1080)", w: 1920, h: 1080 }] });
    if (!cv) return;
    out = await new Promise((ok) => cv.toBlob(ok, png ? "image/png" : "image/jpeg", 0.92));
  } catch (e) { showError(String(e?.message || "That picture couldn't be opened.")); return; }
  const kept = await upload(`images/${x.id}/variants/${encodeURIComponent(own ? own.id : "default")}/upload`, out, png ? "picture.png" : "picture.jpg").catch(() => null);   // (call says what went wrong)
  if (kept) { await refresh(true); toast(`“${name}” is saved. The earlier picture is in Recently deleted`); }
}
/** The Edit button of a card (cardButtons' form), and what it does: put EDIT_ACT in the page's acts. */
const editButton = (x) => { const m = makerOf(x); return m && ["ws-edit", "✎ Edit", m.tip]; };
const EDIT_ACT = { ".ws-edit": (x) => makerOf(x)?.open() };
