// 3D words: the Blocks font's own letters (2026-12-26): five squares wide, seven high. A letter is seven signs, one for each row from the top; a sign is a number from 0 to 31 (0-9, then a-v)
// whose five bits are the squares of that row. A text with anything else in it (Hindi, an accent) is drawn with the computer's letters and cut into squares instead. Names start with w3.
const W3_PIXELS = {
  A: "ehhvhhh", B: "uhhuhhu", C: "ehggghe", D: "uhhhhhu", E: "vgguggv", F: "vgguggg", G: "ehgnhhe", H: "hhhvhhh", I: "e44444e", J: "72222ic", K: "hikokih", L: "ggggggv", M: "hrllhhh", N: "hhpljhh", O: "ehhhhhe", P: "uhhuggg", Q: "ehhhlid", R: "uhhukih", S: "fgge11u",
  T: "v444444", U: "hhhhhhe", V: "hhhhha4", W: "hhhllla", X: "hha4ahh", Y: "hhha444", Z: "v1248gv", 0: "ehjlphe", 1: "4c4444e", 2: "eh1248v", 3: "v2421he", 4: "26aiv22", 5: "vgu11he", 6: "68guhhe", 7: "v124888", 8: "ehhehhe", 9: "ehhf12c",
  ".": "00000cc", ",": "0000c48", "!": "4444404", "?": "eh12404", "-": "000v000", "'": "c480000", "’": "c480000", ":": "0cc0cc0", "&": "cik8lid", "+": "044v440", "/": "01248g0", "(": "2488842", ")": "8422248", "\"": "aaa0000", "%": "op248j3", "#": "aavavaa", "=": "00v0v00",
};
/** Which squares are filled: {rows: [[true…]] (from the top), high (squares in a capital's height)}. */
function w3Squares(lines, font) {
  const own = lines.every((l) => [...l.toUpperCase()].every((c) => c === " " || W3_PIXELS[c])), rows = [];
  if (own) {
    const made = lines.map((l) => { const out = Array.from({ length: 7 }, () => []); for (const c of l.toUpperCase()) { const bits = c === " " ? Array(7).fill([0, 0, 0]) : [...W3_PIXELS[c]].map((s) => { const n = parseInt(s, 32); return [16, 8, 4, 2, 1].map((b) => (n & b ? 1 : 0)); }), used = c === " " ? [0, 1, 2] : [0, 1, 2, 3, 4].filter((x) => bits.some((r) => r[x])); bits.forEach((r, y) => out[y].push(...used.map((x) => r[x]), 0)); } out.forEach((r) => r.pop()); return out; }), wide = Math.max(...made.map((m) => m[0].length));
    made.forEach((m, i) => { if (i) rows.push(...Array.from({ length: 2 }, () => Array(wide).fill(0))); const left = (wide - m[0].length) >> 1; m.forEach((r) => rows.push([...Array(left).fill(0), ...r, ...Array(wide - left - r.length).fill(0)])); });
    return { rows, high: 7 };
  }
  const big = w3Ink(lines, font, 0, 96), cell = big.cap / 11; for (let y = 0; y * cell < big.H - 1; y++) { const r = []; for (let x = 0; x * cell < big.W - 1; x++) { let sum = 0, n = 0; for (let v = Math.floor(y * cell); v < Math.min(big.H, (y + 1) * cell); v++) for (let u = Math.floor(x * cell); u < Math.min(big.W, (x + 1) * cell); u++) { sum += big.ink[v * big.W + u]; n++; } r.push(sum / n > 115 ? 1 : 0); } rows.push(r); }
  return { rows, high: 11 };
}
