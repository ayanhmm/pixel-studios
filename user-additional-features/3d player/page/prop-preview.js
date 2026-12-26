// The live 3D preview of a prop being made, shared by Build a prop (prop-form.js) and Draw a prop (prop-draw.js) (2026-12-26: each had its own copy).
/** box: the element it shows in; from: the side it is first seen from ({yaw, lift}); root: the window (when it is gone, the preview is let go of). → {stage(), show(glb, still) (still() false: a newer one is
 *  being made; answers whether it was shown), clear()}. The side it was turned to is kept from one prop to the next. */
function p3PropPreview(root, box, from = {}) {
  const view = { ...from };
  let stage = null;
  const drop = () => { stage?.dispose(); stage = null; };
  whenGone(root, drop);
  return {
    stage: () => stage,
    clear() { drop(); box.hidden = true; box._psBar?.remove(); },
    async show(glb, still) {
      drop(); box.hidden = false; box.innerHTML = "";
      stage = await PS3D.stage(box, { buffer: glb, still: true, fill: true });
      if (!still() || !root.isConnected) { drop(); return false; }
      PS3D.orbit(box, view, () => { stage?.set(view); stage?.seek(0); });
      stage.set(view); stage.seek(0);
      return true;
    },
  };
}
/** A movement played on one of your characters, for the movement windows inside the 3D player. → {show(picture) (its model, once), play(movement), rest() (stops it), stage(), stop()}. */
function p3MovePreview(root, box) {
  const view = {};
  let stage = null, shown = "", cancel = () => {};
  const stop = () => { cancel(); stage?.dispose(); stage = null; shown = ""; };
  whenGone(root, stop);
  return {
    stop, stage: () => stage, rest: () => cancel(),
    async show(m) {
      if (shown === m.id) return stage;
      stop(); box.hidden = false; box.innerHTML = `<div class="p3m-stage"></div>`;   // room above for raised arms
      const inner = box.firstElementChild;
      stage = await PS3D.stage(inner, { buffer: `/user-data/${m.model}`, view: m.model_meta?.view, room: true }); shown = m.id;
      PS3D.orbit(inner, view, () => stage?.set(view), { after: box }); stage.set(view);
      return stage;
    },
    play(movement) { cancel(); cancel = p3PlayMade(stage, movement); },
  };
}
/** The "Pictures on it" part of a prop maker's window (pictures-on/list.js), with the maker's own preview to click on. → {missed(numbers)}. */
function p3PicsPart(host, list, view, changed) {
  let gone = [];
  const draw = () => { const o = poOpts({ missed: gone, place: poPlaceOn(list, view, draw, changed) }); host.innerHTML = poListHtml(list, o); poListWire(host, list, o, draw, changed); }; draw();
  return { missed(m) { gone = m; poListMissed(host, m); } };
}
