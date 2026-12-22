// A template's watermark layer, and what this add-on gives the studio's page (ADDONS["watermarks"]); loaded last.
// ---- a template's watermark layer (2026-12-04): where the video's watermarks sit in a scene made with that template --------
/** A setting's watermarks as a scene of this shape draws them, moved, sized and faded as the template's layer says (several
 *  keep their places to each other: they move and grow with the first). */
function sceneMarks(setting, layer, shape) {
  const xs = brandItems(setting).map((it) => ({ m: markOf(it.mark) || it.sample, it })).filter((x) => x.m).map((x) => ({ m: x.m, pl: placeFor(x.it, x.m, shape) }));
  if (!xs.length) return [];
  const first = { ...xs[0].pl }, to = (k, v) => Math.max(0, Math.min(100, v));
  return xs.map(({ m, pl }) => ({ kind: m.kind, text: m.text || m.name || "", css: m.kind === "text" ? markTextCss(m) : "", file: m.file || "",
    x: Number.isFinite(layer?.x) ? to("x", pl.x + layer.x - first.x) : pl.x, y: Number.isFinite(layer?.y) ? to("y", pl.y + layer.y - first.y) : pl.y,
    size: Number.isFinite(layer?.size) ? Math.max(1, Math.min(100, pl.size * layer.size / first.size)) : pl.size,
    opacity: Number.isFinite(layer?.opacity) ? layer.opacity : pl.opacity }));
}
// what the template editor shows: your first watermark, or a stand-in line of text while there's none
const sampleMarks = (layer, shape = "vertical") => sceneMarks({ marks: [marksList()[0] ? { mark: marksList()[0].id } : { sample: { kind: "text", text: "@your.watermark", color: "#ffffff", font: "arial-bold", place: { size: 4 } } }] }, layer, shape);
// (centred at its place, but kept inside the frame as Build keeps it: a translate's % is the mark's own size)
const sceneMarksHtml = (marks) => marks.map((m) => { const at = `position:absolute;left:0;top:0;width:${m.kind === "text" ? "max-content" : `${m.size}cqw`};translate:clamp(0px,calc(${m.x}cqw - 50%),calc(100cqw - 100%)) clamp(0px,calc(${m.y}cqh - 50%),calc(100cqh - 100%));opacity:${m.opacity / 100};`;
  return m.kind === "text" ? `<div class="wm-mark" style="${at}font-size:${m.size}cqh;line-height:1.2;white-space:nowrap;${esc(m.css)}">${esc(m.text)}</div>`
    : m.file ? `<img class="wm-mark" src="/${esc(m.file)}" alt="" style="${at}">` : ""; }).join("");

ADDONS["watermarks"] = { panel: marksPanel, wirePanel: wireMarksPanel, draw: drawMarks, list: marksPage, scene: sceneMarks, sample: sampleMarks, html: sceneMarksHtml,
  sections: ["New watermark", "New folder"] };   // the tabs its page shows (the film editor's tab row names them before the page is opened)
