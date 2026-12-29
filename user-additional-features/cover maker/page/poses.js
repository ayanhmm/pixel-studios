// ---- A character held in a pose (2026-12-09, owner: "allow thumbnail maker to choose character's variant and pose"). A drawn
// (2D) picture: drawn by the studio's own scene (a still character with the pose), frozen as the core's sceneStill does, everything
// but the character hidden, cut to it. A 3D character: the 3D player poses the model and takes its picture; without it,
// its poster (the list says so). Answers an image (canvas) or null.
const POSED = new Map();   // (url|model)+pose → a promise of the canvas (the last few kept)
const trim = (cv) => {   // a canvas cut to what's drawn on it
  const g = cv.getContext("2d"), { width: w, height: h } = cv, d = g.getImageData(0, 0, w, h).data;
  let x0 = w, y0 = h, x1 = -1, y1 = -1;
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) if (d[(y * w + x) * 4 + 3] > 8) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; }
  if (x1 < 0) return null;
  const out = document.createElement("canvas"); out.width = x1 - x0 + 1; out.height = y1 - y0 + 1;
  out.getContext("2d").drawImage(cv, x0, y0, out.width, out.height, 0, 0, out.width, out.height);
  return out;
};
async function posed2d(pic, pose) {
  if (typeof sceneDoc !== "function") return null;
  const svg = typeof SVG_TEXT[pic.url] === "string" && SVG_TEXT[pic.url] ? SVG_TEXT[pic.url] : await fetch(pic.url).then((r) => r.ok ? r.text() : "").catch(() => "");
  if (!/<svg[\s>]/i.test(svg)) return null;
  const cb = TPL().blocks.find((b) => b.kind === "character" && b.motion === "still") || blockOf("wave-hello");
  const doc = sceneDoc({ ...soloSlots(cb), layout: "one-centre" }, {}, { place: "", chars: [{ svg, url: "", moves: { ...(pic.moves || {}), pose }, tags: pic.tags || [] }], things: [], text: "", narration: "", subtitles: false }, { duration: 4 });
  const S0 = 1080, stage = Object.assign(document.createElement("div"), { className: "tp-stage cvm-still" });
  stage.style.cssText = `position:fixed;left:-99999px;top:0;width:${S0}px;height:${S0}px;aspect-ratio:auto;border-radius:0;pointer-events:none;background:transparent`;
  stage.innerHTML = doc.html;
  document.body.appendChild(stage);
  try {
    await freezeStage(stage, 2.5);
    const c0 = stage.querySelector(".c.c0");
    if (!c0) return null;
    stage.querySelectorAll("*").forEach((el) => { if (el.style) el.style.visibility = "hidden"; });
    [c0, ...c0.querySelectorAll("*")].forEach((el) => { if (el.style) el.style.visibility = "visible"; });
    const cv = await stageCanvas(stage, S0, S0, "transparent");
    return cv && trim(cv);
  } finally { stage.remove(); }
}
async function posed3d(pic, pose, { turn = 0, tilt = 0 } = {}) {
  const pl = addOn("3d-player");
  if (!pl?.scene || !window.PS3D) return null;
  const plan = pl.scene(pic.model, { mv: pic.moves || {}, tags: pic.tags || [], said: [], speaks: false, motion: "still", x: 50, i: 0, start: 0, delay: 0, enter: 0, walk: false, pose, look: { turn, tilt } });
  const tmp = document.createElement("div"); tmp.innerHTML = `<img ${plan.attrs}>`;
  const el = tmp.firstElementChild, o = JSON.parse(el?.dataset.ps3dOpts || "{}");
  return offScreen(512, 768, async (host) => {
    let st = null;
    try {
      st = await PS3D.stage(host, { buffer: `/user-data/${pic.model}`, view: o.view });
      st.set({ ...o, moves: JSON.parse(el?.dataset.ps3dMoves || "[]"), said: [] });
      if (turn || tilt) st.seek(2);   // turned: as big as it stands, taken from the screen (a poster is always from its own angle)
      const img = await loadImg(turn || tilt ? st.canvas.toDataURL("image/png") : st.poster(720, 2));
      if (!img) return null;
      const cv = document.createElement("canvas"); cv.width = img.width; cv.height = img.height; cv.getContext("2d").drawImage(img, 0, 0);
      return (pose && trim(cv)) || cv;
    } finally { st?.dispose(); }
  });
}
/** A character's picture for the cover: pic {url, model?, moves?, tags?}, pose (an id, or ""), at {turn, tilt} (degrees: a 3D one, turned round and tipped). */
function charImage(pic, pose, at = null) {
  if (!pic?.url) return Promise.resolve(null);
  const p = pose && typeof poseOf === "function" ? poseOf(pose) : null, type = pic.model ? "3d" : "rigged-2d";
  const held = p && moveType(p) === type ? pose : "", { turn = 0, tilt = 0 } = (pic.model && at) || {};
  if (!held && !turn && !tilt) return loadImg(pic.url);
  const key = [pic.model || pic.url, held, turn, tilt].join("|");
  if (!POSED.has(key)) {
    POSED.set(key, (pic.model ? posed3d(pic, held, { turn, tilt }) : posed2d(pic, held)).catch(() => null).then((x) => x || loadImg(pic.url)));
    while (POSED.size > 12) POSED.delete(POSED.keys().next().value);
  }
  return POSED.get(key);
}

