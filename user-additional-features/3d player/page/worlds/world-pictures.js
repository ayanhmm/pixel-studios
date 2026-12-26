// 3D worlds: your own pictures on the land (2026-12-26, owner: "allow doing that to all 3d items … worlds"): the builder's Pictures tab. A recipe names pictures of Library → Images (one
// from a file is added there first), so a recipe stays short. They are pressed onto the houses, rocks and ground by pictures-on/land-pictures.js. Names start with wd.

/** The tab. box: its element; st: the recipe (its pictures change); prev: the picture of the land beside it, to click on; changed(): draw the land again. */
function wdPicturesPart(box, st, prev, changed) {
  const list = st.pictures ||= []; let stop = null;
  const add = async (source, name, image) => { const im = image || await saveImage(name || "Picture", source, ["picture"]); if (!im?.id) throw new Error("The picture couldn't be added to the library."); if (!(S.images || []).some((x) => x.id === im.id)) (S.images ||= []).push(im); return poClean({ image: im.id, side: "front", size: 10 }); };
  const place = (i, button) => {   // one click on the picture of the land says where
    const on = button.getAttribute("aria-pressed") === "true"; stop?.(); if (on) return;
    button.setAttribute("aria-pressed", "true"); prev.style.cursor = "crosshair"; prev.style.outline = "2px solid var(--accent)";
    const click = async (e) => { const q = prev.getBoundingClientRect(), u = (e.clientX - q.left) / q.width, v = (e.clientY - q.top) / q.height; stop(); const p = await wdPickOn(st, u, v).catch(() => null); if (!p) { toast("Click on the land or something on it."); return; } Object.assign(list[i], p); draw(); changed(); };
    stop = () => { stop = null; prev.removeEventListener("click", click); prev.style.cursor = prev.style.outline = ""; $$(".po-place", box).forEach((b) => b.setAttribute("aria-pressed", "false")); }; prev.addEventListener("click", click);
  };
  const opts = () => poOpts({ most: PO_LAND_MOST, words: () => ({}), wordsAt: () => ({ side: "front", size: 14, turn: 0, flip: false }), title: "Pictures and text on the land", about: "Put a picture of your own, or a few words, on a house, a wall, a rock or the ground: a shop sign, a name, a poster. Press “Click where it goes”, then the spot on the picture of the land.", sliders: PO_SLIDERS("How big, as a share of the land's width").map((s) => (s[0] === "size" ? ["size", s[1], 1, 60, 10, s[5], 0.5] : s)), add, place });
  const draw = () => { box.innerHTML = poListHtml(list, opts()); poListWire(box, list, opts(), draw, changed); };
  draw();
}
/** What is at this spot of the land's picture (0..1 from its top left corner), as a place for a picture; null: only sky. */
async function wdPickOn(spec, u, v) {
  const [, w, h] = WD_SHAPES[spec.shape], cv = document.createElement("canvas"), S3 = await wdScene({ ...spec, pictures: [] }, cv, Math.round(w / 10), Math.round(h / 10)), THREE = S3.THREE;
  try {
    S3.aim(wdCamera(S3.w, spec.view, w / h)); S3.draw(); const ray = new THREE.Raycaster(); ray.setFromCamera(new THREE.Vector2(u * 2 - 1, 1 - v * 2), S3.camera);
    const hit = ray.intersectObjects(poMeshes(S3.scene, poNotLand), false).find((x) => x.face); if (!hit) return null;
    const n = hit.face.normal.clone().transformDirection(hit.object.matrixWorld); if (n.dot(ray.ray.direction) > 0) n.negate(); return poPlace(THREE, poLandBox(THREE, S3.w), hit.point, n);
  } finally { S3.dispose(); }
}
