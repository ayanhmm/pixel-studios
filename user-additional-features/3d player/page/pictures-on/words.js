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
/** A line written with its middle at x: placed from its left edge (2026-12-26: centred by the browser, Safari puts a line that mixes Hindi and Latin letters in the wrong place). */
function poLine(g, line, x, y, how = "fillText") { g.textAlign = "left"; g[how](line, x - g.measureText(line).width / 2, y); }
/** Where the ink of a canvas is: [left, top, right, bottom], or null. (Read from the picture: the measured size of Hindi letters is a little short.) */
function poInkBox(cv) {
  const { width: W, height: H } = cv, d = cv.getContext("2d").getImageData(0, 0, W, H).data; let l = W, t = H, r = -1, b = -1;
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) if (d[(y * W + x) * 4 + 3] > 8) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; b = y; } return r < 0 ? null : [l, t, r + 1, b + 1];
}
/** The words as a picture: a canvas just large enough, its longer side px; null when there is nothing to read. */
function poWordsDraw(words, px = 512) {
  const w = poWordsClean(words), lines = w.text.split("\n").map((l) => l.trim()).filter(Boolean); if (!lines.length) return null;
  const cv = document.createElement("canvas"), g = cv.getContext("2d", { willReadFrequently: true }), font = () => { g.font = PO_FONTS[w.font][1]; g.textBaseline = "alphabetic"; }; font();
  const sizes = lines.map((l) => g.measureText(l)), up = Math.max(72, ...sizes.map((m) => m.actualBoundingBoxAscent)), down = Math.max(4, ...sizes.map((m) => m.actualBoundingBoxDescent)), step = (up + down) * 1.12, room = 60, mid = Math.max(...sizes.map((m) => m.width)) / 2 + room;
  const write = () => lines.forEach((l, i) => poLine(g, l, mid, room + up + step * i));
  cv.width = Math.ceil(mid * 2); cv.height = Math.ceil(room * 2 + up + down + step * (lines.length - 1)); font(); write(); const box = poInkBox(cv); if (!box) return null;   // (once to see where the letters are, once at the size wanted)
  const pad = w.back ? 26 : 5, W = box[2] - box[0] + pad * 2, H = box[3] - box[1] + pad * 2, k = px / Math.max(W, H);
  cv.width = Math.max(1, Math.round(W * k)); cv.height = Math.max(1, Math.round(H * k)); g.scale(k, k); font();
  if (w.back) { g.fillStyle = w.back; g.beginPath(); g.roundRect(0, 0, W, H, 16); g.fill(); }
  g.fillStyle = w.colour; g.translate(pad - box[0], pad - box[1]); write(); return cv;
}
