// ---- Video styles: square pixels and few colours (2026-12-27), for any style that draws a scene in pixels (Pixel
// Art, Dark Pixel Grunge). Styles never use each other, so what they share is here.
//
// The pixels: an SVG filter that takes one colour from a spot in each square and spreads it over the square. Its sizes
// are parts of the picture (objectBoundingBox), not screen pixels, so a small preview and the made video have the same
// number of pixels. A square needs the picture's shape, so there is one filter for a wide picture, one for a square one
// and one for a tall one, and the scene's own frame (a size container) picks which.
const VST_PIXEL_SHAPES = [["wide", 16 / 9, ""], ["square", 1, "(aspect-ratio < 1.4)"], ["tall", 9 / 16, "(aspect-ratio < 0.8)"]];
// The table that keeps `levels` shades of each colour (2 or more), for feFuncR/G/B type="discrete". Each shade is near
// the middle of what it stands for, not pushed to black and full colour: with 4 shades a navy hill became pure blue.
const vstLevel = (i, n) => 0.35 * i / (n - 1) + 0.65 * (i + 0.5) / n;
const vstLevels = (levels) => { const n = Math.max(2, levels); return Array.from({ length: n }, (_, i) => vstRound(vstLevel(i, n), 3)).join(" "); };
// The spot: a fifth of a square (a larger one smears light edges outwards). In a small preview it can be less than a screen pixel, so it is only partly there; the
// alpha step after it makes the square solid again (without it a small preview was dark, and a tiny one black).
const VST_DOT = 0.2;
// {defs, css}: the three filters (defs, to put in the scene's look) and the CSS that puts the right one on `selector`,
// with `more` (other CSS filters) after it. down: squares from top to bottom; levels: shades of each colour kept (0: all);
// at: where in its square each colour is taken, 0 to 1.
function vstPixels(ctx, selector, { down, levels = 0, at = 0.5, more = "", name = "px" }) {
  const id = (shape) => `${ctx.id}-vst-${name}-${shape}`, f = (x) => vstRound(x, 6), tbl = levels ? vstLevels(levels) : "";
  const filter = (shape, ratio) => {
    const fy = 1 / down, fx = fy / ratio, spot = 0.08 + Math.max(0, Math.min(1, at)) * (0.84 - VST_DOT);   // one square, as a part of the picture's width and height
    return `<filter id="${id(shape)}" x="0" y="0" width="1" height="1" primitiveUnits="objectBoundingBox" color-interpolation-filters="sRGB">`
      + `<feFlood x="${f(fx * spot)}" y="${f(fy * spot)}" width="${f(fx * VST_DOT)}" height="${f(fy * VST_DOT)}" flood-color="#000"/>`
      + `<feComposite width="${f(fx)}" height="${f(fy)}"/><feTile result="dots"/><feComposite in="SourceGraphic" in2="dots" operator="in"/>`
      + `<feMorphology operator="dilate" radius="${f(fx / 2)} ${f(fy / 2)}"/><feComponentTransfer><feFuncA type="linear" slope="60"/></feComponentTransfer>`
      + (tbl ? `<feComponentTransfer><feFuncR type="discrete" tableValues="${tbl}"/><feFuncG type="discrete" tableValues="${tbl}"/><feFuncB type="discrete" tableValues="${tbl}"/></feComponentTransfer>` : "")
      + `</filter>`;
  };
  const defs = `<svg width="0" height="0" style="position:absolute" aria-hidden="true">${VST_PIXEL_SHAPES.map(([s, r]) => filter(s, r)).join("")}</svg>`;
  const css = VST_PIXEL_SHAPES.map(([s, , q]) => { const rule = `${selector}{filter:url(#${id(s)})${more ? " " + more : ""}!important}`; return q ? `@container ${q}{${rule}}` : rule; }).join("");
  return { defs, css };
}
