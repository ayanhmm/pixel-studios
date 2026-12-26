// Text on a 3D thing (2026-12-26, owner: "similar to that, allow adding 2D text aswell"): words are one more kind of picture. An entry of the list then holds words {text, font, colour, back}
// instead of a picture's file; poWordsDraw turns them into a picture, cropped to the letters, and everything after that is what a picture does. Any script works (Hindi too): the computer's own
// letters are drawn. No link to the page: it also runs inside a scene being rendered. Names start with po.

const PO_FONTS = {
  plain: ["Plain", `700 100px "Avenir Next", "Segoe UI", "Helvetica Neue", Arial, sans-serif`],
  poster: ["Poster", `400 100px Impact, "Arial Black", "Haettenschweiler", sans-serif`],
  round: ["Round", `700 100px "Arial Rounded MT Bold", ui-rounded, "Hiragino Maru Gothic ProN", "Trebuchet MS", sans-serif`],
  classic: ["Classic", `700 100px Georgia, "Times New Roman", serif`],
  hand: ["Handwritten", `700 100px "Bradley Hand", "Segoe Print", "Comic Sans MS", cursive`],
};
const PO_WORDS_MOST = 60, poColour = (v, usual) => (/^#[0-9a-f]{6}$/i.test(String(v)) ? String(v).toLowerCase() : usual);
/** Words made whole: at most 60 letters on 3 lines, a known font, colours as #rrggbb; back: the colour behind them ("" for none). */
function poWordsClean(w) {
  const text = String(w?.text ?? "").replace(/[<>`]/g, "").split("\n").slice(0, 3).join("\n").slice(0, PO_WORDS_MOST);
  return { text, font: PO_FONTS[w?.font] ? w.font : "plain", colour: poColour(w?.colour, "#ffffff"), back: w?.back ? poColour(w.back, "") : "" };
}
/** The words as a picture: a canvas just large enough, its longer side px; null when there is nothing to read. */
function poWordsDraw(words, px = 512) {
  const w = poWordsClean(words), lines = w.text.split("\n").map((l) => l.trim()).filter(Boolean); if (!lines.length) return null;
  const cv = document.createElement("canvas"), g = cv.getContext("2d"), set = () => { g.font = PO_FONTS[w.font][1]; g.textBaseline = "alphabetic"; g.textAlign = "center"; }; set();
  const sizes = lines.map((l) => g.measureText(l)), up = Math.max(72, ...sizes.map((m) => m.actualBoundingBoxAscent)), down = Math.max(4, ...sizes.map((m) => m.actualBoundingBoxDescent)), wide = Math.max(...sizes.map((m) => Math.max(m.width, m.actualBoundingBoxLeft + m.actualBoundingBoxRight)));
  const pad = w.back ? 26 : 5, step = (up + down) * 1.12, W = wide + pad * 2, H = up + down + step * (lines.length - 1) + pad * 2, k = px / Math.max(W, H);
  cv.width = Math.max(1, Math.round(W * k)); cv.height = Math.max(1, Math.round(H * k)); g.scale(k, k); set();
  if (w.back) { g.fillStyle = w.back; g.beginPath(); g.roundRect(0, 0, W, H, 16); g.fill(); }
  g.fillStyle = w.colour; lines.forEach((l, i) => g.fillText(l, W / 2, pad + up + step * i)); return cv;
}
