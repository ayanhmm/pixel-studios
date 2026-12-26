// The live 3D preview of a prop being made, shared by Build a prop (prop-form.js) and Draw a prop (prop-draw.js) (2026-12-26: each had its own copy).
/** box: the element it shows in; root: the window (when it is gone, the preview is let go of). → {stage(), show(glb, still) (still() false: a newer one is
 *  being made; answers whether it was shown), clear()}. The side it was turned to is kept from one prop to the next. */
function p3PropPreview(root, box) {
  const view = {};
  let stage = null;
  const drop = () => { stage?.dispose(); stage = null; };
  const watch = new MutationObserver(() => { if (!root.isConnected) { drop(); watch.disconnect(); } }); watch.observe(document.body, { childList: true, subtree: true });
  return {
    stage: () => stage,
    clear() { drop(); box.hidden = true; box._psBar?.remove(); },
    async show(glb, still) {
      drop(); box.hidden = false; box.innerHTML = "";
      stage = await PS3D.stage(box, { buffer: glb, still: true });
      if (!still() || !root.isConnected) { drop(); return false; }
      PS3D.orbit(box, view, () => { stage?.set(view); stage?.seek(0); });
      stage.set(view); stage.seek(0);
      return true;
    },
  };
}
